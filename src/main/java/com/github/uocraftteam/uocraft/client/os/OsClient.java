package com.github.uocraftteam.uocraft.client.os;

import com.github.uocraftteam.uocraft.Uocraft;
import com.github.uocraftteam.uocraft.os.OsReplyPayload;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Opens the screen of a computer and hands it what the server says. The screens of the last computers used are
 * kept while connected, so that turning one on again finds its windows as they were.
 */
@EventBusSubscriber(modid = Uocraft.MODID, value = Dist.CLIENT)
public final class OsClient {
    private static final int REMEMBERED = 8;

    private static final Map<String, OsScreen> SCREENS = new LinkedHashMap<>(16, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, OsScreen> eldest) {
            return size() > REMEMBERED;
        }
    };

    @SubscribeEvent
    static void register(RegisterClientPayloadHandlersEvent event) {
        event.register(OsReplyPayload.TYPE, (reply, context) -> {
            Minecraft minecraft = Minecraft.getInstance();
            OsScreen current = minecraft.gui.screen() instanceof OsScreen screen
                    && screen.computer().equals(reply.computer()) ? screen : null;
            if (reply.kind() != OsReplyPayload.OPEN) {
                if (current != null) {
                    current.receive(reply);
                }
            } else if (current == null && minecraft.level != null) {
                String key = minecraft.level.dimension().identifier() + " " + reply.computer().asLong();
                OsScreen screen = SCREENS.computeIfAbsent(key, k -> new OsScreen(reply.computer()));
                screen.reopen();
                minecraft.gui.setScreen(screen);
            }
        });
    }

    @SubscribeEvent
    static void leave(ClientPlayerNetworkEvent.LoggingOut event) {
        SCREENS.clear();
    }
}
