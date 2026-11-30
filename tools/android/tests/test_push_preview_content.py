"""The writer command transfers a whole compiled batch before publishing it."""

import subprocess
import sys
import unittest
from pathlib import Path
from unittest.mock import patch

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

import push_preview_content as writer  # noqa: E402


class WriterTest(unittest.TestCase):
    def setUp(self):
        self.commands = []
        self.payload = []
        self.fail_at = None
        self.example = writer.REPOSITORY / "content/example"

    def run_command(self, argv, *, stdin=None, check):
        self.assertTrue(check)
        self.commands.append(argv)
        if "--compile" in argv:
            self.assertEqual(argv[2], str(self.example))
            if self.fail_at == "compile":
                raise subprocess.CalledProcessError(1, argv)
            data = Path(argv[-1]) / "data"
            data.mkdir()
            for name in writer.PAYLOAD:
                (data / f"{name}.json").write_bytes(name.encode())
        elif stdin is not None:
            self.assertTrue(argv[-1].startswith("run-as app.seerah.preview sh -c "))
            self.payload.append(stdin.read())
            if self.fail_at == "transfer":
                raise subprocess.CalledProcessError(1, argv)

    def test_publishes_all_eight_files_with_serial(self):
        with patch.object(writer.subprocess, "run", side_effect=self.run_command):
            batch = writer.publish(self.example, serial="example-device")

        for command in self.commands[1:]:
            self.assertEqual(command[:5], ["adb", "-s", "example-device", "shell", "-T"])
        self.assertEqual(self.payload, [name.encode() for name in writer.PAYLOAD])
        self.assertIn(f"/inbox/{batch}/data", self.commands[1][-1])
        self.assertIn("mv -f", self.commands[-1][-1])

    def test_failed_compile_makes_no_adb_calls(self):
        self.fail_at = "compile"
        with (
            patch.object(writer.subprocess, "run", side_effect=self.run_command),
            self.assertRaises(subprocess.CalledProcessError),
        ):
            writer.publish(self.example)
        self.assertEqual(len(self.commands), 1)

    def test_failed_transfer_cleans_staging_without_publishing(self):
        self.fail_at = "transfer"
        with (
            patch.object(writer.subprocess, "run", side_effect=self.run_command),
            self.assertRaises(subprocess.CalledProcessError),
        ):
            writer.publish(self.example)
        self.assertIn("rm -r", self.commands[-1][-1])
        self.assertFalse(any("mv -f" in command[-1] for command in self.commands))
