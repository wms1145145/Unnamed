package unnamed.wms1145145.module.movement;

import unnamed.wms1145145.util.TeleportPath;
import unnamed.wms1145145.client.Chat;
import unnamed.wms1145145.module.Category;
import unnamed.wms1145145.module.Module;
import unnamed.wms1145145.module.ModuleManager;
import unnamed.wms1145145.module.setting.ButtonSetting;
import unnamed.wms1145145.module.setting.SliderSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.util.BlockPos;

public class VClipModule extends Module {
    public static SliderSetting distance;
    public static ButtonSetting sendMessage, sendPackets;

    public VClipModule(int key) {
        super("VClip", Category.movement, key);
    }

    public void link() {
        distance = (SliderSetting) ModuleManager.setting(this, "Distance");
        sendMessage = (ButtonSetting) ModuleManager.setting(this, "Send message");
        sendPackets = (ButtonSetting) ModuleManager.setting(this, "Send packets");
    }

    private static String format(double d) {
        return d == Math.floor(d) ? Long.toString((long) d) : Double.toString(d);
    }

    @Override
    public void onEnable() {
        Minecraft mc = Minecraft.getMinecraft();
        double d = distance.getInput();
        if (d != 0.0) {
            if (sendPackets.enabled) {
                TeleportPath.teleport(new BlockPos(mc.thePlayer.posX, mc.thePlayer.posY + d, mc.thePlayer.posZ), false);
            } else {
                mc.thePlayer.setPosition(mc.thePlayer.posX, mc.thePlayer.posY + d, mc.thePlayer.posZ);
            }
            if (sendMessage.enabled) {
                Chat.print("&7Teleported you " + (d > 0.0 ? "upwards" : "downwards") + " &b" + format(d) + " &7blocks.");
            }
        }
        this.disable();
    }
}
