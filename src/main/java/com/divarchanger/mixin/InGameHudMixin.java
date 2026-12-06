package com.divarchanger.mixin;

import com.divarchanger.DivarChangerClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.render.RenderTickCounter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(InGameHud.class)
public class InGameHudMixin {
    @Inject(
            method = "renderScoreboardSidebar(Lnet/minecraft/client/gui/DrawContext;Lnet/minecraft/client/render/RenderTickCounter;)V",
            at = @At("HEAD")
    )
    private void onScoreboardHead(DrawContext context, RenderTickCounter tickCounter, CallbackInfo ci) {
        DivarChangerClient.renderingScoreboard = true;
    }

    @Inject(
            method = "renderScoreboardSidebar(Lnet/minecraft/client/gui/DrawContext;Lnet/minecraft/client/render/RenderTickCounter;)V",
            at = @At("RETURN")
    )
    private void onScoreboardReturn(DrawContext context, RenderTickCounter tickCounter, CallbackInfo ci) {
        DivarChangerClient.renderingScoreboard = false;
    }
}
