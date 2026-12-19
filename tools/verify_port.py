"""Check actual release resources and legacy coverage; registry runtime is checked in-game."""
import json
import sys
import struct
import argparse
from pathlib import Path
from zipfile import ZipFile

BLOCKS = "mud bog soft_snow dry_quicksand soft_quicksand morass wet_peat peat brown_clay wax quicksand sandstone_trap jungle_quicksand liquid_mire stable_liquid_mire sinky_liquid sinking_slime mucus mire moor hardened_clay sinking_clay tangleroot_moss dense_web tar larvae corrupted_sand swallowing_flesh acid slurry gas soft_gravel honey solid_honey honeycomb liquid_chocolate chocolate sinking_rug lure blossom blossom_slab vore_hole meat_wall meat_hole wax_wood custom_lily_pad moor_grass tendrils leaves_pile".split()
VARIANT_COUNTS = {"mud": 4, "tendrils": 4, "soft_snow": 2, "soft_gravel": 2,
                  "morass": 9, "brown_clay": 8, "wax_wood": 8, "honeycomb": 3,
                  "sinking_rug": 16, "blossom": 12, "blossom_slab": 6,
                  "moor_grass": 6, "meat_wall": 11}
DYED_GLUE_COLORS = "orange magenta light_blue yellow lime pink gray light_gray cyan purple blue brown green red black".split()


ARMOR_SETS = ("gas_mask", "life_jacket", "slimy_tall_leather_boots", "tall_leather_boots", "wading_boots")
BIOME_MODIFIERS = (
    "terrain.json",
    "swamp_color.json",
    "spawn_muddy_blob.json",
    "spawn_sand_blob.json",
    "spawn_tar_slime.json",
    "spawn_vore_slime.json",
)


def registered_items():
    mapping = Path(__file__).with_name("legacy_item_map.json")
    items = set(BLOCKS) | set(json.loads(mapping.read_text(encoding="utf-8")))
    items.update(f"{block}_variant_{n}" for block, count in VARIANT_COUNTS.items() for n in range(1, count))
    items.update(f"{mob}_spawn_egg" for mob in ("vore_slime", "muddy_blob", "sand_blob", "tar_slime", "bee"))
    assert len(items) == 178
    items.update({"glue_bucket", "sticky_board", "glue_scraper"})
    return items


