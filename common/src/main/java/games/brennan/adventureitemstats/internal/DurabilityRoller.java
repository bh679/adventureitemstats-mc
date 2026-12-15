package games.brennan.adventureitemstats.internal;

import net.minecraft.util.RandomSource;

/**
 * Pure maths for rolled max durability: uniform between the item's vanilla max and a
 * caller-chosen multiple of it, so a roll is never worse than vanilla.
 *
 * <p>Almost Minecraft-free (only {@link RandomSource}), like {@link StatsRoller}, so it is
 * directly JUnit-testable.</p>
 */
public final class DurabilityRoller {

    private DurabilityRoller() {}

    /** The highest max durability a roll can reach; {@code vanillaMax} when {@code maxFactor} isn't above 1. */
    public static int ceiling(int vanillaMax, double maxFactor) {
        if (vanillaMax <= 0 || !Double.isFinite(maxFactor) || maxFactor <= 1.0) return vanillaMax;
        // One below MAX_VALUE so the inclusive span in roll() can't overflow.
        return (int) Math.min(Integer.MAX_VALUE - 1L, Math.round(vanillaMax * maxFactor));
    }

    /**
     * A max durability, uniform over [{@code vanillaMax}, {@link #ceiling}] inclusive. Consumes no
     * randomness when there is no room to roll.
     */
    public static int roll(RandomSource rng, int vanillaMax, double maxFactor) {
        int span = ceiling(vanillaMax, maxFactor) - vanillaMax;
        return span <= 0 ? vanillaMax : vanillaMax + rng.nextInt(span + 1);
    }

    /** {@code value} out of {@code fromMax}, as the same share of {@code toMax}. */
    public static int rescale(int value, int fromMax, int toMax) {
        if (fromMax <= 0) return value;
        return (int) Math.min(Integer.MAX_VALUE, Math.round((double) value * toMax / fromMax));
    }

    /** Damage carried over to a new max at the same share of wear; a usable item stays usable. */
    public static int rescaleDamage(int damage, int fromMax, int toMax) {
        if (damage <= 0) return 0;
        return Math.min(rescale(damage, fromMax, toMax), Math.max(0, toMax - 1));
    }
}
