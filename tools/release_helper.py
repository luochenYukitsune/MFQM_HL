"""Release versioning, gradle.properties sync, Chinese-first release notes, and SHA-256 helpers."""

from __future__ import annotations

import argparse
import hashlib
import os
import re
import subprocess
import sys
import tempfile
import time
import uuid
from dataclasses import dataclass
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]

SEMVER_ANY_RE = re.compile(r"^v?(\d+)\.(\d+)\.(\d+)(?:-([A-Za-z][A-Za-z0-9.-]*))?$")
SEMVER_CORE_STRICT_RE = re.compile(r"^(\d+)\.(\d+)\.(\d+)$")
SUFFIX_RE = re.compile(r"^[A-Za-z][A-Za-z0-9.-]*$")
HAS_CJK_RE = re.compile(r"[\u4e00-\u9fff]")
AUTO_RELEASE_SUBJECT_RE = re.compile(r"^release:\s*准备\s+\S+", re.I)
MAIN_REF = "refs/heads/main"
FORGE_REF = "refs/heads/1.20.1-forge"
BOT_NAME = "github-actions[bot]"
BOT_EMAIL = "41898282+github-actions[bot]@users.noreply.github.com"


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
    neo_version: str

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
            "neo_version": self.neo_version,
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
    if not SUFFIX_RE.fullmatch(text) or ".." in text or text.endswith((".", "-", ".lock")):
        raise ValueError(
            f"无效的字母后缀 '{raw}': 必须以字母开头，仅含字母、数字、'.' 或 '-'，且不能包含 '..' 或以 '.'、'-'、'.lock' 结尾"
        )
    return text


def read_gradle_properties(path: Path) -> dict[str, str]:
    return parse_gradle_properties(path.read_text(encoding="utf-8-sig"))


def parse_gradle_properties(text: str) -> dict[str, str]:
    props: dict[str, str] = {}
    for line in text.splitlines():
        stripped = line.strip()
        if not stripped or stripped.startswith(("#", "!")):
            continue
        if "=" in line:
            key, value = line.split("=", 1)
            props[key.strip()] = value.strip()
    return props


def versioned_properties(raw: bytes, full_version: str) -> bytes:
    rebuilt, count = re.subn(
        rb"^((?:\xef\xbb\xbf)?[ \t]*mod_version[ \t]*=[ \t]*)[^\r\n]*",
        lambda match: match[1] + full_version.encode("utf-8"),
        raw,
        flags=re.MULTILINE,
    )
    if count != 1:
        raise ValueError(f"gradle.properties 中必须存在唯一的 mod_version= 配置项，实际匹配 {count} 处")
    return rebuilt


def update_gradle_properties(path: Path, full_version: str) -> bool:
    raw = path.read_bytes()
    updated = versioned_properties(raw, full_version)
    if updated != raw:
        path.write_bytes(updated)
    return updated != raw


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
    forge_props: dict[str, str] | None = None,
    comparison_tags: list[str] | None = None,
) -> ReleasePlan:
    props_path = repo_root / "gradle.properties"
    props = read_gradle_properties(props_path)
    mod_version = props.get("mod_version", "")
    mc_version = props.get("minecraft_version", "1.21.11")
    neo_version = props.get("neo_version", "21.11.45")

    gradle_core = parse_semver_core(mod_version)
    if gradle_core is None:
        raise ValueError(f"gradle.properties 中的 mod_version '{mod_version}' 不是合法的三段式版本")

    tags = list(existing_tags) if existing_tags is not None else list_git_tags(repo_root)
    parsed_tags = [(parse_semver_key(t), t) for t in tags]
    valid_tags = [(key, t) for key, t in parsed_tags if key is not None]

    candidates = [gradle_core] + [key[0] for key, _ in valid_tags]
    if forge_props is not None:
        forge_core = parse_semver_core(forge_props.get("mod_version", ""))
        if forge_core is None:
            raise ValueError("Forge 的 gradle.properties 中的 mod_version 不是合法的三段式版本")
        candidates.append(forge_core)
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

    reachable = set(comparison_tags) if comparison_tags is not None else set(tags)
    other_tags = [(key, t) for key, t in valid_tags if t in reachable and t != tag]
    lower_tags = [(key, t) for key, t in other_tags if key[0] < next_core]
    if lower_tags:
        previous_tag = max(lower_tags, key=lambda item: item[0])[1]
    elif other_tags:
        previous_tag = max(other_tags, key=lambda item: item[0])[1]
    else:
        previous_tag = ""

    kind_label = "预发布版" if is_prerelease else "正式版"
    summary_text = " ".join((title_summary or "").split())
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
        neo_version=neo_version,
    )


