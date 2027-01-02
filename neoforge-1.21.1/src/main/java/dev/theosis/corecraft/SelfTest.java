package dev.theosis.corecraft;

import dev.theosis.corecraft.client.BedrockWearableAssets;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.theosis.corecraft.config.CoreCraftConfig;
import dev.theosis.corecraft.entity.BedrockDwellerProfile;
import dev.theosis.corecraft.entity.CoreCraftEntityProfiles;
import dev.theosis.corecraft.entity.SpiritMob;
import dev.theosis.corecraft.systems.JavelinRules;
import dev.theosis.corecraft.systems.BananaProjectileRules;
import dev.theosis.corecraft.systems.CoreCraftSnowballRules;
import dev.theosis.corecraft.systems.RockProjectileRules;
import dev.theosis.corecraft.systems.WebProjectileRules;
import dev.theosis.corecraft.systems.EnderBatRules;
import dev.theosis.corecraft.data.ContentCatalog;
import dev.theosis.corecraft.data.IdentifiersSchema;
import dev.theosis.corecraft.registry.EntityRegistrationIds;
import dev.theosis.corecraft.systems.WeaponRules;
import dev.theosis.corecraft.systems.PortalLogic;
import dev.theosis.corecraft.systems.QuestRegistry;
import dev.theosis.corecraft.systems.QuestSavedData;
import dev.theosis.corecraft.systems.SoldierRules;
import dev.theosis.corecraft.systems.VillagerTradeSystem;
import net.minecraft.core.BlockPos;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.Map;
import java.util.UUID;

/**
 * Deterministic self-test executed by the Gradle {@code selfTest} task.
 * Exits 0 only when every check passes.
 */
public final class SelfTest {
    private static int checks;
    private static int failures;

    private SelfTest() {}

    public static void main(String[] args) throws Exception {
        configChecks();
        portalChecks();
        tradeChecks();
        soldierChecks();
        enderBatChecks();
        questChecks(args.length > 1 ? Path.of(args[1]) : Path.of("src", "main", "resources", "data", "corecraft"));
        identifierChecks(args.length > 0 ? Path.of(args[0]) : Path.of("..", "data", "identifiers.json"));
        entityRegistrationChecks();
        Path resourceRoot = args.length > 1 ? Path.of(args[1]) : Path.of("src", "main", "resources", "data", "corecraft");
        entityProfileChecks(resourceRoot);
        bedrockDwellerChecks();
        bedrockRendererResourceChecks();
        contentChecks(resourceRoot);
        weaponAndRecruitmentChecks();
        System.out.println("Core Craft selfTest: " + checks + " checks, " + failures + " failures");
        if (failures > 0) {
            System.exit(1);
        }
    }

    private static void check(boolean condition, String name) {
        checks++;
        if (condition) {
            System.out.println("  PASS " + name);
        } else {
            failures++;
            System.out.println("  FAIL " + name);
        }
    }

    private static void configChecks() throws Exception {
        CoreCraftConfig.Values d = new CoreCraftConfig.Values();
        check(d.portalCooldownTicks == 60 && d.particleDensity == 1.0D && d.soldierHealthMultiplier == 1.0D, "config defaults");

        CoreCraftConfig.Values c = CoreCraftConfig.fromJson("{\"soldierSpawnScaling\": 99, \"soldierHealthMultiplier\": -3,"
            + " \"soldierDamageMultiplier\": 1e9, \"soldierPatrolRadius\": 0, \"portalCooldownTicks\": -5,"
            + " \"particleDensity\": -1, \"soldierGuardHostiles\": false}");
        check(c.soldierSpawnScaling == 4.0D, "config clamps spawn scaling high");
        check(c.soldierHealthMultiplier == 0.1D, "config clamps health multiplier low");
        check(c.soldierDamageMultiplier == 10.0D, "config clamps damage multiplier high");
        check(c.soldierPatrolRadius == 2, "config clamps patrol radius low");
        check(c.portalCooldownTicks == 0, "config clamps cooldown low");
        check(c.particleDensity == 0.0D, "config clamps particle density low");
        check(!c.soldierGuardHostiles, "config reads booleans");

        CoreCraftConfig.Values nan = CoreCraftConfig.fromJson("{\"particleDensity\": \"oops\", \"soldierSpawnScaling\": 2.5}");
        check(nan.particleDensity == 1.0D && nan.soldierSpawnScaling == 2.5D, "config ignores wrong-typed values");
        CoreCraftConfig.Values arr = CoreCraftConfig.fromJson("[1,2]");
        check(arr.portalCooldownTicks == 60, "config non-object falls back to defaults");

        Path dir = Files.createTempDirectory("corecraft-selftest");
        Path file = dir.resolve("corecraft.json");
        CoreCraftConfig.Values w = new CoreCraftConfig.Values();
        w.portalCooldownTicks = 123;
        w.particleDensity = 0.5D;
        w.enableFtbQuestsBridge = false;
        CoreCraftConfig.save(file, w);
        CoreCraftConfig.Values r = CoreCraftConfig.load(file, false);
        check(r.portalCooldownTicks == 123 && r.particleDensity == 0.5D && !r.enableFtbQuestsBridge, "config JSON round-trip");
        String first = Files.readString(file, StandardCharsets.UTF_8);
        CoreCraftConfig.save(file, r);
        check(first.equals(Files.readString(file, StandardCharsets.UTF_8)), "config serialization deterministic");
        CoreCraftConfig.Values missing = CoreCraftConfig.load(dir.resolve("absent.json"), true);
        check(missing.portalCooldownTicks == 60 && Files.isRegularFile(dir.resolve("absent.json")), "config writes defaults when missing");
        Files.writeString(dir.resolve("bad.json"), "{not json");
        check(CoreCraftConfig.load(dir.resolve("bad.json"), false).portalCooldownTicks == 60, "config malformed file falls back");
    }

    private static void portalChecks() {
        int[][] samples = {{0, 0, 0}, {1, 64, -1}, {-30000000, -64, 30000000}, {123456, 319, -654321}, {-1, -2048, 2047}};
        boolean packOk = true;
        boolean mcOk = true;
        for (int[] s : samples) {
            long p = PortalLogic.pack(s[0], s[1], s[2]);
            packOk &= PortalLogic.unpackX(p) == s[0] && PortalLogic.unpackY(p) == s[1] && PortalLogic.unpackZ(p) == s[2];
            mcOk &= p == BlockPos.asLong(s[0], s[1], s[2])
                && PortalLogic.unpackX(p) == BlockPos.getX(p)
                && PortalLogic.unpackY(p) == BlockPos.getY(p)
                && PortalLogic.unpackZ(p) == BlockPos.getZ(p);
        }
        check(packOk, "portal coordinate packing round-trip");
        check(mcOk, "portal packing matches BlockPos.asLong");

        PortalLogic.Cooldowns cd = new PortalLogic.Cooldowns();
        UUID a = new UUID(1L, 2L);
        UUID b = new UUID(3L, 4L);
        check(!cd.isCoolingDown(a, 100L), "cooldown initially clear");
        cd.start(a, 100L, 60);
        check(cd.isCoolingDown(a, 100L) && cd.isCoolingDown(a, 159L), "cooldown active within window");
        check(cd.remaining(a, 130L) == 30L, "cooldown remaining ticks");
        check(!cd.isCoolingDown(b, 120L), "cooldown is per entity");
        check(!cd.isCoolingDown(a, 160L), "cooldown expires at end tick");
        cd.start(a, 200L, 0);
        check(!cd.isCoolingDown(a, 200L), "zero cooldown disables gating");
        cd.start(a, 0L, 10);
        cd.start(b, 0L, 50);
        cd.purgeExpired(20L);
        check(cd.size() == 1 && cd.isCoolingDown(b, 20L), "cooldown purge removes expired only");
        cd.clear();
        check(cd.size() == 0, "cooldown clear");

        check(PortalLogic.scaleParticles(3, 1.0D) == 3, "particle density default");
        check(PortalLogic.scaleParticles(3, 0.0D) == 0, "particle density zero disables");
        check(PortalLogic.scaleParticles(3, 0.1D) == 1, "particle density keeps minimum one");
        check(PortalLogic.scaleParticles(3, 2.0D) == 6, "particle density scales up");
    }