def check(files, is_jar=False):
    errors = []
    items = registered_items()
    for item in items:
        if f"assets/mfqm/models/item/{item}.json" not in files:
            errors.append(f"missing item model definition: {item}")
    if "assets/mfqm/models/item/glue_bucket_dyed.json" not in files:
        errors.append("missing item model definition: glue_bucket_dyed")
    for block in BLOCKS + ["glue", "sticky_board"] + [f"{c}_glue" for c in DYED_GLUE_COLORS]:
        path = f"assets/mfqm/blockstates/{block}.json"
        if path not in files:
            errors.append(f"missing blockstate: {block}")
    if "assets/minecraft/atlases/blocks.json" not in files:
        errors.append("missing blocks atlas definition: assets/minecraft/atlases/blocks.json")
    else:
        atlas = json.loads(files["assets/minecraft/atlases/blocks.json"])
        sources = {(s.get("source"), s.get("prefix")) for s in atlas.get("sources", []) if isinstance(s, dict)}
        if ("blocks", "blocks/") not in sources or ("items", "items/") not in sources:
            errors.append("blocks atlas must include both blocks/ and items/ directory sources")
    for forbidden_prefix in (
        "assets/mfqm/items/",
        "assets/mfqm/equipment/",
        "assets/minecraft/atlases/items.json",
        "data/mfqm/recipe/",
        "data/mfqm/loot_table/",
        "data/mfqm/structure/",
        "data/mfqm/neoforge/",
        "data/mfqm/tags/item/",
        "data/mfqm/tags/entity_type/",
        "data/mfqm/tags/block/",
        "data/mfqm/tags/fluid/",
    ):
        if any(p.startswith(forbidden_prefix) for p in files):
            errors.append(f"unexpected 1.21+ path in 1.20.1 Forge resources: {forbidden_prefix}")
    for armor in ARMOR_SETS:
        if f"assets/mfqm/textures/models/armor/{armor}_layer_1.png" not in files:
            errors.append(f"missing 1.20.1 armor texture: {armor}_layer_1.png")
    if "META-INF/mods.toml" not in files:
        errors.append("missing META-INF/mods.toml")
    if "META-INF/neoforge.mods.toml" in files:
        errors.append("unexpected NeoForge metadata: META-INF/neoforge.mods.toml")
    if "META-INF/enumextensions.json" in files:
        errors.append("unexpected 1.21 enumextensions.json")
    textures = [p for p in files if p.startswith("assets/mfqm/textures/") and p.endswith(".png")]
    if len(textures) < 246:
        errors.append(f"only {len(textures)} gameplay textures, expected at least 246")
    animations = [p for p in files if p.startswith("assets/mfqm/textures/") and p.endswith(".mcmeta")]
    if len(animations) < 48:
        errors.append(f"only {len(animations)} animations, expected at least 48")
    for lang in ("en_us", "zh_cn", "ru_ru"):
        if f"assets/mfqm/lang/{lang}.json" not in files:
            errors.append(f"missing language {lang}")
    if not any(p.startswith("data/mfqm/worldgen/placed_feature/") for p in files):
        errors.append("no placed world features")
    for modifier in BIOME_MODIFIERS:
        if f"data/mfqm/forge/biome_modifier/{modifier}" not in files:
            errors.append(f"missing Forge biome modifier: {modifier}")
    recipes = [p for p in files if p.startswith("data/mfqm/recipes/") and p.endswith(".json")]
    legacy_recipes = [p for p in recipes if Path(p).name.startswith("legacy_")]
    expected_new = {"data/mfqm/recipes/glue_bucket.json", "data/mfqm/recipes/sticky_board.json", "data/mfqm/recipes/dyed_glue_bucket.json", "data/mfqm/recipes/glue_scraper.json", "data/mfqm/recipes/concealed_sticky_board.json"}
    if len(legacy_recipes) != 205 or set(recipes) - set(legacy_recipes) != expected_new:
        errors.append(f"expected 205 legacy recipes plus glue_bucket/sticky_board/dyed_glue_bucket/glue_scraper/concealed_sticky_board, found {len(legacy_recipes)} legacy / {len(recipes)} total")
    templates = [p for p in files if p.startswith("data/mfqm/mfqm_compat_recipe/") and p.endswith(".json")]
    if len(templates) != 9:
        errors.append(f"expected nine optional compatibility templates, found {len(templates)}")
    else:
        covered = {json.loads(files[path]).get("source_line") for path in templates}
        if covered != {2279, 2313, 2317, 2321, 2356, 2359, 2363, 2410, 2447}:
            errors.append("optional compatibility templates do not cover all original call sites")
    for chest in ("desert_tomb", "desert_tomb_rare", "honey"):
        if f"data/mfqm/loot_tables/chests/{chest}.json" not in files:
            errors.append(f"missing chest loot table: {chest}")
    if "data/mfqm/structures/desert_tomb.nbt" not in files:
        errors.append("missing original desert tomb template")
    for path, raw in files.items():
        if not path.endswith(".json"):
            continue
        try:
            data = json.loads(raw)
        except (ValueError, UnicodeError) as exc:
            errors.append(f"invalid JSON {path}: {exc}")
            continue
        if path.startswith("assets/mfqm/models/"):
            parent = data.get("parent", "")
            if isinstance(parent, str) and parent.startswith("mfqm:"):
                target = "assets/mfqm/models/" + parent.split(":", 1)[1] + ".json"
                if target not in files:
                    errors.append(f"unresolved parent model {parent} in {path}")
            for texture in data.get("textures", {}).values():
                if isinstance(texture, str) and texture.startswith("mfqm:"):
                    target = "assets/mfqm/textures/" + texture.split(":", 1)[1] + ".png"
                    if target not in files:
                        errors.append(f"unresolved texture {texture} in {path}")
            for override in data.get("overrides", []):
                model = override.get("model", "") if isinstance(override, dict) else ""
                if isinstance(model, str) and model.startswith("mfqm:"):
                    target = "assets/mfqm/models/" + model.split(":", 1)[1] + ".json"
                    if target not in files:
                        errors.append(f"unresolved override model {model} in {path}")
        if path.startswith("assets/mfqm/blockstates/"):
            def model_refs(value):
                if isinstance(value, dict):
                    for key, child in value.items():
                        if key == "model" and isinstance(child, str) and child.startswith("mfqm:"):
                            target = "assets/mfqm/models/" + child.split(":", 1)[1] + ".json"
                            if target not in files: errors.append(f"unresolved model {child} in {path}")
                        else: model_refs(child)
                elif isinstance(value, list):
                    for child in value: model_refs(child)
            model_refs(data)
        if path in recipes:
            result = data.get("result", {})
            output = result.get("item", "") if isinstance(result, dict) else result
            if isinstance(output, str) and output.startswith("mfqm:") and output.split(":", 1)[1] not in items:
                errors.append(f"unknown recipe output {output} in {path}")
    if is_jar:
        class_blobs = [raw for p, raw in files.items() if p.startswith("com/mfqm/") and p.endswith(".class")]
        if not class_blobs:
            errors.append("no compiled mod classes found in JAR")
        else:
            joined = b"\n".join(class_blobs)
            if b"net/neoforged/" in joined:
                errors.append("JAR bytecode still references net/neoforged/")
            for marker in (
                b"net/minecraftforge/common/capabilities/Capability",
                b"net/minecraftforge/network/simple/SimpleChannel",
            ):
                if marker not in joined:
                    errors.append(f"JAR bytecode missing 1.20.1 Forge hook: {marker.decode('ascii')}")
    for path in animations:
        png = path.removesuffix(".mcmeta")
        if png not in files:
            errors.append(f"orphan animation metadata: {path}")
            continue
        animation = json.loads(files[path]).get("animation", {})
        width, height = struct.unpack(">II", files[png][16:24])
        frame_width = animation.get("width", width if "height" in animation else min(width, height))
        frame_height = animation.get("height", height if "width" in animation else min(width, height))
        if frame_width <= 0 or frame_height <= 0 or width % frame_width or height % frame_height:
            errors.append(f"invalid animation frame dimensions in {path}")
            continue
        frames = width // frame_width * (height // frame_height)
        for frame in animation.get("frames", []):
            index = frame if isinstance(frame, int) else frame["index"]
            if not 0 <= index < frames: errors.append(f"invalid animation frame {index} in {path}")
    return errors


