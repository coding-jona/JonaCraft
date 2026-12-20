#!/usr/bin/env python3
"""Audit and stage the foundation's installable development JARs, not a release pack."""
import argparse
import hashlib
import json
import pathlib
import re
import shutil
import zipfile

# The example is intentionally separate from the installable content set.
PROJECTS = (
    ("core", "jonacraft-core", "jonacraft_core", "core", False),
    ("terra", "jonacraft-terra", "jonacraft_terra", "terra", False),
    ("atmosphere", "jonacraft-atmosphere", "jonacraft_atmosphere", "atmosphere", False),
    ("examples/core-bridge", "jonacraft-core-example", "jonacraft_example", "example", True),
)
PREFIX = "io/github/codingjona/jonacraft/"
LIMIT_BYTES = 5_000_000_000
VERSION = re.compile(r"[0-9]+\.[0-9]+\.[0-9]+(?:-[A-Za-z0-9.-]+)?\Z")


def require(condition, message):
    if not condition:
        raise ValueError(message)


def platform(root):
    values = {}
    for line in (root / "gradle.properties").read_text(encoding="utf-8").splitlines():
        if line.startswith(("minecraft_version=", "loader_version=", "fabric_api_version=", "core_version=")):
            key, value = line.split("=", 1)
            require(key not in values, f"Duplicate platform property: {key}")
            values[key] = value
    require(set(values) == {"minecraft_version", "loader_version", "fabric_api_version", "core_version"},
            "Missing pinned Gradle platform property")
    require(all(values.values()), "Empty pinned Gradle platform property")
    return values


def find_jar(root, project, stem):
    jars = sorted((root / project / "build/libs").glob("*.jar"))
    candidates = [p for p in jars if not p.name.endswith(("-sources.jar", "-dev.jar", "-javadoc.jar"))]
    require(len(candidates) == 1, f"{project}: expected exactly one runtime JAR, found {len(candidates)}")
    jar = candidates[0]
    require(jar.name.startswith(stem + "-"), f"{project}: unexpected runtime archive {jar.name}")
    return jar


def sha256(path):
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def inspect(jar, stem, mod_id, owner, development_only, pinned, license_bytes):
    with zipfile.ZipFile(jar) as archive:
        names = archive.namelist()
        require(len(names) == len(set(names)), f"{jar.name}: duplicate ZIP path")
        require(all(not name.startswith(("/", "\\")) and ".." not in name.split("/") and "\\" not in name
                    for name in names), f"{jar.name}: unsafe ZIP path")
        require("fabric.mod.json" in names, f"{jar.name}: no Fabric metadata")
        require(archive.getinfo("fabric.mod.json").file_size <= 64 * 1024, f"{jar.name}: oversized metadata")
        metadata = json.loads(archive.read("fabric.mod.json"))
        require(metadata.get("id") == mod_id and metadata.get("schemaVersion") == 1,
                f"{jar.name}: incorrect mod identity/schema")
        version = metadata.get("version")
        require(isinstance(version, str) and VERSION.fullmatch(version), f"{jar.name}: unresolved/invalid version")
        require(jar.name == f"{stem}-{version}.jar", f"{jar.name}: filename/metadata version mismatch")
        if mod_id in ("jonacraft_core", "jonacraft_example"):
            require(version == pinned["core_version"], f"{jar.name}: Core version mismatch")
        require(metadata.get("license") == "MIT" and "LICENSE_JonaCraft" in names
                and archive.read("LICENSE_JonaCraft") == license_bytes, f"{jar.name}: missing/changed project license")
        require(metadata.get("environment") == "*", f"{jar.name}: unexpected environment")
        dependencies = metadata.get("depends", {})
        require(dependencies.get("minecraft") == pinned["minecraft_version"]
                and dependencies.get("fabricloader") == ">=" + pinned["loader_version"]
                and dependencies.get("java") == ">=21" and "fabric-api" in dependencies,
                f"{jar.name}: platform metadata mismatch")
        if mod_id != "jonacraft_core":
            require(dependencies.get("jonacraft_core") == ">=" + pinned["core_version"],
                    f"{jar.name}: Core dependency mismatch")
        else:
            require(not any(key.startswith("jonacraft_") for key in dependencies),
                    f"{jar.name}: Core must not depend on gameplay modules")
        require(not metadata.get("jars"), f"{jar.name}: unexpected nested dependency archive")
        classes = [name for name in names if name.endswith(".class")]
        require(classes and all(name.startswith(PREFIX + owner + "/") for name in classes),
                f"{jar.name}: missing owned classes or bundled foreign classes")
        # ZIPs may contain directory entries (e.g. data/minecraft/) even though
        # only legitimate namespaced tag additions are actually present there.
        files = [entry.filename for entry in archive.infolist() if not entry.is_dir()]
        unexpected = [name for name in files
                      if name.endswith((".java", ".jar"))
                      or name.startswith("assets/minecraft/")
                      or (name.startswith("data/minecraft/") and not name.startswith("data/minecraft/tags/"))]
        require(not unexpected, f"{jar.name}: unexpected source, nested JAR or bundled vanilla assets/data: {unexpected[:3]}")
        entrypoints = metadata.get("entrypoints", {})
        require(set(entrypoints) == ({"main", "client"} if owner == "atmosphere" else {"main"}),
                f"{jar.name}: unexpected entrypoint types")
        for group in entrypoints.values():
            require(isinstance(group, list) and bool(group), f"{jar.name}: empty entrypoint group")
            for entry in group:
                require(isinstance(entry, str), f"{jar.name}: unsupported entrypoint declaration")
                name = entry.replace(".", "/") + ".class"
                require(name in classes, f"{jar.name}: missing entrypoint class {name}")
                with archive.open(name) as stream:
                    header = stream.read(8)
                require(len(header) == 8 and header[:4] == b"\xca\xfe\xba\xbe"
                        and int.from_bytes(header[6:8], "big") == 65,
                        f"{jar.name}: entrypoint is not Java 21 bytecode")
        require(archive.testzip() is None, f"{jar.name}: damaged ZIP entry")
    return {"id": mod_id, "version": version, "filename": jar.name, "bytes": jar.stat().st_size,
            "sha256": sha256(jar), "development_only": development_only}


