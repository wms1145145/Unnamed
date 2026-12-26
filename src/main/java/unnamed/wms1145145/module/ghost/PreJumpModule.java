package unnamed.wms1145145.module.ghost;

import unnamed.wms1145145.util.PlayerUtils;
import unnamed.wms1145145.module.Category;
import unnamed.wms1145145.module.Module;
import unnamed.wms1145145.module.ModuleManager;
import unnamed.wms1145145.module.setting.ButtonSetting;
import unnamed.wms1145145.module.setting.SliderSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.network.play.server.S0BPacketAnimation;
import net.minecraft.network.play.server.S12PacketEntityVelocity;
import net.minecraft.network.play.server.S27PacketExplosion;
import net.minecraft.potion.Potion;

/**
 * Ghost jump reset. Swings from nearby attackers arrive before the knockback
 * does, so jumping inside that window (under ~50ms) removes almost all of it.
 */
public class PreJumpModule extends Module {
    public static PreJumpModule instance;
    public static SliderSetting chance, range, fov, delay, delayMax, offset;
    public static ButtonSetting playersOnly, weaponOnly;
    private static boolean explosion;
    private static Entity pendingAttacker;
    private static long lastJump, jumpAt;
    // Simulated space bar: pressed through the real keybinding pipeline and
    // released 80-130ms later, never a direct setJumping() call.
    private static boolean jumpHeld;
    private static long jumpReleaseAt;

    public PreJumpModule(int key) {
        super("PreJump", Category.ghost, key);
        instance = this;
    }

    public void link() {
        chance = (SliderSetting) ModuleManager.setting(this, "Chance");
        range = (SliderSetting) ModuleManager.setting(this, "Range");
        fov = (SliderSetting) ModuleManager.setting(this, "FOV");
        delay = (SliderSetting) ModuleManager.setting(this, "Delay");
        delayMax = (SliderSetting) ModuleManager.setting(this, "Max delay");
        offset = (SliderSetting) ModuleManager.setting(this, "Offset");
        playersOnly = (ButtonSetting) ModuleManager.setting(this, "Players only");
        weaponOnly = (ButtonSetting) ModuleManager.setting(this, "Weapon only");
    }

    public static boolean on() {
        return instance != null && instance.isEnabled();
    }

    @Override
    public boolean onReceivePacket(net.minecraft.network.Packet packet, net.minecraft.network.INetHandler handler) {
        if (packet instanceof S27PacketExplosion) {
            S27PacketExplosion p = (S27PacketExplosion) packet;
            if (Minecraft.getMinecraft().thePlayer.getDistanceSq(p.getX(), p.getY(), p.getZ()) <= 36.0) {
                explosion = true;
            }
            return true;
        }
        if (packet instanceof S0BPacketAnimation) {
            S0BPacketAnimation p = (S0BPacketAnimation) packet;
            if (p.getAnimationType() == 0) {
                Entity entity = Minecraft.getMinecraft().theWorld.getEntityByID(p.getEntityID());
                tryJump(entity);
            }
        }
        return true;
    }

    @Override
    public void onKnockback(S12PacketEntityVelocity p, long now) {
        if (explosion) {
            return;
        }
        tryJump(null);
    }

    /**
     * Trigger path: a swing or knockback just arrived. Only cheap spam
     * guards run here; the real judgement happens after the drawn delay, so
     * range/FOV/offset are evaluated against where everyone is at the
     * moment of the jump, not the moment of the packet.
     */
    private static void tryJump(Entity attacker) {
        long now = System.currentTimeMillis();
        if (now - lastJump < 400L) {
            return;
        }
        if (attacker != null && !(attacker instanceof EntityLivingBase)) {
            return;
        }
        pendingAttacker = attacker;
        long ms = (long) delay.getInput();
        long mx = (long) delayMax.getInput();
        if (mx > ms) {
            ms += (long) (Math.random() * (mx - ms));
        }
        jumpAt = now + Math.max(0L, ms);
    }

    /** Full judgement, run when the delay expires. Jump only if all pass. */
    private static boolean shouldJumpNow(Minecraft mc) {
        if (!mc.thePlayer.onGround || !mc.thePlayer.isSprinting()) {
            return false;
        }
        if (PlayerUtils.inLiquid() || mc.thePlayer.isRiding() || mc.thePlayer.isPotionActive(Potion.jump)) {
            return false;
        }
        if (pendingAttacker != null) {
            EntityLivingBase target = (EntityLivingBase) pendingAttacker;
            if (target == mc.thePlayer || target.isDead) {
                return false;
            }
            if (mc.thePlayer.getDistanceSqToEntity(target) > range.getInput() * range.getInput()) {
                return false;
            }
            if (!PlayerUtils.facingPlayer(target, (float) fov.getInput())) {
                return false;
            }
            double dx = target.posX - mc.thePlayer.posX;
            double dz = target.posZ - mc.thePlayer.posZ;
            float needYaw = (float) (Math.atan2(dz, dx) * 180.0 / Math.PI) - 90.0F;
            float diff = net.minecraft.util.MathHelper.wrapAngleTo180_float(mc.thePlayer.rotationYaw - needYaw);
            if (Math.abs(diff) > (float) offset.getInput()) {
                return false;
            }
            if (playersOnly.enabled && !(target instanceof EntityPlayer)) {
                return false;
            }
            if (weaponOnly.enabled && !PlayerUtils.holdingWeapon(target)) {
                return false;
            }
        }
        if (chance.getInput() != 100.0 && !(Math.random() < chance.getInput() / 100.0)) {
            return false;
        }
        return true;
    }

    @Override
    public void onUpdateEntityActionState() {
        Minecraft mc = Minecraft.getMinecraft();
        if (jumpAt != 0L && System.currentTimeMillis() >= jumpAt) {
            jumpAt = 0L;
            if (shouldJumpNow(mc)) {
                lastJump = System.currentTimeMillis();
                pressJump(mc);
            }
            pendingAttacker = null;
        }
    }

    @Override
    public void onUpdate() {
        explosion = false;
        if (jumpHeld && System.currentTimeMillis() >= jumpReleaseAt) {
            jumpHeld = false;
            KeyBinding.setKeyBindState(mc.gameSettings.keyBindJump.getKeyCode(),
                    GameSettings.isKeyDown(mc.gameSettings.keyBindJump));
        }
    }

    private static void pressJump(Minecraft mc) {
        jumpHeld = true;
        jumpReleaseAt = System.currentTimeMillis() + 80L + (long) (Math.random() * 50.0);
        KeyBinding.setKeyBindState(mc.gameSettings.keyBindJump.getKeyCode(), true);
    }

    @Override
    public void onDisable() {
        explosion = false;
        lastJump = 0L;
        jumpAt = 0L;
        pendingAttacker = null;
        if (jumpHeld) {
            jumpHeld = false;
            KeyBinding.setKeyBindState(mc.gameSettings.keyBindJump.getKeyCode(),
                    GameSettings.isKeyDown(mc.gameSettings.keyBindJump));
        }
    }
}
