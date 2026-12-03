package io.github.jopojp.uplink.core;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

/** Static facts about Uplink that do not depend on Minecraft. */
public final class UplinkInfo {
    public static final String MOD_ID = "uplink";
    public static final String NAME = "Uplink";

    /** Written by the build (processResources) into every mod jar. */
    static final String BUILD_INFO = "/uplink-build.properties";

    private static final String VERSION = readVersion();

    private UplinkInfo() {}

    /** The mod version, or {@code "unknown"} when running without the build resource. */
    public static String version() {
        return VERSION;
    }

    private static String readVersion() {
        try (InputStream in = UplinkInfo.class.getResourceAsStream(BUILD_INFO)) {
            if (in == null) {
                return "unknown";
            }
            Properties properties = new Properties();
            properties.load(in);
            return properties.getProperty("version", "unknown");
        } catch (IOException e) {
            return "unknown";
        }
    }
}