    private static void tradeChecks() {
        String json = "{\"schema_version\": 1, \"tables\": {\"advanced_arctic_villager\": ["
            + "{\"buy\": {\"item\": \"minecraft:emerald\", \"count\": 5}, \"sell\": {\"item\": \"minecraft:diamond\", \"count\": 1}, \"max_uses\": 12, \"xp\": 2},"
            + "{\"buy\": {\"item\": \"minecraft:emerald\"}, \"buyB\": {\"item\": \"minecraft:book\", \"count\": 1}, \"sell\": {\"item\": \"minecraft:emerald\", \"count\": 2}},"
            + "{\"buy\": {\"count\": 1}, \"sell\": {\"item\": \"minecraft:diamond\"}},"
            + "{\"buy\": {\"item\": \"bad id\"}, \"sell\": {\"item\": \"minecraft:diamond\"}}"
            + "], \"advanced_mesa_villager\": []}}";
        Map<String, List<VillagerTradeSystem.TradeDef>> parsed = VillagerTradeSystem.parse(JsonParser.parseString(json));
        check(parsed.size() == 2, "trade table parses table keys");
        List<VillagerTradeSystem.TradeDef> arctic = parsed.get("advanced_arctic_villager");
        check(arctic != null && arctic.size() == 2, "trade table skips invalid entries");
        check(arctic != null && arctic.get(0).buyCount() == 5 && arctic.get(0).sell().equals("minecraft:diamond") && arctic.get(0).maxUses() == 12,
            "trade definition fields");
        check(arctic != null && "minecraft:book".equals(arctic.get(1).buyB()) && arctic.get(1).buyCount() == 1, "trade second cost parsed");
        check(parsed.get("advanced_mesa_villager").isEmpty(), "empty trade table parsed");
        boolean threw = false;
        try {
            VillagerTradeSystem.parse(JsonParser.parseString("[]"));
        } catch (IllegalArgumentException e) {
            threw = true;
        }
        check(threw, "trade table rejects non-object root");
        check(VillagerTradeSystem.parse(JsonParser.parseString("{}")).isEmpty(), "trade table without tables is empty");
    }

    private static void soldierChecks() {
        check(SoldierRules.patrolRadius(12) == 12, "soldier patrol radius follows configured guard radius");
        check(SoldierRules.patrolRadius(0) == 2, "soldier patrol radius enforces minimum safe range");
        check(SoldierRules.patrolRadius(96) == 64, "soldier patrol radius enforces maximum safe range");

        List<String> none = List.of();
        check(SoldierRules.javaItemIdForBedrockItem("cc:deer_antler_helmet").equals("corecraft:deer_antler_helmet"),
            "soldier equip: Core Craft Bedrock item namespace maps to Java registry namespace");
        check(SoldierRules.javaItemIdForBedrockItem("minecraft:iron_sword").equals("minecraft:iron_sword"),
            "soldier equip: vanilla item namespace remains unchanged");
        check(SoldierRules.equipmentRoleForWeapon(null).equals("no_weapon"), "soldier equip: empty hand starts in no_weapon group");
        check(SoldierRules.equipmentRoleForWeapon("minecraft:bow").equals("archer"), "soldier equip: bow selects archer shareables");
        check(SoldierRules.equipmentRoleForWeapon("cc:slingshot").equals("archer"), "soldier equip: Core Craft slingshot selects archer shareables");
        check(SoldierRules.equipmentRoleForWeapon("minecraft:iron_spear").equals("swordsman_spear"), "soldier equip: spear selects spear-specific branch");
        check(SoldierRules.equipmentRoleForWeapon("minecraft:iron_sword").equals("swordsman"), "soldier equip: sword selects swordsman shareables");
        check(SoldierRules.equipmentRoleForWeapon("minecraft:iron_pickaxe").equals("no_weapon"), "soldier equip: unlisted tool cannot authorize equipment group changes");
        check(SoldierRules.isRangedWeaponId("minecraft:bow"), "soldier: vanilla bow selects ranged combat");
        check(SoldierRules.isRangedWeaponId("cc:slingshot"), "soldier: Core Craft slingshot selects ranged combat");
        check(SoldierRules.isRangedWeaponId("cc:end_stone_slingshot_unusable"), "soldier: end-stone slingshot variant selects ranged combat");
        check(!SoldierRules.isRangedWeaponId("minecraft:iron_sword"), "soldier: melee weapon does not select ranged combat");
        check(!SoldierRules.isSlingshotId("cc:slingshot_projectile"), "soldier: projectile entity id is not an equipped weapon");
        check(SoldierRules.shouldUseMelee(true, 63.99D), "soldier: ranged weapon falls back to melee inside 8 blocks");
        check(!SoldierRules.shouldUseMelee(true, 64.0D), "soldier: ranged weapon keeps firing at the 8-block boundary");
        check(SoldierRules.shouldUseMelee(false, 900.0D), "soldier: melee weapon keeps melee behavior at range");
        check(SoldierRules.shouldShieldBlock(true, false, true), "soldier: swordsman with shield and target may block");
        check(!SoldierRules.shouldShieldBlock(false, false, true), "soldier: no shield disables blocking");
        check(!SoldierRules.shouldShieldBlock(true, true, true), "soldier: archer does not enter shield cycle");
        check(!SoldierRules.shouldShieldBlock(true, false, false), "soldier: shield cycle waits for a target");
        check(SoldierRules.isShieldBreakingWeaponId("minecraft:diamond_axe"), "soldier: vanilla axe breaks shield block");
        check(SoldierRules.isShieldBreakingWeaponId("cc:netherite_battle_axe"), "soldier: Core Craft battle axe breaks shield block");
        check(!SoldierRules.isShieldBreakingWeaponId("minecraft:iron_pickaxe"), "soldier: pickaxe does not break shield block");
        check(!SoldierRules.isShieldBreakingWeaponId("othermod:diamond_axe"), "soldier: other namespaces are not shield-breaking weapons");
        check(SoldierRules.isReflectableProjectileId("minecraft:arrow"), "soldier: vanilla arrows are reflectable");
        check(SoldierRules.isReflectableProjectileId("minecraft:experience_bottle"), "soldier: experience bottles are reflectable");
        check(!SoldierRules.isReflectableProjectileId("minecraft:wind_charge"), "soldier: unlisted vanilla projectiles are not reflected");
        check(!SoldierRules.isReflectableProjectileId("othermod:arrow"), "soldier: same-named modded projectile is not reflected");
        check(SoldierRules.isEligibleWeapon("minecraft:bow", false, false, false, none, none), "recruit: bow eligible");
        check(SoldierRules.isEligibleWeapon("minecraft:iron_sword", false, false, false, none, none), "recruit: sword eligible");
        check(SoldierRules.isEligibleWeapon("minecraft:diamond_axe", false, false, false, none, none), "recruit: axe eligible");
        check(SoldierRules.isEligibleWeapon("minecraft:trident", false, false, false, none, none), "recruit: trident eligible");
        check(SoldierRules.isEligibleWeapon("minecraft:crossbow", false, false, false, none, none), "recruit: crossbow eligible");
        check(!SoldierRules.isEligibleWeapon("minecraft:iron_pickaxe", false, false, false, none, none), "recruit: pickaxe not a weapon");
        check(!SoldierRules.isEligibleWeapon("minecraft:wheat", false, false, false, none, none), "recruit: non-weapon rejected");
        check(!SoldierRules.isEligibleWeapon("minecraft:air", false, false, false, none, none), "recruit: empty hand rejected");
        check(SoldierRules.isEligibleWeapon("examplemod:war_hammer", true, false, false, none, none), "recruit: tagged modded weapon eligible");
        check(SoldierRules.isEligibleWeapon("examplemod:club", false, false, false, none, List.of("examplemod:club")), "recruit: configured extra weapon eligible");
        check(!SoldierRules.isEligibleWeapon("minecraft:netherite_sword", false, true, false, none, none), "recruit: legendary tag excluded");
        check(!SoldierRules.isEligibleWeapon("minecraft:netherite_sword", false, false, true, none, none), "recruit: legendary NBT/data excluded");
        check(!SoldierRules.isEligibleWeapon("minecraft:diamond_sword", true, false, false, List.of("Minecraft:Diamond_Sword"), none), "recruit: configured legendary excluded");

        check(SoldierRules.armorScore(0, 0) == 0.0D, "armor: empty score is zero");
        check(SoldierRules.armorScore(3, 2) == 5.0D, "armor: score is defense + toughness");
        check(SoldierRules.isArmorUpgrade(0.0D, SoldierRules.armorScore(2, 0)), "armor: any piece upgrades empty slot");
        check(SoldierRules.isArmorUpgrade(SoldierRules.armorScore(6, 0), SoldierRules.armorScore(8, 2)), "armor: diamond upgrades iron");
        check(!SoldierRules.isArmorUpgrade(SoldierRules.armorScore(8, 2), SoldierRules.armorScore(6, 0)), "armor: iron does not replace diamond");
        check(!SoldierRules.isArmorUpgrade(5.0D, 5.0D), "armor: equal score is not an upgrade");
        check(!SoldierRules.isArmorUpgrade(3.0D, 0.0D), "armor: empty candidate never upgrades");

        check(SoldierRules.clampRallyRadius(32) == 32, "rally: default radius unchanged");
        check(SoldierRules.clampRallyRadius(1) == 8 && SoldierRules.clampRallyRadius(500) == 96, "rally: radius clamped to [8, 96]");
        check(SoldierRules.withinRallyRadius(32.0D * 32.0D, 32), "rally: soldier at radius edge included");
        check(!SoldierRules.withinRallyRadius(32.5D * 32.5D, 32), "rally: soldier beyond radius excluded");
        check(!SoldierRules.withinRallyRadius(20.0D * 20.0D, 4), "rally: radius below minimum clamps to 8");
        check(SoldierRules.withinRallyRadius(90.0D * 90.0D, 1000), "rally: radius above maximum clamps to 96");
        CoreCraftConfig.Values rc = CoreCraftConfig.fromJson("{\"goatHornRallyRadius\": 200, \"legendaryWeapons\": [\"ExampleMod:Blade\", \"\"], \"extraSoldierWeapons\": [\"a:b\", \"a:b\"]}");
        check(rc.goatHornRallyRadius == 96, "config clamps goat horn rally radius high");
        check(rc.legendaryWeapons.equals(List.of("examplemod:blade")), "config normalizes legendary weapon ids");
        check(rc.extraSoldierWeapons.equals(List.of("a:b")), "config deduplicates extra weapon ids");
        check(CoreCraftConfig.fromJson("{\"goatHornRallyRadius\": 2}").goatHornRallyRadius == 8, "config clamps goat horn rally radius low");
        check(new CoreCraftConfig.Values().goatHornRallyRadius == 32, "config goat horn rally radius default");
    }

