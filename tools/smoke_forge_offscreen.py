"""Verify the shipped Forge JAR and FirstPersonModel under a private Linux Xvfb."""
import argparse
from concurrent.futures import ThreadPoolExecutor
import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import sys
from urllib.request import Request, urlopen
import uuid
from zipfile import ZipFile

from smoke_installed_client import ROOT, java_argument, sha256, workspace_path

MINECRAFT = "1.20.1"
FORGE = "1.20.1-47.4.28"
MAVEN = "https://maven.minecraftforge.net/releases/net/minecraftforge/forge/"
MOJANG_VERSION = "da2429a8f122eb71e48cf7f70a996536fba55088"
INSTALLER_SHA1 = "585dd6071897becaed3b09bff4c3d9559e0cbc75"
FPM = "firstperson-forge-2.7.3-mc1.20.1.jar"
FPM_URL = f"https://cdn.modrinth.com/data/H5XMjpHi/versions/kxFDUOmS/{FPM}"
FPM_SHA256 = "94441e7d294a51dc48754b7cd0f8780df38bb5c326feb46c2b88d2052fde42da"


def digest(path, algorithm):
    with path.open("rb") as stream:
        return hashlib.file_digest(stream, algorithm).hexdigest()


def fetch(path, url, expected, algorithm="sha1"):
    if path.is_file() and digest(path, algorithm) == expected:
        return
    path.parent.mkdir(parents=True, exist_ok=True)
    partial = path.with_suffix(path.suffix + ".part")
    # Forge's public repository rejects Python's generic urllib user agent.
    request = Request(url, headers={"User-Agent": "MFQM-Forge-Offscreen-CI/1.0"})
    try:
        with urlopen(request, timeout=60) as source, partial.open("wb") as target:
            shutil.copyfileobj(source, target)
        if digest(partial, algorithm) != expected:
            raise ValueError(f"Unexpected {algorithm} for {path.name}")
        partial.replace(path)
    finally:
        partial.unlink(missing_ok=True)


def applies(entry, quickplay=False):
    rules = entry.get("rules")
    if rules is None:
        return True
    allowed = False
    enabled = {"is_quick_play_singleplayer"} if quickplay else set()
    for rule in rules:
        system = rule.get("os", {})
        if (system.get("name", "linux") == "linux"
                and re.fullmatch(system.get("arch", ".*"), "amd64")
                and re.search(system.get("version", ".*"), os.uname().release)
                and all((key in enabled) == value for key, value in rule.get("features", {}).items())):
            allowed = rule["action"] == "allow"
    return allowed


def expand(entries, values, quickplay=False):
    for entry in entries:
        if isinstance(entry, dict):
            if not applies(entry, quickplay):
                continue
            entry = entry["value"]
        for token in ([entry] if isinstance(entry, str) else entry):
            yield re.sub(r"\$\{([^}]+)}", lambda match: values[match[1]], token)


