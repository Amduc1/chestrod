package dev.chestrod;

import net.minecraft.client.item.TooltipContext;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.List;

public class ChestItem extends Item {
    public ChestItem(Settings settings) { super(settings); }

    @Override
    public ActionResult useOnBlock(ItemUsageContext ctx) {
        World world = ctx.getWorld();
        Vec3d pos = Vec3d.ofBottomCenter(ctx.getBlockPos().offset(ctx.getSide()));
        ChestEntity chest = new ChestEntity(ChestRod.CHEST, world);
        chest.refreshPositionAndAngles(pos.x, pos.y, pos.z, ctx.getPlayerYaw() + 180f, 0f);
        if (!world.isSpaceEmpty(chest)) return ActionResult.FAIL;
        if (!world.isClient) {
            chest.load(RodItem.read(ctx.getStack()));
            world.spawnEntity(chest);
            ctx.getStack().decrement(1);
        }
        return ActionResult.success(world.isClient);
    }

    @Override
    public void appendTooltip(ItemStack stack, World world, List<Text> tooltip, TooltipContext context) {
        long used = RodItem.read(stack).stream().filter(s -> !s.isEmpty()).count();
        tooltip.add(Text.translatable("tooltip.chestrod.slots", used, RodItem.SIZE).formatted(Formatting.GRAY));
    }
}
