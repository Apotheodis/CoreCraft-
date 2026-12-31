import tempfile
import unittest
from pathlib import Path

from ci_dedicated_server_smoke import (
    collect_runtime_dependencies,
    loaded_mod_files,
    mod_is_loaded,
    corecraft_initialized,
    prepare_server_directory,
    server_is_ready,
    RCON_PORT,
    _pack_rcon_packet,
    _read_rcon_packet,
)


class DedicatedServerSmokeProfileTests(unittest.TestCase):
    def test_profile_stages_required_content_stack_and_omits_optional_mods(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            libs = root / "libs"
            libs.mkdir()
            required = [
                "azurelib-neo-test.jar",
                "bettercombat-forge-test.jar",
                "player-animation-lib-test.jar",
                "cloth-config-test.jar",
            ]
            for name in required + ["fancytabsections-test.jar", "ftbquests-test.jar"]:
                (libs / name).write_bytes(b"test")

            runtime = collect_runtime_dependencies(libs)
            self.assertEqual({path.name for path in runtime}, set(required))

            run_dir = root / "run"
            mods_dir = run_dir / "mods"
            mods_dir.mkdir(parents=True)
            (mods_dir / "fancytabsections-previous.jar").write_bytes(b"old")
            (mods_dir / "ftbquests-previous.jar").write_bytes(b"old")
            (mods_dir / "corecraft-previous.jar").write_bytes(b"old")
            (mods_dir / "unrelated-old-content-mod.jar").write_bytes(b"old")
            mods_dir, password = prepare_server_directory(run_dir, runtime)
            self.assertEqual({path.name for path in mods_dir.glob("*.jar")}, set(required))
            self.assertGreaterEqual(len(password), 24)
            self.assertEqual((run_dir / "eula.txt").read_text(encoding="utf-8"), "eula=true\n")
            properties = (run_dir / "server.properties").read_text(encoding="utf-8")
            self.assertIn("online-mode=false", properties)
            self.assertIn("spawn-protection=0", properties)
            self.assertIn("enable-rcon=true", properties)
            self.assertIn(f"rcon.password={password}", properties)
            self.assertIn(f"rcon.port={RCON_PORT}", properties)
            self.assertIn("server-ip=127.0.0.1", properties)

    def test_forge_development_profile_uses_deobfuscated_runtime_classpath(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            runtime = []
            for name in ("azurelib.jar", "bettercombat.jar", "player-animation-lib.jar", "cloth-config.jar"):
                jar = root / name
                jar.write_bytes(b"test")
                runtime.append(jar)
            mods_dir, _password = prepare_server_directory(root / "run", runtime, stage_jars=False)
            self.assertEqual(list(mods_dir.glob("*.jar")), [])

    def test_rcon_packet_encoding_and_response_parsing(self):
        import socket
        import struct

        packet = _pack_rcon_packet(7, 2, "list")
        length = struct.unpack("<i", packet[:4])[0]
        self.assertEqual(length, len(packet) - 4)
        self.assertEqual(struct.unpack("<ii", packet[4:12]), (7, 2))
        self.assertEqual(packet[-2:], b"\x00\x00")

        left, right = socket.socketpair()
        try:
            right.sendall(packet)
            self.assertEqual(_read_rcon_packet(left), (7, 2, "list"))
        finally:
            left.close()
            right.close()

    def test_dependency_resolution_fails_closed_for_missing_or_ambiguous_jars(self):
        with tempfile.TemporaryDirectory() as temp:
            libs = Path(temp)
            (libs / "azurelib-one.jar").write_bytes(b"one")
            (libs / "azurelib-two.jar").write_bytes(b"two")
            with self.assertRaises(RuntimeError):
                collect_runtime_dependencies(libs)

    def test_loaded_mod_parser_and_ready_marker_cover_both_loader_log_formats(self):
        log = "\n".join([
            '[main/INFO]: Found mod file "azurelib-neo.jar" [locator: mods folder]',
            "[main/INFO]: Found mod file bettercombat-forge.jar of type MOD",
            '[main/INFO]: Found mod file "player-animation-lib.jar" [locator: mods folder]',
            '[Server thread/INFO]: Done (12.3s)! For help, type "help"',
        ])
        self.assertIn("azurelib-neo.jar", loaded_mod_files(log))
        self.assertIn("bettercombat-forge.jar", loaded_mod_files(log))
        self.assertIn("player-animation-lib.jar", loaded_mod_files(log))
        self.assertTrue(server_is_ready(log))
        self.assertFalse(server_is_ready("Loading server properties"))


    def test_loader_specific_runtime_evidence_for_azurelib_and_bettercombat(self):
        neoforge_log = "\n".join([
            "[main/DEBUG] [mixin/]: Mixing PlayerListMixin from azurelib.neo.mixins.json into net.minecraft.server.players.PlayerList",
            "[Server thread/INFO] [ne.be.lo.WeaponRegistry/]: Encoded Weapon Attribute registry size: 3607 bytes",
            "[Server thread/INFO] [de.th.co.CoreCraftMod/]: Core Craft QuestRegistry loaded 20 quests",
            "[Server thread/INFO] [de.th.co.CoreCraftMod/]: Core Craft PortalSystem restored 0 persistent portals",
        ])
        self.assertTrue(mod_is_loaded(neoforge_log, "azurelib"))
        self.assertTrue(mod_is_loaded(neoforge_log, "bettercombat"))
        self.assertTrue(corecraft_initialized(neoforge_log))
        self.assertFalse(mod_is_loaded(neoforge_log, "ftbquests"))
        self.assertFalse(mod_is_loaded(neoforge_log, "fancytabsections"))
        bridge_only_log = "[CoreCraftMod] Core Craft FtbQuestsBridge: NOT_INSTALLED"
        self.assertFalse(mod_is_loaded(bridge_only_log, "ftbquests"))
        discovered_optional_log = '[main/INFO] Found mod file "ftbquests-neoforge.jar"'
        self.assertTrue(mod_is_loaded(discovered_optional_log, "ftbquests"))


if __name__ == "__main__":
    unittest.main()
