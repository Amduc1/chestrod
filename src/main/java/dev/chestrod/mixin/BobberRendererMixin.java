package dev.chestrod.mixin;

import dev.chestrod.ChestRod;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(net.minecraft.client.render.entity.FishingBobberEntityRenderer.class)
public class BobberRendererMixin {
    // наша удочка тоже считается удочкой
    @Redirect(method = "render(Lnet/minecraft/entity/projectile/FishingBobberEntity;FFLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/item/ItemStack;isOf(Lnet/minecraft/item/Item;)Z"))
    private boolean chestrod$isRod(ItemStack stack, Item item) {
        return stack.isOf(item) || (item == Items.FISHING_ROD && stack.isOf(ChestRod.ROD));
    }
}