def check_legacy(files, old):
    legacy = old / "assets/morefunquicksandmod"
    errors = []
    pngs = list((legacy / "textures").rglob("*.png"))
    if len(pngs) != 246: errors.append(f"legacy reference has {len(pngs)} PNGs, expected 246")
    for path in pngs:
        target = "assets/mfqm/" + path.relative_to(legacy).as_posix().lower()
        if files.get(target) != path.read_bytes(): errors.append(f"legacy pixels changed or absent: {target}")
    for locale, original in (("en_us", "en_US.lang"), ("ru_ru", "ru_RU.lang")):
        language = json.loads(files[f"assets/mfqm/lang/{locale}.json"])
        for line in (legacy / "lang" / original).read_text(encoding="utf-8-sig").splitlines():
            if "=" in line and not line.lstrip().startswith("#"):
                key, value = line.split("=", 1)
                if language.get(key) != value: errors.append(f"legacy translation changed or absent: {locale}/{key}")
    return errors


def check_source(source_root: Path):
    errors = []
    if not source_root.is_dir():
        return [f"missing Java source root: {source_root}"]
    blobs = [p.read_text(encoding="utf-8") for p in source_root.rglob("*.java")]
    joined = "\n".join(blobs)
    if "net.neoforged." in joined:
        errors.append("Java sources still reference net.neoforged.*")
    for marker in ("Capability", "SimpleChannel", "net.minecraftforge."):
        if marker not in joined:
            errors.append(f"Java sources missing 1.20.1 Forge hook: {marker}")
    return errors


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("target", type=Path, nargs="?", default=Path("src/main/resources"))
    parser.add_argument("--legacy", type=Path, help="Also verify all original PNG bytes and translations")
    parser.add_argument("--check-source", type=Path, nargs="?", const=Path("src/main/java"),
                        help="Also verify Java source files use 1.20.1 Forge hooks (Capability/SimpleChannel)")
    args = parser.parse_args()
    target = args.target
    is_jar = not target.is_dir()
    if target.is_dir():
        files = {p.relative_to(target).as_posix(): p.read_bytes() for p in target.rglob("*") if p.is_file()}
    else:
        with ZipFile(target) as archive:
            files = {p: archive.read(p) for p in archive.namelist() if not p.endswith("/")}
    errors = check(files, is_jar=is_jar)
    if args.check_source: errors.extend(check_source(args.check_source))
    if args.legacy: errors.extend(check_legacy(files, args.legacy))
    for error in errors:
        print(error)
    print(f"Port resource check: {len(errors)} errors")
    return bool(errors)


if __name__ == "__main__":
    sys.exit(main())
