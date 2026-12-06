package com.divarchanger.mixin;

import com.divarchanger.DivarChangerClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.scoreboard.ScoreboardObjective;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(InGameHud.class)
public class InGameHudMixin {
    @Inject(method = "renderScoreboardSidebar", at = @At("HEAD"))
    private void onScoreboardHead(DrawContext context, ScoreboardObjective objective, CallbackInfo ci) {
        DivarChangerClient.renderingScoreboard = true;
    }

    @Inject(method = "renderScoreboardSidebar", at = @At("RETURN"))
    private void onScoreboardReturn(DrawContext context, ScoreboardObjective objective, CallbackInfo ci) {
        DivarChangerClient.renderingScoreboard = false;
    }
}
