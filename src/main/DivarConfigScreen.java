package com.divarchanger;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.MutableText;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import org.lwjgl.glfw.GLFW;

import java.nio.file.Files;

public class DivarConfigScreen extends Screen {
    private final Screen parent;
    private TextFieldWidget customBuyerField;
    private TextFieldWidget blacklistInputField;
    private int blacklistPage = 0;

    public DivarConfigScreen(Screen parent) {
        super(Text.literal("DivarChanger Control Panel"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        this.clearChildren();
        int cx = this.width / 2;
        int cy = this.height / 2;
        int cardW = 384;
        int cardH = 228;
        int left = cx - cardW / 2;
        int top = cy - cardH / 2;
        int right = left + cardW;

        this.addDrawableChild(ButtonWidget.builder(Text.literal("✕").formatted(Formatting.RED, Formatting.BOLD), btn -> this.close())
                .dimensions(right - 22, top + 4, 18, 16).build());

        int leftX = left + 8;
        int colW = 166;

        this.addDrawableChild(ButtonWidget.builder(
                Text.literal("Mod: ").formatted(Formatting.WHITE)
                        .append(Text.literal(DivarChangerClient.masterEnabled ? "ON" : "OFF")
                                .formatted(DivarChangerClient.masterEnabled ? Formatting.GREEN : Formatting.RED, Formatting.BOLD)),
                btn -> { DivarChangerClient.masterEnabled = !DivarChangerClient.masterEnabled; DivarChangerClient.saveSettings(); this.init(); })
                .dimensions(leftX, top + 27, colW, 18).build());

        Formatting modeColor = switch (DivarChangerClient.buyerMode) {
            case "RANDOM" -> Formatting.AQUA;
            case "CUSTOM" -> Formatting.LIGHT_PURPLE;
            default -> Formatting.GRAY;
        };
        String modeText = "RANDOM".equals(DivarChangerClient.buyerMode) ? "RANDOM (6-22x)" : DivarChangerClient.buyerMode;
        this.addDrawableChild(ButtonWidget.builder(
                Text.literal("Mode: ").formatted(Formatting.WHITE).append(Text.literal(modeText).formatted(modeColor, Formatting.BOLD)),
                btn -> {
                    DivarChangerClient.buyerMode = "RANDOM".equals(DivarChangerClient.buyerMode) ? "CUSTOM"
                            : ("CUSTOM".equals(DivarChangerClient.buyerMode) ? "OFF" : "RANDOM");
                    DivarChangerClient.saveSettings();
                    this.init();
                }).dimensions(leftX, top + 48, colW, 18).build());

        this.addDrawableChild(ButtonWidget.builder(
                Text.literal("Quick Fake: ").formatted(Formatting.WHITE)
                        .append(Text.literal(DivarChangerClient.quickFakeEnabled ? "ON" : "OFF")
                                .formatted(DivarChangerClient.quickFakeEnabled ? Formatting.GREEN : Formatting.RED, Formatting.BOLD)),
                btn -> { DivarChangerClient.quickFakeEnabled = !DivarChangerClient.quickFakeEnabled; DivarChangerClient.saveSettings(); this.init(); })
                .dimensions(leftX, top + 69, colW, 18).build());

        this.addDrawableChild(ButtonWidget.builder(
                Text.literal("Auto SS: ").formatted(Formatting.WHITE)
                        .append(Text.literal(DivarChangerClient.autoScreenshot ? "ON" : "OFF")
                                .formatted(DivarChangerClient.autoScreenshot ? Formatting.GREEN : Formatting.RED, Formatting.BOLD)),
                btn -> { DivarChangerClient.autoScreenshot = !DivarChangerClient.autoScreenshot; DivarChangerClient.saveSettings(); this.init(); })
                .dimensions(leftX, top + 90, colW, 18).build());

        this.addDrawableChild(ButtonWidget.builder(
                Text.literal("Timer: ").formatted(Formatting.WHITE)
                        .append(Text.literal(DivarChangerClient.getTimerLabel())
                                .formatted(DivarChangerClient.timerPreset > 0 ? Formatting.GOLD : Formatting.GRAY, Formatting.BOLD)),
                btn -> {
                    DivarChangerClient.timerPreset = (DivarChangerClient.timerPreset + 1) % 4;
                    DivarChangerClient.resetTimer();
                    DivarChangerClient.saveSettings();
                    this.init();
                }).dimensions(leftX, top + 111, colW, 18).build());

        this.addDrawableChild(ButtonWidget.builder(Text.literal("Test").formatted(Formatting.YELLOW),
                btn -> DivarChangerClient.executeFakeSale(MinecraftClient.getInstance(), false))
                .dimensions(leftX, top + 134, 80, 18).build());

        this.addDrawableChild(ButtonWidget.builder(Text.literal("Fake Sale").formatted(Formatting.AQUA, Formatting.BOLD),
                btn -> { MinecraftClient mc = MinecraftClient.getInstance(); mc.setScreen(null); DivarChangerClient.executeFakeSale(mc, true); })
                .dimensions(leftX + 86, top + 134, 80, 18).build());
// --- END OF 2A ---
        int rightX = left + 184;

        this.customBuyerField = new TextFieldWidget(this.textRenderer, rightX, top + 36, 192, 16, Text.literal("Custom Buyer"));
        this.customBuyerField.setMaxLength(24);
        this.customBuyerField.setText(DivarChangerClient.customBuyer);
        this.customBuyerField.setChangedListener(val -> {
            String trimmed = val.trim();
            if (!trimmed.isEmpty()) { DivarChangerClient.customBuyer = trimmed; DivarChangerClient.saveSettings(); }
        });
        this.addDrawableChild(this.customBuyerField);

        this.blacklistInputField = new TextFieldWidget(this.textRenderer, rightX, top + 66, 148, 16, Text.literal("Blacklist Name"));
        this.blacklistInputField.setMaxLength(24);
        this.addDrawableChild(this.blacklistInputField);

        this.addDrawableChild(ButtonWidget.builder(Text.literal("+ Add").formatted(Formatting.GREEN, Formatting.BOLD),
                btn -> submitBlacklistInput())
                .dimensions(rightX + 152, top + 66, 40, 16).build());

        int totalPages = Math.max(1, (int) Math.ceil(DivarChangerClient.blacklist.size() / 6.0));
        if (blacklistPage >= totalPages) blacklistPage = totalPages - 1;
        int startIndex = blacklistPage * 6;
        for (int i = 0; i < 6; i++) {
            int idx = startIndex + i;
            if (idx >= DivarChangerClient.blacklist.size()) break;
            String blockedName = DivarChangerClient.blacklist.get(idx);
            int bx = rightX + ((i % 2) * 98);
            int by = top + 86 + ((i / 2) * 18);
            this.addDrawableChild(ButtonWidget.builder(
                    Text.literal("✕ " + blockedName).setStyle(Style.EMPTY.withColor(0xFF7675)),
                    btn -> { DivarChangerClient.removeFromBlacklist(blockedName); this.init(); })
                    .dimensions(bx, by, 94, 16).build());
        }

        this.addDrawableChild(ButtonWidget.builder(Text.literal("<"), btn -> {
            if (blacklistPage > 0) { blacklistPage--; this.init(); }
        }).dimensions(rightX, top + 141, 22, 14).build());

        this.addDrawableChild(ButtonWidget.builder(Text.literal(">"), btn -> {
            int maxP = Math.max(0, (DivarChangerClient.blacklist.size() - 1) / 6);
            if (blacklistPage < maxP) { blacklistPage++; this.init(); }
        }).dimensions(rightX + 170, top + 141, 22, 14).build());
    }

    private void submitBlacklistInput() {
        if (this.blacklistInputField == null) return;
        String val = this.blacklistInputField.getText().trim();
        if (!val.isEmpty()) {
            DivarChangerClient.addToBlacklist(val);
            this.blacklistInputField.setText("");
            blacklistPage = Math.min(blacklistPage, Math.max(0, (DivarChangerClient.blacklist.size() - 1) / 6));
            this.init();
        }
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if ((keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER)
                && this.blacklistInputField != null && this.blacklistInputField.isFocused()) {
            submitBlacklistInput();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        super.renderBackground(context, mouseX, mouseY, delta);
        int cx = this.width / 2;
        int cy = this.height / 2;
        int cardW = 384;
        int cardH = 228;
        int left = cx - cardW / 2;
        int top = cy - cardH / 2;
        int right = left + cardW;
        int bottom = top + cardH;

        context.fill(left, top, right, bottom, 0xEB131720);
        context.fill(left, top, right, top + 2, 0xFF5CE6FF);
        context.drawBorder(left, top, cardW, cardH, 0xFF2D3748);
        context.fill(left + 6, top + 23, right - 6, top + 24, 0xFF2D3748);
        context.fill(left + 179, top + 26, left + 180, top + 157, 0xFF2D3748);

        int statusTop = top + 160;
        int statusBottom = bottom - 6;
        context.fill(left + 8, statusTop, right - 8, statusBottom, 0xFF0C0F16);
        context.drawBorder(left + 8, statusTop, cardW - 16, statusBottom - statusTop,
                DivarChangerClient.masterEnabled ? 0xFF1F4E5F : 0xFF4A202A);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        int cx = this.width / 2;
        int cy = this.height / 2;
        int cardW = 384;
        int cardH = 228;
        int left = cx - cardW / 2;
        int top = cy - cardH / 2;

        context.drawTextWithShadow(this.textRenderer,
                Text.literal("DIVAR CHANGER").setStyle(Style.EMPTY.withColor(0x5CE6FF).withBold(true)), left + 10, top + 8, 0xFFFFFF);
        context.drawTextWithShadow(this.textRenderer,
                Text.literal("• Control Panel").formatted(Formatting.GRAY), left + 94, top + 8, 0xAAAAAA);

        int rightX = left + 184;
        context.drawTextWithShadow(this.textRenderer, Text.literal("Custom Buyer Name:").formatted(Formatting.GRAY), rightX, top + 26, 0xCCCCCC);
        context.drawTextWithShadow(this.textRenderer, Text.literal("Blacklist (Tap to remove):").formatted(Formatting.GRAY), rightX, top + 56, 0xCCCCCC);

        int totalPages = Math.max(1, (int) Math.ceil(DivarChangerClient.blacklist.size() / 6.0));
        context.drawCenteredTextWithShadow(this.textRenderer,
                Text.literal("Page " + (blacklistPage + 1) + "/" + totalPages).formatted(Formatting.GRAY), rightX + 96, top + 144, 0xAAAAAA);

        int sx = left + 14;
        int sy = top + 164;
        boolean activeSystem = DivarChangerClient.masterEnabled && !"OFF".equals(DivarChangerClient.buyerMode);
        MutableText statusHeader = Text.literal("STATUS OVERVIEW: ").setStyle(Style.EMPTY.withColor(0x5CE6FF).withBold(true))
                .append(Text.literal(activeSystem ? "● SYSTEM ACTIVE" : (DivarChangerClient.masterEnabled ? "● STANDBY (MODE OFF)" : "● SYSTEM DISABLED"))
                        .formatted(activeSystem ? Formatting.GREEN : (DivarChangerClient.masterEnabled ? Formatting.YELLOW : Formatting.RED), Formatting.BOLD));
        context.drawTextWithShadow(this.textRenderer, statusHeader, sx, sy, 0xFFFFFF);

        boolean effQuick = DivarChangerClient.masterEnabled && DivarChangerClient.quickFakeEnabled;
        MutableText line1 = Text.empty()
                .append(Text.literal("Mod: ").formatted(Formatting.GRAY))
                .append(Text.literal(DivarChangerClient.masterEnabled ? "ON" : "OFF").formatted(DivarChangerClient.masterEnabled ? Formatting.GREEN : Formatting.RED, Formatting.BOLD))
                .append(Text.literal("  |  Mode: ").formatted(Formatting.DARK_GRAY))
                .append(Text.literal(DivarChangerClient.buyerMode).formatted("RANDOM".equals(DivarChangerClient.buyerMode) ? Formatting.AQUA : ("CUSTOM".equals(DivarChangerClient.buyerMode) ? Formatting.LIGHT_PURPLE : Formatting.RED), Formatting.BOLD))
                .append(Text.literal("  |  QuickFake: ").formatted(Formatting.DARK_GRAY))
                .append(Text.literal(effQuick ? "ON" : "OFF").formatted(effQuick ? Formatting.GREEN : Formatting.RED, Formatting.BOLD))
                .append(Text.literal("  |  AutoSS: ").formatted(Formatting.DARK_GRAY))
                .append(Text.literal(DivarChangerClient.autoScreenshot ? "ON" : "OFF").formatted(DivarChangerClient.autoScreenshot ? Formatting.GREEN : Formatting.RED, Formatting.BOLD));
        context.drawTextWithShadow(this.textRenderer, line1, sx, sy + 13, 0xFFFFFF);

        boolean effTimer = DivarChangerClient.masterEnabled && DivarChangerClient.timerPreset > 0;
        String timerStr = effTimer
                ? DivarChangerClient.getTimerLabel() + (DivarChangerClient.timerTicksRemaining > 0 ? String.format(" (%d:%02d)", (DivarChangerClient.timerTicksRemaining / 20) / 60, (DivarChangerClient.timerTicksRemaining / 20) % 60) : "")
                : "OFF";
        MutableText line2 = Text.empty()
                .append(Text.literal("Timer: ").formatted(Formatting.GRAY))
                .append(Text.literal(timerStr).formatted(effTimer ? Formatting.GOLD : Formatting.RED, Formatting.BOLD))
                .append(Text.literal("  |  Blacklist: ").formatted(Formatting.DARK_GRAY))
                .append(Text.literal(DivarChangerClient.blacklist.size() + " Blocked").formatted(DivarChangerClient.blacklist.isEmpty() ? Formatting.GRAY : Formatting.YELLOW, Formatting.BOLD))
                .append(Text.literal("  |  Anti-Mavadforosh: ").formatted(Formatting.DARK_GRAY))
                .append(Text.literal("ON").formatted(Formatting.GREEN, Formatting.BOLD));
        context.drawTextWithShadow(this.textRenderer, line2, sx, sy + 26, 0xFFFFFF);

        String targetInfo = (!DivarChangerClient.masterEnabled || "OFF".equals(DivarChangerClient.buyerMode)) ? "None (Disabled)"
                : ("RANDOM".equals(DivarChangerClient.buyerMode)
                ? ((!DivarChangerClient.currentRandomBuyer.isEmpty() && DivarChangerClient.remainingRandomUses > 0) ? DivarChangerClient.currentRandomBuyer + " (" + DivarChangerClient.remainingRandomUses + " uses left)" : "Auto Online (6-22x)")
                : DivarChangerClient.customBuyer + " (Custom)");
        boolean hasServerTemplate = Files.exists(DivarChangerClient.TEMPLATE_FILE);
        MutableText line3 = Text.empty()
                .append(Text.literal("Buyer: ").formatted(Formatting.GRAY))
                .append(Text.literal(targetInfo).setStyle(Style.EMPTY.withColor(0xF7A8D8)))
                .append(Text.literal("  |  Server Colors: ").formatted(Formatting.DARK_GRAY))
                .append(Text.literal(hasServerTemplate ? "Synced ✓" : "Default").formatted(hasServerTemplate ? Formatting.GREEN : Formatting.YELLOW, Formatting.BOLD));
        context.drawTextWithShadow(this.textRenderer, line3, sx, sy + 39, 0xFFFFFF);
    }

    @Override
    public void close() {
        if (this.client != null) this.client.setScreen(this.parent);
    }
}
// --- END OF 2B ---
