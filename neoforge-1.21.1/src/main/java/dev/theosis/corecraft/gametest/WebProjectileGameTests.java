package dev.theosis.corecraft.gametest;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import dev.theosis.corecraft.entity.BedrockEntityEventRuntime;
import dev.theosis.corecraft.entity.CoreCraftEntity;
import dev.theosis.corecraft.entity.BedrockEntityEventRegistry;
import dev.theosis.corecraft.registry.EntityRegistry;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.ByteTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;

/** Runtime regression tests for source web projectile collision behavior. */
@GameTestHolder("corecraft")
public final class WebProjectileGameTests {
    private WebProjectileGameTests() {}

    @GameTest(template = "empty", templateNamespace = "corecraft", batch = "corecraft", timeoutTicks = 40)
    public static void webProjectileIsRemovedByEntityWithoutDamage(GameTestHelper helper) {
        var owner = helper.spawn(EntityType.ZOMBIE, new Vec3(1.5D, 2.5D, 1.5D));
        owner.setNoAi(true);
        owner.setNoGravity(true);
        // Use a passive, non-burning target so daylight fire cannot masquerade as projectile damage.
        var target = helper.spawn(EntityType.COW, new Vec3(4.5D, 2.5D, 1.5D));
        target.setNoAi(true);
        target.setNoGravity(true);

        var projectile = helper.spawn(EntityRegistry.WEB_PROJECTILE.get(), new Vec3(1.5D, 2.5D, 1.5D));
        projectile.setOwner(owner);
        projectile.setDeltaMovement(1.5D, 0.0D, 0.0D);
        float initialHealth = target.getHealth();

        helper.runAfterDelay(6, () -> {
            helper.assertTrue(!projectile.isAlive(), "web projectile must be removed after entity contact");
            helper.assertTrue(Math.abs(target.getHealth() - initialHealth) < 0.001F,
                "web projectile entity contact must not deal damage");
            helper.succeed();
        });
    }

    @GameTest(template = "empty", templateNamespace = "corecraft", batch = "corecraft", timeoutTicks = 40)
    public static void webProjectileSticksToBlocks(GameTestHelper helper) {
        for (int y = 1; y <= 3; y++) {
            helper.setBlock(3, y, 1, Blocks.STONE);
        }
        var owner = helper.spawn(EntityType.ZOMBIE, new Vec3(1.5D, 2.5D, 1.5D));
        owner.setNoAi(true);
        owner.setNoGravity(true);

        var projectile = helper.spawn(EntityRegistry.WEB_PROJECTILE.get(), new Vec3(1.5D, 2.5D, 1.5D));
        projectile.setOwner(owner);
        projectile.setDeltaMovement(1.5D, 0.0D, 0.0D);

        helper.runAfterDelay(8, () -> {
            helper.assertTrue(projectile.isAlive(), "web projectile must remain after block contact");
            helper.assertTrue(projectile.getDeltaMovement().lengthSqr() < 1.0E-6D,
                "stuck web projectile must stop moving");
            helper.assertTrue(projectile.isNoGravity(),
                "stuck web projectile must ignore gravity during its source shake interval");
            helper.succeed();
        });
    }

