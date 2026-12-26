package unnamed.wms1145145.module.ghost;

import unnamed.wms1145145.module.Category;
import unnamed.wms1145145.module.Module;
import unnamed.wms1145145.module.ModuleManager;
import unnamed.wms1145145.module.setting.ButtonSetting;
import unnamed.wms1145145.module.setting.SliderSetting;
import unnamed.wms1145145.util.ClickUtils;
import unnamed.wms1145145.util.PlayerUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.Entity;
import net.minecraft.util.MovingObjectPosition;

/**
 * Ghost W-Tap, ported from the Vape reference. Three parts:
 *
 * W tap: after an attack that lands on a target, release W after the
 * Release delay, press it back after the Re-press delay. The synthetic
 * re-press only happens while the physical W is held, like a real key.
 *
 * Sprint reset mode: cancels your own attack click when the target cannot
 * take another knockback yet (hurt-time windows), so every click that goes
 * through actually resets their sprint. Preference toggle picks between
 * favouring knockback reduction (no cancel while riding velocity knockback)
 * and critical hit frequency (cancel even mid knockback when rising).
 *
 * Use cancel mode: cancels attack clicks while the target is still hurt
 * resistant and you are on the ground, with a cooldown when the chance roll
 * fails, so you do not waste the swing.
 */
public class WTapModule extends Module {
    public static WTapModule instance;
    public static SliderSetting chance, releaseDelay, rePressDelay;
    public static ButtonSetting selectHits, sprintReset, criticalHits, useCancel, fixedWindow;
    public static SliderSetting windowMin, windowMax;
    private static boolean releasePending, rePressPending;
    private static long releaseTimer, rePressTimer;
    private static int velocityTicks;
    private static long lastResetTime;
    private static boolean pendingTimestampUpdate;
    private static int cooldownTicks;
    private static boolean cancelActive, cancelUse;
    // Attack pacing tracker, port of Vape's AttackPacketTimingTracker:
    // sliding average of the last attack intervals, used to derive the
    // expected hurt-time threshold in ticks and the 2-pace throttle.
    private static final long[] attackTimes = new long[8];
    private static int attackIdx, attackCount;
    private static long lastSeenClick;

    public WTapModule(int key) {
        super("W-Tap", Category.ghost, key);
        instance = this;
    }

    public void link() {
        chance = (SliderSetting) ModuleManager.setting(this, "Chance");
        releaseDelay = (SliderSetting) ModuleManager.setting(this, "Release delay");
        rePressDelay = (SliderSetting) ModuleManager.setting(this, "Re-press delay");
        selectHits = (ButtonSetting) ModuleManager.setting(this, "Select hits");
        sprintReset = (ButtonSetting) ModuleManager.setting(this, "Sprint reset mode");
        criticalHits = (ButtonSetting) ModuleManager.setting(this, "^ Critical hits");
        useCancel = (ButtonSetting) ModuleManager.setting(this, "Use cancel mode");
        fixedWindow = (ButtonSetting) ModuleManager.setting(this, "^ Fixed window");
        windowMin = (SliderSetting) ModuleManager.setting(this, "^ Window min");
        windowMax = (SliderSetting) ModuleManager.setting(this, "^ Window max");
    }

    public static boolean on() {
        return instance != null && instance.isEnabled();
    }

    private static Minecraft mc() {
        return Minecraft.getMinecraft();
    }

    private static KeyBinding forwardKey() {
        return mc().gameSettings.keyBindForward;
    }

    private boolean shouldTrigger() {
        return chance.getInput() >= Math.random() * 100.0;
    }

    /** Record every real left click so the pace reflects actual attacking. */
    private static void trackAttack() {
        long t = ClickUtils.lastLeftClick;
        if (t == lastSeenClick || t <= 0L) {
            return;
        }
        lastSeenClick = t;
        attackIdx = (attackIdx + 1) % attackTimes.length;
        attackTimes[attackIdx] = t;
        if (attackCount < attackTimes.length) {
            attackCount++;
        }
    }

    /** Mean gap between the last attacks in ms, clamped to one tick. */
    private static long averageHitDelay() {
        if (attackCount < 2) {
            return 400L;
        }
        long sum = 0L;
        int n = 0;
        for (int i = 1; i <= attackCount; i++) {
            int cur = (attackIdx - i + 1 + attackTimes.length * 2) % attackTimes.length;
            int prev = (cur - 1 + attackTimes.length) % attackTimes.length;
            long gap = attackTimes[cur] - attackTimes[prev];
            if (gap > 0L && gap < 5000L) {
                sum += gap;
                n++;
            }
        }
        long avg = n == 0 ? 400L : sum / n;
        return Math.max(50L, avg);
    }

    /** Average hit pace converted to ticks: how many ticks between hits. */
    private static int expectedHurtTimeTicks() {
        return (int) Math.min(10L, averageHitDelay() / 50L);
    }

    /**
     * Hurt-time threshold for this decision: fixed random draw inside the
     * configured window when the fixed window is on, tracker statistics
     * otherwise.
     */
    private static int windowThreshold() {
        if (!fixedWindow.enabled) {
            return expectedHurtTimeTicks();
        }
        int lo = (int) windowMin.getInput();
        int hi = (int) windowMax.getInput();
        if (lo > hi) {
            lo = hi;
        }
        return lo + (int) ((hi - lo + 1) * Math.random());
    }

    /** Vape SelectHits: only tap when the target is nearly vulnerable again. */
    private boolean isTargetVulnerable(EntityLivingBase target) {
        return !selectHits.enabled || target.hurtResistantTime <= 14;
    }