def collect_commits(repo_root: Path, previous_tag: str, head_ref: str = "HEAD") -> list[tuple[str, str]]:
    rev_range = f"refs/tags/{previous_tag}..{head_ref}" if previous_tag else head_ref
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
    dual_platform: bool = False,
) -> str:
    extra = (custom_notes or "").replace("\r\n", "\n").replace("\r", "\n").strip()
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
    platforms = f"Minecraft {plan.minecraft_version} / NeoForge {plan.neo_version} / Java 21"
    if dual_platform:
        platforms += "；Minecraft 1.20.1 / Forge / Java 17"
    sections = [f"# {plan.release_title}", "", f"面向 **{platforms}**，发布类型为 **{kind_text}**。"]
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

    if not dual_platform:
        jar_name = f"MFQM-neoforge-{plan.minecraft_version}-{plan.full_version}.jar"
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


def dual_release_notes(plan: ReleasePlan, repo_root: Path, notes: str, repository: str,
                       main_sha: str, forge_sha: str) -> str:
    body = generate_release_notes(plan, repo_root=repo_root, custom_notes=notes,
                                  repository=repository, dual_platform=True)
    main_link = f"[`{main_sha}`](https://github.com/{repository}/commit/{main_sha})"
    forge_link = f"[`{forge_sha}`](https://github.com/{repository}/commit/{forge_sha})"
    return body.rstrip() + f"""

## 本次双平台发布：下载与源码

- Minecraft 1.21.11 / NeoForge / Java 21：`MFQM-neoforge-1.21.11-{plan.full_version}.jar`，构建源码 `main` {main_link}。
- Minecraft 1.20.1 / Forge / Java 17：`MFQM-forge-1.20.1-{plan.full_version}.jar`，构建源码 `1.20.1-forge` {forge_link}。
- 按游戏版本和加载器二选一放入 `mods/`，移除旧 MFQM；联机两端使用相同平台和版本。`SHA256SUMS-{plan.full_version}.txt` 校验两份 JAR。
- GitHub 自动生成的 **Source code** 归档仅对应 `main` 上的 `{plan.tag}`，不含 Forge 源码；Forge 源码请使用上方的固定提交链接。
"""


def git(repo_root: Path, *args: str, data: bytes | None = None,
        env: dict[str, str] | None = None) -> bytes:
    result = subprocess.run(["git", "-C", str(repo_root), *args], input=data, capture_output=True, env=env)
    if result.returncode:
        raise RuntimeError(f"git {args[0]} 失败：{result.stderr.decode('utf-8', errors='replace').strip()}")
    return result.stdout