    @GameTest(template = "empty", templateNamespace = "corecraft", batch = "corecraft", timeoutTicks = 40)
    public static void bedrockEntityStatePersistsAndExecutesSupportedActions(GameTestHelper helper) {
        helper.assertTrue(!EntityRegistry.GENERATED_BULK.isEmpty(),
            "at least one source-profiled generic entity must be registered");
        var entityType = EntityRegistry.GENERATED_BULK.get(0).get();
        CoreCraftEntity source = helper.spawn(entityType, new Vec3(1.5D, 1.0D, 1.5D));

        JsonElement action = JsonParser.parseString("""
            {
              "add": { "component_groups": ["corecraft:test_active_group"] },
              "set_property": {
                "corecraft:charge": 17,
                "corecraft:mode": "charged",
                "corecraft:enabled": true
              }
            }
            """);
        BedrockEntityEventRuntime.ExecutionResult applied = BedrockEntityEventRuntime.execute(source, action);
        helper.assertTrue(applied.appliedOperations() == 4 && applied.unsupportedOperations() == 0,
            "supported add and primitive property actions must be fully applied");
        helper.assertTrue(source.hasBedrockComponentGroup("corecraft:test_active_group"),
            "add action must activate its Bedrock component group");

        helper.assertTrue(source.getBedrockProperty("corecraft:charge") instanceof IntTag charge
                && charge.getAsInt() == 17,
            "integer Bedrock properties must retain their NBT type and value");
        helper.assertTrue(source.getBedrockProperty("corecraft:mode") instanceof StringTag mode
                && "charged".equals(mode.getAsString()),
            "string Bedrock properties must retain their NBT type and value");
        helper.assertTrue(source.getBedrockProperty("corecraft:enabled") instanceof ByteTag enabled
                && enabled.getAsByte() == 1,
            "boolean Bedrock properties must persist as byte tags");

        CompoundTag nested = new CompoundTag();
        nested.putString("value", "original");
        source.setBedrockProperty("corecraft:nested", nested);
        CompoundTag exposedCopy = (CompoundTag) source.getBedrockProperty("corecraft:nested");
        exposedCopy.putString("value", "mutated");
        helper.assertTrue("original".equals(
                ((CompoundTag) source.getBedrockProperty("corecraft:nested")).getString("value")),
            "getBedrockProperty must return a defensive copy");

        CompoundTag savedState = new CompoundTag();
        source.addAdditionalSaveData(savedState);
        CoreCraftEntity restored = helper.spawn(entityType, new Vec3(3.5D, 1.0D, 1.5D));
        restored.readAdditionalSaveData(savedState);
        helper.assertTrue(restored.hasBedrockComponentGroup("corecraft:test_active_group"),
            "active Bedrock component groups must survive save/load");
        helper.assertTrue(restored.getBedrockProperty("corecraft:charge") instanceof IntTag restoredCharge
                && restoredCharge.getAsInt() == 17,
            "numeric Bedrock properties must survive save/load");
        helper.assertTrue(restored.getBedrockProperty("corecraft:mode") instanceof StringTag restoredMode
                && "charged".equals(restoredMode.getAsString()),
            "string Bedrock properties must survive save/load");
        helper.assertTrue(restored.getBedrockProperty("corecraft:nested") instanceof CompoundTag restoredNested
                && "original".equals(restoredNested.getString("value")),
            "compound Bedrock properties must survive save/load without exposing mutable state");

        JsonElement removeAction = JsonParser.parseString("""
            { "remove": { "component_groups": "corecraft:test_active_group" } }
            """);
        BedrockEntityEventRuntime.ExecutionResult removed =
            BedrockEntityEventRuntime.execute(restored, removeAction);
        helper.assertTrue(removed.appliedOperations() == 1 && removed.unsupportedOperations() == 0,
            "supported remove actions must report successful execution");
        helper.assertTrue(!restored.hasBedrockComponentGroup("corecraft:test_active_group"),
            "remove action must deactivate its Bedrock component group");

        JsonElement filteredAction = JsonParser.parseString("""
            {
              "filters": { "test": true },
              "add": { "component_groups": ["corecraft:test_filtered_group"] }
            }
            """);
        BedrockEntityEventRuntime.ExecutionResult filtered =
            BedrockEntityEventRuntime.execute(restored, filteredAction);
        helper.assertTrue(filtered.appliedOperations() == 0 && filtered.unsupportedOperations() == 1,
            "filtered actions must be diagnosed until a filter evaluator exists");
        helper.assertTrue(!restored.hasBedrockComponentGroup("corecraft:test_filtered_group"),
            "unsupported filtered actions must not apply their nested operations");
        helper.succeed();
    }

