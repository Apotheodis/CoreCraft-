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
    public static void bedrockTargetDistanceFilterChecksComparisonAndMissingTarget(GameTestHelper helper) {
        var nearEnough = BedrockEntityEventRuntime.evaluateTargetDistance(
            3.5, JsonParser.parseString("6"), "<="
        );
        helper.assertTrue(nearEnough.supported() && nearEnough.matches(),
            "target_distance less-than-or-equal compares the current target distance");

        var fartherThan = BedrockEntityEventRuntime.evaluateTargetDistance(
            8.0, JsonParser.parseString("6"), ">"
        );
        helper.assertTrue(fartherThan.supported() && fartherThan.matches(),
            "target_distance greater-than compares the current target distance");

        var exact = BedrockEntityEventRuntime.evaluateTargetDistance(
            6.0, JsonParser.parseString("6"), "=="
        );
        helper.assertTrue(exact.supported() && exact.matches(),
            "target_distance supports exact numeric comparison");

        var noTarget = BedrockEntityEventRuntime.evaluateTargetDistance(
            null, JsonParser.parseString("6"), "<="
        );
        helper.assertTrue(noTarget.supported() && !noTarget.matches(),
            "an entity without a current target does not satisfy target_distance");

        var invalidValue = BedrockEntityEventRuntime.evaluateTargetDistance(
            3.5, JsonParser.parseString("\"close\""), "<="
        );
        helper.assertTrue(!invalidValue.supported() && !invalidValue.matches(),
            "non-numeric target_distance values fail closed");

        var invalidNumber = BedrockEntityEventRuntime.evaluateTargetDistance(
            3.5, JsonParser.parseString("1e999"), "<="
        );
        helper.assertTrue(!invalidNumber.supported() && !invalidNumber.matches(),
            "non-finite target_distance values fail closed");

        var unsupportedOperator = BedrockEntityEventRuntime.evaluateTargetDistance(
            3.5, JsonParser.parseString("6"), "contains"
        );
        helper.assertTrue(!unsupportedOperator.supported() && !unsupportedOperator.matches(),
            "unsupported target_distance operators fail closed");
        helper.succeed();
    }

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

    @PrefixGameTestTemplate(false)
    @GameTest(template = "webprojectilegametests.empty", templateNamespace = "corecraft", batch = "corecraft", timeoutTicks = 40)
    public static void bedrockComponentGroupFilterChecksActiveGroupsAndOperators(GameTestHelper helper) {
        java.util.Set<String> activeGroups = java.util.Set.of("cc:boat_ready", "cc:swimming");
        var present = BedrockEntityEventRuntime.evaluateHasComponentGroup(
            activeGroups, JsonParser.parseString("\"cc:boat_ready\""), "=="
        );
        helper.assertTrue(present.supported() && present.matches(),
            "an active Bedrock component group must match has_component_group");

        var absent = BedrockEntityEventRuntime.evaluateHasComponentGroup(
            activeGroups, JsonParser.parseString("\"cc:boat_broken\""), "=="
        );
        helper.assertTrue(absent.supported() && !absent.matches(),
            "an inactive Bedrock component group must not match");

        var negated = BedrockEntityEventRuntime.evaluateHasComponentGroup(
            activeGroups, JsonParser.parseString("\"cc:boat_broken\""), "!="
        );
        helper.assertTrue(negated.supported() && negated.matches(),
            "the not-equal operator must invert component-group membership");

        var notNegated = BedrockEntityEventRuntime.evaluateHasComponentGroup(
            activeGroups, JsonParser.parseString("\"cc:boat_ready\""), "not"
        );
        helper.assertTrue(notNegated.supported() && !notNegated.matches(),
            "the Bedrock not operator must reject an active component group");

        var malformed = BedrockEntityEventRuntime.evaluateHasComponentGroup(
            activeGroups, JsonParser.parseString("[]"), "=="
        );
        helper.assertTrue(!malformed.supported() && !malformed.matches(),
            "malformed component-group values must fail closed");

        var unsupportedOperator = BedrockEntityEventRuntime.evaluateHasComponentGroup(
            activeGroups, JsonParser.parseString("\"cc:boat_ready\""), ">"
        );
        helper.assertTrue(!unsupportedOperator.supported() && !unsupportedOperator.matches(),
            "unsupported component-group operators must fail closed");
        helper.succeed();
    }

}
