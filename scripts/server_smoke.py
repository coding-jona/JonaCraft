#!/usr/bin/env python3
"""Opt-in disposable dedicated Fabric server lifecycle test; never downloads or accepts an EULA."""
import argparse
import pathlib
import queue
import re
import subprocess
import threading
import time

WORLD = "jonacraft-smoke"
MARKER = ".jonacraft-disposable"
DIGEST = re.compile(r"chunk digest=([0-9a-f]{64})")


def properties(path):
    """Read only the simple unescaped Java-properties syntax expected in this test fixture."""
    result = {}
    for raw in path.read_text(encoding="utf-8").splitlines():
        line = raw.strip()
        if not line or line.startswith(("#", "!")):
            continue
        if "=" not in line or "\\" in line:
            raise ValueError(f"{path.name}: use plain key=value lines for smoke tests")
        key, value = (part.strip() for part in line.split("=", 1))
        if key in result:
            raise ValueError(f"{path.name}: duplicate {key}")
        result[key] = value
    return result


def preflight(root, launcher):
    if (root / MARKER).read_text(encoding="utf-8").strip() != "disposable":
        raise ValueError(f"Create {MARKER} containing 'disposable' in a dedicated test directory")
    if properties(root / "eula.txt").get("eula") != "true":
        raise ValueError("The tester must review and accept Minecraft's EULA separately; this script never does so")
    props = properties(root / "server.properties")
    required = {"server-ip": "127.0.0.1", "online-mode": "true", "enable-rcon": "false",
                "enable-query": "false", "level-name": WORLD}
    for key, value in required.items():
        if props.get(key) != value:
            raise ValueError(f"Disposable fixture requires {key}={value}")
    if not launcher.is_file() or launcher.parent != root or launcher.suffix != ".jar":
        raise ValueError("Provide the prepared Fabric launcher JAR directly inside the test directory")
    if (root / WORLD).exists() or (root / WORLD).is_symlink():
        raise ValueError("Refusing to reuse an existing world. Prepare a fresh disposable directory")
    for number in (1, 2, 3):
        if (root / f"jonacraft-smoke-{number}.log").exists():
            raise ValueError("Refusing to overwrite previous smoke logs")


class Session:
    def __init__(self, root, launcher, java, heap, number, timeout):
        self.events = queue.Queue(maxsize=2048)
        self.timeout = timeout
        self.log = (root / f"jonacraft-smoke-{number}.log").open("x", encoding="utf-8")
        try:
            self.proc = subprocess.Popen([java, f"-Xmx{heap}M", "-jar", str(launcher), "nogui"],
                                         cwd=root, stdin=subprocess.PIPE, stdout=subprocess.PIPE,
                                         stderr=subprocess.STDOUT, text=True, encoding="utf-8",
                                         errors="replace", bufsize=1)
        except BaseException:
            self.log.close()
            raise
        self.reader = threading.Thread(target=self.read, daemon=True)
        self.reader.start()

    def read(self):
        for line in self.proc.stdout:
            self.log.write(line)
            self.log.flush()
            # If output is too fast, fail closed via a missed marker rather than block the server pipe.
            try:
                self.events.put_nowait(line)
            except queue.Full:
                pass

    def wait(self, marker):
        deadline = time.monotonic() + self.timeout
        while time.monotonic() < deadline:
            if self.proc.poll() is not None and self.events.empty():
                raise RuntimeError(f"Server exited ({self.proc.returncode}) before {marker!r}")
            try:
                line = self.events.get(timeout=min(0.25, max(0, deadline - time.monotonic())))
            except queue.Empty:
                continue
            if marker in line:
                return line
        raise TimeoutError(f"Timed out waiting for {marker!r}; inspect the smoke log")

    def send(self, command):
        self.proc.stdin.write(command + "\n")
        self.proc.stdin.flush()

    def stop(self):
        try:
            if self.proc.poll() is None:
                self.send("stop")
            result = self.proc.wait(timeout=self.timeout)
            if result != 0:
                raise RuntimeError(f"Server exit code {result}")
        finally:
            self.close()

    def close(self):
        if self.proc.poll() is None:
            self.proc.terminate()
            try:
                self.proc.wait(timeout=10)
            except subprocess.TimeoutExpired:
                self.proc.kill()
                self.proc.wait(timeout=10)
        self.reader.join(timeout=10)
        self.proc.stdin.close()
        self.proc.stdout.close()
        self.log.close()