    @GameTest(template = "empty", templateNamespace = "corecraft", batch = "corecraft", timeoutTicks = 40)
    public static void bedrockTriggerActionsDispatchSelfEvents(GameTestHelper helper) {
        var capybaraRegistration = EntityRegistry.GENERATED_BULK.stream()
            .filter(entry -> "capybara".equals(entry.getId().getPath()))
            .findFirst()
            .orElseThrow();
        CoreCraftEntity capybara = helper.spawn(
            capybaraRegistration.get(), new Vec3(1.5D, 1.0D, 1.5D)
        );

        BedrockEntityEventRuntime.ExecutionResult stringTrigger =
            capybara.triggerBedrockEvent("cc:feed_rice");
        helper.assertTrue(stringTrigger.appliedOperations() == 2
                && stringTrigger.unsupportedOperations() == 2,
            "string self-trigger must execute the nested event while reporting both unsupported sound and particle commands");
        helper.assertTrue(capybara.hasBedrockComponentGroup("cc:look_for_mud"),
            "cc:feed_rice must dispatch cc:start_look_for_mud");

        var skeletonRegistration = EntityRegistry.GENERATED_BULK.stream()
            .filter(entry -> "end_skeleton".equals(entry.getId().getPath()))
            .findFirst()
            .orElseThrow();
        CoreCraftEntity skeleton = helper.spawn(
            skeletonRegistration.get(), new Vec3(3.5D, 1.0D, 1.5D)
        );
        CoreCraftEntity defaultedSkeleton = helper.spawn(
            skeletonRegistration.get(), new Vec3(2.5D, 1.0D, 1.5D)
        );
        helper.assertTrue(defaultedSkeleton.getBedrockProperty("cc:shield") instanceof IntTag,
            "End Skeleton source-declared integer property defaults must initialize on spawn");
        int sourceShieldDefault =
            ((IntTag) defaultedSkeleton.getBedrockProperty("cc:shield")).getAsInt();
        BedrockEntityEventRuntime.ExecutionResult defaultTryBlock =
            defaultedSkeleton.triggerBedrockEvent("cc:try_block");
        if (sourceShieldDefault != 0) {
            helper.assertTrue(defaultTryBlock.appliedOperations() == 4
                    && defaultTryBlock.unsupportedOperations() == 1,
                "nonzero source shield default must pass the int_property filter and dispatch cc:block");
            helper.assertTrue(defaultedSkeleton.hasBedrockComponentGroup("cc:blocking"),
                "nonzero source shield default must activate the blocking component group");
        } else {
            helper.assertTrue(defaultTryBlock.appliedOperations() == 1
                    && defaultTryBlock.unsupportedOperations() == 0,
                "zero source shield default must fail the int_property filter without unsupported actions");
            helper.assertTrue(!defaultedSkeleton.hasBedrockComponentGroup("cc:blocking"),
                "zero source shield default must not activate the blocking component group");
        }

        skeleton.setBedrockProperty("cc:shield", IntTag.valueOf(1));
        BedrockEntityEventRuntime.ExecutionResult guarded =
            skeleton.triggerBedrockEvent("cc:try_block");
        helper.assertTrue(guarded.appliedOperations() == 4 && guarded.unsupportedOperations() == 1,
            "the source int_property guard must pass before the self-triggered block transition");
        helper.assertTrue(skeleton.hasBedrockComponentGroup("cc:blocking"),
            "a nonzero source shield property must activate the block component group");
        helper.assertTrue(skeleton.getBedrockProperty("cc:is_blocking") instanceof ByteTag guardedBlocking
                && guardedBlocking.getAsByte() == 1,
            "the guarded nested event must apply its boolean property");

        CoreCraftEntity unshielded = helper.spawn(
            skeletonRegistration.get(), new Vec3(5.5D, 1.0D, 1.5D)
        );
        unshielded.setBedrockProperty("cc:shield", IntTag.valueOf(0));
        BedrockEntityEventRuntime.ExecutionResult rejected =
            unshielded.triggerBedrockEvent("cc:try_block");
        helper.assertTrue(rejected.appliedOperations() == 1 && rejected.unsupportedOperations() == 0,
            "the source int_property guard must evaluate false without reporting an unsupported operation");
        helper.assertTrue(!unshielded.hasBedrockComponentGroup("cc:blocking"),
            "a zero shield property must suppress the nested block transition");

        JsonElement objectTrigger = JsonParser.parseString("""
            { "trigger": { "event": "cc:block", "target": "self" } }
            """);
        BedrockEntityEventRuntime.ExecutionResult selfTarget =
            BedrockEntityEventRuntime.execute(unshielded, objectTrigger);
        helper.assertTrue(selfTarget.appliedOperations() == 3
                && selfTarget.unsupportedOperations() == 1,
            "object self-trigger must dispatch cc:block and retain its unsupported command diagnostic");
        helper.assertTrue(skeleton.hasBedrockComponentGroup("cc:blocking"),
            "object trigger target self must activate the block component group");
        helper.assertTrue(skeleton.getBedrockProperty("cc:is_blocking") instanceof ByteTag blocking
                && blocking.getAsByte() == 1,
            "nested self-trigger must apply the source boolean property");
        helper.succeed();
    }

