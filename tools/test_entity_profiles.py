#!/usr/bin/env python3
"""Consistency checks for source-derived Core Craft entity runtime profiles."""
from __future__ import annotations

import json
import re
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
LOADERS = ("forge-1.20.1", "neoforge-1.21.1")
PROFILE_PATH = Path("src/main/resources/data/corecraft/entity_profiles.json")
ENTITY_REGISTRY_PATH = Path("src/main/java/dev/theosis/corecraft/registry/EntityRegistry.java")
ATTRIBUTES_PATH = Path("src/main/java/dev/theosis/corecraft/entity/ModEntityAttributes.java")
PROFILE_CLASS_PATH = Path("src/main/java/dev/theosis/corecraft/entity/CoreCraftEntityProfiles.java")


class EntityProfileTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.profile_files = [ROOT / loader / PROFILE_PATH for loader in LOADERS]
        cls.profile_data = [json.loads(path.read_text(encoding="utf-8")) for path in cls.profile_files]

    def test_loader_profile_resources_are_identical(self):
        self.assertEqual(
            self.profile_files[0].read_bytes(),
            self.profile_files[1].read_bytes(),
            "Forge and NeoForge must ship the same source profile manifest",
        )

    def test_source_manifest_has_expected_shape_and_values(self):
        data = self.profile_data[0]
        self.assertEqual(data["schema_version"], 1)
        self.assertEqual(data["source"], "Core Craft v1.2.10 Behavior Pack / Resource Pack")
        self.assertEqual(len(data["profiles"]), 279)
        self.assertEqual(data["role_names"], [
            "NPC", "CREATURE", "HOSTILE", "PROJECTILE", "VILLAGER", "ANIMAL", "UTILITY", "VEHICLE", "UNRESOLVED"
        ])
        self.assertEqual(data["category_names"], ["CREATURE", "MONSTER", "MISC"])

        for entity_id, values in data["profiles"].items():
            with self.subTest(entity=entity_id):
                self.assertEqual(len(values), 6)
                role_index, category_index, width, height, health, damage = values
                self.assertGreaterEqual(role_index, 0)
                self.assertLess(role_index, len(data["role_names"]))
                self.assertGreaterEqual(category_index, 0)
                self.assertLess(category_index, len(data["category_names"]))
                self.assertTrue(0.0 < width <= 16.0)
                self.assertTrue(0.0 < height <= 32.0)
                self.assertTrue(health > 0.0)
                self.assertTrue(0.0 <= damage <= 2048.0)

        for spirit_id in ("end_spirit", "fire_spirit", "ice_spirit", "lightning_spirit", "poison_spirit", "soul_spirit"):
            self.assertEqual(data["profiles"][spirit_id], [1, 0, 0.35, 0.6, 15.0, 0.0])
        self.assertEqual(data["profiles"]["arctic_iron_golem"], [1, 0, 1.4, 2.9, 100.0, 14.0])
        self.assertEqual(data["profiles"]["cactus_boat"], [7, 2, 1.4, 0.455, 1.0, 0.0])
        self.assertEqual(data["profiles"]["snowball"], [3, 2, 0.25, 0.25, 1.0, 0.0])
        self.assertEqual(data["profiles"]["target_marker"][4], 9999.0)
        self.assertIn("fishing_1_5_quest_npc", data["profiles"])
        self.assertEqual(set(data["legacy_fallbacks"]), {"place_particles", "tumbleweed"})
        for fallback in data["legacy_fallbacks"].values():
            self.assertEqual(fallback, [8, 2, 0.6, 1.95, 20.0, 1.0])

    def test_ender_bat_projectile_uses_entity_only_collision(self):
        for loader in LOADERS:
            path = ROOT / loader / "src/main/java/dev/theosis/corecraft/entity/EnderBatProjectile.java"
            source = path.read_text(encoding="utf-8")
            self.assertIn("this.baseTick();", source, f"{loader}: projectile must tick entity state without vanilla block raycast")
            self.assertIn(
                "ProjectileUtil.getEntityHitResult(",
                source,
                f"{loader}: projectile must perform swept entity-only collision",
            )
            self.assertIn(
                "this.getBoundingBox().expandTowards(velocity).inflate(1.0D)",
                source,
                f"{loader}: entity-only hit scan must cover the swept projectile path",
            )
            self.assertNotIn(
                "super.tick();",
                source,
                f"{loader}: vanilla ThrowableProjectile tick would reintroduce block collision",
            )
            self.assertIn("EnderBatRules.PROJECTILE_GRAVITY", source)
            self.assertIn(
                "public boolean hurt(DamageSource source, float amount)",
                source,
                f"{loader}: Bedrock's all-cause damage sensor must be preserved",
            )
            self.assertIn(
                "public boolean isPushable()",
                source,
                f"{loader}: Bedrock's pushable component must be preserved",
            )
            self.assertIn("return false;", source)
            self.assertIn("return true;", source)


    def test_every_generic_registration_has_a_source_profile(self):
        profiles = {**self.profile_data[0]["profiles"], **self.profile_data[0]["legacy_fallbacks"]}
        pattern = re.compile(r'CoreCraftEntity::new, CoreCraftEntityProfiles\.mobCategory\("([a-z0-9_]+)"\)')
        for loader in LOADERS:
            loader_root = ROOT / loader
            path = loader_root / ENTITY_REGISTRY_PATH
            source = path.read_text(encoding="utf-8")
            expected_count = 236 - (8 if "CoreCraftBoat::new" in source else 0)
            ids = pattern.findall(source)
            self.assertEqual(len(ids), expected_count, f"{loader}: generic registration count")
            self.assertEqual(len(ids), len(set(ids)), f"{loader}: duplicate generic registration")
            self.assertEqual(set(ids) - set(profiles), set(), f"{loader}: missing profile entries")
            self.assertNotIn(
                'CoreCraftEntityProfiles.mobCategory("slingshot_projectile")',
                source,
                f"{loader}: slingshot projectile must not use the generic mob fallback",
            )
            self.assertIn(
                'register("slingshot_projectile"',
                source,
                f"{loader}: dedicated slingshot projectile registration is missing",
            )
            for javelin_id in ("thrown_copper_javelin", "thrown_diamond_javelin", "thrown_gold_javelin", "thrown_iron_javelin", "thrown_netherite_javelin", "thrown_poison_javelin", "thrown_stone_javelin", "thrown_wooden_javelin"):
                self.assertNotIn(
                    f'CoreCraftEntity::new, CoreCraftEntityProfiles.mobCategory("{javelin_id}")',
                    source,
                    f"{loader}: {javelin_id} must not use the generic entity fallback",
                )
                field_name = "THROWN_" + javelin_id.removeprefix("thrown_").upper()
                self.assertIn(
                    f'{field_name} = registerJavelin("{javelin_id}")',
                    source,
                    f"{loader}: {javelin_id} needs a dedicated projectile entity",
                )
            for rock_id in ("rock_projectile", "ice_rock_projectile", "mesa_rock_projectile"):
                self.assertNotIn(
                    f'CoreCraftEntity::new, CoreCraftEntityProfiles.mobCategory("{rock_id}")',
                    source,
                    f"{loader}: {rock_id} must not use the generic entity fallback",
                )
                self.assertIn(
                    f'{rock_id.upper()} = registerRock("{rock_id}")',
                    source,
                    f"{loader}: {rock_id} must use the dedicated rock projectile runtime",
                )
            for web_id in ("web_projectile", "fire_web_projectile", "ice_web_projectile"):
                self.assertNotIn(
                    f'CoreCraftEntity::new, CoreCraftEntityProfiles.mobCategory("{web_id}")',
                    source,
                    f"{loader}: {web_id} must not use the generic entity fallback",
                )
                self.assertIn(
                    f'{web_id.upper()} = registerWeb("{web_id}")',
                    source,
                    f"{loader}: {web_id} must use the shared dedicated web projectile runtime",
                )
            self.assertNotIn(
                'CoreCraftEntity::new, CoreCraftEntityProfiles.mobCategory("snowball")',
                source,
                f"{loader}: custom snowball must not use the generic entity fallback",
            )
            self.assertIn(
                'SNOWBALL = ENTITIES.register("snowball"',
                source,
                f"{loader}: custom snowball dedicated entity registration is missing",
            )
            self.assertIn(
                'EntityType.Builder.<CoreCraftSnowballProjectile>of(CoreCraftSnowballProjectile::new, MobCategory.MISC)',
                source,
                f"{loader}: custom snowball must use its dedicated projectile class",
            )
            self.assertNotIn(
                'CoreCraftEntity::new, CoreCraftEntityProfiles.mobCategory("thrown_banana")',
                source,
                f"{loader}: thrown banana must not use the generic entity fallback",
            )
            self.assertIn(
                'THROWN_BANANA = ENTITIES.register("thrown_banana"',
                source,
                f"{loader}: thrown banana dedicated entity registration is missing",
            )
            self.assertIn(
                'EntityType.Builder.<BananaProjectile>of(BananaProjectile::new, MobCategory.MISC)',
                source,
                f"{loader}: thrown banana must use the dedicated projectile class",
            )
            for dedicated_id, java_type, constructor in (
                ("ender_bat", "EnderBat", "EnderBat::new"),
                ("ender_bat_projectile", "EnderBatProjectile", "EnderBatProjectile::new"),
            ):
                self.assertNotIn(
                    f'CoreCraftEntity::new, CoreCraftEntityProfiles.mobCategory("{dedicated_id}")',
                    source,
                    f"{loader}: {dedicated_id} must not use the generic entity fallback",
                )
                self.assertIn(
                    f'ENTITIES.register("{dedicated_id}"',
                    source,
                    f"{loader}: {dedicated_id} dedicated entity registration is missing",
                )
                self.assertIn(
                    f'EntityType.Builder.<{java_type}>of({constructor}',
                    source,
                    f"{loader}: {dedicated_id} must use its dedicated runtime class",
                )
            for spirit_id in ("end_spirit", "fire_spirit", "ice_spirit", "lightning_spirit", "poison_spirit", "soul_spirit"):
                self.assertNotIn(
                    f'CoreCraftEntity::new, CoreCraftEntityProfiles.mobCategory("{spirit_id}")',
                    source,
                    f"{loader}: {spirit_id} must not use the generic mob fallback",
                )
                self.assertIn(
                    f'SpiritMob::new, CoreCraftEntityProfiles.mobCategory("{spirit_id}")',
                    source,
                    f"{loader}: {spirit_id} must use the shared dedicated spirit class",
                )
                self.assertIn(
                    f'ENTITIES.register("{spirit_id}"',
                    source,
                    f"{loader}: dedicated {spirit_id} registration is missing",
                )

            for fire_immune_id in ("fire_spirit", "lightning_spirit"):
                start = source.index(f'ENTITIES.register("{fire_immune_id}"')
                end = source.index(f'.build("{fire_immune_id}")', start)
                self.assertIn(
                    ".fireImmune()",
                    source[start:end],
                    f"{loader}: {fire_immune_id} must preserve the Bedrock fire_immune component",
                )

            self.assertNotIn(
                "CoreCraftEntity::new, MobCategory.CREATURE).sized(0.6F, 1.95F)",
                source,
                f"{loader}: stale uniform entity dimensions/category remain",
            )
            if "CoreCraftBoat::new" in source:
                boat_ids = (
                    "cactus_boat", "cactus_chest_boat", "end_spire_boat", "end_spire_chest_boat",
                    "palm_boat", "palm_chest_boat", "umbral_end_spire_boat", "umbral_end_spire_chest_boat",
                )
                for boat_id in boat_ids:
                    self.assertNotIn(
                        f'CoreCraftEntity::new, CoreCraftEntityProfiles.mobCategory("{boat_id}")',
                        source,
                        f"{loader}: {boat_id} must not use the generic entity fallback",
                    )
                self.assertIn("CoreCraftBoat::new", source)
                self.assertIn("CoreCraftChestBoat::new", source)
                boat_items = (loader_root / "src/main/java/dev/theosis/corecraft/item/CoreCraftBoatItem.java").read_text(encoding="utf-8")
                self.assertIn("level.addFreshEntity(boat)", boat_items)
                self.assertIn("boat.setVariant(Boat.Type.OAK)", boat_items)
                self.assertIn("level.noCollision(boat", boat_items)
                client_events = (loader_root / "src/main/java/dev/theosis/corecraft/client/ClientEvents.java").read_text(encoding="utf-8")
                self.assertIn("new BoatRenderer(ctx, chestBoat)", client_events)


    def test_javelin_items_use_throwable_projectile_adapter(self):
        for loader in LOADERS:
            root = ROOT / loader
            block_registry = (root / "src/main/java/dev/theosis/corecraft/registry/BlockRegistry.java").read_text(encoding="utf-8")
            item_class = (root / "src/main/java/dev/theosis/corecraft/item/JavelinWeaponItem.java").read_text(encoding="utf-8")
            entity_registry = (root / ENTITY_REGISTRY_PATH).read_text(encoding="utf-8")
            self.assertIn("new JavelinWeaponItem(itemProperties(entry), archetype, entry.attackDamage(), entry.id())", block_registry)
            self.assertIn("projectile.launchFrom(player)", item_class)
            self.assertIn("player.isShiftKeyDown()", item_class)
            self.assertIn("CoreCraftEntityProfiles.width", entity_registry)
            for item_id in ("copper_javelin", "diamond_javelin", "golden_javelin", "iron_javelin", "netherite_javelin", "poison_javelin", "stone_javelin", "wooden_javelin"):
                self.assertIn(f'case "{item_id}"', entity_registry)

    def test_banana_item_preserves_eating_and_adds_sneak_throw(self):
        for loader in LOADERS:
            root = ROOT / loader
            registry = (root / "src/main/java/dev/theosis/corecraft/registry/BlockRegistry.java").read_text(encoding="utf-8")
            item_class = (root / "src/main/java/dev/theosis/corecraft/item/ThrowableBananaItem.java").read_text(encoding="utf-8")
            entity_registry = (root / ENTITY_REGISTRY_PATH).read_text(encoding="utf-8")
            renderers = (root / "src/main/java/dev/theosis/corecraft/client/ClientEvents.java").read_text(encoding="utf-8")
            self.assertIn('new ThrowableBananaItem(itemProperties(entry))', registry)
            self.assertIn('if (!player.isShiftKeyDown())', item_class)
            self.assertIn('return super.use(level, player, hand);', item_class)
            self.assertIn('projectile.launchFrom(player)', item_class)
            self.assertIn('THROWN_BANANA = ENTITIES.register("thrown_banana"', entity_registry)
            self.assertIn('EntityRegistry.THROWN_BANANA.get()', item_class)
            self.assertIn('EntityRegistry.THROWN_BANANA.get(), ThrownItemRenderer::new', renderers)

    def test_rock_projectile_profiles_and_bedrock_renderers(self):
        for loader in LOADERS:
            root = ROOT / loader
            rules = (root / "src/main/java/dev/theosis/corecraft/systems/RockProjectileRules.java").read_text(encoding="utf-8")
            entity_class = (root / "src/main/java/dev/theosis/corecraft/entity/RockProjectile.java").read_text(encoding="utf-8")
            registry = (root / ENTITY_REGISTRY_PATH).read_text(encoding="utf-8")
            renderers = (root / "src/main/java/dev/theosis/corecraft/client/ClientEvents.java").read_text(encoding="utf-8")
            for value in ("GRAVITY = 0.03F", "LAUNCH_POWER = 1.5F", "OFFSET_Y = -0.1D", "COLLISION_WIDTH = 0.25F", "COLLISION_HEIGHT = 0.25F"):
                self.assertIn(value, rules)
            self.assertIn("living.hurt(source, this.profile.impactDamage())", entity_class)
            for rock_id in ("rock_projectile", "ice_rock_projectile", "mesa_rock_projectile"):
                self.assertIn(f'{rock_id.upper()} = registerRock("{rock_id}")', registry)
                self.assertIn('ENTITIES.register(entityId, () -> EntityType.Builder.<RockProjectile>of(', registry)
                self.assertIn(f'BedrockEntityAssets.contains("{rock_id}")', renderers)
                self.assertIn(f'new BedrockEntityRenderer<>(ctx, "{rock_id}")', renderers)
        self.assertIn('case "ice_rock_projectile" -> new Profile(12.0F', rules)

    def test_web_projectiles_source_profile_and_variant_renderers(self):
        for loader in LOADERS:
            root = ROOT / loader
            rules = (root / "src/main/java/dev/theosis/corecraft/systems/WebProjectileRules.java").read_text(encoding="utf-8")
            projectile = (root / "src/main/java/dev/theosis/corecraft/entity/WebProjectile.java").read_text(encoding="utf-8")
            registry = (root / ENTITY_REGISTRY_PATH).read_text(encoding="utf-8")
            renderers = (root / "src/main/java/dev/theosis/corecraft/client/ClientEvents.java").read_text(encoding="utf-8")
            for value in ("GRAVITY = 0.05F", "LAUNCH_POWER = 1.5F", "ANGLE_OFFSET = -20.0F", "SHAKE_TIME_SECONDS = 0.35D", "COLLISION_WIDTH = 0.25F"):
                self.assertIn(value, rules)
            self.assertIn("this.stuckInGround = true", projectile)
            self.assertIn("this.setNoGravity(true)", projectile)
            self.assertIn("this.discard()", projectile)
            for web_id in ("web_projectile", "fire_web_projectile", "ice_web_projectile"):
                self.assertIn(f'ENTITIES.register(entityId, () -> EntityType.Builder.<WebProjectile>of(', registry)
                self.assertIn(f'new BedrockEntityRenderer<>(ctx, "{web_id}")', renderers)
                self.assertIn(f'BedrockEntityAssets.contains("{web_id}")', renderers)

    def test_custom_snowball_source_projectile_and_renderer(self):
        for loader in LOADERS:
            root = ROOT / loader
            entity_registry = (root / ENTITY_REGISTRY_PATH).read_text(encoding="utf-8")
            client_events = (root / "src/main/java/dev/theosis/corecraft/client/ClientEvents.java").read_text(encoding="utf-8")
            self.assertIn('SNOWBALL = ENTITIES.register("snowball"', entity_registry)
            self.assertNotIn('CoreCraftEntity::new, CoreCraftEntityProfiles.mobCategory("snowball")', entity_registry)
            self.assertIn('EntityRegistry.SNOWBALL.get(), ThrownItemRenderer::new', client_events)
            rules = (root / "src/main/java/dev/theosis/corecraft/systems/CoreCraftSnowballRules.java").read_text(encoding="utf-8")
            for source_value in ("IMPACT_DAMAGE = 7.0F", "GRAVITY = 0.03F", "LAUNCH_POWER = 1.5F", "IMPACT_PARTICLE_COUNT = 12"):
                self.assertIn(source_value, rules)

    def test_both_loaders_use_profile_attributes_and_ship_loader(self):
        for loader in LOADERS:
            root = ROOT / loader
            attributes = (root / ATTRIBUTES_PATH).read_text(encoding="utf-8")
            profile_class = (root / PROFILE_CLASS_PATH).read_text(encoding="utf-8")
            self.assertIn("CoreCraftEntity.createAttributes(e.getId().getPath())", attributes)
            self.assertIn('getResourceAsStream(RESOURCE)', profile_class)
            self.assertIn("1024.0D", profile_class)
            self.assertIn('"UNRESOLVED"', profile_class)
            self.assertIn("readEntries(legacyFallbacks, profiles)", profile_class)
            self.assertIn("CoreCraftEntityProfiles.mobCategory", (root / ENTITY_REGISTRY_PATH).read_text(encoding="utf-8"))


    def test_boat_game_tests_cover_custom_item_identity_and_chest_inventory(self):
        for loader in LOADERS:
            path = ROOT / loader / "src/main/java/dev/theosis/corecraft/entity/CoreCraftBoatGameTests.java"
            if not path.exists():
                continue
            source = path.read_text(encoding="utf-8")
            for boat_id in (
                "cactus_boat", "end_spire_boat", "palm_boat", "umbral_end_spire_boat",
                "cactus_chest_boat", "end_spire_chest_boat", "palm_chest_boat",
                "umbral_end_spire_chest_boat",
            ):
                self.assertIn(boat_id, source)
            self.assertIn("getDropItem()", source)
            self.assertIn("getPickResult()", source)
            self.assertIn("getContainerSize() == 27", source)
            self.assertIn("helper.succeed()", source)


if __name__ == "__main__":
    unittest.main()
