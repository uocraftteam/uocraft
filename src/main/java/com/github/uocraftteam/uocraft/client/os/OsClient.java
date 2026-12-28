package com.github.uocraftteam.uocraft.client.os;

import com.github.uocraftteam.uocraft.Uocraft;
import com.github.uocraftteam.uocraft.os.OsReplyPayload;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;

/** Opens the screen of a computer and hands it what the server says. */
@EventBusSubscriber(modid = Uocraft.MODID, value = Dist.CLIENT)
public final class OsClient {
    @SubscribeEvent
    static void register(RegisterClientPayloadHandlersEvent event) {
        event.register(OsReplyPayload.TYPE, (reply, context) -> {
            Minecraft minecraft = Minecraft.getInstance();
            if (reply.kind() == OsReplyPayload.OPEN) {
                if (minecraft.gui.screen() instanceof OsScreen screen && screen.computer().equals(reply.computer())) {
                    return;
                }
                minecraft.gui.setScreen(new OsScreen(reply.computer()));
            } else if (minecraft.gui.screen() instanceof OsScreen screen && screen.computer().equals(reply.computer())) {
                screen.receive(reply);
            }
        });
    }
}