def sync_commit(repo_root: Path, source: str, version: str, env: dict[str, str]) -> str:
    """Create at most one fast-forward commit from the exact source, changing only one blob."""
    entry = git(repo_root, "ls-tree", source, "--", "gradle.properties").split()
    if len(entry) != 4 or entry[0] not in (b"100644", b"100755") or entry[1] != b"blob":
        raise ValueError(f"{source} 缺少普通文件 gradle.properties")
    raw = git(repo_root, "cat-file", "blob", entry[2].decode("ascii"))
    updated = versioned_properties(raw, version)
    if raw == updated:
        return source
    with tempfile.TemporaryDirectory(dir=repo_root) as scratch:
        index_env = env | {"GIT_INDEX_FILE": str(Path(scratch) / "index")}
        blob = git(repo_root, "hash-object", "-w", "--stdin", data=updated).decode().strip()
        git(repo_root, "read-tree", source, env=index_env)
        git(repo_root, "update-index", "--cacheinfo", f"{entry[0].decode()},{blob},gradle.properties", env=index_env)
        tree = git(repo_root, "write-tree", env=index_env).decode().strip()
    return git(repo_root, "-c", "commit.gpgsign=false", "commit-tree", tree, "-p", source,
               data=f"release: 准备 {version}\n".encode(), env=env).decode().strip()


