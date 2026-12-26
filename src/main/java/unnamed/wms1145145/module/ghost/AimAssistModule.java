package unnamed.wms1145145.module.ghost;

import unnamed.wms1145145.util.PlayerUtils;
import unnamed.wms1145145.util.RotationManager;
import unnamed.wms1145145.util.RotationUtils;
import unnamed.wms1145145.client.BotCheck;
import unnamed.wms1145145.client.Friends;
import unnamed.wms1145145.client.Hypixel;
import unnamed.wms1145145.module.Category;
import unnamed.wms1145145.module.Module;
import unnamed.wms1145145.module.ModuleManager;
import unnamed.wms1145145.module.setting.ButtonSetting;
import unnamed.wms1145145.module.setting.SliderSetting;
import unnamed.wms1145145.module.world.AntiBotModule;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;

/**
 * Ghost aim assist. Only assists while the user is actually attacking, turns
 * like a real mouse would (sensitivity quantised, ease-out speed, reaction
 * delay, overshoot then correct, pitch lag, micro hesitation) instead of
 * gliding onto the target.
 */
public class AimAssistModule extends Module {
    public static AimAssistModule instance;
    public static SliderSetting speed, fov, range, randomness, reaction, overshoot, overAngle, pitchLag, aimHeight;
    public static ButtonSetting clickAim, playersOnly, weaponOnly, ignoreTeammates;
    private static EntityLivingBase target;
    private static boolean hesitate;
    // Aim point: configurable height on the hitbox (default 50% = centre)
    // plus a fixed 0.05-0.1 degree offset drawn once per target, so the
    // crosshair never parks dead centre. Movement follows a Rise-style
    // ease-out curve, still quantised to the mouse GCD.
    private static float offYaw, offPitch;
    // Reaction time: like a real hand, do not start moving for a drawn
    // 60-140% of the slider after a new target appears.
    private static long reactUntil;
    // Overshoot: on a chance roll the aim point is placed past the target by
    // 0.3 to the slider max degrees; once the view crosses the real point the
    // extra offset clears and the aim corrects back on its own.
    private static float overYaw;
    private static int tick, aimStartTick = -1000;
    // Forced stop: after turning 18.05-25.9 degrees in one go, pause
    // 0.19-0.26s like a hand re-centering, then aim again. All a-b ranges
    // draw one random value per use.
    private static double stopAccum, stopAt = 18.05D;
    private static long stopUntil;
    private static Entity lastTarget;

    public AimAssistModule(int key) {
        super("Aim Assist", Category.ghost, key);
        instance = this;
    }

    public void link() {
        speed = (SliderSetting) ModuleManager.setting(this, "Speed");
        fov = (SliderSetting) ModuleManager.setting(this, "FOV");
        range = (SliderSetting) ModuleManager.setting(this, "Range");
        randomness = (SliderSetting) ModuleManager.setting(this, "Randomness");
        reaction = (SliderSetting) ModuleManager.setting(this, "Reaction");
        overshoot = (SliderSetting) ModuleManager.setting(this, "Overshoot");
        overAngle = (SliderSetting) ModuleManager.setting(this, "Overshoot angle");
        pitchLag = (SliderSetting) ModuleManager.setting(this, "Pitch lag");
        aimHeight = (SliderSetting) ModuleManager.setting(this, "Aim height");
        clickAim = (ButtonSetting) ModuleManager.setting(this, "Click aim");
        playersOnly = (ButtonSetting) ModuleManager.setting(this, "Players only");
        weaponOnly = (ButtonSetting) ModuleManager.setting(this, "Weapon only");
        ignoreTeammates = (ButtonSetting) ModuleManager.setting(this, "Ignore teammates");
    }

    public static boolean on() {
        return instance != null && instance.isEnabled();
    }