    private static void enderBatChecks() {
        check(EnderBatRules.isValidTarget(true, false, false), "ender bat: targets players");
        check(EnderBatRules.isValidTarget(false, true, false), "ender bat: targets iron golems");
        check(EnderBatRules.isValidTarget(false, false, true), "ender bat: targets wandering traders");
        check(!EnderBatRules.isValidTarget(false, false, false), "ender bat: ignores unlisted target families");
        check(EnderBatRules.MAX_HEALTH == 10.0D, "ender bat: source health preserved");
        check(EnderBatRules.PROJECTILE_DAMAGE == 12.0F, "ender bat: source projectile damage preserved");
        check(EnderBatRules.PROJECTILE_GRAVITY == 0.03F, "ender bat: source projectile gravity preserved");
        check(EnderBatRules.PROJECTILE_POWER == 0.75F, "ender bat: source projectile power preserved");
    }

    private static void questChecks(Path dataDir) throws Exception {
        Path questDir = dataDir.resolve("quests");
        Map<String, QuestRegistry.QuestDef> loaded = new java.util.TreeMap<>();
        int files = 0;
        if (Files.isDirectory(questDir)) {
            try (java.util.stream.Stream<Path> stream = Files.list(questDir)) {
                for (Path f : stream.sorted().toList()) {
                    if (!f.getFileName().toString().endsWith(".json")) {
                        continue;
                    }
                    files++;
                    QuestRegistry.QuestDef def = QuestRegistry.parse(JsonParser.parseString(Files.readString(f, StandardCharsets.UTF_8)));
                    if (def != null) {
                        loaded.put(def.id(), def);
                    }
                }
            }
        }
        check(files == 20, "quests: 20 quest files present in " + questDir);
        check(loaded.size() == 20, "quests: all 20 quest files parse");
        List<String> problems = QuestRegistry.validateMatrix(loaded.values());
        for (String pr : problems) {
            System.out.println("    quests: " + pr);
        }
        check(problems.isEmpty(), "quests: 4 professions x 5 tiers complete with strictly rising rewards");
        check(QuestRegistry.builtin().size() == 20 && QuestRegistry.validateMatrix(QuestRegistry.builtin().values()).isEmpty(), "quests: built-in fallback set is a valid 4x5 matrix");
        boolean same = loaded.size() == QuestRegistry.builtin().size();
        for (Map.Entry<String, QuestRegistry.QuestDef> e : QuestRegistry.builtin().entrySet()) {
            same &= e.getValue().equals(loaded.get(e.getKey()));
        }
        check(same, "quests: data files match built-in fallback definitions");
        int professions = 0;
        for (String prof : QuestRegistry.PROFESSIONS) {
            int n = 0;
            for (QuestRegistry.QuestDef d : loaded.values()) {
                if (d.profession().equals(prof)) {
                    n++;
                }
            }
            if (n == 5) {
                professions++;
            }
        }
        check(professions == 4, "quests: each of 4 professions has 5 tiers");
        boolean monotonic = true;
        for (String prof : QuestRegistry.PROFESSIONS) {
            int prev = 0;
            for (String tier : QuestRegistry.TIERS) {
                QuestRegistry.QuestDef d = loaded.get(prof + "_" + tier);
                monotonic &= d != null && d.rewardRubies() > prev;
                prev = d == null ? prev : d.rewardRubies();
            }
        }
        check(monotonic, "quests: tier Ruby rewards scale monotonically");
        int kills = 0;
        for (QuestRegistry.QuestDef d : loaded.values()) {
            if (d.type() == QuestRegistry.ObjectiveType.KILL) {
                kills++;
            }
        }
        check(kills == 5, "quests: adventure profession uses kill objectives");
        check(QuestRegistry.parse(JsonParser.parseString("{\"id\": \"x\", \"profession\": \"cooking\", \"tier\": \"common\", \"objective\": {\"type\": \"collect\", \"target\": \"minecraft:wheat\", \"count\": 1}, \"reward_rubies\": 1}")) == null,
            "quests: unknown profession rejected");
        check(QuestRegistry.parse(JsonParser.parseString("{\"id\": \"x\", \"profession\": \"farming\", \"tier\": \"mythic\", \"objective\": {\"type\": \"collect\", \"target\": \"minecraft:wheat\", \"count\": 1}, \"reward_rubies\": 1}")) == null,
            "quests: unknown tier rejected");
        check(QuestRegistry.parse(JsonParser.parseString("{\"id\": \"x\", \"profession\": \"farming\", \"tier\": \"common\", \"objective\": {\"type\": \"collect\", \"target\": \"bad id\", \"count\": 1}, \"reward_rubies\": 1}")) == null,
            "quests: invalid target id rejected");
        check(QuestRegistry.parse(JsonParser.parseString("[]")) == null, "quests: non-object root rejected");
        Map<String, QuestRegistry.QuestDef> broken = new java.util.TreeMap<>(loaded);
        broken.remove("mining_legendary");
        check(!QuestRegistry.validateMatrix(broken.values()).isEmpty(), "quests: matrix validation detects missing tier");

        UUID player = new UUID(7L, 9L);
        UUID other = new UUID(8L, 10L);
        QuestSavedData fresh = new QuestSavedData();
        check(fresh.accept(player, "farming_common"), "quest data: accept new quest");
        check(!fresh.accept(player, "farming_common"), "quest data: duplicate accept rejected");
        fresh.accept(player, "adventure_common");
        check(fresh.addProgress(player, "adventure_common", 4, 10) == 4, "quest data: kill progress increments");
        check(fresh.addProgress(player, "adventure_common", 50, 10) == 10, "quest data: progress capped at objective count");
        check(fresh.complete(player, "farming_common") && fresh.isCompleted(player, "farming_common") && !fresh.isActive(player, "farming_common"), "quest data: completion moves quest to completed");
        check(!fresh.accept(player, "farming_common"), "quest data: completed quest cannot be re-accepted");
        check(!fresh.complete(player, "mining_epic"), "quest data: completing inactive quest fails");
        fresh.accept(other, "fishing_common");
        net.minecraft.nbt.CompoundTag savedTag = fresh.save(new net.minecraft.nbt.CompoundTag(), null);
        QuestSavedData restored = QuestSavedData.load(savedTag, null);
        check(restored.isCompleted(player, "farming_common") && restored.isActive(player, "adventure_common") && restored.progress(player, "adventure_common") == 10,
            "quest data: NBT round-trip preserves active, progress, completed");
        check(restored.isActive(other, "fishing_common") && restored.playerCount() == 2, "quest data: NBT round-trip keeps players separate");
        net.minecraft.nbt.CompoundTag again = restored.save(new net.minecraft.nbt.CompoundTag(), null);
        check(savedTag.equals(again), "quest data: NBT serialization deterministic");
        check(new QuestSavedData().playerCount() == QuestSavedData.load(new net.minecraft.nbt.CompoundTag(), null).playerCount(), "quest data: empty NBT loads empty state");

        Path market = dataDir.resolve("trades").resolve("ruby_market.json");
        check(Files.isRegularFile(market), "ruby market: ruby_market.json present");
        if (Files.isRegularFile(market)) {
            Map<String, List<VillagerTradeSystem.TradeDef>> parsed = VillagerTradeSystem.parse(JsonParser.parseString(Files.readString(market, StandardCharsets.UTF_8)));
            List<VillagerTradeSystem.TradeDef> offers = parsed.get("ruby_market");
            check(offers != null && offers.size() == 7, "ruby market: 7 offers parsed");
            boolean rubyCosts = offers != null && !offers.isEmpty();
            if (offers != null) {
                for (VillagerTradeSystem.TradeDef d : offers) {
                    rubyCosts &= "corecraft:ruby".equals(d.buy());
                }
            }
            check(rubyCosts, "ruby market: every offer is bought with corecraft:ruby");
        }
    }

