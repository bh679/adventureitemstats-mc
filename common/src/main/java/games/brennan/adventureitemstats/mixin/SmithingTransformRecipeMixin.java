package games.brennan.adventureitemstats.mixin;

import games.brennan.adventureitemstats.internal.AttributeEntryAccess;
import games.brennan.adventureitemstats.internal.DurabilityRoller;
import games.brennan.adventureitemstats.internal.SmithingStatsCarry;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.crafting.SmithingRecipeInput;
import net.minecraft.world.item.crafting.SmithingTransformRecipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;
import java.util.Optional;

/**
 * Keeps a rolled item's quality through a smithing upgrade.
 *
 * <p>Vanilla copies the base item's changed components onto the result, so a rolled diamond
 * sword would become a netherite sword with the diamond's stats and max durability: no better
 * than before, and worse than a plain netherite sword. This rebuilds both from the result's own
 * vanilla values:</p>
 * <ul>
 *   <li><b>Max durability</b> becomes the same multiple of the result's vanilla max. Damage
 *       taken is left as vanilla copies it.</li>
 *   <li><b>Attack damage, speed, armor, toughness</b> start from the result's default modifiers
 *       plus the gap the roll left over the base item's defaults (see
 *       {@link SmithingStatsCarry}), so netherite's own gain and its knockback resistance
 *       arrive too.</li>
 * </ul>
 * <p>Items with their vanilla values are untouched, as is anything the recipe set itself.</p>
 */
@Mixin(SmithingTransformRecipe.class)
public abstract class SmithingTransformRecipeMixin {

    @Inject(
        method = "assemble(Lnet/minecraft/world/item/crafting/SmithingRecipeInput;Lnet/minecraft/core/HolderLookup$Provider;)Lnet/minecraft/world/item/ItemStack;",
        at = @At("RETURN")
    )
    private void adventureitemstats$keepRoll(
            SmithingRecipeInput input, HolderLookup.Provider registries,
            CallbackInfoReturnable<ItemStack> cir) {
        ItemStack result = cir.getReturnValue();
        if (result == null || result.isEmpty()) return;
        ItemStack base = input.base();
        adventureitemstats$keepDurabilityRoll(base, result);
        adventureitemstats$keepStatRoll(base, result);
    }

    @Unique
    private static void adventureitemstats$keepDurabilityRoll(ItemStack base, ItemStack result) {
        int baseVanilla = base.getItem().components().getOrDefault(DataComponents.MAX_DAMAGE, 0);
        int resultVanilla = result.getItem().components().getOrDefault(DataComponents.MAX_DAMAGE, 0);
        int baseMax = base.getMaxDamage();
        if (baseVanilla <= 0 || resultVanilla <= 0 || baseMax == baseVanilla) return;
        // The recipe set a max of its own: leave it.
        if (result.getMaxDamage() != baseMax) return;

        result.set(DataComponents.MAX_DAMAGE,
            Math.max(1, DurabilityRoller.rescale(baseMax, baseVanilla, resultVanilla)));
    }

    @Unique
    private static void adventureitemstats$keepStatRoll(ItemStack base, ItemStack result) {
        // Only a stack whose own data holds modifiers (a roll) needs this; the patch entry is
        // null when absent and empty when removed.
        Optional<? extends ItemAttributeModifiers> stored =
            base.getComponentsPatch().get(DataComponents.ATTRIBUTE_MODIFIERS);
        if (stored == null || stored.isEmpty()) return;
        ItemAttributeModifiers rolled = stored.get();
        // The recipe set modifiers of its own: leave them.
        if (!rolled.equals(result.get(DataComponents.ATTRIBUTE_MODIFIERS))) return;

        List<ItemAttributeModifiers.Entry> carried = SmithingStatsCarry.carry(
            rolled.modifiers(),
            adventureitemstats$defaults(base.getItem()).modifiers(),
            adventureitemstats$defaults(result.getItem()).modifiers(),
            AttributeEntryAccess.INSTANCE);
        result.set(DataComponents.ATTRIBUTE_MODIFIERS,
            new ItemAttributeModifiers(carried, rolled.showInTooltip()));
    }

    /** An item's default modifiers; armor exposes its through {@code getDefaultAttributeModifiers}. */
    @Unique
    @SuppressWarnings("deprecation")
    private static ItemAttributeModifiers adventureitemstats$defaults(Item item) {
        ItemAttributeModifiers fromComponents =
            item.components().getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
        return fromComponents.modifiers().isEmpty() ? item.getDefaultAttributeModifiers() : fromComponents;
    }
}
