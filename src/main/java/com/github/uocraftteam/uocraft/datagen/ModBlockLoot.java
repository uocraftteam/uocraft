package com.github.uocraftteam.uocraft.datagen;

import com.github.uocraftteam.uocraft.block.ModBlocks;
import com.github.uocraftteam.uocraft.item.ModDataComponents;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.functions.CopyComponentsFunction;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.core.Holder;
import net.minecraft.data.loot.BlockLootSubProvider;
import net.minecraft.data.loot.LootTableSubProvider;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.level.block.Block;
import org.jspecify.annotations.NonNull;

import java.util.Set;

public final class ModBlockLoot extends BlockLootSubProvider {

    ModBlockLoot(LootTableSubProvider.Context output) {
        super(Set.of(), FeatureFlags.REGISTRY.allFlags(), output);
    }

    @Override
    protected void generate() {
        this.dropSelf(ModBlocks.EII_BLOCK.get());
        this.dropWithDisk(ModBlocks.COMPUTER.get());
        this.dropSelf(ModBlocks.GREEN_SEMINAR_TABLE.get());
        this.dropWithDisk(ModBlocks.SERVER_BLOCK.get());
        this.add(ModBlocks.COFFEE_MACHINE.get(), noDrop());
    }
    /** Drops itself, even in explosions, with the identifier of its stored data. */
    private void dropWithDisk(Block block) {
        this.add(block, LootTable.lootTable().withPool(LootPool.lootPool()
                .add(LootItem.lootTableItem(block).apply(CopyComponentsFunction
                        .copyComponentsFromBlockEntity(LootContextParams.BLOCK_ENTITY)
                        .include(ModDataComponents.DISK_ID.get())))));
    }

    @Override
    protected @NonNull Iterable<Block> getKnownBlocks() {
        return ModBlocks.BLOCKS.getEntries()
                .stream()
                .map(Holder::value)::iterator;
    }
}


