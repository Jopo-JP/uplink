package io.github.jopojp.uplink.loader;

//? if fabric {
/*import io.github.jopojp.uplink.UplinkMod;
import io.github.jopojp.uplink.command.UplinkCommand;
import io.github.jopojp.uplink.core.server.ServerFacts;
import java.util.List;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;

public final class UplinkFabric implements ModInitializer {
    @Override
    public void onInitialize() {
        UplinkMod.init("fabric", FabricLoader.getInstance().getConfigDir(), UplinkFabric::mods);
        ServerLifecycleEvents.SERVER_STARTING.register(UplinkMod::onServerStarting);
        ServerLifecycleEvents.SERVER_STOPPED.register(UplinkMod::onServerStopped);
        ServerTickEvents.START_SERVER_TICK.register(server -> UplinkMod.onServerTickStart());
        ServerTickEvents.END_SERVER_TICK.register(server -> UplinkMod.onServerTickEnd());
        ServerTickEvents.START_WORLD_TICK.register(UplinkMod::onLevelTickStart);
        ServerTickEvents.END_WORLD_TICK.register(UplinkMod::onLevelTickEnd);
        CommandRegistrationCallback.EVENT.register(
                (dispatcher, registryAccess, environment) -> UplinkCommand.register(dispatcher));
    }

    private static List<ServerFacts.Mod> mods() {
        return FabricLoader.getInstance().getAllMods().stream()
                .map(mod -> new ServerFacts.Mod(
                        mod.getMetadata().getId(),
                        mod.getMetadata().getName(),
                        mod.getMetadata().getVersion().getFriendlyString()))
                .toList();
    }
}
*///?}
