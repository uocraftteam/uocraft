package com.github.uocraftteam.uocraft.computer;

import com.github.uocraftteam.uocraft.Uocraft;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.UUID;

public final class ModDataComponents {
    private static final DeferredRegister.DataComponents COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, Uocraft.MODID);

    /** Which disk of the {@link DiskShelf} a computer item gets back when placed. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<UUID>> DISK_ID =
            COMPONENTS.registerComponentType("disk_id", builder -> builder
                    .persistent(UUIDUtil.CODEC)
                    .networkSynchronized(UUIDUtil.STREAM_CODEC));

    public static void register(IEventBus bus) {
        COMPONENTS.register(bus);
    }
}
