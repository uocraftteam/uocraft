package com.github.uocraftteam.uocraft;

import com.github.uocraftteam.uocraft.entity.IpTeacherRenderer;
import com.github.uocraftteam.uocraft.entity.ModEntities;
import net.minecraft.client.core.registries.ClientRegistries;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.registries.RegisterEvent;

@EventBusSubscriber(modid = Uocraft.MODID, value = Dist.CLIENT)
public final class ModClientEvents {

    @SubscribeEvent
    public static void registerRenderers(RegisterEvent event) {
        // The renderer is linked to the entity type by sharing its id
        event.register(
                ClientRegistries.ENTITY_RENDERER,
                ModEntities.IP_TEACHER.getId(),
                () -> IpTeacherRenderer::new
        );
    }
}
