"""Release versioning, gradle.properties sync, Chinese-first release notes, and SHA-256 helpers."""

from __future__ import annotations

import argparse
import hashlib
import os
import re
import subprocess
import sys
import uuid
from dataclasses import dataclass
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]

SEMVER_ANY_RE = re.compile(r"^v?(\d+)\.(\d+)\.(\d+)(?:-([A-Za-z][A-Za-z0-9.-]*))?$")
SEMVER_CORE_STRICT_RE = re.compile(r"^(\d+)\.(\d+)\.(\d+)$")
SUFFIX_RE = re.compile(r"^[A-Za-z][A-Za-z0-9.-]*$")
HAS_CJK_RE = re.compile(r"[\u4e00-\u9fff]")
AUTO_RELEASE_SUBJECT_RE = re.compile(r"^release:\s*准备\s+\S+", re.I)


@dataclass(frozen=True)
class ReleasePlan:
    base_version: str
    core_version: str
    suffix: str
    full_version: str
    tag: str
    previous_tag: str
    is_prerelease: bool
    release_title: str
    minecraft_version: str
    forge_version: str

    def as_dict(self) -> dict[str, str]:
        return {
            "base_version": self.base_version,
            "core_version": self.core_version,
            "suffix": self.suffix,
            "full_version": self.full_version,
            "tag": self.tag,
            "previous_tag": self.previous_tag,
            "is_prerelease": "true" if self.is_prerelease else "false",
            "release_title": self.release_title,
            "minecraft_version": self.minecraft_version,
            "forge_version": self.forge_version,
        }


def parse_semver_core(text: str) -> tuple[int, int, int] | None:
    match = SEMVER_ANY_RE.fullmatch(text.strip())
    if not match:
        return None
    return int(match.group(1)), int(match.group(2)), int(match.group(3))


def parse_semver_key(tag: str) -> tuple[tuple[int, int, int], int, str] | None:
    match = SEMVER_ANY_RE.fullmatch(tag.strip())
    if not match:
        return None
    core = (int(match.group(1)), int(match.group(2)), int(match.group(3)))
    # Formal versions without suffix sort after pre-release suffixes of the same core.
    is_formal = 1 if match.group(4) is None else 0
    return core, is_formal, tag


def normalize_suffix(raw: str | None) -> str:
    text = (raw or "").strip()
    if not text:
        return ""
    if text.startswith("-"):
        text = text[1:].strip()
        if not text:
            raise ValueError("字母后缀不能只包含 '-'")
    if not SUFFIX_RE.fullmatch(text) or ".." in text or text.endswith((".", "-")):
        raise ValueError(
            f"无效的字母后缀 '{raw}': 必须以字母开头，仅含字母、数字、'.' 或 '-'，且不能包含 '..' 或以 '.'/'-' 结尾"
        )
    return text


def read_gradle_properties(path: Path) -> dict[str, str]:
    props: dict[str, str] = {}
    for line in path.read_text(encoding="utf-8").splitlines():
        stripped = line.strip()
        if not stripped or stripped.startswith(("#", "!")):
            continue
        if "=" in line:
            key, value = line.split("=", 1)
            props[key.strip()] = value.strip()
    return props


def update_gradle_properties(path: Path, full_version: str) -> bool:
    raw = path.read_bytes()
    eol = b"\r\n" if b"\r\n" in raw else b"\n"
    text = raw.decode("utf-8")
    had_trailing_newline = text.endswith(("\n", "\r"))
    lines = text.splitlines()
    matches = [i for i, line in enumerate(lines) if re.match(r"^\s*mod_version\s*=", line)]
    if len(matches) != 1:
        raise ValueError(f"{path} 中必须存在唯一的 mod_version= 配置项，实际匹配 {len(matches)} 处")
    idx = matches[0]
    new_line = f"mod_version={full_version}"
    changed = lines[idx] != new_line
    lines[idx] = new_line
    if changed:
        rebuilt = eol.join(line.encode("utf-8") for line in lines)
        if had_trailing_newline:
            rebuilt += eol
        path.write_bytes(rebuilt)
    return changed


