package com.divarchanger;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import org.lwjgl.glfw.GLFW;

import java.util.Locale;

public class DivarConfigScreen extends Screen {
    private final Screen parent;
    private int panelX;
    private int panelY;
    private final int panelW = 420;
    private final int panelH = 282;

    private TextFieldWidget buyerField;
    private TextFieldWidget minField;
    private TextFieldWidget maxField;
    private TextFieldWidget cntField;
    private TextFieldWidget priceField;
    private TextFieldWidget blacklistField;

    private int blacklistPage = 0;

    public DivarConfigScreen(Screen parent) {
        super(Text.literal("DivarChanger"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        this.clearChildren();
        this.panelX = (this.width - this.panelW) / 2;
        this.panelY = (this.height - this.panelH) / 2;

        // Close button (Top Right)
        this.addDrawableChild(ButtonWidget.builder(Text.literal("X").formatted(Formatting.RED, Formatting.BOLD), b -> this.close())
                .dimensions(panelX + panelW - 22, panelY + 4, 18, 16).build());

        // Left Column: SYSTEM CONTROLS
        int lx = panelX + 10;
        int lw = 175;
        int ly = panelY + 36;
        int step = 19;

        this.addDrawableChild(ButtonWidget.builder(
                Text.literal("Mod: ").append(Text.literal(DivarChangerClient.masterEnabled ? "ON" : "OFF")
                        .formatted(DivarChangerClient.masterEnabled ? Formatting.GREEN : Formatting.RED, Formatting.BOLD)),
                b -> {
                    applyFieldEdits();
                    DivarChangerClient.masterEnabled = !DivarChangerClient.masterEnabled;
                    DivarChangerClient.saveSettings();
                    this.init();
                }).dimensions(lx, ly, lw, 17).build());

        Formatting modeCol = switch (DivarChangerClient.buyerMode) {
            case "RANDOM" -> Formatting.GREEN;
            case "CUSTOM" -> Formatting.AQUA;
            default -> Formatting.RED;
        };
        this.addDrawableChild(ButtonWidget.builder(
                Text.literal("Mode: ").append(Text.literal(DivarChangerClient.buyerMode).formatted(modeCol, Formatting.BOLD)),
                b -> {
                    applyFieldEdits();
                    DivarChangerClient.buyerMode = switch (DivarChangerClient.buyerMode) {
                        case "RANDOM" -> "CUSTOM";
                        case "CUSTOM" -> "OFF";
                        default -> "RANDOM";
                    };
                    DivarChangerClient.saveSettings();
                    this.init();
                }).dimensions(lx, ly + step, lw, 17).build());

        this.addDrawableChild(ButtonWidget.builder(
                Text.literal("Quick Fake: ").append(Text.literal(DivarChangerClient.quickFakeEnabled ? "ON" : "OFF")
                        .formatted(DivarChangerClient.quickFakeEnabled ? Formatting.GREEN : Formatting.RED, Formatting.BOLD)),
                b -> {
                    applyFieldEdits();
                    DivarChangerClient.quickFakeEnabled = !DivarChangerClient.quickFakeEnabled;
                    DivarChangerClient.saveSettings();
                    this.init();
                }).dimensions(lx, ly + step * 2, lw, 17).build());

        this.addDrawableChild(ButtonWidget.builder(
                Text.literal("Split x4: ").append(Text.literal(DivarChangerClient.split4xEnabled ? "ON" : "OFF")
                        .formatted(DivarChangerClient.split4xEnabled ? Formatting.GREEN : Formatting.RED, Formatting.BOLD)),
                b -> {
                    applyFieldEdits();
                    DivarChangerClient.split4xEnabled = !DivarChangerClient.split4xEnabled;
                    DivarChangerClient.saveSettings();
                    this.init();
                }).dimensions(lx, ly + step * 3, lw, 17).build());

        this.addDrawableChild(ButtonWidget.builder(
                Text.literal("Auto SS: ").append(Text.literal(DivarChangerClient.autoScreenshot ? "ON" : "OFF")
                        .formatted(DivarChangerClient.autoScreenshot ? Formatting.GREEN : Formatting.RED, Formatting.BOLD)),
                b -> {
                    applyFieldEdits();
                    DivarChangerClient.autoScreenshot = !DivarChangerClient.autoScreenshot;
                    DivarChangerClient.saveSettings();
                    this.init();
                }).dimensions(lx, ly + step * 4, lw, 17).build());

        String tLabel = DivarChangerClient.getTimerLabel();
        this.addDrawableChild(ButtonWidget.builder(
                Text.literal("Timer: ").append(Text.literal(tLabel)
                        .formatted("OFF".equals(tLabel) ? Formatting.RED : Formatting.GREEN, Formatting.BOLD)),
                b -> {
                    applyFieldEdits();
                    DivarChangerClient.timerPreset = (DivarChangerClient.timerPreset + 1) % 4;
                    DivarChangerClient.resetTimer();
                    DivarChangerClient.saveSettings();
                    this.init();
                }).dimensions(lx, ly + step * 5, lw, 17).build());

        // Row 7: NPC Complete ON/OFF
        this.addDrawableChild(ButtonWidget.builder(
                Text.literal("NPC Complete: ").append(Text.literal(DivarChangerClient.npcEnabled ? "ON" : "OFF")
                        .formatted(DivarChangerClient.npcEnabled ? Formatting.GREEN : Formatting.RED, Formatting.BOLD)),
                b -> {
                    applyFieldEdits();
                    DivarChangerClient.npcEnabled = !DivarChangerClient.npcEnabled;
                    DivarChangerClient.saveSettings();
                    this.init();
                }).dimensions(lx, ly + step * 6, lw, 17).build());

        // Bottom row of left column: Test | Fake Sale | Reset $
        int by = ly + step * 7 + 2;
        this.addDrawableChild(ButtonWidget.builder(Text.literal("Test").formatted(Formatting.GOLD), b -> {
            applyFieldEdits();
            DivarChangerClient.executeFakeSale(this.client, false);
        }).dimensions(lx, by, 44, 17).build());

        this.addDrawableChild(ButtonWidget.builder(Text.literal("Fake Sale").formatted(Formatting.GREEN, Formatting.BOLD), b -> {
            applyFieldEdits();
            DivarChangerClient.enqueueFakeSale();
        }).dimensions(lx + 47, by, 72, 17).build());

        this.addDrawableChild(ButtonWidget.builder(Text.literal("Reset $").formatted(Formatting.YELLOW), b -> {
            applyFieldEdits();
            DivarChangerClient.fakeBankOffset = 0;
            DivarChangerClient.saveSettings();
        }).dimensions(lx + 122, by, 53, 17).build());

        // Right Column
        int rx = panelX + 195;
        int fieldY1 = panelY + 36;

        buyerField = new TextFieldWidget(this.textRenderer, rx, fieldY1, 126, 16, Text.literal("Custom Buyer"));
        buyerField.setMaxLength(24);
        buyerField.setText(DivarChangerClient.customBuyer);
        this.addDrawableChild(buyerField);

        minField = new TextFieldWidget(this.textRenderer, rx + 132, fieldY1, 38, 16, Text.literal("Min"));
        minField.setMaxLength(3);
        minField.setText(Integer.toString(DivarChangerClient.minRepeat));
        this.addDrawableChild(minField);

        maxField = new TextFieldWidget(this.textRenderer, rx + 174, fieldY1, 38, 16, Text.literal("Max"));
        maxField.setMaxLength(3);
        maxField.setText(Integer.toString(DivarChangerClient.maxRepeat));
        this.addDrawableChild(maxField);

        // Product selector row
        int prodY = panelY + 68;
        DivarChangerClient.ProductEntry selProd = DivarChangerClient.getSelectedProduct();
        this.addDrawableChild(ButtonWidget.builder(
                Text.literal(selProd.plainName).formatted(Formatting.YELLOW),
                b -> {
                    applyFieldEdits();
                    if (!DivarChangerClient.products.isEmpty()) {
                        DivarChangerClient.selectedProductIndex = (DivarChangerClient.selectedProductIndex + 1) % DivarChangerClient.products.size();
                        DivarChangerClient.syncDraftFromSelected();
                        DivarChangerClient.saveSettings();
                    }
                    this.init();
                }).dimensions(rx, prodY, 126, 18).build());

        cntField = new TextFieldWidget(this.textRenderer, rx + 132, prodY + 1, 38, 16, Text.literal("Cnt"));
        cntField.setMaxLength(3);
        cntField.setText(Integer.toString(selProd.count));
        this.addDrawableChild(cntField);

        priceField = new TextFieldWidget(this.textRenderer, rx + 174, prodY + 1, 38, 16, Text.literal("Price"));
        priceField.setMaxLength(9);
        priceField.setText(Long.toString(selProd.price));
        this.addDrawableChild(priceField);

        // Auto-Rotate | + Hand | Delete
        int prodBtnY = prodY + 21;
        this.addDrawableChild(ButtonWidget.builder(
                Text.literal("Auto-Rotate: ").append(Text.literal(DivarChangerClient.autoRotateProducts ? "ON" : "OFF")
                        .formatted(DivarChangerClient.autoRotateProducts ? Formatting.GREEN : Formatting.RED)),
                b -> {
                    applyFieldEdits();
                    DivarChangerClient.autoRotateProducts = !DivarChangerClient.autoRotateProducts;
                    DivarChangerClient.saveSettings();
                    this.init();
                }).dimensions(rx, prodBtnY, 110, 18).build());

        this.addDrawableChild(ButtonWidget.builder(Text.literal("+ Hand").formatted(Formatting.GREEN, Formatting.BOLD), b -> {
            applyFieldEdits();
            DivarChangerClient.addMainHandProduct(this.client, DivarChangerClient.draftCount, DivarChangerClient.draftPrice);
            this.init();
        }).dimensions(rx + 113, prodBtnY, 50, 18).build());

        this.addDrawableChild(ButtonWidget.builder(Text.literal("Delete").formatted(Formatting.RED), b -> {
            applyFieldEdits();
            DivarChangerClient.deleteSelectedProduct();
            this.init();
        }).dimensions(rx + 166, prodBtnY, 46, 18).build());

        // Blacklist input + Add
        int blY = panelY + 124;
        blacklistField = new TextFieldWidget(this.textRenderer, rx, blY, 168, 16, Text.literal("Blacklist"));
        blacklistField.setMaxLength(20);
        this.addDrawableChild(blacklistField);

        this.addDrawableChild(ButtonWidget.builder(Text.literal("+ Add").formatted(Formatting.GREEN, Formatting.BOLD), b -> {
            applyFieldEdits();
            String name = blacklistField.getText().trim();
            if (!name.isEmpty()) {
                DivarChangerClient.addToBlacklist(name);
                blacklistField.setText("");
            }
            this.init();
        }).dimensions(rx + 172, blY - 1, 40, 18).build());

        // Blacklist entries (up to 2 per page) + Page controls
        int perPage = 2;
        int totalBl = DivarChangerClient.blacklist.size();
        int totalPages = Math.max(1, (int) Math.ceil(totalBl / (double) perPage));
        if (blacklistPage >= totalPages) blacklistPage = totalPages - 1;
        if (blacklistPage < 0) blacklistPage = 0;

        int listY = blY + 21;
        for (int i = 0; i < perPage; i++) {
            int idx = blacklistPage * perPage + i;
            if (idx < totalBl) {
                String bName = DivarChangerClient.blacklist.get(idx);
                this.addDrawableChild(ButtonWidget.builder(
                        Text.literal("✕ " + bName).formatted(Formatting.RED),
                        b -> {
                            applyFieldEdits();
                            DivarChangerClient.removeFromBlacklist(bName);
                            this.init();
                        }).dimensions(rx + (i * 107), listY, 104, 16).build());
            }
        }

        int pageY = panelY + 168;
        this.addDrawableChild(ButtonWidget.builder(Text.literal("<"), b -> {
            applyFieldEdits();
            if (blacklistPage > 0) blacklistPage--;
            this.init();
        }).dimensions(rx, pageY, 22, 16).build());

        this.addDrawableChild(ButtonWidget.builder(Text.literal(">"), b -> {
            applyFieldEdits();
            if (blacklistPage < totalPages - 1) blacklistPage++;
            this.init();
        }).dimensions(rx + 190, pageY, 22, 16).build());
    }

    private void applyFieldEdits() {
        if (buyerField != null) {
            String b = buyerField.getText().trim();
            if (!b.isEmpty()) DivarChangerClient.customBuyer = b;
        }
        try {
            if (minField != null) DivarChangerClient.minRepeat = Math.max(1, Integer.parseInt(minField.getText().trim()));
        } catch (Exception ignored) {}
        try {
            if (maxField != null) DivarChangerClient.maxRepeat = Math.max(DivarChangerClient.minRepeat, Integer.parseInt(maxField.getText().trim()));
        } catch (Exception ignored) {}

        DivarChangerClient.ProductEntry sel = DivarChangerClient.getSelectedProduct();
        boolean prodChanged = false;
        try {
            if (cntField != null) {
                int c = Math.max(1, Math.min(640, Integer.parseInt(cntField.getText().trim())));
                DivarChangerClient.draftCount = c;
                if (sel.count != c) { sel.count = c; prodChanged = true; }
            }
        } catch (Exception ignored) {}
        try {
            if (priceField != null) {
                long pr = Math.max(1L, Long.parseLong(priceField.getText().trim()));
                DivarChangerClient.draftPrice = pr;
                if (sel.price != pr) { sel.price = pr; prodChanged = true; }
            }
        } catch (Exception ignored) {}

        if (prodChanged) DivarChangerClient.saveProducts();
        DivarChangerClient.saveSettings();
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        // Outer & Inner Panel Frames
        context.fill(panelX - 2, panelY - 2, panelX + panelW + 2, panelY + panelH + 2, 0xFF1F262E);
        context.fill(panelX, panelY, panelX + panelW, panelY + panelH, 0xE614191F);
        // Header bar
        context.fill(panelX, panelY, panelX + panelW, panelY + 22, 0xFF0E1318);
        context.fill(panelX, panelY + 22, panelX + panelW, panelY + 23, 0xFF2ECC71);

        // Header Title
        context.drawTextWithShadow(this.textRenderer, Text.literal("DV").formatted(Formatting.GREEN, Formatting.BOLD), panelX + 8, panelY + 7, 0xFF55FF55);
        context.drawTextWithShadow(this.textRenderer, Text.literal("DIVAR CHANGER").formatted(Formatting.AQUA, Formatting.BOLD), panelX + 26, panelY + 7, 0xFF55FFFF);
        context.drawTextWithShadow(this.textRenderer, Text.literal("Emerald Edition").formatted(Formatting.GRAY), panelX + 114, panelY + 7, 0xFFAAAAAA);

        // Vertical divider
        context.fill(panelX + 189, panelY + 25, panelX + 190, panelY + 193, 0xFF2B3440);

        // Left Section Title
        context.drawTextWithShadow(this.textRenderer, Text.literal("| ").formatted(Formatting.GREEN, Formatting.BOLD)
                .append(Text.literal("SYSTEM CONTROLS").formatted(Formatting.WHITE, Formatting.BOLD)), panelX + 10, panelY + 26, 0xFFFFFFFF);

        // Right Labels
        int rx = panelX + 195;
        context.drawTextWithShadow(this.textRenderer, Text.literal("| ").formatted(Formatting.GREEN, Formatting.BOLD)
                .append(Text.literal("Custom Buyer:").formatted(Formatting.WHITE)), rx, panelY + 26, 0xFFFFFFFF);
        context.drawTextWithShadow(this.textRenderer, Text.literal("Min / Max:").formatted(Formatting.GRAY), rx + 132, panelY + 26, 0xFFBBBBBB);

        context.drawTextWithShadow(this.textRenderer, Text.literal("| ").formatted(Formatting.GREEN, Formatting.BOLD)
                .append(Text.literal("Product:").formatted(Formatting.WHITE)), rx, panelY + 58, 0xFFFFFFFF);
        context.drawTextWithShadow(this.textRenderer, Text.literal("Cnt:").formatted(Formatting.GRAY), rx + 132, panelY + 58, 0xFFBBBBBB);
        context.drawTextWithShadow(this.textRenderer, Text.literal("Price ($):").formatted(Formatting.GRAY), rx + 172, panelY + 58, 0xFFBBBBBB);

        context.drawTextWithShadow(this.textRenderer, Text.literal("| ").formatted(Formatting.GREEN, Formatting.BOLD)
                .append(Text.literal("Blacklist (Tap to remove):").formatted(Formatting.WHITE)), rx, panelY + 114, 0xFFFFFFFF);

        int totalPages = Math.max(1, (int) Math.ceil(DivarChangerClient.blacklist.size() / 2.0));
        String pageStr = "Page " + (blacklistPage + 1) + "/" + totalPages;
        context.drawCenteredTextWithShadow(this.textRenderer, Text.literal(pageStr).formatted(Formatting.GRAY), rx + 106, panelY + 172, 0xFFAAAAAA);

        // Bottom STATUS OVERVIEW Box
        int boxX1 = panelX + 8;
        int boxY1 = panelY + 196;
        int boxX2 = panelX + panelW - 8;
        int boxY2 = panelY + panelH - 8;
        context.fill(boxX1, boxY1, boxX2, boxY2, 0xFF0E1318);
        context.fill(boxX1, boxY1, boxX2, boxY1 + 1, 0xFF2B3440);

        boolean active = DivarChangerClient.masterEnabled;
        context.drawTextWithShadow(this.textRenderer,
                Text.literal("STATUS OVERVIEW: ").formatted(Formatting.GREEN, Formatting.BOLD)
                        .append(Text.literal(active ? "• ACTIVE" : "• INACTIVE").formatted(active ? Formatting.GREEN : Formatting.RED, Formatting.BOLD)),
                boxX1 + 8, boxY1 + 6, 0xFF55FF55);

        Text line1 = Text.literal("Mod:").formatted(Formatting.GRAY)
                .append(Text.literal(DivarChangerClient.masterEnabled ? "ON" : "OFF").formatted(DivarChangerClient.masterEnabled ? Formatting.GREEN : Formatting.RED))
                .append(Text.literal(" | Mode:").formatted(Formatting.GRAY))
                .append(Text.literal(DivarChangerClient.buyerMode).formatted(Formatting.GREEN))
                .append(Text.literal(" | QFake:").formatted(Formatting.GRAY))
                .append(Text.literal(DivarChangerClient.quickFakeEnabled ? "ON" : "OFF").formatted(DivarChangerClient.quickFakeEnabled ? Formatting.GREEN : Formatting.RED))
                .append(Text.literal(" | Split:").formatted(Formatting.GRAY))
                .append(Text.literal(DivarChangerClient.split4xEnabled ? "ON" : "OFF").formatted(DivarChangerClient.split4xEnabled ? Formatting.GREEN : Formatting.RED))
                .append(Text.literal(" | SS:").formatted(Formatting.GRAY))
                .append(Text.literal(DivarChangerClient.autoScreenshot ? "ON" : "OFF").formatted(DivarChangerClient.autoScreenshot ? Formatting.GREEN : Formatting.RED));
        context.drawTextWithShadow(this.textRenderer, line1, boxX1 + 8, boxY1 + 21, 0xFFFFFFFF);

        DivarChangerClient.ProductEntry p = DivarChangerClient.getSelectedProduct();
        Text line2 = Text.literal("Item: ").formatted(Formatting.GRAY)
                .append(Text.literal(p.plainName).formatted(Formatting.YELLOW))
                .append(Text.literal(" (x" + p.count + " • $" + p.price + ")").formatted(Formatting.AQUA))
                .append(Text.literal(" | Repeat: ").formatted(Formatting.GRAY))
                .append(Text.literal(DivarChangerClient.minRepeat + "-" + DivarChangerClient.maxRepeat + "x").formatted(Formatting.WHITE));
        context.drawTextWithShadow(this.textRenderer, line2, boxX1 + 8, boxY1 + 35, 0xFFFFFFFF);

        String buyerDisplay = "CUSTOM".equals(DivarChangerClient.buyerMode)
                ? DivarChangerClient.customBuyer
                : (DivarChangerClient.currentRandomBuyer.isEmpty() ? "Auto" : DivarChangerClient.currentRandomBuyer + " (" + DivarChangerClient.remainingRandomUses + ")");
        long baseBal = Math.max(0L, DivarChangerClient.lastKnownRealBalance);
        String bankStr = String.format(Locale.US, "$%,d (+$%,d)", baseBal, DivarChangerClient.fakeBankOffset);

        Text line3 = Text.literal("Buyer: ").formatted(Formatting.GRAY)
                .append(Text.literal(buyerDisplay).formatted(Formatting.LIGHT_PURPLE))
                .append(Text.literal(" | Bank SS: ").formatted(Formatting.GRAY))
                .append(Text.literal(bankStr).formatted(Formatting.GREEN));
        context.drawTextWithShadow(this.textRenderer, line3, boxX1 + 8, boxY1 + 49, 0xFFFFFFFF);

        Text line4 = Text.literal("Timer: ").formatted(Formatting.GRAY)
                .append(Text.literal(DivarChangerClient.getTimerLabel()).formatted("OFF".equals(DivarChangerClient.getTimerLabel()) ? Formatting.RED : Formatting.GREEN))
                .append(Text.literal(" | BL: ").formatted(Formatting.GRAY))
                .append(Text.literal(DivarChangerClient.blacklist.size() + "").formatted(Formatting.YELLOW))
                .append(Text.literal(" | NPC: ").formatted(Formatting.GRAY))
                .append(Text.literal(DivarChangerClient.npcEnabled ? "ON" : "OFF").formatted(DivarChangerClient.npcEnabled ? Formatting.GREEN : Formatting.RED));
        context.drawTextWithShadow(this.textRenderer, line4, boxX1 + 8, boxY1 + 63, 0xFFFFFFFF);

        super.render(context, mouseX, mouseY, delta);
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        if (input.key() == GLFW.GLFW_KEY_ESCAPE) {
            this.close();
            return true;
        }
        return super.keyPressed(input);
    }

    @Override
    public void close() {
        applyFieldEdits();
        if (this.client != null) {
            this.client.setScreen(this.parent);
        }
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
