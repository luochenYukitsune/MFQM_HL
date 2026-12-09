"""Unit tests for tools/release_helper.py semantic versioning, EOL safety, and Chinese-first notes."""

import hashlib
import shutil
import unittest
import uuid
from contextlib import contextmanager
from pathlib import Path

import release_helper as rh


class ReleaseHelperTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.scratch_root = rh.ROOT / "build/release-helper-tests"
        cls.scratch_root.mkdir(parents=True, exist_ok=True)

    @contextmanager
    def temp_repo(self, mod_version="0.7.6-inside", crlf=True):
        directory = self.scratch_root / uuid.uuid4().hex
        directory.mkdir(parents=True)
        eol = "\r\n" if crlf else "\n"
        props = directory / "gradle.properties"
        props.write_bytes(
            (
                f"org.gradle.jvmargs=-Xmx4G{eol}"
                f"mod_version={mod_version}{eol}"
                f"forge_version=1.20.1-47.4.28{eol}"
                f"minecraft_version=1.20.1{eol}"
            ).encode("utf-8")
        )
        try:
            yield directory
        finally:
            assert directory.resolve().is_relative_to(self.scratch_root.resolve())
            shutil.rmtree(directory)

    def test_auto_bump_uses_highest_core_from_tags_and_gradle(self):
        with self.temp_repo("0.7.6-inside") as repo:
            plan_patch = rh.resolve_release_plan(
                repo_root=repo,
                bump="patch",
                suffix="inside",
                prerelease="auto",
                existing_tags=["v0.7.5", "v0.7.6", "v0.7.8-beta"],
            )
            self.assertEqual(plan_patch.base_version, "0.7.8")
            self.assertEqual(plan_patch.core_version, "0.7.9")
            self.assertEqual(plan_patch.full_version, "0.7.9-inside")
            self.assertEqual(plan_patch.tag, "v0.7.9-inside")
            self.assertEqual(plan_patch.previous_tag, "v0.7.8-beta")
            self.assertTrue(plan_patch.is_prerelease)

            plan_minor = rh.resolve_release_plan(
                repo_root=repo,
                bump="minor",
                suffix="-rc.1",
                prerelease="auto",
                existing_tags=["v0.7.6"],
            )
            self.assertEqual(plan_minor.full_version, "0.8.0-rc.1")
            self.assertEqual(plan_minor.tag, "v0.8.0-rc.1")
            self.assertTrue(plan_minor.is_prerelease)

            plan_major = rh.resolve_release_plan(
                repo_root=repo,
                bump="major",
                suffix="",
                prerelease="auto",
                existing_tags=["v0.7.6"],
            )
            self.assertEqual(plan_major.full_version, "1.0.0")
            self.assertEqual(plan_major.tag, "v1.0.0")
            self.assertFalse(plan_major.is_prerelease)

            plan_same_core_new_suffix = rh.resolve_release_plan(
                repo_root=repo,
                bump="none",
                suffix="rc1",
                prerelease="true",
                existing_tags=["v0.7.6"],
            )
            self.assertEqual(plan_same_core_new_suffix.full_version, "0.7.6-rc1")
            self.assertEqual(plan_same_core_new_suffix.previous_tag, "v0.7.6")

    def test_manual_version_and_validation_rejects_bad_inputs_and_duplicate_tags(self):
        with self.temp_repo("0.7.6-inside") as repo:
            plan = rh.resolve_release_plan(
                repo_root=repo,
                version="0.9.0",
                suffix="",
                prerelease="true",
                existing_tags=["v0.7.6"],
            )
            self.assertEqual(plan.full_version, "0.9.0")
            self.assertTrue(plan.is_prerelease)

            for bad_ver in ("0.9", "1.2.3.4", "v0.9.0", "0.9.0-beta"):
                with self.assertRaises(ValueError):
                    rh.resolve_release_plan(repo_root=repo, version=bad_ver, existing_tags=[])

            for bad_suffix in ("1beta", "bad suffix", "a..b", "beta-", "beta.", "-"):
                with self.assertRaises(ValueError):
                    rh.normalize_suffix(bad_suffix)

            with self.assertRaises(ValueError):
                rh.resolve_release_plan(
                    repo_root=repo,
                    bump="none",
                    suffix="inside",
                    existing_tags=["v0.7.7-inside"],
                )
            with self.assertRaises(ValueError):
                rh.resolve_release_plan(
                    repo_root=repo,
                    version="0.7.7",
                    suffix="inside",
                    existing_tags=["v0.7.7-inside"],
                )

    def test_update_gradle_properties_preserves_eol(self):
        for crlf in (True, False):
            with self.subTest(crlf=crlf), self.temp_repo("0.7.6-inside", crlf=crlf) as repo:
                props = repo / "gradle.properties"
                changed = rh.update_gradle_properties(props, "0.7.7-inside")
                self.assertTrue(changed)
                raw = props.read_bytes()
                self.assertIn(b"mod_version=0.7.7-inside", raw)
                if crlf:
                    self.assertIn(b"\r\n", raw)
                    self.assertEqual(raw.replace(b"\r\n", b"").count(b"\n"), 0)
                else:
                    self.assertNotIn(b"\r\n", raw)

    def test_chinese_first_release_notes_and_handwritten_priority(self):
        with self.temp_repo("0.7.6-inside") as repo:
            plan = rh.resolve_release_plan(
                repo_root=repo,
                bump="patch",
                suffix="inside",
                title_summary="自动化发布",
                existing_tags=["v0.7.6"],
            )
            commits = [
                ("1111111111", "fix: normalize linux manifest path"),
                ("2222222222", "fix: 修复粘着贴图路径分隔符兼容问题"),
                ("3333333333", "ci: add workflow"),
                ("4444444444", "ci: 新增自动发版工作流"),
                ("6666666666", "docs: 修正玩法文档说明"),
                ("5555555555", "release: 准备 0.7.7-inside"),
            ]
            notes = rh.generate_release_notes(
                plan,
                repo_root=repo,
                custom_notes="本次引入自动版本号递增与手动 Release 流程。",
                repository="example/repo",
                commits=commits,
            )
            self.assertIn("# 0.7.7-inside 预发布版：自动化发布", notes)
            self.assertIn("## 更新亮点\n\n本次引入自动版本号递增与手动 Release 流程。", notes)
            self.assertNotIn("准备 0.7.7-inside", notes)
            # Chinese commit appears before English commit in the same category.
            self.assertLess(notes.index("修复粘着贴图路径分隔符兼容问题"), notes.index("normalize linux manifest path"))
            self.assertLess(notes.index("新增自动发版工作流"), notes.index("add workflow"))
            self.assertIn("### 文档与说明\n\n- docs: 修正玩法文档说明 (`6666666`)", notes)
            self.assertIn("MFQM-forge-1.20.1-0.7.7-inside.jar", notes)
            self.assertIn("Forge 47.4.28 / Java 17", notes)
            self.assertIn("SHA256SUMS-0.7.7-inside.txt", notes)
            self.assertNotIn("MFQM-icon.png", notes)
            self.assertNotIn("-source.zip", notes)
            self.assertIn("[`v0.7.6...v0.7.7-inside`](https://github.com/example/repo/compare/v0.7.6...v0.7.7-inside)", notes)

            # Handwritten Chinese notes take precedence when present.
            handwritten = repo / "release-notes-0.7.7-inside.zh-CN.md"
            handwritten.write_text("# 0.7.7-inside 预发布版：手写中文说明\n\n这里是完整中文正文。\n", encoding="utf-8")
            plan_hw = rh.resolve_release_plan(
                repo_root=repo,
                bump="patch",
                suffix="inside",
                existing_tags=["v0.7.6"],
            )
            self.assertEqual(plan_hw.release_title, "0.7.7-inside 预发布版：手写中文说明")
            notes_hw = rh.generate_release_notes(plan_hw, repo_root=repo, custom_notes="置顶摘要")
            self.assertIn("## 本次发布摘要\n\n置顶摘要", notes_hw)
            self.assertIn("这里是完整中文正文。", notes_hw)

    def test_checksums_use_basenames_and_sha256(self):
        with self.temp_repo() as repo:
            sample = repo / "sub/artifact.jar"
            sample.parent.mkdir()
            payload = b"mfqm-release-test"
            sample.write_bytes(payload)
            output = rh.compute_checksums([sample])
            expected = hashlib.sha256(payload).hexdigest()
            self.assertEqual(output, f"{expected}  artifact.jar\n")


if __name__ == "__main__":
    unittest.main()
