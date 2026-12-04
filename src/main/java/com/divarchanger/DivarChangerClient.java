package com.divarchanger;

import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.client.util.ScreenshotRecorder;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.scoreboard.Team;
import net.minecraft.text.MutableText;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import org.lwjgl.glfw.GLFW;

import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.Random;

public class DivarChangerClient implements ClientModInitializer {
    private static final Path CONFIG_DIR = FabricLoader.getInstance().getConfigDir();
    private static final Path SETTINGS_FILE = CONFIG_DIR.resolve("divarchanger_settings.properties");
    private static final Path BLACKLIST_FILE = CONFIG_DIR.resolve("divarchanger_blacklist.txt");
    private static final Path TEMPLATE_FILE = CONFIG_DIR.resolve("divarchanger_template.json");
    private static final Random RANDOM = new Random();

    private static KeyBinding openMenuKey;
    private static KeyBinding quickFakeKey;

    private static String customBuyer = "Player123";
    private static boolean masterEnabled = true;
    private static String buyerMode = "RANDOM";
    private static boolean quickFakeEnabled = true;
    private static boolean autoScreenshot = false;
    private static int timerPreset = 0;

    private static String currentRandomBuyer = "";
    private static int remainingRandomUses = 0;
    private static final List<String> blacklist = new ArrayList<>();

    private static int screenshotDelayTicks = -1;
    private static int timerTicksRemaining = -1;
    private static boolean pendingOpenMenu = false;

