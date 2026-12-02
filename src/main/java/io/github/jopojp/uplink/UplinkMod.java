package io.github.jopojp.uplink;

import io.github.jopojp.uplink.core.ServerKind;
import io.github.jopojp.uplink.core.UplinkInfo;
import io.github.jopojp.uplink.core.UplinkLifecycle;
import net.minecraft.server.MinecraftServer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Minecraft-side entry shared by all loaders. Loader entrypoints delegate here.
 *
 * <p>Uplink only runs on the logical server: it starts when a dedicated or integrated server starts
 * and stops with it. Nothing here touches client-only classes.
 */
public final class UplinkMod {
    public static final Logger LOGGER = LoggerFactory.getLogger(UplinkInfo.MOD_ID);
    public static final String VERSION = /*$ mod_version*/"0.0.0";
    public static final String MINECRAFT = /*$ minecraft*/"1.20.1";

    private static final UplinkLifecycle LIFECYCLE = new UplinkLifecycle(new UplinkLifecycle.Listener() {
        @Override
        public void onStart(ServerKind kind) {
            LOGGER.info("{} starting on {} server", UplinkInfo.NAME, kind.name().toLowerCase(java.util.Locale.ROOT));
        }

        @Override
        public void onStop() {
            LOGGER.info("{} stopped", UplinkInfo.NAME);
        }
    });

    private UplinkMod() {}

    public static void init(String loader) {
        LOGGER.info("{} {} loaded on Minecraft {} ({})", UplinkInfo.NAME, VERSION, MINECRAFT, loader);
    }

    public static void onServerStarting(MinecraftServer server) {
        LIFECYCLE.serverStarting(server.isDedicatedServer() ? ServerKind.DEDICATED : ServerKind.INTEGRATED);
    }

    public static void onServerStopped(MinecraftServer server) {
        LIFECYCLE.serverStopped();
    }
}