    private static void identifierChecks(Path path) throws Exception {
        check(Files.isRegularFile(path), "identifiers.json exists at " + path.toAbsolutePath().normalize());
        if (!Files.isRegularFile(path)) {
            return;
        }
        List<String> problems = IdentifiersSchema.validate(Files.readString(path, StandardCharsets.UTF_8));
        for (String p : problems) {
            System.out.println("    identifiers: " + p);
        }
        check(problems.isEmpty(), "identifiers.json schema valid");
        check(!IdentifiersSchema.validate("{\"info\": \"legacy\"}").isEmpty(), "identifiers schema rejects legacy info-only file");
        check(!IdentifiersSchema.validate("{\"schema_version\": 1, \"namespace\": \"corecraft\", \"blocks\": [{\"id\": \"b\"}, {\"id\": \"a\"}], \"items\": [], \"entities\": [], \"recipes\": [], \"loot_tables\": []}").isEmpty(),
            "identifiers schema rejects unsorted ids");
        check(IdentifiersSchema.validate("{\"schema_version\": 1, \"namespace\": \"corecraft\", \"blocks\": [{\"id\": \"a\"}, {\"id\": \"b/c\"}], \"items\": [], \"entities\": [], \"recipes\": [], \"loot_tables\": []}").isEmpty(),
            "identifiers schema accepts sorted ids");
    }

    private static final Pattern JAVA_PATH = Pattern.compile("[a-z0-9_.-]+(/[a-z0-9_.-]+)*");

