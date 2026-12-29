"""Validate the distributable's Minecraft 1.20.1 Forge compatibility and resources.

Usage: python tools/verify_jar.py path/to/mod.jar (Python 3.11+).
"""

import argparse
import hashlib
import json
import math
import struct
import tomllib
from collections import Counter
from pathlib import Path
from zipfile import ZipFile

PLAYER_ANIMATION_CLIPS = (
    "trapped_board_idle",
    "trapped_shallow_idle",
    "trapped_waist_idle",
    "trapped_chest_idle",
    "trapped_submerged_idle",
    "trapped_web_idle",
    "struggle_board",
    "struggle_shallow",
    "struggle_waist",
    "struggle_chest",
    "struggle_submerged",
    "struggle_web",
)

MONO_SOUND_PREFIXES = (
    "assets/mfqm/sounds/glue/",
    "assets/mfqm/sounds/sticky_board/",
    "assets/mfqm/sounds/struggle/",
)


def _is_number(value: object) -> bool:
    return isinstance(value, (int, float)) and not isinstance(value, bool) and math.isfinite(value)


def _verify_ogg_vorbis_mono_44100(data: bytes) -> str | None:
    """Verify full OggS page framing (BOS..EOS) and Vorbis ID header (mono, 44100 Hz) using pure stdlib."""
    size = len(data)
    if size < 27 or data[:4] != b"OggS":
        return "missing OggS capture pattern"

    offset = 0
    page_index = 0
    first_packet = bytearray()
    collecting_first_packet = True
    saw_bos = False
    saw_eos = False
    stream_serial: int | None = None

    while offset < size:
        if saw_eos:
            return f"unexpected trailing data after Ogg EOS page at byte {offset}"
        if offset + 27 > size:
            return f"truncated Ogg page header at byte {offset}"
        capture, ogg_ver, header_type, _granule, serial, _seq, _crc, num_segs = struct.unpack_from(
            "<4sBBqIIIB", data, offset
        )
        if capture != b"OggS":
            return f"invalid OggS capture pattern at byte {offset}"
        if ogg_ver != 0:
            return f"unsupported Ogg version {ogg_ver}"
        if page_index == 0:
            stream_serial = serial
            if not (header_type & 0x02):
                return "first Ogg page missing BOS flag"
            saw_bos = True
        else:
            if header_type & 0x02:
                return f"unexpected BOS flag on page {page_index}"
            if serial != stream_serial:
                return f"unexpected Ogg bitstream serial mismatch on page {page_index}"

        if header_type & 0x04:
            saw_eos = True

        seg_start = offset + 27
        seg_end = seg_start + num_segs
        if seg_end > size:
            return f"truncated Ogg segment table on page {page_index}"
        seg_table = data[seg_start:seg_end]
        payload_start = seg_end
        payload_end = payload_start + sum(seg_table)
        if payload_end > size:
            return f"truncated Ogg page payload on page {page_index}"

        if collecting_first_packet:
            pos = payload_start
            for lacing in seg_table:
                first_packet.extend(data[pos : pos + lacing])
                pos += lacing
                if lacing < 255:
                    collecting_first_packet = False
                    break

        offset = payload_end
        page_index += 1

    if not saw_bos or collecting_first_packet:
        return "incomplete Ogg first packet"
    if not saw_eos:
        return "missing Ogg EOS flag (truncated bitstream)"
    if len(first_packet) < 30 or bytes(first_packet[:7]) != b"\x01vorbis":
        return "missing Vorbis identification header (\\x01vorbis)"

    vorbis_ver, channels, sample_rate, _br_max, _br_nom, _br_min, _blocksize, framing = struct.unpack_from(
        "<IBIiiiBB", first_packet, 7
    )
    if vorbis_ver != 0:
        return f"unexpected Vorbis version {vorbis_ver}, expected 0"
    if channels != 1:
        return f"expected mono (channels=1), found channels={channels}"
    if sample_rate != 44100:
        return f"expected sample_rate=44100, found {sample_rate}"
    if (framing & 1) != 1:
        return "invalid Vorbis identification framing bit"
    return None


