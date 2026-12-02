package io.github.jopojp.uplink.loader;

//? if fabric {
/*import io.github.jopojp.uplink.UplinkMod;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;

public final class UplinkFabric implements ModInitializer {
    @Override
    public void onInitialize() {
        UplinkMod.init("fabric");
        ServerLifecycleEvents.SERVER_STARTING.register(UplinkMod::onServerStarting);
        ServerLifecycleEvents.SERVER_STOPPED.register(UplinkMod::onServerStopped);
    }
}
*///?}