def list_git_tags(repo_root: Path) -> list[str]:
    result = subprocess.run(
        ["git", "-C", str(repo_root), "tag", "--list"],
        capture_output=True,
        text=True,
        encoding="utf-8",
        errors="replace",
        check=True,
    )
    return [line.strip() for line in result.stdout.splitlines() if line.strip()]


def find_handwritten_notes(repo_root: Path, full_version: str, core_version: str) -> Path | None:
    for candidate in (
        f"release-notes-{full_version}.zh-CN.md",
        f"release-notes-{core_version}.zh-CN.md",
    ):
        path = repo_root / candidate
        if path.is_file():
            return path
    return None


def extract_markdown_title(path: Path) -> str | None:
    for line in path.read_text(encoding="utf-8").splitlines():
        stripped = line.strip()
        if not stripped:
            continue
        if stripped.startswith("# "):
            return stripped[2:].strip()
        return None
    return None


def bump_core(base: tuple[int, int, int], mode: str) -> tuple[int, int, int]:
    major, minor, patch = base
    if mode == "patch":
        return major, minor, patch + 1
    if mode == "minor":
        return major, minor + 1, 0
    if mode == "major":
        return major + 1, 0, 0
    if mode == "none":
        return major, minor, patch
    raise ValueError(f"不支持的递增方式 '{mode}': 仅支持 patch / minor / major / none")


def resolve_release_plan(
    *,
    repo_root: Path = ROOT,
    bump: str = "patch",
    version: str = "",
    suffix: str = "inside",
    prerelease: str = "auto",
    title_summary: str = "",
    existing_tags: list[str] | None = None,
) -> ReleasePlan:
    props_path = repo_root / "gradle.properties"
    props = read_gradle_properties(props_path)
    mod_version = props.get("mod_version", "")
    mc_version = props.get("minecraft_version", "1.20.1")
    forge_version = props.get("forge_version") or props.get("neo_version") or "1.20.1-47.4.28"

    gradle_core = parse_semver_core(mod_version)
    if gradle_core is None:
        raise ValueError(f"gradle.properties 中的 mod_version '{mod_version}' 不是合法的三段式版本")

    tags = list(existing_tags) if existing_tags is not None else list_git_tags(repo_root)
    parsed_tags = [(parse_semver_key(t), t) for t in tags]
    valid_tags = [(key, t) for key, t in parsed_tags if key is not None]

    candidates = [gradle_core] + [key[0] for key, _ in valid_tags]
    base_core = max(candidates)
    base_version = f"{base_core[0]}.{base_core[1]}.{base_core[2]}"

    explicit = (version or "").strip()
    if explicit:
        match = SEMVER_CORE_STRICT_RE.fullmatch(explicit)
        if not match:
            raise ValueError(f"手动版本号 '{explicit}' 必须是三段式数字格式（如 0.8.0）")
        next_core = (int(match.group(1)), int(match.group(2)), int(match.group(3)))
    else:
        next_core = bump_core(base_core, (bump or "patch").strip())

    norm_suffix = normalize_suffix(suffix)
    core_version = f"{next_core[0]}.{next_core[1]}.{next_core[2]}"
    full_version = f"{core_version}-{norm_suffix}" if norm_suffix else core_version
    tag = f"v{full_version}"

    if tag in set(tags):
        raise ValueError(f"目标发布 Tag '{tag}' 已存在，请调整递增方式、版本号或后缀")

    prerelease_mode = (prerelease or "auto").strip().lower()
    if prerelease_mode == "auto":
        is_prerelease = bool(norm_suffix)
    elif prerelease_mode == "true":
        is_prerelease = True
    elif prerelease_mode == "false":
        is_prerelease = False
    else:
        raise ValueError(f"无效的 prerelease 选项 '{prerelease}': 仅支持 auto / true / false")

    lower_tags = [(key, t) for key, t in valid_tags if t != tag and key[0] < next_core]
    other_tags = [(key, t) for key, t in valid_tags if t != tag]
    if lower_tags:
        previous_tag = max(lower_tags, key=lambda item: item[0])[1]
    elif other_tags:
        previous_tag = max(other_tags, key=lambda item: item[0])[1]
    else:
        previous_tag = ""

    kind_label = "预发布版" if is_prerelease else "正式版"
    summary_text = (title_summary or "").strip()
    handwritten = find_handwritten_notes(repo_root, full_version, core_version)
    if summary_text:
        release_title = f"{full_version} {kind_label}：{summary_text}"
    elif handwritten is not None:
        extracted = extract_markdown_title(handwritten)
        release_title = extracted or f"{full_version} {kind_label}"
    else:
        release_title = f"{full_version} {kind_label}"

    return ReleasePlan(
        base_version=base_version,
        core_version=core_version,
        suffix=norm_suffix,
        full_version=full_version,
        tag=tag,
        previous_tag=previous_tag,
        is_prerelease=is_prerelease,
        release_title=release_title,
        minecraft_version=mc_version,
        forge_version=forge_version,
    )