    private static void setBiomeForTest(GameTestHelper helper, CoreCraftEntity entity,
                                         ResourceKey<Biome> biomeKey) {
        BlockPos position = entity.blockPosition();
        Holder<Biome> biome = helper.getLevel().registryAccess()
            .registryOrThrow(Registries.BIOME).getHolderOrThrow(biomeKey);
        int chunkX = position.getX() >> 4;
        int chunkZ = position.getZ() >> 4;
        int sectionIndex = helper.getLevel().getSectionIndex(position.getY());
        // BiomeManager samples neighboring quart positions around a block. Fill
        // the current and negative-neighbor chunk/section so every sample near
        // this test entity resolves to the same deterministic biome.
        for (int xChunk = chunkX - 1; xChunk <= chunkX; xChunk++) {
            for (int zChunk = chunkZ - 1; zChunk <= chunkZ; zChunk++) {
                var chunk = helper.getLevel().getChunkAt(
                    new BlockPos(xChunk << 4, position.getY(), zChunk << 4)
                );
                for (int ySection = sectionIndex - 1; ySection <= sectionIndex; ySection++) {
                    LevelChunkSection section = chunk.getSection(ySection);
                    @SuppressWarnings("unchecked")
                    PalettedContainer<Holder<Biome>> biomes =
                        (PalettedContainer<Holder<Biome>>) section.getBiomes();
                    for (int x = 0; x < 4; x++) {
                        for (int y = 0; y < 4; y++) {
                            for (int z = 0; z < 4; z++) biomes.set(x, y, z, biome);
                        }
                    }
                }
                chunk.setUnsaved(true);
            }
        }
    }

    @GameTest(template = "empty", templateNamespace = "corecraft", batch = "corecraft", timeoutTicks = 40)
    public static void bedrockBiomeTagFiltersUseCurrentEntityBiome(GameTestHelper helper) {
        CoreCraftEntity entity = helper.spawn(
            EntityRegistry.GENERATED_BULK.get(0).get(), new Vec3(1.5D, 1.0D, 1.5D)
        );
        setBiomeForTest(helper, entity, Biomes.DESERT);
        helper.assertTrue(entity.level().getBiome(entity.blockPosition()).is(Biomes.DESERT),
            "the GameTest entity must be in the desert biome before evaluating Bedrock filters");

        JsonElement inDesert = JsonParser.parseString("""
            {
              "filters": {
                "test": "has_biome_tag",
                "value": "desert"
              },
              "add": { "component_groups": ["corecraft:in_bedrock_desert"] }
            }
            """);
        BedrockEntityEventRuntime.ExecutionResult desertResult =
            BedrockEntityEventRuntime.execute(entity, inDesert);
        helper.assertTrue(desertResult.appliedOperations() == 2
                && desertResult.unsupportedOperations() == 0,
            "the default-self has_biome_tag predicate must match the entity's desert biome");
        helper.assertTrue(entity.hasBedrockComponentGroup("corecraft:in_bedrock_desert"),
            "a matching Bedrock desert biome tag must execute its guarded action");

        entity.removeBedrockComponentGroup("corecraft:in_bedrock_desert");
        JsonElement notOcean = JsonParser.parseString("""
            {
              "filters": {
                "test": "has_biome_tag",
                "operator": "!=",
                "value": "ocean"
              },
              "add": { "component_groups": ["corecraft:not_in_bedrock_ocean"] }
            }
            """);
        BedrockEntityEventRuntime.ExecutionResult notOceanResult =
            BedrockEntityEventRuntime.execute(entity, notOcean);
        helper.assertTrue(notOceanResult.appliedOperations() == 2
                && notOceanResult.unsupportedOperations() == 0,
            "the not-equal operator must match when the entity is outside the ocean tag");
        helper.assertTrue(entity.hasBedrockComponentGroup("corecraft:not_in_bedrock_ocean"),
            "a supported negative biome-tag predicate must execute its guarded action");

        entity.removeBedrockComponentGroup("corecraft:not_in_bedrock_ocean");
        JsonElement oceanDoesNotMatch = JsonParser.parseString("""
            {
              "filters": {
                "test": "has_biome_tag",
                "value": "ocean"
              },
              "add": { "component_groups": ["corecraft:desert_is_not_ocean"] }
            }
            """);
        BedrockEntityEventRuntime.ExecutionResult oceanResult =
            BedrockEntityEventRuntime.execute(entity, oceanDoesNotMatch);
        helper.assertTrue(oceanResult.appliedOperations() == 0
                && oceanResult.unsupportedOperations() == 0,
            "a supported biome tag that does not match must skip its guarded action");
        helper.assertTrue(!entity.hasBedrockComponentGroup("corecraft:desert_is_not_ocean"),
            "a nonmatching ocean predicate must not execute its guarded action");

        JsonElement unknownTag = JsonParser.parseString("""
            {
              "filters": {
                "test": "has_biome_tag",
                "value": "not_a_bedrock_biome_tag"
              },
              "add": { "component_groups": ["corecraft:unknown_biome_tag_must_not_match"] }
            }
            """);
        BedrockEntityEventRuntime.ExecutionResult unknownResult =
            BedrockEntityEventRuntime.execute(entity, unknownTag);
        helper.assertTrue(unknownResult.appliedOperations() == 0
                && unknownResult.unsupportedOperations() == 1,
            "unknown Bedrock biome tags must be reported unsupported and fail closed");
        helper.assertTrue(!entity.hasBedrockComponentGroup("corecraft:unknown_biome_tag_must_not_match"),
            "unknown biome tags must not execute guarded actions");
        helper.succeed();
    }