    private static void contentChecks(Path dataDir) throws Exception {
        Path resources = dataDir.toAbsolutePath().normalize().getParent().getParent();
        Path bundled = dataDir.resolve("identifiers.json");
        check(Files.isRegularFile(bundled), "bundled identifiers.json exists at " + bundled);
        if (!Files.isRegularFile(bundled)) {
            return;
        }
        ContentCatalog catalog;
        try (var reader = Files.newBufferedReader(bundled, StandardCharsets.UTF_8)) {
            catalog = ContentCatalog.parse(reader);
        }
        check(!catalog.blocks().isEmpty(), "imported blocks non-empty (" + catalog.blocks().size() + ")");
        check(!catalog.items().isEmpty(), "imported items non-empty (" + catalog.items().size() + ")");
        ContentCatalog.Entry reinforced = catalog.blocks().stream()
            .filter(e -> e.id().equals("reinforced_end_stone_bricks")).findFirst().orElse(null);
        check(reinforced != null && reinforced.explosionResistance() == 3600000.0D,
            "Bedrock explosion resistance preserved for reinforced blocks");
        ContentCatalog.Entry furnitureTable = catalog.blocks().stream()
            .filter(e -> e.id().equals("furniture_table")).findFirst().orElse(null);
        check(furnitureTable != null && furnitureTable.explosionResistance() == 30.0D,
            "Bedrock explosion resistance preserved independently of hardness");
        ContentCatalog legacy = ContentCatalog.parse(new java.io.StringReader(
            "{\"blocks\":[{\"id\":\"legacy_block\",\"destroy_time\":2.0}],\"items\":[]}"));
        check(legacy.blocks().get(0).explosionResistance() == 3.0D,
            "legacy catalog entries retain the previous resistance fallback");
        ContentCatalog malformed = ContentCatalog.parse(new java.io.StringReader(
            "{\"blocks\":[{\"id\":\"malformed_block\",\"destroy_time\":2.0,\"explosion_resistance\":\"bad\"}],\"items\":[]}"));
        check(malformed.blocks().get(0).explosionResistance() == 3.0D,
            "malformed resistance falls back safely");
        ContentCatalog wearableFixture = ContentCatalog.parse(
            new java.io.StringReader("{\"items\":["
                + "{\"id\":\"fixture_helmet\",\"bedrock_identifier\":\"cc:fixture_helmet\",\"durability\":256},"
                + "{\"id\":\"fixture_backpack\",\"bedrock_identifier\":\"cc:fixture_backpack\"}]}"),
            new java.io.StringReader("{\"schema_version\":1,\"items\":["
                + "{\"id\":\"fixture_helmet\",\"bedrock_identifier\":\"cc:fixture_helmet\","
                + "\"slot\":\"slot.armor.head\",\"protection\":3,\"durability\":256,"
                + "\"max_stack_size\":1,\"dispensable\":true,\"hides_player_location\":false},"
                + "{\"id\":\"fixture_backpack\",\"bedrock_identifier\":\"cc:fixture_backpack\","
                + "\"slot\":\"slot.weapon.offhand\",\"protection\":0,\"durability\":0,"
                + "\"max_stack_size\":64,\"dispensable\":false,\"hides_player_location\":true}]}"));
        ContentCatalog.Entry fixtureHelmet = wearableFixture.items().get(0);
        ContentCatalog.Entry fixtureBackpack = wearableFixture.items().get(1);
        check(fixtureHelmet.isArmorWearable() && !fixtureHelmet.isOffhandWearable()
                && fixtureHelmet.wearableProtection() == 3 && fixtureHelmet.durability() == 256
                && fixtureHelmet.maxStackSize() == 1 && fixtureHelmet.wearableDispensable()
                && !fixtureHelmet.wearableHidesPlayerLocation(),
            "catalog: merges armor slot, protection, durability, stack size, and flags from generated manifest");
        check(fixtureBackpack.isOffhandWearable() && !fixtureBackpack.isArmorWearable()
                && fixtureBackpack.wearableProtection() == 0 && fixtureBackpack.maxStackSize() == 64
                && !fixtureBackpack.wearableDispensable() && fixtureBackpack.wearableHidesPlayerLocation(),
            "catalog: merges backpack metadata without assigning armor attributes");
        boolean invalidResistance = catalog.blocks().stream()
            .anyMatch(e -> !Double.isFinite(e.explosionResistance()) || e.explosionResistance() < 0.0D);
        check(!invalidResistance, "all imported block explosion resistances are finite and non-negative");
        check(catalog.entities() > 0, "cataloged entities non-empty (" + catalog.entities() + ")");
        check(catalog.recipesConverted() > 0, "converted recipes non-empty (" + catalog.recipesConverted() + "/" + catalog.recipes() + ")");
        Set<String> blockIds = new HashSet<>();
        boolean dupBlocks = false;
        boolean badBlocks = false;
        for (ContentCatalog.Entry e : catalog.blocks()) {
            dupBlocks |= !blockIds.add(e.id());
            badBlocks |= !JAVA_PATH.matcher(e.id()).matches();
        }
        Set<String> itemIds = new HashSet<>();
        boolean dupItems = false;
        boolean badItems = false;
        for (ContentCatalog.Entry e : catalog.items()) {
            dupItems |= !itemIds.add(e.id());
            badItems |= !JAVA_PATH.matcher(e.id()).matches();
        }
        check(!dupBlocks, "zero duplicate imported block ids");
        ContentCatalog packagedCatalog = ContentCatalog.bundled();
        List<ContentCatalog.Entry> wearableEntries = packagedCatalog.items().stream()
            .filter(e -> e.wearableSlot() != null).toList();
        long helmetWearables = wearableEntries.stream().filter(e -> "slot.armor.head".equals(e.wearableSlot())).count();
        long chestWearables = wearableEntries.stream().filter(e -> "slot.armor.chest".equals(e.wearableSlot())).count();
        long feetWearables = wearableEntries.stream().filter(e -> "slot.armor.feet".equals(e.wearableSlot())).count();
        long backpackWearables = wearableEntries.stream().filter(ContentCatalog.Entry::isOffhandWearable).count();
        check(wearableEntries.size() == 34 && helmetWearables == 15 && chestWearables == 1
                && feetWearables == 1 && backpackWearables == 17,
            "catalog: source wearable slot distribution (total=" + wearableEntries.size()
                + ", head=" + helmetWearables + ", chest=" + chestWearables
                + ", feet=" + feetWearables + ", offhand=" + backpackWearables + ")");
        check(wearableEntries.stream().filter(ContentCatalog.Entry::isArmorWearable)
                .allMatch(e -> e.maxStackSize() == 1),
            "catalog: armor-slot wearables retain single-item stack limits");
        check(wearableEntries.stream().filter(ContentCatalog.Entry::isOffhandWearable)
                .allMatch(e -> e.wearableProtection() == 0),
            "catalog: backpacks do not acquire armor protection");
        int customArmorModels = 0;
        int armorDetailOverlays = 0;
        int vanillaArmorFallbacks = 0;
        int backpackModels = 0;
        boolean wearableAssetsComplete = true;
        for (ContentCatalog.Entry entry : wearableEntries) {
            BedrockWearableAssets.Asset asset = BedrockWearableAssets.get(entry.id());
            wearableAssetsComplete &= asset != null;
            if (asset == null) continue;
            if (entry.isArmorWearable()) {
                if (asset.runtimeArmorSupported()) {
                    customArmorModels++;
                    wearableAssetsComplete &= asset.model() != null && asset.texture() != null
                        && !asset.parentBones().isEmpty();
                } else if (asset.runtimeArmorOverlaySupported()) {
                    armorDetailOverlays++;
                    wearableAssetsComplete &= asset.overlayModel() != null && asset.overlayTexture() != null
                        && !asset.overlayParentBones().isEmpty();
                } else {
                    vanillaArmorFallbacks++;
                }
            } else if (entry.isOffhandWearable()) {
                if (asset.runtimeBackpackSupported()) {
                    backpackModels++;
                    wearableAssetsComplete &= asset.model() != null && asset.texture() != null
                        && !asset.parentBones().isEmpty();
                }
            }
        }
        check(wearableAssetsComplete && customArmorModels == 14 && armorDetailOverlays == 2
                && vanillaArmorFallbacks == 1 && backpackModels == 17,
            "wearable render manifest: 14 geo armor, 2 composite antler overlays, 1 vanilla chest fallback, 17 backpacks"
                + " (geo=" + customArmorModels + ", overlays=" + armorDetailOverlays
                + ", vanilla=" + vanillaArmorFallbacks + ", backpacks=" + backpackModels + ")");
        int betterCombatProfiles = 0;
        boolean betterCombatResourcesPresent = true;
        for (ContentCatalog.Entry entry : catalog.items()) {
            if (!WeaponRules.isWeapon(entry)) continue;
            betterCombatProfiles++;
            try (java.io.InputStream resource = SelfTest.class.getResourceAsStream(
                    "/data/corecraft/weapon_attributes/" + entry.id() + ".json")) {
                betterCombatResourcesPresent &= resource != null;
            } catch (java.io.IOException exception) {
                betterCombatResourcesPresent = false;
            }
        }
        check(betterCombatResourcesPresent && betterCombatProfiles > 0,
            "optional Better Combat profiles: " + betterCombatProfiles + " source weapons have packaged attributes");
        check(!dupItems, "zero duplicate imported item ids");
        check(!badBlocks && !badItems, "all imported ids use valid ResourceLocation characters");
        boolean overlap = false;
        for (ContentCatalog.Entry e : catalog.items()) {
            overlap |= e.blockItem() && !blockIds.contains(e.id());
        }
        check(!overlap, "every block-item entry corresponds to an imported block");

        Path assets = resources.resolve("assets").resolve("corecraft");
        int missingStates = 0;
        int missingModels = 0;
        int brokenTextures = 0;
        List<String> broken = new java.util.ArrayList<>();
        for (String id : blockIds) {
            if (!Files.isRegularFile(assets.resolve("blockstates").resolve(id + ".json"))) {
                missingStates++;
            }
        }
        for (String id : blockIds) {
            if (!Files.isRegularFile(assets.resolve("models").resolve("item").resolve(id + ".json"))) {
                missingModels++;
            }
        }
        for (String id : itemIds) {
            if (!Files.isRegularFile(assets.resolve("models").resolve("item").resolve(id + ".json"))) {
                missingModels++;
            }
        }
        Path models = assets.resolve("models");
        if (Files.isDirectory(models)) {
            try (var stream = Files.walk(models)) {
                for (Path model : (Iterable<Path>) stream.filter(f -> f.toString().endsWith(".json"))::iterator) {
                    var root = JsonParser.parseString(Files.readString(model, StandardCharsets.UTF_8));
                    if (!root.isJsonObject() || !root.getAsJsonObject().has("textures")) {
                        continue;
                    }
                    for (var tex : root.getAsJsonObject().getAsJsonObject("textures").entrySet()) {
                        String ref = tex.getValue().getAsString();
                        if (ref.startsWith("#")) {
                            continue;
                        }
                        String ns = ref.contains(":") ? ref.substring(0, ref.indexOf(':')) : "minecraft";
                        String path = ref.contains(":") ? ref.substring(ref.indexOf(':') + 1) : ref;
                        if (!ns.equals("corecraft")) {
                            continue;
                        }
                        if (!Files.isRegularFile(assets.resolve("textures").resolve(path + ".png"))) {
                            brokenTextures++;
                            if (broken.size() < 10) {
                                broken.add(model.getFileName() + " -> " + ref);
                            }
                        }
                    }
                }
            }
        }
        for (String b : broken) {
            System.out.println("    broken texture: " + b);
        }
        check(missingStates == 0, "every imported block has a blockstate (" + missingStates + " missing)");
        check(missingModels == 0, "every imported block/item has an item model (" + missingModels + " missing)");
        check(brokenTextures == 0, "zero broken corecraft texture references in generated models (" + brokenTextures + " broken)");

        String recipeFolder = Files.isDirectory(dataDir.resolve("recipes")) ? "recipes" : "recipe";
        long recipeFiles;
        try (var stream = Files.list(dataDir.resolve(recipeFolder))) {
            recipeFiles = stream.filter(f -> f.toString().endsWith(".json")).count();
        }
        check(recipeFiles == catalog.recipesConverted(), "installed recipe files match converted count (" + recipeFiles + ")");
        boolean badRecipe = false;
        try (var stream = Files.list(dataDir.resolve(recipeFolder))) {
            for (Path f : (Iterable<Path>) stream.filter(f -> f.toString().endsWith(".json"))::iterator) {
                String text = Files.readString(f, StandardCharsets.UTF_8);
                var root = JsonParser.parseString(text).getAsJsonObject();
                if (!root.has("type")) {
                    badRecipe = true;
                }
                var m = Pattern.compile("\"(?:item|id)\": ?\"corecraft:([a-z0-9_/.]+)\"").matcher(text);
                while (m.find()) {
                    String id = m.group(1);
                    if (!blockIds.contains(id) && !itemIds.contains(id) && !id.equals("ruby")) {
                        badRecipe = true;
                        System.out.println("    recipe " + f.getFileName() + " references unregistered corecraft:" + id);
                    }
                }
            }
        }
        check(!badRecipe, "every installed recipe references only registered corecraft ids");
    }