def collect_commits(repo_root: Path, previous_tag: str, head_ref: str = "HEAD") -> list[tuple[str, str]]:
    rev_range = f"{previous_tag}..{head_ref}" if previous_tag else head_ref
    cmd = ["git", "-C", str(repo_root), "log", rev_range, "--no-merges", "--format=%H%x1f%s"]
    if not previous_tag:
        cmd.extend(["-n", "30"])
    result = subprocess.run(cmd, capture_output=True, text=True, encoding="utf-8", errors="replace", check=True)
    commits: list[tuple[str, str]] = []
    for line in result.stdout.splitlines():
        if "\x1f" not in line:
            continue
        sha, subject = line.split("\x1f", 1)
        subject = subject.strip()
        if not subject or AUTO_RELEASE_SUBJECT_RE.match(subject):
            continue
        commits.append((sha.strip(), subject))
    return commits


def classify_commit(subject: str) -> str:
    lower = subject.lower()
    if re.match(r"^(?:feat|feature)(?:\([^)]*\))?:", lower):
        return "features"
    if re.match(r"^fix(?:\([^)]*\))?:", lower):
        return "fixes"
    if re.match(r"^docs(?:\([^)]*\))?:", lower):
        return "docs"
    if re.match(r"^(?:perf|refactor|chore|ci|build|test)(?:\([^)]*\))?:", lower):
        return "maintenance"
    if any(k in subject for k in ("新增", "添加", "支持")):
        return "features"
    if any(k in subject for k in ("修复", "修正", "解决")):
        return "fixes"
    if any(k in subject for k in ("文档", "说明", "更新日志")) or "readme" in lower:
        return "docs"
    if any(k in subject for k in ("优化", "清理", "重构", "工作流")):
        return "maintenance"
    return "other"


