package dev.theosis.corecraft.entity;

import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.goal.AvoidEntityGoal;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.TemptGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.animal.Fox;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Runtime checks for the common source-backed generic Bedrock AI adapters. */
@GameTestHolder("corecraft")
public final class CoreCraftEntityAiGameTests {
    private CoreCraftEntityAiGameTests() {}


    @GameTest(template = "bedrockaigametests.empty", templateNamespace = "corecraft", batch = "corecraft_move_indoors", timeoutTicks = 240)
    public static void advancedVillagersAndSoldiersMoveIndoorsWithSourcePriority(GameTestHelper helper) {
        buildRoofedMoveOutdoorsRoom(helper, 32);
        buildRoofedMoveOutdoorsRoom(helper, 48);
        for (int x = 24; x <= 60; x++) {
            for (int z = 24; z <= 33; z++) {
                helper.setBlock(new net.minecraft.core.BlockPos(x, 0, z),
                    net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
            }
        }

        ResourceLocation villagerId = ResourceLocation.tryParse("corecraft:advanced_arctic_villager");
        ResourceLocation soldierId = ResourceLocation.tryParse("corecraft:advanced_arctic_soldier");
        helper.assertTrue(villagerId != null && BuiltInRegistries.ENTITY_TYPE.containsKey(villagerId),
            "advanced arctic villager is registered");
        helper.assertTrue(soldierId != null && BuiltInRegistries.ENTITY_TYPE.containsKey(soldierId),
            "advanced arctic soldier is registered");

        AdvancedVillager villager = (AdvancedVillager) helper.spawn(
            BuiltInRegistries.ENTITY_TYPE.get(villagerId), new Vec3(26.5D, 1.0D, 28.5D));
        AbstractSoldier soldier = (AbstractSoldier) helper.spawn(
            BuiltInRegistries.ENTITY_TYPE.get(soldierId), new Vec3(42.5D, 1.0D, 28.5D));
        villager.setNoAi(true);
        soldier.setNoAi(true);

        helper.runAfterDelay(20, () -> {
            helper.assertTrue(villager.level().canSeeSky(villager.blockPosition())
                    && soldier.level().canSeeSky(soldier.blockPosition()),
                "both dedicated mobs begin outdoors before their source goals are enabled");
            helper.assertTrue(villager.hasActiveBedrockMoveIndoorsBehavior(),
                "advanced villager has a source-backed move_indoors behavior");
            helper.assertTrue(soldier.hasActiveBedrockMoveIndoorsBehavior(),
                "advanced soldier has a source-backed move_indoors behavior");
            villager.setNoAi(false);
            soldier.setNoAi(false);

            helper.runAfterDelay(180, () -> {
                net.minecraft.core.BlockPos villagerEnd =
                    villager.getBedrockMoveIndoorsLastSelectedDestination();
                net.minecraft.core.BlockPos soldierEnd =
                    soldier.getBedrockMoveIndoorsLastSelectedDestination();
                helper.assertTrue(!villager.level().canSeeSky(villager.blockPosition()),
                    "advanced villager reaches a covered position; goal="
                        + villager.getBedrockMoveIndoorsDebugState() + ", position=" + villager.position());
                helper.assertTrue(!soldier.level().canSeeSky(soldier.blockPosition()),
                    "advanced soldier reaches a covered position; goal="
                        + soldier.getBedrockMoveIndoorsDebugState() + ", position=" + soldier.position());
                helper.assertTrue(villagerEnd != null && !villager.level().canSeeSky(villagerEnd),
                    "villager selected path endpoint is covered; endpoint=" + villagerEnd);
                helper.assertTrue(soldierEnd != null && !soldier.level().canSeeSky(soldierEnd),
                    "soldier selected path endpoint is covered; endpoint=" + soldierEnd);
                helper.succeed();
            });
        });
    }

@PrefixGameTestTemplate(false)

    @PrefixGameTestTemplate(false)
    @GameTest(template = "webprojectilegametests.empty", templateNamespace = "corecraft", batch = "corecraft", timeoutTicks = 180)
    public static void nearestAttackableTargetUsesSourceFamilyFilters(GameTestHelper helper) {
        ResourceLocation bearId = ResourceLocation.tryParse("corecraft:bear");
        CoreCraftEntity bear = (CoreCraftEntity) helper.spawn(
            BuiltInRegistries.ENTITY_TYPE.get(bearId), new Vec3(1.5D, 1.0D, 1.5D));
        Fox fox = helper.spawn(EntityType.FOX, new Vec3(5.5D, 1.0D, 1.5D));
        Zombie zombie = helper.spawn(EntityType.ZOMBIE, new Vec3(3.5D, 1.0D, 1.5D));
        fox.setNoAi(true);
        zombie.setNoAi(true);

        helper.assertTrue(bear.addBedrockComponentGroup("cc:normal_targeting"),
            "source normal-targeting group activates its target behavior");
        helper.assertTrue(bear.hasBedrockGoal(NearestAttackableTargetGoal.class),
            "active group registers its nearest-target goal");
        var foxFilter = JsonParser.parseString(
            "{\"any_of\":[{\"subject\":\"other\",\"test\":\"is_family\",\"value\":\"fox\"}]}");
        BedrockEntityEventRuntime.FilterResult filterResult =
            BedrockEntityEventRuntime.evaluateFilters(bear, fox, foxFilter);
        helper.assertTrue(filterResult.supported() && filterResult.matches(),
            "vanilla fox family alias satisfies the source target filter");
        helper.runAfterDelay(80, () -> {
            helper.assertTrue(bear.getTarget() == fox,
                "the source is_family fox filter selects the fox and rejects the nearer zombie");
            helper.succeed();
        });
    }

    @PrefixGameTestTemplate(false)
    @GameTest(template = "bedrockaigametests.empty", templateNamespace = "corecraft", batch = "corecraft", timeoutTicks = 80)
    public static void avoidMobTypeUsesSourceFilters(GameTestHelper helper) {
        ResourceLocation npcId = ResourceLocation.tryParse("corecraft:adventure_1_1_quest_npc");
        CoreCraftEntity npc = (CoreCraftEntity) helper.spawn(
            BuiltInRegistries.ENTITY_TYPE.get(npcId), new Vec3(28.5D, 1.0D, 28.5D));
        Zombie zombie = helper.spawn(EntityType.ZOMBIE, new Vec3(32.5D, 1.0D, 28.5D));
        zombie.setNoAi(true);

        helper.assertTrue(npc.addBedrockComponentGroup("cc:panic"),
            "source panic group activates avoid_mob_type");
        helper.assertTrue(npc.hasBedrockGoal(AvoidEntityGoal.class),
            "active group registers the avoid-entity goal");

        var group = BedrockEntityEventRegistry.getComponentGroup(
            npc.getBedrockEntityId(), "cc:panic");
        var behavior = group.getAsJsonObject().getAsJsonObject("minecraft:behavior.avoid_mob_type");
        var filters = behavior.getAsJsonArray("entity_types").get(0).getAsJsonObject().get("filters");
        BedrockEntityEventRuntime.FilterResult filterResult =
            BedrockEntityEventRuntime.evaluateFilters(npc, zombie, filters);
        helper.assertTrue(filterResult.supported() && filterResult.matches(),
            "the source zombie family filter accepts a vanilla zombie");

        double initialDistance = npc.distanceTo(zombie);
        helper.runAfterDelay(25, () -> {
            helper.assertTrue(npc.distanceTo(zombie) > initialDistance + 0.05D,
                "the source avoid_mob_type goal moves the NPC away from the zombie (initial=" + initialDistance + ", final=" + npc.distanceTo(zombie) + ", position=" + npc.position() + ")");
            helper.succeed();
        });
    }

    @PrefixGameTestTemplate(false)
    @GameTest(template = "webprojectilegametests.empty", templateNamespace = "corecraft", batch = "corecraft", timeoutTicks = 100)
    public static void hurtByTargetHonorsSourceEntityFilters(GameTestHelper helper) {
        ResourceLocation deerId = ResourceLocation.tryParse("corecraft:deer");
        ResourceLocation bearId = ResourceLocation.tryParse("corecraft:bear");
        CoreCraftEntity deer = (CoreCraftEntity) helper.spawn(
            BuiltInRegistries.ENTITY_TYPE.get(deerId), new Vec3(1.5D, 1.0D, 1.5D));
        CoreCraftEntity bear = (CoreCraftEntity) helper.spawn(
            BuiltInRegistries.ENTITY_TYPE.get(bearId), new Vec3(5.5D, 1.0D, 1.5D));
        Zombie zombie = helper.spawn(EntityType.ZOMBIE, new Vec3(3.5D, 1.0D, 1.5D));
        bear.setNoAi(true);
        zombie.setNoAi(true);

        helper.assertTrue(deer.hasBedrockGoal(HurtByTargetGoal.class),
            "deer's filtered hurt_by_target behavior is registered");
        var hurtBehavior = BedrockEntityEventRegistry.getRootComponent(
            deer.getBedrockEntityId(), "minecraft:behavior.hurt_by_target");
        var entityTypes = hurtBehavior.getAsJsonObject().get("entity_types");
        var filters = entityTypes.isJsonArray()
            ? entityTypes.getAsJsonArray().get(0).getAsJsonObject().get("filters")
            : entityTypes.getAsJsonObject().get("filters");

        helper.assertTrue(deer.getBedrockFamilies().contains("deer"),
            "deer's root minecraft:type_family is exposed to filters");
        helper.assertTrue(bear.getBedrockFamilies().contains("bear"),
            "bear's root minecraft:type_family is exposed to filters");

        BedrockEntityEventRuntime.FilterResult rejected =
            BedrockEntityEventRuntime.evaluateFilters(deer, zombie, filters);
        BedrockEntityEventRuntime.FilterResult accepted =
            BedrockEntityEventRuntime.evaluateFilters(deer, bear, filters);
        helper.assertTrue(rejected.supported() && !rejected.matches(),
            "source hurt_by_target filters reject a zombie");
        helper.assertTrue(accepted.supported() && accepted.matches(),
            "source hurt_by_target filters accept a bear");

        deer.hurt(zombie.damageSources().mobAttack(zombie), 1.0F);
        helper.runAfterDelay(10, () -> {
            helper.assertTrue(deer.getTarget() == null,
                "the deer does not retaliate against a filtered-out zombie");
            deer.hurt(bear.damageSources().mobAttack(bear), 1.0F);
            helper.runAfterDelay(10, () -> {
                helper.assertTrue(deer.getTarget() == bear,
                    "the deer retaliates against a source-allowed bear");
                helper.succeed();
            });
        });
    }

    @PrefixGameTestTemplate(false)
    @GameTest(template = "webprojectilegametests.empty", templateNamespace = "corecraft", batch = "corecraft", timeoutTicks = 40)
    public static void bearRegistersItsCommonBedrockAiGoals(GameTestHelper helper) {
        ResourceLocation bearId = ResourceLocation.tryParse("corecraft:bear");
        helper.assertTrue(bearId != null && BuiltInRegistries.ENTITY_TYPE.containsKey(bearId),
            "source bear entity type is registered");
        var spawned = helper.spawn(BuiltInRegistries.ENTITY_TYPE.get(bearId),
            new Vec3(1.5D, 1.0D, 1.5D));
        helper.assertTrue(spawned instanceof CoreCraftEntity,
            "bear uses the generic CoreCraft runtime");
        CoreCraftEntity bear = (CoreCraftEntity) spawned;

        helper.assertTrue(bear.hasBedrockGoal(FloatGoal.class),
            "root minecraft:behavior.float becomes FloatGoal");
        helper.assertTrue(bear.hasBedrockGoal(LookAtPlayerGoal.class),
            "root minecraft:behavior.look_at_player becomes LookAtPlayerGoal");
        helper.assertTrue(bear.hasBedrockGoal(PanicGoal.class),
            "root minecraft:behavior.panic becomes PanicGoal");
        helper.assertTrue(bear.hasBedrockGoal(RandomLookAroundGoal.class),
            "root minecraft:behavior.random_look_around becomes RandomLookAroundGoal");
        helper.assertTrue(bear.hasBedrockGoal(WaterAvoidingRandomStrollGoal.class),
            "root minecraft:behavior.random_stroll becomes WaterAvoidingRandomStrollGoal");
        helper.assertTrue(bear.hasBedrockGoal(TemptGoal.class),
            "root minecraft:behavior.tempt resolves its source item list");
        helper.assertTrue(bear.hasBedrockGoal(HurtByTargetGoal.class),
            "unfiltered root minecraft:behavior.hurt_by_target becomes a target goal");

        bear.addBedrockComponentGroup("cc:tamed");
        helper.assertTrue(bear.hasBedrockGoal(FloatGoal.class),
            "rebuilding active-group goals preserves root goals");
        helper.succeed();
    }

    @PrefixGameTestTemplate(false)
    @GameTest(template = "bedrockaigametests.empty", templateNamespace = "corecraft", batch = "corecraft", timeoutTicks = 100)
    public static void advancedVillagerExecutesAndPersistsBedrockGroupAndPropertyEvents(GameTestHelper helper) {
        ResourceLocation villagerId = ResourceLocation.tryParse("corecraft:advanced_arctic_villager");
        helper.assertTrue(villagerId != null && BuiltInRegistries.ENTITY_TYPE.containsKey(villagerId),
            "advanced arctic villager has a dedicated registered Java entity type");
        var spawned = helper.spawn(BuiltInRegistries.ENTITY_TYPE.get(villagerId),
            new Vec3(24.5D, 1.0D, 24.5D));
        helper.assertTrue(spawned instanceof AdvancedVillager,
            "the source advanced villager is not routed through the generic mob runtime");
        AdvancedVillager villager = (AdvancedVillager) spawned;

        var addResult = BedrockEntityEventRuntime.execute(villager, JsonParser.parseString(
            "{\"add\":{\"component_groups\":\"minecraft:celebrate\"}}"));
        helper.assertTrue(addResult.appliedOperations() == 1 && addResult.unsupportedOperations() == 0,
            "the Bedrock event executor applies component groups to AdvancedVillager");
        helper.assertTrue(villager.getBedrockComponentIds().contains("minecraft:behavior.move_outdoors"),
            "the active celebrate group exposes its source move_outdoors component");

        var invalidGroupResult = BedrockEntityEventRuntime.execute(villager, JsonParser.parseString(
            "{\"add\":{\"component_groups\":\"corecraft:not_a_source_group\"}}"));
        helper.assertTrue(invalidGroupResult.appliedOperations() == 0
                && invalidGroupResult.unsupportedOperations() == 1
                && !villager.hasBedrockComponentGroup("corecraft:not_a_source_group"),
            "unknown component groups fail closed instead of being persisted as active source state");

        var propertyResult = BedrockEntityEventRuntime.execute(villager, JsonParser.parseString(
            "{\"set_property\":{\"cc:event_test\":7}}"));
        helper.assertTrue(propertyResult.appliedOperations() == 1 && propertyResult.unsupportedOperations() == 0,
            "the Bedrock event executor sets a typed property on AdvancedVillager");

        CompoundTag saved = new CompoundTag();
        villager.addAdditionalSaveData(saved);
        AdvancedVillager restored = (AdvancedVillager) helper.spawn(
            BuiltInRegistries.ENTITY_TYPE.get(villagerId), new Vec3(28.5D, 1.0D, 28.5D));
        restored.readAdditionalSaveData(saved);
        var restoredProperty = restored.getBedrockProperty("cc:event_test");
        helper.assertTrue(restored.hasBedrockComponentGroup("minecraft:celebrate"),
            "source component-group membership survives entity save/load");
        helper.assertTrue(restoredProperty instanceof IntTag intTag && intTag.getAsInt() == 7,
            "source event properties survive entity save/load");

        var removeResult = BedrockEntityEventRuntime.execute(restored, JsonParser.parseString(
            "{\"remove\":{\"component_groups\":\"minecraft:celebrate\"}}"));
        helper.assertTrue(removeResult.appliedOperations() == 1
                && !restored.hasBedrockComponentGroup("minecraft:celebrate"),
            "the Bedrock event executor removes component groups from AdvancedVillager");
        helper.succeed();
    }


    @PrefixGameTestTemplate(false)
    @GameTest(template = "bedrockaigametests.empty", templateNamespace = "corecraft", batch = "corecraft", timeoutTicks = 240)
    public static void advancedVillagersAndSoldiersMoveOutdoorsWhenCelebrateActivates(GameTestHelper helper) {
        buildRoofedMoveOutdoorsRoom(helper, 32);
        buildRoofedMoveOutdoorsRoom(helper, 40);

        ResourceLocation villagerId = ResourceLocation.tryParse("corecraft:advanced_arctic_villager");
        ResourceLocation soldierId = ResourceLocation.tryParse("corecraft:advanced_arctic_soldier");
        helper.assertTrue(villagerId != null && BuiltInRegistries.ENTITY_TYPE.containsKey(villagerId),
            "advanced arctic villager is registered");
        helper.assertTrue(soldierId != null && BuiltInRegistries.ENTITY_TYPE.containsKey(soldierId),
            "advanced arctic soldier is registered");

        var villagerEntity = helper.spawn(BuiltInRegistries.ENTITY_TYPE.get(villagerId),
            new Vec3(34.5D, 1.0D, 28.5D));
        var soldierEntity = helper.spawn(BuiltInRegistries.ENTITY_TYPE.get(soldierId),
            new Vec3(42.5D, 1.0D, 28.5D));
        helper.assertTrue(villagerEntity instanceof AdvancedVillager,
            "advanced villager retains its dedicated Java runtime");
        helper.assertTrue(soldierEntity instanceof AbstractSoldier,
            "advanced soldier retains its dedicated Java runtime");
        AdvancedVillager villager = (AdvancedVillager) villagerEntity;
        AbstractSoldier soldier = (AbstractSoldier) soldierEntity;

        villager.setNoAi(true);
        soldier.setNoAi(true);
        helper.runAfterDelay(20, () -> {
            helper.assertTrue(!villager.level().canSeeSky(villager.blockPosition())
                    && !soldier.level().canSeeSky(soldier.blockPosition()),
                "both entities start inside roofed rooms after the test-world lighting settles");
            villager.setNoAi(false);
            soldier.setNoAi(false);

        var villagerEvent = villager.triggerBedrockEvent("minecraft:start_celebrating");
        var soldierEvent = soldier.triggerBedrockEvent("minecraft:start_celebrating");
        helper.assertTrue(villagerEvent.appliedOperations() == 1 && villagerEvent.unsupportedOperations() == 0,
            "the source celebrate group activates on the advanced villager");
        helper.assertTrue(soldierEvent.appliedOperations() == 1 && soldierEvent.unsupportedOperations() == 0,
            "the source celebrate group activates on the advanced soldier");
        helper.assertTrue(villager.hasBedrockComponentGroup("minecraft:celebrate")
                && soldier.hasBedrockComponentGroup("minecraft:celebrate"),
            "both named source events activate the source celebrate component group");

        var invalidGroupEvent = villager.triggerBedrockEvent(
            "{\"add\":{\"component_groups\":\"corecraft:not_a_source_group\"}}");
        helper.assertTrue(invalidGroupEvent.appliedOperations() == 0
                && invalidGroupEvent.unsupportedOperations() == 1
                && !villager.hasBedrockComponentGroup("corecraft:not_a_source_group"),
            "events cannot persist misspelled or cross-entity component groups");

        soldier.setBedrockProperty("corecraft:celebration_test",
            net.minecraft.nbt.StringTag.valueOf("active"));
        net.minecraft.nbt.CompoundTag savedSoldierState = new net.minecraft.nbt.CompoundTag();
        soldier.addAdditionalSaveData(savedSoldierState);
        soldier.readAdditionalSaveData(savedSoldierState.copy());
        helper.assertTrue(soldier.hasBedrockComponentGroup("minecraft:celebrate")
                && net.minecraft.nbt.StringTag.valueOf("active").equals(
                    soldier.getBedrockProperty("corecraft:celebration_test")),
            "soldier celebration groups and typed properties survive an NBT round trip");

        helper.runAfterDelay(180, () -> {
            helper.assertTrue(villager.level().canSeeSky(villager.blockPosition()),
                "advanced villager exits to a reachable outdoor position; position="
                    + villager.position() + ", navigationDone=" + villager.getNavigation().isDone() + ", goal=" + villager.getBedrockMoveOutdoorsDebugState());
            helper.assertTrue(soldier.level().canSeeSky(soldier.blockPosition()),
                "advanced soldier exits to a reachable outdoor position; position="
                    + soldier.position() + ", navigationDone=" + soldier.getNavigation().isDone() + ", goal=" + soldier.getBedrockMoveOutdoorsDebugState());
            net.minecraft.core.BlockPos villagerPathEnd =
                villager.getBedrockMoveOutdoorsLastSelectedDestination();
            net.minecraft.core.BlockPos soldierPathEnd =
                soldier.getBedrockMoveOutdoorsLastSelectedDestination();
            helper.assertTrue(villagerPathEnd != null && villager.level().canSeeSky(villagerPathEnd),
                "villager navigation path itself ends at a safe outdoor stand position; endpoint="
                    + villagerPathEnd + ", goal=" + villager.getBedrockMoveOutdoorsDebugState());
            helper.assertTrue(soldierPathEnd != null && soldier.level().canSeeSky(soldierPathEnd),
                "soldier navigation path itself ends at a safe outdoor stand position; endpoint="
                    + soldierPathEnd + ", goal=" + soldier.getBedrockMoveOutdoorsDebugState());
            var villagerStop = villager.triggerBedrockEvent("minecraft:stop_celebrating");
            var soldierStop = soldier.triggerBedrockEvent("minecraft:stop_celebrating");
            helper.assertTrue(villagerStop.appliedOperations() == 1 && villagerStop.unsupportedOperations() == 0
                    && soldierStop.appliedOperations() == 1 && soldierStop.unsupportedOperations() == 0,
                "the named stop_celebrating source event executes for both dedicated entity types");
            helper.assertTrue(!villager.hasBedrockComponentGroup("minecraft:celebrate")
                    && !soldier.hasBedrockComponentGroup("minecraft:celebrate"),
                "stop_celebrating removes the live group and disables the outdoor behavior");
            helper.succeed();
        });
        });
    }

    private static void buildRoofedMoveOutdoorsRoom(GameTestHelper helper, int xStart) {
        for (int x = xStart - 4; x <= xStart + 8; x++) {
            for (int z = 24; z <= 33; z++) {
                helper.setBlock(new net.minecraft.core.BlockPos(x, 0, z),
                    net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
            }
        }
        for (int x = xStart; x <= xStart + 4; x++) {
            for (int z = 26; z <= 31; z++) {
                helper.setBlock(new net.minecraft.core.BlockPos(x, 0, z),
                    net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
                helper.setBlock(new net.minecraft.core.BlockPos(x, 4, z),
                    net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
                for (int y = 1; y <= 3; y++) {
                    helper.setBlock(new net.minecraft.core.BlockPos(x, y, z),
                        net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
                }
            }
        }
        for (int y = 1; y <= 3; y++) {
            for (int z = 26; z <= 31; z++) {
                if (z != 28) {
                    helper.setBlock(new net.minecraft.core.BlockPos(xStart, y, z),
                        net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
                }
                helper.setBlock(new net.minecraft.core.BlockPos(xStart + 4, y, z),
                    net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
            }
            for (int x = xStart; x <= xStart + 4; x++) {
                helper.setBlock(new net.minecraft.core.BlockPos(x, y, 26),
                    net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
                helper.setBlock(new net.minecraft.core.BlockPos(x, y, 31),
                    net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
            }
        }
    }


    @PrefixGameTestTemplate(false)
    @GameTest(template = "bedrockaigametests.empty", templateNamespace = "corecraft", batch = "corecraft_move_indoors", timeoutTicks = 100)
    public static void moveIndoorsAndGoHomeArbitrateSharedMovementControl(GameTestHelper helper) {
        buildRoofedMoveOutdoorsRoom(helper, 32);
        for (int x = 22; x <= 46; x++) {
            for (int z = 24; z <= 33; z++) {
                helper.setBlock(new net.minecraft.core.BlockPos(x, 0, z),
                    net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
            }
        }

        ResourceLocation npcId = ResourceLocation.tryParse("corecraft:adventure_1_1_quest_npc");
        CoreCraftEntity npc = (CoreCraftEntity) helper.spawn(
            BuiltInRegistries.ENTITY_TYPE.get(npcId), new Vec3(26.5D, 1.0D, 28.5D));
        npc.setNoAi(true);

        // Allow the source home component to capture its spawn anchor before
        // relocating the NPC into the space where both navigation goals compete.
        helper.runAfterDelay(3, () -> {
            npc.moveTo(42.5D, 1.0D, 28.5D, 0.0F, 0.0F);
            helper.assertTrue(npc.hasBedrockComponent("minecraft:home"),
                "the source NPC has a home anchor for go_home");
            helper.assertTrue(npc.hasBedrockGoal(CoreCraftEntity.BedrockMoveIndoorsGoal.class),
                "the source NPC registers move_indoors");
            helper.assertTrue(npc.hasBedrockGoal(CoreCraftEntity.BedrockGoHomeGoal.class),
                "the same source NPC registers go_home");
            npc.setNoAi(false);

            helper.runAfterDelay(10, () -> {
                String selector = npc.getBedrockGoalSelectorDebugState();
                boolean indoorsRunning = selector.contains("BedrockMoveIndoorsGoal=true");
                boolean goHomeRunning = selector.contains("BedrockGoHomeGoal=true");
                helper.assertTrue(indoorsRunning || goHomeRunning,
                    "at least one eligible source navigation goal acquires movement control; selector="
                        + selector + ", indoors=" + npc.getBedrockMoveIndoorsDebugState()
                        + ", goHome=" + npc.getBedrockGoHomeDebugState());
                helper.assertTrue(!(indoorsRunning && goHomeRunning),
                    "move_indoors and go_home must never run simultaneously while sharing MOVE control; selector="
                        + selector);
                helper.succeed();
            });
        });
    }


    @PrefixGameTestTemplate(false)
    @GameTest(template = "bedrockaigametests.empty", templateNamespace = "corecraft", batch = "corecraft_move_indoors", timeoutTicks = 220)
    public static void moveIndoorsFindsAndReachesNearbyCoveredPosition(GameTestHelper helper) {
        // Build a roofed shelter with a fully open approach so this test isolates indoor destination selection and navigation.
        for (int x = 32; x <= 36; x++) {
            for (int z = 26; z <= 31; z++) {
                helper.setBlock(new net.minecraft.core.BlockPos(x, 1, z),
                    net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
                helper.setBlock(new net.minecraft.core.BlockPos(x, 4, z),
                    net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
            }
        }
        for (int y = 1; y <= 3; y++) {
            for (int z = 26; z <= 31; z++) {
                helper.setBlock(new net.minecraft.core.BlockPos(36, y, z),
                    net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
            }
            for (int x = 32; x <= 36; x++) {
                helper.setBlock(new net.minecraft.core.BlockPos(x, y, 26),
                    net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
                helper.setBlock(new net.minecraft.core.BlockPos(x, y, 31),
                    net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
            }
        }
        // The empty template has no terrain. Give navigation a continuous floor
        // from the outdoor spawn to the covered room instead of a single isolated block.
        for (int x = 24; x <= 40; x++) {
            for (int z = 24; z <= 33; z++) {
                helper.setBlock(new net.minecraft.core.BlockPos(x, 0, z),
                    net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
            }
        }

        ResourceLocation npcId = ResourceLocation.tryParse("corecraft:quest_master_adventure");
        CoreCraftEntity npc = (CoreCraftEntity) helper.spawn(
            BuiltInRegistries.ENTITY_TYPE.get(npcId), new Vec3(26.5D, 1.0D, 28.5D));
        npc.setNoAi(true);
        net.minecraft.core.BlockPos outdoorStart = npc.blockPosition();
        helper.getLevel().setBlock(outdoorStart.below(),
            net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 3);
        for (int y = outdoorStart.getY(); y < helper.getLevel().getMaxBuildHeight(); y++) {
            helper.getLevel().setBlock(new net.minecraft.core.BlockPos(
                outdoorStart.getX(), y, outdoorStart.getZ()),
                net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
        }

        // Let the queued skylight/heightmap updates from the shelter blocks settle before testing visibility.
        helper.runAfterDelay(20, () -> {
            net.minecraft.core.BlockPos coveredStand = helper.absolutePos(
                new net.minecraft.core.BlockPos(34, 2, 28));
            net.minecraft.core.BlockPos coveredFloor = coveredStand.below(2);
            net.minecraft.core.BlockPos coveredRoof = coveredStand.above(2);
            helper.assertTrue(helper.getLevel().getBlockState(coveredRoof)
                    .is(net.minecraft.world.level.block.Blocks.STONE),
                "the shelter roof is present at the expected absolute world position "
                    + coveredRoof + ": " + helper.getLevel().getBlockState(coveredRoof));
            helper.assertTrue(helper.getLevel().getBlockState(coveredFloor)
                    .is(net.minecraft.world.level.block.Blocks.STONE),
                "the shelter floor is present at the expected absolute world position "
                    + coveredFloor + ": " + helper.getLevel().getBlockState(coveredFloor));
            helper.assertTrue(!helper.getLevel().canSeeSky(coveredStand),
                "the expected interior stand position is actually covered; position="
                    + coveredStand + ", above=" + helper.getLevel().getBlockState(coveredStand.above())
                    + ", roof=" + helper.getLevel().getBlockState(coveredRoof));
            helper.assertTrue(npc.level().canSeeSky(npc.blockPosition()),
                "the NPC starts outdoors before its source goal is allowed to tick; position="
                    + npc.position() + ", startBlock=" + helper.getLevel().getBlockState(outdoorStart)
                    + ", above=" + helper.getLevel().getBlockState(outdoorStart.above()));
            npc.setNoAi(false);
            helper.assertTrue(npc.hasBedrockGoal(CoreCraftEntity.BedrockMoveIndoorsGoal.class),
                "the source move_indoors component registers its goal");
            helper.runAfterDelay(160, () -> {
                net.minecraft.world.level.pathfinder.Path adjacentProbe =
                    npc.getNavigation().createPath(outdoorStart.offset(2, 0, 0), 0);
                net.minecraft.world.level.pathfinder.Path shelterProbe =
                    npc.getNavigation().createPath(coveredStand.below(), 0);
                net.minecraft.core.BlockPos selectedIndoorDestination =
                    npc.getBedrockMoveIndoorsLastSelectedDestination();
                helper.assertTrue(selectedIndoorDestination != null
                        && !helper.getLevel().canSeeSky(selectedIndoorDestination),
                    "the selected navigation path itself ends in a covered stand position; destination="
                        + selectedIndoorDestination + ", goal=" + npc.getBedrockMoveIndoorsDebugState());
                net.minecraft.core.BlockPos firstRejectedCandidate =
                    npc.getBedrockMoveIndoorsFirstRejectedCandidate();
                net.minecraft.world.level.pathfinder.Path firstRejectedProbe = firstRejectedCandidate == null
                    ? null : npc.getNavigation().createPath(firstRejectedCandidate, 0);
                String adjacentProbeState = adjacentProbe == null ? "null"
                    : "reachable=" + adjacentProbe.canReach() + ", end=" + adjacentProbe.getEndNode();
                String shelterProbeState = shelterProbe == null ? "null"
                    : "reachable=" + shelterProbe.canReach() + ", end=" + shelterProbe.getEndNode();
                String firstRejectedProbeState = firstRejectedCandidate == null ? "none"
                    : firstRejectedCandidate + " -> "
                        + (firstRejectedProbe == null ? "null"
                            : "reachable=" + firstRejectedProbe.canReach()
                                + ", end=" + firstRejectedProbe.getEndNode());
                helper.assertTrue(!npc.level().canSeeSky(npc.blockPosition()),
                    "the NPC reaches a covered position using a reachable path; goal="
                        + npc.getBedrockMoveIndoorsDebugState()
                        + ", selector=" + npc.getBedrockGoalSelectorDebugState()
                        + ", adjacentProbe=" + adjacentProbeState
                        + ", shelterProbe=" + shelterProbeState
                        + ", firstRejectedProbe=" + firstRejectedProbeState
                        + ", position=" + npc.position());
                helper.succeed();
            });
        });
    }

    @PrefixGameTestTemplate(false)
    @GameTest(template = "webprojectilegametests.empty", templateNamespace = "corecraft", batch = "corecraft", timeoutTicks = 80)
    public static void sourcePickupItemsRejectsItemsOutsideShareablesAndPersistsInventory(GameTestHelper helper) {
        ResourceLocation entityId = ResourceLocation.tryParse("corecraft:quest_master_adventure");
        CoreCraftEntity entity = (CoreCraftEntity) helper.spawn(
            BuiltInRegistries.ENTITY_TYPE.get(entityId), new Vec3(1.5D, 1.0D, 1.5D));
        helper.assertTrue(!entity.canPickUpLoot(),
            "Bedrock pickup uses its explicit goal without enabling vanilla global pickup");

        helper.assertTrue(entity.getInventory().getContainerSize() == 8,
            "root minecraft:inventory creates the source-declared eight-slot private inventory");
        helper.assertTrue(entity.hasBedrockGoal(CoreCraftEntity.BedrockPickupItemsGoal.class),
            "root minecraft:behavior.pickup_items registers its source goal");
        helper.assertTrue(!entity.isBedrockPickupToEquipmentEnabled(),
            "root pickup settings keep collection in the private inventory");

        entity.getInventory().setItem(0, new ItemStack(Items.PAPER, 2));
        CompoundTag saved = new CompoundTag();
        entity.addAdditionalSaveData(saved);
        CoreCraftEntity restored = (CoreCraftEntity) helper.spawn(
            BuiltInRegistries.ENTITY_TYPE.get(entityId), new Vec3(6.5D, 1.0D, 1.5D));
        restored.readAdditionalSaveData(saved);
        helper.assertTrue(restored.getInventory().getContainerSize() == 8
                && restored.getInventory().getItem(0).is(Items.PAPER)
                && restored.getInventory().getItem(0).getCount() == 2,
            "the source-sized private inventory survives entity NBT save and load");

        Vec3 droppedPosition = helper.absoluteVec(new Vec3(2.5D, 1.0D, 1.5D));
        ItemEntity dropped = new ItemEntity(helper.getLevel(), droppedPosition.x, droppedPosition.y,
            droppedPosition.z, new ItemStack(Items.IRON_SWORD));
        helper.assertTrue(entity.distanceToSqr(dropped) <= 1.01D,
            "dropped item is positioned relative to the test structure and within pickup range");
        dropped.setNoPickUpDelay();
        helper.getLevel().addFreshEntity(dropped);
        helper.runAfterDelay(30, () -> {
            helper.assertTrue(entity.getInventory().getItem(0).is(Items.PAPER),
                "inventory-only pickup leaves the existing private inventory intact");
            helper.assertTrue(dropped.isAlive() && dropped.getItem().is(Items.IRON_SWORD),
                "items absent from source shareables are not collected when can_pickup_any_item is false");
            helper.succeed();
        });
    }

    @PrefixGameTestTemplate(false)
    @GameTest(template = "bedrockaigametests.empty", templateNamespace = "corecraft", batch = "corecraft", timeoutTicks = 80)
    public static void pickupComponentGroupActivatesEquipmentCollection(GameTestHelper helper) {
        ResourceLocation seagullId = ResourceLocation.tryParse("corecraft:seagull");
        CoreCraftEntity seagull = (CoreCraftEntity) helper.spawn(
            BuiltInRegistries.ENTITY_TYPE.get(seagullId), new Vec3(28.5D, 1.0D, 28.5D));

        net.minecraft.core.BlockPos pickupFloor = seagull.blockPosition();
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                helper.getLevel().setBlock(pickupFloor.offset(dx, -1, dz),
                    net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 3);
            }
        }

        helper.assertTrue(seagull.getInventory().getContainerSize() == 1,
            "root minecraft:inventory creates the source-declared one-slot private inventory");
        helper.assertTrue(!seagull.hasBedrockGoal(CoreCraftEntity.BedrockPickupItemsGoal.class),
            "the source pickup goal is absent until cc:find_item is active");
        helper.assertTrue(!seagull.canPickUpLoot(),
            "inactive source pickup behavior leaves vanilla item eligibility disabled");
        helper.assertTrue(seagull.addBedrockComponentGroup("cc:find_item"),
            "source cc:find_item component group activates");
        helper.assertTrue(seagull.hasBedrockGoal(CoreCraftEntity.BedrockPickupItemsGoal.class),
            "component-group minecraft:behavior.pickup_items registers its source goal");
        helper.assertTrue(!seagull.canPickUpLoot(),
            "active Bedrock pickup does not enable vanilla global pickup");
        helper.assertTrue(!seagull.isNoAi(),
            "source pickup behavior requires the seagull AI tick to remain enabled");
        helper.assertTrue(seagull.isBedrockPickupToEquipmentEnabled(),
            "group pickup settings use the hand/equipment collection route");
        helper.assertTrue(seagull.canHoldItem(new ItemStack(Items.IRON_SWORD)),
            "can_pickup_any_item overrides vanilla canHoldItem for the active equipment route");

        Vec3 droppedPosition = helper.absoluteVec(new Vec3(29.5D, 1.0D, 28.5D));
        ItemEntity dropped = new ItemEntity(helper.getLevel(), droppedPosition.x, droppedPosition.y,
            droppedPosition.z, new ItemStack(Items.IRON_SWORD));
        helper.assertTrue(seagull.distanceToSqr(dropped) <= 1.01D,
            "dropped item is positioned relative to the test structure and within pickup range");
        dropped.setNoPickUpDelay();
        helper.assertTrue(helper.getLevel().addFreshEntity(dropped),
            "the synthetic dropped item is inserted into the GameTest world");
        helper.assertTrue(dropped.isAlive() && !dropped.hasPickUpDelay(),
            "the synthetic item is eligible for immediate source-goal pickup");
        helper.runAfterDelay(30, () -> {
            String pickupGoalState = seagull.getBedrockPickupDebugState();
            helper.assertTrue(!pickupGoalState.contains("searchCalls=0")
                    && !pickupGoalState.contains("tickCalls=0"),
                "active pickup goal must be scheduled by the entity AI selector (state="
                    + pickupGoalState + ")");
            helper.assertTrue(seagull.getItemBySlot(EquipmentSlot.MAINHAND).is(Items.IRON_SWORD),
                "group pickup goal equips an eligible dropped sword (mob=" + seagull.position()
                    + ", item=" + dropped.position()
                    + ", itemAlive=" + dropped.isAlive()
                    + ", itemPickupDelay=" + dropped.hasPickUpDelay()
                    + ", itemStack=" + dropped.getItem()
                    + ", mainHand=" + seagull.getItemBySlot(EquipmentSlot.MAINHAND)
                    + ", goal=" + seagull.getBedrockPickupDebugState() + ")");
            helper.assertTrue(!seagull.canPickUpLoot(),
                "equipment pickup uses vanilla slot selection without enabling global loot pickup");
            helper.assertTrue(seagull.removeBedrockComponentGroup("cc:find_item"),
                "source cc:find_item component group deactivates");
            helper.assertTrue(!seagull.hasBedrockGoal(CoreCraftEntity.BedrockPickupItemsGoal.class),
                "removing the group removes its source pickup goal");
            helper.assertTrue(!seagull.canPickUpLoot(),
                "removing the last source pickup behavior restores the vanilla eligibility default");
            helper.succeed();
        });
    }

    @PrefixGameTestTemplate(false)
    @GameTest(template = "bedrockaigametests.empty", templateNamespace = "corecraft", batch = "corecraft", timeoutTicks = 140)
    public static void randomFlyUsesSourceFlightGroupsAndFindsDestinations(GameTestHelper helper) {
        ResourceLocation owlId = ResourceLocation.tryParse("corecraft:owl");
        CoreCraftEntity owl = (CoreCraftEntity) helper.spawn(
            BuiltInRegistries.ENTITY_TYPE.get(owlId), new Vec3(28.5D, 1.0D, 28.5D));

        net.minecraft.core.BlockPos owlFlightFloor = owl.blockPosition();
        for (int dx = -12; dx <= 12; dx++) {
            for (int dz = -12; dz <= 12; dz++) {
                helper.getLevel().setBlock(owlFlightFloor.offset(dx, -1, dz),
                    net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 3);
            }
        }
        helper.assertTrue(owl.addBedrockComponentGroup("cc:tamed"),
            "owl activates the source tamed flight group");
        helper.assertTrue(owl.getNavigation() instanceof FlyingPathNavigation,
            "owl uses flying navigation while its source flight group is active");
        helper.assertTrue(owl.hasBedrockGoal(CoreCraftEntity.BedrockRandomFlyGoal.class),
            "owl registers source random_fly from its tamed group");
        Vec3 owlStart = owl.position();

        ResourceLocation seagullId = ResourceLocation.tryParse("corecraft:seagull");
        CoreCraftEntity seagull = (CoreCraftEntity) helper.spawn(
            BuiltInRegistries.ENTITY_TYPE.get(seagullId), new Vec3(10.5D, 1.0D, 10.5D));

        net.minecraft.core.BlockPos seagullFlightFloor = seagull.blockPosition();
        for (int dx = -12; dx <= 12; dx++) {
            for (int dz = -12; dz <= 12; dz++) {
                helper.getLevel().setBlock(seagullFlightFloor.offset(dx, -1, dz),
                    net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 3);
            }
        }
        helper.assertTrue(seagull.addBedrockComponentGroup("cc:flying_with_item"),
            "seagull activates the source flying-with-item group");
        helper.assertTrue(seagull.getNavigation() instanceof FlyingPathNavigation,
            "seagull uses flying navigation while its source flight group is active");
        helper.assertTrue(seagull.hasBedrockGoal(CoreCraftEntity.BedrockRandomFlyGoal.class),
            "seagull registers source random_fly from its flying-with-item group");
        Vec3 seagullStart = seagull.position();

        helper.runAfterDelay(60, () -> {
            double owlTravelled = owl.distanceToSqr(owlStart);
            double seagullTravelled = seagull.distanceToSqr(seagullStart);
            // A destination may be reached before this sample; displacement verifies
            // that the goal actually moved the entity without depending on transient path state.
            helper.assertTrue(owlTravelled > 0.25D,
                "owl random_fly produces real movement (distance squared: " + owlTravelled
                    + ", state=" + owl.getBedrockRandomFlyDebugState() + ")");
            helper.assertTrue(seagullTravelled > 0.25D,
                "seagull random_fly produces real movement (distance squared: " + seagullTravelled
                    + ", state=" + seagull.getBedrockRandomFlyDebugState() + ")");
            helper.assertTrue(owl.removeBedrockComponentGroup("cc:tamed"),
                "removing the source tamed group disables owl flight");
            helper.assertTrue(owl.getNavigation() instanceof net.minecraft.world.entity.ai.navigation.GroundPathNavigation
                    && !owl.isNoGravity(),
                "removing the source flight group immediately restores ground navigation and gravity");
            helper.assertTrue(!owl.hasBedrockGoal(CoreCraftEntity.BedrockRandomFlyGoal.class),
                "removing the source tamed group removes random_fly");
            helper.succeed();
        });
    }

    @PrefixGameTestTemplate(false)
    @GameTest(template = "bedrockaigametests.empty", templateNamespace = "corecraft", batch = "corecraft", timeoutTicks = 300)
    public static void groundedFollowOwnerUsesSourceTamingEventAndDistances(GameTestHelper helper) {
        ResourceLocation cassowaryId = ResourceLocation.tryParse("corecraft:cassowary");
        CoreCraftEntity cassowary = (CoreCraftEntity) helper.spawn(
            BuiltInRegistries.ENTITY_TYPE.get(cassowaryId), new Vec3(24.5D, 1.0D, 28.5D));

        net.minecraft.core.BlockPos followFloor = cassowary.blockPosition();
        for (int dx = -2; dx <= 14; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                helper.getLevel().setBlock(followFloor.offset(dx, -1, dz),
                    net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 3);
            }
        }
        // Loader FakePlayer supplies a safe synthetic network handler for item/stat updates,
        // while avoiding PlayerList login hooks that try to sync AzureLib client configuration.
        ServerPlayer owner = FakePlayerFactory.get(helper.getLevel(),
            new GameProfile(UUID.randomUUID(), "CoreCraftGameTestOwner"));
        helper.getLevel().players().add(owner);
        Vec3 ownerPosition = helper.absoluteVec(new Vec3(36.5D, 1.0D, 28.5D));
        owner.moveTo(ownerPosition.x, ownerPosition.y, ownerPosition.z, 0.0F, 0.0F);

        helper.assertTrue(cassowary.addBedrockComponentGroup("cc:tameable"),
            "adult cassowary activates its source tameable component group");
        owner.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WHEAT_SEEDS));
        cassowary.mobInteract(owner, InteractionHand.MAIN_HAND);
        helper.assertTrue(owner.getUUID().equals(cassowary.getOwnerUUID()),
            "source tameable interaction assigns the interacting player as owner");
        helper.assertTrue(cassowary.hasBedrockComponentGroup("cc:tamed"),
            "the source tame event activates the tamed component group");
        helper.assertTrue(cassowary.hasBedrockGoal(CoreCraftEntity.BedrockFollowOwnerGoal.class),
            "the active grounded follow_owner component registers its AI goal");

        double initialDistanceSqr = cassowary.distanceToSqr(owner);
        helper.assertTrue(initialDistanceSqr > 100.0D,
            "the owner begins beyond the source start_distance threshold");

        ResourceLocation owlId = ResourceLocation.tryParse("corecraft:owl");
        CoreCraftEntity owl = (CoreCraftEntity) helper.spawn(
            BuiltInRegistries.ENTITY_TYPE.get(owlId), new Vec3(24.5D, 1.0D, 29.5D));
        owl.setBedrockOwnerUUID(owner.getUUID());
        // The flight assertions below validate navigation selection and lifecycle only;
        // keep this structural check from adding a second long-running pathfinder to
        // the grounded movement test.
        owl.setNoAi(true);
        helper.assertTrue(owl.addBedrockComponentGroup("cc:tamed"),
            "the owl source tamed group can be activated for navigation capability checks");
        helper.assertTrue(owl.getNavigation() instanceof FlyingPathNavigation,
            "the owl switches to source-driven flying path navigation immediately");
        helper.assertTrue(owl.hasBedrockGoal(CoreCraftEntity.BedrockFollowOwnerGoal.class),
            "the owl's source tamed group registers the flying follow_owner goal");
        helper.assertTrue(!owl.isNoGravity(),
            "the owl retains gravity because its source root physics sets has_gravity=true");
        helper.assertTrue(Math.abs(owl.getAttributeValue(
                net.minecraft.world.entity.ai.attributes.Attributes.FLYING_SPEED) - 0.35D) < 1.0E-4D,
            "the owl's source root movement value configures its flying-speed attribute");

        helper.runAfterDelay(160, () -> {
            double finalDistanceSqr = cassowary.distanceToSqr(owner);
            helper.assertTrue(finalDistanceSqr < initialDistanceSqr,
                "the cassowary navigates toward its assigned owner (initial=" + Math.sqrt(initialDistanceSqr) + ", final=" + Math.sqrt(finalDistanceSqr) + ", owner=" + owner.position() + ", cassowary=" + cassowary.position() + ")");
            helper.assertTrue(finalDistanceSqr <= 25.0D,
                "ground following reaches the configured stop-distance region (actual distance: "
                    + Math.sqrt(finalDistanceSqr) + ", state=" + cassowary.getBedrockFollowOwnerDebugState() + ")");

            helper.assertTrue(owl.removeBedrockComponentGroup("cc:tamed"),
                "the owl's source tamed group deactivates");
            helper.assertTrue(owl.getNavigation() instanceof net.minecraft.world.entity.ai.navigation.GroundPathNavigation
                    && !owl.isNoGravity(),
                "removing the last flight component restores ground navigation and original gravity immediately");
            helper.assertTrue(!owl.hasBedrockGoal(CoreCraftEntity.BedrockFollowOwnerGoal.class),
                "removing the source tamed group removes the follow_owner goal");

            helper.assertTrue(cassowary.removeBedrockComponentGroup("cc:tamed"),
                "removing the source tamed group succeeds");
            helper.assertTrue(!cassowary.hasBedrockGoal(CoreCraftEntity.BedrockFollowOwnerGoal.class),
                "removing the source tamed group removes the follow_owner goal");
            helper.getLevel().players().remove(owner);
            helper.succeed();
        });
    }



    @PrefixGameTestTemplate(false)
    @GameTest(template = "webprojectilegametests.empty", templateNamespace = "corecraft", batch = "corecraft", timeoutTicks = 80)
    public static void shareItemsTransfersOnlyTheConfiguredSurplus(GameTestHelper helper) {
        ResourceLocation villagerId = ResourceLocation.tryParse("corecraft:advanced_plains_villager");
        AdvancedVillager donor = (AdvancedVillager) helper.spawn(
            BuiltInRegistries.ENTITY_TYPE.get(villagerId), new Vec3(1.5D, 1.0D, 1.5D));
        AdvancedVillager recipient = (AdvancedVillager) helper.spawn(
            BuiltInRegistries.ENTITY_TYPE.get(villagerId), new Vec3(3.0D, 1.0D, 1.5D));
        recipient.setNoAi(true);

        helper.assertTrue(donor.addBedrockComponentGroup("behavior_peasant"),
            "donor activates its source villager shareables");
        helper.assertTrue(recipient.addBedrockComponentGroup("behavior_peasant"),
            "recipient activates its source villager shareables");
        donor.getInventory().setItem(0, new ItemStack(Items.BREAD, 10));
        helper.assertTrue(donor.hasBedrockShareItemsGoal(),
            "the source share_items behavior registers on AdvancedVillager");

        helper.runAfterDelay(20, () -> {
            int donorBread = donor.getInventory().getItem(0).getCount();
            int recipientBread = recipient.getInventory().getItem(0).getCount();
            helper.assertTrue(donorBread == 7 && recipientBread == 3,
                "sharing preserves the source surplus of 6 and recipient want amount of 3 (donor="
                    + donorBread + ", recipient=" + recipientBread + ")");
            helper.assertTrue(donorBread + recipientBread == 10,
                "sharing transfers items without duplication or loss");
            helper.succeed();
        });
    }

    @PrefixGameTestTemplate(false)
    @GameTest(template = "webprojectilegametests.empty", templateNamespace = "corecraft", batch = "corecraft", timeoutTicks = 80)
    public static void shareItemsRejectsTargetsOutsideTheSourceFamily(GameTestHelper helper) {
        ResourceLocation villagerId = ResourceLocation.tryParse("corecraft:advanced_plains_villager");
        AdvancedVillager donor = (AdvancedVillager) helper.spawn(
            BuiltInRegistries.ENTITY_TYPE.get(villagerId), new Vec3(1.5D, 1.0D, 1.5D));
        CoreCraftEntity nonVillager = (CoreCraftEntity) helper.spawn(
            BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.tryParse("corecraft:seagull")),
            new Vec3(3.0D, 1.0D, 1.5D));
        nonVillager.setNoAi(true);
        helper.assertTrue(donor.addBedrockComponentGroup("behavior_peasant"),
            "donor activates source shareables");
        donor.getInventory().setItem(0, new ItemStack(Items.BREAD, 10));

        helper.runAfterDelay(30, () -> {
            helper.assertTrue(donor.getInventory().getItem(0).getCount() == 10,
                "the source villager-family filter prevents sharing with a seagull");
            helper.succeed();
        });
    }

    @PrefixGameTestTemplate(false)
    @GameTest(template = "webprojectilegametests.empty", templateNamespace = "corecraft", batch = "corecraft", timeoutTicks = 80)
    public static void shareItemsDoesNotDropPickupOnlyShareables(GameTestHelper helper) {
        ResourceLocation villagerId = ResourceLocation.tryParse("corecraft:advanced_plains_villager");
        AdvancedVillager donor = (AdvancedVillager) helper.spawn(
            BuiltInRegistries.ENTITY_TYPE.get(villagerId), new Vec3(1.5D, 1.0D, 1.5D));
        AdvancedVillager recipient = (AdvancedVillager) helper.spawn(
            BuiltInRegistries.ENTITY_TYPE.get(villagerId), new Vec3(3.0D, 1.0D, 1.5D));
        recipient.setNoAi(true);
        helper.assertTrue(donor.addBedrockComponentGroup("work_schedule_farmer"),
            "farmer donor activates its source work-schedule shareables");
        helper.assertTrue(recipient.addBedrockComponentGroup("work_schedule_farmer"),
            "farmer recipient activates its source work-schedule shareables");
        donor.getInventory().setItem(0, new ItemStack(Items.WHEAT_SEEDS, 64));

        helper.runAfterDelay(30, () -> {
            helper.assertTrue(donor.getInventory().getItem(0).getCount() == 64
                    && recipient.getInventory().getItem(0).isEmpty(),
                "pickup_only seed shareables remain with the donor");
            helper.succeed();
        });
    }



    @PrefixGameTestTemplate(false)
    @GameTest(template = "bedrockaigametests.empty", templateNamespace = "corecraft", batch = "corecraft_owl_move_to_block", timeoutTicks = 300)
    public static void moveToBlockTriggersOwlTreeArrivalEvent(GameTestHelper helper) {
        ResourceLocation owlId = ResourceLocation.tryParse("corecraft:owl");
        CoreCraftEntity owl = (CoreCraftEntity) helper.spawn(
            BuiltInRegistries.ENTITY_TYPE.get(owlId), new Vec3(28.5D, 1.0D, 28.5D));
        net.minecraft.core.BlockPos origin = owl.blockPosition();
        // GameTests share generated world space outside the template. Remove nearby
        // natural foliage so this test has deterministic target blocks.
        for (int dx = -12; dx <= 12; dx++) {
            for (int dy = -8; dy <= 8; dy++) {
                for (int dz = -12; dz <= 12; dz++) {
                    net.minecraft.core.BlockPos check = origin.offset(dx, dy, dz);
                    if (helper.getLevel().hasChunkAt(check)
                        && helper.getLevel().getBlockState(check).is(net.minecraft.tags.BlockTags.LEAVES)) {
                        helper.getLevel().setBlock(check,
                            net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
                    }
                }
            }
        }

        // A closer but fully enclosed leaves block must not prevent the owl from
        // choosing the farther reachable canopy.
        net.minecraft.core.BlockPos obstructedTarget = origin.offset(-3, 0, 4);
        for (int dx = -3; dx <= 3; dx++) {
            for (int dy = -3; dy <= 3; dy++) {
                for (int dz = -3; dz <= 3; dz++) {
                    helper.getLevel().setBlock(obstructedTarget.offset(dx, dy, dz),
                        net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 3);
                }
            }
        }
        helper.getLevel().setBlock(obstructedTarget,
            net.minecraft.world.level.block.Blocks.OAK_LEAVES.defaultBlockState(), 3);

        net.minecraft.core.BlockPos canopy = origin.offset(7, 2, 0);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                helper.getLevel().setBlock(canopy.offset(dx, 0, dz),
                    net.minecraft.world.level.block.Blocks.OAK_LEAVES.defaultBlockState(), 3);
            }
        }

        helper.assertTrue(owl.addBedrockComponentGroup("cc:look_for_tree"),
            "owl activates its source tree-seeking component group");
        helper.assertTrue(owl.getNavigation() instanceof FlyingPathNavigation,
            "owl uses flight navigation while seeking a canopy");
        helper.assertTrue(owl.hasBedrockGoal(CoreCraftEntity.BedrockMoveToBlockGoal.class),
            "owl registers source move_to_block for leaves");

        helper.runAfterDelay(220, () -> {
            helper.assertTrue(!owl.hasBedrockComponentGroup("cc:look_for_tree"),
                "reaching the leaves block dispatches cc:on_tree and removes the search group (owl=" + owl.position() + ", target=" + canopy + ", distance=" + Math.sqrt(owl.distanceToSqr(canopy.getX() + 0.5D, canopy.getY() + 2.0D, canopy.getZ() + 0.5D)) + ", navigationDone=" + owl.getNavigation().isDone()
                    + ", goal=" + owl.getBedrockMoveToBlockDebugState() + ")");
            helper.assertTrue(!owl.hasBedrockGoal(CoreCraftEntity.BedrockMoveToBlockGoal.class),
                "the on_tree event removes the active move_to_block goal");
            helper.succeed();
        });
    }

    @PrefixGameTestTemplate(false)
    @GameTest(template = "bedrockaigametests.empty", templateNamespace = "corecraft", batch = "corecraft", timeoutTicks = 300)
    public static void moveToBlockTriggersCapybaraBathingEvent(GameTestHelper helper) {
        ResourceLocation capybaraId = ResourceLocation.tryParse("corecraft:capybara");
        CoreCraftEntity capybara = (CoreCraftEntity) helper.spawn(
            BuiltInRegistries.ENTITY_TYPE.get(capybaraId), new Vec3(28.5D, 1.0D, 28.5D));

        net.minecraft.core.BlockPos floorOrigin = capybara.blockPosition();
        for (int dx = 0; dx <= 10; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                helper.getLevel().setBlock(floorOrigin.offset(dx, -2, dz),
                    net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 3);
                // floorOrigin is captured at spawn time, before the capybara settles
                // onto the platform. The live entity can therefore be one block lower.
                // Clear from floorOrigin.y through three blocks above it so the entire
                // walking volume is open even after that initial settling step.
                for (int dy = 0; dy <= 3; dy++) {
                    helper.getLevel().setBlock(floorOrigin.offset(dx, dy, dz),
                        net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
                }
            }
        }
        net.minecraft.core.BlockPos mud = capybara.blockPosition().offset(7, -1, 0);
        for (int dx = 0; dx < 3; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                helper.getLevel().setBlock(mud.offset(dx, 0, dz),
                    net.minecraft.world.level.block.Blocks.MUD.defaultBlockState(), 3);
            }
        }

        helper.assertTrue(capybara.addBedrockComponentGroup("cc:look_for_mud"),
            "capybara activates its source mud-seeking component group");
        helper.assertTrue(capybara.hasBedrockGoal(CoreCraftEntity.BedrockMoveToBlockGoal.class),
            "capybara registers source move_to_block for mud");

        helper.runAfterDelay(220, () -> {
            helper.assertTrue(capybara.hasBedrockComponentGroup("cc:bath_timer"),
                "reaching mud dispatches cc:start_bathing and activates the bath timer group"
                    + " (position=" + capybara.position()
                    + ", distance=" + Math.sqrt(capybara.distanceToSqr(
                        mud.getX() + 0.5D, mud.getY() + 1.0D, mud.getZ() + 0.5D))
                    + ", navigationDone=" + capybara.getNavigation().isDone()
                    + ", goal=" + capybara.getBedrockMoveToBlockDebugState() + ")");
            helper.assertTrue(!capybara.hasBedrockComponentGroup("cc:look_for_mud"),
                "the start_bathing event removes the search group");
            helper.succeed();
        });
    }

    @PrefixGameTestTemplate(false)
    @GameTest(template = "bedrockaigametests.empty", templateNamespace = "corecraft", batch = "corecraft", timeoutTicks = 40)
    public static void moveToBlockTargetFiltersRejectWaterloggedBlocks(GameTestHelper helper) {
        var dryBlock = net.minecraft.world.level.block.Blocks.OAK_STAIRS.defaultBlockState()
            .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED, false);
        var waterloggedBlock = dryBlock.setValue(
            net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED, true);
        var dryOnly = JsonParser.parseString(
            "{\"test\":\"is_waterlogged\",\"subject\":\"block\",\"operator\":\"==\",\"value\":false}");
        var dryResult = BedrockBlockFilterRuntime.evaluate(dryBlock, dryOnly);
        var wetResult = BedrockBlockFilterRuntime.evaluate(waterloggedBlock, dryOnly);
        helper.assertTrue(dryResult.supported() && dryResult.matches(),
            "is_waterlogged=false accepts a dry waterloggable block");
        helper.assertTrue(wetResult.supported() && !wetResult.matches(),
            "is_waterlogged=false rejects a waterlogged block");

        var grouped = JsonParser.parseString(
            "{\"all_of\":[{\"test\":\"is_waterlogged\",\"subject\":\"block\",\"value\":false},"
                + "{\"none_of\":[{\"test\":\"is_waterlogged\",\"subject\":\"block\",\"value\":true}]}]}");
        var groupedResult = BedrockBlockFilterRuntime.evaluate(dryBlock, grouped);
        helper.assertTrue(groupedResult.supported() && groupedResult.matches(),
            "nested all_of and none_of filters are evaluated conjunctively");

        var anyOf = JsonParser.parseString(
            "{\"any_of\":[{\"test\":\"is_waterlogged\",\"subject\":\"block\",\"value\":true},"
                + "{\"test\":\"is_waterlogged\",\"subject\":\"block\",\"operator\":\"=\",\"value\":false}]}");
        var anyOfDry = BedrockBlockFilterRuntime.evaluate(dryBlock, anyOf);
        var anyOfWet = BedrockBlockFilterRuntime.evaluate(waterloggedBlock, anyOf);
        helper.assertTrue(anyOfDry.supported() && anyOfDry.matches()
                && anyOfWet.supported() && anyOfWet.matches(),
            "any_of accepts a candidate matching either nested predicate");

        var unknown = JsonParser.parseString(
            "{\"test\":\"is_something_not_supported\",\"subject\":\"block\",\"value\":true}");
        var unknownResult = BedrockBlockFilterRuntime.evaluate(dryBlock, unknown);
        helper.assertTrue(!unknownResult.supported() && !unknownResult.matches(),
            "unsupported block predicates fail closed rather than selecting a target");
        helper.succeed();
    }


    @PrefixGameTestTemplate(false)
    @GameTest(template = "bedrockaigametests.empty", templateNamespace = "corecraft", batch = "corecraft_go_home", timeoutTicks = 1100)
    public static void goHomeReturnsToSpawnAndDispatchesSourceEvent(GameTestHelper helper) {
        ResourceLocation cassowaryId = ResourceLocation.tryParse("corecraft:cassowary");
        CoreCraftEntity cassowary = (CoreCraftEntity) helper.spawn(
            BuiltInRegistries.ENTITY_TYPE.get(cassowaryId),
            new Vec3(28.5D, 1.0D, 28.5D));
        net.minecraft.core.BlockPos expectedHome = cassowary.blockPosition();
        for (int dx = -1; dx <= 14; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                net.minecraft.core.BlockPos floorPosition = helper.absolutePos(
                    new net.minecraft.core.BlockPos(28 + dx, 0, 28 + dz));
                helper.getLevel().setBlock(floorPosition,
                    net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 3);
            }
        }
        helper.assertTrue(cassowary.hasBedrockComponent("minecraft:home"),
            "cassowary exposes its source home component");
        helper.assertTrue(BedrockEntityEventRegistry.getEventAction("corecraft:cassowary", "cc:reach_home") != null,
            "source cc:reach_home event is present in the packaged event plan");
        helper.assertTrue(!cassowary.hasBedrockComponentGroup("cc:wants_to_lay_egg"),
            "cassowary starts without the post-arrival egg-laying group");
        helper.runAfterDelay(3, () -> {
            net.minecraft.nbt.CompoundTag savedHome = new net.minecraft.nbt.CompoundTag();
            cassowary.addAdditionalSaveData(savedHome);
            helper.assertTrue(savedHome.contains("CoreCraftBedrockHomePosition", net.minecraft.nbt.Tag.TAG_LONG),
                "go_home must persist its captured home anchor (tickCount=" + cassowary.tickCount
                    + ", clientSide=" + cassowary.level().isClientSide
                    + ", hasHome=" + cassowary.hasBedrockComponent("minecraft:home")
                    + ", position=" + cassowary.blockPosition() + ")");
            helper.assertTrue(savedHome.getLong("CoreCraftBedrockHomePosition") == expectedHome.asLong(),
                "go_home must persist the original home block position");
            Vec3 away = helper.absoluteVec(new Vec3(40.5D, 1.0D, 28.5D));
            cassowary.moveTo(away.x, away.y, away.z, 0.0F, 0.0F);
            helper.assertTrue(cassowary.addBedrockComponentGroup("cc:pregnant"),
                "pregnancy activates the source go_home behavior");
            helper.assertTrue(cassowary.hasBedrockGoal(CoreCraftEntity.BedrockGoHomeGoal.class),
                "source go_home registers when its component group is active");

            // One scheduled assertion avoids recursively queuing callbacks while the
            // entity's component groups and goal selector are being rebuilt.
            helper.runAfterDelay(900, () -> {
                double reachedDistanceSqr = cassowary.getBedrockGoHomeReachedDistanceSqr();
                helper.assertTrue(cassowary.hasBedrockComponentGroup("cc:wants_to_lay_egg"),
                    "cc:reach_home adds cc:wants_to_lay_egg; goal diagnostics: "
                        + cassowary.getBedrockGoHomeDebugState());
                helper.assertTrue(!cassowary.hasBedrockComponentGroup("cc:pregnant"),
                    "cc:reach_home removes the pregnancy group");
                helper.assertTrue(Double.isFinite(reachedDistanceSqr) && reachedDistanceSqr <= 16.0D,
                    "cc:reach_home is dispatched within source goal_radius"
                        + " (reachedDistanceSqr=" + reachedDistanceSqr
                        + ", position=" + cassowary.position()
                        + ", home=" + expectedHome
                        + ", goal=" + cassowary.getBedrockGoHomeDebugState() + ")");
                helper.succeed();
            });
        });
    }



    @PrefixGameTestTemplate(false)
    @GameTest(template = "bedrockaigametests.empty", templateNamespace = "corecraft", batch = "corecraft_restrict_open_door", timeoutTicks = 80)
    public static void restrictOpenDoorKeepsCoveredNpcInsideAtNight(GameTestHelper helper) {
        for (int x = 26; x <= 31; x++) {
            for (int z = 26; z <= 30; z++) {
                helper.setBlock(new net.minecraft.core.BlockPos(x, 0, z),
                    net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
                helper.setBlock(new net.minecraft.core.BlockPos(x, 4, z),
                    net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
            }
        }
        for (int y = 1; y <= 3; y++) {
            for (int z = 26; z <= 30; z++) {
                if (z != 28) {
                    helper.setBlock(new net.minecraft.core.BlockPos(31, y, z),
                        net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
                }
                helper.setBlock(new net.minecraft.core.BlockPos(26, y, z),
                    net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
            }
            for (int x = 26; x <= 31; x++) {
                helper.setBlock(new net.minecraft.core.BlockPos(x, y, 26),
                    net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
                helper.setBlock(new net.minecraft.core.BlockPos(x, y, 30),
                    net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
            }
        }

        net.minecraft.world.level.block.state.BlockState door = 
            net.minecraft.world.level.block.Blocks.OAK_DOOR.defaultBlockState()
                .setValue(net.minecraft.world.level.block.DoorBlock.FACING,
                    net.minecraft.core.Direction.NORTH)
                .setValue(net.minecraft.world.level.block.DoorBlock.OPEN, false)
                .setValue(net.minecraft.world.level.block.DoorBlock.HINGE,
                    net.minecraft.world.level.block.state.properties.DoorHingeSide.LEFT);
        helper.setBlock(new net.minecraft.core.BlockPos(31, 1, 28),
            door.setValue(net.minecraft.world.level.block.DoorBlock.HALF,
                net.minecraft.world.level.block.state.properties.DoubleBlockHalf.LOWER));
        helper.setBlock(new net.minecraft.core.BlockPos(31, 2, 28),
            door.setValue(net.minecraft.world.level.block.DoorBlock.HALF,
                net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER));

        ResourceLocation npcId = ResourceLocation.tryParse("corecraft:adventure_1_1_quest_npc");
        CoreCraftEntity npc = (CoreCraftEntity) helper.spawn(
            BuiltInRegistries.ENTITY_TYPE.get(npcId), new Vec3(29.5D, 1.0D, 28.5D));
        helper.getLevel().setDayTime(1000L);

        // Let the roof's skylight propagate while the test remains in daytime,
        // so the goal has not yet changed the navigation flags.
        helper.runAfterDelay(2, () -> {
            helper.assertTrue(!helper.getLevel().canSeeSky(npc.blockPosition()),
                "the NPC begins inside a roofed room");
            helper.assertTrue(npc.hasBedrockGoal(CoreCraftEntity.BedrockRestrictOpenDoorGoal.class),
                "the root restrict_open_door behavior registers for the quest NPC");
            helper.assertTrue(npc.getNavigation() instanceof net.minecraft.world.entity.ai.navigation.GroundPathNavigation,
                "the test NPC uses ground navigation");
            net.minecraft.world.entity.ai.navigation.GroundPathNavigation navigation =
                (net.minecraft.world.entity.ai.navigation.GroundPathNavigation) npc.getNavigation();
            helper.assertTrue(navigation.canOpenDoors() && navigation.canPassDoors(),
                "source walk navigation starts with door interaction enabled");

            helper.getLevel().setDayTime(14000L);
            helper.runAfterDelay(6, () -> {
                helper.assertTrue(!navigation.canOpenDoors() && !navigation.canPassDoors(),
                    "restrict_open_door disables opening and passing while the NPC is indoors at night");

                helper.getLevel().setDayTime(1000L);
                helper.runAfterDelay(5, () -> {
                    helper.assertTrue(navigation.canOpenDoors() && navigation.canPassDoors(),
                        "restrict_open_door restores the original navigation flags at daytime");
                    helper.succeed();
                });
            });
        });
    }



    @PrefixGameTestTemplate(false)
    @GameTest(template = "bedrockaigametests.empty", templateNamespace = "corecraft", batch = "corecraft_restrict_open_door", timeoutTicks = 35)
    public static void restrictOpenDoorDoesNotDisableOutdoorNightNavigation(GameTestHelper helper) {
        ResourceLocation npcId = ResourceLocation.tryParse("corecraft:adventure_1_1_quest_npc");
        CoreCraftEntity npc = (CoreCraftEntity) helper.spawn(
            BuiltInRegistries.ENTITY_TYPE.get(npcId), new Vec3(28.5D, 1.0D, 28.5D));
        helper.getLevel().setDayTime(14000L);
        net.minecraft.core.BlockPos outdoorStart = npc.blockPosition();
        for (int y = outdoorStart.getY(); y < helper.getLevel().getMaxBuildHeight(); y++) {
            helper.getLevel().setBlock(new net.minecraft.core.BlockPos(
                outdoorStart.getX(), y, outdoorStart.getZ()),
                net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
        }

        helper.runAfterDelay(2, () -> {
            helper.assertTrue(helper.getLevel().canSeeSky(npc.blockPosition()),
                "the negative test NPC begins outdoors after skylight updates");
            helper.assertTrue(npc.getNavigation()
                    instanceof net.minecraft.world.entity.ai.navigation.GroundPathNavigation,
                "the outdoor NPC uses ground navigation");
            net.minecraft.world.entity.ai.navigation.GroundPathNavigation navigation =
                (net.minecraft.world.entity.ai.navigation.GroundPathNavigation) npc.getNavigation();
            helper.assertTrue(navigation.canOpenDoors() && navigation.canPassDoors(),
                "outdoor nighttime navigation begins with door access enabled");

            helper.runAfterDelay(8, () -> {
                helper.assertTrue(navigation.canOpenDoors() && navigation.canPassDoors(),
                    "restrict_open_door leaves outdoor nighttime door navigation unchanged");
                helper.succeed();
            });
        });
    }


}
