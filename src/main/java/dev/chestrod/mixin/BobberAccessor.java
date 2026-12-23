package dev.chestrod.mixin;

import net.minecraft.entity.projectile.FishingBobberEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(FishingBobberEntity.class)
public interface BobberAccessor {
    @Accessor("waitCountdown") void chestrod$setWait(int ticks);
    @Accessor("hookCountdown") int chestrod$getHook();
}
