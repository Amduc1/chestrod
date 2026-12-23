package dev.chestrod;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityTypeBuilder;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroups;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;

public class ChestRod implements ModInitializer {
    public static final Item ROD = new RodItem(new Item.Settings().maxCount(1));
    public static final Item CHEST_ITEM = new ChestItem(new Item.Settings().maxCount(1));
    public static final EntityType<ChestEntity> CHEST = FabricEntityTypeBuilder
            .<ChestEntity>create(SpawnGroup.MISC, ChestEntity::new)
            .dimensions(EntityDimensions.fixed(1.8f, 1.7f))
            .trackRangeChunks(8).trackedUpdateRate(1).build();

    public static Identifier id(String path) { return new Identifier("chestrod", path); }

    @Override
    public void onInitialize() {
        Registry.register(Registries.ITEM, id("chest_rod"), ROD);
        Registry.register(Registries.ITEM, id("big_chest"), CHEST_ITEM);
        Registry.register(Registries.ENTITY_TYPE, id("big_chest"), CHEST);
        ItemGroupEvents.modifyEntriesEvent(ItemGroups.TOOLS).register(e -> {
            e.add(ROD);
            e.add(CHEST_ITEM);
        });
    }
}
