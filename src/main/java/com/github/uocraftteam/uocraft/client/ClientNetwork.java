package com.github.uocraftteam.uocraft.client;

import com.github.uocraftteam.uocraft.Uocraft;
import com.github.uocraftteam.uocraft.client.os.ComputerScreen;
import com.github.uocraftteam.uocraft.client.os.Desktop;
import com.github.uocraftteam.uocraft.network.ComputerReplyPayload;
import com.github.uocraftteam.uocraft.network.ComputerStatePayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;

/** What the client does with the packets of the computer. */
@EventBusSubscriber(modid = Uocraft.MODID, value = Dist.CLIENT)
public final class ClientNetwork {
    private ClientNetwork() {
    }

    @SubscribeEvent
    static void register(RegisterClientPayloadHandlersEvent event) {
        event.register(ComputerStatePayload.TYPE, (payload, context) -> state(payload));
        event.register(ComputerReplyPayload.TYPE, (payload, context) -> reply(payload));
    }

    private static void state(ComputerStatePayload state) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.gui.screen() instanceof ComputerScreen screen && screen.desktop().pos().equals(state.pos())) {
            screen.desktop().update(state);
        } else if (state.open()) {
            Desktop desktop = Desktop.of(state);
            desktop.update(state);
            minecraft.gui.setScreen(new ComputerScreen(desktop));
            minecraft.getSoundManager()
                    .play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_CHIME, 1.4F, 0.15F));
        }
    }

    private static void reply(ComputerReplyPayload reply) {
        if (Minecraft.getInstance().gui.screen() instanceof ComputerScreen screen && screen.desktop().pos().equals(reply.pos())) {
            screen.desktop().reply(reply);
        }
    }

    @SubscribeEvent
    static void loggedOut(ClientPlayerNetworkEvent.LoggingOut event) {
        Desktop.forgetAll();
    }
}
