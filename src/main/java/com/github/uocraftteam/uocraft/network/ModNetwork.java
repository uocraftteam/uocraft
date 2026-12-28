package com.github.uocraftteam.uocraft.network;

import com.github.uocraftteam.uocraft.Uocraft;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** The packets of the computer. The client handlers are registered in {@code client}. */
@EventBusSubscriber(modid = Uocraft.MODID)
public final class ModNetwork {
    private ModNetwork() {
    }

    @SubscribeEvent
    static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1")
                .playToClient(ComputerStatePayload.TYPE, ComputerStatePayload.CODEC)
                .playToClient(ComputerReplyPayload.TYPE, ComputerReplyPayload.CODEC)
                .playToServer(ComputerActionPayload.TYPE, ComputerActionPayload.CODEC, ServerActions::handle);
    }
}
