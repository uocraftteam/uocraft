package com.github.uocraftteam.uocraft.client;

import com.github.uocraftteam.uocraft.Uocraft;
import com.github.uocraftteam.uocraft.computer.ComputerReply;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;

@EventBusSubscriber(modid = Uocraft.MODID, value = Dist.CLIENT)
public final class ClientComputerEvents {
    private ClientComputerEvents() {
    }

    /** Windows are remembered only while playing in the same world. */
    @SubscribeEvent
    static void loggedOut(ClientPlayerNetworkEvent.LoggingOut event) {
        OsScreen.forgetAll();
    }

    @SubscribeEvent
    static void registerPayloadHandlers(RegisterClientPayloadHandlersEvent event) {
        event.register(ComputerReply.TYPE, (reply, context) -> {
            Minecraft minecraft = Minecraft.getInstance();
            if (reply.kind() == ComputerReply.Kind.OPEN) {
                minecraft.gui.setScreen(new OsScreen(reply));
            } else if (minecraft.gui.screen() instanceof OsScreen screen) {
                screen.receive(reply);
            }
        });
    }
}
