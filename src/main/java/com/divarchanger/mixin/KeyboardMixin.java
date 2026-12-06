package com.divarchanger.mixin;

import com.divarchanger.DivarChangerClient;
import net.minecraft.client.Keyboard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Keyboard.class)
public class KeyboardMixin {
    @Inject(method = "onKey", at = @At("HEAD"), cancellable = true)
    private void onKeyHead(long window, int key, int scancode, int action, int modifiers, CallbackInfo ci) {
        if (DivarChangerClient.handleRawKeyPress(key, scancode, action)) {
            ci.cancel();
        }
    }
}
