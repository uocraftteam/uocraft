package com.github.uocraftteam.uocraft.datagen;

import com.github.uocraftteam.uocraft.block.ModBlocks;
import com.github.uocraftteam.uocraft.block.custom.ModDataComponents;
import net.minecraft.core.Holder;
import net.minecraft.data.loot.BlockLootSubProvider;
import net.minecraft.data.loot.LootTableSubProvider;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.functions.CopyComponentsFunction;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import org.jspecify.annotations.NonNull;

import java.util.Set;

public final class ModBlockLoot extends BlockLootSubProvider {

    ModBlockLoot(LootTableSubProvider.Context output) {
        super(Set.of(), FeatureFlags.REGISTRY.allFlags(), output);
    }

    @Override
    protected void generate() {
        this.dropSelf(ModBlocks.EII_BLOCK.get());
        this.dropSelf(ModBlocks.COMPUTER.get());
        this.dropSelf(ModBlocks.GREEN_SEMINAR_TABLE.get());
        // The item of a server says which disk is its own, so not even an explosion may destroy it
        this.add(ModBlocks.SERVER_BLOCK.get(), block -> LootTable.lootTable().withPool(
                LootPool.lootPool().add(LootItem.lootTableItem(block)
                        .apply(CopyComponentsFunction.copyComponentsFromBlockEntity(LootContextParams.BLOCK_ENTITY)
                                .include(ModDataComponents.SERVER_ID.get())
                                .include(ModDataComponents.DISK.get())))));
        this.add(ModBlocks.COFFEE_MACHINE.get(), noDrop());
    }
    @Override
    protected @NonNull Iterable<Block> getKnownBlocks() {
        return ModBlocks.BLOCKS.getEntries()
                .stream()
                .map(Holder::value)::iterator;
    }
}