    @GameTest(template = "empty", templateNamespace = "corecraft", batch = "corecraft", timeoutTicks = 40)
    public static void bedrockTypedPropertyFiltersEvaluateSafely(GameTestHelper helper) {
        CoreCraftEntity entity = helper.spawn(
            EntityRegistry.GENERATED_BULK.get(0).get(), new Vec3(1.5D, 1.0D, 1.5D)
        );
        entity.setBedrockProperty("corecraft:charge", IntTag.valueOf(7));
        entity.setBedrockProperty("corecraft:mode", StringTag.valueOf("ranged"));
        entity.setBedrockProperty("corecraft:enabled", ByteTag.valueOf((byte) 1));

        JsonElement matching = JsonParser.parseString("""
            {
              "filters": [
                {
                  "all_of": [
                    {
                      "test": "int_property",
                      "domain": "corecraft:charge",
                      "operator": ">=",
                      "value": 7
                    },
                    {
                      "any_of": [
                        {
                          "test": "enum_property",
                          "domain": "corecraft:mode",
                          "operator": "!=",
                          "value": "melee"
                        },
                        {
                          "test": "bool_property",
                          "domain": "corecraft:enabled"
                        }
                      ]
                    }
                  ]
                }
              ],
              "add": { "component_groups": ["corecraft:typed_filters_match"] }
            }
            """);
        BedrockEntityEventRuntime.ExecutionResult matched =
            BedrockEntityEventRuntime.execute(entity, matching);
        helper.assertTrue(matched.appliedOperations() == 2 && matched.unsupportedOperations() == 0,
            "nested all_of/any_of integer, enum and default-true boolean filters must evaluate");
        helper.assertTrue(entity.hasBedrockComponentGroup("corecraft:typed_filters_match"),
            "matching typed property filters must execute their guarded action");

        JsonElement noneOf = JsonParser.parseString("""
            {
              "filters": {
                "none_of": [
                  {
                    "test": "enum_property",
                    "domain": "corecraft:mode",
                    "value": "ranged"
                  }
                ]
              },
              "add": { "component_groups": ["corecraft:none_of_must_not_match"] }
            }
            """);
        BedrockEntityEventRuntime.ExecutionResult none =
            BedrockEntityEventRuntime.execute(entity, noneOf);
        helper.assertTrue(none.appliedOperations() == 1 && none.unsupportedOperations() == 0,
            "none_of must invert a fully supported matching predicate");
        helper.assertTrue(!entity.hasBedrockComponentGroup("corecraft:none_of_must_not_match"),
            "none_of matching child must suppress the guarded action");

        JsonElement difficulty = JsonParser.parseString(
            "{\"filters\":{\"test\":\"is_difficulty\",\"value\":\""
                + entity.level().getDifficulty().name().toLowerCase(java.util.Locale.ROOT)
                + "\"},\"add\":{\"component_groups\":[\"corecraft:difficulty_filter_match\"]}}"
        );
        BedrockEntityEventRuntime.ExecutionResult difficultyResult =
            BedrockEntityEventRuntime.execute(entity, difficulty);
        helper.assertTrue(difficultyResult.appliedOperations() == 2
                && difficultyResult.unsupportedOperations() == 0,
            "is_difficulty must compare against the active Java world difficulty");
        helper.assertTrue(entity.hasBedrockComponentGroup("corecraft:difficulty_filter_match"),
            "matching difficulty filter must execute the guarded action");

        JsonElement unsetProperty = JsonParser.parseString("""
            {
              "filters": {
                "test": "int_property",
                "domain": "corecraft:not_initialized",
                "operator": ">",
                "value": 0
              },
              "add": { "component_groups": ["corecraft:unset_property_must_not_match"] }
            }
            """);
        BedrockEntityEventRuntime.ExecutionResult unset =
            BedrockEntityEventRuntime.execute(entity, unsetProperty);
        helper.assertTrue(unset.appliedOperations() == 1 && unset.unsupportedOperations() == 0,
            "an unset but valid property must evaluate false rather than become an unsupported filter");
        helper.assertTrue(!entity.hasBedrockComponentGroup("corecraft:unset_property_must_not_match"),
            "an unset property must suppress its guarded action");

        JsonElement unsupportedSubject = JsonParser.parseString("""
            {
              "filters": {
                "test": "int_property",
                "domain": "corecraft:charge",
                "subject": "other",
                "value": 7
              },
              "add": { "component_groups": ["corecraft:unsupported_subject_must_not_match"] }
            }
            """);
        BedrockEntityEventRuntime.ExecutionResult unsupported =
            BedrockEntityEventRuntime.execute(entity, unsupportedSubject);
        helper.assertTrue(unsupported.appliedOperations() == 0
                && unsupported.unsupportedOperations() == 1,
            "non-self property subjects must fail closed");
        helper.assertTrue(!entity.hasBedrockComponentGroup("corecraft:unsupported_subject_must_not_match"),
            "unsupported filter subjects must not execute guarded actions");
        helper.succeed();
    }

