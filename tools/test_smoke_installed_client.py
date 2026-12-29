"""The installed smoke runner must reject development class injection."""
from contextlib import contextmanager
import os
import shutil
import unittest
from pathlib import Path
import uuid
import tomllib

from smoke_installed_client import (
    instance_lock,
    java_argfile_encoding,
    java_argument,
    prepare_fml_config,
    read_java_argfile,
    screenshot_saved,
    validate_runtime,
    write_java_argfile,
)


class InstalledRuntimeTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.temporary_root = Path(__file__).resolve().parents[1] / "build/installed-runtime-tests"
        cls.temporary_root.mkdir(parents=True, exist_ok=True)

    @contextmanager
    def temporary_directory(self):
        # Windows Python 3.12 mkdtemp applies a restrictive ACL that excludes the
        # sandbox account. Ordinary workspace directories inherit its write ACL.
        temporary = self.temporary_root / uuid.uuid4().hex
        temporary.mkdir()
        try:
            yield temporary
        finally:
            assert temporary.resolve().is_relative_to(self.temporary_root.resolve())
            shutil.rmtree(temporary)

    def runtime(self, base):
        dependency = base / "dependency.jar"
        dependency.touch()
        vm = base / "vm.txt"
        vm.write_text("-Dmfqm.clientChecks=true\n", encoding="utf-8")
        program = base / "program.txt"
        program.write_text("cpw.mods.bootstraplauncher.BootstrapLauncher\n", encoding="utf-8")
        return dict(classpath=[str(dependency)], vmArgsFile=str(vm), programArgsFile=str(program))

    def test_rejects_output_folder_on_classpath(self):
        with self.temporary_directory() as temporary:
            base = Path(temporary)
            runtime = self.runtime(base)
            output = base / "build/classes/java/main"
            output.mkdir(parents=True)
            runtime["classpath"].append(str(output))
            with self.assertRaisesRegex(ValueError, "development output"):
                validate_runtime(runtime, base)

    def test_rejects_vm_mod_folder_injection(self):
        with self.temporary_directory() as temporary:
            base = Path(temporary)
            runtime = self.runtime(base)
            Path(runtime["vmArgsFile"]).write_text("-Dfml.modFolders=mfqm%%build/classes\n", encoding="utf-8")
            with self.assertRaisesRegex(ValueError, "development mod injection"):
                validate_runtime(runtime, base)

    def test_rejects_devlaunch_wrapper(self):
        with self.temporary_directory() as temporary:
            base = Path(temporary)
            runtime = self.runtime(base)
            Path(runtime["programArgsFile"]).write_text("net.neoforged.devlaunch.Main\n", encoding="utf-8")
            with self.assertRaisesRegex(ValueError, "Forge BootstrapLauncher"):
                validate_runtime(runtime, base)

    def test_quotes_windows_paths_without_escape_sequences(self):
        self.assertEqual(java_argument('C:\\Game Path\\mods\\mfqm.jar'), '"C:\\\\Game Path\\\\mods\\\\mfqm.jar"')

    def test_rejects_concurrent_instance_and_releases_lock(self):
        with self.temporary_directory() as temporary:
            with instance_lock(temporary):
                with self.assertRaises((RuntimeError,OSError)):
                    with instance_lock(temporary):
                        self.fail("Concurrent game instance lock was accepted")
            with instance_lock(temporary):
                pass

    def test_normalizes_bom_config_and_preserves_other_settings(self):
        with self.temporary_directory() as temporary:
            path = temporary / "fml.toml"
            path.write_text("# Disables window\nearlyWindowControl = true\nother = 42\n", encoding="utf-8-sig")
            prepare_fml_config(path)
            self.assertFalse(path.read_bytes().startswith(b"\xef\xbb\xbf"))
            self.assertEqual(tomllib.loads(path.read_text(encoding="utf-8")), dict(earlyWindowControl=False, other=42))

    def test_rejects_malformed_config_without_overwriting_it(self):
        with self.temporary_directory() as temporary:
            path = temporary / "fml.toml"
            original = b"invalid key = 1\n"
            path.write_bytes(original)
            with self.assertRaises(tomllib.TOMLDecodeError):
                prepare_fml_config(path)
            self.assertEqual(path.read_bytes(), original)

    def test_screenshot_completion_supports_game_language(self):
        name = "mfqm-adhesive-hand.png"
        self.assertTrue(screenshot_saved("MFQM_ADHESIVE_SCENE_SAVED 已将截图保存为" + name, name))
        self.assertTrue(screenshot_saved("MFQM_ADHESIVE_SCENE_SAVED Saved screenshot as " + name, name))
        self.assertFalse(screenshot_saved("MFQM_ADHESIVE_SCENE_SAVED Failed screenshot", name))

    def test_java_argfile_encoding_matches_platform(self):
        self.assertEqual(java_argfile_encoding(), "mbcs" if os.name == "nt" else "utf-8")

    def test_argfile_round_trip_with_non_ascii_paths(self):
        encoding = java_argfile_encoding()
        samples = []
        for candidate in ("源", "测试目录", "café", "песок", "αβ", "אב", "กข"):
            try:
                candidate.encode(encoding, errors="strict")
            except UnicodeEncodeError:
                continue
            samples.append(candidate)
        self.assertTrue(samples, "Expected at least one non-ASCII sample representable in " + encoding)
        with self.temporary_directory() as temporary:
            base = Path(temporary)
            for index, segment in enumerate(samples):
                case_dir = base / ("case_" + str(index) + "_" + segment)
                case_dir.mkdir()
                runtime = self.runtime(case_dir)
                vm_text = (
                    "-Dmfqm.clientChecks=true\n"
                    + "-Dlog4j2.configurationFile=D:\\\\workspace\\\\mfqm" + segment + "\\\\clientLog4j2.xml\n"
                )
                program_text = (
                    "cpw.mods.bootstraplauncher.BootstrapLauncher\n"
                    + "--assetsDir\n"
                    + "D:\\\\workspace\\\\mfqm" + segment + "\\\\assets\n"
                )
                vm_path = Path(runtime["vmArgsFile"])
                program_path = Path(runtime["programArgsFile"])
                write_java_argfile(vm_path, vm_text.replace("\n", "\r\n"))
                write_java_argfile(program_path, program_text)
                self.assertEqual(vm_path.read_bytes(), vm_text.encode(encoding, errors="strict"))
                self.assertNotIn(b"\r\r\n", vm_path.read_bytes())
                classpath, vm_loaded, program_loaded = validate_runtime(runtime, case_dir)
                self.assertEqual(vm_loaded, vm_text)
                self.assertEqual(program_loaded, program_text)
                self.assertNotIn("\u0534", vm_loaded)
                launch = case_dir / "installed-client-java.args"
                launch_text = (
                    vm_loaded + "\n-cp\n"
                    + java_argument(os.pathsep.join(str(path) for path in classpath))
                    + "\n" + program_loaded
                )
                write_java_argfile(launch, launch_text.replace("\n", "\r\n"))
                self.assertEqual(read_java_argfile(launch), launch_text)
                self.assertEqual(launch.read_bytes(), launch_text.encode(encoding, errors="strict"))

    def test_read_java_argfile_supports_utf8_bom(self):
        with self.temporary_directory() as temporary:
            path = Path(temporary) / "bom-args.txt"
            expected = "-Dmfqm.path=D:\\\\workspace\\\\mfqm测试目录\\\\client.xml\n"
            path.write_bytes(b"\xef\xbb\xbf" + expected.replace("\n", "\r\n").encode("utf-8"))
            self.assertEqual(read_java_argfile(path), expected)

    def test_write_java_argfile_rejects_unencodable_characters_strictly(self):
        encoding = java_argfile_encoding()
        unencodable = None
        for candidate in ("\U0001f600", "\u2603", "\ud800"):
            try:
                candidate.encode(encoding, errors="strict")
            except UnicodeEncodeError:
                unencodable = candidate
                break
        self.assertIsNotNone(unencodable, "Expected an unencodable sample for " + encoding)
        with self.temporary_directory() as temporary:
            path = Path(temporary) / "strict-args.txt"
            original = b"-Dmfqm.existing=true\n"
            path.write_bytes(original)
            with self.assertRaises(UnicodeEncodeError):
                write_java_argfile(path, "-Dmfqm.bad=" + unencodable + "\n")
            self.assertEqual(path.read_bytes(), original)


if __name__ == "__main__":
    unittest.main()
