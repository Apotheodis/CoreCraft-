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


    @PrefixGameTestTemplate(false)
    @GameTest(template = "webprojectilegametests.empty", templateNamespace = "corecraft", batch = "corecraft", timeoutTicks = 40)
    public static void bedrockHasComponentFilterChecksComponentMembership(GameTestHelper helper) {
        java.util.Set<String> activeComponentIds = java.util.Set.of(
            "minecraft:health", "minecraft:movement", "minecraft:attack"
        );
        var rootComponent = BedrockEntityEventRuntime.evaluateHasComponent(
            activeComponentIds, JsonParser.parseString("\"minecraft:health\""), "=="
        );
        helper.assertTrue(rootComponent.supported() && rootComponent.matches(),
            "a root Bedrock component must satisfy has_component");

        var activeGroupComponent = BedrockEntityEventRuntime.evaluateHasComponent(
            activeComponentIds, JsonParser.parseString("\"minecraft:attack\""), "equals"
        );
        helper.assertTrue(activeGroupComponent.supported() && activeGroupComponent.matches(),
            "a component from an active group must satisfy has_component");

        var absentComponent = BedrockEntityEventRuntime.evaluateHasComponent(
            activeComponentIds, JsonParser.parseString("\"minecraft:collision_box\""), "=="
        );
        helper.assertTrue(absentComponent.supported() && !absentComponent.matches(),
            "an absent Bedrock component must not satisfy has_component");

        var negatedComponent = BedrockEntityEventRuntime.evaluateHasComponent(
            activeComponentIds, JsonParser.parseString("\"minecraft:collision_box\""), "not"
        );
        helper.assertTrue(negatedComponent.supported() && negatedComponent.matches(),
            "the not operator must invert component membership");

        var invalidValue = BedrockEntityEventRuntime.evaluateHasComponent(
            activeComponentIds, JsonParser.parseString("[]"), "=="
        );
        helper.assertTrue(!invalidValue.supported() && !invalidValue.matches(),
            "malformed component values must fail closed");
        helper.succeed();
    }


}
