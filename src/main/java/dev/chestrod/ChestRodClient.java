package dev.chestrod;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.item.ModelPredicateProviderRegistry;

public class ChestRodClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        EntityRendererRegistry.register(ChestRod.CHEST, ChestRenderer::new);
        ModelPredicateProviderRegistry.register(ChestRod.ROD, ChestRod.id("cast"), (stack, world, entity, seed) -> {
            if (!(entity instanceof net.minecraft.entity.player.PlayerEntity p) || p.fishHook == null) return 0f;
            boolean main = p.getMainHandStack() == stack;
            boolean off = p.getOffHandStack() == stack && !p.getMainHandStack().isOf(ChestRod.ROD);
            return main || off ? 1f : 0f;
        });
    }
}