    private static void restoreForwardKey() {
        Minecraft mc = mc();
        KeyBinding.setKeyBindState(forwardKey().getKeyCode(), GameSettings.isKeyDown(forwardKey()));
        releasePending = false;
        rePressPending = false;
    }

    private void handleRelease() {
        long delay = (long) releaseDelay.getInput();
        if (delay > 0L && System.currentTimeMillis() - releaseTimer < delay) {
            return;
        }
        KeyBinding.setKeyBindState(forwardKey().getKeyCode(), false);
        releasePending = false;
        rePressTimer = System.currentTimeMillis();
        rePressPending = true;
    }

    private void handleRePress() {
        long delay = (long) rePressDelay.getInput();
        if (delay > 0L && System.currentTimeMillis() - rePressTimer < delay) {
            return;
        }
        // Only press back if the hand is still physically on the key.
        if (GameSettings.isKeyDown(forwardKey())) {
            KeyBinding.setKeyBindState(forwardKey().getKeyCode(), true);
        }
        rePressPending = false;
    }

    @Override
    public void onKnockback(net.minecraft.network.play.server.S12PacketEntityVelocity packet, long now) {
        // Riding knockback: ~20 ticks of velocity influence.
        velocityTicks = 20;
    }

    private static EntityLivingBase crosshairTarget() {
        Minecraft mc = mc();
        if (mc.objectMouseOver == null || mc.objectMouseOver.typeOfHit != MovingObjectPosition.MovingObjectType.ENTITY
                || !(mc.objectMouseOver.entityHit instanceof EntityLivingBase)) {
            return null;
        }
        return (EntityLivingBase) mc.objectMouseOver.entityHit;
    }

    private static boolean movingTowardTarget(EntityLivingBase target) {
        Minecraft mc = mc();
        double deltaX = target.posX - mc.thePlayer.posX;
        double deltaZ = target.posZ - mc.thePlayer.posZ;
        return deltaX < 0.0 == mc.thePlayer.motionX < 0.0 && deltaZ < 0.0 == mc.thePlayer.motionZ < 0.0;
    }

    /** Left click cancel (mixin): sprint reset mode and use cancel mode. */
    @Override
    public boolean onLeftClickCancel() {
        Minecraft mc = mc();
        if (mc.thePlayer == null || mc.currentScreen != null) {
            return false;
        }
        if (useCancel.enabled) {
            if (cooldownTicks > 0) {
                return false;
            }
            EntityLivingBase target = crosshairTarget();
            if (target != null && mc.thePlayer.onGround && target.hurtResistantTime > 12) {
                if (!shouldTrigger()) {
                    cooldownTicks = 20;
                }
                cancelActive = true;
                return true;
            }
            cancelActive = false;
        }
        if (sprintReset.enabled) {
            EntityLivingBase target = crosshairTarget();
            if (target == null || !movingTowardTarget(target) || !isTargetVulnerable(target)) {
                return false;
            }
            boolean airborneAfterVelocity = false;
            if (velocityTicks > 0) {
                if (mc.thePlayer.onGround) {
                    velocityTicks = 0;
                }
                if (!criticalHits.enabled) {
                    return false;
                }
                if (mc.thePlayer.motionY > 0.0) {
                    airborneAfterVelocity = true;
                } else if (!mc.thePlayer.onGround) {
                    return false;
                }
            }
            if (!airborneAfterVelocity) {
                // Hurt-time window from the pacing tracker: expected is our
                // own hit pace in ticks, upper allows one tick of lag. A
                // reset is only considered once every two average paces.
                int expected = windowThreshold();
                int upper = expected + 1;
                if (target.hurtTime <= expected) {
                    if (System.currentTimeMillis() - lastResetTime < averageHitDelay() * 2L) {
                        return false;
                    }
                    pendingTimestampUpdate = true;
                    return false;
                }
                if (target.hurtTime <= upper) {
                    return false;
                }
            }
            cancelUse = true;
            return true;
        }
        return false;
    }

    /** Right click cancel (mixin): same tick as a cancelled attack. */
    @Override
    public boolean cancelRightUse() {
        return cancelUse;
    }

    @Override
    public void onUpdate() {
        Minecraft mc = mc();
        boolean inGame = mc.thePlayer != null && mc.currentScreen == null && mc.inGameHasFocus;
        if (inGame) {
            if (velocityTicks > 0) {
                velocityTicks--;
            }
            if (cooldownTicks > 0) {
                cooldownTicks--;
                cancelActive = false;
            }
            if (pendingTimestampUpdate) {
                lastResetTime = System.currentTimeMillis();
                pendingTimestampUpdate = false;
            }
            cancelUse = false;
            trackAttack();
            // W tap trigger: an attack just landed on a target.
            if (!releasePending && !rePressPending
                    && System.currentTimeMillis() - ClickUtils.lastLeftClick < 100L
                    && crosshairTarget() != null && isTargetVulnerable(crosshairTarget())
                    && shouldTrigger()) {
                releasePending = true;
                releaseTimer = System.currentTimeMillis();
                handleRelease();
            }
            if (releasePending) {
                handleRelease();
            } else if (rePressPending) {
                handleRePress();
            }
        } else if (releasePending || rePressPending) {
            restoreForwardKey();
        }
    }

    @Override
    public Entity getTarget() {
        return null;
    }

    @Override
    public void onDisable() {
        restoreForwardKey();
        releasePending = false;
        rePressPending = false;
        velocityTicks = 0;
        cooldownTicks = 0;
        cancelActive = false;
        cancelUse = false;
        pendingTimestampUpdate = false;
        attackIdx = 0;
        attackCount = 0;
        lastSeenClick = 0L;
    }
}
