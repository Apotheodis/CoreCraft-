import unittest
from pathlib import Path


ROOT = Path(__file__).resolve().parents[1]
LOADERS = ("forge-1.20.1", "neoforge-1.21.1")


class BedrockPlaySoundSourceTests(unittest.TestCase):
    def test_both_loader_runtimes_use_the_same_targeted_packet_implementation(self):
        runtime_path = Path("src/main/java/dev/theosis/corecraft/entity/BedrockEntityEventRuntime.java")
        runtimes = []
        for loader in LOADERS:
            source = (ROOT / loader / runtime_path).read_text(encoding="utf-8")
            runtimes.append(source)
            self.assertIn("ClientboundSoundPacket", source)
            self.assertIn("serverLevel.getServer().getPlayerList().getPlayers()", source)
            self.assertIn("player.connection.send(new ClientboundSoundPacket", source)
            self.assertIn('"@a[r=15]"', source)
            self.assertIn("player.level() == serverLevel", source)
            self.assertIn("player.distanceToSqr(soundX, soundY, soundZ)", source)
            self.assertIn("recipientVolume = minimumVolume", source)
            self.assertIn('static Vec3 parseBedrockPlaySoundPosition', source)
            self.assertIn('static boolean isValidBedrockPlaySoundParameters', source)
        self.assertEqual(runtimes[0], runtimes[1])

    def test_source_pack_play_sound_game_tests_cover_selectors_and_parameters(self):
        test_path = Path("src/main/java/dev/theosis/corecraft/entity/BedrockPlaySoundGameTests.java")
        for loader in LOADERS:
            source = (ROOT / loader / test_path).read_text(encoding="utf-8")
            self.assertIn("bedrockPlaySoundSelectorsRespectAllAndRadiusFifteen", source)
            self.assertIn("bedrockPlaySoundParsesCompactAndStandardRelativePositions", source)
            self.assertIn("bedrockPlaySoundAcceptsBedrockPitchAndVolumeRanges", source)


if __name__ == "__main__":
    unittest.main()
