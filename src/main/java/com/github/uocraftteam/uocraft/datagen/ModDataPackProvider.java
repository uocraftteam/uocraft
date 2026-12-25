package com.github.uocraftteam.uocraft.datagen;

import com.github.uocraftteam.uocraft.Uocraft;
import net.minecraft.core.RegistrySetBuilder;
import net.minecraft.data.DataGenerator;
import net.minecraft.data.PackOutput;
import net.minecraft.resources.RegistryDataLoader;
import net.neoforged.neoforge.common.data.DatapackBuiltinEntriesProvider;

import java.util.Collection;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

public final class ModDataPackProvider extends DatapackBuiltinEntriesProvider {

    public ModDataPackProvider(PackOutput output, Collection<RegistryDataLoader.RegistryData<?>> registryData, CompletableFuture<RegistrySetBuilder.PatchedRegistries> registries, Set<String> modIds) {
        super(output, "UOCraft Datapack Entries", registryData, registries, Set.of(Uocraft.MODID));
    }
}
