"""Validate the distributable's Minecraft 1.20.1 Forge compatibility and resources.

Usage: python tools/verify_jar.py path/to/mod.jar (Python 3.11+).
"""

import argparse
import hashlib
import json
import struct
import tomllib
from collections import Counter
from pathlib import Path
from zipfile import ZipFile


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
