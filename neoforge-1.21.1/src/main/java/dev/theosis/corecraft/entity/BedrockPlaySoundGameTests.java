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
}
