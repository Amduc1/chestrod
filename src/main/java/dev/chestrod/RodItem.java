package dev.chestrod;

import dev.chestrod.mixin.BobberAccessor;
import net.minecraft.client.item.TooltipContext;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.FishingBobberEntity;
import net.minecraft.inventory.Inventories;
import net.minecraft.inventory.StackReference;
import net.minecraft.item.FishingRodItem;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.slot.Slot;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ClickType;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.collection.DefaultedList;
import net.minecraft.world.World;

import java.util.List;

public class RodItem extends FishingRodItem {
    public static final int SIZE = 27;

    public RodItem(Settings settings) { super(settings); }

    public static DefaultedList<ItemStack> read(ItemStack holder) {
        DefaultedList<ItemStack> list = DefaultedList.ofSize(SIZE, ItemStack.EMPTY);
        if (holder.getNbt() != null) Inventories.readNbt(holder.getNbt(), list);
        return list;
    }

    /** Кладёт предметы в удочку, возвращает сколько влезло. */
    private static int insert(ItemStack rod, ItemStack in) {
        if (in.isEmpty() || in.isOf(ChestRod.ROD) || in.isOf(ChestRod.CHEST_ITEM) || !in.getItem().canBeNested()) return 0;
        DefaultedList<ItemStack> list = read(rod);
        int left = in.getCount();
        for (ItemStack s : list) {
            if (left > 0 && ItemStack.canCombine(s, in)) {
                int n = Math.max(0, Math.min(left, s.getMaxCount() - s.getCount()));
                s.increment(n);
                left -= n;
            }
        }
        for (int i = 0; i < SIZE && left > 0; i++) {
            if (list.get(i).isEmpty()) {
                list.set(i, in.copyWithCount(left));
                left = 0;
            }
        }
        Inventories.writeNbt(rod.getOrCreateNbt(), list);
        return in.getCount() - left;
    }

    // удочка на курсоре, ПКМ по предмету
    @Override
    public boolean onStackClicked(ItemStack rod, Slot slot, ClickType click, PlayerEntity player) {
        if (click != ClickType.RIGHT || !slot.hasStack() || !slot.canTakeItems(player)) return false;
        int n = insert(rod, slot.getStack().copy());
        if (n > 0) {
            slot.takeStackRange(n, n, player);
            player.playSound(SoundEvents.ITEM_BUNDLE_INSERT, 0.8f, 1f);
        }
        return true;
    }

    // предмет на курсоре, ПКМ по удочке
    @Override
    public boolean onClicked(ItemStack rod, ItemStack other, Slot slot, ClickType click, PlayerEntity player, StackReference cursor) {
        if (click != ClickType.RIGHT || other.isEmpty() || !slot.canTakePartial(player)) return false;
        int n = insert(rod, other);
        if (n > 0) {
            other.decrement(n);
            player.playSound(SoundEvents.ITEM_BUNDLE_INSERT, 0.8f, 1f);
        }
        return true;
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack rod = user.getStackInHand(hand);
        FishingBobberEntity bobber = user.fishHook;
        if (bobber != null) {
            if (!world.isClient) {
                if (((BobberAccessor) bobber).chestrod$getHook() > 0) {
                    ChestEntity.launch(world, user, bobber.getPos(), read(rod));
                    if (rod.getNbt() != null) rod.getNbt().remove("Items");
                }
                bobber.discard();
            }
            world.playSound(null, user.getX(), user.getY(), user.getZ(), SoundEvents.ENTITY_FISHING_BOBBER_RETRIEVE, SoundCategory.NEUTRAL, 1f, 1f);
        } else {
            world.playSound(null, user.getX(), user.getY(), user.getZ(), SoundEvents.ENTITY_FISHING_BOBBER_THROW, SoundCategory.NEUTRAL, 0.5f, 1f);
            if (!world.isClient) {
                FishingBobberEntity cast = new FishingBobberEntity(user, world, 0, 0);
                ((BobberAccessor) cast).chestrod$setWait(100); // 5 секунд, потом плывёт рыба
                world.spawnEntity(cast);
            }
        }
        return TypedActionResult.success(rod, world.isClient());
    }

    @Override
    public void appendTooltip(ItemStack stack, World world, List<Text> tooltip, TooltipContext context) {
        long used = read(stack).stream().filter(s -> !s.isEmpty()).count();
        tooltip.add(Text.translatable("tooltip.chestrod.slots", used, SIZE).formatted(Formatting.GRAY));
    }
}
