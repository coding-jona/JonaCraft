"""Synthetic fixture tests; actual Gradle-produced artifacts are audited separately in CI."""
import contextlib
import hashlib
import io
import json
import pathlib
import tempfile
import unittest
import zipfile

import audit_artifacts as audit


class ArtifactTests(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.root = pathlib.Path(self.temp.name)
        self.destination = self.root / "staging"
        (self.root / "LICENSE").write_bytes(b"fixture license")
        (self.root / "gradle.properties").write_text(
            "minecraft_version=1.21.1\nloader_version=0.16.14\n"
            "fabric_api_version=0.116.7+1.21.1\ncore_version=0.0.1-alpha.1\n")
        for project, stem, mod_id, owner, development_only in audit.PROJECTS:
            self.jar(project, stem, mod_id, owner)

    def jar(self, project, stem, mod_id, owner, *, mutation=None, extra=None, class_bytes=None):
        directory = self.root / project / "build/libs"
        directory.mkdir(parents=True, exist_ok=True)
        version = "0.0.1-alpha.1"
        entry = "io.github.codingjona.jonacraft." + owner + ".Initializer"
        entries = {"main": [entry]}
        if owner == "atmosphere":
            entries["client"] = [entry + "Client"]
        metadata = {"schemaVersion": 1, "id": mod_id, "version": version, "license": "MIT",
                    "environment": "*", "entrypoints": entries,
                    "depends": {"minecraft": "1.21.1", "fabricloader": ">=0.16.14",
                                "java": ">=21", "fabric-api": "*"}}
        if owner != "core":
            metadata["depends"]["jonacraft_core"] = ">=0.0.1-alpha.1"
        if mutation:
            mutation(metadata)
        target = directory / f"{stem}-{version}.jar"
        with zipfile.ZipFile(target, "w") as archive:
            archive.writestr("fabric.mod.json", json.dumps(metadata))
            archive.writestr("LICENSE_JonaCraft", b"fixture license")
            for group in entries.values():
                for cls in group:
                    archive.writestr(cls.replace(".", "/") + ".class", class_bytes or bytes.fromhex("cafebabe00000041"))
            for path, data in (extra or {}).items():
                archive.writestr(path, data)
        return target

    def audit(self):
        with contextlib.redirect_stdout(io.StringIO()):
            return audit.audit(self.root, self.destination, "a" * 40)

    def replace_core(self, **kwargs):
        return self.jar(*audit.PROJECTS[0][:4], **kwargs)

    def refuse(self, pattern):
        with self.assertRaisesRegex(ValueError, pattern):
            self.audit()
        self.assertFalse(self.destination.exists())

    def test_manifest_and_exact_staging(self):
        sources = self.root / "core/build/libs/jonacraft-core-0.0.1-alpha.1-sources.jar"
        sources.write_bytes(b"not runtime")
        manifest = self.audit()
        self.assertEqual(len(manifest["modules"]), 4)
        self.assertEqual(sum(m["development_only"] for m in manifest["modules"]), 1)
        self.assertEqual(manifest, json.loads((self.destination / "manifest.json").read_text()))
        self.assertEqual(len(list(self.destination.iterdir())), 5)
        for record in manifest["modules"]:
            data = (self.destination / record["filename"]).read_bytes()
            self.assertEqual(record["bytes"], len(data))
            self.assertEqual(record["sha256"], hashlib.sha256(data).hexdigest())
        self.assertEqual(manifest["project_content_jar_bytes"],
                         sum(m["bytes"] for m in manifest["modules"] if not m["development_only"]))
        with self.assertRaisesRegex(ValueError, "overwrite"):
            self.audit()

    def test_duplicate_runtime(self):
        (self.root / "core/build/libs/jonacraft-core-stale.jar").touch()
        self.refuse("exactly one runtime")

    def test_mismatched_metadata(self):
        self.replace_core(mutation=lambda m: m.update(id="other"))
        self.refuse("identity/schema")

    def test_bad_version(self):
        self.replace_core(mutation=lambda m: m.update(version="${version}"))
        self.refuse("invalid version")

    def test_wrong_platform(self):
        self.replace_core(mutation=lambda m: m["depends"].update(minecraft="1.20"))
        self.refuse("platform metadata")

    def test_foreign_class(self):
        self.replace_core(extra={"net/minecraft/World.class": b"foreign"})
        self.refuse("foreign classes")

    def test_vanilla_tag_directories_are_allowed(self):
        self.jar(*audit.PROJECTS[1][:4], extra={
            "data/": b"", "data/minecraft/": b"", "data/minecraft/tags/": b"",
            "data/minecraft/tags/block/": b"", "data/minecraft/tags/block/mineable/axe.json": b"{}"})
        self.audit()

    def test_vanilla_non_tag_data(self):
        self.replace_core(extra={"data/minecraft/recipe/stone.json": b"foreign"})
        self.refuse("vanilla assets/data")

    def test_vanilla_asset(self):
        self.replace_core(extra={"assets/minecraft/textures/block/stone.png": b"foreign"})
        self.refuse("vanilla assets")

    def test_wrong_bytecode(self):
        self.replace_core(class_bytes=bytes.fromhex("cafebabe0000003d"))
        self.refuse("Java 21")

    def test_missing_entrypoint(self):
        self.replace_core(mutation=lambda m: m["entrypoints"].update(main=["wrong.Missing"]))
        # An empty/missing or foreign entrypoint must fail regardless of check order.
        self.refuse("owned classes|entrypoint")

    def test_unsafe_path(self):
        self.replace_core(extra={"../outside": b"bad"})
        self.refuse("unsafe ZIP path")


if __name__ == "__main__":
    unittest.main()