    @Override
    public void onInitializeClient() {
        loadSettings();
        loadBlacklist();
        resetTimer();

        openMenuKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.divarchanger.open_menu", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_K, "category.divarchanger"));
        quickFakeKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.divarchanger.quick_fake", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_G, "category.divarchanger"));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (pendingOpenMenu) {
                pendingOpenMenu = false;
                client.setScreen(new DivarConfigScreen(null));
                return;
            }
            while (openMenuKey.wasPressed()) {
                client.setScreen(new DivarConfigScreen(client.currentScreen));
            }
            while (quickFakeKey.wasPressed()) {
                if (masterEnabled && quickFakeEnabled && client.player != null) {
                    executeFakeSale(client, true);
                }
            }
            if (screenshotDelayTicks > 0) {
                screenshotDelayTicks--;
            } else if (screenshotDelayTicks == 0) {
                screenshotDelayTicks = -1;
                if (client.getFramebuffer() != null) {
                    ScreenshotRecorder.saveScreenshot(client.runDirectory, client.getFramebuffer(), text -> {});
                }
            }
            if (masterEnabled && timerPreset > 0 && client.player != null && client.world != null) {
                if (timerTicksRemaining > 0) {
                    timerTicksRemaining--;
                } else {
                    executeFakeSale(client, true);
                    resetTimer();
                }
            }
        });

        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {
            dispatcher.register(ClientCommandManager.literal("dv")
                    .executes(c -> { pendingOpenMenu = true; return 1; })
                    .then(ClientCommandManager.literal("menu").executes(c -> { pendingOpenMenu = true; return 1; }))
                    .then(ClientCommandManager.literal("on").executes(c -> {
                        masterEnabled = true;
                        if ("OFF".equals(buyerMode)) buyerMode = "RANDOM";
                        saveSettings();
                        sendInfo(c.getSource(), "Mod Roshan Shod (" + buyerMode + ")", Formatting.GREEN);
                        return 1;
                    }))
                    .then(ClientCommandManager.literal("off").executes(c -> {
                        masterEnabled = false;
                        saveSettings();
                        sendInfo(c.getSource(), "Mod Khamoosh Shod (OFF)", Formatting.RED);
                        return 1;
                    }))
                    .then(ClientCommandManager.literal("custom")
                            .then(ClientCommandManager.literal("on").executes(c -> {
                                masterEnabled = true; buyerMode = "CUSTOM"; saveSettings();
                                sendInfo(c.getSource(), "Custom Buyer: ON (" + customBuyer + ")", Formatting.GREEN);
                                return 1;
                            }))
                            .then(ClientCommandManager.literal("off").executes(c -> {
                                if ("CUSTOM".equals(buyerMode)) buyerMode = "OFF";
                                saveSettings();
                                sendInfo(c.getSource(), "Custom Buyer: OFF", Formatting.RED);
                                return 1;
                            }))
                            .then(ClientCommandManager.literal("set")
                                    .then(ClientCommandManager.argument("name", StringArgumentType.greedyString()).executes(c -> {
                                        customBuyer = StringArgumentType.getString(c, "name").trim();
                                        masterEnabled = true; buyerMode = "CUSTOM"; saveSettings();
                                        c.getSource().sendFeedback(Text.literal("[DV] ").formatted(Formatting.GREEN, Formatting.BOLD)
                                                .append(Text.literal("Custom Buyer: ").formatted(Formatting.WHITE))
                                                .append(Text.literal(customBuyer).setStyle(Style.EMPTY.withColor(0xF7A8D8))));
                                        return 1;
                                    }))))
                    .then(ClientCommandManager.literal("random")
                            .then(ClientCommandManager.literal("on").executes(c -> {
                                masterEnabled = true; buyerMode = "RANDOM"; saveSettings();
                                sendInfo(c.getSource(), "Random Buyer: ON (6-22x)", Formatting.GREEN);
                                return 1;
                            }))
                            .then(ClientCommandManager.literal("off").executes(c -> {
                                if ("RANDOM".equals(buyerMode)) buyerMode = "OFF";
                                saveSettings();
                                sendInfo(c.getSource(), "Random Buyer: OFF", Formatting.RED);
                                return 1;
                            })))
// === END PART 1 ===
                                                    .then(ClientCommandManager.literal("block")
                            .then(ClientCommandManager.argument("name", StringArgumentType.word()).executes(c -> {
                                String n = StringArgumentType.getString(c, "name").trim();
                                sendInfo(c.getSource(), addToBlacklist(n) ? "Blocked: " + n : "Already blocked.", Formatting.YELLOW);
                                return 1;
                            })))
                    .then(ClientCommandManager.literal("unblock")
                            .then(ClientCommandManager.argument("name", StringArgumentType.word()).executes(c -> {
                                String n = StringArgumentType.getString(c, "name").trim();
                                sendInfo(c.getSource(), removeFromBlacklist(n) ? "Unblocked: " + n : "Not found.", Formatting.GREEN);
                                return 1;
                            })))
                    .then(ClientCommandManager.literal("fake").executes(c -> { executeFakeSale(MinecraftClient.getInstance(), true); return 1; }))
                    .then(ClientCommandManager.literal("test").executes(c -> { executeFakeSale(MinecraftClient.getInstance(), false); return 1; })));

            dispatcher.register(ClientCommandManager.literal("autoss")
                    .then(ClientCommandManager.literal("on").executes(c -> {
                        autoScreenshot = true; saveSettings();
                        sendInfo(c.getSource(), "Auto-Screenshot: ON", Formatting.GREEN);
                        return 1;
                    }))
                    .then(ClientCommandManager.literal("off").executes(c -> {
                        autoScreenshot = false; saveSettings();
                        sendInfo(c.getSource(), "Auto-Screenshot: OFF", Formatting.RED);
                        return 1;
                    })));
        });

        ClientReceiveMessageEvents.MODIFY_GAME.register((message, overlay) -> {
            if (overlay) return message;
            String plain = message.getString();
            if (plain.startsWith("[Divar] ") && plain.contains(" just bought ")) {
                saveTemplate(message);
                if (autoScreenshot) screenshotDelayTicks = 3;
                if (!masterEnabled || "OFF".equals(buyerMode)) return message;
                String afterPrefix = plain.substring("[Divar] ".length());
                int spaceIdx = afterPrefix.indexOf(' ');
                if (spaceIdx > 0) {
                    String oldBuyer = afterPrefix.substring(0, spaceIdx);
                    String rep = "RANDOM".equals(buyerMode) ? getStickyRandomOnlinePlayer(oldBuyer) : customBuyer;
                    return replaceFirstInText(message, oldBuyer, rep, new boolean[]{false});
                }
            }
            return message;
        });
    }

    private static void executeFakeSale(MinecraftClient client, boolean allowScreenshot) {
        if (client == null || client.player == null || client.getNetworkHandler() == null) return;
        String target = "RANDOM".equals(buyerMode) ? getStickyRandomOnlinePlayer(null) : customBuyer;
        client.player.sendMessage(buildDivarMessage(client.getNetworkHandler().getRegistryManager(), target), false);
        if (allowScreenshot && autoScreenshot) screenshotDelayTicks = 3;
    }

    private static MutableText buildDivarMessage(RegistryWrapper.WrapperLookup registryAccess, String targetName) {
        try {
            if (Files.exists(TEMPLATE_FILE)) {
                MutableText saved = Text.Serialization.fromJson(Files.readString(TEMPLATE_FILE, StandardCharsets.UTF_8), registryAccess);
                if (saved != null && saved.getString().startsWith("[Divar] ") && saved.getString().contains(" just bought ")) {
                    String after = saved.getString().substring("[Divar] ".length());
                    int idx = after.indexOf(' ');
                    if (idx > 0) return replaceFirstInText(saved, after.substring(0, idx), targetName, new boolean[]{false});
                }
            }
        } catch (Exception ignored) {}
        return Text.empty()
                .append(Text.literal("[").setStyle(Style.EMPTY.withColor(Formatting.GRAY).withBold(true)))
                .append(Text.literal("Divar").setStyle(Style.EMPTY.withColor(Formatting.WHITE).withBold(true)))
                .append(Text.literal("]").setStyle(Style.EMPTY.withColor(Formatting.GRAY).withBold(true)))
                .append(Text.literal(" " + targetName).setStyle(Style.EMPTY.withColor(0xF7A8D8).withBold(false)))
                .append(Text.literal(" just bought ").setStyle(Style.EMPTY.withColor(0xE2F1FF).withBold(false)))
                .append(Text.literal("x4 ").setStyle(Style.EMPTY.withColor(0x5CE6FF).withBold(false)))
                .append(Text.literal("سیگار ").setStyle(Style.EMPTY.withColor(Formatting.YELLOW).withBold(false)))
                .append(Text.literal("بهمن ").setStyle(Style.EMPTY.withColor(0xE87A24).withBold(false)))
                .append(Text.literal("for ").setStyle(Style.EMPTY.withColor(0xE2F1FF).withBold(true)))
                .append(Text.literal("$12.").setStyle(Style.EMPTY.withColor(0x5CE6FF).withBold(true)));
    }

    private static void sendInfo(FabricClientCommandSource source, String text, Formatting color) {
        source.sendFeedback(Text.literal("[DV] ").formatted(color, Formatting.BOLD).append(Text.literal(text).formatted(Formatting.WHITE)));
    }
