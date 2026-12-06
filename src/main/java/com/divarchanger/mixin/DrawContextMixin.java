package com.divarchanger.mixin;

import com.divarchanger.DivarChangerClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(DrawContext.class)
public class DrawContextMixin {
    @ModifyVariable(
            method = "drawText(Lnet/minecraft/client/font/TextRenderer;Lnet/minecraft/text/Text;IIIZ)I",
            at = @At("HEAD"),
            argsOnly = true
    )
    private Text onDrawText(Text text) {
        if (DivarChangerClient.renderingScoreboard && text != null) {
            return DivarChangerClient.transformScoreboardText(text);
        }
        return text;
    }
}
