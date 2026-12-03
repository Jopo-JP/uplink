package io.github.jopojp.uplink.loader;

//? if forge {
import io.github.jopojp.uplink.UplinkMod;
import io.github.jopojp.uplink.command.UplinkCommand;
import io.github.jopojp.uplink.core.UplinkInfo;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLPaths;

@Mod(UplinkInfo.MOD_ID)
public final class UplinkForge {
    public UplinkForge() {
        UplinkMod.init("forge", FMLPaths.CONFIGDIR.get());
        MinecraftForge.EVENT_BUS.addListener((ServerStartingEvent event) -> UplinkMod.onServerStarting(event.getServer()));
        MinecraftForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> UplinkMod.onServerStopped(event.getServer()));
        MinecraftForge.EVENT_BUS.addListener((RegisterCommandsEvent event) -> UplinkCommand.register(event.getDispatcher()));
    }
}
//?}
