package games.brennan.adventureitemstats.mixin;

import games.brennan.adventureitemstats.internal.DurabilityRoller;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.SmithingRecipeInput;
import net.minecraft.world.item.crafting.SmithingTransformRecipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Keeps a rolled max durability's quality through a smithing upgrade.
 *
 * <p>Vanilla copies the base item's changed components onto the result, so a diamond sword rolled
 * at 1600 would become a netherite sword with 1600 max durability: less than a plain netherite
 * sword's 2031. This scales the result to the same multiple of its own vanilla max instead.
 * Damage taken is left as vanilla copies it. Items with their vanilla max are untouched.</p>
 */
@Mixin(SmithingTransformRecipe.class)
public abstract class SmithingTransformRecipeMixin {

    @Inject(
        method = "assemble(Lnet/minecraft/world/item/crafting/SmithingRecipeInput;Lnet/minecraft/core/HolderLookup$Provider;)Lnet/minecraft/world/item/ItemStack;",
        at = @At("RETURN")
    )
    private void adventureitemstats$keepDurabilityRoll(
            SmithingRecipeInput input, HolderLookup.Provider registries,
            CallbackInfoReturnable<ItemStack> cir) {
        ItemStack result = cir.getReturnValue();
        if (result == null || result.isEmpty()) return;

        ItemStack base = input.base();
        int baseVanilla = base.getItem().components().getOrDefault(DataComponents.MAX_DAMAGE, 0);
        int resultVanilla = result.getItem().components().getOrDefault(DataComponents.MAX_DAMAGE, 0);
        int baseMax = base.getMaxDamage();
        if (baseVanilla <= 0 || resultVanilla <= 0 || baseMax == baseVanilla) return;
        // The recipe set a max of its own: leave it.
        if (result.getMaxDamage() != baseMax) return;

        result.set(DataComponents.MAX_DAMAGE,
            Math.max(1, DurabilityRoller.rescale(baseMax, baseVanilla, resultVanilla)));
    }
}
