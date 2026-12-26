package unnamed.wms1145145.module.ghost;

import unnamed.wms1145145.module.Category;
import unnamed.wms1145145.module.Module;
import unnamed.wms1145145.module.ModuleManager;
import unnamed.wms1145145.module.setting.ButtonSetting;
import unnamed.wms1145145.module.setting.SliderSetting;
import unnamed.wms1145145.util.PlayerUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.Entity;
import net.minecraft.inventory.Slot;
import net.minecraft.util.MovingObjectPosition;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * Ghost auto clicker, ported from the Slinky reference: one CPS target
 * scaled by slow/medium/fast smooth waves plus a gaussian drift, a fatigue
 * (exhaust) system whose pauses get rarer the more the mouse is turning and
 * rarer while an enemy is in reach, an optional butterfly quick double
 * click, inventory shift-clicking while the right button is held, and a
 * left-click-counter reset each press so 1.8.9 does not eat every second
 * hit. Only fires while the physical button is actually held.
 */
public class AutoClickerModule extends Module {
    public static AutoClickerModule instance;
    public static SliderSetting cps;
    public static ButtonSetting randomize, exhaust, butterfly, blockBreak, inventory, inventoryRandomize, weaponOnly, notUsing;
    private static long remaining;
    private static long previousInterval;
    private static int burstLeft;
    private static boolean lastAdjusted;
    private static boolean quick;
    private static boolean down;
    private static long releaseAt;
    private static float prevYaw, prevPitch;
    private static long nextInventoryClick;
    private static double lastClickTime;

    public AutoClickerModule(int key) {
        super("Auto Clicker", Category.ghost, key);
        instance = this;
    }

    public void link() {
        cps = (SliderSetting) ModuleManager.setting(this, "CPS");
        randomize = (ButtonSetting) ModuleManager.setting(this, "Randomize CPS");
        exhaust = (ButtonSetting) ModuleManager.setting(this, "Exhaust");
        butterfly = (ButtonSetting) ModuleManager.setting(this, "Butterfly");
        blockBreak = (ButtonSetting) ModuleManager.setting(this, "Allow block break");
        inventory = (ButtonSetting) ModuleManager.setting(this, "Inventory");
        inventoryRandomize = (ButtonSetting) ModuleManager.setting(this, "Inventory randomize");
        weaponOnly = (ButtonSetting) ModuleManager.setting(this, "Weapon only");
        notUsing = (ButtonSetting) ModuleManager.setting(this, "Not while using");
    }

    public static boolean on() {
        return instance != null && instance.isEnabled();
    }

    private static Minecraft mc() {
        return Minecraft.getMinecraft();
    }

    /** Smooth wave in [min,max]: two sines with irrational period ratio so the value never repeats a loop. */
    private static double wave(double period, double min, double max, double now) {
        double t = now / (period * 1000.0);
        double v = 0.5 + 0.34 * Math.sin(t * 2.0 * Math.PI) + 0.16 * Math.sin(t * 2.0 * Math.PI * 2.71828 + 1.3);
        return min + v * (max - min);
    }

    private static double gaussian() {
        double u = Math.random(), v = Math.random();
        return u <= 1.0E-9 ? 0.0 : Math.sqrt(-2.0 * Math.log(u)) * Math.cos(2.0 * Math.PI * v);
    }

    private static boolean reject(Minecraft mc) {
        if (weaponOnly.enabled && !PlayerUtils.holdingWeapon()) {
            return true;
        }
        if (notUsing.enabled && mc.thePlayer.isUsingItem()) {
            return true;
        }
        if (!blockBreak.enabled && mc.objectMouseOver != null
                && mc.objectMouseOver.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK) {
            return true;
        }
        // Never fight the combat auto clicker or a kill aura.
        Module combat = ModuleManager.get("AutoClicker");
        if (combat != null && combat.isEnabled()
                && ((ButtonSetting) ModuleManager.setting(combat, "Left click")).isToggled()) {
            return true;
        }
        return ModuleManager.enabled("KillAura") != null;
    }

