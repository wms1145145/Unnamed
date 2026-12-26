package unnamed.wms1145145.module.network;

import unnamed.wms1145145.client.Chat;
import unnamed.wms1145145.util.PacketUtils;
import unnamed.wms1145145.client.Hypixel;
import unnamed.wms1145145.module.Category;
import unnamed.wms1145145.module.Module;
import unnamed.wms1145145.module.ModuleManager;
import unnamed.wms1145145.module.setting.ButtonSetting;
import net.minecraft.network.play.client.C08PacketPlayerBlockPlacement;

public class LimboModule extends Module {
    public static LimboModule instance;
    public static ButtonSetting lock;

    public LimboModule(int key) {
        super("Limbo", Category.network, key);
        instance = this;
    }

    public void link() {
        lock = (ButtonSetting) ModuleManager.setting(this, "Lock");
    }

    @Override
    public boolean canBeEnabled() {
        if (lock.enabled) {
            Chat.moduleMessage(this, "&cDisable 'Lock' to enable.");
            return false;
        }
        if (!Hypixel.onHypixel()) {
            Chat.moduleMessage(this, "&cMust be on Hypixel.");
            return false;
        }
        return true;
    }

    @Override
    public void onPreUpdate() {
        PacketUtils.sendThroughLag(new C08PacketPlayerBlockPlacement());
        instance.disable();
    }
}
