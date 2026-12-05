package com.divarchanger;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import org.lwjgl.glfw.GLFW;

import java.util.Locale;

public class DivarConfigScreen extends Screen {
    private final Screen parent;
    private TextFieldWidget customBuyerField;
    private TextFieldWidget minRepeatField;
    private TextFieldWidget maxRepeatField;
    private TextFieldWidget productCountField;
    private TextFieldWidget productPriceField;
    private TextFieldWidget blacklistInputField;
    private int blacklistPage = 0;

    public DivarConfigScreen(Screen parent) {
        super(Text.literal("DivarChanger Control Panel"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        this.clearChildren();
        int left = this.width / 2 - 204, top = this.height / 2 - 124, right = left + 408;

        this.addDrawableChild(ButtonWidget.builder(Text.literal("✕").formatted(Formatting.RED, Formatting.BOLD), b -> this.close())
                .dimensions(right - 22, top + 3, 18, 16).build());

        int lx = left + 8, cw = 168;
        this.addDrawableChild(ButtonWidget.builder(Text.literal("Mod: ").formatted(Formatting.GRAY)
                .append(Text.literal(DivarChangerClient.masterEnabled ? "ON" : "OFF").formatted(DivarChangerClient.masterEnabled ? Formatting.GREEN : Formatting.RED, Formatting.BOLD)),
                b -> { DivarChangerClient.masterEnabled = !DivarChangerClient.masterEnabled; DivarChangerClient.saveSettings(); this.init(); })
                .dimensions(lx, top + 37, cw, 17).build());

        Formatting mc = "RANDOM".equals(DivarChangerClient.buyerMode) ? Formatting.GREEN : ("CUSTOM".equals(DivarChangerClient.buyerMode) ? Formatting.AQUA : Formatting.GRAY);
        this.addDrawableChild(ButtonWidget.builder(Text.literal("Mode: ").formatted(Formatting.GRAY)
                .append(Text.literal(DivarChangerClient.buyerMode).formatted(mc, Formatting.BOLD)),
                b -> {
                    DivarChangerClient.buyerMode = "RANDOM".equals(DivarChangerClient.buyerMode) ? "CUSTOM" : ("CUSTOM".equals(DivarChangerClient.buyerMode) ? "OFF" : "RANDOM");
                    DivarChangerClient.saveSettings(); this.init();
                }).dimensions(lx, top + 56, cw, 17).build());

        this.addDrawableChild(ButtonWidget.builder(Text.literal("Quick Fake: ").formatted(Formatting.GRAY)
                .append(Text.literal(DivarChangerClient.quickFakeEnabled ? "ON" : "OFF").formatted(DivarChangerClient.quickFakeEnabled ? Formatting.GREEN : Formatting.RED, Formatting.BOLD)),
                b -> { DivarChangerClient.quickFakeEnabled = !DivarChangerClient.quickFakeEnabled; DivarChangerClient.saveSettings(); this.init(); })
                .dimensions(lx, top + 75, cw, 17).build());

        int splitCnt = DivarChangerClient.getSelectedProduct().count;
        this.addDrawableChild(ButtonWidget.builder(Text.literal("Split x" + splitCnt + ": ").formatted(Formatting.GRAY)
                .append(Text.literal(DivarChangerClient.split4xEnabled ? "ON" : "OFF").formatted(DivarChangerClient.split4xEnabled ? Formatting.GREEN : Formatting.RED, Formatting.BOLD)),
                b -> { DivarChangerClient.split4xEnabled = !DivarChangerClient.split4xEnabled; DivarChangerClient.saveSettings(); this.init(); })
                .dimensions(lx, top + 94, cw, 17).build());

        this.addDrawableChild(ButtonWidget.builder(Text.literal("Auto SS: ").formatted(Formatting.GRAY)
                .append(Text.literal(DivarChangerClient.autoScreenshot ? "ON" : "OFF").formatted(DivarChangerClient.autoScreenshot ? Formatting.GREEN : Formatting.RED, Formatting.BOLD)),
                b -> { DivarChangerClient.autoScreenshot = !DivarChangerClient.autoScreenshot; DivarChangerClient.saveSettings(); this.init(); })
                .dimensions(lx, top + 113, cw, 17).build());

        this.addDrawableChild(ButtonWidget.builder(Text.literal("Timer: ").formatted(Formatting.GRAY)
                .append(Text.literal(DivarChangerClient.getTimerLabel()).formatted(DivarChangerClient.timerPreset > 0 ? Formatting.GREEN : Formatting.DARK_GRAY, Formatting.BOLD)),
                b -> { DivarChangerClient.timerPreset = (DivarChangerClient.timerPreset + 1) % 4; DivarChangerClient.resetTimer(); DivarChangerClient.saveSettings(); this.init(); })
                .dimensions(lx, top + 132, cw, 17).build());

        this.addDrawableChild(ButtonWidget.builder(Text.literal("Test").formatted(Formatting.YELLOW),
                b -> DivarChangerClient.executeFakeSale(MinecraftClient.getInstance(), false)).dimensions(lx, top + 152, 48, 17).build());
        this.addDrawableChild(ButtonWidget.builder(Text.literal("Fake Sale").formatted(Formatting.GREEN, Formatting.BOLD),
                b -> { MinecraftClient m = MinecraftClient.getInstance(); m.setScreen(null); DivarChangerClient.enqueueFakeSale(); }).dimensions(lx + 51, top + 152, 64, 17).build());
        this.addDrawableChild(ButtonWidget.builder(Text.literal("Reset $").formatted(Formatting.GOLD),
                b -> { DivarChangerClient.fakeBankOffset = 0; DivarChangerClient.saveSettings(); }).dimensions(lx + 118, top + 152, 50, 17).build());
// === END PART 2A ===
              int rx = left + 186;
        this.customBuyerField = new TextFieldWidget(this.textRenderer, rx, top + 36, 126, 16, Text.literal("Custom Buyer"));
        this.customBuyerField.setMaxLength(20);
        this.customBuyerField.setText(DivarChangerClient.customBuyer);
        this.customBuyerField.setChangedListener(v -> { if (!v.trim().isEmpty()) { DivarChangerClient.customBuyer = v.trim(); DivarChangerClient.saveSettings(); } });
        this.addDrawableChild(this.customBuyerField);

        this.minRepeatField = new TextFieldWidget(this.textRenderer, rx + 131, top + 36, 38, 16, Text.literal("Min"));
        this.minRepeatField.setMaxLength(3);
        this.minRepeatField.setText(String.valueOf(DivarChangerClient.minRepeat));
        this.minRepeatField.setChangedListener(v -> updateRepeatBounds());
        this.addDrawableChild(this.minRepeatField);

        this.maxRepeatField = new TextFieldWidget(this.textRenderer, rx + 173, top + 36, 41, 16, Text.literal("Max"));
        this.maxRepeatField.setMaxLength(3);
        this.maxRepeatField.setText(String.valueOf(DivarChangerClient.maxRepeat));
        this.maxRepeatField.setChangedListener(v -> updateRepeatBounds());
        this.addDrawableChild(this.maxRepeatField);

        DivarChangerClient.ProductEntry selProd = DivarChangerClient.getSelectedProduct();
        this.addDrawableChild(ButtonWidget.builder(Text.literal(selProd.plainName).formatted(Formatting.GREEN, Formatting.BOLD),
                b -> {
                    if (!DivarChangerClient.products.isEmpty()) {
                        DivarChangerClient.selectedProductIndex = (DivarChangerClient.selectedProductIndex + 1) % DivarChangerClient.products.size();
                        DivarChangerClient.syncDraftFromSelected();
                        DivarChangerClient.saveSettings(); this.init();
                    }
                }).dimensions(rx, top + 66, 118, 16).build());

        this.productCountField = new TextFieldWidget(this.textRenderer, rx + 122, top + 66, 38, 16, Text.literal("Cnt"));
        this.productCountField.setMaxLength(3);
        this.productCountField.setText(String.valueOf(DivarChangerClient.draftCount));
        this.productCountField.setChangedListener(v -> updateProductPricing());
        this.addDrawableChild(this.productCountField);

        this.productPriceField = new TextFieldWidget(this.textRenderer, rx + 164, top + 66, 50, 16, Text.literal("Price"));
        this.productPriceField.setMaxLength(9);
        this.productPriceField.setText(String.valueOf(DivarChangerClient.draftPrice));
        this.productPriceField.setChangedListener(v -> updateProductPricing());
        this.addDrawableChild(this.productPriceField);

        this.addDrawableChild(ButtonWidget.builder(
                Text.literal("Auto-Rotate: ").formatted(Formatting.GRAY)
                        .append(Text.literal(DivarChangerClient.autoRotateProducts ? "ON" : "OFF")
                                .formatted(DivarChangerClient.autoRotateProducts ? Formatting.GREEN : Formatting.RED, Formatting.BOLD)),
                b -> { DivarChangerClient.autoRotateProducts = !DivarChangerClient.autoRotateProducts; DivarChangerClient.saveSettings(); this.init(); })
                .dimensions(rx, top + 84, 96, 16).build());

        this.addDrawableChild(ButtonWidget.builder(Text.literal("+ Hand").formatted(Formatting.GREEN, Formatting.BOLD),
                b -> { DivarChangerClient.addMainHandProduct(MinecraftClient.getInstance(), DivarChangerClient.draftCount, DivarChangerClient.draftPrice); this.init(); })
                .dimensions(rx + 100, top + 84, 64, 16).build());

        this.addDrawableChild(ButtonWidget.builder(Text.literal("Delete").formatted(Formatting.RED),
                b -> { DivarChangerClient.deleteSelectedProduct(); this.init(); })
                .dimensions(rx + 168, top + 84, 46, 16).build());

        this.blacklistInputField = new TextFieldWidget(this.textRenderer, rx, top + 114, 166, 15, Text.literal("Blacklist"));
        this.blacklistInputField.setMaxLength(20);
        this.addDrawableChild(this.blacklistInputField);

        this.addDrawableChild(ButtonWidget.builder(Text.literal("+ Add").formatted(Formatting.GREEN, Formatting.BOLD), b -> addBl())
                .dimensions(rx + 170, top + 114, 44, 15).build());

        int pages = Math.max(1, (int) Math.ceil(DivarChangerClient.blacklist.size() / 2.0));
        if (blacklistPage >= pages) blacklistPage = pages - 1;
        int start = blacklistPage * 2;
        for (int i = 0; i < 2 && (start + i) < DivarChangerClient.blacklist.size(); i++) {
            String bn = DivarChangerClient.blacklist.get(start + i);
            this.addDrawableChild(ButtonWidget.builder(Text.literal("✕ " + bn).setStyle(Style.EMPTY.withColor(0xFF7675)),
                    b -> { DivarChangerClient.removeFromBlacklist(bn); this.init(); })
                    .dimensions(rx + (i * 109), top + 132, 105, 16).build());
        }

        this.addDrawableChild(ButtonWidget.builder(Text.literal("<"), b -> { if (blacklistPage > 0) { blacklistPage--; this.init(); } })
                .dimensions(rx, top + 151, 24, 14).build());
        this.addDrawableChild(ButtonWidget.builder(Text.literal(">"), b -> { if (blacklistPage < Math.max(0, (DivarChangerClient.blacklist.size() - 1) / 2)) { blacklistPage++; this.init(); } })
                .dimensions(rx + 190, top + 151, 24, 14).build());
    }

    private void updateRepeatBounds() {
        try { int lo = Integer.parseInt(this.minRepeatField.getText().trim()); if (lo >= 1) DivarChangerClient.minRepeat = lo; } catch (Exception ignored) {}
        try { int hi = Integer.parseInt(this.maxRepeatField.getText().trim()); if (hi >= DivarChangerClient.minRepeat) DivarChangerClient.maxRepeat = hi; } catch (Exception ignored) {}
        DivarChangerClient.saveSettings();
    }

    private void updateProductPricing() {
        try { int c = Integer.parseInt(this.productCountField.getText().trim()); if (c >= 1) DivarChangerClient.draftCount = c; } catch (Exception ignored) {}
        try { long p = Long.parseLong(this.productPriceField.getText().trim()); if (p >= 1L) DivarChangerClient.draftPrice = p; } catch (Exception ignored) {}
        DivarChangerClient.ProductEntry sel = DivarChangerClient.getSelectedProduct();
        sel.count = DivarChangerClient.draftCount;
        sel.price = DivarChangerClient.draftPrice;
        DivarChangerClient.saveProducts();
    }

    private void addBl() {
        if (this.blacklistInputField == null) return;
        String v = this.blacklistInputField.getText().trim();
        if (!v.isEmpty()) {
            DivarChangerClient.addToBlacklist(v);
            this.blacklistInputField.setText("");
            blacklistPage = Math.min(blacklistPage, Math.max(0, (DivarChangerClient.blacklist.size() - 1) / 2));
            this.init();
        }
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if ((keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) && this.blacklistInputField != null && this.blacklistInputField.isFocused()) {
            addBl(); return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }
// === END PART 2B ===
    @Override
    public void renderBackground(DrawContext ctx, int mx, int my, float d) {
        super.renderBackground(ctx, mx, my, d);
        int left = this.width / 2 - 204, top = this.height / 2 - 124, right = left + 408, bottom = top + 248;

        ctx.fill(left, top, right, bottom, 0xF00B1115);
        ctx.fill(left, top, right, top + 22, 0xFF0E221B);
        ctx.fill(left, top, right, top + 2, 0xFF10B981);
        ctx.drawBorder(left, top, 408, 248, 0xFF1F3B33);
        ctx.fill(left + 1, top + 22, right - 1, top + 23, 0xFF10B981);

        ctx.fill(left + 181, top + 26, left + 182, top + 169, 0xFF1D332D);
        ctx.fill(left + 8, top + 26, left + 10, top + 34, 0xFF10B981);
        ctx.fill(left + 186, top + 26, left + 188, top + 34, 0xFF10B981);
        ctx.fill(left + 186, top + 56, left + 188, top + 64, 0xFF10B981);
        ctx.fill(left + 186, top + 104, left + 188, top + 112, 0xFF10B981);

        int sTop = top + 173, sBot = bottom - 6;
        ctx.fill(left + 8, sTop, right - 8, sBot, 0xFF081210);
        ctx.fill(left + 8, sTop, left + 11, sBot, DivarChangerClient.masterEnabled ? 0xFF10B981 : 0xFFEF4444);
        ctx.drawBorder(left + 8, sTop, 392, sBot - sTop, DivarChangerClient.masterEnabled ? 0xFF184A3C : 0xFF4A1D24);
    }

    @Override
    public void render(DrawContext ctx, int mx, int my, float d) {
        super.render(ctx, mx, my, d);
        int left = this.width / 2 - 204, top = this.height / 2 - 124, rx = left + 186, sx = left + 16, sy = top + 177;

        ctx.fill(left + 8, top + 5, left + 27, top + 17, 0xFF10B981);
        ctx.drawTextWithShadow(this.textRenderer, Text.literal("DV").formatted(Formatting.BLACK, Formatting.BOLD), left + 12, top + 7, 0x000000);
        ctx.drawTextWithShadow(this.textRenderer, Text.literal("DIVAR CHANGER").setStyle(Style.EMPTY.withColor(0x34D399).withBold(true)), left + 32, top + 7, 0xFFFFFF);
        ctx.drawTextWithShadow(this.textRenderer, Text.literal("• Emerald Edition").formatted(Formatting.GRAY), left + 118, top + 7, 0xAAAAAA);

        ctx.drawTextWithShadow(this.textRenderer, Text.literal("SYSTEM CONTROLS").setStyle(Style.EMPTY.withColor(0x6EE7B7)), left + 14, top + 26, 0xFFFFFF);
        ctx.drawTextWithShadow(this.textRenderer, Text.literal("Custom Buyer:").setStyle(Style.EMPTY.withColor(0x6EE7B7)), rx + 6, top + 26, 0xFFFFFF);
        ctx.drawTextWithShadow(this.textRenderer, Text.literal("Min / Max:").formatted(Formatting.GRAY), rx + 131, top + 26, 0xCCCCCC);
        ctx.drawTextWithShadow(this.textRenderer, Text.literal("Product:").setStyle(Style.EMPTY.withColor(0x6EE7B7)), rx + 6, top + 56, 0xFFFFFF);
        ctx.drawTextWithShadow(this.textRenderer, Text.literal("Cnt:").formatted(Formatting.GRAY), rx + 122, top + 56, 0xCCCCCC);
        ctx.drawTextWithShadow(this.textRenderer, Text.literal("Price ($):").formatted(Formatting.GRAY), rx + 164, top + 56, 0xCCCCCC);
        ctx.drawTextWithShadow(this.textRenderer, Text.literal("Blacklist (Tap to remove):").setStyle(Style.EMPTY.withColor(0x6EE7B7)), rx + 6, top + 104, 0xFFFFFF);

        int pages = Math.max(1, (int) Math.ceil(DivarChangerClient.blacklist.size() / 2.0));
        ctx.drawCenteredTextWithShadow(this.textRenderer, Text.literal("Page " + (blacklistPage + 1) + "/" + pages).formatted(Formatting.GRAY), rx + 107, top + 154, 0xAAAAAA);

        boolean act = DivarChangerClient.masterEnabled && !"OFF".equals(DivarChangerClient.buyerMode);
        ctx.drawTextWithShadow(this.textRenderer, Text.literal("STATUS OVERVIEW: ").setStyle(Style.EMPTY.withColor(0x34D399).withBold(true))
                .append(Text.literal(act ? "● ACTIVE" : (DivarChangerClient.masterEnabled ? "● STANDBY" : "● DISABLED"))
                        .formatted(act ? Formatting.GREEN : (DivarChangerClient.masterEnabled ? Formatting.YELLOW : Formatting.RED), Formatting.BOLD)), sx, sy, 0xFFFFFF);

        boolean eq = DivarChangerClient.masterEnabled && DivarChangerClient.quickFakeEnabled;
        boolean es = DivarChangerClient.masterEnabled && DivarChangerClient.split4xEnabled;
        ctx.drawTextWithShadow(this.textRenderer, Text.literal("Mod:").formatted(Formatting.GRAY)
                .append(Text.literal(DivarChangerClient.masterEnabled ? "ON" : "OFF").formatted(DivarChangerClient.masterEnabled ? Formatting.GREEN : Formatting.RED, Formatting.BOLD))
                .append(Text.literal(" | Mode:").formatted(Formatting.DARK_GRAY))
                .append(Text.literal(DivarChangerClient.buyerMode).formatted("RANDOM".equals(DivarChangerClient.buyerMode) ? Formatting.GREEN : ("CUSTOM".equals(DivarChangerClient.buyerMode) ? Formatting.AQUA : Formatting.RED), Formatting.BOLD))
                .append(Text.literal(" | QFake:").formatted(Formatting.DARK_GRAY))
                .append(Text.literal(eq ? "ON" : "OFF").formatted(eq ? Formatting.GREEN : Formatting.RED, Formatting.BOLD))
                .append(Text.literal(" | Split:").formatted(Formatting.DARK_GRAY))
                .append(Text.literal(es ? "ON" : "OFF").formatted(es ? Formatting.GREEN : Formatting.RED, Formatting.BOLD))
                .append(Text.literal(" | SS:").formatted(Formatting.DARK_GRAY))
                .append(Text.literal(DivarChangerClient.autoScreenshot ? "ON" : "OFF").formatted(DivarChangerClient.autoScreenshot ? Formatting.GREEN : Formatting.RED, Formatting.BOLD)), sx, sy + 14, 0xFFFFFF);

        DivarChangerClient.ProductEntry sel = DivarChangerClient.getSelectedProduct();
        String itemInfo = DivarChangerClient.autoRotateProducts
                ? "Auto-Rotate (" + DivarChangerClient.products.size() + " items)"
                : sel.plainName + " (x" + sel.count + " • $" + sel.price + ")";
        ctx.drawTextWithShadow(this.textRenderer, Text.literal("Item: ").formatted(Formatting.GRAY)
                .append(Text.literal(itemInfo).setStyle(Style.EMPTY.withColor(0x6EE7B7).withBold(true)))
                .append(Text.literal(" | Repeat: ").formatted(Formatting.DARK_GRAY))
                .append(Text.literal(DivarChangerClient.minRepeat + "-" + DivarChangerClient.maxRepeat + "x").formatted(Formatting.AQUA, Formatting.BOLD)), sx, sy + 27, 0xFFFFFF);

        String bankStr = DivarChangerClient.lastKnownRealBalance >= 0
                ? String.format(Locale.US, "$%,d (+$%,d)", DivarChangerClient.lastKnownRealBalance, DivarChangerClient.fakeBankOffset)
                : String.format(Locale.US, "+$%,d", DivarChangerClient.fakeBankOffset);
        String buyerStr = (!DivarChangerClient.masterEnabled || "OFF".equals(DivarChangerClient.buyerMode)) ? "OFF"
                : ("RANDOM".equals(DivarChangerClient.buyerMode)
                ? ((!DivarChangerClient.currentRandomBuyer.isEmpty() && DivarChangerClient.remainingRandomUses > 0) ? DivarChangerClient.currentRandomBuyer + " (" + DivarChangerClient.remainingRandomUses + ")" : "Auto")
                : DivarChangerClient.customBuyer);
        ctx.drawTextWithShadow(this.textRenderer, Text.literal("Buyer: ").formatted(Formatting.GRAY)
                .append(Text.literal(buyerStr).setStyle(Style.EMPTY.withColor(0xF7A8D8)))
                .append(Text.literal(" | Bank SS: ").formatted(Formatting.DARK_GRAY))
                .append(Text.literal(bankStr).formatted(Formatting.GREEN, Formatting.BOLD)), sx, sy + 40, 0xFFFFFF);

        boolean et = DivarChangerClient.masterEnabled && DivarChangerClient.timerPreset > 0;
        String ts = et ? DivarChangerClient.getTimerLabel() + (DivarChangerClient.timerTicksRemaining > 0 ? String.format(" (%d:%02d)", (DivarChangerClient.timerTicksRemaining / 20) / 60, (DivarChangerClient.timerTicksRemaining / 20) % 60) : "") : "OFF";
        ctx.drawTextWithShadow(this.textRenderer, Text.literal("Timer: ").formatted(Formatting.GRAY)
                .append(Text.literal(ts).formatted(et ? Formatting.GOLD : Formatting.RED, Formatting.BOLD))
                .append(Text.literal(" | Blacklist: ").formatted(Formatting.DARK_GRAY))
                .append(Text.literal(DivarChangerClient.blacklist.size() + " Blocked").formatted(Formatting.YELLOW, Formatting.BOLD))
                .append(Text.literal(" | Anti-Mavadforosh: ").formatted(Formatting.DARK_GRAY))
                .append(Text.literal("ON").formatted(Formatting.GREEN, Formatting.BOLD)), sx, sy + 53, 0xFFFFFF);
    }

    @Override
    public void close() {
        if (this.client != null) this.client.setScreen(this.parent);
    }
}
// === END PART 2C (FINAL) ===