def claim_release_refs(repo_root: Path, main_sha: str, forge_sha: str, version: str, *,
                       sync: bool, timestamp: int, owner: str, checksum: str,
                       existing_release: bool) -> tuple[str, str]:
    """Create an exact, retryable tag claim, optionally advancing both trunks without rewriting."""
    if not all(re.fullmatch(r"[0-9a-f]{40}", sha) for sha in (main_sha, forge_sha)):
        raise ValueError("构建源码必须使用完整提交 SHA")
    if not SEMVER_ANY_RE.fullmatch(version) or version.startswith("v"):
        raise ValueError("无效的发布版本")
    if not re.fullmatch(r"[0-9]+", owner) or not re.fullmatch(r"[0-9a-f]{64}", checksum):
        raise ValueError("缺少发布 run ID 或校验清单摘要")

    date = f"@{timestamp} +0000"
    env = os.environ | {
        "GIT_AUTHOR_NAME": BOT_NAME, "GIT_AUTHOR_EMAIL": BOT_EMAIL, "GIT_AUTHOR_DATE": date,
        "GIT_COMMITTER_NAME": BOT_NAME, "GIT_COMMITTER_EMAIL": BOT_EMAIL, "GIT_COMMITTER_DATE": date,
    }
    main_target = sync_commit(repo_root, main_sha, version, env) if sync else main_sha
    forge_target = sync_commit(repo_root, forge_sha, version, env) if sync else forge_sha
    tag = f"v{version}"
    tag_ref = f"refs/tags/{tag}"
    annotation = (
        f"object {main_target}\ntype commit\ntag {tag}\n"
        f"tagger {BOT_NAME} <{BOT_EMAIL}> {timestamp} +0000\n\n"
        f"MFQM {version}\n\nRelease run: {owner}\n"
        f"main: {main_sha} -> {main_target}\n1.20.1-forge: {forge_sha} -> {forge_target}\n"
        f"Sync version: {sync}\nSHA256SUMS digest: {checksum}\n"
    )
    tag_object = git(repo_root, "mktag", data=annotation.encode()).decode().strip()
    ls_remote = git(repo_root, "ls-remote", "--refs", "origin", MAIN_REF, FORGE_REF, tag_ref).decode()
    remote = dict(line.split("\t")[::-1] for line in ls_remote.splitlines())
    if remote.get(tag_ref) == tag_object:
        return tag_object, main_target  # This exact run and asset set already claimed the tag.
    if tag_ref in remote or existing_release:
        raise ValueError(f"{tag} 已被其他发布占用；不会覆盖 Tag 或 Release")
    if remote.get(MAIN_REF) != main_sha or remote.get(FORGE_REF) != forge_sha:
        raise ValueError("至少一条远端主线已偏离计划中的 SHA；请重新触发发布")

    # Exact leases are compare-and-swap guards, not permission to rewrite: every
    # branch target above is either its expected source or a direct child of it.
    push_args = ["--no-follow-tags"]
    leases = [f"--force-with-lease={tag_ref}:"]
    refspecs = [f"{tag_object}:{tag_ref}"]
    if sync:
        push_args.append("--atomic")
        leases.extend((f"--force-with-lease={MAIN_REF}:{main_sha}", f"--force-with-lease={FORGE_REF}:{forge_sha}"))
        refspecs.extend((f"{main_target}:{MAIN_REF}", f"{forge_target}:{FORGE_REF}"))
    git(repo_root, "push", *push_args, *leases, "origin", *refspecs)
    return tag_object, main_target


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
    p_plan.add_argument("--forge-sha", help="Resolve Forge properties from this pinned commit")
    p_plan.add_argument("--release-dir", type=Path, help="Write dual-platform notes and publication metadata")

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

    p_refs = sub.add_parser("claim-refs", help="Claim the version atomically after both build gates")
    p_refs.add_argument("--main-sha", required=True)
    p_refs.add_argument("--forge-sha", required=True)
    p_refs.add_argument("--version", required=True)
    p_refs.add_argument("--timestamp", type=int, required=True)
    p_refs.add_argument("--run-id", required=True)
    p_refs.add_argument("--checksum", required=True)
    p_refs.add_argument("--sync", action="store_true")
    p_refs.add_argument("--existing-release", action="store_true")

    args = parser.parse_args(argv)

    if args.command == "plan":
        forge_props = None
        comparison_tags = None
        if args.forge_sha:
            if not re.fullmatch(r"[0-9a-f]{40}", args.forge_sha):
                raise ValueError("Forge 源码必须使用完整提交 SHA")
            forge_raw = git(args.repo_root, "show", f"{args.forge_sha}:gradle.properties")
            forge_props = parse_gradle_properties(forge_raw.decode("utf-8-sig"))
            main_props = read_gradle_properties(args.repo_root / "gradle.properties")
            if main_props.get("minecraft_version") != "1.21.11" or forge_props.get("minecraft_version") != "1.20.1":
                raise ValueError("固定源码与发布矩阵的 Minecraft 版本不符")
            comparison_tags = git(args.repo_root, "tag", "--merged", "HEAD").decode("utf-8").splitlines()
        plan = resolve_release_plan(
            repo_root=args.repo_root,
            bump=env_or(args.bump, "RELEASE_BUMP", "patch"),
            version=env_or(args.version, "RELEASE_VERSION", ""),
            suffix=env_or(args.suffix, "RELEASE_SUFFIX", "inside"),
            prerelease=env_or(args.prerelease, "RELEASE_PRERELEASE", "auto"),
            title_summary=env_or(args.title_summary, "RELEASE_TITLE_SUMMARY", ""),
            forge_props=forge_props,
            comparison_tags=comparison_tags,
        )
        data = plan.as_dict()
        if args.release_dir is not None:
            if not args.forge_sha:
                parser.error("--release-dir requires --forge-sha")
            main_sha = git(args.repo_root, "rev-parse", "HEAD").decode().strip()
            markdown = dual_release_notes(plan, args.repo_root, os.environ.get("RELEASE_NOTES", ""),
                                          os.environ["GITHUB_REPOSITORY"], main_sha, args.forge_sha)
            args.release_dir.mkdir(parents=True, exist_ok=True)
            for name, value in {
                "release-notes.md": markdown,
                "title.txt": plan.release_title,
                "prerelease.txt": data["is_prerelease"],
                "timestamp.txt": str(int(time.time())),
            }.items():
                (args.release_dir / name).write_text(value, encoding="utf-8", newline="\n")
        if args.github_output is not None:
            write_github_outputs(args.github_output, {"full_version": plan.full_version} if args.release_dir else data)
        for key, value in data.items():
            if key != "release_title" or args.release_dir is None:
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

    if args.command == "claim-refs":
        print(*claim_release_refs(ROOT, args.main_sha, args.forge_sha, args.version, sync=args.sync,
                                  timestamp=args.timestamp, owner=args.run_id, checksum=args.checksum,
                                  existing_release=args.existing_release))
        return 0

    return 1


if __name__ == "__main__":
    sys.stdout.reconfigure(encoding="utf-8", errors="replace")
    raise SystemExit(main())
