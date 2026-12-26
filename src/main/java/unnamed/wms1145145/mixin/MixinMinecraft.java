package unnamed.wms1145145.mixin;

import unnamed.wms1145145.hook.Hooks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.EntityRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public class MixinMinecraft {
    @Redirect(method = "runTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/EntityRenderer;getMouseOver(F)V"))
    private void clickgui$getMouseOver(EntityRenderer renderer, float partialTicks) {
        Hooks.getMouseOver();
    }
    @Inject(method = "rightClickMouse", at = @At("HEAD"), cancellable = true)
    private void clickgui$preRightClick(CallbackInfo ci) {
        if (Hooks.preRightClick()) {
            ci.cancel();
        }
    }

    @Inject(method = "clickMouse", at = @At("HEAD"), cancellable = true)
    private void clickgui$preClickMouse(CallbackInfo ci) {
        if (Hooks.preClickMouse()) {
            ci.cancel();
        }
    }
}
