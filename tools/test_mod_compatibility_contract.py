import tomllib
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
LOADERS = {
    "forge-1.20.1": {
        "metadata": ROOT / "forge-1.20.1/src/main/resources/META-INF/mods.toml",
        "entrypoint": ROOT / "forge-1.20.1/src/main/java/dev/theosis/corecraft/CoreCraftMod.java",
        "client_events": ROOT / "forge-1.20.1/src/main/java/dev/theosis/corecraft/client/ClientEvents.java",
        "ftb_bridge": ROOT / "forge-1.20.1/src/main/java/dev/theosis/corecraft/compat/FtbQuestsBridge.java",
        "config": ROOT / "forge-1.20.1/src/main/java/dev/theosis/corecraft/config/CoreCraftConfig.java",
    },
    "neoforge-1.21.1": {
        "metadata": ROOT / "neoforge-1.21.1/src/main/resources/META-INF/neoforge.mods.toml",
        "entrypoint": ROOT / "neoforge-1.21.1/src/main/java/dev/theosis/corecraft/CoreCraftMod.java",
        "client_events": ROOT / "neoforge-1.21.1/src/main/java/dev/theosis/corecraft/client/ClientEvents.java",
        "ftb_bridge": ROOT / "neoforge-1.21.1/src/main/java/dev/theosis/corecraft/compat/FtbQuestsBridge.java",
        "config": ROOT / "neoforge-1.21.1/src/main/java/dev/theosis/corecraft/config/CoreCraftConfig.java",
    },
}


def read_text(path: Path) -> str:
    return path.read_text(encoding="utf-8")


def load_metadata(path: Path) -> dict:
    # The build expands this placeholder; substitute the mod ID so Python's
    # strict TOML parser can validate the source template itself.
    source = read_text(path).replace("${mod_id}", "corecraft")
    return tomllib.loads(source)


