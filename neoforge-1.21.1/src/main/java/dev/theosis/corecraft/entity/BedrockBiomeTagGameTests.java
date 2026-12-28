package dev.theosis.corecraft.entity;

import com.google.gson.JsonParser;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Deterministic tests for Bedrock biome-tag to Java biome-tag mappings. */
@GameTestHolder("corecraft")
public final class BedrockBiomeTagGameTests {
    private BedrockBiomeTagGameTests() {}

    @PrefixGameTestTemplate(false)
    @GameTest(template = "webprojectilegametests.empty", templateNamespace = "corecraft", batch = "corecraft", timeoutTicks = 40)
    public static void bedrockBiomeTagEvaluatorMapsDesertAndOperators(GameTestHelper helper) {
        Holder<Biome> desert = helper.getLevel().registryAccess()
            .registryOrThrow(Registries.BIOME).getHolderOrThrow(Biomes.DESERT);
        var desertMatch = BedrockEntityEventRuntime.evaluateHasBiomeTag(
            desert, JsonParser.parseString("\"desert\""), "=="
        );
        helper.assertTrue(desertMatch.supported() && desertMatch.matches(),
            "the Bedrock desert tag must include the Java desert biome");

        var oceanDoesNotMatch = BedrockEntityEventRuntime.evaluateHasBiomeTag(
            desert, JsonParser.parseString("\"ocean\""), "=="
        );
        helper.assertTrue(oceanDoesNotMatch.supported() && !oceanDoesNotMatch.matches(),
            "the Java desert biome must not match the Bedrock ocean tag");

        var notOceanMatches = BedrockEntityEventRuntime.evaluateHasBiomeTag(
            desert, JsonParser.parseString("\"ocean\""), "!="
        );
        helper.assertTrue(notOceanMatches.supported() && notOceanMatches.matches(),
            "the Bedrock not-equal operator must invert biome-tag membership");

        var unknownTag = BedrockEntityEventRuntime.evaluateHasBiomeTag(
            desert, JsonParser.parseString("\"unknown_tag\""), "=="
        );
        helper.assertTrue(!unknownTag.supported() && !unknownTag.matches(),
            "unknown Bedrock biome tags must fail closed");

        var unsupportedOperator = BedrockEntityEventRuntime.evaluateHasBiomeTag(
            desert, JsonParser.parseString("\"desert\""), ">"
        );
        helper.assertTrue(!unsupportedOperator.supported() && !unsupportedOperator.matches(),
            "unsupported biome-tag operators must fail closed");
        helper.succeed();
    }
}