    private static void weaponAndRecruitmentChecks() {
        check(WeaponRules.classify("iron_javelin") == WeaponRules.Archetype.LUNGE, "weapon: javelin is lunge");
        check(WeaponRules.classify("diamond_battle_axe") == WeaponRules.Archetype.HEAVY, "weapon: battle axe is heavy");
        check(WeaponRules.classify("stormbreaker") == WeaponRules.Archetype.HEAVY, "weapon: stormbreaker is heavy");
        check(WeaponRules.classify("iron_scythe") == WeaponRules.Archetype.SWEEP, "weapon: scythe is sweep");
        check(WeaponRules.classify("slingshot") == null && WeaponRules.classify("ice_bow") == null, "weapon: bows/slingshots have no melee secondary");
        check(WeaponRules.classify("ruby") == null, "weapon: non-weapon unclassified");
        check(WeaponRules.archetype("lunge") == WeaponRules.Archetype.LUNGE && WeaponRules.archetype(null) == null, "weapon: catalog archetype parsing");
        check(WeaponRules.USE_DURATION == 72000, "weapon: hold-to-charge use duration 72000");
        check(!WeaponRules.charged(WeaponRules.heldTicks(72000, 72000 - 9)), "weapon: 9 held ticks is below charge threshold");
        check(WeaponRules.charged(WeaponRules.heldTicks(72000, 72000 - 10)), "weapon: 10 held ticks reaches charge threshold");
        check(!WeaponRules.charged(WeaponRules.heldTicks(72000, 72000)), "weapon: instant release does not fire");
        check(WeaponRules.COOLDOWN_TICKS > 0 && WeaponRules.COOLDOWN_TICKS <= 100, "weapon: secondary attack cooldown in range (" + WeaponRules.COOLDOWN_TICKS + ")");
        check(WeaponRules.secondaryDamage(WeaponRules.Archetype.HEAVY, 7) > WeaponRules.secondaryDamage(WeaponRules.Archetype.SWEEP, 7),
            "weapon: heavy strike hits harder than sweep");
        check(WeaponRules.radius(WeaponRules.Archetype.HEAVY) > WeaponRules.radius(WeaponRules.Archetype.LUNGE), "weapon: heavy strike has wider AoE than lunge");
        check(WeaponRules.shouldRecruitOnAttack(true, true, true), "recruit: sneak + attack + eligible weapon recruits");
        check(!WeaponRules.shouldRecruitOnAttack(false, true, true), "recruit: attack without sneak does not recruit");
        check(!WeaponRules.shouldRecruitOnAttack(true, true, false), "recruit: sneak attack without eligible weapon does not recruit");
        check(!WeaponRules.shouldRecruitOnAttack(true, false, true), "recruit: sneak attack on non-villager does not recruit");
        check(SoldierRules.targetAcquisitionRange(24.0D, false) == 24.0D,
            "soldier: melee target acquisition retains the configured 24-block follow range");
        check(SoldierRules.targetAcquisitionRange(24.0D, true) == 30.0D,
            "soldier: ranged target acquisition reaches the 30-block archer attack radius");
        check(SoldierRules.targetAcquisitionRange(40.0D, true) == 40.0D,
            "soldier: ranged target acquisition preserves higher modded follow-range values");
    }


    private static void entityProfileChecks(Path resourceRoot) throws Exception {
        Path profileFile = resourceRoot.resolve("entity_profiles.json");
        check(Files.isRegularFile(profileFile), "source entity profile resource exists");
        if (!Files.isRegularFile(profileFile)) return;

        var root = JsonParser.parseString(Files.readString(profileFile, StandardCharsets.UTF_8)).getAsJsonObject();
        var profiles = root.getAsJsonObject("profiles");
        check(root.get("schema_version").getAsInt() == 1, "entity profile schema version");
        check(profiles != null && profiles.size() == 279, "source profile count = 279");
        boolean tuplesValid = profiles != null;
        if (profiles != null) {
            for (var entry : profiles.entrySet()) {
                var tuple = entry.getValue().getAsJsonArray();
                tuplesValid &= tuple.size() == 6
                    && tuple.get(0).getAsInt() >= 0 && tuple.get(0).getAsInt() < 8
                    && tuple.get(1).getAsInt() >= 0 && tuple.get(1).getAsInt() < 3
                    && Double.isFinite(tuple.get(2).getAsDouble()) && tuple.get(2).getAsDouble() > 0.0D
                    && Double.isFinite(tuple.get(3).getAsDouble()) && tuple.get(3).getAsDouble() > 0.0D
                    && Double.isFinite(tuple.get(4).getAsDouble()) && tuple.get(4).getAsDouble() > 0.0D
                    && Double.isFinite(tuple.get(5).getAsDouble()) && tuple.get(5).getAsDouble() >= 0.0D;
            }
        }
        check(tuplesValid, "entity profile tuples contain finite positive source stats");

        CoreCraftEntityProfiles.Profile golem = CoreCraftEntityProfiles.get("arctic_iron_golem");
        check(golem.category().name().equals("CREATURE")
            && Math.abs(golem.width() - 1.4F) < 0.001F
            && Math.abs(golem.height() - 2.9F) < 0.001F
            && golem.maxHealth() == 100.0D
            && golem.attackDamage() == 14.0D, "iron golem profile preserves source dimensions and combat stats");

        boolean spiritProfilesValid = true;
        for (String spiritId : new String[] {"end_spirit", "fire_spirit", "ice_spirit", "lightning_spirit", "poison_spirit", "soul_spirit"}) {
            CoreCraftEntityProfiles.Profile spirit = CoreCraftEntityProfiles.get(spiritId);
            spiritProfilesValid &= spirit.category().name().equals("CREATURE")
                && Math.abs(spirit.width() - 0.35F) < 0.001F
                && Math.abs(spirit.height() - 0.6F) < 0.001F
                && spirit.maxHealth() == 15.0D
                && spirit.attackDamage() == 0.0D;
        }
        check(spiritProfilesValid, "all six spirit profiles preserve source dimensions, creature category, health, and zero attack damage");

        CoreCraftEntityProfiles.Profile boat = CoreCraftEntityProfiles.get("cactus_boat");
        check(boat.category().name().equals("MISC")
            && Math.abs(boat.width() - 1.4F) < 0.001F
            && Math.abs(boat.height() - 0.455F) < 0.001F, "boat profile preserves source bounds and MISC category");

        check(CoreCraftEntityProfiles.get("target_marker").maxHealth() == 1024.0D,
            "entity health is clamped to Minecraft's attribute maximum");
        CoreCraftEntityProfiles.Profile unresolved = CoreCraftEntityProfiles.get("tumbleweed");
        check(unresolved.role().equals("UNRESOLVED") && unresolved.category().name().equals("MISC"),
            "legacy-only entity ids use explicit non-spawning fallback profiles");
        check(CoreCraftEntityProfiles.sourceSize() == profiles.size() && profiles.size() == 279,
            "runtime loader reads all 279 source-backed profiles");
        check(CoreCraftEntityProfiles.size() == profiles.size() + 2,
            "runtime loader also reads both documented legacy fallbacks");
    }

