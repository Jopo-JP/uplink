package io.github.jopojp.uplink;

import io.github.jopojp.uplink.core.UplinkInfo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Minecraft-side entry shared by all loaders. Loader entrypoints delegate here. */
public final class UplinkMod {
    public static final Logger LOGGER = LoggerFactory.getLogger(UplinkInfo.MOD_ID);
    public static final String VERSION = /*$ mod_version*/"0.0.0";
    public static final String MINECRAFT = /*$ minecraft*/"1.20.1";

    private UplinkMod() {}

    public static void init(String loader) {
        LOGGER.info("{} {} loaded on Minecraft {} ({})", UplinkInfo.NAME, VERSION, MINECRAFT, loader);
    }
}