    @GameTest(template = "empty", templateNamespace = "corecraft", batch = "corecraft", timeoutTicks = 40)
    public static void bedrockHasEquipmentFiltersEvaluateCurrentEntityHand(GameTestHelper helper) {
        CoreCraftEntity entity = helper.spawn(
            EntityRegistry.GENERATED_BULK.get(0).get(), new Vec3(1.5D, 1.0D, 1.5D)
        );
        entity.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));

        JsonElement mainHand = JsonParser.parseString("""
            {
              "filters": {
                "test": "has_equipment",
                "domain": "hand",
                "value": "minecraft:bow"
              },
              "add": { "component_groups": ["corecraft:has_bow_main_hand"] }
            }
            """);
        BedrockEntityEventRuntime.ExecutionResult mainResult =
            BedrockEntityEventRuntime.execute(entity, mainHand);
        helper.assertTrue(mainResult.appliedOperations() == 2
                && mainResult.unsupportedOperations() == 0,
            "a matching main-hand item must satisfy the default-self has_equipment filter");
        helper.assertTrue(entity.hasBedrockComponentGroup("corecraft:has_bow_main_hand"),
            "main-hand equipment matches must execute the guarded action");

        entity.removeBedrockComponentGroup("corecraft:has_bow_main_hand");
        entity.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        entity.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.BOW));
        JsonElement offHand = JsonParser.parseString("""
            {
              "filters": {
                "test": "has_equipment",
                "subject": "self",
                "domain": "hand",
                "operator": "equals",
                "value": "minecraft:bow"
              },
              "add": { "component_groups": ["corecraft:has_bow_off_hand"] }
            }
            """);
        BedrockEntityEventRuntime.ExecutionResult offResult =
            BedrockEntityEventRuntime.execute(entity, offHand);
        helper.assertTrue(offResult.appliedOperations() == 2
                && offResult.unsupportedOperations() == 0,
            "the general hand domain must match a bow held in the off hand");
        helper.assertTrue(entity.hasBedrockComponentGroup("corecraft:has_bow_off_hand"),
            "off-hand equipment matches must execute the guarded action");

        entity.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
        JsonElement missingNot = JsonParser.parseString("""
            {
              "filters": {
                "test": "has_equipment",
                "domain": "hand",
                "operator": "not",
                "value": "minecraft:bow"
              },
              "add": { "component_groups": ["corecraft:no_bow_held"] }
            }
            """);
        BedrockEntityEventRuntime.ExecutionResult notResult =
            BedrockEntityEventRuntime.execute(entity, missingNot);
        helper.assertTrue(notResult.appliedOperations() == 2
                && notResult.unsupportedOperations() == 0,
            "the not operator must match when neither hand contains the requested item");
        helper.assertTrue(entity.hasBedrockComponentGroup("corecraft:no_bow_held"),
            "a negative equipment predicate must execute its guarded action when no match exists");

        entity.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(
            BuiltInRegistries.ITEM.get(ResourceLocation.tryParse("corecraft:slingshot"))
        ));
        JsonElement bedrockNamespaceItem = JsonParser.parseString("""
            {
              "filters": {
                "test": "has_equipment",
                "domain": "hand",
                "value": "cc:slingshot"
              },
              "add": { "component_groups": ["corecraft:has_bedrock_slingshot"] }
            }
            """);
        BedrockEntityEventRuntime.ExecutionResult slingshotResult =
            BedrockEntityEventRuntime.execute(entity, bedrockNamespaceItem);
        helper.assertTrue(slingshotResult.appliedOperations() == 2
                && slingshotResult.unsupportedOperations() == 0,
            "Bedrock cc item identifiers must resolve to their corecraft Java registry entries");
        helper.assertTrue(entity.hasBedrockComponentGroup("corecraft:has_bedrock_slingshot"),
            "the source cc:slingshot predicate must match the Java corecraft:slingshot item");

        JsonElement unknownItem = JsonParser.parseString("""
            {
              "filters": {
                "test": "has_equipment",
                "domain": "hand",
                "value": "cc:item_that_does_not_exist"
              },
              "add": { "component_groups": ["corecraft:unknown_item_must_not_match"] }
            }
            """);
        BedrockEntityEventRuntime.ExecutionResult unknownItemResult =
            BedrockEntityEventRuntime.execute(entity, unknownItem);
        helper.assertTrue(unknownItemResult.appliedOperations() == 0
                && unknownItemResult.unsupportedOperations() == 1,
            "unknown Java item mappings must report unsupported instead of becoming false matches");
        helper.assertTrue(!entity.hasBedrockComponentGroup("corecraft:unknown_item_must_not_match"),
            "unknown item mappings must not execute guarded actions");

        JsonElement unsupportedSubject = JsonParser.parseString("""
            {
              "filters": {
                "test": "has_equipment",
                "subject": "other",
                "domain": "hand",
                "value": "minecraft:bow"
              },
              "add": { "component_groups": ["corecraft:other_equipment_must_not_match"] }
            }
            """);
        BedrockEntityEventRuntime.ExecutionResult otherResult =
            BedrockEntityEventRuntime.execute(entity, unsupportedSubject);
        helper.assertTrue(otherResult.appliedOperations() == 0
                && otherResult.unsupportedOperations() == 1,
            "other-entity equipment subjects must remain unsupported and fail closed");
        helper.assertTrue(!entity.hasBedrockComponentGroup("corecraft:other_equipment_must_not_match"),
            "an unsupported other-entity equipment predicate must not run its guarded action");

        JsonElement unsupportedDomain = JsonParser.parseString("""
            {
              "filters": {
                "test": "has_equipment",
                "domain": "inventory",
                "value": "minecraft:bow"
              },
              "add": { "component_groups": ["corecraft:unsupported_equipment_domain"] }
            }
            """);
        BedrockEntityEventRuntime.ExecutionResult domainResult =
            BedrockEntityEventRuntime.execute(entity, unsupportedDomain);
        helper.assertTrue(domainResult.appliedOperations() == 0
                && domainResult.unsupportedOperations() == 1,
            "equipment domains other than the source-used hand domain must fail closed");
        helper.assertTrue(!entity.hasBedrockComponentGroup("corecraft:unsupported_equipment_domain"),
            "unsupported equipment domains must not execute guarded actions");

        JsonElement sourceOtherTorso = JsonParser.parseString("""
            {
              "filters": {
                "test": "has_equipment",
                "subject": "other",
                "domain": "torso",
                "operator": "not",
                "value": "cc:shark_tooth_chestplate"
              },
              "add": { "component_groups": ["corecraft:other_torso_must_not_match"] }
            }
            """);
        BedrockEntityEventRuntime.ExecutionResult torsoResult =
            BedrockEntityEventRuntime.execute(entity, sourceOtherTorso);
        helper.assertTrue(torsoResult.appliedOperations() == 0
                && torsoResult.unsupportedOperations() == 1,
            "the source-used other-entity torso equipment predicate must fail closed");
        helper.assertTrue(!entity.hasBedrockComponentGroup("corecraft:other_torso_must_not_match"),
            "unsupported other-entity torso predicates must not execute guarded actions");
        helper.succeed();
    }

    @GameTest(template = "empty", templateNamespace = "corecraft", batch = "corecraft", timeoutTicks = 40)
    public static void bedrockRandomizeSelectsOneWeightedBranch(GameTestHelper helper) {
        var registration = EntityRegistry.GENERATED_BULK.stream()
            .filter(entry -> "capybara".equals(entry.getId().getPath()))
            .findFirst()
            .orElseThrow();
        CoreCraftEntity entity = helper.spawn(registration.get(), new Vec3(1.5D, 1.0D, 1.5D));

        JsonElement rawRandomize = JsonParser.parseString("""
            {
              "randomize": [
                {
                  "weight": 0,
                  "add": { "component_groups": ["corecraft:randomize_zero_weight"] }
                },
                {
                  "add": { "component_groups": ["corecraft:randomize_default_weight"] }
                }
              ]
            }
            """);
        BedrockEntityEventRuntime.ExecutionResult rawResult =
            BedrockEntityEventRuntime.execute(entity, rawRandomize);
        helper.assertTrue(rawResult.appliedOperations() == 1 && rawResult.unsupportedOperations() == 0,
            "raw randomize must select exactly one positive branch and default missing weights to one");
        helper.assertTrue(!entity.hasBedrockComponentGroup("corecraft:randomize_zero_weight")
                && entity.hasBedrockComponentGroup("corecraft:randomize_default_weight"),
            "zero-weight branches must never execute and the default-weight branch must execute");

        JsonElement compiledRandomize = JsonParser.parseString("""
            {
              "kind": "randomize",
              "branches": [
                {
                  "weight": 0,
                  "action": {
                    "kind": "operation",
                    "operation": "add",
                    "payload": { "component_groups": ["corecraft:compiled_randomize_zero"] }
                  }
                },
                {
                  "weight": null,
                  "action": {
                    "kind": "operation",
                    "operation": "add",
                    "payload": { "component_groups": ["corecraft:compiled_randomize_selected"] }
                  }
                }
              ]
            }
            """);
        BedrockEntityEventRuntime.ExecutionResult compiledResult =
            BedrockEntityEventRuntime.execute(entity, compiledRandomize);
        helper.assertTrue(compiledResult.appliedOperations() == 1 && compiledResult.unsupportedOperations() == 0,
            "compiled plans must treat a preserved null weight as the default weight of one");
        helper.assertTrue(!entity.hasBedrockComponentGroup("corecraft:compiled_randomize_zero")
                && entity.hasBedrockComponentGroup("corecraft:compiled_randomize_selected"),
            "compiled randomize must preserve weighted branch selection");

        JsonElement invalidRandomize = JsonParser.parseString("""
            {
              "randomize": [
                {
                  "weight": -1,
                  "add": { "component_groups": ["corecraft:invalid_randomize_weight"] }
                }
              ]
            }
            """);
        BedrockEntityEventRuntime.ExecutionResult invalidResult =
            BedrockEntityEventRuntime.execute(entity, invalidRandomize);
        helper.assertTrue(invalidResult.appliedOperations() == 0 && invalidResult.unsupportedOperations() == 1,
            "negative randomize weights must be rejected");
        helper.assertTrue(!entity.hasBedrockComponentGroup("corecraft:invalid_randomize_weight"),
            "invalid randomize branches must not apply effects");
        helper.succeed();
    }

    @GameTest(template = "empty", templateNamespace = "corecraft", batch = "corecraft", timeoutTicks = 40)
    public static void bedrockQueueCommandSupportsOnlySelfTagOperations(GameTestHelper helper) {
        var registration = EntityRegistry.GENERATED_BULK.stream()
            .filter(entry -> "capybara".equals(entry.getId().getPath()))
            .findFirst()
            .orElseThrow();
        CoreCraftEntity entity = helper.spawn(registration.get(), new Vec3(1.5D, 1.0D, 1.5D));
        entity.addTag("cc:remove_me");

        JsonElement commands = JsonParser.parseString("""
            {
              "queue_command": {
                "command": [
                  "tag @s add cc:added_by_bedrock_event",
                  "tag @s remove cc:remove_me",
                  "playsound mob.cat.eat @a ~ ~ ~ 1 1",
                  "tag @e add cc:must_not_target_others"
                ]
              }
            }
            """);
        BedrockEntityEventRuntime.ExecutionResult result =
            BedrockEntityEventRuntime.execute(entity, commands);
        helper.assertTrue(result.appliedOperations() == 2 && result.unsupportedOperations() == 2,
            "self tag add/remove commands must execute while sound and non-self selectors remain unsupported");
        helper.assertTrue(entity.getTags().contains("cc:added_by_bedrock_event")
                && !entity.getTags().contains("cc:remove_me")
                && !entity.getTags().contains("cc:must_not_target_others"),
            "only the two safe self-tag commands may change entity tags");
        helper.succeed();
    }
}
