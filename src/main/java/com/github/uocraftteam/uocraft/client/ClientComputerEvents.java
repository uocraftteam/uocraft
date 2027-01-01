package com.github.uocraftteam.uocraft.client;

import com.github.uocraftteam.uocraft.Uocraft;
import com.github.uocraftteam.uocraft.computer.ComputerReply;
import com.github.uocraftteam.uocraft.computer.ComputerState;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;

@EventBusSubscriber(modid = Uocraft.MODID, value = Dist.CLIENT)
public final class ClientComputerEvents {
    private ClientComputerEvents() {
    }

    @SubscribeEvent
    static void registerPayloadHandlers(RegisterClientPayloadHandlersEvent event) {
        event.register(ComputerReply.TYPE, (reply, context) -> {
            Minecraft minecraft = Minecraft.getInstance();
            if (reply.kind() == ComputerReply.Kind.OPEN) {
                // A second click before the screen showed up keeps the one that is there
                if (!(minecraft.gui.screen() instanceof OsScreen screen && screen.pos().equals(reply.pos()))) {
                    minecraft.gui.setScreen(new OsScreen(reply));
                }
            } else if (minecraft.gui.screen() instanceof OsScreen screen) {
                screen.receive(reply);
            }
        });
        event.register(ComputerState.TYPE, (state, context) -> {
            if (Minecraft.getInstance().gui.screen() instanceof OsScreen screen) {
                screen.receive(state);
            }
        });
    }
}
