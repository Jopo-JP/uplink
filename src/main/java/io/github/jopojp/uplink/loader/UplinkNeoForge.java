package io.github.jopojp.uplink.loader;

//? if neoforge {
/*import io.github.jopojp.uplink.UplinkMod;
import io.github.jopojp.uplink.command.UplinkCommand;
import io.github.jopojp.uplink.core.server.ServerFacts;
import java.util.List;
import net.neoforged.fml.ModList;
import io.github.jopojp.uplink.core.UplinkInfo;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@Mod(UplinkInfo.MOD_ID)
public final class UplinkNeoForge {
    public UplinkNeoForge(IEventBus modEventBus, ModContainer container) {
        UplinkMod.init("neoforge", FMLPaths.CONFIGDIR.get(), UplinkNeoForge::mods);
        NeoForge.EVENT_BUS.addListener((ServerStartingEvent event) -> UplinkMod.onServerStarting(event.getServer()));
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> UplinkMod.onServerStopped(event.getServer()));
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent event) -> UplinkCommand.register(event.getDispatcher()));
        NeoForge.EVENT_BUS.addListener((LevelTickEvent.Pre event) -> {
            if (event.getLevel() instanceof ServerLevel level) {
                UplinkMod.onLevelTickStart(level);
            }
        });
        NeoForge.EVENT_BUS.addListener((LevelTickEvent.Post event) -> {
            if (event.getLevel() instanceof ServerLevel level) {
                UplinkMod.onLevelTickEnd(level);
            }
        });
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Pre event) -> UplinkMod.onServerTickStart());
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> UplinkMod.onServerTickEnd());
    }

    private static List<ServerFacts.Mod> mods() {
        return ModList.get().getMods().stream()
                .map(mod -> new ServerFacts.Mod(mod.getModId(), mod.getDisplayName(), mod.getVersion().toString()))
                .toList();
    }
}
*///?}