def generate_release_notes(
    plan: ReleasePlan,
    *,
    repo_root: Path = ROOT,
    custom_notes: str = "",
    repository: str = "",
    commits: list[tuple[str, str]] | None = None,
) -> str:
    extra = (custom_notes or "").strip()
    handwritten = find_handwritten_notes(repo_root, plan.full_version, plan.core_version)
    if handwritten is not None:
        base_text = handwritten.read_text(encoding="utf-8").replace("\r\n", "\n").rstrip()
        if not extra:
            return base_text + "\n"
        lines = base_text.splitlines()
        highlight = f"## 本次发布摘要\n\n{extra}"
        if lines and lines[0].startswith("# "):
            rest = "\n".join(lines[1:]).lstrip("\n")
            return f"{lines[0]}\n\n{highlight}\n\n{rest}".rstrip() + "\n"
        return f"{highlight}\n\n{base_text}".rstrip() + "\n"

    commit_list = commits if commits is not None else collect_commits(repo_root, plan.previous_tag)
    groups: dict[str, list[tuple[str, str]]] = {
        "features": [],
        "fixes": [],
        "maintenance": [],
        "docs": [],
        "other": [],
    }
    for sha, subject in commit_list:
        clean_subject = subject.strip()
        if not clean_subject or AUTO_RELEASE_SUBJECT_RE.match(clean_subject):
            continue
        groups[classify_commit(clean_subject)].append((sha, clean_subject))

    kind_text = "Pre-release（预发布版）" if plan.is_prerelease else "正式版"
    loader_ver = plan.forge_version.removeprefix(f"{plan.minecraft_version}-")
    sections = [
        f"# {plan.release_title}",
        "",
        f"面向 **Minecraft {plan.minecraft_version} / Forge {loader_ver} / Java 17**，发布类型为 **{kind_text}**。",
    ]
    if extra:
        sections.extend(["", "## 更新亮点", "", extra])

    group_titles = [
        ("features", "### 新功能"),
        ("fixes", "### 问题修复"),
        ("maintenance", "### 优化与维护"),
        ("docs", "### 文档与说明"),
        ("other", "### 其他变更"),
    ]
    change_blocks: list[str] = []
    for key, heading in group_titles:
        items = groups[key]
        if not items:
            continue
        # Prioritize Chinese commit summaries while preserving chronological stability within each tier.
        ordered = sorted(items, key=lambda pair: 0 if HAS_CJK_RE.search(pair[1]) else 1)
        change_blocks.append(heading)
        change_blocks.append("")
        for sha, subject in ordered:
            short = sha[:7]
            change_blocks.append(f"- {subject} (`{short}`)")
        change_blocks.append("")

    sections.extend(["", "## 中文更新内容"])
    if change_blocks:
        sections.extend(["", *change_blocks[:-1]])
    else:
        sections.extend(["", "- 本次发布基于当前主线代码构建并通过全量离线校验。"])

    jar_name = f"MFQM-forge-{plan.minecraft_version}-{plan.full_version}.jar"
    sections.extend(
        [
            "",
            "## 下载与安装",
            "",
            f"- 下载 `{jar_name}` 放入游戏实例 `mods/` 目录，移除旧版 MFQM（请勿多版本并存）。",
            "- 联机时客户端与服务端建议使用同版本 MFQM；可选外部兼容模组未打入本 JAR。",
            f"- 附件包含模组安装包（`{jar_name}`）与 SHA-256 校验清单（`SHA256SUMS-{plan.full_version}.txt`）；完整 MIT 源码可直接通过 GitHub Release 自动提供的 Source code 下载。",
        ]
    )
    if repository and plan.previous_tag:
        sections.extend(
            [
                "",
                f"完整代码对比：[`{plan.previous_tag}...{plan.tag}`](https://github.com/{repository}/compare/{plan.previous_tag}...{plan.tag})",
            ]
        )

    return "\n".join(sections).rstrip() + "\n"


def compute_checksums(files: list[Path]) -> str:
    lines: list[str] = []
    for path in files:
        if not path.is_file():
            raise FileNotFoundError(f"找不到待校验文件: {path}")
        digest = hashlib.sha256(path.read_bytes()).hexdigest()
        lines.append(f"{digest}  {path.name}")
    return "\n".join(lines) + "\n"


def write_github_outputs(output_path: Path, values: dict[str, str]) -> None:
    delimiter = f"MFQM_EOF_{uuid.uuid4().hex}"
    chunks: list[str] = []
    for key, value in values.items():
        chunks.append(f"{key}<<{delimiter}\n{value}\n{delimiter}\n")
    with output_path.open("a", encoding="utf-8", newline="\n") as handle:
        handle.writelines(chunks)