def exercise(root, launcher, args, number, corrupt=False):
    session = Session(root, launcher, args.java, args.heap_mb, number, args.timeout)
    try:
        # Lifecycle callback must occur, not merely a successful mod load.
        session.wait("JonaCraft Core scheduler started")
        # SERVER_STARTED is fired after vanilla's Done marker, so use diagnostics as readiness gate.
        session.send("jonacraft diagnostics")
        line = session.wait("JonaCraft Core: pending=")
        if "pending=0" not in line or "executed=0" not in line:
            raise RuntimeError("Core scheduler counters did not reset on new server session")
        session.wait("Calendar unavailable" if corrupt else "Calendar: SPRING day 1/24 revision=0")
        digest = None
        if args.terra and not corrupt:
            session.send("execute in minecraft:overworld positioned 0 64 0 run jonacraft terra preview")
            line = session.wait("Terra v1 preview only:")
            match = DIGEST.search(line)
            if not match:
                raise RuntimeError("Invalid Terra preview digest")
            digest = match.group(1)
        if args.example and not corrupt:
            session.send("jonacraft_example")
            session.wait("Example capability result:")
            session.send("jonacraft diagnostics")
            session.wait("jonacraft_example: pending=0 executed=1")
        if not corrupt:
            session.send("time set night")
            session.wait("Set the time to")
            session.send("jonacraft diagnostics")
            session.wait("Calendar: SPRING day 1/24 revision=0")
        session.stop()
        return digest
    except BaseException:
        if session.proc.poll() is None:
            try:
                session.send("stop")
                session.proc.wait(timeout=15)
            except (OSError, subprocess.TimeoutExpired):
                pass
        if not session.log.closed:
            session.close()
        raise


def run(args):
    root = args.directory.resolve(strict=True)
    launcher = (root / args.launcher).resolve(strict=True)
    preflight(root, launcher)
    calendar = root / WORLD / "jonacraft" / "core" / "calendar.jcs"
    first = exercise(root, launcher, args, 1)
    original = calendar.read_bytes()
    if not original:
        raise RuntimeError("No persisted calendar")
    second = exercise(root, launcher, args, 2)
    if calendar.read_bytes() != original:
        raise RuntimeError("Calendar bytes changed on reload")
    if first != second:
        raise RuntimeError("Terra preview digest changed across world reload")
    # Only the just-created disposable world's file is touched, while no server is running.
    invalid = b"JonaCraft smoke: intentionally invalid"
    try:
        calendar.write_bytes(invalid)
        exercise(root, launcher, args, 3, corrupt=True)
        if calendar.read_bytes() != invalid:
            raise RuntimeError("Corrupt calendar bytes were overwritten")
    finally:
        calendar.write_bytes(original)
    print("Dedicated server smoke passed: 3 clean lifecycles, unchanged calendar on reload, invalid bytes preserved."
          + (" Terra digest stable." if args.terra else "")
          + (" Example capability executed." if args.example else ""))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--directory", type=pathlib.Path, required=True)
    parser.add_argument("--launcher", required=True, help="Prepared Fabric server launcher JAR filename")
    parser.add_argument("--java", default="java")
    parser.add_argument("--heap-mb", type=int, default=2048)
    parser.add_argument("--timeout", type=int, default=180, help="Per startup/marker timeout in seconds")
    parser.add_argument("--terra", action="store_true", help="Require Terra preview command and stable digest")
    parser.add_argument("--example", action="store_true", help="Require optional Core example capability")
    args = parser.parse_args()
    if not 1024 <= args.heap_mb <= 8192 or not 30 <= args.timeout <= 600:
        parser.error("Use 1024–8192 MiB heap and 30–600 second timeout")
    try:
        run(args)
    except (OSError, ValueError, RuntimeError) as exc:
        parser.exit(1, f"Smoke failed: {exc}\n")


if __name__ == "__main__":
    main()
