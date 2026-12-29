package com.github.uocraftteam.uocraft.block.custom;

import com.github.uocraftteam.uocraft.Uocraft;
import com.github.uocraftteam.uocraft.os.DiskData;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Supplier;

public final class ModDataComponents {
    private static final DeferredRegister.DataComponents COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, Uocraft.MODID);

    public static final Supplier<DataComponentType<ServerId>> SERVER_ID =
            COMPONENTS.registerComponentType("server_id", builder -> builder.persistent(ServerId.CODEC));

    /** How the first version kept the whole disk on the item. Only read, to move it into the world. */
    public static final Supplier<DataComponentType<DiskData>> DISK =
            COMPONENTS.registerComponentType("server_disk", builder -> builder.persistent(DiskData.CODEC));

    public static void registerDataComponents(IEventBus bus) {
        COMPONENTS.register(bus);
    }
}
