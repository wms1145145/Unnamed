package unnamed.wms1145145.module.ghost;

import unnamed.wms1145145.client.Chat;
import unnamed.wms1145145.module.Category;
import unnamed.wms1145145.module.Module;
import unnamed.wms1145145.module.ModuleManager;
import unnamed.wms1145145.module.setting.ButtonSetting;
import unnamed.wms1145145.module.setting.SliderSetting;
import unnamed.wms1145145.util.PlayerUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.network.play.server.S12PacketEntityVelocity;

/**
 * Ghost keep sprint done the way a real player does it: instead of touching
 * motion, the forward key is physically released on a hit and pressed again
 * 0.19-0.25s later, so sprint re-triggers from the key press itself. The
 * same tap happens when we get knocked back.
 */
public class KeepSprintModule extends Module {
    public static KeepSprintModule instance;
    public static SliderSetting chance, minDelay, maxDelay, cooldown;
    public static ButtonSetting playersOnly, onDamaged;
    private static boolean wReleased;
    private static long pressAt, lastReset;

    public KeepSprintModule(int key) {
        super("Keep Sprint", Category.ghost, key);
        instance = this;
    }

    public void link() {
        chance = (SliderSetting) ModuleManager.setting(this, "Chance");
        minDelay = (SliderSetting) ModuleManager.setting(this, "Min delay");
        maxDelay = (SliderSetting) ModuleManager.setting(this, "Max delay");
        cooldown = (SliderSetting) ModuleManager.setting(this, "Cooldown");
        playersOnly = (ButtonSetting) ModuleManager.setting(this, "Players only");
        onDamaged = (ButtonSetting) ModuleManager.setting(this, "On damaged");
    }

    public static boolean on() {
        return instance != null && instance.isEnabled();
    }

    private static int wKey() {
        return Minecraft.getMinecraft().gameSettings.keyBindForward.getKeyCode();
    }

    private static boolean busy() {
        Minecraft mc = Minecraft.getMinecraft();
        long now = System.currentTimeMillis();
        return wReleased
                || (double) (now - lastReset) < cooldown.getInput() - 20.0
                || !mc.thePlayer.isSprinting()
                || mc.thePlayer.isRiding()
                || PlayerUtils.inLiquid();
    }

    private static void tryTap() {
        Minecraft mc = Minecraft.getMinecraft();
        if (busy()) {
            return;
        }
        if (chance.getInput() != 100.0 && !(Math.random() < chance.getInput() / 100.0)) {
            return;
        }
        if (!GameSettings.isKeyDown(mc.gameSettings.keyBindForward)) {
            return;
        }
        double lo = Math.min(minDelay.getInput(), maxDelay.getInput());
        double hi = Math.max(minDelay.getInput(), maxDelay.getInput());
        wReleased = true;
        pressAt = System.currentTimeMillis() + (long) (lo + Math.random() * (hi - lo));
        KeyBinding.setKeyBindState(wKey(), false);
    }

    @Override
    public void onAttackSlowdown(Entity entity) {
        if (playersOnly.enabled && !(entity instanceof EntityPlayer)) {
            return;
        }
        tryTap();
    }

    @Override
    public void onKnockback(S12PacketEntityVelocity p, long now) {
        if (!onDamaged.enabled) {
            return;
        }
        tryTap();
    }

    @Override
    public void onPreUpdate() {
        if (!wReleased) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (!Chat.inWorld() || mc.thePlayer.isDead) {
            wReleased = false;
            return;
        }
        if (!GameSettings.isKeyDown(mc.gameSettings.keyBindForward)) {
            // player physically let go of W during the tap: abort, never
            // press the key back on our own
            wReleased = false;
            return;
        }
        if (System.currentTimeMillis() >= pressAt) {
            wReleased = false;
            lastReset = System.currentTimeMillis();
            KeyBinding.setKeyBindState(wKey(), true);
        }
    }

    @Override
    public void onDisable() {
        if (wReleased) {
            wReleased = false;
            KeyBinding.setKeyBindState(wKey(), GameSettings.isKeyDown(Minecraft.getMinecraft().gameSettings.keyBindForward));
        }
    }
}
