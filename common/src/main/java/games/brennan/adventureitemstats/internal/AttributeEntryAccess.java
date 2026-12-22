package games.brennan.adventureitemstats.internal;

import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.component.ItemAttributeModifiers;

import java.util.Map;

/**
 * {@link SmithingStatsCarry.Access} for vanilla attribute-modifier entries. A stat is its
 * attribute plus modifier id, which vanilla keeps the same across an item's material tiers
 * (a diamond and a netherite sword both use {@code minecraft:base_attack_damage}).
 */
public final class AttributeEntryAccess implements SmithingStatsCarry.Access<ItemAttributeModifiers.Entry> {

    public static final AttributeEntryAccess INSTANCE = new AttributeEntryAccess();

    private AttributeEntryAccess() {}

    @Override
    public Object key(ItemAttributeModifiers.Entry entry) {
        return Map.entry(entry.attribute(), entry.modifier().id());
    }

    @Override
    public double amount(ItemAttributeModifiers.Entry entry) {
        return entry.modifier().amount();
    }

    @Override
    public ItemAttributeModifiers.Entry withAmount(ItemAttributeModifiers.Entry entry, double amount) {
        AttributeModifier modifier = entry.modifier();
        return new ItemAttributeModifiers.Entry(entry.attribute(),
            new AttributeModifier(modifier.id(), amount, modifier.operation()), entry.slot());
    }
}
