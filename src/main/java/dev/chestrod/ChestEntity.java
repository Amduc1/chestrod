package dev.chestrod;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.MovementType;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.inventory.Inventories;
import net.minecraft.inventory.SimpleInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.listener.ClientPlayPacketListener;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.s2c.play.EntitySpawnS2CPacket;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.SimpleNamedScreenHandlerFactory;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.collection.DefaultedList;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

public class ChestEntity extends Entity {
    public static final int FLYING = 0, IDLE = 1, OPEN = 2;
    private static final int FLIGHT = 30, ANIM = 73;
    private static final TrackedData<Integer> STATE = DataTracker.registerData(ChestEntity.class, TrackedDataHandlerRegistry.INTEGER);

    // для анимаций на клиенте
    public int stateStart;
    public boolean wasOpened;

    private Vec3d from, to;
    private int flight, viewers;

    private final SimpleInventory items = new SimpleInventory(RodItem.SIZE) {
        @Override public boolean canPlayerUse(PlayerEntity p) {
            return isAlive() && p.squaredDistanceTo(ChestEntity.this) < 64;
        }
        @Override public void onOpen(PlayerEntity p) {
            if (viewers++ == 0) toggle(OPEN);
        }
        @Override public void onClose(PlayerEntity p) {
            if (--viewers <= 0) { viewers = 0; toggle(IDLE); }
        }
    };

    public ChestEntity(EntityType<?> type, World world) { super(type, world); }

    /** Сундук вылетает из поплавка и садится перед игроком под его углом. */
    public static void launch(World world, PlayerEntity player, Vec3d start, DefaultedList<ItemStack> contents) {
        Vec3d forward = Vec3d.fromPolar(0, player.getYaw());
        ChestEntity chest = new ChestEntity(ChestRod.CHEST, world);
        chest.load(contents);
        chest.from = start;
        chest.to = player.getPos().add(forward.multiply(2.0));
        chest.dataTracker.set(STATE, FLYING);
        chest.refreshPositionAndAngles(start.x, start.y, start.z, player.getYaw() + 180f, 0f);
        world.spawnEntity(chest);
    }

    public void load(DefaultedList<ItemStack> list) {
        for (int i = 0; i < list.size(); i++) items.setStack(i, list.get(i));
    }

    private DefaultedList<ItemStack> contents() {
        DefaultedList<ItemStack> list = DefaultedList.ofSize(RodItem.SIZE, ItemStack.EMPTY);
        for (int i = 0; i < list.size(); i++) list.set(i, items.getStack(i));
        return list;
    }

    private void toggle(int state) {
        dataTracker.set(STATE, state);
        getWorld().playSound(null, getX(), getY(), getZ(), state == OPEN ? SoundEvents.BLOCK_CHEST_OPEN : SoundEvents.BLOCK_CHEST_CLOSE, SoundCategory.BLOCKS, 0.6f, 0.9f);
    }

    public int state() { return dataTracker.get(STATE); }

    @Override protected void initDataTracker() { dataTracker.startTracking(STATE, IDLE); }

    @Override
    public void onTrackedDataSet(TrackedData<?> data) {
        super.onTrackedDataSet(data);
        if (STATE.equals(data)) {
            if (state() == OPEN) wasOpened = true;
            stateStart = age;
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (getWorld().isClient) return;
        if (from != null && flight < FLIGHT) {
            double t = ++flight / (double) FLIGHT;
            Vec3d p = from.lerp(to, t).add(0, Math.sin(Math.PI * t) * 2.5, 0);
            setPosition(p.x, p.y, p.z);
            if (flight == FLIGHT) land();
            return;
        }
        if (state() == FLYING && age > ANIM) dataTracker.set(STATE, IDLE);
        // в воде держится на месте, на суше падает
        if (isTouchingWater()) setVelocity(Vec3d.ZERO);
        else setVelocity(0, getVelocity().y - 0.04, 0);
        move(MovementType.SELF, getVelocity());
    }

    private void land() {
        getWorld().playSound(null, getX(), getY(), getZ(), SoundEvents.BLOCK_WOOD_PLACE, SoundCategory.BLOCKS, 1f, 0.7f);
        // отталкиваем игроков, чтобы не застряли в сундуке
        for (PlayerEntity p : getWorld().getPlayers()) {
            if (p.getBoundingBox().intersects(getBoundingBox().expand(0.8))) {
                Vec3d away = p.getPos().subtract(getPos()).multiply(1, 0, 1).normalize().multiply(0.45);
                p.addVelocity(away.x, 0.2, away.z);
                p.velocityModified = true;
            }
        }
    }

    @Override
    public ActionResult interact(PlayerEntity player, Hand hand) {
        if (from != null && flight < FLIGHT) return ActionResult.PASS;
        if (!getWorld().isClient) {
            player.openHandledScreen(new SimpleNamedScreenHandlerFactory(
                    (syncId, inv, p) -> GenericContainerScreenHandler.createGeneric9x3(syncId, inv, items),
                    Text.translatable("entity.chestrod.big_chest")));
        }
        return ActionResult.success(getWorld().isClient);
    }

    // ломается ударом игрока, предметы остаются внутри
    @Override
    public boolean damage(DamageSource source, float amount) {
        if (!(source.getAttacker() instanceof PlayerEntity) || isRemoved()) return false;
        if (!getWorld().isClient) {
            ItemStack drop = new ItemStack(ChestRod.CHEST_ITEM);
            Inventories.writeNbt(drop.getOrCreateNbt(), contents());
            items.clear();
            dropStack(drop);
            getWorld().playSound(null, getX(), getY(), getZ(), SoundEvents.BLOCK_WOOD_BREAK, SoundCategory.BLOCKS, 1f, 1f);
            discard();
        }
        return true;
    }

    @Override public boolean canHit() { return !isRemoved(); }
    @Override public boolean isCollidable() { return state() != FLYING || age > 30; }

    @Override
    protected void readCustomDataFromNbt(NbtCompound nbt) {
        DefaultedList<ItemStack> list = DefaultedList.ofSize(RodItem.SIZE, ItemStack.EMPTY);
        Inventories.readNbt(nbt, list);
        load(list);
    }

    @Override protected void writeCustomDataToNbt(NbtCompound nbt) { Inventories.writeNbt(nbt, contents()); }

    @Override public Packet<ClientPlayPacketListener> createSpawnPacket() { return new EntitySpawnS2CPacket(this); }
}
