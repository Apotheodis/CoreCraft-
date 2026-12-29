package dev.theosis.corecraft.entity;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.entity.monster.Witch;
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
    public static void bedrockQueuedPlaySoundResolvesKnownSoundsAndRelativeCoordinates(GameTestHelper helper) {
        var itemBreak = BedrockEntityEventRuntime.resolveBedrockSoundId("random.break");
        helper.assertTrue(itemBreak != null
                && "minecraft:entity.item.break".equals(itemBreak.toString()),
            "Bedrock random.break maps to the vanilla item-break sound");

        var villagerYes = BedrockEntityEventRuntime.resolveBedrockSoundId("mob.villager.yes");
        helper.assertTrue(villagerYes != null
                && "minecraft:entity.villager.yes".equals(villagerYes.toString()),
            "Bedrock villager yes maps to the vanilla villager sound");

        var shieldBlock = BedrockEntityEventRuntime.resolveBedrockSoundId("item.shield.block");
        helper.assertTrue(shieldBlock != null
                && "minecraft:item.shield.block".equals(shieldBlock.toString()),
            "Bedrock shield block maps to the vanilla shield sound");

        helper.assertTrue(BedrockEntityEventRuntime.resolveBedrockSoundId("") == null,
            "blank sound identifiers are rejected");
        helper.assertTrue(BedrockEntityEventRuntime.parseRelativeCoordinate("~", 12.5D) == 12.5D,
            "an unchanged relative coordinate resolves to the entity origin");
        helper.assertTrue(BedrockEntityEventRuntime.parseRelativeCoordinate("~-2.25", 12.5D) == 10.25D,
            "relative sound coordinates apply finite offsets");
        helper.assertTrue(BedrockEntityEventRuntime.parseRelativeCoordinate("12", 12.5D) == null,
            "absolute coordinates are rejected by the safe playsound adapter");
        helper.assertTrue(BedrockEntityEventRuntime.parseRelativeCoordinate("~NaN", 12.5D) == null,
            "non-finite coordinate offsets are rejected");
        helper.succeed();
    }

    @PrefixGameTestTemplate(false)
    @GameTest(template = "webprojectilegametests.empty", templateNamespace = "corecraft", batch = "corecraft", timeoutTicks = 40)
    public static void bedrockIsFamilyReadsRootAndActiveGroupFamilies(GameTestHelper helper) {
        java.util.Set<String> families = new java.util.LinkedHashSet<>();
        CoreCraftEntity.collectBedrockFamilies(families,
            JsonParser.parseString("{\"minecraft:type_family\":{\"family\":[\"animal\",\"mob\"]}}"));
        CoreCraftEntity.collectBedrockFamilies(families,
            JsonParser.parseString("{\"minecraft:type_family\":{\"family\":[\"farm_animal\",\"mob\"]}}"));

        helper.assertTrue(families.contains("animal") && families.contains("farm_animal")
                && families.size() == 3,
            "root and active-group type_family values are combined without duplicates");

        var rootMatch = BedrockEntityEventRuntime.evaluateIsFamily(
            families, JsonParser.parseString("\"animal\""), "=="
        );
        helper.assertTrue(rootMatch.supported() && rootMatch.matches(),
            "is_family matches a root Bedrock type family");

        var groupMatch = BedrockEntityEventRuntime.evaluateIsFamily(
            families, JsonParser.parseString("\"farm_animal\""), "equals"
        );
        helper.assertTrue(groupMatch.supported() && groupMatch.matches(),
            "is_family matches a family contributed by an active group");

        var missing = BedrockEntityEventRuntime.evaluateIsFamily(
            families, JsonParser.parseString("\"monster\""), "=="
        );
        helper.assertTrue(missing.supported() && !missing.matches(),
            "is_family returns false for an absent family");

        var negated = BedrockEntityEventRuntime.evaluateIsFamily(
            families, JsonParser.parseString("\"monster\""), "not"
        );
        helper.assertTrue(negated.supported() && negated.matches(),
            "is_family supports the Bedrock not operator");

        var malformed = BedrockEntityEventRuntime.evaluateIsFamily(
            families, JsonParser.parseString("[]"), "=="
        );
        helper.assertTrue(!malformed.supported() && !malformed.matches(),
            "malformed is_family values fail closed");
        helper.succeed();
    }

    @PrefixGameTestTemplate(false)
    @GameTest(template = "webprojectilegametests.empty", templateNamespace = "corecraft", batch = "corecraft", timeoutTicks = 40)
    public static void bedrockTameableUsesSourceItemsProbabilityAndEvent(GameTestHelper helper) {
        ResourceLocation owlId = ResourceLocation.tryParse("corecraft:owl");
        helper.assertTrue(owlId != null && BuiltInRegistries.ENTITY_TYPE.containsKey(owlId),
            "source owl entity type is registered");
        Entity owlEntity = helper.spawn(BuiltInRegistries.ENTITY_TYPE.get(owlId),
            new Vec3(1.5D, 1.0D, 1.5D));
        helper.assertTrue(owlEntity instanceof CoreCraftEntity,
            "source owl uses the generic CoreCraft entity runtime");
        CoreCraftEntity owl = (CoreCraftEntity) owlEntity;
        java.util.UUID ownerUuid = java.util.UUID.randomUUID();

        net.minecraft.world.item.ItemStack unsupported = new net.minecraft.world.item.ItemStack(
            net.minecraft.world.item.Items.BONE, 1);
        helper.assertTrue(!owl.tryBedrockTame(ownerUuid, null, unsupported, false, 0.1F)
                && unsupported.getCount() == 1 && owl.getOwnerUUID() == null,
            "items outside the source tame_items list do not trigger or consume a tame attempt");

        net.minecraft.world.item.ItemStack rabbit = new net.minecraft.world.item.ItemStack(
            net.minecraft.world.item.Items.RABBIT, 2);
        net.minecraft.world.item.ItemStack cod = new net.minecraft.world.item.ItemStack(
            net.minecraft.world.item.Items.COD, 2);
        net.minecraft.world.item.ItemStack salmon = new net.minecraft.world.item.ItemStack(
            net.minecraft.world.item.Items.SALMON, 2);
        helper.assertTrue(owl.tryBedrockTame(ownerUuid, null, rabbit, false, 0.34F)
                && rabbit.getCount() == 1,
            "rabbit is accepted and consumed after a failed 33 percent taming roll");
        helper.assertTrue(owl.tryBedrockTame(ownerUuid, null, cod, false, 0.34F)
                && cod.getCount() == 1,
            "cod is accepted and consumed after a failed 33 percent taming roll");
        helper.assertTrue(owl.tryBedrockTame(ownerUuid, null, salmon, false, 0.34F)
                && salmon.getCount() == 1 && owl.getOwnerUUID() == null,
            "salmon is accepted and failed attempts leave the owl untamed");

        net.minecraft.world.item.ItemStack successfulSalmon = new net.minecraft.world.item.ItemStack(
            net.minecraft.world.item.Items.SALMON, 2);
        helper.assertTrue(owl.tryBedrockTame(ownerUuid, null, successfulSalmon, false, 0.32F)
                && successfulSalmon.getCount() == 1,
            "a successful roll consumes one source tame item");
        helper.assertTrue(ownerUuid.equals(owl.getOwnerUUID()),
            "successful taming stores the interacting player's UUID");
        helper.assertTrue(owl.hasBedrockComponentGroup("cc:tamed")
                && owl.hasBedrockComponentGroup("cc:find_mount"),
            "successful taming dispatches the source cc:tamed event and activates its groups");

        net.minecraft.nbt.CompoundTag saved = new net.minecraft.nbt.CompoundTag();
        owl.addAdditionalSaveData(saved);
        Entity restoredEntity = helper.spawn(BuiltInRegistries.ENTITY_TYPE.get(owlId),
            new Vec3(4.5D, 1.0D, 1.5D));
        helper.assertTrue(restoredEntity instanceof CoreCraftEntity,
            "restored owl uses the generic CoreCraft entity runtime");
        CoreCraftEntity restored = (CoreCraftEntity) restoredEntity;
        restored.readAdditionalSaveData(saved);
        helper.assertTrue(ownerUuid.equals(restored.getOwnerUUID())
                && restored.hasBedrockComponentGroup("cc:tamed")
                && restored.hasBedrockComponentGroup("cc:find_mount"),
            "tame owner and component groups survive NBT save and restore");

        Entity creativeOwlEntity = helper.spawn(BuiltInRegistries.ENTITY_TYPE.get(owlId),
            new Vec3(7.5D, 1.0D, 1.5D));
        CoreCraftEntity creativeOwl = (CoreCraftEntity) creativeOwlEntity;
        net.minecraft.world.item.ItemStack creativeItem = new net.minecraft.world.item.ItemStack(
            net.minecraft.world.item.Items.RABBIT, 2);
        helper.assertTrue(creativeOwl.tryBedrockTame(java.util.UUID.randomUUID(), null,
                creativeItem, true, 0.1F) && creativeItem.getCount() == 2,
            "creative taming does not consume the source tame item");
        helper.succeed();
    }

    @PrefixGameTestTemplate(false)
    @GameTest(template = "webprojectilegametests.empty", templateNamespace = "corecraft", batch = "corecraft", timeoutTicks = 40)
    public static void bedrockIsSnowCoveredUsesBiomeSnowConditions(GameTestHelper helper) {
        ResourceLocation owlId = ResourceLocation.tryParse("corecraft:owl");
        helper.assertTrue(owlId != null && BuiltInRegistries.ENTITY_TYPE.containsKey(owlId),
            "source owl entity type is registered");
        Entity subject = helper.spawn(BuiltInRegistries.ENTITY_TYPE.get(owlId),
            new Vec3(1.5D, 1.0D, 1.5D));
        var position = subject.blockPosition();
        boolean expectedSnowCover = subject.level().getBiome(position).value()
            .shouldSnow(subject.level(), position);

        var explicit = BedrockEntityEventRuntime.evaluateFilterLeaf(subject, null,
            JsonParser.parseString("{\"test\":\"is_snow_covered\",\"value\":"
                + expectedSnowCover + "}").getAsJsonObject());
        helper.assertTrue(explicit.supported() && explicit.matches(),
            "is_snow_covered matches the biome's snow-placement condition");

        var inverse = BedrockEntityEventRuntime.evaluateFilterLeaf(subject, null,
            JsonParser.parseString("{\"test\":\"is_snow_covered\",\"value\":"
                + !expectedSnowCover + "}").getAsJsonObject());
        helper.assertTrue(inverse.supported() && !inverse.matches(),
            "is_snow_covered rejects the inverse biome snow-placement condition");

        var defaultValue = BedrockEntityEventRuntime.evaluateFilterLeaf(subject, null,
            JsonParser.parseString("{\"test\":\"is_snow_covered\"}").getAsJsonObject());
        helper.assertTrue(defaultValue.supported()
                && defaultValue.matches() == expectedSnowCover,
            "is_snow_covered defaults to true when value is omitted");
        helper.succeed();
    }

    @PrefixGameTestTemplate(false)
    @GameTest(template = "webprojectilegametests.empty", templateNamespace = "corecraft", batch = "corecraft", timeoutTicks = 40)
    public static void bedrockIsTamedReadsCoreCraftOwnerUuid(GameTestHelper helper) {
        ResourceLocation owlId = ResourceLocation.tryParse("corecraft:owl");
        helper.assertTrue(owlId != null && BuiltInRegistries.ENTITY_TYPE.containsKey(owlId),
            "source owl entity type is registered");
        Entity owner = helper.spawn(net.minecraft.world.entity.EntityType.COW,
            new Vec3(7.5D, 1.0D, 1.5D));
        Entity owlEntity = helper.spawn(BuiltInRegistries.ENTITY_TYPE.get(owlId),
            new Vec3(1.5D, 1.0D, 1.5D));
        helper.assertTrue(owlEntity instanceof CoreCraftEntity,
            "owl uses the generic CoreCraft entity runtime");
        CoreCraftEntity owl = (CoreCraftEntity) owlEntity;

        var untamed = BedrockEntityEventRuntime.evaluateFilterLeaf(owl, null,
            JsonParser.parseString("{\"test\":\"is_tamed\",\"value\":false}").getAsJsonObject());
        helper.assertTrue(untamed.supported() && untamed.matches(),
            "is_tamed treats an unowned CoreCraft entity as untamed");

        owl.setBedrockOwnerUUID(owner.getUUID());
        var tamed = BedrockEntityEventRuntime.evaluateFilterLeaf(owl, null,
            JsonParser.parseString("{\"test\":\"is_tamed\",\"value\":true}").getAsJsonObject());
        helper.assertTrue(tamed.supported() && tamed.matches(),
            "is_tamed recognizes a persisted CoreCraft owner UUID");

        Entity wolfEntity = helper.spawn(net.minecraft.world.entity.EntityType.WOLF,
            new Vec3(4.5D, 1.0D, 1.5D));
        helper.assertTrue(wolfEntity instanceof net.minecraft.world.entity.TamableAnimal,
            "vanilla wolf uses TamableAnimal state");
        net.minecraft.world.entity.TamableAnimal wolf =
            (net.minecraft.world.entity.TamableAnimal) wolfEntity;
        net.minecraft.nbt.CompoundTag vanillaTameData = new net.minecraft.nbt.CompoundTag();
        wolf.addAdditionalSaveData(vanillaTameData);
        vanillaTameData.putUUID("Owner", owner.getUUID());
        wolf.readAdditionalSaveData(vanillaTameData);
        helper.assertTrue(wolf.isTame(),
            "vanilla wolf restores its tame flag and owner UUID from saved data");
        var vanillaTamed = BedrockEntityEventRuntime.evaluateFilterLeaf(wolf, null,
            JsonParser.parseString("{\"test\":\"is_tamed\",\"value\":true}").getAsJsonObject());
        helper.assertTrue(vanillaTamed.supported() && vanillaTamed.matches(),
            "is_tamed preserves vanilla TamableAnimal behavior");
        helper.succeed();
    }

    @PrefixGameTestTemplate(false)
    @GameTest(template = "webprojectilegametests.empty", templateNamespace = "corecraft", batch = "corecraft", timeoutTicks = 40)
    public static void bedrockOnGroundFilterTracksSelfAndOtherEntities(GameTestHelper helper) {
        helper.setBlock(1, 0, 1, net.minecraft.world.level.block.Blocks.STONE);
        var grounded = helper.spawn(net.minecraft.world.entity.EntityType.ZOMBIE,
            new Vec3(1.5D, 1.0D, 1.5D));
        grounded.setNoAi(true);

        var airborne = helper.spawn(net.minecraft.world.entity.EntityType.ZOMBIE,
            new Vec3(5.5D, 5.0D, 1.5D));
        airborne.setNoAi(true);
        airborne.setNoGravity(true);

        helper.runAtTickTime(3, () -> {
            // Pin the Entity flags; this test targets filter mapping, not physics settling.
            grounded.setOnGround(true);
            airborne.setOnGround(false);
            helper.assertTrue(grounded.onGround(),
                "grounded fixture must have refreshed the entity ground-state flag");
            helper.assertTrue(!airborne.onGround(),
                "no-gravity fixture must remain airborne");

            var onGround = BedrockEntityEventRuntime.evaluateFilterLeaf(grounded, null,
                JsonParser.parseString("{\"test\":\"on_ground\",\"value\":true}").getAsJsonObject());
            helper.assertTrue(onGround.supported() && onGround.matches(),
                "on_ground detects the selected entity on the ground");

            var notOnGround = BedrockEntityEventRuntime.evaluateFilterLeaf(airborne, null,
                JsonParser.parseString("{\"test\":\"on_ground\",\"value\":false}").getAsJsonObject());
            helper.assertTrue(notOnGround.supported() && notOnGround.matches(),
                "on_ground false matches an airborne entity");

            var otherAirborne = BedrockEntityEventRuntime.evaluateFilterLeaf(grounded, airborne,
                JsonParser.parseString("{\"subject\":\"other\",\"test\":\"on_ground\",\"value\":false}").getAsJsonObject());
            helper.assertTrue(otherAirborne.supported() && otherAirborne.matches(),
                "on_ground evaluates the supplied other entity");

            var explicitEquals = BedrockEntityEventRuntime.evaluateFilterLeaf(grounded, null,
                JsonParser.parseString("{\"test\":\"on_ground\",\"value\":true,\"operator\":\"==\"}").getAsJsonObject());
            helper.assertTrue(explicitEquals.supported() && explicitEquals.matches(),
                "on_ground supports the explicit equality operator");

            var legacyAlias = BedrockEntityEventRuntime.evaluateFilterLeaf(grounded, null,
                JsonParser.parseString("{\"test\":\"is_on_ground\",\"value\":true}").getAsJsonObject());
            helper.assertTrue(legacyAlias.supported() && legacyAlias.matches(),
                "is_on_ground remains supported as the existing Java-facing alias");
            helper.succeed();
        });
    }

    @PrefixGameTestTemplate(false)
    @GameTest(template = "webprojectilegametests.empty", templateNamespace = "corecraft", batch = "corecraft", timeoutTicks = 40)
    public static void bedrockBooleanEntityStateFiltersCompareAndFailClosed(GameTestHelper helper) {
        var positive = BedrockEntityEventRuntime.evaluateBooleanFilter(
            true, JsonParser.parseString("true"), "=="
        );
        helper.assertTrue(positive.supported() && positive.matches(),
            "boolean entity-state equality matches true");

        var negative = BedrockEntityEventRuntime.evaluateBooleanFilter(
            true, JsonParser.parseString("false"), "!="
        );
        helper.assertTrue(negative.supported() && negative.matches(),
            "boolean entity-state inequality compares false");

        var equalsFalse = BedrockEntityEventRuntime.evaluateBooleanFilter(
            false, JsonParser.parseString("false"), "equals"
        );
        helper.assertTrue(equalsFalse.supported() && equalsFalse.matches(),
            "boolean entity-state equals supports false values");

        var not = BedrockEntityEventRuntime.evaluateBooleanFilter(
            true, JsonParser.parseString("true"), "not"
        );
        helper.assertTrue(not.supported() && !not.matches(),
            "boolean entity-state not inverts the expected comparison");

        var invalidValue = BedrockEntityEventRuntime.evaluateBooleanFilter(
            true, JsonParser.parseString("\"true\""), "=="
        );
        helper.assertTrue(!invalidValue.supported() && !invalidValue.matches(),
            "string values are not coerced into boolean predicates");

        var missingState = BedrockEntityEventRuntime.evaluateBooleanFilter(
            null, JsonParser.parseString("false"), "=="
        );
        helper.assertTrue(!missingState.supported() && !missingState.matches(),
            "entity-type-incompatible state filters fail closed");

        var invalidOperator = BedrockEntityEventRuntime.evaluateBooleanFilter(
            true, JsonParser.parseString("true"), "contains"
        );
        helper.assertTrue(!invalidOperator.supported() && !invalidOperator.matches(),
            "unsupported boolean filter operators fail closed");

        var other = net.minecraft.world.entity.EntityType.ZOMBIE.create(helper.getLevel());
        helper.assertTrue(other != null, "other-subject boolean test entity must be created");
        if (other != null) {
            var otherAlive = BedrockEntityEventRuntime.evaluateFilterLeaf(
                null, other,
                JsonParser.parseString("{\"test\":\"is_alive\",\"subject\":\"other\",\"value\":true}").getAsJsonObject()
            );
            helper.assertTrue(otherAlive.supported() && otherAlive.matches(),
                "boolean entity-state filters evaluate the supplied other entity");
        }
        helper.succeed();
    }

    @PrefixGameTestTemplate(false)
    @GameTest(template = "webprojectilegametests.empty", templateNamespace = "corecraft", batch = "corecraft", timeoutTicks = 40)
    public static void bedrockIsLeashedFilterTracksLiveLeashState(GameTestHelper helper) {
        var mob = net.minecraft.world.entity.EntityType.COW.create(helper.getLevel());
        helper.assertTrue(mob instanceof net.minecraft.world.entity.Mob, "is_leashed test subject must be a Mob");
        if (!(mob instanceof net.minecraft.world.entity.Mob)) {
            helper.succeed();
            return;
        }
        var leashable = (net.minecraft.world.entity.Mob) mob;
        var unleashed = BedrockEntityEventRuntime.evaluateFilterLeaf(
            leashable, null,
            JsonParser.parseString("{\"test\":\"is_leashed\",\"value\":false}").getAsJsonObject()
        );
        helper.assertTrue(unleashed.supported() && unleashed.matches(),
            "is_leashed evaluates false for an unleashed Mob instead of failing closed as unsupported");

        var holder = net.minecraft.world.entity.EntityType.COW.create(helper.getLevel());
        helper.assertTrue(holder != null, "is_leashed holder entity must be created");
        if (holder != null) {
            leashable.setLeashedTo(holder, true);
            var leashed = BedrockEntityEventRuntime.evaluateFilterLeaf(
                leashable, null,
                JsonParser.parseString("{\"test\":\"is_leashed\",\"value\":true}").getAsJsonObject()
            );
            helper.assertTrue(leashed.supported() && leashed.matches(),
                "is_leashed evaluates true once the Mob is leashed");
        }
        helper.succeed();
    }


    @PrefixGameTestTemplate(false)
    @GameTest(template = "webprojectilegametests.empty", templateNamespace = "corecraft", batch = "corecraft", timeoutTicks = 40)
    public static void bedrockOtherSubjectUsesCallerEntityAndFailsClosedWhenMissing(GameTestHelper helper) {
        var other = net.minecraft.world.entity.EntityType.ZOMBIE.create(helper.getLevel());
        helper.assertTrue(other != null, "other-subject test entity must be created");
        if (other == null) {
            helper.succeed();
            return;
        }

        var otherTargetDistance = BedrockEntityEventRuntime.evaluateFilterLeaf(
            null, other,
            JsonParser.parseString("{\"test\":\"target_distance\",\"subject\":\"other\",\"value\":5}").getAsJsonObject()
        );
        helper.assertTrue(otherTargetDistance.supported() && !otherTargetDistance.matches(),
            "target_distance with subject other evaluates the supplied Mob and its missing target");

        var missingOther = BedrockEntityEventRuntime.evaluateFilterLeaf(
            null, null,
            JsonParser.parseString("{\"test\":\"target_distance\",\"subject\":\"other\",\"value\":5}").getAsJsonObject()
        );
        helper.assertTrue(!missingOther.supported() && !missingOther.matches(),
            "subject other without a caller-supplied entity fails closed");

        var unsupportedSubject = BedrockEntityEventRuntime.evaluateFilterLeaf(
            null, other,
            JsonParser.parseString("{\"test\":\"target_distance\",\"subject\":\"parent\",\"value\":5}").getAsJsonObject()
        );
        helper.assertTrue(!unsupportedSubject.supported() && !unsupportedSubject.matches(),
            "unresolved Bedrock subjects fail closed rather than aliasing self or other");
        helper.succeed();
    }

    @PrefixGameTestTemplate(false)
    @GameTest(template = "webprojectilegametests.empty", templateNamespace = "corecraft", batch = "corecraft", timeoutTicks = 40)
    public static void bedrockHasTagReadsEntityScoreboardTags(GameTestHelper helper) {
        var marker = net.minecraft.world.entity.EntityType.ZOMBIE.create(helper.getLevel());
        helper.assertTrue(marker != null, "has_tag test entity must be created");
        if (marker == null) {
            helper.succeed();
            return;
        }

        var absentNegation = BedrockEntityEventRuntime.evaluateFilterLeaf(marker, null,
            JsonParser.parseString("{\"test\":\"has_tag\",\"value\":\"cc:rain\",\"operator\":\"!=\"}").getAsJsonObject());
        helper.assertTrue(absentNegation.supported() && absentNegation.matches(),
            "has_tag inequality matches when the entity does not have the source tag");

        var absentEquality = BedrockEntityEventRuntime.evaluateFilterLeaf(marker, null,
            JsonParser.parseString("{\"test\":\"has_tag\",\"value\":\"cc:rain\"}").getAsJsonObject());
        helper.assertTrue(absentEquality.supported() && !absentEquality.matches(),
            "has_tag equality rejects a tag that is not present");

        marker.addTag("cc:rain");
        var presentEquality = BedrockEntityEventRuntime.evaluateFilterLeaf(marker, null,
            JsonParser.parseString("{\"test\":\"has_tag\",\"value\":\"cc:rain\"}").getAsJsonObject());
        helper.assertTrue(presentEquality.supported() && presentEquality.matches(),
            "has_tag equality detects a tag written to the entity scoreboard tags");

        var presentNegation = BedrockEntityEventRuntime.evaluateFilterLeaf(marker, null,
            JsonParser.parseString("{\"test\":\"has_tag\",\"value\":\"cc:rain\",\"operator\":\"!=\"}").getAsJsonObject());
        helper.assertTrue(presentNegation.supported() && !presentNegation.matches(),
            "has_tag inequality rejects a tag that is present");

        var otherSubject = BedrockEntityEventRuntime.evaluateFilterLeaf(null, marker,
            JsonParser.parseString("{\"subject\":\"other\",\"test\":\"has_tag\",\"value\":\"cc:rain\"}").getAsJsonObject());
        helper.assertTrue(otherSubject.supported() && otherSubject.matches(),
            "has_tag reads tags from an explicitly supplied other subject");

        var invalidDomain = BedrockEntityEventRuntime.evaluateFilterLeaf(marker, null,
            JsonParser.parseString("{\"test\":\"has_tag\",\"domain\":\"hand\",\"value\":\"cc:rain\"}").getAsJsonObject());
        helper.assertTrue(!invalidDomain.supported() && !invalidDomain.matches(),
            "has_tag rejects unsupported domain fields");

        helper.succeed();
    }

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
    public static void bedrockIsVariantFilterReadsActiveComponentGroupValues(GameTestHelper helper) {
        java.util.List<JsonElement> activeGroups = java.util.List.of(
            JsonParser.parseString("{\"minecraft:variant\":{\"value\":1}}"),
            JsonParser.parseString("{\"minecraft:variant\":{\"value\":3}}")
        );
        Integer resolved = CoreCraftEntity.resolveBedrockVariant(activeGroups);
        helper.assertTrue(resolved != null && resolved == 3,
            "the last active Bedrock component group overrides earlier group values");

        Integer defaultVariant = CoreCraftEntity.resolveBedrockVariant(java.util.List.of());
        helper.assertTrue(defaultVariant != null && defaultVariant == 0,
            "the implicit Bedrock variant defaults to zero");

        var matches = BedrockEntityEventRuntime.evaluateIsVariant(
            resolved, JsonParser.parseString("3"), "=="
        );
        helper.assertTrue(matches.supported() && matches.matches(),
            "is_variant equality matches the effective variant");

        var differs = BedrockEntityEventRuntime.evaluateIsVariant(
            resolved, JsonParser.parseString("7"), "!="
        );
        helper.assertTrue(differs.supported() && differs.matches(),
            "is_variant inequality compares the effective variant");

        var invalidDecimal = BedrockEntityEventRuntime.evaluateIsVariant(
            resolved, JsonParser.parseString("1.5"), "=="
        );
        helper.assertTrue(!invalidDecimal.supported() && !invalidDecimal.matches(),
            "non-integral variant values fail closed");

        var invalidComponent = CoreCraftEntity.resolveBedrockVariant(java.util.List.of(
            JsonParser.parseString("{\"minecraft:variant\":{\"value\":\"not-a-number\"}}")
        ));
        helper.assertTrue(invalidComponent == null,
            "malformed variant component payloads fail closed");

        var unsupportedOperator = BedrockEntityEventRuntime.evaluateIsVariant(
            resolved, JsonParser.parseString("3"), ">"
        );
        helper.assertTrue(!unsupportedOperator.supported() && !unsupportedOperator.matches(),
            "unsupported is_variant operators fail closed");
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



    @PrefixGameTestTemplate(false)
    @GameTest(template = "webprojectilegametests.empty", templateNamespace = "corecraft", batch = "corecraft", timeoutTicks = 40)
    public static void bedrockOtherSubjectEquipmentAndBiomeFiltersUseOtherEntity(GameTestHelper helper) {
        net.minecraft.world.entity.Entity other = net.minecraft.world.entity.EntityType.ZOMBIE.create(helper.getLevel());
        helper.assertTrue(other instanceof net.minecraft.world.entity.LivingEntity,
            "other-subject equipment test entity must be living");
        if (!(other instanceof net.minecraft.world.entity.LivingEntity living)) {
            helper.succeed();
            return;
        }

        living.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND,
            new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_SWORD));
        living.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST,
            new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND_CHESTPLATE));
        living.setItemSlot(net.minecraft.world.entity.EquipmentSlot.FEET,
            new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_BOOTS));
        living.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD,
            new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND_HELMET));
        living.setItemSlot(net.minecraft.world.entity.EquipmentSlot.LEGS,
            new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND_LEGGINGS));

        var defaultAny = BedrockEntityEventRuntime.evaluateFilterLeaf(null, other,
            JsonParser.parseString("{\"test\":\"has_equipment\",\"subject\":\"other\",\"value\":\"minecraft:iron_sword\"}").getAsJsonObject());
        helper.assertTrue(defaultAny.supported() && defaultAny.matches(),
            "omitted has_equipment domain defaults to any for subject other");

        var hand = BedrockEntityEventRuntime.evaluateFilterLeaf(null, other,
            JsonParser.parseString("{\"test\":\"has_equipment\",\"subject\":\"other\",\"domain\":\"hand\",\"value\":\"minecraft:iron_sword\"}").getAsJsonObject());
        helper.assertTrue(hand.supported() && hand.matches(),
            "has_equipment hand checks both hand slots on subject other");

        var mainHand = BedrockEntityEventRuntime.evaluateFilterLeaf(null, other,
            JsonParser.parseString("{\"test\":\"has_equipment\",\"subject\":\"other\",\"domain\":\"main_hand\",\"value\":\"minecraft:iron_sword\"}").getAsJsonObject());
        helper.assertTrue(mainHand.supported() && mainHand.matches(),
            "has_equipment main_hand checks only the main hand");

        var armor = BedrockEntityEventRuntime.evaluateFilterLeaf(null, other,
            JsonParser.parseString("{\"test\":\"has_equipment\",\"subject\":\"other\",\"domain\":\"armor\",\"value\":\"minecraft:diamond_chestplate\"}").getAsJsonObject());
        helper.assertTrue(armor.supported() && armor.matches(),
            "has_equipment armor checks armor slots");

        var torso = BedrockEntityEventRuntime.evaluateFilterLeaf(null, other,
            JsonParser.parseString("{\"test\":\"has_equipment\",\"subject\":\"other\",\"domain\":\"torso\",\"value\":\"minecraft:diamond_chestplate\"}").getAsJsonObject());
        helper.assertTrue(torso.supported() && torso.matches(),
            "has_equipment torso maps to the chest slot");

        var feet = BedrockEntityEventRuntime.evaluateFilterLeaf(null, other,
            JsonParser.parseString("{\"test\":\"has_equipment\",\"subject\":\"other\",\"domain\":\"feet\",\"value\":\"minecraft:iron_boots\"}").getAsJsonObject());
        helper.assertTrue(feet.supported() && feet.matches(),
            "has_equipment feet maps to the feet slot");

        var head = BedrockEntityEventRuntime.evaluateFilterLeaf(null, other,
            JsonParser.parseString("{\"test\":\"has_equipment\",\"subject\":\"other\",\"domain\":\"head\",\"value\":\"minecraft:diamond_helmet\"}").getAsJsonObject());
        helper.assertTrue(head.supported() && head.matches(),
            "has_equipment head maps to the head slot");

        var leg = BedrockEntityEventRuntime.evaluateFilterLeaf(null, other,
            JsonParser.parseString("{\"test\":\"has_equipment\",\"subject\":\"other\",\"domain\":\"leg\",\"value\":\"minecraft:diamond_leggings\"}").getAsJsonObject());
        helper.assertTrue(leg.supported() && leg.matches(),
            "has_equipment leg maps to the legs slot");

        var notEquipped = BedrockEntityEventRuntime.evaluateFilterLeaf(null, other,
            JsonParser.parseString("{\"test\":\"has_equipment\",\"subject\":\"other\",\"domain\":\"hand\",\"value\":\"minecraft:diamond_sword\",\"operator\":\"not\"}").getAsJsonObject());
        helper.assertTrue(notEquipped.supported() && notEquipped.matches(),
            "has_equipment not operator negates a known item check");

        var unsupportedDomain = BedrockEntityEventRuntime.evaluateFilterLeaf(null, other,
            JsonParser.parseString("{\"test\":\"has_equipment\",\"subject\":\"other\",\"domain\":\"inventory\",\"value\":\"minecraft:iron_sword\"}").getAsJsonObject());
        helper.assertTrue(!unsupportedDomain.supported() && !unsupportedDomain.matches(),
            "unsupported inventory domain fails closed");

        var missingOther = BedrockEntityEventRuntime.evaluateFilterLeaf(null, null,
            JsonParser.parseString("{\"test\":\"has_equipment\",\"subject\":\"other\",\"domain\":\"hand\",\"value\":\"minecraft:iron_sword\"}").getAsJsonObject());
        helper.assertTrue(!missingOther.supported() && !missingOther.matches(),
            "has_equipment with absent other entity fails closed");

        var actualBiome = helper.getLevel().getBiome(other.blockPosition());
        var expectedBiome = BedrockEntityEventRuntime.evaluateHasBiomeTag(
            actualBiome, JsonParser.parseString("\"desert\""), "=="
        );
        var otherBiome = BedrockEntityEventRuntime.evaluateFilterLeaf(null, other,
            JsonParser.parseString("{\"test\":\"has_biome_tag\",\"subject\":\"other\",\"value\":\"desert\"}").getAsJsonObject());
        helper.assertTrue(otherBiome.supported() && otherBiome.matches() == expectedBiome.matches(),
            "has_biome_tag subject other resolves the supplied entity's actual biome");

        var unknownBiome = BedrockEntityEventRuntime.evaluateFilterLeaf(null, other,
            JsonParser.parseString("{\"test\":\"has_biome_tag\",\"subject\":\"other\",\"value\":\"not_a_bedrock_biome_tag\"}").getAsJsonObject());
        helper.assertTrue(!unknownBiome.supported() && !unknownBiome.matches(),
            "unknown other-subject biome tags fail closed");
        helper.succeed();
    }

    @PrefixGameTestTemplate(false)
    @GameTest(template = "webprojectilegametests.empty", templateNamespace = "corecraft", batch = "corecraft", timeoutTicks = 40)
    public static void bedrockTargetSubjectResolvesCurrentMobTargetAndFailsClosed(GameTestHelper helper) {
        net.minecraft.world.entity.Entity caller = net.minecraft.world.entity.EntityType.ZOMBIE.create(helper.getLevel());
        net.minecraft.world.entity.Entity target = net.minecraft.world.entity.EntityType.SKELETON.create(helper.getLevel());
        helper.assertTrue(caller instanceof net.minecraft.world.entity.Mob
                && target instanceof net.minecraft.world.entity.LivingEntity,
            "target-subject test entities must be created");
        if (!(caller instanceof net.minecraft.world.entity.Mob mob)
            || !(target instanceof net.minecraft.world.entity.LivingEntity targetLiving)) {
            helper.succeed();
            return;
        }

        mob.setTarget(targetLiving);
        targetLiving.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND,
            new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_SWORD));

        var targetEquipment = BedrockEntityEventRuntime.evaluateFilterLeaf(caller, null,
            JsonParser.parseString("{\"test\":\"has_equipment\",\"subject\":\"target\",\"domain\":\"main_hand\",\"value\":\"minecraft:iron_sword\"}").getAsJsonObject());
        helper.assertTrue(targetEquipment.supported() && targetEquipment.matches(),
            "has_equipment subject target reads the caller Mob's current target");

        var actualBiome = helper.getLevel().getBiome(targetLiving.blockPosition());
        var expectedBiome = BedrockEntityEventRuntime.evaluateHasBiomeTag(
            actualBiome, JsonParser.parseString("\"desert\""), "=="
        );
        var targetBiome = BedrockEntityEventRuntime.evaluateFilterLeaf(caller, null,
            JsonParser.parseString("{\"test\":\"has_biome_tag\",\"subject\":\"target\",\"value\":\"desert\"}").getAsJsonObject());
        helper.assertTrue(targetBiome.supported() && targetBiome.matches() == expectedBiome.matches(),
            "has_biome_tag subject target reads the target entity's current biome");

        mob.setTarget(null);
        var missingTarget = BedrockEntityEventRuntime.evaluateFilterLeaf(caller, null,
            JsonParser.parseString("{\"test\":\"has_equipment\",\"subject\":\"target\",\"domain\":\"hand\",\"value\":\"minecraft:iron_sword\"}").getAsJsonObject());
        helper.assertTrue(!missingTarget.supported() && !missingTarget.matches(),
            "target subject without a current target fails closed");

        net.minecraft.world.entity.Entity nonMob = net.minecraft.world.entity.EntityType.ITEM.create(helper.getLevel());
        var unresolvedTarget = BedrockEntityEventRuntime.evaluateFilterLeaf(nonMob, null,
            JsonParser.parseString("{\"test\":\"has_equipment\",\"subject\":\"target\",\"value\":\"minecraft:iron_sword\"}").getAsJsonObject());
        helper.assertTrue(!unresolvedTarget.supported() && !unresolvedTarget.matches(),
            "target subject on a non-Mob caller fails closed");
        helper.succeed();
    }

    private static CoreCraftEntity spawnEndSkeleton(GameTestHelper helper, double x, double z) {
        ResourceLocation id = ResourceLocation.tryParse("corecraft:end_skeleton");
        helper.assertTrue(id != null && BuiltInRegistries.ENTITY_TYPE.containsKey(id),
            "generated end_skeleton entity type is registered");
        Entity entity = helper.spawn(BuiltInRegistries.ENTITY_TYPE.get(id), new Vec3(x, 1.0D, z));
        helper.assertTrue(entity instanceof CoreCraftEntity,
            "end_skeleton must use CoreCraftEntity's source event runtime");
        return (CoreCraftEntity) entity;
    }

    @PrefixGameTestTemplate(false)
    @GameTest(template = "webprojectilegametests.empty", templateNamespace = "corecraft", batch = "corecraft", timeoutTicks = 40)
    public static void bedrockTriggerDispatchesToOtherAndCurrentTarget(GameTestHelper helper) {
        CoreCraftEntity caller = spawnEndSkeleton(helper, 1.5D, 1.5D);
        CoreCraftEntity other = spawnEndSkeleton(helper, 4.5D, 1.5D);
        caller.setNoAi(true);
        other.setNoAi(true);

        var otherAction = JsonParser.parseString(
            "{\"kind\":\"operation\",\"operation\":\"trigger\","
                + "\"payload\":{\"event\":\"cc:block\",\"target\":\"other\"}}"
        );
        BedrockEntityEventRuntime.execute(caller, other, otherAction);
        helper.assertTrue(other.hasBedrockComponentGroup("cc:blocking"),
            "trigger target other dispatches cc:block on the supplied CoreCraft counterpart");
        helper.assertTrue(!caller.hasBedrockComponentGroup("cc:blocking"),
            "trigger target other does not redirect or apply the event to self");

        CoreCraftEntity targetCaller = spawnEndSkeleton(helper, 1.5D, 4.5D);
        CoreCraftEntity currentTarget = spawnEndSkeleton(helper, 4.5D, 4.5D);
        targetCaller.setNoAi(true);
        currentTarget.setNoAi(true);
        targetCaller.setTarget(currentTarget);

        var targetAction = JsonParser.parseString(
            "{\"kind\":\"operation\",\"operation\":\"trigger\","
                + "\"payload\":{\"event\":\"cc:block\",\"target\":\"target\"}}"
        );
        BedrockEntityEventRuntime.execute(targetCaller, null, targetAction);
        helper.assertTrue(currentTarget.hasBedrockComponentGroup("cc:blocking"),
            "trigger target target dispatches cc:block on the caller Mob's current target");
        helper.assertTrue(!targetCaller.hasBedrockComponentGroup("cc:blocking"),
            "trigger target target does not apply the event to the caller");
        helper.succeed();
    }

    @PrefixGameTestTemplate(false)
    @GameTest(template = "webprojectilegametests.empty", templateNamespace = "corecraft", batch = "corecraft", timeoutTicks = 40)
    public static void bedrockTriggerRejectsUnmappedRecipientsAndKeepsStringSelfShorthand(GameTestHelper helper) {
        CoreCraftEntity caller = spawnEndSkeleton(helper, 1.5D, 1.5D);
        caller.setNoAi(true);
        var vanillaOther = helper.spawn(net.minecraft.world.entity.EntityType.ZOMBIE,
            new Vec3(4.5D, 1.0D, 1.5D));
        vanillaOther.setNoAi(true);

        var otherAction = JsonParser.parseString(
            "{\"kind\":\"operation\",\"operation\":\"trigger\","
                + "\"payload\":{\"event\":\"cc:block\",\"target\":\"other\"}}"
        );
        BedrockEntityEventRuntime.execute(caller, vanillaOther, otherAction);
        helper.assertTrue(!caller.hasBedrockComponentGroup("cc:blocking"),
            "a non-CoreCraft other recipient is rejected instead of falling back to self");

        caller.setTarget(vanillaOther);
        var targetAction = JsonParser.parseString(
            "{\"kind\":\"operation\",\"operation\":\"trigger\","
                + "\"payload\":{\"event\":\"cc:block\",\"target\":\"target\"}}"
        );
        BedrockEntityEventRuntime.execute(caller, null, targetAction);
        helper.assertTrue(!caller.hasBedrockComponentGroup("cc:blocking"),
            "a non-CoreCraft current target is rejected instead of falling back to self");

        caller.setTarget(null);
        var absentTarget = BedrockEntityEventRuntime.execute(caller, null, targetAction);
        helper.assertTrue(!caller.hasBedrockComponentGroup("cc:blocking"),
            "a missing current target leaves the caller unchanged");

        for (String unsupportedTarget : new String[] {"player", "baby", "parent", "block", "damager"}) {
            var unsupportedAction = JsonParser.parseString(
                "{\"kind\":\"operation\",\"operation\":\"trigger\","
                    + "\"payload\":{\"event\":\"cc:block\","
                    + "\"target\":\"" + unsupportedTarget + "\"}}"
            );
            BedrockEntityEventRuntime.execute(caller, vanillaOther, unsupportedAction);
            helper.assertTrue(!caller.hasBedrockComponentGroup("cc:blocking"),
                "unsupported trigger target " + unsupportedTarget + " fails closed");
        }

        BedrockEntityEventRuntime.execute(caller, null,
            JsonParser.parseString("{\"kind\":\"operation\",\"operation\":\"trigger\","
                + "\"payload\":\"cc:block\"}"));
        helper.assertTrue(caller.hasBedrockComponentGroup("cc:blocking"),
            "a string trigger retains the original implicit self behavior");
        helper.succeed();
    }
    @PrefixGameTestTemplate(false)
    @GameTest(template = "webprojectilegametests.empty", templateNamespace = "corecraft", batch = "corecraft", timeoutTicks = 40)
    public static void bedrockSkinAndMarkVariantReadRootAndGroupOverrides(GameTestHelper helper) {
        var rootSkin = JsonParser.parseString("{\"value\":2}");
        var rootSkinId = CoreCraftEntity.resolveBedrockIntegerComponent(
            rootSkin, java.util.List.of(), "minecraft:skin_id");
        helper.assertTrue(rootSkinId != null && rootSkinId == 2, "root minecraft:skin_id is resolved");

        var skinOverride = JsonParser.parseString("{\"minecraft:skin_id\":{\"value\":5}}");
        var rootAndSkinGroup = CoreCraftEntity.resolveBedrockIntegerComponent(
            rootSkin, java.util.List.of(skinOverride), "minecraft:skin_id");
        helper.assertTrue(rootAndSkinGroup != null && rootAndSkinGroup == 5,
            "active group minecraft:skin_id overrides the root skin id");

        var rootMark = JsonParser.parseString("{\"value\":1}");
        var markOverride = JsonParser.parseString("{\"minecraft:mark_variant\":{\"value\":4}}");
        var rootAndMarkGroup = CoreCraftEntity.resolveBedrockIntegerComponent(
            rootMark, java.util.List.of(markOverride), "minecraft:mark_variant");
        helper.assertTrue(rootAndMarkGroup != null && rootAndMarkGroup == 4,
            "active group minecraft:mark_variant overrides the root mark variant");

        var implicitZero = CoreCraftEntity.resolveBedrockIntegerComponent(
            null, java.util.List.of(), "minecraft:mark_variant");
        helper.assertTrue(implicitZero != null && implicitZero == 0,
            "missing integer components retain Bedrock's implicit zero value");

        var malformed = CoreCraftEntity.resolveBedrockIntegerComponent(
            JsonParser.parseString("{\"value\":\"invalid\"}"), java.util.List.of(), "minecraft:skin_id");
        helper.assertTrue(malformed == null, "malformed skin and mark variant values fail closed");
        ResourceLocation villagerTypeId = ResourceLocation.tryParse("corecraft:advanced_arctic_villager");
        helper.assertTrue(villagerTypeId != null && BuiltInRegistries.ENTITY_TYPE.containsKey(villagerTypeId),
            "advanced_arctic_villager source entity type is registered");
        Entity callerEntity = helper.spawn(BuiltInRegistries.ENTITY_TYPE.get(villagerTypeId), new Vec3(1.5D, 1.0D, 1.5D));
        Entity selectedVillagerEntity = helper.spawn(BuiltInRegistries.ENTITY_TYPE.get(villagerTypeId), new Vec3(4.5D, 1.0D, 1.5D));
        Entity defaultVillagerEntity = helper.spawn(BuiltInRegistries.ENTITY_TYPE.get(villagerTypeId), new Vec3(7.5D, 1.0D, 1.5D));
        helper.assertTrue(callerEntity instanceof AdvancedVillager
                && selectedVillagerEntity instanceof AdvancedVillager
                && defaultVillagerEntity instanceof AdvancedVillager,
            "advanced arctic villagers use the dedicated AdvancedVillager runtime");
        AdvancedVillager caller = (AdvancedVillager) callerEntity;
        AdvancedVillager selectedVillager = (AdvancedVillager) selectedVillagerEntity;
        AdvancedVillager defaultVillager = (AdvancedVillager) defaultVillagerEntity;
        selectedVillager.addBedrockComponentGroup("villager_skin_3");
        selectedVillager.addBedrockComponentGroup("snow_villager");

        var selectedSkin = BedrockEntityEventRuntime.evaluateFilterLeaf(caller, selectedVillager,
            JsonParser.parseString("{\"subject\":\"other\",\"test\":\"is_skin_id\",\"value\":3}").getAsJsonObject());
        helper.assertTrue(selectedSkin.supported() && selectedSkin.matches(),
            "is_skin_id resolves the other villager's active skin group");
        var selectedMark = BedrockEntityEventRuntime.evaluateFilterLeaf(caller, selectedVillager,
            JsonParser.parseString("{\"subject\":\"other\",\"test\":\"is_mark_variant\",\"value\":4}").getAsJsonObject());
        helper.assertTrue(selectedMark.supported() && selectedMark.matches(),
            "is_mark_variant resolves the other villager's biome group");
        CompoundTag savedVillagerState = new CompoundTag();
        selectedVillager.addAdditionalSaveData(savedVillagerState);
        Entity restoredVillagerEntity = helper.spawn(
            BuiltInRegistries.ENTITY_TYPE.get(villagerTypeId), new Vec3(10.5D, 1.0D, 1.5D));
        helper.assertTrue(restoredVillagerEntity instanceof AdvancedVillager,
            "restored villager uses the dedicated AdvancedVillager runtime");
        AdvancedVillager restoredVillager = (AdvancedVillager) restoredVillagerEntity;
        restoredVillager.readAdditionalSaveData(savedVillagerState);
        helper.assertTrue(restoredVillager.getBedrockComponentGroups().contains("villager_skin_3")
                && restoredVillager.getBedrockComponentGroups().contains("snow_villager"),
            "advanced villager component groups survive NBT save and restore");
        var restoredSkin = BedrockEntityEventRuntime.evaluateFilterLeaf(caller, restoredVillager,
            JsonParser.parseString("{\"subject\":\"other\",\"test\":\"is_skin_id\",\"value\":3}").getAsJsonObject());
        helper.assertTrue(restoredSkin.supported() && restoredSkin.matches(),
            "is_skin_id reads the restored advanced villager state");
        var restoredMark = BedrockEntityEventRuntime.evaluateFilterLeaf(caller, restoredVillager,
            JsonParser.parseString("{\"subject\":\"other\",\"test\":\"is_mark_variant\",\"value\":4}").getAsJsonObject());
        helper.assertTrue(restoredMark.supported() && restoredMark.matches(),
            "is_mark_variant reads the restored advanced villager state");

        var wrongSkin = BedrockEntityEventRuntime.evaluateFilterLeaf(caller, selectedVillager,
            JsonParser.parseString("{\"subject\":\"other\",\"test\":\"is_skin_id\",\"value\":2}").getAsJsonObject());
        helper.assertTrue(wrongSkin.supported() && !wrongSkin.matches(),
            "is_skin_id rejects a mismatched skin id");

        var defaultSkin = BedrockEntityEventRuntime.evaluateFilterLeaf(caller, defaultVillager,
            JsonParser.parseString("{\"subject\":\"other\",\"test\":\"is_skin_id\",\"value\":0}").getAsJsonObject());
        helper.assertTrue(defaultSkin.supported() && defaultSkin.matches(),
            "is_skin_id resolves the implicit zero for an unmodified villager");
        var defaultMark = BedrockEntityEventRuntime.evaluateFilterLeaf(caller, defaultVillager,
            JsonParser.parseString("{\"subject\":\"other\",\"test\":\"is_mark_variant\",\"value\":0}").getAsJsonObject());
        helper.assertTrue(defaultMark.supported() && defaultMark.matches(),
            "is_mark_variant resolves the implicit zero for an unmodified villager");

        Entity nonCoreOther = helper.spawn(net.minecraft.world.entity.EntityType.ZOMBIE,
            new Vec3(10.5D, 1.0D, 1.5D));
        var unsupportedOther = BedrockEntityEventRuntime.evaluateFilterLeaf(caller, nonCoreOther,
            JsonParser.parseString("{\"subject\":\"other\",\"test\":\"is_skin_id\",\"value\":0}").getAsJsonObject());
        helper.assertTrue(!unsupportedOther.supported() && !unsupportedOther.matches(),
            "skin and mark filters fail closed for non-CoreCraft other entities");
        helper.succeed();
    }
    @PrefixGameTestTemplate(false)
    @GameTest(template = "webprojectilegametests.empty", templateNamespace = "corecraft", batch = "corecraft", timeoutTicks = 40)
    public static void bedrockVariantReadsRootThenActiveGroupOverrides(GameTestHelper helper) {
        var root = JsonParser.parseString("{\"value\":4}");
        var rootOnly = CoreCraftEntity.resolveBedrockVariant(root, java.util.List.of());
        helper.assertTrue(rootOnly != null && rootOnly == 4,
            "root minecraft:variant is used when no active group overrides it");

        var override = JsonParser.parseString("{\"minecraft:variant\":{\"value\":7}}");
        var rootAndGroup = CoreCraftEntity.resolveBedrockVariant(
            root, java.util.List.of(override)
        );
        helper.assertTrue(rootAndGroup != null && rootAndGroup == 7,
            "active group minecraft:variant overrides the root variant");

        var implicitZero = CoreCraftEntity.resolveBedrockVariant(null, java.util.List.of());
        helper.assertTrue(implicitZero != null && implicitZero == 0,
            "entities without a root or active-group variant keep implicit variant zero");

        var malformedRoot = CoreCraftEntity.resolveBedrockVariant(
            JsonParser.parseString("{\"value\":\"four\"}"), java.util.List.of()
        );
        helper.assertTrue(malformedRoot == null,
            "malformed root variant values fail closed");
        helper.succeed();
    }

    @PrefixGameTestTemplate(false)
    @GameTest(template = "webprojectilegametests.empty", templateNamespace = "corecraft", batch = "corecraft", timeoutTicks = 40)
    public static void bedrockHasTargetFiltersResolveSelfAndOtherMobs(GameTestHelper helper) {
        var caller = helper.spawn(net.minecraft.world.entity.EntityType.ZOMBIE,
            new Vec3(1.5D, 1.0D, 1.5D));
        var target = helper.spawn(net.minecraft.world.entity.EntityType.SKELETON,
            new Vec3(3.5D, 1.0D, 1.5D));
        var unassigned = helper.spawn(net.minecraft.world.entity.EntityType.ZOMBIE,
            new Vec3(5.5D, 1.0D, 1.5D));
        caller.setTarget(target);
        target.setTarget(caller);

        var selfHasTarget = BedrockEntityEventRuntime.evaluateFilterLeaf(caller, null,
            JsonParser.parseString("{\"test\":\"has_target\",\"value\":true}").getAsJsonObject());
        helper.assertTrue(selfHasTarget.supported() && selfHasTarget.matches(),
            "has_target detects the selected Mob's current target");

        var otherHasTarget = BedrockEntityEventRuntime.evaluateFilterLeaf(caller, target,
            JsonParser.parseString("{\"subject\":\"other\",\"test\":\"has_target\"}").getAsJsonObject());
        helper.assertTrue(otherHasTarget.supported() && otherHasTarget.matches(),
            "has_target defaults to true and evaluates the supplied other Mob");

        var noTarget = BedrockEntityEventRuntime.evaluateFilterLeaf(unassigned, null,
            JsonParser.parseString("{\"test\":\"has_target\",\"value\":false}").getAsJsonObject());
        helper.assertTrue(noTarget.supported() && noTarget.matches(),
            "has_target false matches a Mob without a current target");

        var nonMob = helper.spawn(net.minecraft.world.entity.EntityType.ITEM,
            new Vec3(7.5D, 1.0D, 1.5D));
        var unsupported = BedrockEntityEventRuntime.evaluateFilterLeaf(caller, nonMob,
            JsonParser.parseString("{\"subject\":\"other\",\"test\":\"has_target\",\"value\":true}").getAsJsonObject());
        helper.assertTrue(!unsupported.supported() && !unsupported.matches(),
            "has_target fails closed for subjects that are not Mobs");
        helper.succeed();
    }


    @PrefixGameTestTemplate(false)
    @GameTest(template = "webprojectilegametests.empty", templateNamespace = "corecraft", batch = "corecraft", timeoutTicks = 40)
    public static void bedrockFluidStateFiltersEvaluateWaterAndLava(GameTestHelper helper) {
        helper.setBlock(1, 1, 1, net.minecraft.world.level.block.Blocks.WATER);
        helper.setBlock(4, 1, 1, net.minecraft.world.level.block.Blocks.LAVA);
        Entity waterEntity = helper.spawn(net.minecraft.world.entity.EntityType.ZOMBIE, new Vec3(1.5D, 1.0D, 1.5D));
        Entity lavaEntity = helper.spawn(net.minecraft.world.entity.EntityType.ZOMBIE, new Vec3(4.5D, 1.0D, 1.5D));
        // Use a deep still water volume so the eye position stays inside source water.
        for (int x = 6; x <= 8; x++) {
            for (int y = 1; y <= 4; y++) {
                for (int z = 0; z <= 2; z++) {
                    helper.setBlock(x, y, z, net.minecraft.world.level.block.Blocks.WATER);
                }
            }
        }
        net.minecraft.world.entity.Mob submergedEntity = (net.minecraft.world.entity.Mob) helper.spawn(
            net.minecraft.world.entity.EntityType.ZOMBIE, new Vec3(7.5D, 1.0D, 1.5D));
        submergedEntity.setNoAi(true);

        // Fluid contact and eye-submersion state are refreshed by entity ticks.
        helper.runAtTickTime(3, () -> {
            var waterSelf = BedrockEntityEventRuntime.evaluateFilterLeaf(waterEntity, null,
                JsonParser.parseString("{\"test\":\"in_water\",\"value\":true}").getAsJsonObject());
            helper.assertTrue(waterSelf.supported() && waterSelf.matches(),
                "in_water detects the selected entity water contact");
            var lavaSelf = BedrockEntityEventRuntime.evaluateFilterLeaf(lavaEntity, null,
                JsonParser.parseString("{\"test\":\"in_lava\"}").getAsJsonObject());
            helper.assertTrue(lavaSelf.supported() && lavaSelf.matches(),
                "in_lava defaults to true when its value is omitted");
            var waterAsOther = BedrockEntityEventRuntime.evaluateFilterLeaf(lavaEntity, waterEntity,
                JsonParser.parseString("{\"subject\":\"other\",\"test\":\"in_water\",\"value\":true}").getAsJsonObject());
            helper.assertTrue(waterAsOther.supported() && waterAsOther.matches(),
                "in_water evaluates the supplied other entity");
            var lavaIsNotWater = BedrockEntityEventRuntime.evaluateFilterLeaf(lavaEntity, null,
                JsonParser.parseString("{\"test\":\"in_water\",\"value\":false}").getAsJsonObject());
            helper.assertTrue(lavaIsNotWater.supported() && lavaIsNotWater.matches(),
                "in_water rejects an entity in lava");
            var waterIsNotLava = BedrockEntityEventRuntime.evaluateFilterLeaf(waterEntity, null,
                JsonParser.parseString("{\"test\":\"in_lava\",\"value\":false}").getAsJsonObject());
            helper.assertTrue(waterIsNotLava.supported() && waterIsNotLava.matches(),
                "in_lava rejects an entity in water");

            helper.assertTrue(submergedEntity.isUnderWater(),
                "test fixture places the entity's eyes in source water");
            var submerged = BedrockEntityEventRuntime.evaluateFilterLeaf(submergedEntity, null,
                JsonParser.parseString("{\"test\":\"is_underwater\",\"value\":true}").getAsJsonObject());
            helper.assertTrue(submerged.supported() && submerged.matches(),
                "is_underwater detects an entity whose eyes are submerged");

            var waterContactOnly = BedrockEntityEventRuntime.evaluateFilterLeaf(waterEntity, null,
                JsonParser.parseString("{\"test\":\"is_underwater\",\"value\":false}").getAsJsonObject());
            helper.assertTrue(waterContactOnly.supported() && waterContactOnly.matches(),
                "is_underwater distinguishes partial water contact from full submersion");
            helper.succeed();
        });
    }

    @PrefixGameTestTemplate(false)
    @GameTest(template = "webprojectilegametests.empty", templateNamespace = "corecraft", batch = "corecraft", timeoutTicks = 40)
    public static void bedrockIsOwnerMatchesTheCallingEntityOwner(GameTestHelper helper) {
        Entity owner = helper.spawn(net.minecraft.world.entity.EntityType.COW,
            new Vec3(7.5D, 1.0D, 1.5D));
        Entity stranger = helper.spawn(net.minecraft.world.entity.EntityType.SHEEP,
            new Vec3(10.5D, 1.0D, 1.5D));

        ResourceLocation owlId = ResourceLocation.tryParse("corecraft:owl");
        helper.assertTrue(owlId != null && BuiltInRegistries.ENTITY_TYPE.containsKey(owlId),
            "source owl entity type is registered");
        Entity owlEntity = helper.spawn(BuiltInRegistries.ENTITY_TYPE.get(owlId),
            new Vec3(1.5D, 1.0D, 1.5D));
        helper.assertTrue(owlEntity instanceof CoreCraftEntity,
            "owl uses the generic CoreCraft entity runtime");
        CoreCraftEntity owl = (CoreCraftEntity) owlEntity;
        owl.setBedrockOwnerUUID(owner.getUUID());

        var ownerMatches = BedrockEntityEventRuntime.evaluateFilterLeaf(owl, owner,
            JsonParser.parseString("{\"subject\":\"other\",\"test\":\"is_owner\",\"value\":true}").getAsJsonObject());
        helper.assertTrue(ownerMatches.supported() && ownerMatches.matches(),
            "is_owner matches the owner UUID of the calling entity");
        var defaultOwnerMatches = BedrockEntityEventRuntime.evaluateFilterLeaf(owl, owner,
            JsonParser.parseString("{\"subject\":\"other\",\"test\":\"is_owner\"}").getAsJsonObject());
        helper.assertTrue(defaultOwnerMatches.supported() && defaultOwnerMatches.matches(),
            "is_owner defaults value to true");
        var strangerDoesNotMatch = BedrockEntityEventRuntime.evaluateFilterLeaf(owl, stranger,
            JsonParser.parseString("{\"subject\":\"other\",\"test\":\"is_owner\",\"value\":true}").getAsJsonObject());
        helper.assertTrue(strangerDoesNotMatch.supported() && !strangerDoesNotMatch.matches(),
            "is_owner rejects a subject whose UUID is not the caller's owner UUID");
        var inverseMatches = BedrockEntityEventRuntime.evaluateFilterLeaf(owl, stranger,
            JsonParser.parseString("{\"subject\":\"other\",\"test\":\"is_owner\",\"operator\":\"!=\",\"value\":true}").getAsJsonObject());
        helper.assertTrue(inverseMatches.supported() && inverseMatches.matches(),
            "is_owner supports the inequality operator");
        var ownerFailsFalse = BedrockEntityEventRuntime.evaluateFilterLeaf(owl, owner,
            JsonParser.parseString("{\"subject\":\"other\",\"test\":\"is_owner\",\"value\":false}").getAsJsonObject());
        helper.assertTrue(ownerFailsFalse.supported() && !ownerFailsFalse.matches(),
            "is_owner false does not match the assigned owner");

        CompoundTag savedOwl = new CompoundTag();
        owl.addAdditionalSaveData(savedOwl);
        Entity restoredOwlEntity = helper.spawn(BuiltInRegistries.ENTITY_TYPE.get(owlId),
            new Vec3(13.5D, 1.0D, 1.5D));
        helper.assertTrue(restoredOwlEntity instanceof CoreCraftEntity,
            "restored owl uses the generic CoreCraft runtime");
        CoreCraftEntity restoredOwl = (CoreCraftEntity) restoredOwlEntity;
        restoredOwl.readAdditionalSaveData(savedOwl);
        var restoredOwnerMatches = BedrockEntityEventRuntime.evaluateFilterLeaf(restoredOwl, owner,
            JsonParser.parseString("{\"subject\":\"other\",\"test\":\"is_owner\",\"value\":true}").getAsJsonObject());
        helper.assertTrue(restoredOwnerMatches.supported() && restoredOwnerMatches.matches(),
            "CoreCraft owner UUID survives NBT save and restore");

        ResourceLocation spiritId = ResourceLocation.tryParse("corecraft:end_spirit");
        helper.assertTrue(spiritId != null && BuiltInRegistries.ENTITY_TYPE.containsKey(spiritId),
            "source spirit entity type is registered");
        Entity spiritEntity = helper.spawn(BuiltInRegistries.ENTITY_TYPE.get(spiritId),
            new Vec3(4.5D, 1.0D, 1.5D));
        helper.assertTrue(spiritEntity instanceof SpiritMob,
            "spirit variants use the dedicated SpiritMob runtime");
        SpiritMob spirit = (SpiritMob) spiritEntity;
        spirit.setBedrockOwnerUUID(owner.getUUID());
        var spiritOwnerMatches = BedrockEntityEventRuntime.evaluateFilterLeaf(spirit, owner,
            JsonParser.parseString("{\"subject\":\"other\",\"test\":\"is_owner\",\"value\":true}").getAsJsonObject());
        helper.assertTrue(spiritOwnerMatches.supported() && spiritOwnerMatches.matches(),
            "is_owner resolves owner UUIDs on dedicated spirit entities");
        CompoundTag savedSpirit = new CompoundTag();
        spirit.addAdditionalSaveData(savedSpirit);
        Entity restoredSpiritEntity = helper.spawn(BuiltInRegistries.ENTITY_TYPE.get(spiritId),
            new Vec3(16.5D, 1.0D, 1.5D));
        helper.assertTrue(restoredSpiritEntity instanceof SpiritMob,
            "restored spirit uses the dedicated SpiritMob runtime");
        SpiritMob restoredSpirit = (SpiritMob) restoredSpiritEntity;
        restoredSpirit.readAdditionalSaveData(savedSpirit);
        var restoredSpiritOwner = BedrockEntityEventRuntime.evaluateFilterLeaf(restoredSpirit, owner,
            JsonParser.parseString("{\"subject\":\"other\",\"test\":\"is_owner\",\"value\":true}").getAsJsonObject());
        helper.assertTrue(restoredSpiritOwner.supported() && restoredSpiritOwner.matches(),
            "SpiritMob owner UUID survives NBT save and restore");

        Entity nonOwnable = helper.spawn(net.minecraft.world.entity.EntityType.ZOMBIE,
            new Vec3(19.5D, 1.0D, 1.5D));
        var unsupportedCaller = BedrockEntityEventRuntime.evaluateFilterLeaf(nonOwnable, owner,
            JsonParser.parseString("{\"subject\":\"other\",\"test\":\"is_owner\",\"value\":true}").getAsJsonObject());
        helper.assertTrue(!unsupportedCaller.supported() && !unsupportedCaller.matches(),
            "is_owner fails closed when the calling entity has no owner contract");

        Entity untamedOwlEntity = helper.spawn(BuiltInRegistries.ENTITY_TYPE.get(owlId),
            new Vec3(22.5D, 1.0D, 1.5D));
        helper.assertTrue(untamedOwlEntity instanceof CoreCraftEntity,
            "unowned owl uses the generic CoreCraft runtime");
        CoreCraftEntity untamedOwl = (CoreCraftEntity) untamedOwlEntity;
        var noOwnerMatchesFalse = BedrockEntityEventRuntime.evaluateFilterLeaf(untamedOwl, owner,
            JsonParser.parseString("{\"subject\":\"other\",\"test\":\"is_owner\",\"value\":false}").getAsJsonObject());
        helper.assertTrue(noOwnerMatchesFalse.supported() && noOwnerMatchesFalse.matches(),
            "is_owner false matches an ownable entity without an assigned owner UUID");
        helper.succeed();
    }


    @PrefixGameTestTemplate(false)
    @GameTest(template = "webprojectilegametests.empty", templateNamespace = "corecraft", batch = "corecraft", timeoutTicks = 40)
    public static void bedrockDamageFiltersUseEventContextAndVanillaFamilies(GameTestHelper helper) {
        Entity victim = helper.spawn(net.minecraft.world.entity.EntityType.COW,
            new Vec3(1.5D, 1.0D, 1.5D));
        Entity zombie = helper.spawn(net.minecraft.world.entity.EntityType.ZOMBIE,
            new Vec3(4.5D, 1.0D, 1.5D));
        Entity husk = helper.spawn(net.minecraft.world.entity.EntityType.HUSK,
            new Vec3(7.5D, 1.0D, 1.5D));
        Entity lightning = helper.spawn(net.minecraft.world.entity.EntityType.LIGHTNING_BOLT,
            new Vec3(10.5D, 1.0D, 1.5D));

        JsonElement fatalFilter = JsonParser.parseString(
            "{\"subject\":\"self\",\"test\":\"has_damage\",\"value\":\"fatal\"}");
        var lethalZombieHit = BedrockEntityEventRuntime.evaluateDamageFilters(
            victim, zombie, fatalFilter,
            new BedrockEntityEventRuntime.DamageContext(victim, java.util.Set.of("attack", "fatal")));
        helper.assertTrue(lethalZombieHit.supported() && lethalZombieHit.matches(),
            "has_damage fatal matches only with an event context that marks the received hit lethal");

        JsonElement sourceFatalZombieFilter = JsonParser.parseString(
            "{\"all_of\":[{\"test\":\"has_damage\",\"value\":\"fatal\"},"
                + "{\"any_of\":[{\"subject\":\"other\",\"test\":\"is_family\",\"value\":\"zombie\"},"
                + "{\"subject\":\"other\",\"test\":\"is_family\",\"value\":\"husk\"}]}]}");
        var sourceFatalZombieMatch = BedrockEntityEventRuntime.evaluateDamageFilters(
            victim, zombie, sourceFatalZombieFilter,
            new BedrockEntityEventRuntime.DamageContext(victim, java.util.Set.of("attack", "fatal")));
        helper.assertTrue(sourceFatalZombieMatch.supported() && sourceFatalZombieMatch.matches(),
            "nested source all_of/any_of damage filters match a fatal hit from a zombie");
        var sourceFatalHuskMatch = BedrockEntityEventRuntime.evaluateDamageFilters(
            victim, husk, sourceFatalZombieFilter,
            new BedrockEntityEventRuntime.DamageContext(victim, java.util.Set.of("attack", "fatal")));
        helper.assertTrue(sourceFatalHuskMatch.supported() && sourceFatalHuskMatch.matches(),
            "nested source all_of/any_of damage filters match a fatal hit from a husk");

        var nonLethalZombieHit = BedrockEntityEventRuntime.evaluateDamageFilters(
            victim, zombie, fatalFilter,
            new BedrockEntityEventRuntime.DamageContext(victim, java.util.Set.of("attack")));
        helper.assertTrue(nonLethalZombieHit.supported() && !nonLethalZombieHit.matches(),
            "has_damage fatal does not infer lethality from the entity's health alone");

        JsonElement missingContext = JsonParser.parseString(
            "{\"test\":\"has_damage\",\"value\":\"fatal\"}");
        var noDamageContext = BedrockEntityEventRuntime.evaluateFilterLeaf(
            victim, zombie, missingContext.getAsJsonObject());
        helper.assertTrue(!noDamageContext.supported() && !noDamageContext.matches(),
            "has_damage fails closed outside an actual damage-event context");

        JsonElement otherSubjectFatal = JsonParser.parseString(
            "{\"subject\":\"other\",\"test\":\"has_damage\",\"value\":\"fatal\"}");
        var otherIsNotDamagedSubject = BedrockEntityEventRuntime.evaluateDamageFilters(
            victim, zombie, otherSubjectFatal,
            new BedrockEntityEventRuntime.DamageContext(victim, java.util.Set.of("fatal")));
        helper.assertTrue(!otherIsNotDamagedSubject.supported() && !otherIsNotDamagedSubject.matches(),
            "has_damage is scoped to the entity that received the hit, not the attacker");

        JsonElement zombieFamily = JsonParser.parseString(
            "{\"subject\":\"other\",\"test\":\"is_family\",\"value\":\"zombie\"}");
        var zombieMatchesFamily = BedrockEntityEventRuntime.evaluateFilterLeaf(
            victim, zombie, zombieFamily.getAsJsonObject());
        helper.assertTrue(zombieMatchesFamily.supported() && zombieMatchesFamily.matches(),
            "vanilla zombies resolve to the Bedrock zombie family");

        JsonElement huskFamily = JsonParser.parseString(
            "{\"subject\":\"other\",\"test\":\"is_family\",\"value\":\"husk\"}");
        var huskMatchesFamily = BedrockEntityEventRuntime.evaluateFilterLeaf(
            victim, husk, huskFamily.getAsJsonObject());
        helper.assertTrue(huskMatchesFamily.supported() && huskMatchesFamily.matches(),
            "vanilla husks resolve to the Bedrock husk family");

        JsonElement lightningFamily = JsonParser.parseString(
            "{\"subject\":\"other\",\"test\":\"is_family\",\"value\":\"lightning\"}");
        var lightningMatchesFamily = BedrockEntityEventRuntime.evaluateFilterLeaf(
            victim, lightning, lightningFamily.getAsJsonObject());
        helper.assertTrue(lightningMatchesFamily.supported() && lightningMatchesFamily.matches(),
            "lightning bolts resolve to the Bedrock lightning family");
        helper.succeed();
    }


    @PrefixGameTestTemplate(false)
    @GameTest(template = "webprojectilegametests.empty", templateNamespace = "corecraft", batch = "corecraft", timeoutTicks = 40)
    public static void bedrockDamageSensorTransformsAdvancedVillagerOnLightning(GameTestHelper helper) {
        var villager = helper.spawn(EntityRegistry.ADVANCED_ARCTIC_VILLAGER.get(),
            new Vec3(4.5D, 1.0D, 4.5D));
        var lightningDamage = helper.getLevel().damageSources().lightningBolt();
        boolean prevented = BedrockDamageSensorRuntime.handleDamage(
            villager, lightningDamage, 4.0F,
            BedrockDamageSensorRuntime.Phase.INCOMING, false);
        helper.assertTrue(prevented,
            "AdvancedVillager lightning damage sensor suppresses the incoming hit");
        helper.assertTrue(villager.getBedrockComponentGroups().contains("become_witch"),
            "lightning damage event activates the source-defined become_witch group");

        var origin = villager.blockPosition();
        helper.runAtTickTime(12, () -> {
            boolean witchSpawned = !helper.getLevel().getEntitiesOfClass(
                Witch.class, new AABB(origin).inflate(3.0D)).isEmpty();
            helper.assertTrue(witchSpawned,
                "the active transformation group converts AdvancedVillager into a Witch after its 0.5-second delay");
            helper.succeed();
        });
    }

}