def audit(root, destination, commit):
    require(re.fullmatch(r"[0-9a-f]{40}", commit) is not None, "Use an exact 40-character Git commit SHA")
    require(not destination.exists() and not destination.is_symlink(), "Refusing to overwrite staged artifacts")
    pinned = platform(root)
    license_bytes = (root / "LICENSE").read_bytes()
    records = []
    inputs = []
    for project, stem, mod_id, owner, dev in PROJECTS:
        jar = find_jar(root, project, stem)
        records.append(inspect(jar, stem, mod_id, owner, dev, pinned, license_bytes))
        inputs.append(jar)
    content_bytes = sum(record["bytes"] for record in records if not record["development_only"])
    total_bytes = sum(record["bytes"] for record in records)
    require(total_bytes <= LIMIT_BYTES, f"Development JARs exceed {LIMIT_BYTES} bytes")
    manifest = {
        "schemaVersion": 1, "commit": commit, "classification": "development-only-not-a-release",
        "platform": pinned, "modules": records, "project_content_jar_bytes": content_bytes,
        "all_project_jar_bytes": total_bytes, "project_jar_budget_bytes": LIMIT_BYTES,
        "limitations": "Project runtime JARs only; external dependencies, final pack and gameplay are not verified.",
    }
    destination.mkdir(parents=True, exist_ok=False)
    for jar, record in zip(inputs, records):
        target = destination / jar.name
        shutil.copyfile(jar, target)
        require(sha256(target) == record["sha256"], f"{jar.name}: bytes changed during staging")
    (destination / "manifest.json").write_text(json.dumps(manifest, indent=2) + "\n", encoding="utf-8")
    print(f"Artifact audit passed: {len(records)} runtime JARs, {content_bytes} content bytes, "
          f"{total_bytes} bytes including development example; final pack size unverified.")
    return manifest


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--root", type=pathlib.Path, default=pathlib.Path("."))
    parser.add_argument("--destination", type=pathlib.Path, required=True)
    parser.add_argument("--commit", required=True)
    args = parser.parse_args()
    try:
        audit(args.root, args.destination, args.commit)
    except (OSError, ValueError, zipfile.BadZipFile) as exc:
        parser.exit(1, f"Artifact audit failed: {exc}\n")


if __name__ == "__main__":
    main()
