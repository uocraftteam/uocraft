package com.github.uocraftteam.uocraft.item;

import com.github.uocraftteam.uocraft.Uocraft;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.UUID;

public final class ModDataComponents {
    public static final DeferredRegister.DataComponents COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, Uocraft.MODID);

    /** The server a network card remembers. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<GlobalPos>> LINKED_SERVER =
            COMPONENTS.registerComponentType("linked_server", builder -> builder
                    .persistent(GlobalPos.CODEC)
                    .networkSynchronized(GlobalPos.STREAM_CODEC));

    /** Which stored disk a broken computer or server left behind. The data itself stays in the world. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<UUID>> DISK_ID =
            COMPONENTS.registerComponentType("disk_id", builder -> builder
                    .persistent(UUIDUtil.CODEC)
                    .networkSynchronized(UUIDUtil.STREAM_CODEC));

    private ModDataComponents() {
    }

    public static void registerDataComponents(IEventBus bus) {
        COMPONENTS.register(bus);
    }
}