    @Override
    public void onUpdate() {
        Minecraft mc = Minecraft.getMinecraft();
        tick++;
        target = null;
        if (mc.currentScreen != null || !mc.inGameHasFocus) {
            return;
        }
        if (weaponOnly.enabled && !PlayerUtils.holdingWeapon()) {
            return;
        }
        if (clickAim.enabled && !PlayerUtils.isClicking()) {
            return;
        }
        if ((target = findTarget()) == null) {
            return;
        }
        // Aim point: configurable height on the hitbox, then a per-target
        // 0.05-0.1 degree offset so the crosshair never sits dead centre.
        AxisAlignedBB box = target.getEntityBoundingBox();
        double cx = (box.minX + box.maxX) / 2.0;
        double cy = box.minY + (box.maxY - box.minY) * (aimHeight.getInput() / 100.0);
        double cz = (box.minZ + box.maxZ) / 2.0;
        Vec3 eyes = mc.thePlayer.getPositionEyes(1.0f);
        double dx = cx - eyes.xCoord;
        double dyy = cy - eyes.yCoord;
        double dzz = cz - eyes.zCoord;
        double horiz = Math.sqrt(dx * dx + dzz * dzz);
        float centerYaw = (float) (Math.toDegrees(Math.atan2(dzz, dx))) - 90.0f;
        float centerPitch = (float) (-Math.toDegrees(Math.atan2(dyy, horiz)));
        long now = System.currentTimeMillis();
        if (target != lastTarget) {
            lastTarget = target;
            stopAccum = 0.0D;
            stopAt = 18.05D + Math.random() * 7.85D;
            // One signed 0.05-0.1 degree draw per axis, kept until the
            // target changes.
            offYaw = (float) ((Math.random() < 0.5 ? -1.0 : 1.0) * (0.05 + Math.random() * 0.05));
            offPitch = (float) ((Math.random() < 0.5 ? -1.0 : 1.0) * (0.05 + Math.random() * 0.05));
            // Reaction: wait a drawn 60-140% of the slider before moving.
            double react = reaction.getInput();
            reactUntil = react <= 0.0 ? 0L : now + (long) (react * (0.6 + Math.random() * 0.8));
            aimStartTick = tick;
            // Overshoot roll: aim past the target along the current yaw
            // direction by 0.3 to the slider max degrees.
            overYaw = 0.0f;
            float toward = MathHelper.wrapAngleTo180_float(centerYaw - mc.thePlayer.rotationYaw);
            if (Math.abs(toward) > 0.5 && Math.random() * 100.0 < overshoot.getInput()) {
                overYaw = (float) (Math.signum(toward) * (0.3 + Math.random() * (overAngle.getInput() - 0.3)));
            }
        }
        if (now < reactUntil) {
            return;
        }
        float tyaw = centerYaw + offYaw + overYaw;
        float tpitch = centerPitch + offPitch;
        float dyaw = MathHelper.wrapAngleTo180_float(tyaw - mc.thePlayer.rotationYaw);
        float dpitch = tpitch - mc.thePlayer.rotationPitch;
        // Overshoot achieved: the view has crossed the real point, drop the
        // extra offset so the aim corrects back on its own.
        if (overYaw != 0.0f) {
            float past = MathHelper.wrapAngleTo180_float(mc.thePlayer.rotationYaw - (centerYaw + offYaw));
            if (Math.signum(past) == Math.signum(overYaw) && Math.abs(past) > 0.1f) {
                overYaw = 0.0f;
                return;
            }
        }
        double ay = Math.abs(dyaw);
        double ap = Math.abs(dpitch);
        if (ay < 0.4 && ap < 0.4) {
            return;
        }
        // Micro hesitation: like a real hand re-gripping mid turn.
        double r = randomness.getInput();
        if (hesitate) {
            hesitate = false;
            return;
        }
        if (ay > 15.0 && Math.random() * 100.0 < r / 4.0) {
            hesitate = true;
            return;
        }
        // Forced pause after enough total rotation: draw the trigger
        // 18.05-25.9 degrees, then the pause 0.19-0.26s. New target or a
        // recent pause resets the counter.
        if (now < stopUntil) {
            return;
        }
        if (stopAccum >= stopAt) {
            stopAccum = 0.0D;
            stopAt = 18.05D + Math.random() * 7.85D;
            stopUntil = now + (long) (190.0 + Math.random() * 70.0);
            return;
        }
        // Rise-style ease-out: turn speed scales with the remaining angle,
        // curve = 0.35 + 0.65 * min(1, diff / 45), a fraction of the rest is
        // covered each tick, with a small floor so it always converges.
        // Pitch lag: a real mouse turns horizontally first, so pitch stays
        // still for the drawn lag ticks after a new target.
        double diff = Math.sqrt(ay * ay + ap * ap);
        double curve = 0.35 + 0.65 * Math.min(1.0, diff / 45.0);
        double frac = (speed.getInput() / 100.0) * curve * (10.0 / 36.0);
        double moveYaw = Math.min(ay, Math.max(0.03, ay * frac));
        boolean lagPitch = pitchLag.getInput() > 0.0 && tick - aimStartTick < pitchLag.getInput();
        double movePitch = ap <= 0.0 || lagPitch ? 0.0 : Math.min(ap, Math.max(0.03, ap * frac));
        stopAccum += moveYaw + movePitch;
        float yaw = mc.thePlayer.rotationYaw + (float) Math.copySign(moveYaw, (double) dyaw);
        float pitch = mc.thePlayer.rotationPitch + (float) Math.copySign(movePitch, (double) dpitch);
        float[] q = RotationUtils.fixSensitivity(yaw, pitch, RotationManager.lastYaw, RotationManager.lastPitch, true);
        mc.thePlayer.rotationYaw = q[0];
        mc.thePlayer.rotationPitch = RotationUtils.clampPitch(q[1]);
    }