class ModCompatibilityContractTests(unittest.TestCase):
    def test_required_and_optional_dependencies_are_declared_accurately(self):
        for loader, files in LOADERS.items():
            with self.subTest(loader=loader):
                data = load_metadata(files["metadata"])
                dependencies = data["dependencies"]["corecraft"]
                by_id = {dependency["modId"]: dependency for dependency in dependencies}

                loader_id = "forge" if loader.startswith("forge-") else "neoforge"
                for required_id in (loader_id, "minecraft", "azurelib"):
                    self.assertIn(required_id, by_id)

                self.assertIn("fancytabsections", by_id)
                self.assertIn("ftbquests", by_id)

                if loader.startswith("forge-"):
                    for required_id in (loader_id, "minecraft", "azurelib"):
                        self.assertTrue(by_id[required_id]["mandatory"])
                    self.assertFalse(by_id["fancytabsections"]["mandatory"])
                    self.assertEqual(by_id["fancytabsections"]["side"], "CLIENT")
                    self.assertFalse(by_id["ftbquests"]["mandatory"])
                    self.assertEqual(by_id["ftbquests"]["side"], "BOTH")
                    self.assertEqual(by_id["fancytabsections"]["versionRange"], "[7.0,)")
                    self.assertEqual(by_id["ftbquests"]["versionRange"], "[2001.4,)")
                else:
                    for required_id in (loader_id, "minecraft", "azurelib"):
                        self.assertEqual(by_id[required_id]["type"], "required")
                    self.assertEqual(by_id["fancytabsections"]["type"], "optional")
                    self.assertEqual(by_id["fancytabsections"]["side"], "CLIENT")
                    self.assertEqual(by_id["ftbquests"]["type"], "optional")
                    self.assertEqual(by_id["ftbquests"]["side"], "BOTH")
                    self.assertEqual(by_id["fancytabsections"]["versionRange"], "[7.0,)")
                    self.assertEqual(by_id["ftbquests"]["versionRange"], "[2101.1,)")

    def test_optional_integrations_are_guarded_and_fail_softly(self):
        for loader, files in LOADERS.items():
            with self.subTest(loader=loader):
                source = read_text(files["entrypoint"])
                self.assertIn(
                    'CoreCraftConfig.get().enableFancyTabSections && ModList.get().isLoaded("fancytabsections")',
                    source,
                )
                self.assertIn("catch (LinkageError | RuntimeException integrationFailure)", source)
                self.assertIn("FancyTabIntegration.register(", source)
                self.assertIn("FTB Quests API detection failed", source)
                self.assertIn("Core Craft progression remains available", source)

    def test_client_renderer_subscribers_are_client_only(self):
        forge = read_text(LOADERS["forge-1.20.1"]["client_events"])
        neo = read_text(LOADERS["neoforge-1.21.1"]["client_events"])
        self.assertIn("value = Dist.CLIENT", forge)
        self.assertIn("value = Dist.CLIENT", neo)

    def test_common_bootstrap_and_ftb_bridge_do_not_link_client_or_ftb_classes(self):
        for loader, files in LOADERS.items():
            with self.subTest(loader=loader):
                entrypoint = read_text(files["entrypoint"])
                bridge = read_text(files["ftb_bridge"])
                self.assertNotIn("net.minecraft.client", entrypoint)
                self.assertNotIn("net.minecraft.client", bridge)
                self.assertFalse(
                    any(line.strip().startswith("import dev.ftb.") for line in bridge.splitlines())
                )
                self.assertIn('"dev.ftb.mods.ftbquests.quest.ServerQuestFile"', bridge)

    def test_optional_api_references_are_confined_to_integration_adapters(self):
        for loader, files in LOADERS.items():
            with self.subTest(loader=loader):
                source_root = ROOT / loader / "src/main/java"
                java_sources = {
                    path.relative_to(source_root): read_text(path)
                    for path in source_root.rglob("*.java")
                }
                fancy_references = {
                    path for path, source in java_sources.items()
                    if "net.mcexpanded.fancytabsections" in source
                }
                ftb_references = {
                    path for path, source in java_sources.items()
                    if "dev.ftb.mods.ftbquests" in source
                }
                self.assertEqual(
                    fancy_references,
                    {
                        Path("dev/theosis/corecraft/compat/FancyTabIntegration.java"),
                        Path("dev/theosis/corecraft/tabs/CoreCraftSection.java"),
                    },
                    "Fancy Tab Sections references must stay in its isolated adapter surface",
                )
                self.assertEqual(
                    ftb_references,
                    {Path("dev/theosis/corecraft/compat/FtbQuestsBridge.java")},
                    "FTB Quests class names must stay in its reflective bridge",
                )

                entrypoint = java_sources[Path("dev/theosis/corecraft/CoreCraftMod.java")]
                fancy_bridge = java_sources[Path("dev/theosis/corecraft/compat/FancyTabIntegration.java")]
                fancy_section = java_sources[Path("dev/theosis/corecraft/tabs/CoreCraftSection.java")]
                ftb_bridge = java_sources[Path("dev/theosis/corecraft/compat/FtbQuestsBridge.java")]
                self.assertIn('isLoaded("fancytabsections")', entrypoint)
                self.assertIn("catch (LinkageError | RuntimeException", entrypoint)
                self.assertIn("FancyTabSections.addSection", fancy_bridge)
                self.assertIn("new CoreCraftSection()", fancy_bridge)
                self.assertIn("extends SectionColored", fancy_section)
                self.assertIn("Class.forName(name, false", ftb_bridge)
                self.assertIn("ClassNotFoundException | LinkageError", ftb_bridge)
                self.assertNotIn("import dev.ftb.mods.ftbquests", ftb_bridge)

    def test_common_compatibility_and_config_packages_do_not_link_client_classes(self):
        forbidden_prefixes = (
            "net.minecraft.client.",
            "net.minecraftforge.client.",
            "net.neoforged.neoforge.client.",
        )
        for loader, files in LOADERS.items():
            with self.subTest(loader=loader):
                source_root = ROOT / loader / "src/main/java"
                common_sources = [
                    files["entrypoint"],
                    *sorted((source_root / "dev/theosis/corecraft/compat").rglob("*.java")),
                    *sorted((source_root / "dev/theosis/corecraft/config").rglob("*.java")),
                ]
                for path in common_sources:
                    source = read_text(path)
                    for prefix in forbidden_prefixes:
                        self.assertNotIn(
                            prefix,
                            source,
                            f"{path.relative_to(ROOT)} must not link client-only classes",
                        )

    def test_ftb_progress_mapping_is_opt_in_validated_and_server_authoritative(self):
        for loader, files in LOADERS.items():
            with self.subTest(loader=loader):
                config = read_text(files["config"])
                bridge = read_text(files["ftb_bridge"])
                self.assertIn("Map<String, String> ftbQuestMappings", config)
                self.assertIn("Values normalized = v.copy();", config)
                self.assertIn("normalized.clamp();", config)
                self.assertIn("return CoreCraftConfig.get().enableFtbQuestsBridge && isLoaded();", bridge)
                self.assertIn('o.add("ftbQuestMappings", stringMap(normalized.ftbQuestMappings))', config)
                self.assertIn('ftbQuestId.matches("(?i)[0-9a-f]{16}")', bridge)
                self.assertIn('playerName.matches("[A-Za-z0-9_]{1,16}")', bridge)
                self.assertIn('"ftbquests change_progress "', bridge)
                self.assertIn(".withPermission(2)", bridge)
                self.assertIn("FTB Quests progress sync failed", bridge)

    def test_forge_build_includes_the_forge_maven_for_modlauncher(self):
        forge_build = read_text(ROOT / "forge-1.20.1/build.gradle")
        self.assertIn('name = "MinecraftForge"', forge_build)
        self.assertIn('url = "https://maven.minecraftforge.net/"', forge_build)

    def test_compatibility_docs_do_not_claim_unimplemented_integrations(self):
        compatibility = read_text(ROOT / "docs/COMPATIBILITY.md")
        ftb = read_text(ROOT / "docs/FTB_QUESTS.md")
        self.assertIn("not a blanket guarantee", compatibility)
        self.assertIn("explicitly configured quest ID mappings", compatibility)
        self.assertIn("**optional** companion mod", ftb)
        self.assertIn("ftbQuestMappings", ftb)
        self.assertIn("Core Craft completion and Ruby rewards remain authoritative", ftb)
        self.assertNotIn("no-op apart from debug logging", ftb)
        for stale_id in ("inventory_interactions", "immersiveui", "fwa"):
            self.assertNotIn(stale_id, compatibility)


if __name__ == "__main__":
    unittest.main()
