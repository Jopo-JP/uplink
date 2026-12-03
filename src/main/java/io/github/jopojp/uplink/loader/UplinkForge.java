package io.github.jopojp.uplink.loader;

//? if forge {
import io.github.jopojp.uplink.UplinkMod;
import io.github.jopojp.uplink.command.UplinkCommand;
import io.github.jopojp.uplink.core.server.ServerFacts;
import java.util.List;
import net.minecraftforge.fml.ModList;
import io.github.jopojp.uplink.core.UplinkInfo;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.fml.LogicalSide;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLPaths;

@Mod(UplinkInfo.MOD_ID)
public final class UplinkForge {
    public UplinkForge() {
        UplinkMod.init("forge", FMLPaths.CONFIGDIR.get(), UplinkForge::mods);
        MinecraftForge.EVENT_BUS.addListener((ServerStartingEvent event) -> UplinkMod.onServerStarting(event.getServer()));
        MinecraftForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> UplinkMod.onServerStopped(event.getServer()));
        MinecraftForge.EVENT_BUS.addListener((RegisterCommandsEvent event) -> UplinkCommand.register(event.getDispatcher()));
        MinecraftForge.EVENT_BUS.addListener((TickEvent.LevelTickEvent event) -> {
            if (event.side == LogicalSide.SERVER && event.level instanceof ServerLevel level) {
                if (event.phase == TickEvent.Phase.START) {
                    UplinkMod.onLevelTickStart(level);
                } else {
                    UplinkMod.onLevelTickEnd(level);
                }
            }
        });
        MinecraftForge.EVENT_BUS.addListener((TickEvent.ServerTickEvent event) -> {
            if (event.phase == TickEvent.Phase.START) {
                UplinkMod.onServerTickStart();
            } else {
                UplinkMod.onServerTickEnd();
            }
        });
    }

    private static List<ServerFacts.Mod> mods() {
        return ModList.get().getMods().stream()
                .map(mod -> new ServerFacts.Mod(mod.getModId(), mod.getDisplayName(), mod.getVersion().toString()))
                .toList();
    }
}
//?}
