"""Unit tests for tools/release_helper.py semantic versioning, EOL safety, and Chinese-first notes."""

import hashlib
import os
import tempfile
import unittest
from contextlib import contextmanager
from pathlib import Path
from unittest.mock import patch

import release_helper as rh


class ReleaseHelperTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.scratch_root = rh.ROOT / "build/release-helper-tests"
        cls.scratch_root.mkdir(parents=True, exist_ok=True)

    @contextmanager
    def temp_repo(self, mod_version="0.7.6-inside", crlf=True):
        with tempfile.TemporaryDirectory(dir=self.scratch_root) as scratch:
            directory = Path(scratch)
            eol = "\r\n" if crlf else "\n"
            props = directory / "gradle.properties"
            props.write_bytes(
                (
                    f"org.gradle.jvmargs=-Xmx4G{eol}"
                    f"mod_version={mod_version}{eol}"
                    f"neo_version=21.11.45{eol}"
                    f"minecraft_version=1.21.11{eol}"
                ).encode("utf-8")
            )
            yield directory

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

            for bad_suffix in ("1beta", "bad suffix", "a..b", "beta-", "beta.", "beta.lock", "-"):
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

    def test_dual_version_uses_both_gradle_files_and_all_tags_but_compares_main_history(self):
        with self.temp_repo("0.7.6-inside") as repo:
            forge = {"mod_version": "0.9.4-dev"}
            args = {
                "repo_root": repo,
                "existing_tags": ["v0.7.7", "v0.9.3-beta"],
                "comparison_tags": ["v0.7.7"],
                "forge_props": forge,
            }
            plan = rh.resolve_release_plan(**args)
            self.assertEqual((plan.base_version, plan.tag, plan.previous_tag), ("0.9.4", "v0.9.5-inside", "v0.7.7"))
            forge["mod_version"] = "0.8.5-dev"
            self.assertEqual(rh.resolve_release_plan(**args).base_version, "0.9.3")
            with self.assertRaisesRegex(ValueError, "已存在"):
                rh.resolve_release_plan(**args, version="0.9.3", suffix="beta")
            forge["mod_version"] = "invalid"
            with self.assertRaisesRegex(ValueError, "Forge"):
                rh.resolve_release_plan(**args)

    def test_dual_notes_keep_handwritten_notes_and_link_both_exact_source_commits(self):
        with self.temp_repo() as repo:
            (repo / "release-notes-0.7.7.zh-CN.md").write_text("# 手写说明\n\n正文\n", encoding="utf-8")
            plan = rh.resolve_release_plan(repo_root=repo, existing_tags=[])
            main, forge = "1" * 40, "2" * 40
            notes = rh.dual_release_notes(plan, repo, "置顶说明", "example/repo", main, forge)
            self.assertTrue(notes.startswith("# 手写说明\n\n## 本次发布摘要\n\n置顶说明\n\n正文"))
            self.assertIn("MFQM-neoforge-1.21.11-0.7.7-inside.jar", notes)
            self.assertIn("MFQM-forge-1.20.1-0.7.7-inside.jar", notes)
            self.assertIn("SHA256SUMS-0.7.7-inside.txt", notes)
            self.assertIn(f"https://github.com/example/repo/commit/{main}", notes)
            self.assertIn(f"https://github.com/example/repo/commit/{forge}", notes)
            self.assertIn("仅对应 `main` 上的 `v0.7.7-inside`，不含 Forge 源码", notes)

    def test_sync_commit_is_a_deterministic_direct_child_and_only_updates_version_bytes(self):
        with self.temp_repo() as repo:
            props = repo / "gradle.properties"
            before = b"\xef\xbb\xbfmod_version=0.7.6-inside\r\n# Comment\na=1"
            props.write_bytes(before)
            rh.git(repo, "init", "--initial-branch=main")
            rh.git(repo, "-c", "core.autocrlf=false", "add", "--", "gradle.properties")
            date = "@1780000000 +0000"
            env = os.environ | {
                "GIT_AUTHOR_NAME": "Test", "GIT_AUTHOR_EMAIL": "test@example.com", "GIT_AUTHOR_DATE": date,
                "GIT_COMMITTER_NAME": "Test", "GIT_COMMITTER_EMAIL": "test@example.com", "GIT_COMMITTER_DATE": date,
            }
            rh.git(repo, "-c", "commit.gpgsign=false", "commit", "-m", "source", env=env)
            source = rh.git(repo, "rev-parse", "HEAD").decode().strip()
            target = rh.sync_commit(repo, source, "0.7.7-inside", env)
            self.assertEqual(rh.git(repo, "rev-list", "--parents", "-1", target).decode().split(), [target, source])
            self.assertEqual(rh.git(repo, "show", f"{target}:gradle.properties"),
                             before.replace(b"0.7.6", b"0.7.7"))
            self.assertEqual(rh.git(repo, "diff", "--name-only", source, target), b"gradle.properties\n")
            self.assertEqual(rh.git(repo, "rev-parse", "HEAD").decode().strip(), source)
            self.assertEqual(props.read_bytes(), before)
            self.assertEqual(rh.sync_commit(repo, source, "0.7.7-inside", env), target)
            self.assertEqual(rh.sync_commit(repo, target, "0.7.7-inside", env), target)

    def check_claim(self, *, sync=True, remote_tag=None, remote_main=None, existing_release=False,
                    expect_error=None, push_error=None):
        main, forge, new_main, new_forge, tag_oid = (char * 40 for char in "12345")
        tag_ref = "refs/tags/v1.2.3"
        remote = f"{remote_main or main}\t{rh.MAIN_REF}\n{forge}\t{rh.FORGE_REF}\n"
        if remote_tag:
            remote += f"{remote_tag}\t{tag_ref}\n"
        with self.temp_repo() as repo, patch.object(rh, "sync_commit", side_effect=[new_main, new_forge]) as bump:
            def fake_git(root, command, *args, **kwargs):
                if command == "mktag":
                    target = new_main if sync else main
                    self.assertTrue(kwargs["data"].startswith(f"object {target}\n".encode()))
                    self.assertIn(b"Release run: 42", kwargs["data"])
                    self.assertIn(f"SHA256SUMS digest: {'f' * 64}".encode(), kwargs["data"])
                    return tag_oid.encode() + b"\n"
                if command == "ls-remote":
                    self.assertEqual(args, ("--refs", "origin", rh.MAIN_REF, rh.FORGE_REF, tag_ref))
                    return remote.encode()
                if command == "push" and push_error:
                    raise RuntimeError(push_error)
                self.assertEqual(command, "push")
                return b""

            with patch.object(rh, "git", side_effect=fake_git) as git:
                def claim():
                    return rh.claim_release_refs(repo, main, forge, "1.2.3", sync=sync, timestamp=1780000000,
                                                 owner="42", checksum="f" * 64, existing_release=existing_release)

                if expect_error:
                    with self.assertRaisesRegex(ValueError, expect_error):
                        claim()
                elif push_error:
                    with self.assertRaisesRegex(RuntimeError, push_error):
                        claim()
                else:
                    self.assertEqual(claim(), (tag_oid, new_main if sync else main))

            self.assertEqual(bump.call_count, 2 if sync else 0)
            pushes = [call.args[2:] for call in git.call_args_list if call.args[1] == "push"]
            if expect_error or remote_tag == tag_oid:
                self.assertEqual(pushes, [])
                return
            flags = ["--no-follow-tags"]
            leases = [f"--force-with-lease={tag_ref}:"]
            updates = [f"{tag_oid}:{tag_ref}"]
            if sync:
                flags.append("--atomic")
                leases += [f"--force-with-lease={rh.MAIN_REF}:{main}", f"--force-with-lease={rh.FORGE_REF}:{forge}"]
                updates += [f"{new_main}:{rh.MAIN_REF}", f"{new_forge}:{rh.FORGE_REF}"]
            self.assertEqual(pushes, [(*flags, *leases, "origin", *updates)])

    def test_claim_pushes_both_branch_leases_and_tag_in_exactly_one_atomic_command(self):
        self.check_claim()
        self.check_claim(push_error="stale info")

    def test_claim_without_sync_pushes_only_tag(self):
        self.check_claim(sync=False)

    def test_claim_rejects_stale_trunk_or_foreign_tag_or_release_without_push(self):
        self.check_claim(remote_main="6" * 40, expect_error="偏离")
        self.check_claim(remote_tag="6" * 40, expect_error="占用")
        self.check_claim(existing_release=True, expect_error="占用")

    def test_claim_recognizes_exact_retry_after_trunks_move_without_push(self):
        self.check_claim(remote_tag="5" * 40, remote_main="6" * 40, existing_release=True)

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
