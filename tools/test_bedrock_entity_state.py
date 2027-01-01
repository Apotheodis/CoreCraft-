#!/usr/bin/env python3
"""Source-level parity checks for persisted Bedrock entity state on both loaders."""
from __future__ import annotations

import json
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
ENTITY_PATH = Path("src/main/java/dev/theosis/corecraft/entity/CoreCraftEntity.java")
LOADERS = ("forge-1.20.1", "neoforge-1.21.1")


class BedrockEntityStateTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.sources = [
            (ROOT / loader / ENTITY_PATH).read_text(encoding="utf-8")
            for loader in LOADERS
        ]

    def test_loader_runtime_implementations_are_identical(self):
        self.assertEqual(self.sources[0], self.sources[1])

    def test_component_group_state_supports_add_remove_and_query(self):
        source = self.sources[0]
        self.assertIn("addBedrockComponentGroup(String groupId)", source)
        self.assertIn("removeBedrockComponentGroup(String groupId)", source)
        self.assertIn("hasBedrockComponentGroup(String groupId)", source)
        self.assertIn("Collections.unmodifiableSet(this.bedrockComponentGroups)", source)

    def test_properties_are_typed_and_defensively_copied(self):
        source = self.sources[0]
        self.assertIn("setBedrockProperty(String propertyId, Tag value)", source)
        self.assertIn("this.bedrockProperties.put(requireBedrockKey(propertyId), value.copy())", source)
        self.assertIn("return value == null ? null : value.copy()", source)
        self.assertIn("removeBedrockProperty(String propertyId)", source)

    def test_groups_and_properties_round_trip_through_entity_nbt(self):
        source = self.sources[0]
        self.assertIn("addAdditionalSaveData(CompoundTag tag)", source)
        self.assertIn("readAdditionalSaveData(CompoundTag tag)", source)
        self.assertIn('tag.put(BEDROCK_GROUPS_TAG, groups)', source)
        self.assertIn('tag.put(BEDROCK_PROPERTIES_TAG, this.bedrockProperties.copy())', source)
        self.assertIn('tag.getList(BEDROCK_GROUPS_TAG, Tag.TAG_STRING)', source)
        self.assertIn('tag.getCompound(BEDROCK_PROPERTIES_TAG).copy()', source)

    def test_blank_identifiers_are_rejected(self):
        self.assertIn('value == null || value.isBlank()', self.sources[0])

    def test_source_declared_property_defaults_are_initialized_and_restored(self):
        source = self.sources[0]
        self.assertIn("initializeBedrockPropertyDefaults();", source)
        self.assertIn('BedrockEntityEventRegistry.getPropertyDefinitions(entityId)', source)
        self.assertIn('case "bool"', source)
        self.assertIn('case "int"', source)
        self.assertIn('case "float"', source)
        self.assertIn('case "enum"', source)
        self.assertIn('this.bedrockProperties.merge(tag.getCompound(BEDROCK_PROPERTIES_TAG).copy())', source)

    def test_profile_lookup_uses_unqualified_path_and_event_registry_keeps_namespace(self):
        source = self.sources[0]
        self.assertIn("String entityId = entityKey.toString()", source)
        self.assertIn("CoreCraftEntityProfiles.get(entityKey.getPath())", source)
        self.assertIn("BedrockEntityEventRegistry.getComponentGroup(entityId, groupId)", source)

    def test_active_component_groups_drive_supported_vanilla_attributes(self):
        source = self.sources[0]
        for token in (
            "refreshBedrockComponentAttributes()",
            'components.get("minecraft:health")',
            'components.get("minecraft:movement")',
            'components.get("minecraft:attack")',
            'health.getAsJsonObject().get("max")',
            'movement.getAsJsonObject().get("value")',
            'attack.getAsJsonObject().get("damage")',
            "Attributes.MAX_HEALTH",
            "Attributes.MOVEMENT_SPEED",
            "Attributes.ATTACK_DAMAGE",
            "if (this.getHealth() > maxHealth) this.setHealth((float) maxHealth)",
            "Double.isFinite(value)",
        ):
            self.assertIn(token, source)

    def test_queued_playsound_game_tests_cover_aliases_and_safe_relative_coordinates(self):
        test_path = Path("src/main/java/dev/theosis/corecraft/entity/BedrockBiomeTagGameTests.java")
        for loader in LOADERS:
            source = (ROOT / loader / test_path).read_text(encoding="utf-8")
            self.assertIn("bedrockQueuedPlaySoundResolvesKnownSoundsAndRelativeCoordinates", source)
            self.assertIn("Bedrock random.break maps to the vanilla item-break sound", source)
            self.assertIn("absolute coordinates are rejected", source)
            self.assertIn("non-finite coordinate offsets are rejected", source)

    def test_is_family_game_tests_cover_root_and_group_membership(self):
        test_path = Path("src/main/java/dev/theosis/corecraft/entity/BedrockBiomeTagGameTests.java")
        for loader in LOADERS:
            source = (ROOT / loader / test_path).read_text(encoding="utf-8")
            self.assertIn("bedrockIsFamilyReadsRootAndActiveGroupFamilies", source)
            self.assertIn("root and active-group type_family values are combined", source)
            self.assertIn("is_family matches a root Bedrock type family", source)
            self.assertIn("is_family matches a family contributed by an active group", source)
            self.assertIn("malformed is_family values fail closed", source)

    def test_dedicated_villagers_expose_source_root_and_active_group_families(self):
        family_path = Path("src/main/java/dev/theosis/corecraft/entity/BedrockVariantSubject.java")
        villager_path = Path("src/main/java/dev/theosis/corecraft/entity/AdvancedVillager.java")
        runtime_path = Path("src/main/java/dev/theosis/corecraft/entity/BedrockEntityEventRuntime.java")
        test_path = Path("src/main/java/dev/theosis/corecraft/entity/BedrockBiomeTagGameTests.java")
        for loader in LOADERS:
            family = (ROOT / loader / family_path).read_text(encoding="utf-8")
            villager = (ROOT / loader / villager_path).read_text(encoding="utf-8")
            runtime = (ROOT / loader / runtime_path).read_text(encoding="utf-8")
            tests = (ROOT / loader / test_path).read_text(encoding="utf-8")
            self.assertIn("interface BedrockFamilySubject", family)
            self.assertIn("implements BedrockVariantSubject, BedrockFamilySubject", villager)
            self.assertIn("getBedrockFamilies()", villager)
            self.assertIn("instanceof BedrockFamilySubject familySubject", runtime)
            self.assertIn("dedicatedVillagerFamiliesIncludeActiveProfessionGroups", tests)
            self.assertIn("active profession group families are included", tests)

    def test_is_family_runtime_uses_source_root_and_active_group_type_family(self):
        registry_path = Path("src/main/java/dev/theosis/corecraft/entity/BedrockEntityEventRegistry.java")
        entity_path = Path("src/main/java/dev/theosis/corecraft/entity/CoreCraftEntity.java")
        runtime_path = Path("src/main/java/dev/theosis/corecraft/entity/BedrockEntityEventRuntime.java")
        for loader in LOADERS:
            registry = (ROOT / loader / registry_path).read_text(encoding="utf-8")
            entity = (ROOT / loader / entity_path).read_text(encoding="utf-8")
            runtime = (ROOT / loader / runtime_path).read_text(encoding="utf-8")
            self.assertIn("getRootComponent(String javaEntityId, String componentId)", registry)
            self.assertIn("JsonElement rootTypeFamily = BedrockEntityEventRegistry.getRootComponent(", entity)
            self.assertIn('rootComponents.add("minecraft:type_family", rootTypeFamily)', entity)
            self.assertIn('components.getAsJsonObject().get("minecraft:type_family")', entity)
            self.assertIn('if ("is_family".equals(test))', runtime)
            self.assertIn('evaluateIsFamily(getEntityFamilies(filterSubject), filter.get("value"), operator)', runtime)

    def test_boolean_entity_state_game_tests_cover_comparisons_and_type_mismatch(self):
        test_path = Path("src/main/java/dev/theosis/corecraft/entity/BedrockBiomeTagGameTests.java")
        for loader in LOADERS:
            source = (ROOT / loader / test_path).read_text(encoding="utf-8")
            self.assertIn("bedrockBooleanEntityStateFiltersCompareAndFailClosed", source)
            self.assertIn("boolean entity-state equality matches true", source)
            self.assertIn("string values are not coerced into boolean predicates", source)
            self.assertIn("entity-type-incompatible state filters fail closed", source)
            self.assertIn("boolean entity-state filters evaluate the supplied other entity", source)

    def test_boolean_entity_state_filter_names_are_mapped_to_safe_entity_apis(self):
        runtime_path = Path("src/main/java/dev/theosis/corecraft/entity/BedrockEntityEventRuntime.java")
        for loader in LOADERS:
            source = (ROOT / loader / runtime_path).read_text(encoding="utf-8")
            self.assertIn("isBooleanEntityStateFilter(test)", source)
            self.assertIn("readBooleanEntityState(test, filterSubject)", source)
            for name in (
                "is_alive", "is_baby", "is_daytime", "is_in_water", "is_leashed",
                "is_moving", "is_on_ground", "is_riding", "is_sleeping",
                "is_sneaking", "is_sprinting", "is_tamed", "is_wet",
            ):
                self.assertIn(f'"{name}"', source)
            self.assertIn("instanceof AgeableMob", source)
            self.assertIn("instanceof TamableAnimal", source)
            self.assertIn("instanceof LivingEntity", source)

    def test_other_subject_game_tests_cover_context_and_fail_closed_cases(self):
        test_path = Path("src/main/java/dev/theosis/corecraft/entity/BedrockBiomeTagGameTests.java")
        for loader in LOADERS:
            source = (ROOT / loader / test_path).read_text(encoding="utf-8")
            self.assertIn("bedrockOtherSubjectUsesCallerEntityAndFailsClosedWhenMissing", source)
            self.assertIn('subject other evaluates the supplied Mob', source)
            self.assertIn('subject other without a caller-supplied entity fails closed', source)
            self.assertIn('unresolved Bedrock subjects fail closed', source)

    def test_event_runtime_threads_other_subject_without_implicit_fallback(self):
        runtime_path = Path("src/main/java/dev/theosis/corecraft/entity/BedrockEntityEventRuntime.java")
        entity_path = Path("src/main/java/dev/theosis/corecraft/entity/CoreCraftEntity.java")
        for loader in LOADERS:
            runtime = (ROOT / loader / runtime_path).read_text(encoding="utf-8")
            entity = (ROOT / loader / entity_path).read_text(encoding="utf-8")
            self.assertIn('execute(BedrockEntityEventSubject entity, Entity other, JsonElement action)', runtime)
            self.assertIn('case "self" -> entity', runtime)
            self.assertIn('case "other" -> other', runtime)
            self.assertIn('if (filterSubject == null) return new FilterResult(false, false);', runtime)
            self.assertIn('private static FilterResult evaluateHasBiomeTag(Entity entity,', runtime)
            self.assertIn('private static FilterResult evaluateHasEquipment(LivingEntity entity,', runtime)
            self.assertIn('triggerBedrockEvent(String eventName, Entity other)', entity)
            self.assertIn('BedrockEntityEventRuntime.execute(this, other, action)', entity)

    def test_target_distance_game_tests_cover_comparisons_and_missing_target(self):
        test_path = Path("src/main/java/dev/theosis/corecraft/entity/BedrockBiomeTagGameTests.java")
        for loader in LOADERS:
            source = (ROOT / loader / test_path).read_text(encoding="utf-8")
            self.assertIn("bedrockTargetDistanceFilterChecksComparisonAndMissingTarget", source)
            self.assertIn("target_distance less-than-or-equal", source)
            self.assertIn("target_distance greater-than", source)
            self.assertIn("an entity without a current target", source)
            self.assertIn("unsupported target_distance operators", source)

    def test_target_distance_filter_uses_current_mob_target_and_fails_closed_without_one(self):
        runtime_path = Path("src/main/java/dev/theosis/corecraft/entity/BedrockEntityEventRuntime.java")
        for loader in LOADERS:
            source = (ROOT / loader / runtime_path).read_text(encoding="utf-8")
            self.assertIn('if ("target_distance".equals(test))', source)
            self.assertIn('var target = subjectMob.getTarget();', source)
            self.assertIn('subjectMob.distanceTo(target)', source)
            self.assertIn('evaluateTargetDistance(actualDistance, filter.get("value"), operator)', source)
            self.assertIn('if (actualDistance == null) return new FilterResult(true, false);', source)

    def test_attribute_adapters_recompute_after_group_changes_and_nbt_load(self):
        source = self.sources[0]
        self.assertIn("BedrockEntityTimerRuntime.onGroupAdded(this, key);", source)
        self.assertIn("BedrockEntityTimerRuntime.onGroupRemoved(this, key);", source)
        self.assertIn("refreshBedrockComponentAttributes();", source)
        self.assertIn("BedrockEntityTimerRuntime.restoreActiveTimers(this);", source)
        self.assertEqual(self.sources[0], self.sources[1])

    def test_is_variant_reads_active_component_group_values(self):
        registry_path = Path("src/main/java/dev/theosis/corecraft/entity/BedrockEntityEventRegistry.java")
        entity_path = Path("src/main/java/dev/theosis/corecraft/entity/CoreCraftEntity.java")
        runtime_path = Path("src/main/java/dev/theosis/corecraft/entity/BedrockEntityEventRuntime.java")
        for loader in LOADERS:
            registry = (ROOT / loader / registry_path).read_text(encoding="utf-8")
            entity = (ROOT / loader / entity_path).read_text(encoding="utf-8")
            runtime = (ROOT / loader / runtime_path).read_text(encoding="utf-8")
            self.assertIn('getBedrockVariant()', entity)
            self.assertIn('getBedrockIntegerComponent("minecraft:variant")', entity)
            self.assertIn('get(componentId)', entity)
            self.assertIn('if ("is_variant".equals(test))', runtime)
            self.assertIn('evaluateIsVariant(subjectVariant.getBedrockVariant(), filter.get("value"), operator)', runtime)


    def test_event_runtime_is_identical_across_loaders(self):
        runtime_path = Path("src/main/java/dev/theosis/corecraft/entity/BedrockEntityEventRuntime.java")
        runtimes = [
            (ROOT / loader / runtime_path).read_text(encoding="utf-8")
            for loader in LOADERS
        ]
        self.assertEqual(runtimes[0], runtimes[1])

    def test_event_runtime_executes_only_explicitly_supported_actions(self):
        runtime_path = Path("src/main/java/dev/theosis/corecraft/entity/BedrockEntityEventRuntime.java")
        source = (ROOT / LOADERS[0] / runtime_path).read_text(encoding="utf-8")
        for token in (
            'case "sequence"',
            'case "add"',
            'case "remove"',
            'case "set_property"',
            'default -> counter.unsupported++',
            "BigDecimal number = primitive.getAsBigDecimal()",
            "StringTag.valueOf(primitive.getAsString())",
            "ByteTag.valueOf(primitive.getAsBoolean())",
        ):
            self.assertIn(token, source)
        self.assertIn('case "randomize" -> executeRandomize(entity, object, counter, triggerDepth, other)', source)
        self.assertIn('case "conditional" -> executeConditional(', source)
        self.assertIn('case "literal" -> counter.unsupported++', source)
        self.assertIn('case "queue_command" -> applyQueuedCommands(entity, payload, counter)', source)
        self.assertIn('applyQueuedCommand(entity, command.getAsString(), counter)', source)
        self.assertIn('applyPlaySoundCommand(entity.getBedrockEntity(), command)', source)
        self.assertIn('private static boolean applyPlaySoundCommand(Entity entity, String command)', source)
        self.assertIn('resolveBedrockSoundId(parts[1])', source)
        self.assertIn('SoundSource.NEUTRAL', source)
        self.assertIn('parseBedrockPlaySoundPosition(parts, 3, originX, originY, originZ)', source)
        self.assertIn('"~~~".equals(parts[3])', source)
        self.assertIn('isSupportedBedrockPlaySoundSelector(selector)', source)
        self.assertIn('isBedrockPlaySoundRecipient(selector, player.level() == serverLevel', source)
        self.assertIn('if ("int_property".equals(test))', source)
        self.assertIn("property instanceof IntTag", source)
        self.assertIn('if ("enum_property".equals(test))', source)
        self.assertIn('if ("bool_property".equals(test))', source)
        self.assertIn('if ("is_difficulty".equals(test))', source)
        self.assertIn('if ("has_biome_tag".equals(test))', source)
        self.assertIn('evaluateHasBiomeTag(filterSubject, filter.get("value"), operator)', source)
        self.assertIn('TagKey.create(Registries.BIOME, tagId)', source)
        self.assertIn('actualBiome.is(biomeTag)', source)
        self.assertIn('if ("has_equipment".equals(test))', source)
        self.assertIn('evaluateHasEquipment(subjectLiving, domain, filter.get("value"), operator)', source)
        self.assertIn('"cc".equals(itemId.getNamespace())', source)
        self.assertIn('ResourceLocation.tryParse("corecraft:" + itemId.getPath())', source)
        self.assertIn('hasEquipmentInSlots(entity, expectedItem,', source)
        self.assertIn('private static boolean hasEquipmentInSlots(LivingEntity entity, Item expectedItem,', source)
        self.assertIn('case "main_hand" -> equipped = hasEquipmentInSlots(entity, expectedItem, EquipmentSlot.MAINHAND)', source)
        self.assertIn('case "hand" -> equipped = hasEquipmentInSlots(entity, expectedItem,', source)
        self.assertIn("evaluateFilterGroup", source)
        self.assertIn('!"other".equals(subjectName)', source)
        self.assertIn('!"self".equals(subjectName)', source)
        self.assertIn('if ("has_component_group".equals(test))', source)
        self.assertIn('if ("is_variant".equals(test))', source)
        self.assertIn('evaluateIsVariant(subjectVariant.getBedrockVariant(), filter.get("value"), operator)', source)
        self.assertIn('if ("has_component".equals(test))', source)
        self.assertIn('evaluateHasComponent(subjectCore.getBedrockComponentIds(), filter.get("value"), operator)', source)
        self.assertIn('evaluateHasComponentGroup(subjectCore.getBedrockComponentGroups(), filter.get("value"), operator)', source)
        self.assertIn('activeGroups.contains(expectedValue.getAsString())', source)
        self.assertIn('case "!="', source)


    def test_bedrock_has_component_game_tests_cover_membership_and_fail_closed_cases(self):
        test_path = Path("src/main/java/dev/theosis/corecraft/entity/BedrockBiomeTagGameTests.java")
        for loader in LOADERS:
            source = (ROOT / loader / test_path).read_text(encoding="utf-8")
            self.assertIn("bedrockHasComponentFilterChecksComponentMembership", source)
            self.assertIn("root Bedrock component", source)
            self.assertIn("active group", source)
            self.assertIn("absent Bedrock component", source)
            self.assertIn("malformed component values", source)

    def test_bedrock_biome_tag_game_tests_cover_membership_and_fail_closed_cases(self):
        test_path = Path("src/main/java/dev/theosis/corecraft/entity/BedrockBiomeTagGameTests.java")
        for loader in LOADERS:
            source = (ROOT / loader / test_path).read_text(encoding="utf-8")
            self.assertIn("evaluateHasBiomeTag", source)
            self.assertIn("Biomes.DESERT", source)
            self.assertIn("ocean", source)
            self.assertIn("unknown_tag", source)
            self.assertIn('helper.succeed();', source)

    def test_bedrock_biome_tag_resources_are_present_and_loader_identical(self):
        tags = (
            "cold", "desert", "jungle", "savanna", "frozen", "swamp",
            "mangrove_swamp", "taiga", "mesa", "ocean", "extreme_hills",
        )
        resource_root = Path("src/main/resources/data/corecraft/tags/worldgen/biome/bedrock_biome_tags")
        for tag in tags:
            payloads = [
                json.loads((ROOT / loader / resource_root / f"{tag}.json").read_text(encoding="utf-8"))
                for loader in LOADERS
            ]
            self.assertEqual(payloads[0], payloads[1], f"{tag} biome tag must match across loaders")
            self.assertFalse(payloads[0]["replace"], f"{tag} tag must remain extendable by datapacks")
            self.assertTrue(payloads[0]["values"], f"{tag} tag must map at least one Java biome")

    def test_event_registry_is_identical_and_reads_generated_resource(self):
        registry_path = Path("src/main/java/dev/theosis/corecraft/entity/BedrockEntityEventRegistry.java")
        registries = [
            (ROOT / loader / registry_path).read_text(encoding='utf-8')
            for loader in LOADERS
        ]
        self.assertEqual(registries[0], registries[1])
        self.assertIn("/data/corecraft/bedrock_entity_event_plans.json", registries[0])
        self.assertIn("getEventAction(String javaEntityId, String eventName)", registries[0])
        self.assertIn("getComponentGroup(String javaEntityId, String groupName)", registries[0])
        self.assertIn("getPropertyDefinitions(String javaEntityId)", registries[0])
        self.assertIn("getRootComponentKeys(String javaEntityId)", registries[0])

    def test_entity_exposes_named_server_side_event_dispatch(self):
        source = self.sources[0]
        self.assertIn("triggerBedrockEvent(String eventName)", source)
        self.assertIn("BedrockEntityEventRegistry.getEventAction(javaEntityId, eventName)", source)
        self.assertIn("BuiltInRegistries.ENTITY_TYPE.getKey(this.getType())", source)
        self.assertIn('public final Set<String> getBedrockComponentIds()', source)
        self.assertIn('BedrockEntityEventRegistry.getRootComponentKeys(javaEntityId)', source)
        self.assertIn('componentIds.addAll(group.getAsJsonObject().keySet())', source)

    def test_both_gradle_builds_generate_and_package_event_plan_resource(self):
        for loader in LOADERS:
            gradle = (ROOT / loader / "build.gradle").read_text(encoding="utf-8")
            self.assertIn("generateBedrockEventPlans", gradle)
            self.assertIn("generate_bedrock_event_plans.py", gradle)

    def test_has_equipment_domains_and_other_subject_biome_filters(self):
        runtime_path = Path("src/main/java/dev/theosis/corecraft/entity/BedrockEntityEventRuntime.java")
        test_path = Path("src/main/java/dev/theosis/corecraft/entity/BedrockBiomeTagGameTests.java")
        runtimes = []
        for loader in LOADERS:
            runtime = (ROOT / loader / runtime_path).read_text(encoding="utf-8")
            tests = (ROOT / loader / test_path).read_text(encoding="utf-8")
            runtimes.append(runtime)
            self.assertIn('String domain = "any";', runtime)
            self.assertIn('if (domainValue == null) return new FilterResult(false, false);', runtime)
            for domain in ("any", "armor", "feet", "hand", "head", "leg", "main_hand", "torso"):
                self.assertIn(f'case "{domain}"', runtime)
            self.assertIn('evaluateHasEquipment(subjectLiving, domain, filter.get("value"), operator)', runtime)
            self.assertIn('evaluateHasBiomeTag(filterSubject, filter.get("value"), operator)', runtime)
            self.assertIn("bedrockOtherSubjectEquipmentAndBiomeFiltersUseOtherEntity", tests)
            self.assertIn("omitted has_equipment domain defaults to any", tests)
            self.assertIn("has_biome_tag subject other resolves the supplied entity's actual biome", tests)
        self.assertEqual(runtimes[0], runtimes[1])


    def test_target_subject_resolves_the_current_mob_target(self):
        runtime_path = Path("src/main/java/dev/theosis/corecraft/entity/BedrockEntityEventRuntime.java")
        test_path = Path("src/main/java/dev/theosis/corecraft/entity/BedrockBiomeTagGameTests.java")
        runtimes = []
        for loader in LOADERS:
            runtime = (ROOT / loader / runtime_path).read_text(encoding="utf-8")
            tests = (ROOT / loader / test_path).read_text(encoding="utf-8")
            runtimes.append(runtime)
            self.assertIn("static FilterResult evaluateFilterLeaf(Entity entity, Entity other, JsonObject filter)", runtime)
            self.assertIn('"target" -> entity instanceof Mob mob ? mob.getTarget() : null', runtime)
            self.assertIn('bedrockTargetSubjectResolvesCurrentMobTargetAndFailsClosed', tests)
            self.assertIn("has_equipment subject target reads the caller Mob's current target", tests)
            self.assertIn("has_biome_tag subject target reads the target entity's current biome", tests)
        self.assertEqual(runtimes[0], runtimes[1])

    def test_trigger_dispatch_supports_only_corecraft_self_other_and_target_recipients(self):
        runtime_path = Path("src/main/java/dev/theosis/corecraft/entity/BedrockEntityEventRuntime.java")
        test_path = Path("src/main/java/dev/theosis/corecraft/entity/BedrockBiomeTagGameTests.java")
        runtimes = []
        for loader in LOADERS:
            runtime = (ROOT / loader / runtime_path).read_text(encoding="utf-8")
            tests = (ROOT / loader / test_path).read_text(encoding="utf-8")
            runtimes.append(runtime)
            self.assertIn('String targetName = "self";', runtime)
            self.assertIn('case "self" -> entity', runtime)
            self.assertIn('case "other" -> other instanceof BedrockEntityEventSubject otherSubject ? otherSubject : null', runtime)
            self.assertIn('case "target" -> entity.getBedrockEntity() instanceof Mob mob && mob.getTarget() instanceof BedrockEntityEventSubject currentTarget', runtime)
            self.assertIn('executeNode(triggerEntity, nestedAction, counter, triggerDepth + 1, entity.getBedrockEntity())', runtime)
            self.assertIn('bedrockTriggerDispatchesToOtherAndCurrentTarget', tests)
            self.assertIn('bedrockTriggerRejectsUnmappedRecipientsAndKeepsStringSelfShorthand', tests)
            self.assertIn('trigger target other dispatches cc:block', tests)
            self.assertIn('trigger target target dispatches cc:block', tests)
        self.assertEqual(runtimes[0], runtimes[1])

    def test_bedrock_variant_game_tests_cover_root_and_active_group_overrides(self):
        test_path = Path("src/main/java/dev/theosis/corecraft/entity/BedrockBiomeTagGameTests.java")
        for loader in LOADERS:
            source = (ROOT / loader / test_path).read_text(encoding="utf-8")
            self.assertIn("bedrockVariantReadsRootThenActiveGroupOverrides", source)
            self.assertIn("root minecraft:variant is used", source)
            self.assertIn("active group minecraft:variant overrides the root variant", source)
            self.assertIn("malformed root variant values fail closed", source)

    def test_bedrock_variant_runtime_reads_root_component_and_preserves_null(self):
        entity_path = Path("src/main/java/dev/theosis/corecraft/entity/CoreCraftEntity.java")
        for loader in LOADERS:
            source = (ROOT / loader / entity_path).read_text(encoding="utf-8")
            self.assertIn('getRootComponent(entityId, componentId)', source)
            self.assertIn('resolveBedrockIntegerComponent(rootVariant, activeGroupComponents, "minecraft:variant")', source)
            self.assertIn('return resolveBedrockVariant(null, activeGroupComponents);', source)
            self.assertIn('Integer value = readBedrockVariant(rootComponent);', source)
            self.assertIn('if (rootComponent == null) value = Integer.valueOf(0);', source)
            self.assertIn('if (value == null) return null;', source)


    def test_variant_subject_contract_covers_advanced_villagers_and_persists_groups(self):
        interface_path = Path("src/main/java/dev/theosis/corecraft/entity/BedrockVariantSubject.java")
        core_path = Path("src/main/java/dev/theosis/corecraft/entity/CoreCraftEntity.java")
        villager_path = Path("src/main/java/dev/theosis/corecraft/entity/AdvancedVillager.java")
        runtime_path = Path("src/main/java/dev/theosis/corecraft/entity/BedrockEntityEventRuntime.java")
        for loader in LOADERS:
            interface = (ROOT / loader / interface_path).read_text(encoding="utf-8")
            core = (ROOT / loader / core_path).read_text(encoding="utf-8")
            villager = (ROOT / loader / villager_path).read_text(encoding="utf-8")
            runtime = (ROOT / loader / runtime_path).read_text(encoding="utf-8")
            self.assertIn("Integer getBedrockSkinId();", interface)
            self.assertIn("Integer getBedrockMarkVariant();", interface)
            self.assertIn("implements BedrockVariantSubject", core)
            self.assertIn("implements BedrockVariantSubject", villager)
            self.assertIn("getRootComponent(entityId, componentId)", villager)
            self.assertIn('getBedrockIntegerComponent("minecraft:skin_id")', villager)
            self.assertIn('getBedrockIntegerComponent("minecraft:mark_variant")', villager)
            self.assertIn("tag.put(BEDROCK_GROUPS_TAG, groups)", villager)
            self.assertIn("tag.getList(BEDROCK_GROUPS_TAG, Tag.TAG_STRING)", villager)
            self.assertIn("BedrockVariantSubject subjectVariant", runtime)
            self.assertIn("subjectVariant.getBedrockSkinId()", runtime)
            self.assertIn("subjectVariant.getBedrockMarkVariant()", runtime)
        self.assertEqual(
            (ROOT / LOADERS[0] / villager_path).read_text(encoding="utf-8"),
            (ROOT / LOADERS[1] / villager_path).read_text(encoding="utf-8"),
        )

    def test_skin_and_mark_variant_filters_resolve_source_components(self):
        runtime_path = Path("src/main/java/dev/theosis/corecraft/entity/BedrockEntityEventRuntime.java")
        entity_path = Path("src/main/java/dev/theosis/corecraft/entity/CoreCraftEntity.java")
        runtimes = []
        entities = []
        for loader in LOADERS:
            runtime = (ROOT / loader / runtime_path).read_text(encoding="utf-8")
            entity = (ROOT / loader / entity_path).read_text(encoding="utf-8")
            runtimes.append(runtime)
            entities.append(entity)
            self.assertIn('"is_skin_id".equals(test)', runtime)
            self.assertIn('"is_mark_variant".equals(test)', runtime)
            self.assertIn("subjectVariant.getBedrockSkinId()", runtime)
            self.assertIn("subjectVariant.getBedrockMarkVariant()", runtime)
            self.assertIn("resolveBedrockIntegerComponent", entity)
            self.assertIn('"minecraft:skin_id"', entity)
            self.assertIn('"minecraft:mark_variant"', entity)
        self.assertEqual(runtimes[0], runtimes[1])
        self.assertEqual(entities[0], entities[1])

    def test_has_target_filter_uses_live_mob_target_and_fails_closed(self):
        runtime_path = Path("src/main/java/dev/theosis/corecraft/entity/BedrockEntityEventRuntime.java")
        test_path = Path("src/main/java/dev/theosis/corecraft/entity/BedrockBiomeTagGameTests.java")
        runtimes = []
        for loader in LOADERS:
            runtime = (ROOT / loader / runtime_path).read_text(encoding="utf-8")
            tests = (ROOT / loader / test_path).read_text(encoding="utf-8")
            runtimes.append(runtime)
            self.assertIn('if ("has_target".equals(test))', runtime)
            self.assertIn("subjectMob.getTarget() != null", runtime)
            self.assertIn("predicate defaults to true when value is omitted", runtime)
            self.assertIn("bedrockHasTargetFiltersResolveSelfAndOtherMobs", tests)
            self.assertIn("has_target fails closed for subjects that are not Mobs", tests)
        self.assertEqual(runtimes[0], runtimes[1])


    def test_fluid_state_filters_cover_water_lava_and_other_subjects(self):
        test_path = Path("src/main/java/dev/theosis/corecraft/entity/BedrockBiomeTagGameTests.java")
        runtime_path = Path("src/main/java/dev/theosis/corecraft/entity/BedrockEntityEventRuntime.java")
        for loader in LOADERS:
            runtime = (ROOT / loader / runtime_path).read_text(encoding="utf-8")
            tests = (ROOT / loader / test_path).read_text(encoding="utf-8")
            self.assertIn('"in_lava"', runtime)
            self.assertIn('"in_water"', runtime)
            self.assertIn("subject.isInLava()", runtime)
            self.assertIn("subject.isInWater()", runtime)
            self.assertIn("bedrockFluidStateFiltersEvaluateWaterAndLava", tests)
            self.assertIn("in_lava defaults to true when its value is omitted", tests)
            self.assertIn("in_water evaluates the supplied other entity", tests)



    def test_is_owner_filter_uses_calling_entity_owner_uuid_and_persists_uuid(self):
        runtime_path = Path("src/main/java/dev/theosis/corecraft/entity/BedrockEntityEventRuntime.java")
        core_path = Path("src/main/java/dev/theosis/corecraft/entity/CoreCraftEntity.java")
        spirit_path = Path("src/main/java/dev/theosis/corecraft/entity/SpiritMob.java")
        test_path = Path("src/main/java/dev/theosis/corecraft/entity/BedrockBiomeTagGameTests.java")
        for loader in LOADERS:
            runtime = (ROOT / loader / runtime_path).read_text(encoding="utf-8")
            core = (ROOT / loader / core_path).read_text(encoding="utf-8")
            spirit = (ROOT / loader / spirit_path).read_text(encoding="utf-8")
            tests = (ROOT / loader / test_path).read_text(encoding="utf-8")
            self.assertIn('if ("is_owner".equals(test))', runtime)
            self.assertIn("entity instanceof OwnableEntity ownable", runtime)
            self.assertIn("ownable.getOwnerUUID()", runtime)
            self.assertIn("ownerUUID.equals(filterSubject.getUUID())", runtime)
            self.assertIn("predicate defaults to true when value is omitted", runtime)
            self.assertIn("implements BedrockVariantSubject, BedrockFamilySubject, BedrockEntityEventSubject, OwnableEntity", core)
            self.assertIn("implements OwnableEntity", spirit)
            self.assertIn("getOwnerUUID()", core)
            self.assertIn("getOwnerUUID()", spirit)
            self.assertIn('tag.putUUID(BEDROCK_OWNER_TAG, this.bedrockOwnerUUID)', core)
            self.assertIn('tag.putUUID(BEDROCK_OWNER_TAG, this.bedrockOwnerUUID)', spirit)
            self.assertIn('tag.hasUUID(BEDROCK_OWNER_TAG)', core)
            self.assertIn('tag.hasUUID(BEDROCK_OWNER_TAG)', spirit)
            self.assertIn("bedrockIsOwnerMatchesTheCallingEntityOwner", tests)
            self.assertIn("is_owner matches the owner UUID of the calling entity", tests)
            self.assertNotIn("makeMockServerPlayerInLevel", tests)
        self.assertEqual(
            (ROOT / LOADERS[0] / runtime_path).read_text(encoding="utf-8"),
            (ROOT / LOADERS[1] / runtime_path).read_text(encoding="utf-8"),
        )
        self.assertEqual(
            (ROOT / LOADERS[0] / core_path).read_text(encoding="utf-8"),
            (ROOT / LOADERS[1] / core_path).read_text(encoding="utf-8"),
        )
        self.assertEqual(
            (ROOT / LOADERS[0] / spirit_path).read_text(encoding="utf-8"),
            (ROOT / LOADERS[1] / spirit_path).read_text(encoding="utf-8"),
        )


    def test_bedrock_tameable_runtime_reads_source_items_probability_and_event(self):
        entity_path = Path("src/main/java/dev/theosis/corecraft/entity/CoreCraftEntity.java")
        test_path = Path("src/main/java/dev/theosis/corecraft/entity/BedrockBiomeTagGameTests.java")
        entities = []
        for loader in LOADERS:
            entity = (ROOT / loader / entity_path).read_text(encoding="utf-8")
            tests = (ROOT / loader / test_path).read_text(encoding="utf-8")
            entities.append(entity)
            self.assertIn("getRootComponent(", entity)
            self.assertIn('"minecraft:tameable"', entity)
            self.assertIn('if (!identifier.contains(":"))', entity)
            self.assertIn("roll < tameable.probability()", entity)
            self.assertIn("triggerBedrockEvent(tameable.eventName(), other)", entity)
            self.assertIn("setBedrockOwnerUUID(ownerUuid)", entity)
            self.assertIn("bedrockTameableUsesSourceItemsProbabilityAndEvent", tests)
            self.assertIn("source cc:tamed event", tests)
            self.assertIn("tame owner and component groups survive NBT save and restore", tests)
        self.assertEqual(entities[0], entities[1])


    def test_is_snow_covered_filter_uses_biome_snow_placement(self):
        runtime_path = Path("src/main/java/dev/theosis/corecraft/entity/BedrockEntityEventRuntime.java")
        test_path = Path("src/main/java/dev/theosis/corecraft/entity/BedrockBiomeTagGameTests.java")
        runtimes = []
        for loader in LOADERS:
            runtime = (ROOT / loader / runtime_path).read_text(encoding="utf-8")
            tests = (ROOT / loader / test_path).read_text(encoding="utf-8")
            runtimes.append(runtime)
            self.assertIn('if ("is_snow_covered".equals(test))', runtime)
            self.assertIn("shouldSnow(filterSubject.level(), position)", runtime)
            self.assertIn("is_snow_covered matches the biome's snow-placement condition", tests)
            self.assertIn("is_snow_covered defaults to true when value is omitted", tests)
        self.assertEqual(runtimes[0], runtimes[1])

    def test_is_tamed_filter_supports_ownable_corecraft_entities(self):
        runtime_path = Path("src/main/java/dev/theosis/corecraft/entity/BedrockEntityEventRuntime.java")
        test_path = Path("src/main/java/dev/theosis/corecraft/entity/BedrockBiomeTagGameTests.java")
        runtimes = []
        for loader in LOADERS:
            runtime = (ROOT / loader / runtime_path).read_text(encoding="utf-8")
            tests = (ROOT / loader / test_path).read_text(encoding="utf-8")
            runtimes.append(runtime)
            self.assertIn('case "is_tamed" -> subject instanceof TamableAnimal animal', runtime)
            self.assertIn("subject instanceof OwnableEntity ownable ? ownable.getOwnerUUID() != null", runtime)
            self.assertIn("bedrockIsTamedReadsCoreCraftOwnerUuid", tests)
            self.assertIn("is_tamed recognizes a persisted CoreCraft owner UUID", tests)
            self.assertIn("is_tamed preserves vanilla TamableAnimal behavior", tests)
            self.assertIn("vanilla wolf restores its tame flag and owner UUID from saved data", tests)
            self.assertNotIn("makeMockServerPlayerInLevel", tests)
        self.assertEqual(runtimes[0], runtimes[1])

    def test_has_trade_supply_filter_reads_live_merchant_offers(self):
        runtime_path = Path("src/main/java/dev/theosis/corecraft/entity/BedrockEntityEventRuntime.java")
        test_path = Path("src/main/java/dev/theosis/corecraft/entity/BedrockBiomeTagGameTests.java")
        runtimes = []
        for loader in LOADERS:
            runtime = (ROOT / loader / runtime_path).read_text(encoding="utf-8")
            tests = (ROOT / loader / test_path).read_text(encoding="utf-8")
            runtimes.append(runtime)
            self.assertIn('if ("has_trade_supply".equals(test))', runtime)
            self.assertIn("filterSubject instanceof Merchant merchant", runtime)
            self.assertIn("offer -> !offer.isOutOfStock()", runtime)
            self.assertIn("bedrockHasTradeSupplyReadsMerchantOfferAvailability", tests)
            self.assertIn("has_trade_supply becomes false when all merchant offers are out of stock", tests)
            self.assertIn("has_trade_supply evaluates the supplied other merchant", tests)
        self.assertEqual(runtimes[0], runtimes[1])

    def test_has_tag_filter_reads_entity_scoreboard_tags(self):
        runtime_path = Path("src/main/java/dev/theosis/corecraft/entity/BedrockEntityEventRuntime.java")
        test_path = Path("src/main/java/dev/theosis/corecraft/entity/BedrockBiomeTagGameTests.java")
        runtimes = []
        for loader in LOADERS:
            runtime = (ROOT / loader / runtime_path).read_text(encoding="utf-8")
            tests = (ROOT / loader / test_path).read_text(encoding="utf-8")
            runtimes.append(runtime)
            self.assertIn('"has_tag".equals(test)', runtime)
            self.assertIn("evaluateHasComponentGroup(filterSubject.getTags(), filter.get(\"value\"), operator)", runtime)
            self.assertIn("has_tag equality detects a tag written to the entity scoreboard tags", tests)
            self.assertIn("has_tag reads tags from an explicitly supplied other subject", tests)
        self.assertEqual(runtimes[0], runtimes[1])

    def test_on_ground_filter_uses_entity_ground_state(self):
        runtime_path = Path("src/main/java/dev/theosis/corecraft/entity/BedrockEntityEventRuntime.java")
        test_path = Path("src/main/java/dev/theosis/corecraft/entity/BedrockBiomeTagGameTests.java")
        runtimes = []
        for loader in LOADERS:
            runtime = (ROOT / loader / runtime_path).read_text(encoding="utf-8")
            tests = (ROOT / loader / test_path).read_text(encoding="utf-8")
            runtimes.append(runtime)
            self.assertIn('"on_ground"', runtime)
            self.assertIn('case "on_ground", "is_on_ground" -> subject.onGround();', runtime)
            self.assertIn("bedrockOnGroundFilterTracksSelfAndOtherEntities", tests)
            self.assertIn("on_ground evaluates the supplied other entity", tests)
            self.assertIn("on_ground false matches an airborne entity", tests)
        self.assertEqual(runtimes[0], runtimes[1])

    def test_is_underwater_filter_uses_full_submersion_state(self):
        runtime_path = Path("src/main/java/dev/theosis/corecraft/entity/BedrockEntityEventRuntime.java")
        test_path = Path("src/main/java/dev/theosis/corecraft/entity/BedrockBiomeTagGameTests.java")
        runtimes = []
        for loader in LOADERS:
            runtime = (ROOT / loader / runtime_path).read_text(encoding="utf-8")
            tests = (ROOT / loader / test_path).read_text(encoding="utf-8")
            runtimes.append(runtime)
            self.assertIn('"is_underwater"', runtime)
            self.assertIn('case "is_underwater" -> subject.isUnderWater();', runtime)
            self.assertIn("is_underwater detects an entity whose eyes are submerged", tests)
            self.assertIn("is_underwater distinguishes partial water contact from full submersion", tests)
        self.assertEqual(runtimes[0], runtimes[1])


    def test_pickup_items_uses_persistent_inventory_and_group_overrides(self):
        for loader in LOADERS:
            source = (ROOT / loader / ENTITY_PATH).read_text(encoding="utf-8")
            tests = (ROOT / loader / "src/main/java/dev/theosis/corecraft/entity/CoreCraftEntityAiGameTests.java").read_text(encoding="utf-8")
            self.assertIn("implements BedrockVariantSubject, BedrockFamilySubject, BedrockEntityEventSubject, OwnableEntity, InventoryCarrier", source)
            self.assertIn("BedrockInventoryPersistence.write(this, tag)", source)
            self.assertIn("BedrockInventoryPersistence.read(this, tag)", source)
            self.assertIn("additional_slots_per_strength", source)
            self.assertIn('"container".equals(containerType.getAsString())', source)
            self.assertIn("additionalSlots != 0.0D", source)
            self.assertIn("new BedrockPickupItemsGoal(this, options)", source)
            self.assertIn("this.canHoldItem(stack)", source)
            self.assertIn("public boolean canHoldItem(ItemStack stack)", source)
            self.assertIn('options.get("can_pickup_any_item")', source)
            self.assertIn("super.canHoldItem(stack)", source)
            self.assertIn("this.getEquipmentSlotForItem(offered)", source)
            self.assertIn("this.canReplaceCurrentItem(offered, current)", source)
            self.assertIn("this.setItemSlot(slot, offered.copy())", source)
            self.assertIn("this.onItemPickup(itemEntity)", source)
            self.assertIn("source.shrink(pickedUp)", source)
            self.assertNotIn("this.setCanPickUpLoot(true)", source)
            self.assertIn("getEffectiveBedrockShareables()", source)
            self.assertIn("getBedrockInventoryPickupLimit(stack)", source)
            self.assertIn("stored_in_inventory", source)
            self.assertIn("this.getEquipmentSlotForItem(offered)", source)
            self.assertIn("this.canReplaceCurrentItem(offered, current)", source)
            self.assertIn("this.setItemSlot(slot, offered.copy())", source)
            self.assertIn("pickupComponentGroupActivatesEquipmentCollection", tests)
            self.assertIn("corecraft:quest_master_adventure", tests)
            self.assertIn("corecraft:seagull", tests)
            self.assertIn("sourcePickupItemsRejectsItemsOutsideShareablesAndPersistsInventory", tests)
            persistence_path = ROOT / loader / "src/main/java/dev/theosis/corecraft/entity/BedrockInventoryPersistence.java"
            persistence = persistence_path.read_text(encoding="utf-8")
            if loader == "forge-1.20.1":
                self.assertIn("entity.writeInventoryToTag(tag)", persistence)
                self.assertIn("entity.readInventoryFromTag(tag)", persistence)
            else:
                self.assertIn("entity.writeInventoryToTag(tag, entity.registryAccess())", persistence)
                self.assertIn("entity.readInventoryFromTag(tag, entity.registryAccess())", persistence)


if __name__ == "__main__":
    unittest.main()
