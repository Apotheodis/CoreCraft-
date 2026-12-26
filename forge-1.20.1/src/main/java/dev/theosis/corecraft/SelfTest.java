package dev.theosis.corecraft;

import com.google.gson.JsonParser;
import dev.theosis.corecraft.config.CoreCraftConfig;
import dev.theosis.corecraft.data.IdentifiersSchema;
import dev.theosis.corecraft.systems.PortalLogic;
import dev.theosis.corecraft.systems.SoldierRules;
import dev.theosis.corecraft.systems.VillagerTradeSystem;
import net.minecraft.core.BlockPos;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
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
        identifierChecks(args.length > 0 ? Path.of(args[0]) : Path.of("..", "data", "identifiers.json"));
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
        List<String> none = List.of();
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
}
