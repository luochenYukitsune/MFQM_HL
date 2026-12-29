"""Tri-lingual localization consistency checks for en_us, zh_cn, and ru_ru."""
import json
import pathlib
import re
import unittest

ROOT = pathlib.Path(__file__).resolve().parent.parent
LANG_DIR = ROOT / "src" / "main" / "resources" / "assets" / "mfqm" / "lang"
MOD_CONFIG_PATH = ROOT / "src" / "main" / "java" / "com" / "mfqm" / "morefunquicksandmod" / "ModConfig.java"
SOUNDS_JSON_PATH = ROOT / "src" / "main" / "resources" / "assets" / "mfqm" / "sounds.json"
LOCALES = ("en_us", "zh_cn", "ru_ru")
FORMAT_RE = re.compile(r"%(?:[0-9]+\$)?[a-zA-Z]")

_JAVA_TOKEN_RE = re.compile(
    r'"""(?:\\[\s\S]|[^\\])*?"""'
    r'|"(?:\\.|[^"\\])*"'
    r"|'(?:\\.|[^'\\])*'"
    r"|//[^\n]*"
    r"|/\*[\s\S]*?\*/",
)
_DEFINE_KEY_RE = re.compile(r'\.define(?:InRange|Enum)?\(\s*"([^"]+)"')
_DEFINE_ENUM_RE = re.compile(r'\.defineEnum\(\s*"([^"]+)"\s*,\s*(?:[\w.]+\.)?([A-Z]\w*)\s*\.\s*\w+')
_PUSH_LITERAL_RE = re.compile(r'\bbuilder\s*\.\s*push\(\s*"([^"]+)"\s*\)')
_PUSH_LOOP_RE = re.compile(
    r'for\s*\(\s*String\s+(\w+)\s*:\s*new\s+String\[\]\s*\{([^}]*)\}\s*\)\s*\{([^}]*)\}',
    re.DOTALL,
)
_ENUM_DECL_RE = re.compile(r'\benum\s+(\w+)\s*\{([^}]*)\}', re.DOTALL)


def strip_java_comments(source: str) -> str:
    """Remove Java //, /* */ comments and text blocks while preserving normal string and char literals."""
    return _JAVA_TOKEN_RE.sub(
        lambda match: " " if match.group(0).startswith(("//", "/*", '"""')) else match.group(0),
        source,
    )


def strip_java_comments_and_literals(source: str) -> str:
    """Remove Java comments, text blocks, and string/char literals."""
    return _JAVA_TOKEN_RE.sub(" ", source)


def parse_mod_config(source: str) -> tuple[set[str], set[str], dict[str, tuple[str, list[str]]]]:
    """Extract leaf config keys, pushed categories, and enum value bindings from ModConfig.java."""
    clean = strip_java_comments(source)
    code_only = strip_java_comments_and_literals(source)

    leaf_keys = set(_DEFINE_KEY_RE.findall(clean))
    categories = set(_PUSH_LITERAL_RE.findall(clean))

    for loop_match in _PUSH_LOOP_RE.finditer(clean):
        var_name, array_body, loop_body = loop_match.groups()
        values = re.findall(r'"([^"]+)"', array_body)
        suffix_re = re.compile(rf'\bbuilder\s*\.\s*push\(\s*{re.escape(var_name)}\s*\+\s*"([^"]+)"\s*\)')
        prefix_re = re.compile(rf'\bbuilder\s*\.\s*push\(\s*"([^"]+)"\s*\+\s*{re.escape(var_name)}\s*\)')
        for suffix in suffix_re.findall(loop_body):
            for value in values:
                categories.add(value + suffix)
        for prefix in prefix_re.findall(loop_body):
            for value in values:
                categories.add(prefix + value)

    enum_decls: dict[str, list[str]] = {}
    for enum_name, enum_body in _ENUM_DECL_RE.findall(code_only):
        header = enum_body.split(";", 1)[0]
        constants: list[str] = []
        for entry in header.split(","):
            ident = re.match(r"\s*([A-Za-z_]\w*)", entry)
            if ident:
                constants.append(ident.group(1))
        enum_decls[enum_name] = constants

    enum_bindings: dict[str, tuple[str, list[str]]] = {}
    for key, enum_name in _DEFINE_ENUM_RE.findall(clean):
        enum_bindings[key] = (enum_name, enum_decls.get(enum_name, []))

    return leaf_keys, categories, enum_bindings


def load_locale(locale: str) -> dict[str, str]:
    path = LANG_DIR / f"{locale}.json"
    duplicates: list[str] = []

    def reject_duplicates(pairs: list[tuple[str, object]]) -> dict[str, object]:
        result: dict[str, object] = {}
        for key, value in pairs:
            if key in result:
                duplicates.append(key)
            result[key] = value
        return result

    with path.open("r", encoding="utf-8") as handle:
        data = json.load(handle, object_pairs_hook=reject_duplicates)
    if duplicates:
        raise AssertionError(f"Duplicate keys in {locale}.json: {duplicates}")
    if not isinstance(data, dict):
        raise AssertionError(f"{locale}.json root must be a JSON object")
    for key, value in data.items():
        if not isinstance(key, str) or not isinstance(value, str):
            raise AssertionError(f"Non-string entry in {locale}.json: {key!r}={value!r}")
    return data


def format_tokens(text: str) -> list[str]:
    return sorted(FORMAT_RE.findall(text))


class LocalizationTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls) -> None:
        cls.locales = {locale: load_locale(locale) for locale in LOCALES}

    def test_valid_json_and_non_empty_values(self) -> None:
        for locale, entries in self.locales.items():
            self.assertGreater(len(entries), 0, f"{locale}.json must not be empty")
            for key, value in entries.items():
                self.assertTrue(value.strip(), f"Empty translation for {key} in {locale}.json")

    def test_key_sets_match_across_all_locales(self) -> None:
        en_keys = set(self.locales["en_us"])
        for locale in ("zh_cn", "ru_ru"):
            other_keys = set(self.locales[locale])
            self.assertEqual(
                en_keys,
                other_keys,
                f"Key mismatch between en_us and {locale}: "
                f"missing={sorted(en_keys - other_keys)}, extra={sorted(other_keys - en_keys)}",
            )

    def test_format_specifiers_match_across_all_locales(self) -> None:
        en_entries = self.locales["en_us"]
        for key, en_val in en_entries.items():
            expected = format_tokens(en_val)
            for locale in ("zh_cn", "ru_ru"):
                actual = format_tokens(self.locales[locale][key])
                self.assertEqual(
                    expected,
                    actual,
                    f"Format specifier mismatch for {key} in {locale}: {expected} vs {actual}",
                )

    def test_zh_cn_contains_chinese_characters(self) -> None:
        for key, value in self.locales["zh_cn"].items():
            if not value.strip():
                continue
            has_han = any(0x3400 <= ord(ch) <= 0x9FFF for ch in value)
            self.assertTrue(has_han, f"Chinese characters missing in zh_cn.json for {key}: {value!r}")

    def test_mod_config_keys_localized_across_all_locales(self) -> None:
        self.assertTrue(MOD_CONFIG_PATH.is_file(), f"Missing ModConfig.java at {MOD_CONFIG_PATH}")
        source = MOD_CONFIG_PATH.read_text(encoding="utf-8")
        leaf_keys, categories, enum_bindings = parse_mod_config(source)

        self.assertGreater(len(leaf_keys), 0, "Expected at least one leaf config key in ModConfig.java")
        self.assertGreater(len(categories), 0, "Expected at least one config category in ModConfig.java")
        self.assertGreater(len(enum_bindings), 0, "Expected at least one defineEnum config key in ModConfig.java")

        required_keys: set[str] = set()
        for key in leaf_keys:
            required_keys.add(f"mfqm.configuration.{key}")
            required_keys.add(f"mfqm.configuration.{key}.tooltip")
        for category in categories:
            required_keys.add(f"mfqm.configuration.{category}")
        for key, (enum_name, constants) in enum_bindings.items():
            self.assertGreater(
                len(constants),
                0,
                f"Enum {enum_name!r} referenced by defineEnum({key!r}) was not parsed from ModConfig.java",
            )
            for const in constants:
                required_keys.add(f"mfqm.configuration.{key}.{const}")

        for locale in LOCALES:
            missing = sorted(required_keys - set(self.locales[locale]))
            self.assertEqual(
                [],
                missing,
                f"Missing ModConfig localization keys in {locale}.json ({len(missing)}): {missing}",
            )

    def test_parse_mod_config_ignores_comments_text_blocks_and_string_enums(self) -> None:
        sample = '''
        public final class ModConfig {
            public enum M { REAL_A, REAL_B }
            // builder.define("lineCommentFake", true);
            /* builder.push("blockCommentFake"); enum M { BLOCK_FAKE } */
            void init(ForgeConfigSpec.Builder builder) {
                String doc = """
                    .define("textBlockFake", true)
                    builder.push("textBlockCat")
                    \\"""
                    .define("textBlockAfterEscapedQuotes", true)
                    enum M { TEXT_BLOCK_FAKE }
                    """;
                builder.push("realCat");
                builder.comment("enum M { FAKE }").defineEnum("mode", M.REAL_A);
                builder.comment("real option").define("realKey", true);
            }
        }
        '''
        leaf_keys, categories, enum_bindings = parse_mod_config(sample)
        self.assertEqual(leaf_keys, {"mode", "realKey"})
        self.assertEqual(categories, {"realCat"})
        self.assertEqual(enum_bindings, {"mode": ("M", ["REAL_A", "REAL_B"])})

    def test_sound_subtitles_match_sounds_json(self) -> None:
        self.assertTrue(SOUNDS_JSON_PATH.is_file(), f"Missing sounds.json at {SOUNDS_JSON_PATH}")
        sounds_data = json.loads(SOUNDS_JSON_PATH.read_text(encoding="utf-8"))
        self.assertIsInstance(sounds_data, dict, "sounds.json root must be a JSON object")

        sounds_subtitles: set[str] = set()
        for event_name, definition in sounds_data.items():
            self.assertIsInstance(definition, dict, f"Sound event {event_name!r} must be a JSON object")
            subtitle = definition.get("subtitle")
            if subtitle is not None:
                self.assertIsInstance(subtitle, str, f"Subtitle for {event_name!r} must be a string")
                self.assertTrue(subtitle.strip(), f"Empty subtitle for {event_name!r} in sounds.json")
                sounds_subtitles.add(subtitle)

        self.assertGreater(len(sounds_subtitles), 0, "sounds.json must declare at least one subtitle")

        for locale in LOCALES:
            lang_sound_keys = {key for key in self.locales[locale] if key.startswith("sound.mfqm.")}
            self.assertEqual(
                sounds_subtitles,
                lang_sound_keys,
                f"Sound subtitle parity mismatch between sounds.json and {locale}.json: "
                f"missing_in_lang={sorted(sounds_subtitles - lang_sound_keys)}, "
                f"orphan_in_lang={sorted(lang_sound_keys - sounds_subtitles)}",
            )


if __name__ == "__main__":
    unittest.main()