def env_or(cli_value: str | None, env_name: str, default: str = "") -> str:
    if cli_value is not None:
        return cli_value
    return os.environ.get(env_name, default)


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    sub = parser.add_subparsers(dest="command", required=True)

    p_plan = sub.add_parser("plan", help="Resolve next semantic version, tag, and prerelease flags")
    p_plan.add_argument("--repo-root", type=Path, default=ROOT)
    p_plan.add_argument("--bump", default=None)
    p_plan.add_argument("--version", default=None)
    p_plan.add_argument("--suffix", default=None)
    p_plan.add_argument("--prerelease", default=None)
    p_plan.add_argument("--title-summary", default=None)
    p_plan.add_argument("--github-output", type=Path, default=None)

    p_bump = sub.add_parser("bump-gradle", help="Update mod_version in gradle.properties preserving EOL")
    p_bump.add_argument("--file", type=Path, default=ROOT / "gradle.properties")
    p_bump.add_argument("--version", required=True)

    p_notes = sub.add_parser("notes", help="Generate Chinese-first release notes markdown")
    p_notes.add_argument("--repo-root", type=Path, default=ROOT)
    p_notes.add_argument("--bump", default=None)
    p_notes.add_argument("--version", default=None)
    p_notes.add_argument("--suffix", default=None)
    p_notes.add_argument("--prerelease", default=None)
    p_notes.add_argument("--title-summary", default=None)
    p_notes.add_argument("--notes", default=None)
    p_notes.add_argument("--repository", default=None)
    p_notes.add_argument("--output", type=Path, default=None)

    p_sum = sub.add_parser("checksums", help="Write SHA256SUMS manifest for release assets")
    p_sum.add_argument("--output", type=Path, required=True)
    p_sum.add_argument("files", nargs="+", type=Path)

    args = parser.parse_args(argv)

    if args.command == "plan":
        plan = resolve_release_plan(
            repo_root=args.repo_root,
            bump=env_or(args.bump, "RELEASE_BUMP", "patch"),
            version=env_or(args.version, "RELEASE_VERSION", ""),
            suffix=env_or(args.suffix, "RELEASE_SUFFIX", "inside"),
            prerelease=env_or(args.prerelease, "RELEASE_PRERELEASE", "auto"),
            title_summary=env_or(args.title_summary, "RELEASE_TITLE_SUMMARY", ""),
        )
        data = plan.as_dict()
        if args.github_output is not None:
            write_github_outputs(args.github_output, data)
        for key, value in data.items():
            print(f"{key}={value}")
        return 0

    if args.command == "bump-gradle":
        changed = update_gradle_properties(args.file, args.version.strip())
        print(f"gradle.properties mod_version={args.version.strip()} changed={changed}")
        return 0

    if args.command == "notes":
        plan = resolve_release_plan(
            repo_root=args.repo_root,
            bump=env_or(args.bump, "RELEASE_BUMP", "patch"),
            version=env_or(args.version, "RELEASE_VERSION", ""),
            suffix=env_or(args.suffix, "RELEASE_SUFFIX", "inside"),
            prerelease=env_or(args.prerelease, "RELEASE_PRERELEASE", "auto"),
            title_summary=env_or(args.title_summary, "RELEASE_TITLE_SUMMARY", ""),
        )
        markdown = generate_release_notes(
            plan,
            repo_root=args.repo_root,
            custom_notes=env_or(args.notes, "RELEASE_NOTES", ""),
            repository=env_or(args.repository, "GITHUB_REPOSITORY", ""),
        )
        if args.output is not None:
            args.output.parent.mkdir(parents=True, exist_ok=True)
            args.output.write_text(markdown, encoding="utf-8", newline="\n")
        else:
            sys.stdout.write(markdown)
        return 0

    if args.command == "checksums":
        content = compute_checksums(args.files)
        args.output.parent.mkdir(parents=True, exist_ok=True)
        args.output.write_text(content, encoding="utf-8", newline="\n")
        return 0

    return 1


if __name__ == "__main__":
    sys.stdout.reconfigure(encoding="utf-8", errors="replace")
    raise SystemExit(main())
