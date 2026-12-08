"""Tri-lingual localization consistency checks for en_us, zh_cn, and ru_ru."""
import json
import pathlib
import re
import unittest

LANG_DIR = pathlib.Path(__file__).resolve().parent.parent / "src" / "main" / "resources" / "assets" / "mfqm" / "lang"
LOCALES = ("en_us", "zh_cn", "ru_ru")
FORMAT_RE = re.compile(r"%(?:[0-9]+\$)?[a-zA-Z]")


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


if __name__ == "__main__":
    unittest.main()
