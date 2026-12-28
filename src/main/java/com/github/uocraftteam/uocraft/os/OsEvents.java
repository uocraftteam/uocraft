package com.github.uocraftteam.uocraft.os;

import com.github.uocraftteam.uocraft.Uocraft;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** Network and lifecycle of the operating system of the computers. */
@EventBusSubscriber(modid = Uocraft.MODID)
public final class OsEvents {
    @SubscribeEvent
    static void registerPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToServer(OsRequestPayload.TYPE, OsRequestPayload.CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer player) {
                OsSessions.handle(player, payload);
            }
        });
        // The client registers what it does with it in OsClient
        registrar.playToClient(OsReplyPayload.TYPE, OsReplyPayload.CODEC);
    }

    @SubscribeEvent
    static void tick(ServerTickEvent.Post event) {
        OsSessions.tick(event.getServer().getTickCount());
    }

    @SubscribeEvent
    static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            OsSessions.close(player);
        }
    }

    @SubscribeEvent
    static void stopped(ServerStoppedEvent event) {
        OsSessions.clear();
    }
}
