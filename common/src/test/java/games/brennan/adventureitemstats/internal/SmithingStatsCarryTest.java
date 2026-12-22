package games.brennan.adventureitemstats.internal;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Pure-logic tests for {@link SmithingStatsCarry#carry}: a smithing upgrade starts from the
 * result item's own stats and adds the gap the base item's roll left over its own defaults.
 * Amounts are raw modifier amounts, as stored on the item.
 */
class SmithingStatsCarryTest {

    private static final double EPS = 1e-9;

    private record Mod(String key, double amount) {}

    private static final SmithingStatsCarry.Access<Mod> ACCESS = new SmithingStatsCarry.Access<>() {
        @Override public Object key(Mod entry) { return entry.key(); }
        @Override public double amount(Mod entry) { return entry.amount(); }
        @Override public Mod withAmount(Mod entry, double amount) { return new Mod(entry.key(), amount); }
    };

    private static final String DAMAGE = "attack_damage|base_attack_damage";
    private static final String SPEED = "attack_speed|base_attack_speed";
    private static final String ARMOR = "armor|armor.chestplate";
    private static final String TOUGHNESS = "armor_toughness|armor.chestplate";
    private static final String KNOCKBACK = "knockback_resistance|armor.chestplate";

    private static final List<Mod> DIAMOND_SWORD = List.of(new Mod(DAMAGE, 6.0), new Mod(SPEED, -2.4));
    private static final List<Mod> NETHERITE_SWORD = List.of(new Mod(DAMAGE, 7.0), new Mod(SPEED, -2.4));
    private static final List<Mod> DIAMOND_CHEST = List.of(new Mod(ARMOR, 8.0), new Mod(TOUGHNESS, 2.0));
    private static final List<Mod> NETHERITE_CHEST =
        List.of(new Mod(ARMOR, 8.0), new Mod(TOUGHNESS, 3.0), new Mod(KNOCKBACK, 0.1));

    private static void assertMods(List<Mod> expected, List<Mod> actual) {
        assertEquals(expected.size(), actual.size(), "entries: " + actual);
        for (int i = 0; i < expected.size(); i++) {
            assertEquals(expected.get(i).key(), actual.get(i).key());
            assertEquals(expected.get(i).amount(), actual.get(i).amount(), EPS, expected.get(i).key());
        }
    }

    @Test
    void sword_keepsTheRollsGapOverNetherite() {
        List<Mod> rolled = List.of(new Mod(DAMAGE, 8.0), new Mod(SPEED, -2.0));
        List<Mod> result = SmithingStatsCarry.carry(rolled, DIAMOND_SWORD, NETHERITE_SWORD, ACCESS);
        assertMods(List.of(new Mod(DAMAGE, 9.0), new Mod(SPEED, -2.0)), result);
    }

    @Test
    void armor_gainsNetheriteToughnessAndKnockback() {
        List<Mod> rolled = List.of(new Mod(ARMOR, 9.5), new Mod(TOUGHNESS, 2.4));
        List<Mod> result = SmithingStatsCarry.carry(rolled, DIAMOND_CHEST, NETHERITE_CHEST, ACCESS);
        assertMods(List.of(new Mod(ARMOR, 9.5), new Mod(TOUGHNESS, 3.4), new Mod(KNOCKBACK, 0.1)), result);
    }

    @Test
    void badRoll_staysTheSameAmountBelowNetherite() {
        List<Mod> rolled = List.of(new Mod(DAMAGE, 3.0), new Mod(SPEED, -2.4));
        List<Mod> result = SmithingStatsCarry.carry(rolled, DIAMOND_SWORD, NETHERITE_SWORD, ACCESS);
        assertMods(List.of(new Mod(DAMAGE, 4.0), new Mod(SPEED, -2.4)), result);
    }

    @Test
    void otherModsModifiers_areKeptUnchanged() {
        Mod extra = new Mod("luck|some_mod:charm", 1.5);
        List<Mod> rolled = List.of(new Mod(DAMAGE, 8.0), extra, new Mod(SPEED, -2.4));
        List<Mod> result = SmithingStatsCarry.carry(rolled, DIAMOND_SWORD, NETHERITE_SWORD, ACCESS);
        assertMods(List.of(new Mod(DAMAGE, 9.0), new Mod(SPEED, -2.4), extra), result);
    }

    @Test
    void unrolledStoredStats_giveExactlyNetheritesDefaults() {
        List<Mod> result = SmithingStatsCarry.carry(DIAMOND_SWORD, DIAMOND_SWORD, NETHERITE_SWORD, ACCESS);
        assertMods(NETHERITE_SWORD, result);
    }

    @Test
    void statMissingFromTheRoll_takesTheResultsDefault() {
        List<Mod> rolled = List.of(new Mod(DAMAGE, 8.0));
        List<Mod> result = SmithingStatsCarry.carry(rolled, DIAMOND_SWORD, NETHERITE_SWORD, ACCESS);
        assertMods(List.of(new Mod(DAMAGE, 9.0), new Mod(SPEED, -2.4)), result);
    }

    @Test
    void addedStatThatTheResultAlsoHas_isNotDoubled() {
        List<Mod> rolled = List.of(new Mod(ARMOR, 8.0), new Mod(TOUGHNESS, 2.0), new Mod(KNOCKBACK, 0.05));
        List<Mod> result = SmithingStatsCarry.carry(rolled, DIAMOND_CHEST, NETHERITE_CHEST, ACCESS);
        assertMods(List.of(new Mod(ARMOR, 8.0), new Mod(TOUGHNESS, 3.0), new Mod(KNOCKBACK, 0.15)), result);
    }
}
