"""Generate an original 32x32 translucent rain-impact sprite; no external image input."""
from pathlib import Path
import math
import struct
import zlib
import sys

SIZE = 32
OUTPUT = Path(__file__).resolve().parents[1] / "src/main/resources/assets/jonacraft_atmosphere/textures/particle/rain_splash.png"

def pixel(x, y):
    # A shallow water arc and separated droplets, handcrafted palette; transparent outside.
    dx = (x - 15.5) / 12
    dy = (y - 19.5) / 5
    ring = abs(math.sqrt(dx*dx + dy*dy) - 1)
    alpha = max(0, 1 - ring * 9)
    alpha *= 0.75 if y < 19 else 0.95
    for cx, cy, radius in ((9, 12, 1.7), (15, 8, 1.25), (22, 12, 1.5), (26, 16, 1.1)):
        drop = max(0, 1 - math.hypot(x-cx, y-cy)/radius)
        alpha = max(alpha, drop)
    return bytes((159, 207, 220, round(220 * alpha))) if alpha > 0 else bytes(4)

def chunk(kind, payload):
    return struct.pack(">I", len(payload)) + kind + payload + struct.pack(">I", zlib.crc32(kind + payload))

def png():
    raw = b"".join(b"\0" + b"".join(pixel(x,y) for x in range(SIZE)) for y in range(SIZE))
    return (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", SIZE,SIZE,8,6,0,0,0))
            + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b""))

if __name__ == "__main__":
    if sys.argv[1:] == ["--check"]:
        if OUTPUT.read_bytes() != png():
            raise SystemExit("Generated sprite differs from committed PNG")
        print("Original Atmosphere sprite: exact reproducibility passed")
    elif not sys.argv[1:]:
        with OUTPUT.open("xb") as file:
            file.write(png())
    else:
        raise SystemExit("Usage: generate_splash.py [--check]")