def verify(jar_path: Path) -> list[str]:
    errors = []

    def require(condition, message):
        if not condition:
            errors.append(message)

    with ZipFile(jar_path) as jar:
        names = jar.namelist()
        entries = set(names)
        require(all(count == 1 for count in Counter(names).values()), "Duplicate JAR entries")
        require(not any(".cache/" in name for name in names), "Datagen cache included in JAR")
        require("META-INF/mods.toml" in entries, "Missing META-INF/mods.toml")
        require("META-INF/neoforge.mods.toml" not in entries, "Unexpected NeoForge metadata: META-INF/neoforge.mods.toml")
        require("META-INF/LICENSE" in entries, "Missing META-INF/LICENSE")
        require("META-INF/NOTICE.md" in entries, "Missing META-INF/NOTICE.md")
        require("mfqm.mixins.json" in entries, "Missing mfqm.mixins.json")
        require("mfqm.refmap.json" in entries, "Missing mfqm.refmap.json")
        if "mfqm.refmap.json" in entries:
            refmap = json.loads(jar.read("mfqm.refmap.json").decode("utf-8"))
            require(isinstance(refmap, dict) and bool(refmap.get("mappings")), "Empty or invalid mfqm.refmap.json")
        if "META-INF/mods.toml" in entries:
            metadata = tomllib.loads(jar.read("META-INF/mods.toml").decode("utf-8"))
            dependencies = {entry["modId"]: entry for entry in metadata["dependencies"]["mfqm"]}
            require(dependencies["minecraft"]["versionRange"] == "[1.20.1]", "Minecraft dependency must be [1.20.1]")
            require(dependencies["forge"]["versionRange"] == "[47.4,)", "Forge dependency must be [47.4,)")
            mod = next(entry for entry in metadata["mods"] if entry["modId"] == "mfqm")
            require("${" not in str(metadata), "Unexpanded mod metadata")
            require(mod.get("logoFile") in entries, "Missing logoFile resource")
            require(mod.get("logoBlur") is False, "Pixel-art logo must use nearest-neighbor scaling")
            if mod.get("logoFile") in entries:
                image = jar.read(mod["logoFile"])
                require(len(image) >= 24 and image[:8] == b'\x89PNG\r\n\x1a\n'
                        and struct.unpack('>II', image[16:24]) == (256, 256), "Mod icon must be a square 256x256 PNG")
        require("META-INF/accesstransformer.cfg" in entries, "Missing recipe manager access transformer")
        if "META-INF/accesstransformer.cfg" in entries:
            at_text = jar.read("META-INF/accesstransformer.cfg").decode("utf-8")
            require("public net.minecraft.world.item.crafting.RecipeManager f_44007_" in at_text,
                    "Missing acquisition/compatibility recipe access (RecipeManager.f_44007_)")

        classes = [name for name in names if name.startswith("com/mfqm/") and name.endswith(".class")]
        require(bool(classes), "No mod classes found")
        majors = {struct.unpack(">H", jar.read(name)[6:8])[0] for name in classes}
        require(majors == {61}, f"Expected Java 17 bytecode (61), found {sorted(majors)}")

        generated = Path(__file__).resolve().parents[1] / "src/generated/resources"
        for path in generated.rglob("*.json"):
            name = path.relative_to(generated).as_posix()
            require(name in entries, f"Generated resource missing: {name}")
            if name in entries:
                require(json.loads(jar.read(name)) == json.loads(path.read_text(encoding="utf-8")), f"Generated resource differs: {name}")

        resources = Path(__file__).resolve().parents[1] / "src/main/resources"
        for family in ("mudoverlay", "slimeoverlay", "taroverlay", "honeyoverlay", "glueoverlay"):
            for level in range(10):
                name = f"assets/mfqm/textures/entity/mudoverlays/{family}_height{level}.png"
                require(name in entries, f"Missing anatomical overlay: {name}")
                if name in entries:
                    image = jar.read(name)
                    require(len(image) >= 24 and image[:8] == b'\x89PNG\r\n\x1a\n' and struct.unpack('>II', image[16:24]) == (128, 64), f"Invalid coating UV dimensions: {name}")
                    require(hashlib.sha256(image).digest() == hashlib.sha256((resources / name).read_bytes()).digest(), f"Coating differs from verified source: {name}")

        require(any(n.startswith("data/mfqm/recipes/") and n.endswith(".json") for n in names), "Missing 1.20.1 recipes directory")
        require(any(n.startswith("data/mfqm/loot_tables/") and n.endswith(".json") for n in names), "Missing 1.20.1 loot_tables directory")
        require("data/mfqm/structures/desert_tomb.nbt" in entries, "Missing 1.20.1 structures/desert_tomb.nbt")
        require(any(n.startswith("data/mfqm/forge/biome_modifier/") and n.endswith(".json") for n in names), "Missing 1.20.1 forge/biome_modifier directory")
        for tag_dir in ("blocks", "items", "fluids", "entity_types"):
            require(any(n.startswith(f"data/mfqm/tags/{tag_dir}/") and n.endswith(".json") for n in names), f"Missing 1.20.1 plural tag directory: tags/{tag_dir}/")
        require(any(n.startswith("assets/mfqm/models/item/") and n.endswith(".json") for n in names), "Missing 1.20.1 assets/mfqm/models/item/ directory")
        require(any(n.startswith("assets/mfqm/textures/models/armor/") and n.endswith(".png") for n in names), "Missing 1.20.1 assets/mfqm/textures/models/armor/ directory")
        for legacy_prefix in ("data/mfqm/recipe/", "data/mfqm/loot_table/", "data/mfqm/structure/", "data/mfqm/neoforge/", "assets/mfqm/items/", "assets/mfqm/equipment/", "data/minecraft/tags/damage_types/"):
            require(not any(n.startswith(legacy_prefix) for n in names), f"Unexpected 1.21+ resource path in 1.20.1 JAR: {legacy_prefix}")

        language = json.loads(jar.read("assets/mfqm/lang/en_us.json"))
        for name in names:
            if name.startswith("data/mfqm/damage_type/") and name.endswith(".json"):
                damage_type = json.loads(jar.read(name))
                message = "death.attack." + damage_type["message_id"]
                for suffix in ("", ".player", ".item"):
                    require(message + suffix in language, f"Missing death translation: {message + suffix}")
            if name.startswith("data/minecraft/tags/damage_type/") and name.endswith(".json"):
                for value in json.loads(jar.read(name))["values"]:
                    identifier = value if isinstance(value, str) else value["id"]
                    if identifier.startswith("mfqm:"):
                        require(f"data/mfqm/damage_type/{identifier.split(':', 1)[1]}.json" in entries, f"Unknown damage tag reference: {identifier}")

        sounds = json.loads(jar.read("assets/mfqm/sounds.json"))
        subtitles = {definition.get("subtitle") for definition in sounds.values()}
        for key in language:
            if key.startswith("sound.mfqm."):
                require(key in subtitles, f"Unbound sound subtitle: {key}")
        for event, definition in sounds.items():
            require("category" not in definition, f"Legacy sound category: {event}")
            if definition.get("subtitle"):
                require(definition["subtitle"] in language, f"Missing subtitle translation: {event}")
            for sound in definition["sounds"]:
                if isinstance(sound, dict) and sound.get("type") == "event":
                    continue
                identifier = sound if isinstance(sound, str) else sound["name"]
                namespace, path = identifier.split(":", 1)
                require(f"assets/{namespace}/sounds/{path}.ogg" in entries, f"Missing sound file: {identifier}")

        # PlayerAnimator 12-clip packaging & sanity check (exact set, no stray/obsolete clips).
        expected_clip_entries = {f"assets/mfqm/player_animation/{clip}.json" for clip in PLAYER_ANIMATION_CLIPS}
        unexpected_clip_entries = sorted(
            n
            for n in names
            if n.startswith("assets/mfqm/player_animation/")
            and not n.endswith("/")
            and n not in expected_clip_entries
        )
        require(
            not unexpected_clip_entries,
            f"Unexpected PlayerAnimator files in JAR: {unexpected_clip_entries}",
        )
        for clip in PLAYER_ANIMATION_CLIPS:
            clip_entry = f"assets/mfqm/player_animation/{clip}.json"
            require(clip_entry in entries, f"Missing PlayerAnimator clip: {clip_entry}")
            if clip_entry not in entries:
                continue
            try:
                clip_data = json.loads(jar.read(clip_entry).decode("utf-8"))
            except (UnicodeDecodeError, json.JSONDecodeError) as exc:
                errors.append(f"Invalid JSON in PlayerAnimator clip {clip_entry}: {exc}")
                continue
            require(isinstance(clip_data, dict), f"PlayerAnimator clip root must be a JSON object: {clip_entry}")
            if not isinstance(clip_data, dict):
                continue
            require(
                clip_data.get("format_version") == "1.8.0",
                f"PlayerAnimator clip format_version must be '1.8.0' in {clip_entry}, found {clip_data.get('format_version')!r}",
            )
            animations = clip_data.get("animations")
            require(
                isinstance(animations, dict) and clip in animations,
                f"PlayerAnimator clip missing animation '{clip}': {clip_entry}",
            )
            if not isinstance(animations, dict):
                continue
            for anim_name, anim_def in animations.items():
                require(isinstance(anim_def, dict), f"Invalid animation object '{anim_name}' in {clip_entry}")
                if not isinstance(anim_def, dict):
                    continue
                bones = anim_def.get("bones")
                require(
                    isinstance(bones, dict) and bool(bones),
                    f"Missing or empty bones in {clip_entry} ({anim_name})",
                )
                if not isinstance(bones, dict):
                    continue
                require(
                    "head" not in bones,
                    f"PlayerAnimator clip must not animate 'head' bone: {clip_entry} ({anim_name})",
                )
                for bone_name, bone_def in bones.items():
                    require(
                        isinstance(bone_def, dict),
                        f"Invalid bone definition '{bone_name}' in {clip_entry} ({anim_name})",
                    )
                    if not isinstance(bone_def, dict):
                        continue
                    for channel in ("rotation", "position"):
                        if channel not in bone_def:
                            continue
                        keyframes = bone_def[channel]
                        require(
                            isinstance(keyframes, dict) and bool(keyframes),
                            f"Bare-array or invalid {channel} track in {clip_entry} ({anim_name}.{bone_name})",
                        )
                        if not isinstance(keyframes, dict):
                            continue
                        for timestamp, keyframe in keyframes.items():
                            is_obj_kf = isinstance(keyframe, dict) and (
                                "vector" in keyframe or "post" in keyframe
                            )
                            require(
                                is_obj_kf,
                                f"Bare-array or invalid {channel} keyframe at {timestamp} in {clip_entry} ({anim_name}.{bone_name})",
                            )
                            if is_obj_kf:
                                for vec_field in ("vector", "post", "pre"):
                                    if vec_field not in keyframe:
                                        continue
                                    vec = keyframe[vec_field]
                                    require(
                                        isinstance(vec, list) and len(vec) == 3 and all(_is_number(v) for v in vec),
                                        f"Invalid {channel} {vec_field} at {timestamp} in {clip_entry} ({anim_name}.{bone_name})",
                                    )

        # Glue & Sticky Board mono 44.1 kHz Ogg Vorbis check (pure stdlib).
        for sound_prefix in MONO_SOUND_PREFIXES:
            ogg_entries = sorted(n for n in names if n.startswith(sound_prefix) and n.endswith(".ogg"))
            require(bool(ogg_entries), f"No .ogg sound entries found under {sound_prefix}")
            for ogg_name in ogg_entries:
                ogg_error = _verify_ogg_vorbis_mono_44100(jar.read(ogg_name))
                require(ogg_error is None, f"Invalid Ogg Vorbis audio {ogg_name}: {ogg_error}")

    return errors


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("jar", type=Path)
    args = parser.parse_args()
    problems = verify(args.jar)
    for problem in problems:
        print("FAIL:", problem)
    if problems:
        raise SystemExit(1)
    print("PASS: Minecraft 1.20.1, Forge 47.4+, Java 17 and packaged resources")
