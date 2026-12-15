package com.divarchanger.mixin;

import com.divarchanger.DivarChangerClient;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.RenderTickCounter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public class GameRendererMixin {
    @Inject(method = "render", at = @At("HEAD"))
    private void onRenderHead(RenderTickCounter tickCounter, boolean tick, CallbackInfo ci) {
        DivarChangerClient.onFrameStart();
    }

    @Inject(method = "render", at = @At("RETURN"))
    private void onRenderReturn(RenderTickCounter tickCounter, boolean tick, CallbackInfo ci) {
        DivarChangerClient.onFrameEnd();
    }
}
