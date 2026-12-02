package io.github.jopojp.uplink.loader;

//? if forge {
import io.github.jopojp.uplink.UplinkMod;
import io.github.jopojp.uplink.core.UplinkInfo;
import net.minecraftforge.fml.common.Mod;

@Mod(UplinkInfo.MOD_ID)
public final class UplinkForge {
    public UplinkForge() {
        UplinkMod.init("forge");
    }
}
//?}
