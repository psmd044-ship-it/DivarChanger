package com.divarchanger.mixin;

import com.divarchanger.DivarChangerClient;
import net.minecraft.client.Keyboard;
import net.minecraft.client.input.KeyInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Keyboard.class)
public class KeyboardMixin {
    @Inject(method = "onKey", at = @At("HEAD"), cancellable = true)
    private void onKeyHead(long window, int action, KeyInput input, CallbackInfo ci) {
        if (DivarChangerClient.handleRawKeyPress(action, input)) {
            ci.cancel();
        }
    }
}
