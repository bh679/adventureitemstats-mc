package games.brennan.adventureitemstats.internal;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Pure math for carrying a rolled item's stats through a smithing upgrade.
 *
 * <p>The result starts from the upgraded item's own default modifiers. Each one gets the
 * amount the roll moved the same stat on the base item ({@code rolled - baseDefault}), so a
 * diamond sword rolled two points above plain diamond becomes a netherite sword two points
 * above plain netherite. Stats are matched by key (attribute + modifier id). Netherite stats
 * the base item never had, such as knockback resistance, keep their default. Base modifiers
 * that are not one of either item's defaults (another mod's additions) are kept as they are.</p>
 *
 * <p>Minecraft-free so it is directly JUnit-testable; {@code SmithingTransformRecipeMixin}
 * supplies the modifier lists and the {@link Access} that reads and rebuilds them.</p>
 */
public final class SmithingStatsCarry {

    private SmithingStatsCarry() {}

    /** How to read and rebuild one modifier entry. */
    public interface Access<E> {
        /** What identifies the stat: equal keys mean the same stat on both items. */
        Object key(E entry);

        double amount(E entry);

        /** A copy of {@code entry} with a new amount; never mutates {@code entry}. */
        E withAmount(E entry, double amount);
    }

    /**
     * The upgraded item's modifiers.
     *
     * @param baseRolled    the base stack's stored (rolled) modifiers
     * @param baseDefault   the base item's default modifiers
     * @param resultDefault the result item's default modifiers
     * @return a new list: the result's defaults with each roll's gap added, then the base's
     *         extra modifiers in their original order
     */
    public static <E> List<E> carry(List<E> baseRolled, List<E> baseDefault,
                                    List<E> resultDefault, Access<E> access) {
        Map<Object, Double> defaults = amountsByKey(baseDefault, access);
        Map<Object, Double> rolled = amountsByKey(baseRolled, access);
        Set<Object> resultKeys = new HashSet<>();

        List<E> carried = new ArrayList<>(resultDefault.size() + baseRolled.size());
        for (E entry : resultDefault) {
            Object key = access.key(entry);
            resultKeys.add(key);
            Double rolledAmount = rolled.get(key);
            if (rolledAmount == null) {
                carried.add(entry);
                continue;
            }
            double gap = rolledAmount - defaults.getOrDefault(key, 0.0);
            carried.add(access.withAmount(entry, access.amount(entry) + gap));
        }
        for (E entry : baseRolled) {
            Object key = access.key(entry);
            if (!defaults.containsKey(key) && !resultKeys.contains(key)) carried.add(entry);
        }
        return carried;
    }

    private static <E> Map<Object, Double> amountsByKey(List<E> entries, Access<E> access) {
        Map<Object, Double> byKey = new LinkedHashMap<>();
        for (E entry : entries) byKey.putIfAbsent(access.key(entry), access.amount(entry));
        return byKey;
    }
}