def prepare_runtime(game, jar, java):
    install = game / "minecraft"
    client_dir = install / "versions" / MINECRAFT
    version_id = f"{MINECRAFT}-forge-{FORGE.split('-', 1)[1]}"
    installer_name = f"forge-{FORGE}-installer.jar"
    manifest = client_dir / f"{MINECRAFT}.json"
    fetch(manifest, f"https://piston-meta.mojang.com/v1/packages/{MOJANG_VERSION}/{manifest.name}",
          MOJANG_VERSION)
    vanilla = json.loads(manifest.read_text(encoding="utf-8"))
    vanilla_jar = client_dir / f"{MINECRAFT}.jar"
    client = vanilla["downloads"]["client"]
    fetch(vanilla_jar, client["url"], client["sha1"])
    assets = vanilla["assetIndex"]
    asset_root = install / "assets"
    index = asset_root / "indexes" / f"{assets['id']}.json"
    fetch(index, assets["url"], assets["sha1"])

    installer = game / installer_name
    fetch(installer, f"{MAVEN}{FORGE}/{installer_name}", INSTALLER_SHA1)
    (install / "launcher_profiles.json").write_text('{"profiles":{}}\n', encoding="utf-8")
    subprocess.run([java, "-Djava.awt.headless=true", "-jar", str(installer),
                    "--installClient", str(install)], cwd=game, check=True, timeout=420)
    profile = json.loads((install / "versions" / version_id / f"{version_id}.json").read_text(encoding="utf-8"))
    libraries = install / "libraries"
    with ZipFile(installer) as archive:
        data = json.loads(archive.read("install_profile.json"))["data"]
    patched = libraries / f"net/minecraftforge/forge/{FORGE}/forge-{FORGE}-client.jar"
    if digest(patched, "sha1") != data["PATCHED_SHA"]["client"].strip("'"):
        raise ValueError("Patched Forge client does not match the official installation SHA-1")

    artifacts = {}
    for library in vanilla["libraries"] + profile["libraries"]:
        if applies(library):
            group, artifact, _, *classifier = library["name"].split(":")
            spec = library["downloads"]["artifact"]
            artifacts[group, artifact, tuple(classifier)] = spec

    def get_library(spec):
        target = libraries / spec["path"]
        fetch(target, spec["url"], spec["sha1"])
        return target

    with ThreadPoolExecutor(max_workers=min(os.cpu_count() or 1, 8)) as executor:
        classpath = list(executor.map(get_library, artifacts.values()))

    def get_asset(hash_value):
        relative = f"{hash_value[:2]}/{hash_value}"
        fetch(asset_root / "objects" / relative,
              f"https://resources.download.minecraft.net/{relative}", hash_value)

    objects = {entry["hash"] for entry in json.loads(index.read_text(encoding="utf-8"))["objects"].values()}
    with ThreadPoolExecutor(max_workers=min((os.cpu_count() or 1) * 4, 16)) as executor:
        for _ in executor.map(get_asset, sorted(objects)):
            pass
    # Forge's ignore list names the launcher-version JAR rather than the parent.
    version_jar = install / "versions" / version_id / f"{version_id}.jar"
    shutil.copyfile(vanilla_jar, version_jar)
    classpath.append(version_jar)
    logging = game / "log4j2.xml"
    with ZipFile(next(path for path in classpath if path.name.startswith("fmlloader-"))) as archive:
        logging.write_bytes(archive.read("log4j2.xml"))
    natives = game / "natives"
    natives.mkdir(exist_ok=True)
    name = "Player"
    values = {
        "version_name": version_id, "library_directory": str(libraries),
        "classpath_separator": os.pathsep, "natives_directory": str(natives),
        "launcher_name": "mfqm-offscreen", "launcher_version": "1",
        "auth_player_name": name, "game_directory": ".", "assets_root": str(asset_root),
        "assets_index_name": assets["id"], "auth_uuid": uuid.UUID(
            bytes=hashlib.md5(f"OfflinePlayer:{name}".encode()).digest(), version=3).hex,
        "auth_access_token": "0", "clientid": "", "auth_xuid": "",
        "user_type": "legacy", "version_type": "release",
        "quickPlaySingleplayer": "mfqm-port-checks",
    }
    vanilla_vm = vanilla["arguments"]["jvm"]
    if vanilla_vm[-2:] != ["-cp", "${classpath}"]:
        raise ValueError("Unexpected vanilla classpath arguments")
    vm = [*expand(vanilla_vm[:-2] + profile["arguments"]["jvm"], values),
          f"-Dlog4j2.configurationFile={logging.as_uri()}", "-Djava.awt.headless=true"]
    program = [profile["mainClass"], *expand(profile["arguments"]["game"] + vanilla["arguments"]["game"],
                                             values, quickplay=True),
               "--mixin.config", "mfqm.mixins.json"]
    vmfile, argsfile = game / "vm.args", game / "game.args"
    for path, tokens in ((vmfile, vm), (argsfile, program)):
        # validate_runtime expects the fixed main class on the first line without quotes.
        path.write_text("\n".join(java_argument(arg) if not arg or re.search(r'[\s"#\\]', arg) else arg
                                  for arg in tokens) + "\n", encoding="utf-8")
    runtime = game / "installed-client-runtime.json"
    runtime.write_text(json.dumps({
        "classpath": list(map(str, classpath)), "javaExecutable": java,
        "vmArgsFile": str(vmfile), "programArgsFile": str(argsfile), "jar": str(jar),
    }), encoding="utf-8")
    print(f"Prepared official {version_id} (forgeclient), MFQM SHA-256 {sha256(jar)}.", flush=True)
    return runtime


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("jar", type=Path)
    args = parser.parse_args()
    if sys.platform != "linux" or os.uname().machine != "x86_64":
        parser.error("Linux x86_64 with Xvfb is required; a desktop fallback is not supported")
    xvfb = shutil.which("xvfb-run")
    if not xvfb or not shutil.which("Xvfb") or not shutil.which("xauth"):
        parser.error("Install xvfb and xauth on the headless runner")
    jar = workspace_path(args.jar)
    if not jar.is_file() or jar.suffix != ".jar":
        parser.error("Build the Forge mod JAR first")
    java = shutil.which("java")
    if not java:
        parser.error("Java 17 is required on PATH")
    game = workspace_path(ROOT / "build/forge-offscreen")
    runtime = prepare_runtime(game, jar, java)
    fpm = workspace_path(ROOT / "run/compat" / FPM)
    if fpm.is_file() and sha256(fpm) != FPM_SHA256:
        raise ValueError(f"{FPM} already exists with a different digest; leaving it untouched")
    fetch(fpm, FPM_URL, FPM_SHA256, "sha256")

    env = {key: value for key, value in os.environ.items()
           if key not in {"DISPLAY", "WAYLAND_DISPLAY", "XAUTHORITY"}}
    env.update(LIBGL_ALWAYS_SOFTWARE="1", GALLIUM_DRIVER="llvmpipe", ALSOFT_DRIVERS="null")
    command = [xvfb, "-a", "-s", "-screen 0 1280x720x24 -nolisten tcp",
               sys.executable, "-B", str(ROOT / "tools/smoke_viscosity_client.py"),
               "--runtime", str(runtime), "--timeout", "480", "--coating-only"]
    for flags in ([], ["--first-person"]):
        subprocess.run(command + flags, cwd=ROOT, env=env, check=True, timeout=510)


if __name__ == "__main__":
    main()
