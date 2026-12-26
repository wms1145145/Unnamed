package unnamed.wms1145145.module.ghost;

import net.minecraft.entity.Entity;
import unnamed.wms1145145.module.Category;
import unnamed.wms1145145.util.PlayerUtils;
import unnamed.wms1145145.module.Module;
import unnamed.wms1145145.module.ModuleManager;
import unnamed.wms1145145.module.setting.ButtonSetting;
import unnamed.wms1145145.module.setting.SliderSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.init.Items;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;

import java.util.List;

/**
 * Ghost eagle, ported from the Myau reference: sneaks automatically when the
 * next tick's motion would carry you off the edge, with a random re-arm
 * delay, forward/pitch gating, blocks-only requirement and right-click
 * alignment so blocks are placed on the grid instead of being eaten by the
 * sneak state.
 */
public class EagleModule extends Module {
    public static EagleModule instance;
    public static SliderSetting minDelay, maxDelay, offset;
    public static ButtonSetting align, directionCheck, pitchCheck, blocksOnly;
    private int delayTicksRemaining;

    public EagleModule(int key) {
        super("Eagle", Category.ghost, key);
        instance = this;
    }

    public void link() {
        minDelay = (SliderSetting) ModuleManager.setting(this, "Min delay");
        maxDelay = (SliderSetting) ModuleManager.setting(this, "Max delay");
        offset = (SliderSetting) ModuleManager.setting(this, "Offset");
        align = (ButtonSetting) ModuleManager.setting(this, "Align");
        directionCheck = (ButtonSetting) ModuleManager.setting(this, "Direction check");
        pitchCheck = (ButtonSetting) ModuleManager.setting(this, "Pitch check");
        blocksOnly = (ButtonSetting) ModuleManager.setting(this, "Blocks only");
    }

    public static boolean on() {
        return instance != null && instance.isEnabled();
    }

    private static Minecraft mc() {
        return Minecraft.getMinecraft();
    }

    /**
     * The acceleration the current movement input would apply this tick,
     * vanilla moveFlying maths with ground friction 0.1.
     */
    private static double[] inputAcceleration() {
        Minecraft mc = mc();
        double forward = PlayerUtils.forwardInput();
        double strafe = PlayerUtils.strafeInput();
        double dist = strafe * strafe + forward * forward;
        if (dist >= 1.0E-4) {
            dist = MathHelper.sqrt_double(dist);
            if (dist < 1.0) {
                dist = 1.0;
            }
            double f = 0.1 / dist;
            strafe *= f;
            forward *= f;
            float sin = MathHelper.sin(mc.thePlayer.rotationYaw * 0.017453292f);
            float cos = MathHelper.cos(mc.thePlayer.rotationYaw * 0.017453292f);
            return new double[]{strafe * cos - forward * sin, forward * cos + strafe * sin};
        }
        return new double[]{0.0, 0.0};
    }

    /**
     * True when stepping by the given motion (offset scaled by the Offset
     * setting) one block down would not collide with anything: standing on
     * the edge, the next step falls.
     */
    private static boolean narrowOffsetCollisionFree(double motionX, double motionY, double motionZ, double factor) {
        Minecraft mc = mc();
        AxisAlignedBB box = mc.thePlayer.getEntityBoundingBox().offset(motionX * factor, motionY, motionZ * factor);
        List colliding = mc.theWorld.getCollidingBoundingBoxes(mc.thePlayer, box);
        return colliding == null || colliding.isEmpty();
    }

    private static boolean isNearEdge() {
        double[] movement = inputAcceleration();
        return narrowOffsetCollisionFree(mc().thePlayer.motionX + movement[0], -1.0,
                mc().thePlayer.motionZ + movement[1], offset.getInput() / 100.0);
    }

    private static boolean holdingPlaceableBlock() {
        ItemStack stack = mc().thePlayer.getHeldItem();
        return stack != null && stack.getItem() instanceof ItemBlock && stack.getItem() != Items.redstone;
    }

    private boolean canActivate() {
        Minecraft mc = mc();
        if (directionCheck.enabled && mc.gameSettings.keyBindForward.isKeyDown()) {
            return false;
        }
        if (pitchCheck.enabled && mc.thePlayer.rotationPitch < 69.0f) {
            return false;
        }
        if (blocksOnly.enabled && !holdingPlaceableBlock()) {
            return false;
        }
        return mc.thePlayer.onGround;
    }

    private static float movementYawForInput(float yaw, float forward, float strafe) {
        if (strafe == 0.0f && forward == 0.0f) {
            return yaw;
        }
        return yaw - (float) Math.toDegrees(Math.atan2(strafe, forward));
    }

    /**
     * Called from the right-click hook. Returns true to cancel this place:
     * while sneaking at the edge, only let blocks go through when the
     * leading edge of the hitbox is grid aligned (|x and z misalignment
     * differ by less than 0.125), otherwise the block gets placed crooked.
     */
    public boolean onRightClickAlign() {
        Minecraft mc = mc();
        if (mc.currentScreen != null || !align.enabled || mc.gameSettings.keyBindSneak.isKeyDown() || !canActivate()) {
            return false;
        }
        if (delayTicksRemaining <= 0 && !isNearEdge()) {
            return false;
        }
        float movementYaw = movementYawForInput(mc.thePlayer.rotationYaw, PlayerUtils.forwardInput(), PlayerUtils.strafeInput()) - 180.0f;
        double rad = Math.toRadians(movementYaw);
        double xDirection = -MathHelper.sin((float) rad);
        double zDirection = MathHelper.cos((float) rad);
        if (Math.abs(xDirection) < 0.1 || Math.abs(zDirection) < 0.1) {
            return false;
        }
        AxisAlignedBB bounds = mc.thePlayer.getEntityBoundingBox();
        double xEdge = xDirection >= 0.0 ? bounds.maxX : bounds.minX;
        double zEdge = zDirection >= 0.0 ? bounds.maxZ : bounds.minZ;
        double xAlignment = Math.abs(xEdge - Math.rint(xEdge));
        double zAlignment = Math.abs(zEdge - Math.rint(zEdge));
        return Math.abs(xAlignment - zAlignment) > 0.125;
    }

    @Override
    public void onPostPlayerInput() {
        Minecraft mc = mc();
        if (mc.currentScreen != null || mc.thePlayer == null || mc.thePlayer.movementInput.sneak || !canActivate()) {
            return;
        }
        if (delayTicksRemaining > 0) {
            delayTicksRemaining--;
        }
        if (delayTicksRemaining == 0 && isNearEdge()) {
            // Re-arm with a drawn delay between Min and Max ticks.
            int lo = (int) minDelay.getInput();
            int hi = (int) maxDelay.getInput();
            if (lo > hi) {
                lo = hi;
            }
            delayTicksRemaining = lo + (int) ((hi - lo + 1) * Math.random());
        }
        if (delayTicksRemaining > 0 || isNearEdge()) {
            mc.thePlayer.movementInput.sneak = true;
            mc.thePlayer.movementInput.moveStrafe *= 0.3f;
            mc.thePlayer.movementInput.moveForward *= 0.3f;
        }
    }

    @Override
    public Entity getTarget() {
        return null;
    }

    @Override
    public void onDisable() {
        delayTicksRemaining = 0;
    }
}
