package games.brennan.adventureitemstats.internal;

import net.minecraft.util.RandomSource;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DurabilityRollerTest {

    private static final int DIAMOND = 1561;
    private static final int NETHERITE = 2031;

    @Test
    void ceilingIsTheMultipleOfVanilla() {
        assertEquals(1873, DurabilityRoller.ceiling(DIAMOND, 1.2));
        assertEquals(4683, DurabilityRoller.ceiling(DIAMOND, 3.0));
    }

    @Test
    void factorAtOrBelowOneKeepsVanilla() {
        RandomSource rng = RandomSource.create(1);
        for (double f : new double[] {1.0, 0.5, 0.0, -2.0, Double.NaN, Double.POSITIVE_INFINITY}) {
            assertEquals(DIAMOND, DurabilityRoller.roll(rng, DIAMOND, f));
        }
        // ...and drew nothing from the stream.
        assertEquals(RandomSource.create(1).nextLong(), rng.nextLong());
    }

    @Test
    void rollCoversTheWholeRangeAndNothingOutsideIt() {
        RandomSource rng = RandomSource.create(42);
        int min = Integer.MAX_VALUE, max = 0;
        double sum = 0;
        int n = 20_000;
        for (int i = 0; i < n; i++) {
            int v = DurabilityRoller.roll(rng, 100, 2.0);
            min = Math.min(min, v);
            max = Math.max(max, v);
            sum += v;
        }
        assertEquals(100, min);
        assertEquals(200, max);
        assertEquals(150.0, sum / n, 1.5);
    }

    @Test
    void hugeFactorDoesNotOverflow() {
        RandomSource rng = RandomSource.create(7);
        for (int i = 0; i < 100; i++) {
            assertTrue(DurabilityRoller.roll(rng, DIAMOND, 1.0e12) >= DIAMOND);
        }
    }

    @Test
    void wearKeepsItsShare() {
        assertEquals(0, DurabilityRoller.rescaleDamage(0, 100, 250));
        assertEquals(125, DurabilityRoller.rescaleDamage(50, 100, 250));
        // One use left never rounds up to broken.
        assertTrue(DurabilityRoller.rescaleDamage(99, 100, 101) < 101);
    }

    @Test
    void upgradeKeepsTheRollsMultiple() {
        assertEquals(NETHERITE, DurabilityRoller.rescale(DIAMOND, DIAMOND, NETHERITE));
        assertEquals(NETHERITE * 2, DurabilityRoller.rescale(DIAMOND * 2, DIAMOND, NETHERITE));
        assertTrue(DurabilityRoller.rescale(DIAMOND + 1, DIAMOND, NETHERITE) >= NETHERITE);
    }
}