// === END PART 2 ===
    private static String getStickyRandomOnlinePlayer(String excludeBuyer) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayNetworkHandler handler = client.getNetworkHandler();
        if (handler == null) return customBuyer;
        String self = client.getSession().getUsername();
        String pName = (client.player != null) ? client.player.getName().getString() : "";
        List<String> valid = new ArrayList<>();
        for (PlayerListEntry e : handler.getPlayerList()) {
            if (e.getProfile() == null) continue;
            String n = e.getProfile().getName();
            if (n == null || !n.matches("^[a-zA-Z0-9_]{3,16}$") || n.equalsIgnoreCase(self) || n.equalsIgnoreCase(pName)) continue;
            if (isBlacklisted(n) || hasMavadforoshJob(e)) continue;
            valid.add(n);
        }
        if (valid.isEmpty()) return customBuyer;
        if (!currentRandomBuyer.isEmpty() && remainingRandomUses > 0 && !isBlacklisted(currentRandomBuyer)
                && (excludeBuyer == null || !currentRandomBuyer.equalsIgnoreCase(excludeBuyer))) {
            for (String on : valid) {
                if (on.equalsIgnoreCase(currentRandomBuyer)) { remainingRandomUses--; saveSettings(); return on; }
            }
        }
        List<String> cand = new ArrayList<>();
        for (String on : valid) if (excludeBuyer == null || !on.equalsIgnoreCase(excludeBuyer)) cand.add(on);
        if (cand.isEmpty()) return customBuyer;
        currentRandomBuyer = cand.get(RANDOM.nextInt(cand.size()));
        remainingRandomUses = (6 + RANDOM.nextInt(17)) - 1;
        saveSettings();
        return currentRandomBuyer;
    }

    private static boolean isBlacklisted(String name) {
        for (String b : blacklist) if (b.equalsIgnoreCase(name)) return true;
        return false;
    }

    private static boolean addToBlacklist(String name) {
        String clean = name.trim();
        if (clean.isEmpty() || isBlacklisted(clean)) return false;
        blacklist.add(clean);
        if (clean.equalsIgnoreCase(currentRandomBuyer)) { currentRandomBuyer = ""; remainingRandomUses = 0; saveSettings(); }
        saveBlacklist();
        return true;
    }

    private static boolean removeFromBlacklist(String name) {
        for (int i = 0; i < blacklist.size(); i++) {
            if (blacklist.get(i).equalsIgnoreCase(name.trim())) { blacklist.remove(i); saveBlacklist(); return true; }
        }
        return false;
    }

    private static boolean hasMavadforoshJob(PlayerListEntry entry) {
        StringBuilder sb = new StringBuilder();
        if (entry.getDisplayName() != null) sb.append(entry.getDisplayName().getString()).append(" ");
        Team t = entry.getScoreboardTeam();
        if (t != null) {
            if (t.getPrefix() != null) sb.append(t.getPrefix().getString()).append(" ");
            if (t.getSuffix() != null) sb.append(t.getSuffix().getString()).append(" ");
        }
        String low = sb.toString().toLowerCase(Locale.ROOT);
        return low.contains("mavadforosh") || low.contains("mavad forosh");
    }

    private static void resetTimer() {
        timerTicksRemaining = switch (timerPreset) {
            case 1 -> (120 + RANDOM.nextInt(181)) * 20;
            case 2 -> (180 + RANDOM.nextInt(241)) * 20;
            case 3 -> (300 + RANDOM.nextInt(301)) * 20;
            default -> -1;
        };
    }

    private static String getTimerLabel() {
        return switch (timerPreset) { case 1 -> "2-5 min"; case 2 -> "3-7 min"; case 3 -> "5-10 min"; default -> "OFF"; };
    }

    private static void saveTemplate(Text msg) {
        try {
            ClientPlayNetworkHandler h = MinecraftClient.getInstance().getNetworkHandler();
            if (h != null) Files.writeString(TEMPLATE_FILE, Text.Serialization.toJsonString(msg, h.getRegistryManager()), StandardCharsets.UTF_8);
        } catch (Exception ignored) {}
    }

    private static MutableText replaceFirstInText(Text text, String target, String rep, boolean[] done) {
        MutableText res = text.copyContentOnly().setStyle(text.getStyle());
        String s = res.getString();
        if (!done[0] && s.contains(target)) {
            int i = s.indexOf(target);
            res = Text.literal(s.substring(0, i) + rep + s.substring(i + target.length())).setStyle(text.getStyle());
            done[0] = true;
        }
        for (Text sib : text.getSiblings()) res.append(replaceFirstInText(sib, target, rep, done));
        return res;
    }

    private static void loadSettings() {
        try {
            if (Files.exists(SETTINGS_FILE)) {
                Properties p = new Properties();
                try (InputStream in = Files.newInputStream(SETTINGS_FILE)) { p.load(in); }
                customBuyer = p.getProperty("customBuyer", "Player123");
                masterEnabled = Boolean.parseBoolean(p.getProperty("masterEnabled", "true"));
                buyerMode = p.getProperty("buyerMode", "RANDOM");
                quickFakeEnabled = Boolean.parseBoolean(p.getProperty("quickFakeEnabled", "true"));
                autoScreenshot = Boolean.parseBoolean(p.getProperty("autoScreenshot", "false"));
                timerPreset = Integer.parseInt(p.getProperty("timerPreset", "0"));
                currentRandomBuyer = p.getProperty("currentRandomBuyer", "");
                remainingRandomUses = Integer.parseInt(p.getProperty("remainingRandomUses", "0"));
            }
        } catch (Exception ignored) {}
    }

    private static void saveSettings() {
        try {
            Properties p = new Properties();
            p.setProperty("customBuyer", customBuyer);
            p.setProperty("masterEnabled", Boolean.toString(masterEnabled));
            p.setProperty("buyerMode", buyerMode);
            p.setProperty("quickFakeEnabled", Boolean.toString(quickFakeEnabled));
            p.setProperty("autoScreenshot", Boolean.toString(autoScreenshot));
            p.setProperty("timerPreset", Integer.toString(timerPreset));
            p.setProperty("currentRandomBuyer", currentRandomBuyer);
            p.setProperty("remainingRandomUses", Integer.toString(remainingRandomUses));
            try (OutputStream out = Files.newOutputStream(SETTINGS_FILE)) { p.store(out, "DivarChanger"); }
        } catch (Exception ignored) {}
    }

    private static void loadBlacklist() {
        try {
            blacklist.clear();
            if (Files.exists(BLACKLIST_FILE)) {
                for (String l : Files.readAllLines(BLACKLIST_FILE, StandardCharsets.UTF_8)) {
                    if (!l.trim().isEmpty() && !isBlacklisted(l.trim())) blacklist.add(l.trim());
                }
            }
        } catch (Exception ignored) {}
    }

    private static void saveBlacklist() {
        try { Files.write(BLACKLIST_FILE, blacklist, StandardCharsets.UTF_8); } catch (Exception ignored) {}
    }