    @Override
    public Entity getTarget() {
        return target;
    }

    @Override
    public void onDisable() {
        target = null;
        lastTarget = null;
        hesitate = false;
        stopAccum = 0.0D;
        stopUntil = 0L;
        reactUntil = 0L;
        overYaw = 0.0f;
        offYaw = 0.0f;
        offPitch = 0.0f;
        aimStartTick = -1000;
    }

    private static EntityLivingBase findTarget() {
        Minecraft mc = Minecraft.getMinecraft();
        double halfFov = fov.getInput() / 2.0;
        double rangeSq = range.getInput() * range.getInput();
        double best = 999.0;
        EntityLivingBase found = null;
        for (Entity entity : mc.theWorld.loadedEntityList) {
            if (!(entity instanceof EntityLivingBase)) continue;
            EntityLivingBase e = (EntityLivingBase) entity;
            if (e == mc.thePlayer || e.deathTime != 0) continue;
            if (mc.thePlayer.getDistanceSqToEntity(e) > rangeSq) continue;
            if (playersOnly.enabled && !(e instanceof EntityPlayer)) continue;
            double angle = Math.abs(MathHelper.wrapAngleTo180_double((double) (RotationUtils.yawBetween(mc.thePlayer.posX, mc.thePlayer.posZ, e.posX, e.posZ) - mc.thePlayer.rotationYaw)));
            if (angle > halfFov) continue;
            if (e instanceof EntityPlayer) {
                EntityPlayer p = (EntityPlayer) e;
                if (Friends.isFriend(p.getName())) continue;
                if (BotCheck.isBot(p)) continue;
                if (ignoreTeammates.enabled && Hypixel.sameTeam(p)) continue;
            }
            if (AntiBotModule.ignored(e)) continue;
            if (!RotationUtils.canSee(e)) continue;
            if (best != 999.0 && !(angle < best)) continue;
            best = angle;
            found = e;
        }
        return found;
    }
}
