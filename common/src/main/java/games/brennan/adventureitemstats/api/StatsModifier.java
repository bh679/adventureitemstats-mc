package games.brennan.adventureitemstats.api;

import games.brennan.adventureitemstats.internal.DurabilityRoller;
import games.brennan.adventureitemstats.internal.RangedDamage;
import games.brennan.adventureitemstats.internal.StatsRoller;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Public entry point for the Adventure Item Stats mod.
 *
 * <p>Other mods that have their own loot system can depend on this
 * mod and call {@link #applyStats(ItemStack, RandomSource)} on
 * freshly-rolled items. Naturally-spawned items are already routed
 * through this method by the bundled
 * {@link games.brennan.adventureitemstats.mixin.LootTableMixin}.</p>
 *
 * <p>Applies a Gaussian-distributed multiplier to the stack's
 * <em>effective</em> attack damage, attack speed, armor, armor
 * toughness and, on bows and crossbows, Ranged Damage, writing the
 * rolled modifier amounts back to the {@code ATTRIBUTE_MODIFIERS} data
 * component. Items without any of the target attributes are no-ops.</p>
 */
public final class StatsModifier {

    // Player-class attribute base values that vanilla MC adds on top of the
    // item's modifier amount. We scale the *effective* (player base + modifier)
    // value so σ=0.20 means ±20% on what the player feels in combat, not on
    // the raw modifier amount.
    private static final double PLAYER_BASE_ATTACK_DAMAGE = 1.0;
    private static final double PLAYER_BASE_ATTACK_SPEED  = 4.0;

    private StatsModifier() {}

    /**
     * Apply rolled stats to {@code stack}. See {@link StatsRoller} for
     * the two-axis distribution model.
     *
     * <p>No idempotency marker yet — the mixin fires once per vanilla
     * loot generation, so double-rolling only happens if a mod routes
     * already-rolled stacks back through {@code LootTable.getRandomItems}.
     * That risk is bounded by the σ clamp and will be eliminated in v0.3
     * via a CustomData marker.</p>
     */
    public static void applyStats(ItemStack stack, RandomSource rng) {
        applyStats(stack, rng, 0.0);
    }

    /**
     * As {@link #applyStats(ItemStack, RandomSource)}, but additionally adds a
     * flat {@code primaryStatBonus} to the stack's <em>primary</em> combat stat
     * after the multiplicative roll: attack damage for weapons, armor for armor
     * pieces, Ranged Damage for bows and crossbows. Attack speed and armor
     * toughness keep their rolled values.
     *
     * <p>The bonus is a deliberate, caller-supplied amount (e.g. a difficulty /
     * progression scalar), so unlike the σ roll it is <strong>not</strong>
     * clamped. Pass {@code 0.0} for the plain rolled behaviour.</p>
     */
    public static void applyStats(ItemStack stack, RandomSource rng, double primaryStatBonus) {
        apply(stack, primaryStatBonus,
            (hasWeapon, hasArmor) -> StatsRoller.sample(rng, hasWeapon, hasArmor, StatsRoller.SIGMA));
    }

    /**
     * As {@link #applyStats(ItemStack, RandomSource, double)}, but every stat AIS
     * varies — attack damage, attack speed, armor, armor toughness and Ranged
     * Damage — takes the same fixed {@code factor} instead of a random roll. The
     * factor is a multiplier on the <em>effective</em> value, clamped to
     * [{@link StatsRoller#MIN_FACTOR}, {@link StatsRoller#MAX_FACTOR}] like a rolled
     * one, so {@code 1.5} reproduces the best possible roll. {@code primaryStatBonus}
     * lands on the primary stat exactly as in {@code applyStats}.
     *
     * <p>For callers that pick a quality themselves — e.g. a "lucky" drop that
     * should land in a chosen band rather than anywhere on the bell curve. Consumes
     * no randomness.</p>
     */
    public static void applyStatsAtFactor(ItemStack stack, double factor, double primaryStatBonus) {
        StatsRoller.Factors fixed = fixedFactors(factor);
        apply(stack, primaryStatBonus, (hasWeapon, hasArmor) -> fixed);
    }

    /** Pure: the same clamped {@code factor} on every stat. Package-visible for unit testing. */
    static StatsRoller.Factors fixedFactors(double factor) {
        double f = StatsRoller.clampFactor(factor);
        return new StatsRoller.Factors(f, f, f, f);
    }

    /** Picks the factors once the stack's stat groups are known. */
    @FunctionalInterface
    private interface FactorSource {
        StatsRoller.Factors factors(boolean hasWeapon, boolean hasArmor);
    }

    private static void apply(ItemStack stack, double primaryStatBonus, FactorSource source) {
        ItemAttributeModifiers current = stack.getOrDefault(
            DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
        List<ItemAttributeModifiers.Entry> entries = current.modifiers();
        // Armor items don't store their modifiers in the ATTRIBUTE_MODIFIERS
        // data component — they expose them via Item.getDefaultAttributeModifiers().
        // Fall back to that when the component is empty so armor stacks roll too.
        if (entries.isEmpty()) {
            current = stack.getItem().getDefaultAttributeModifiers();
            entries = current.modifiers();
        }
        // Loaders that can't give bows and crossbows a default stat start them here.
        Optional<? extends Holder<Attribute>> rangedDamage = RangedDamage.holder();
        if (rangedDamage.isPresent() && RangedDamage.isRangedWeapon(stack.getItem())) {
            current = RangedDamage.withBase(current, rangedDamage.get(), stack.getItem());
            entries = current.modifiers();
        }
        if (entries.isEmpty()) return;
        Attribute ranged = rangedDamage.<Attribute>map(Holder::value).orElse(null);

        boolean hasWeapon = false, hasArmor = false;
        for (ItemAttributeModifiers.Entry entry : entries) {
            Attribute attr = entry.attribute().value();
            if (attr == Attributes.ATTACK_DAMAGE.value() || attr == Attributes.ATTACK_SPEED.value() || attr == ranged) {
                hasWeapon = true;
            } else if (attr == Attributes.ARMOR.value() || attr == Attributes.ARMOR_TOUGHNESS.value()) {
                hasArmor = true;
            }
        }
        if (!hasWeapon && !hasArmor) return;

        StatsRoller.Factors factors = source.factors(hasWeapon, hasArmor);

        List<ItemAttributeModifiers.Entry> rebuilt = new ArrayList<>(entries.size());
        for (ItemAttributeModifiers.Entry entry : entries) {
            Attribute attr = entry.attribute().value();
            Double factor = attr == ranged ? Double.valueOf(factors.damage()) : factorFor(attr, factors);
            if (factor == null) {
                rebuilt.add(entry);
                continue;
            }
            AttributeModifier original = entry.modifier();
            double playerBase = playerBaseFor(attr);
            // Flat progression bonus lands on the primary combat stat only
            // (attack damage / armor / Ranged Damage); attack speed + toughness
            // keep their rolled values. Added after the roll, intentionally un-clamped.
            boolean primaryStat = attr == Attributes.ATTACK_DAMAGE.value()
                    || attr == Attributes.ARMOR.value()
                    || attr == ranged;
            double newAmount = finalAmount(playerBase, original.amount(), factor,
                    primaryStatBonus, primaryStat);
            AttributeModifier rolled = new AttributeModifier(
                original.id(),
                newAmount,
                original.operation()
            );
            rebuilt.add(new ItemAttributeModifiers.Entry(entry.attribute(), rolled, entry.slot()));
        }

        stack.set(DataComponents.ATTRIBUTE_MODIFIERS,
            new ItemAttributeModifiers(rebuilt, current.showInTooltip()));
    }

    /**
     * Rolls {@code stack}'s max durability, uniform between its item's vanilla max and
     * {@code maxFactor} times that, inclusive: never below vanilla. Wear keeps its
     * percentage, so a half-worn item stays half-worn.
     *
     * <p>Separate from {@code applyStats}, and not part of AIS's own loot hook: the caller
     * decides how far durability may go (e.g. from a difficulty / progression scalar).
     * A no-op when {@code maxFactor} is 1 or below, on items without durability, and on a
     * stack whose max already differs from its item's, so repeat calls can't compound.</p>
     */
    public static void applyMaxDurability(ItemStack stack, RandomSource rng, double maxFactor) {
        if (stack.isEmpty() || !stack.isDamageableItem()) return;
        int vanilla = stack.getItem().components().getOrDefault(DataComponents.MAX_DAMAGE, 0);
        if (vanilla <= 0 || stack.getMaxDamage() != vanilla) return;
        int rolled = DurabilityRoller.roll(rng, vanilla, maxFactor);
        if (rolled == vanilla) return;
        int damage = stack.getDamageValue();
        stack.set(DataComponents.MAX_DAMAGE, rolled);
        if (damage > 0) stack.setDamageValue(DurabilityRoller.rescaleDamage(damage, vanilla, rolled));
    }

    /** The Ranged Damage attribute, or empty before registration. */
    public static Optional<? extends Holder<Attribute>> rangedDamageAttribute() {
        return RangedDamage.holder();
    }

    /** What a full-power shot from {@code stack} deals, or 0 if it isn't a bow or crossbow. */
    public static double rangedDamage(ItemStack stack) {
        return RangedDamage.of(stack);
    }

    /**
     * Pure: the final attribute-modifier amount for one rolled attribute.
     * {@code (playerBase + originalAmount) * factor} is the rolled effective
     * value; subtracting {@code playerBase} converts it back to a modifier
     * amount. For a {@code primaryStat} (attack damage / armor) the flat
     * {@code primaryStatBonus} is then added on top, un-clamped. Package-visible
     * for unit testing.
     */
    static double finalAmount(double playerBase, double originalAmount, double factor,
                              double primaryStatBonus, boolean primaryStat) {
        double newAmount = (playerBase + originalAmount) * factor - playerBase;
        return primaryStat ? newAmount + primaryStatBonus : newAmount;
    }

    private static Double factorFor(Attribute attr, StatsRoller.Factors factors) {
        if (attr == Attributes.ATTACK_DAMAGE.value())    return factors.damage();
        if (attr == Attributes.ATTACK_SPEED.value())     return factors.speed();
        if (attr == Attributes.ARMOR.value())            return factors.armor();
        if (attr == Attributes.ARMOR_TOUGHNESS.value())  return factors.toughness();
        return null;
    }

    private static double playerBaseFor(Attribute attr) {
        if (attr == Attributes.ATTACK_DAMAGE.value()) return PLAYER_BASE_ATTACK_DAMAGE;
        if (attr == Attributes.ATTACK_SPEED.value())  return PLAYER_BASE_ATTACK_SPEED;
        return 0.0;
    }
}
