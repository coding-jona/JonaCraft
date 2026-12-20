"""Harness tests only, using a local deterministic fake process; no Minecraft/EULA acceptance."""
import argparse
import contextlib
import io
import pathlib
import subprocess
import sys
import tempfile
import unittest
from unittest.mock import patch

import server_smoke as smoke

FAKE = """
from pathlib import Path
import sys
p=Path('jonacraft-smoke/jonacraft/core/calendar.jcs')
p.parent.mkdir(parents=True,exist_ok=True)
if not p.exists(): p.write_bytes(b'fake valid state')
valid=p.read_bytes()==b'fake valid state'
executed=0
print('JonaCraft Core scheduler started',flush=True)
for line in sys.stdin:
    command=line.strip()
    if command=='stop': break
    if command=='jonacraft diagnostics':
        print(f'JonaCraft Core: pending=0 accepted={executed} executed={executed}',flush=True)
        if executed: print('jonacraft_example: pending=0 executed=1',flush=True)
        print('Calendar: SPRING day 1/24 revision=0' if valid else 'Calendar unavailable',flush=True)
    elif command=='jonacraft_example':
        executed=1
        print('Example capability result: 12345',flush=True)
    elif command.startswith('execute '):
        print('Terra v1 preview only: habitat=MEADOW, sampled surface=70, chunk digest='+'a'*64,flush=True)
    elif command=='time set night': print('Set the time to 13000',flush=True)
"""


class SmokeHarnessTests(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.root = pathlib.Path(self.temp.name)
        (self.root / smoke.MARKER).write_text("disposable")
        # A synthetic properties fixture, not an actual accepted Minecraft EULA.
        (self.root / "eula.txt").write_text("eula=true\n")
        (self.root / "server.properties").write_text(
            "server-ip=127.0.0.1\nonline-mode=true\nenable-rcon=false\nenable-query=false\n"
            "level-name=jonacraft-smoke\n")
        self.launcher = self.root / "fake.jar"
        self.launcher.touch()
        self.fake = self.root / "fake.py"
        self.fake.write_text(FAKE)

    def tearDown(self):
        self.temp.cleanup()

    def test_properties_and_preflight(self):
        smoke.preflight(self.root, self.launcher)
        eula = self.root / "eula.txt"
        eula.write_text("eula=false\n")
        with self.assertRaises(ValueError):
            smoke.preflight(self.root, self.launcher)
        self.assertEqual(eula.read_text(), "eula=false\n")
        eula.write_text("eula=true\n")
        (self.root / smoke.WORLD).mkdir()
        with self.assertRaises(ValueError):
            smoke.preflight(self.root, self.launcher)
        self.assertTrue((self.root / smoke.WORLD).is_dir())

    def test_non_loopback_and_duplicate_refused(self):
        props = self.root / "server.properties"
        original = props.read_text()
        props.write_text(original.replace("127.0.0.1", "0.0.0.0"))
        with self.assertRaises(ValueError):
            smoke.preflight(self.root, self.launcher)
        props.write_text(original + "level-name=other\n")
        with self.assertRaises(ValueError):
            smoke.preflight(self.root, self.launcher)

    def run_mock(self, expect_failure=False):
        real_popen = subprocess.Popen
        def fake_server(_command, **kwargs):
            return real_popen([sys.executable, "-u", str(self.fake)], **kwargs)
        args = argparse.Namespace(directory=self.root, launcher=self.launcher.name, java="never-real-java",
                                  heap_mb=2048, timeout=5, terra=True, example=True)
        with patch.object(smoke.subprocess, "Popen", side_effect=fake_server), contextlib.redirect_stdout(io.StringIO()) as output:
            if expect_failure:
                with self.assertRaisesRegex(RuntimeError, "Corrupt calendar bytes were overwritten"):
                    smoke.run(args)
            else:
                smoke.run(args)
        if not expect_failure:
            self.assertIn("Dedicated server smoke passed", output.getvalue())
        calendar = self.root / smoke.WORLD / "jonacraft/core/calendar.jcs"
        self.assertEqual(calendar.read_bytes(), b"fake valid state")
        self.assertTrue(all((self.root / f"jonacraft-smoke-{n}.log").exists() for n in (1, 2, 3)))
        self.assertIn("Calendar unavailable", (self.root / "jonacraft-smoke-3.log").read_text())

    def test_full_mock_lifecycle(self):
        self.run_mock()

    def test_overwritten_corruption_is_detected_and_original_restored(self):
        self.fake.write_text(FAKE.replace("executed=0\nprint", "executed=0\nif not valid: p.write_bytes(b'bad rewrite')\nprint"))
        self.run_mock(expect_failure=True)


if __name__ == "__main__":
    unittest.main()