    private static void bedrockRendererResourceChecks() throws Exception {
        String manifestPath = "assets/corecraft/bedrock/entity-renderers.json";
        try (var stream = SelfTest.class.getClassLoader().getResourceAsStream(manifestPath)) {
            check(stream != null, "generated Bedrock entity renderer manifest is packaged");
            if (stream == null) return;
            var root = JsonParser.parseReader(new java.io.InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
            check(root.get("schema_version").getAsInt() == 2, "Bedrock renderer manifest schema version");
            var entities = root.getAsJsonObject("entities");
            check(entities != null && entities.size() >= 100,
                "at least 100 Bedrock entity renderer mappings exported");
            if (entities == null) return;
            JsonObject enderBatMapping = entities.getAsJsonObject("ender_bat");
            JsonObject enderBatAnimations = enderBatMapping == null
                ? null : enderBatMapping.getAsJsonObject("animation_aliases");
            check(enderBatAnimations != null
                    && enderBatAnimations.has("charged_ranged_attack")
                    && "animation.cc.ender_bat.shoot".equals(
                        enderBatAnimations.get("charged_ranged_attack").getAsString()
                    ),
                "Ender Bat charged ranged attack resolves to its exact source shoot clip");
            check(enderBatAnimations != null
                    && enderBatAnimations.has("death")
                    && "animation.cc.ender_bat.death".equals(
                        enderBatAnimations.get("death").getAsString()
                    ),
                "Ender Bat dead component group resolves to its exact source death clip");
            boolean spiritMappingsPresent = true;
            for (String spiritId : new String[] {"end_spirit", "fire_spirit", "ice_spirit", "lightning_spirit", "poison_spirit", "soul_spirit"}) {
                spiritMappingsPresent &= entities.has(spiritId);
            }
            check(spiritMappingsPresent, "all six source spirit geometry and texture mappings are exported");

            boolean resourcesPresent = true;
            int modelAndTextureResources = 0;
            int animationResources = 0;
            int entitiesWithAnimationAliases = 0;
            for (var entry : entities.entrySet()) {
                var value = entry.getValue().getAsJsonObject();
                for (String field : new String[] {"model", "texture"}) {
                    String resource = value.get(field).getAsString();
                    String resourcePath = "assets/" + resource.replace(':', '/');
                    try (var asset = SelfTest.class.getClassLoader().getResourceAsStream(resourcePath)) {
                        resourcesPresent &= asset != null;
                    }
                    modelAndTextureResources++;
                }

                var aliases = value.getAsJsonObject("animation_aliases");
                if (aliases != null && !aliases.entrySet().isEmpty()) {
                    entitiesWithAnimationAliases++;
                }
                var animationFiles = value.getAsJsonArray("animation_files");
                if (animationFiles != null) {
                    for (var animation : animationFiles) {
                        String resource = animation.getAsString();
                        String resourcePath = "assets/" + resource.replace(':', '/');
                        try (var asset = SelfTest.class.getClassLoader().getResourceAsStream(resourcePath)) {
                            resourcesPresent &= asset != null;
                        }
                        animationResources++;
                    }
                }
            }
            check(modelAndTextureResources == entities.size() * 2 && resourcesPresent,
                "every Bedrock model, texture, and referenced animation file is packaged");
            check(animationResources >= entitiesWithAnimationAliases,
                "every entity with a resolved Bedrock animation alias references at least one animation file");
        }
    }

    private static void entityRegistrationChecks() throws Exception {
        Path idsPath = Path.of("..", "data", "identifiers.json");
        if (!Files.exists(idsPath)) idsPath = Path.of("data", "identifiers.json");
        JsonArray arr = JsonParser.parseString(Files.readString(idsPath)).getAsJsonObject().getAsJsonArray("entities");
        java.util.Set<String> catalog = new java.util.HashSet<>();
        for (var e : arr) catalog.add(e.getAsJsonObject().get("java_id").getAsString().split(":")[1]);
        java.util.Set<String> fields = new java.util.HashSet<>(java.util.Arrays.asList(EntityRegistrationIds.FIELDS));
        java.util.Set<String> gen = new java.util.HashSet<>(java.util.Arrays.asList(EntityRegistrationIds.GENERATED));
        check(catalog.size() == 281, "entity catalog has 281 unique ids (got " + catalog.size() + ")");
        check(gen.size() == 245, "generated entity registrations = 245 (got " + gen.size() + ")");
        check(Collections.disjoint(gen, fields), "generated ids do not overlap dedicated fields");
        boolean dedicatedSpirits = true;
        for (String spiritId : new String[] {"end_spirit", "fire_spirit", "ice_spirit", "lightning_spirit", "poison_spirit", "soul_spirit"}) {
            dedicatedSpirits &= fields.contains(spiritId) && !gen.contains(spiritId);
        }
        check(dedicatedSpirits, "all six source spirits use dedicated registrations rather than generic fallbacks");
        boolean dedicatedJavelins = true;
        for (String projectileId : new String[] {"thrown_copper_javelin", "thrown_diamond_javelin", "thrown_gold_javelin", "thrown_iron_javelin", "thrown_netherite_javelin", "thrown_poison_javelin", "thrown_stone_javelin", "thrown_wooden_javelin"}) {
            dedicatedJavelins &= fields.contains(projectileId) && !gen.contains(projectileId);
        }
        check(dedicatedJavelins, "all eight thrown javelin variants use dedicated projectile registrations");
        boolean dedicatedRocks = true;
        for (String rockId : new String[] {"rock_projectile", "ice_rock_projectile", "mesa_rock_projectile"}) {
            dedicatedRocks &= fields.contains(rockId) && !gen.contains(rockId);
        }
        check(dedicatedRocks, "normal, Ice and Mesa rock projectiles use dedicated runtime registrations");
        check(fields.contains("ender_bat") && fields.contains("ender_bat_projectile")
            && !gen.contains("ender_bat") && !gen.contains("ender_bat_projectile"),
            "Ender Bat and its projectile use dedicated entity registrations");
        boolean dedicatedBoats = true;
        for (String boatId : new String[] {"cactus_boat", "cactus_chest_boat", "end_spire_boat",
            "end_spire_chest_boat", "palm_boat", "palm_chest_boat", "umbral_end_spire_boat",
            "umbral_end_spire_chest_boat"}) {
            dedicatedBoats &= fields.contains(boatId) && !gen.contains(boatId);
        }
        check(dedicatedBoats, "all eight Core Craft boats use dedicated vehicle registrations");

        check(RockProjectileRules.GRAVITY == 0.03F
            && RockProjectileRules.LAUNCH_POWER == 1.5F
            && RockProjectileRules.ANGLE_OFFSET == 0.0F
            && RockProjectileRules.UNCERTAINTY == 0.0F
            && RockProjectileRules.OFFSET_Y == -0.1D
            && RockProjectileRules.KNOCKBACK
            && RockProjectileRules.REMOVE_ON_HIT,
            "rock projectiles preserve source gravity, launch power, offset, knockback and remove-on-hit values");
        check(RockProjectileRules.profileFor("rock_projectile").impactDamage() == 7.0F
            && RockProjectileRules.profileFor("ice_rock_projectile").impactDamage() == 12.0F
            && RockProjectileRules.profileFor("mesa_rock_projectile").impactDamage() == 7.0F,
            "normal, Ice and Mesa rock variants preserve their distinct source impact damage");
        boolean rockProfilesValid = true;
        for (String rockId : new String[] {"rock_projectile", "ice_rock_projectile", "mesa_rock_projectile"}) {
            CoreCraftEntityProfiles.Profile rockProfile = CoreCraftEntityProfiles.get(rockId);
            rockProfilesValid &= rockProfile.category().name().equals("MISC")
                && Math.abs(rockProfile.width() - 0.25F) < 0.001F
                && Math.abs(rockProfile.height() - 0.25F) < 0.001F;
        }
        check(rockProfilesValid, "all rock projectiles preserve the source MISC category and collision dimensions");
        boolean dedicatedWebProjectiles = true;
        for (String webId : WebProjectileRules.ENTITY_IDS) {
            dedicatedWebProjectiles &= fields.contains(webId) && !gen.contains(webId);
        }
        check(dedicatedWebProjectiles, "normal, Fire and Ice web projectiles use dedicated runtime registrations");
        check(WebProjectileRules.GRAVITY == 0.05F
            && WebProjectileRules.LAUNCH_POWER == 1.5F
            && WebProjectileRules.ANGLE_OFFSET == -20.0F
            && WebProjectileRules.UNCERTAINTY == 0.0F
            && WebProjectileRules.OFFSET_Y == -0.1D
            && WebProjectileRules.IMPACT_DAMAGE == 0.0F
            && !WebProjectileRules.KNOCKBACK
            && WebProjectileRules.REMOVE_ON_ENTITY_HIT
            && WebProjectileRules.STICK_IN_GROUND
            && WebProjectileRules.SHAKE_TIME_SECONDS == 0.35D
            && WebProjectileRules.SHAKE_TICKS == 7,
            "web projectiles preserve source launch, gravity, zero-damage, remove and stick-in-ground settings");
        boolean webProfilesValid = true;
        for (String webId : WebProjectileRules.ENTITY_IDS) {
            CoreCraftEntityProfiles.Profile webProfile = CoreCraftEntityProfiles.get(webId);
            webProfilesValid &= webProfile.category().name().equals("MISC")
                && Math.abs(webProfile.width() - 0.25F) < 0.001F
                && Math.abs(webProfile.height() - 0.25F) < 0.001F;
        }
        check(webProfilesValid, "all web projectile variants preserve source MISC category and collision dimensions");
        check(fields.contains(CoreCraftSnowballRules.ENTITY_ID) && !gen.contains(CoreCraftSnowballRules.ENTITY_ID),
            "custom snowball uses a dedicated projectile registration");
        check(CoreCraftSnowballRules.IMPACT_DAMAGE == 7.0F
            && CoreCraftSnowballRules.GRAVITY == 0.03F
            && CoreCraftSnowballRules.LAUNCH_POWER == 1.5F
            && CoreCraftSnowballRules.ANGLE_OFFSET == 0.0F
            && CoreCraftSnowballRules.UNCERTAINTY == 0.0F
            && CoreCraftSnowballRules.OFFSET_Y == -0.1D
            && CoreCraftSnowballRules.IMPACT_PARTICLE_COUNT == 12
            && CoreCraftSnowballRules.PARTICLES_ON_ENTITY_HIT
            && CoreCraftSnowballRules.PARTICLES_ON_BLOCK_HIT
            && CoreCraftSnowballRules.KNOCKBACK
            && CoreCraftSnowballRules.REMOVE_ON_HIT,
            "custom snowball preserves source damage, flight, hit-particle and removal values");
        CoreCraftEntityProfiles.Profile snowballProfile = CoreCraftEntityProfiles.get("snowball");
        check(snowballProfile.category().name().equals("MISC")
            && Math.abs(snowballProfile.width() - 0.25F) < 0.001F
            && Math.abs(snowballProfile.height() - 0.25F) < 0.001F,
            "custom snowball preserves source collision category and dimensions");
        check(fields.contains(BananaProjectileRules.ENTITY_ID) && !gen.contains(BananaProjectileRules.ENTITY_ID),
            "thrown banana uses a dedicated projectile registration");
        check(BananaProjectileRules.ITEM_ID.equals("banana")
            && BananaProjectileRules.IMPACT_DAMAGE == 3.0F
            && BananaProjectileRules.GRAVITY == 0.075F
            && BananaProjectileRules.LAUNCH_POWER == 0.5F
            && BananaProjectileRules.ANGLE_OFFSET == 0.0F
            && BananaProjectileRules.UNCERTAINTY == 0.0F
            && BananaProjectileRules.OFFSET_Y == -0.1D
            && BananaProjectileRules.KNOCKBACK
            && BananaProjectileRules.REMOVE_ON_HIT,
            "thrown banana preserves source item, damage, gravity, launch power, offset, knockback, and remove-on-hit rules");
        CoreCraftEntityProfiles.Profile bananaProfile = CoreCraftEntityProfiles.get("thrown_banana");
        check(bananaProfile.category().name().equals("MISC")
            && Math.abs(bananaProfile.width() - 0.25F) < 0.001F
            && Math.abs(bananaProfile.height() - 0.25F) < 0.001F,
            "thrown banana preserves source collision category and dimensions");
        check(JavelinRules.SOURCE_GRAVITY == 0.1F
            && JavelinRules.SOURCE_LAUNCH_POWER == 4.0F
            && JavelinRules.SOURCE_UNCERTAINTY == 1.0F
            && JavelinRules.SOURCE_LIQUID_INERTIA == 1.0D
            && JavelinRules.SOURCE_BOUNCE_IF_INVULNERABLE
            && JavelinRules.SOURCE_STOP_ON_HURT
            && !JavelinRules.SOURCE_MULTIPLE_TARGETS
            && JavelinRules.SOURCE_STICK_IN_GROUND,
            "javelin projectile preserves source gravity, launch power, uncertainty, liquid inertia, bounce, stop-on-hurt, single-target and stick-in-ground flags");
        check(JavelinRules.shouldBounce(true) && !JavelinRules.shouldBounce(false),
            "javelin projectile bounces only from invulnerable or shield-blocking targets");
        boolean javelinProfilesValid = true;
        String[] javelinIds = new String[] {"thrown_copper_javelin", "thrown_diamond_javelin", "thrown_gold_javelin", "thrown_iron_javelin", "thrown_netherite_javelin", "thrown_poison_javelin", "thrown_stone_javelin", "thrown_wooden_javelin"};
        String[] javelinItems = new String[] {"copper_javelin", "diamond_javelin", "golden_javelin", "iron_javelin", "netherite_javelin", "poison_javelin", "stone_javelin", "wooden_javelin"};
        float[] javelinDamage = new float[] {8.0F, 10.0F, 7.0F, 9.0F, 11.0F, 12.0F, 8.0F, 7.0F};
        for (int i = 0; i < javelinIds.length; i++) {
            JavelinRules.Profile profile = JavelinRules.profileFor(javelinIds[i]);
            javelinProfilesValid &= profile.itemId().equals(javelinItems[i])
                && profile.impactDamage() == javelinDamage[i];
        }
        check(javelinProfilesValid, "javelin entity variants render matching material items and source impact damage");
        boolean javelinEntityProfilesValid = true;
        for (String projectileId : new String[] {"thrown_copper_javelin", "thrown_diamond_javelin", "thrown_gold_javelin", "thrown_iron_javelin", "thrown_netherite_javelin", "thrown_poison_javelin", "thrown_stone_javelin", "thrown_wooden_javelin"}) {
            CoreCraftEntityProfiles.Profile entityProfile = CoreCraftEntityProfiles.get(projectileId);
            javelinEntityProfilesValid &= entityProfile.category().name().equals("MISC")
                && Math.abs(entityProfile.width() - 0.25F) < 0.001F
                && Math.abs(entityProfile.height() - 0.35F) < 0.001F;
        }
        check(javelinEntityProfilesValid, "all javelin entity profiles preserve source collision category and dimensions");
        check(SpiritMob.BASE_HEALTH == 15.0D
            && SpiritMob.BASE_MOVEMENT_SPEED == 0.1D
            && SpiritMob.BASE_FLYING_SPEED == 0.1D
            && SpiritMob.BASE_FOLLOW_RANGE == 1024.0D,
            "shared spirit class preserves source health, movement, flying speed, and follow range");
        check(SpiritMob.HOVER_INTERVAL_TICKS == 1
            && SpiritMob.HOVER_XZ_DISTANCE == 8
            && SpiritMob.HOVER_Y_DISTANCE == 8
            && SpiritMob.MIN_HOVER_HEIGHT == 1
            && SpiritMob.MAX_HOVER_HEIGHT == 4
            && SpiritMob.HOVER_Y_OFFSET == -1
            && SpiritMob.AVOID_WATER,
            "shared spirit hover goal preserves source interval, search bounds, vertical bias, and water avoidance");
        java.util.Set<String> registered = new java.util.HashSet<>(gen); registered.addAll(fields);
        check(catalog.stream().allMatch(registered::contains), "every catalog entity is registered (fields + generated)");
        check(registered.size() == gen.size() + fields.size(), "no duplicate registrations");
        System.out.println("  entity registration coverage: " + catalog.size() + " cataloged, " + gen.size() + " generated, " + fields.size() + " dedicated fields");
    }


    private static void bedrockDwellerChecks() {
        BedrockDwellerProfile villager = BedrockDwellerProfile.resolve(
            "corecraft:advanced_arctic_villager", Set.of()).orElse(null);
        check(villager != null
            && "village".equals(villager.dwellingType())
            && "inhabitant".equals(villager.role())
            && villager.canFindPoi() && villager.canMigrate()
            && villager.firstFoundingReward() == 5
            && villager.updateIntervalBase() == 60
            && villager.updateIntervalVariant() == 40
            && villager.preferredProfession() == null,
            "dweller resolver preserves the advanced villager root component");

        BedrockDwellerProfile armorer = BedrockDwellerProfile.resolve(
            "corecraft:advanced_arctic_villager", Set.of("armorer")).orElse(null);
        check(armorer != null && "inhabitant".equals(armorer.role())
            && "armorer".equals(armorer.preferredProfession()),
            "active villager profession group overrides dweller preferred_profession");

        BedrockDwellerProfile soldier = BedrockDwellerProfile.resolve(
            "corecraft:advanced_arctic_soldier", Set.of()).orElse(null);
        check(soldier != null && "inhabitant".equals(soldier.role())
            && soldier.canFindPoi() && soldier.canMigrate(),
            "dweller resolver preserves the advanced soldier root component");

        BedrockDwellerProfile inactiveGolem = BedrockDwellerProfile.resolve(
            "corecraft:arctic_iron_golem", Set.of()).orElse(null);
        BedrockDwellerProfile villageGolem = BedrockDwellerProfile.resolve(
            "corecraft:arctic_iron_golem", Set.of("minecraft:village_created")).orElse(null);
        check(inactiveGolem == null && villageGolem != null
            && "defender".equals(villageGolem.role())
            && !villageGolem.canFindPoi() && villageGolem.canMigrate()
            && villageGolem.firstFoundingReward() == 0,
            "village-created golem group supplies its defender dweller profile");

        BedrockDwellerProfile unknownGroup = BedrockDwellerProfile.resolve(
            "corecraft:advanced_arctic_villager", Set.of("corecraft:not_a_source_group")).orElse(null);
        check(unknownGroup != null && "inhabitant".equals(unknownGroup.role())
            && unknownGroup.preferredProfession() == null,
            "unknown active groups cannot fabricate or replace dweller data");
        check(BedrockDwellerProfile.resolve("corecraft:not_a_source_entity", Set.of()).isEmpty(),
            "entities without a source dweller component remain unsupported");
    }

}
