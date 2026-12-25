package com.github.uocraftteam.uocraft.entity;

import com.github.uocraftteam.uocraft.Uocraft;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModEntities {
    public static final DeferredRegister.Entities ENTITY_TYPES =
            DeferredRegister.createEntities(Uocraft.MODID);

    public static final DeferredHolder<EntityType<?>, EntityType<IpTeacher>> IP_TEACHER =
            ENTITY_TYPES.registerEntityType(
                    "ip_teacher", (EntityType.EntityFactory<IpTeacher>) IpTeacher::new, MobCategory.MISC,
                    builder -> builder.sized(0.65f, 1.8f).eyeHeight(1.6f)
            );

    public static void registerEntities(IEventBus eventBus) {
        ENTITY_TYPES.register(eventBus);
    }
}
