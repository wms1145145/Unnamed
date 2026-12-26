package unnamed.wms1145145.module.ghost;

import unnamed.wms1145145.module.Category;
import unnamed.wms1145145.module.Module;
import unnamed.wms1145145.module.ModuleManager;
import unnamed.wms1145145.module.combat.AutoClickerModule;
import unnamed.wms1145145.module.setting.ButtonSetting;
import unnamed.wms1145145.module.setting.SliderSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.Entity;
import net.minecraft.init.Items;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import org.lwjgl.input.Mouse;

import java.lang.reflect.Field;

/**
 * Ghost right clicker, the Auto Clicker's right-hand twin: only assists
 * while the physical right button is held, presses and releases the use key
 * through the same fake mouse pipeline, reuses the Slinky-style CPS
 * randomization (slow/medium/fast smooth waves plus gaussian drift) and the
 * exhaust fatigue system so bridge spam pauses like a real hand. Presses
 * reset the right click delay timer the way real rapid clicking does.
 */
public class RightClickerModule extends Module {
    public static RightClickerModule instance;
    public static SliderSetting cps;
    public static ButtonSetting randomize, exhaust, blocksOnly, notUsing;
    private static long remaining;
    private static long previousInterval;
    private static int burstLeft;
    private static boolean lastAdjusted;
    private static boolean down;
    private static long releaseAt;
    private static long lastClickTime;

    public RightClickerModule(int key) {
        super("Right Clicker", Category.ghost, key);
        instance = this;
    }

    public void link() {
        cps = (SliderSetting) ModuleManager.setting(this, "CPS");
        randomize = (ButtonSetting) ModuleManager.setting(this, "Randomize CPS");
        exhaust = (ButtonSetting) ModuleManager.setting(this, "Exhaust");
        blocksOnly = (ButtonSetting) ModuleManager.setting(this, "Blocks only");
        notUsing = (ButtonSetting) ModuleManager.setting(this, "Not while using");
    }

    public static boolean on() {
        return instance != null && instance.isEnabled();
    }

    private static Minecraft mc() {
        return Minecraft.getMinecraft();
    }

    private static boolean reject(Minecraft mc) {
        if (blocksOnly.enabled) {
            ItemStack stack = mc.thePlayer.getHeldItem();
            if (stack == null || !(stack.getItem() instanceof ItemBlock) || stack.getItem() == Items.redstone) {
                return true;
            }
        }
        return notUsing.enabled && mc.thePlayer.isUsingItem();
    }

    private static double wave(double period, double min, double max, double now) {
        double t = now / (period * 1000.0);
        double v = 0.5 + 0.34 * Math.sin(t * 2.0 * Math.PI) + 0.16 * Math.sin(t * 2.0 * Math.PI * 2.71828 + 1.3);
        return min + v * (max - min);
    }

    private static double gaussian() {
        double u = Math.random(), v = Math.random();
        return u <= 1.0E-9 ? 0.0 : Math.sqrt(-2.0 * Math.log(u)) * Math.cos(2.0 * Math.PI * v);
    }

    /** Turning bias: right click spam pauses less while moving the view a lot. */
    private static double turnBias(Minecraft mc) {
        float turn = Math.abs(mc.thePlayer.rotationYaw - mc.thePlayer.prevRotationYaw)
                + Math.abs(mc.thePlayer.rotationPitch - mc.thePlayer.prevRotationPitch);
        double bias = turn / 45.0 * 0.5;
        // No target to worry about, keep it simple: straight bridging pauses more.
        if (mc.objectMouseOver == null
                || mc.objectMouseOver.typeOfHit != net.minecraft.util.MovingObjectPosition.MovingObjectType.BLOCK) {
            bias += 0.35;
        }
        return bias;
    }

    private static long interval(Minecraft mc, double now) {
        double rate = cps.getInput();
        if (randomize.enabled) {
            double a = wave(6.0, 0.93, 1.02, now);
            double b = wave(1.2, 0.95, 1.05, now);
            double c = wave(0.3, 0.98, 1.02, now);
            rate *= a + b + c - 1.0;
            rate *= gaussian() * 0.12 + 1.0;
        }
        if (rate < 1.0) {
            rate = 1.0;
        }
        long ms = Math.round(1000.0 / rate);
        if (burstLeft > 0) {
            burstLeft--;
            lastAdjusted = true;
            ms += Math.round(gaussian() * 120.0) + 40L;
        } else if (exhaust.enabled && Math.random() < 0.06 / (1.0 + turnBias(mc) * 4.0)) {
            burstLeft = Math.random() < 0.5 ? 1 : (Math.random() < 0.3 ? 3 : 2);
            lastAdjusted = true;
            ms += Math.round(gaussian() * 120.0) + 40L;
        } else {
            lastAdjusted = false;
        }
        previousInterval = ms;
        return ms;
    }

    private static void press(Minecraft mc, long now) {
        if (!AutoClickerModule.fakeMouse(1, true)) {
            return;
        }
        // Real fast clicking bypasses the 4 tick right click delay; mirror it.
        try {
            Field f = ReflectionHelper.findField(Minecraft.class, "rightClickDelayTimer", "field_71467_ac");
            f.setInt(mc, 0);
        } catch (Exception ignored) {
        }
        KeyBinding.setKeyBindState(mc.gameSettings.keyBindUseItem.getKeyCode(), true);
        KeyBinding.onTick(mc.gameSettings.keyBindUseItem.getKeyCode());
        down = true;
        releaseAt = now + 50L + (long) (Math.random() * 40.0);
    }

    private static void release(Minecraft mc) {
        AutoClickerModule.fakeMouse(1, false);
        KeyBinding.setKeyBindState(mc.gameSettings.keyBindUseItem.getKeyCode(), false);
        down = false;
    }

    private static void cleanup() {
        remaining = 0L;
        previousInterval = 0L;
        burstLeft = 0;
        lastAdjusted = false;
    }

    @Override
    public void onUpdate() {
        Minecraft mc = mc();
        double now = System.currentTimeMillis();
        if (!mc.inGameHasFocus || mc.currentScreen != null || mc.thePlayer == null) {
            if (down) {
                release(mc);
            }
            cleanup();
            return;
        }
        if (!Mouse.isButtonDown(1)) {
            if (down) {
                release(mc);
            }
            cleanup();
            return;
        }
        if (reject(mc)) {
            if (down) {
                release(mc);
            }
            cleanup();
            return;
        }
        if (down && now > releaseAt) {
            release(mc);
        }
        if (!down && now - lastClickTime >= remaining) {
            press(mc, (long) now);
            remaining = interval(mc, now);
            lastClickTime = (long) now;
        }
    }

    @Override
    public Entity getTarget() {
        return null;
    }

    @Override
    public void onDisable() {
        Minecraft mc = mc();
        if (down) {
            release(mc);
        }
        cleanup();
    }
}