// === END PART 3 ===
    public static class DivarConfigScreen extends Screen {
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
            int cx = this.width / 2, cy = this.height / 2;
            int cardW = 384, cardH = 228;
            int left = cx - cardW / 2, top = cy - cardH / 2, right = left + cardW;

            this.addDrawableChild(ButtonWidget.builder(Text.literal("✕").formatted(Formatting.RED, Formatting.BOLD), b -> this.close())
                    .dimensions(right - 22, top + 4, 18, 16).build());

            int lx = left + 8, cw = 166;
            this.addDrawableChild(ButtonWidget.builder(Text.literal("Mod: ").formatted(Formatting.WHITE)
                    .append(Text.literal(masterEnabled ? "ON" : "OFF").formatted(masterEnabled ? Formatting.GREEN : Formatting.RED, Formatting.BOLD)),
                    b -> { masterEnabled = !masterEnabled; saveSettings(); this.init(); }).dimensions(lx, top + 27, cw, 18).build());

            Formatting mc = "RANDOM".equals(buyerMode) ? Formatting.AQUA : ("CUSTOM".equals(buyerMode) ? Formatting.LIGHT_PURPLE : Formatting.GRAY);
            this.addDrawableChild(ButtonWidget.builder(Text.literal("Mode: ").formatted(Formatting.WHITE)
                    .append(Text.literal("RANDOM".equals(buyerMode) ? "RANDOM (6-22x)" : buyerMode).formatted(mc, Formatting.BOLD)),
                    b -> { buyerMode = "RANDOM".equals(buyerMode) ? "CUSTOM" : ("CUSTOM".equals(buyerMode) ? "OFF" : "RANDOM"); saveSettings(); this.init(); })
                    .dimensions(lx, top + 48, cw, 18).build());

            this.addDrawableChild(ButtonWidget.builder(Text.literal("Quick Fake: ").formatted(Formatting.WHITE)
                    .append(Text.literal(quickFakeEnabled ? "ON" : "OFF").formatted(quickFakeEnabled ? Formatting.GREEN : Formatting.RED, Formatting.BOLD)),
                    b -> { quickFakeEnabled = !quickFakeEnabled; saveSettings(); this.init(); }).dimensions(lx, top + 69, cw, 18).build());

            this.addDrawableChild(ButtonWidget.builder(Text.literal("Auto SS: ").formatted(Formatting.WHITE)
                    .append(Text.literal(autoScreenshot ? "ON" : "OFF").formatted(autoScreenshot ? Formatting.GREEN : Formatting.RED, Formatting.BOLD)),
                    b -> { autoScreenshot = !autoScreenshot; saveSettings(); this.init(); }).dimensions(lx, top + 90, cw, 18).build());

            this.addDrawableChild(ButtonWidget.builder(Text.literal("Timer: ").formatted(Formatting.WHITE)
                    .append(Text.literal(getTimerLabel()).formatted(timerPreset > 0 ? Formatting.GOLD : Formatting.GRAY, Formatting.BOLD)),
                    b -> { timerPreset = (timerPreset + 1) % 4; resetTimer(); saveSettings(); this.init(); }).dimensions(lx, top + 111, cw, 18).build());

            this.addDrawableChild(ButtonWidget.builder(Text.literal("Test").formatted(Formatting.YELLOW),
                    b -> executeFakeSale(MinecraftClient.getInstance(), false)).dimensions(lx, top + 134, 80, 18).build());

            this.addDrawableChild(ButtonWidget.builder(Text.literal("Fake Sale").formatted(Formatting.AQUA, Formatting.BOLD),
                    b -> { MinecraftClient m = MinecraftClient.getInstance(); m.setScreen(null); executeFakeSale(m, true); })
                    .dimensions(lx + 86, top + 134, 80, 18).build());

            int rx = left + 184;
            this.customBuyerField = new TextFieldWidget(this.textRenderer, rx, top + 36, 192, 16, Text.literal("Custom Buyer"));
            this.customBuyerField.setMaxLength(24);
            this.customBuyerField.setText(customBuyer);
            this.customBuyerField.setChangedListener(v -> { if (!v.trim().isEmpty()) { customBuyer = v.trim(); saveSettings(); } });
            this.addDrawableChild(this.customBuyerField);

            this.blacklistInputField = new TextFieldWidget(this.textRenderer, rx, top + 66, 148, 16, Text.literal("Blacklist Name"));
            this.blacklistInputField.setMaxLength(24);
            this.addDrawableChild(this.blacklistInputField);

            this.addDrawableChild(ButtonWidget.builder(Text.literal("+ Add").formatted(Formatting.GREEN, Formatting.BOLD), b -> addBl())
                    .dimensions(rx + 152, top + 66, 40, 16).build());

            int pages = Math.max(1, (int) Math.ceil(blacklist.size() / 6.0));
            if (blacklistPage >= pages) blacklistPage = pages - 1;
            int start = blacklistPage * 6;
            for (int i = 0; i < 6 && (start + i) < blacklist.size(); i++) {
                String bn = blacklist.get(start + i);
                this.addDrawableChild(ButtonWidget.builder(Text.literal("✕ " + bn).setStyle(Style.EMPTY.withColor(0xFF7675)),
                        b -> { removeFromBlacklist(bn); this.init(); }).dimensions(rx + ((i % 2) * 98), top + 86 + ((i / 2) * 18), 94, 16).build());
            }

            this.addDrawableChild(ButtonWidget.builder(Text.literal("<"), b -> { if (blacklistPage > 0) { blacklistPage--; this.init(); } })
                    .dimensions(rx, top + 141, 22, 14).build());
            this.addDrawableChild(ButtonWidget.builder(Text.literal(">"), b -> { if (blacklistPage < Math.max(0, (blacklist.size() - 1) / 6)) { blacklistPage++; this.init(); } })
                    .dimensions(rx + 170, top + 141, 22, 14).build());
        }

        private void addBl() {
            if (this.blacklistInputField == null) return;
            String v = this.blacklistInputField.getText().trim();
            if (!v.isEmpty()) {
                addToBlacklist(v);
                this.blacklistInputField.setText("");
                blacklistPage = Math.min(blacklistPage, Math.max(0, (blacklist.size() - 1) / 6));
                this.init();
            }
        }

        @Override
        public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
            if ((keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) && this.blacklistInputField != null && this.blacklistInputField.isFocused()) {
                addBl();
                return true;
            }
            return super.keyPressed(keyCode, scanCode, modifiers);
        }

        @Override
        public void renderBackground(DrawContext ctx, int mx, int my, float d) {
            super.renderBackground(ctx, mx, my, d);
            int left = this.width / 2 - 192, top = this.height / 2 - 114, right = left + 384, bottom = top + 228;
            ctx.fill(left, top, right, bottom, 0xEB131720);
            ctx.fill(left, top, right, top + 2, 0xFF5CE6FF);
            ctx.drawBorder(left, top, 384, 228, 0xFF2D3748);
            ctx.fill(left + 6, top + 23, right - 6, top + 24, 0xFF2D3748);
            ctx.fill(left + 179, top + 26, left + 180, top + 157, 0xFF2D3748);
            ctx.fill(left + 8, top + 160, right - 8, bottom - 6, 0xFF0C0F16);
            ctx.drawBorder(left + 8, top + 160, 368, 62, masterEnabled ? 0xFF1F4E5F : 0xFF4A202A);
        }

        @Override
        public void render(DrawContext ctx, int mx, int my, float d) {
            super.render(ctx, mx, my, d);
            int left = this.width / 2 - 192, top = this.height / 2 - 114, rx = left + 184, sx = left + 14, sy = top + 164;
            ctx.drawTextWithShadow(this.textRenderer, Text.literal("DIVAR CHANGER").setStyle(Style.EMPTY.withColor(0x5CE6FF).withBold(true)), left + 10, top + 8, 0xFFFFFF);
            ctx.drawTextWithShadow(this.textRenderer, Text.literal("• Control Panel").formatted(Formatting.GRAY), left + 94, top + 8, 0xAAAAAA);
            ctx.drawTextWithShadow(this.textRenderer, Text.literal("Custom Buyer Name:").formatted(Formatting.GRAY), rx, top + 26, 0xCCCCCC);
            ctx.drawTextWithShadow(this.textRenderer, Text.literal("Blacklist (Tap to remove):").formatted(Formatting.GRAY), rx, top + 56, 0xCCCCCC);
            int pages = Math.max(1, (int) Math.ceil(blacklist.size() / 6.0));
            ctx.drawCenteredTextWithShadow(this.textRenderer, Text.literal("Page " + (blacklistPage + 1) + "/" + pages).formatted(Formatting.GRAY), rx + 96, top + 144, 0xAAAAAA);

            boolean act = masterEnabled && !"OFF".equals(buyerMode);
            ctx.drawTextWithShadow(this.textRenderer, Text.literal("STATUS OVERVIEW: ").setStyle(Style.EMPTY.withColor(0x5CE6FF).withBold(true))
                    .append(Text.literal(act ? "● SYSTEM ACTIVE" : (masterEnabled ? "● STANDBY (MODE OFF)" : "● SYSTEM DISABLED"))
                            .formatted(act ? Formatting.GREEN : (masterEnabled ? Formatting.YELLOW : Formatting.RED), Formatting.BOLD)), sx, sy, 0xFFFFFF);

            boolean eq = masterEnabled && quickFakeEnabled;
            ctx.drawTextWithShadow(this.textRenderer, Text.literal("Mod: ").formatted(Formatting.GRAY)
                    .append(Text.literal(masterEnabled ? "ON" : "OFF").formatted(masterEnabled ? Formatting.GREEN : Formatting.RED, Formatting.BOLD))
                    .append(Text.literal(" | Mode: ").formatted(Formatting.DARK_GRAY))
                    .append(Text.literal(buyerMode).formatted("RANDOM".equals(buyerMode) ? Formatting.AQUA : ("CUSTOM".equals(buyerMode) ? Formatting.LIGHT_PURPLE : Formatting.RED), Formatting.BOLD))
                    .append(Text.literal(" | QuickFake: ").formatted(Formatting.DARK_GRAY))
                    .append(Text.literal(eq ? "ON" : "OFF").formatted(eq ? Formatting.GREEN : Formatting.RED, Formatting.BOLD))
                    .append(Text.literal(" | AutoSS: ").formatted(Formatting.DARK_GRAY))
                    .append(Text.literal(autoScreenshot ? "ON" : "OFF").formatted(autoScreenshot ? Formatting.GREEN : Formatting.RED, Formatting.BOLD)), sx, sy + 13, 0xFFFFFF);

            boolean et = masterEnabled && timerPreset > 0;
            String ts = et ? getTimerLabel() + (timerTicksRemaining > 0 ? String.format(" (%d:%02d)", (timerTicksRemaining / 20) / 60, (timerTicksRemaining / 20) % 60) : "") : "OFF";
            ctx.drawTextWithShadow(this.textRenderer, Text.literal("Timer: ").formatted(Formatting.GRAY)
                    .append(Text.literal(ts).formatted(et ? Formatting.GOLD : Formatting.RED, Formatting.BOLD))
                    .append(Text.literal(" | Blacklist: ").formatted(Formatting.DARK_GRAY))
                    .append(Text.literal(blacklist.size() + " Blocked").formatted(blacklist.isEmpty() ? Formatting.GRAY : Formatting.YELLOW, Formatting.BOLD))
                    .append(Text.literal(" | Anti-Mavadforosh: ").formatted(Formatting.DARK_GRAY))
                    .append(Text.literal("ON").formatted(Formatting.GREEN, Formatting.BOLD)), sx, sy + 26, 0xFFFFFF);

            String ti = (!masterEnabled || "OFF".equals(buyerMode)) ? "None (Disabled)" : ("RANDOM".equals(buyerMode)
                    ? ((!currentRandomBuyer.isEmpty() && remainingRandomUses > 0) ? currentRandomBuyer + " (" + remainingRandomUses + " left)" : "Auto Online (6-22x)") : customBuyer + " (Custom)");
            boolean hs = Files.exists(TEMPLATE_FILE);
            ctx.drawTextWithShadow(this.textRenderer, Text.literal("Buyer: ").formatted(Formatting.GRAY)
                    .append(Text.literal(ti).setStyle(Style.EMPTY.withColor(0xF7A8D8)))
                    .append(Text.literal(" | Colors: ").formatted(Formatting.DARK_GRAY))
                    .append(Text.literal(hs ? "Synced ✓" : "Default").formatted(hs ? Formatting.GREEN : Formatting.YELLOW, Formatting.BOLD)), sx, sy + 39, 0xFFFFFF);
        }

        @Override
        public void close() {
            if (this.client != null) this.client.setScreen(this.parent);
        }
    }
}
// === END PART 4 (FINAL) ===