    /** One click interval in ms, Slinky style: wave-scaled gaussian around 1000/CPS with exhaust adjustment. */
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
        // Exhaust: fatigue pauses. Turning the mouse a lot and having an
        // enemy inside reach both make pauses rarer (busy hands, real fight).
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
        // Butterfly: quick synthetic second click right after a real beat.
        if (butterfly.enabled && !lastAdjusted && !quick && Math.random() < 0.3) {
            quick = true;
        }
        previousInterval = ms;
        return ms;
    }

    private static double turnBias(Minecraft mc) {
        float turn = Math.abs(MathHelper_angle(prevYaw - mc.thePlayer.rotationYaw))
                + Math.abs(prevPitch - mc.thePlayer.rotationPitch);
        prevYaw = mc.thePlayer.rotationYaw;
        prevPitch = mc.thePlayer.rotationPitch;
        double bias = turn / 45.0 * 0.5;
        if (mc.objectMouseOver == null || mc.objectMouseOver.typeOfHit != MovingObjectPosition.MovingObjectType.ENTITY
                || mc.thePlayer.getDistanceSqToEntity(mc.objectMouseOver.entityHit) > 36.0) {
            bias += 0.35;
        }
        return bias;
    }

    private static float MathHelper_angle(float a) {
        a %= 360.0f;
        if (a >= 180.0f) {
            a -= 360.0f;
        }
        if (a < -180.0f) {
            a += 360.0f;
        }
        return a;
    }

    private static void press(Minecraft mc, long now) {
        if (!unnamed.wms1145145.module.combat.AutoClickerModule.fakeMouse(0, true)) {
            return;
        }
        // 1.8.9 eats every other swing while leftClickCounter > 0; reset it
        // unless the dedicated delay remover module is already doing it.
        if (ModuleManager.get("DelayRemover") == null) {
            try {
                Field f = ReflectionHelper.findField(Minecraft.class, "leftClickCounter", "field_71429_W");
                f.setInt(mc, 0);
            } catch (Exception ignored) {
            }
        }
        KeyBinding.setKeyBindState(mc.gameSettings.keyBindAttack.getKeyCode(), true);
        KeyBinding.onTick(mc.gameSettings.keyBindAttack.getKeyCode());
        down = true;
        releaseAt = now + 45L + (long) (Math.random() * 45.0);
        if (butterfly.enabled && quick) {
            quick = false;
            releaseAt = now + 12L;
        }
    }

    private static void release(Minecraft mc) {
        unnamed.wms1145145.module.combat.AutoClickerModule.fakeMouse(0, false);
        KeyBinding.setKeyBindState(mc.gameSettings.keyBindAttack.getKeyCode(), false);
        down = false;
    }

    private static void cleanup() {
        remaining = 0L;
        previousInterval = 0L;
        burstLeft = 0;
        lastAdjusted = false;
        quick = false;
        nextInventoryClick = 0L;
    }

    @Override
    public void onUpdate() {
        Minecraft mc = mc();
        double now = System.currentTimeMillis();
        if (mc.currentScreen != null) {
            if (down) {
                release(mc);
            }
            if (inventory.enabled) {
                inventoryClick(mc, now);
            }
            return;
        }
        if (!mc.inGameHasFocus || mc.thePlayer == null) {
            if (down) {
                release(mc);
            }
            cleanup();
            return;
        }
        // Ghost rule: assist only a physically held button.
        if (!Mouse.isButtonDown(0)) {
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
            lastClickTime = now;
        }
    }

    /** Inventory autoclick: hold right button + shift over a slot to move stacks. */
    private static void inventoryClick(Minecraft mc, double now) {
        GuiScreen gui = mc.currentScreen;
        if (!(gui instanceof GuiContainer) || !Mouse.isButtonDown(1) || !Keyboard.isKeyDown(Keyboard.KEY_LSHIFT)) {
            nextInventoryClick = 0L;
            return;
        }
        Slot hovered = null;
        try {
            Method slot = ReflectionHelper.findMethod(GuiContainer.class, gui, new String[]{"getSlotAtPosition", "func_146975_c"}, int.class, int.class);
            hovered = (Slot) slot.invoke(gui, Mouse.getX() * gui.width / mc().displayWidth,
                    gui.height - Mouse.getY() * gui.height / mc().displayHeight - 1);
        } catch (Exception ignored) {
        }
        if (hovered == null || !hovered.getHasStack()
                || mc.thePlayer.inventory.getItemStack() != null
                || now < nextInventoryClick) {
            return;
        }
        try {
            Method m = ReflectionHelper.findMethod(GuiScreen.class, gui, new String[]{"mouseClicked", "func_73864_a"}, int.class, int.class, int.class);
            m.invoke(gui, Mouse.getX() * gui.width / mc().displayWidth,
                    gui.height - Mouse.getY() * gui.height / mc().displayHeight - 1, 0);
        } catch (Exception ignored) {
        }
        // Randomized re-click pauses, occasionally a longer one.
        long base = inventoryRandomize.enabled ? 70L + (long) (Math.random() * 70.0) : 90L;
        if (inventoryRandomize.enabled && Math.random() < 0.25) {
            base += 60L;
        }
        nextInventoryClick = (long) now + base;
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
