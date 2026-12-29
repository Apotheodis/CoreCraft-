package dev.theosis.corecraft.entity;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Regression tests for Bedrock targeted playsound command semantics. */
@GameTestHolder("corecraft")
public final class BedrockPlaySoundGameTests {
    private BedrockPlaySoundGameTests() {}

    @PrefixGameTestTemplate(false)
    @GameTest(template = "webprojectilegametests.empty", templateNamespace = "corecraft", batch = "corecraft", timeoutTicks = 40)
    public static void bedrockPlaySoundSelectorsRespectAllAndRadiusFifteen(GameTestHelper helper) {
        helper.assertTrue(BedrockEntityEventRuntime.isSupportedBedrockPlaySoundSelector(null),
            "omitted Bedrock player selector defaults to all players");
        helper.assertTrue(BedrockEntityEventRuntime.isSupportedBedrockPlaySoundSelector("@a"),
            "Bedrock @a selector is supported");
        helper.assertTrue(BedrockEntityEventRuntime.isSupportedBedrockPlaySoundSelector("@a[r=15]"),
            "Bedrock @a radius selector used by the source pack is supported");
        helper.assertTrue(!BedrockEntityEventRuntime.isSupportedBedrockPlaySoundSelector("@s"),
            "self-only selectors remain unsupported for source playsound commands");

        helper.assertTrue(BedrockEntityEventRuntime.isBedrockPlaySoundRecipient(
            "@a", false, 0, 0, 0, 100, 64, -100
        ), "@a selects distant players across dimensions");
        helper.assertTrue(!BedrockEntityEventRuntime.isBedrockPlaySoundRecipient(
            "@a[r=15]", false, 0, 0, 0, 1, 0, 0
        ), "radius selectors do not match players in other dimensions");
        helper.assertTrue(BedrockEntityEventRuntime.isBedrockPlaySoundRecipient(
            "@a[r=15]", true, 0, 0, 0, 15, 0, 0
        ), "radius 15 includes a player exactly on the boundary");
        helper.assertTrue(!BedrockEntityEventRuntime.isBedrockPlaySoundRecipient(
            "@a[r=15]", true, 0, 0, 0, 15.001, 0, 0
        ), "radius 15 excludes players outside the boundary");
        helper.succeed();
    }

    @PrefixGameTestTemplate(false)
    @GameTest(template = "webprojectilegametests.empty", templateNamespace = "corecraft", batch = "corecraft", timeoutTicks = 40)
    public static void bedrockPlaySoundParsesCompactAndStandardRelativePositions(GameTestHelper helper) {
        Vec3 compact = BedrockEntityEventRuntime.parseBedrockPlaySoundPosition(
            new String[] {"playsound", "item.shield.block", "@a[r=15]", "~~~", "1", "2.5", "1"},
            3, 10, 64, -5
        );
        helper.assertTrue(compact != null && compact.equals(new Vec3(10, 64, -5)),
            "compact imported ~~~ coordinates resolve to the entity origin");

        Vec3 standard = BedrockEntityEventRuntime.parseBedrockPlaySoundPosition(
            new String[] {"playsound", "random.break", "@a[r=15]", "~", "~+1", "~-2.5"},
            3, 10, 64, -5
        );
        helper.assertTrue(standard != null && standard.equals(new Vec3(10, 65, -7.5)),
            "standard relative x y z positions preserve coordinate offsets");

        Vec3 invalid = BedrockEntityEventRuntime.parseBedrockPlaySoundPosition(
            new String[] {"playsound", "random.break", "@a", "0", "64", "0"},
            3, 10, 64, -5
        );
        helper.assertTrue(invalid == null,
            "unsupported absolute source positions fail closed");
        helper.succeed();
    }

    @PrefixGameTestTemplate(false)
    @GameTest(template = "webprojectilegametests.empty", templateNamespace = "corecraft", batch = "corecraft", timeoutTicks = 40)
    public static void bedrockPlaySoundAcceptsBedrockPitchAndVolumeRanges(GameTestHelper helper) {
        helper.assertTrue(BedrockEntityEventRuntime.isValidBedrockPlaySoundParameters(1.0F, 3.0F, 1.0F),
            "Bedrock source pitch 3 and minimum volume 1 are accepted");
        helper.assertTrue(BedrockEntityEventRuntime.isValidBedrockPlaySoundParameters(0.0F, 256.0F, 0.0F),
            "documented Bedrock parameter upper bounds are accepted");
        helper.assertTrue(!BedrockEntityEventRuntime.isValidBedrockPlaySoundParameters(1.01F, 1.0F, 0.0F),
            "volume above the Bedrock range is rejected");
        helper.assertTrue(!BedrockEntityEventRuntime.isValidBedrockPlaySoundParameters(1.0F, 256.1F, 0.0F),
            "pitch above the Bedrock range is rejected");
        helper.assertTrue(!BedrockEntityEventRuntime.isValidBedrockPlaySoundParameters(1.0F, 1.0F, -0.01F),
            "minimum volume below the Bedrock range is rejected");
        helper.succeed();
    }

    @PrefixGameTestTemplate(false)
    @GameTest(template = "webprojectilegametests.empty", templateNamespace = "corecraft", batch = "corecraft", timeoutTicks = 40)
    public static void bedrockPlaySoundResolvesEverySourcePackSoundName(GameTestHelper helper) {
        // Every playsound name used by the source pack must resolve to a
        // registered Java sound event, except the custom cc: sounds, which
        // have no Java registration and must keep failing closed.
        String[][] mappings = {
            {"random.break", "minecraft:entity.item.break"},
            {"random.pop", "minecraft:entity.item.pickup"},
            {"random.eat", "minecraft:entity.generic.eat"},
            {"mob.villager.yes", "minecraft:entity.villager.yes"},
            {"mob.villager.no", "minecraft:entity.villager.no"},
            {"mob.sheep.shear", "minecraft:entity.sheep.shear"},
            {"mob.cat.eat", "minecraft:entity.cat.eat"},
            {"mob.armor_stand.land", "minecraft:entity.armor_stand.fall"},
            {"item.shield.block", "minecraft:item.shield.block"},
            {"step.dirt_with_roots", "minecraft:block.rooted_dirt.step"},
            {"fall.dirt_with_roots", "minecraft:block.rooted_dirt.fall"},
        };
        for (String[] mapping : mappings) {
            var resolved = BedrockEntityEventRuntime.resolveBedrockSoundId(mapping[0]);
            helper.assertTrue(resolved != null
                    && resolved.toString().equals(mapping[1])
                    && net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.containsKey(resolved),
                "Bedrock sound " + mapping[0] + " resolves to registered Java sound " + mapping[1]);
        }
        var custom = BedrockEntityEventRuntime.resolveBedrockSoundId("cc:backpack.open");
        helper.assertTrue(custom != null
                && !net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.containsKey(custom),
            "unregistered custom cc: sounds remain unsupported instead of being guessed");
        helper.succeed();
    }

}
