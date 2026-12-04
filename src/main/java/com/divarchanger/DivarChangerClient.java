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
                    .executes(context -> { pendingOpenMenu = true; return 1; })
                    .then(ClientCommandManager.literal("menu").executes(context -> { pendingOpenMenu = true; return 1; }))
                    .then(ClientCommandManager.literal("on").executes(context -> {
                        masterEnabled = true;
                        if ("OFF".equals(buyerMode)) buyerMode = "RANDOM";
                        saveSettings();
                        sendInfo(context.getSource(), "Mod Roshan Shod (Mode: " + buyerMode + ")", Formatting.GREEN);
                        return 1;
                    }))
                    .then(ClientCommandManager.literal("off").executes(context -> {
                        masterEnabled = false;
                        saveSettings();
                        sendInfo(context.getSource(), "Mod Kamel Khamoosh Shod (OFF)", Formatting.RED);
                        return 1;
                    }))
                    .then(ClientCommandManager.literal("custom")
                            .then(ClientCommandManager.literal("on").executes(context -> {
                                masterEnabled = true;
                                buyerMode = "CUSTOM";
                                saveSettings();
                                sendInfo(context.getSource(), "Custom Buyer: ON (" + customBuyer + ")", Formatting.GREEN);
                                return 1;
                            }))
                            .then(ClientCommandManager.literal("off").executes(context -> {
                                if ("CUSTOM".equals(buyerMode)) buyerMode = "OFF";
                                saveSettings();
                                sendInfo(context.getSource(), "Custom Buyer: OFF", Formatting.RED);
                                return 1;
                            }))
                            .then(ClientCommandManager.literal("set")
                                    .then(ClientCommandManager.argument("name", StringArgumentType.greedyString())
                                            .executes(context -> {
                                                customBuyer = StringArgumentType.getString(context, "name").trim();
                                                masterEnabled = true;
                                                buyerMode = "CUSTOM";
                                                saveSettings();
                                                context.getSource().sendFeedback(
                                                        Text.literal("[DV] ").formatted(Formatting.GREEN, Formatting.BOLD)
                                                                .append(Text.literal("Custom Buyer shod: ").formatted(Formatting.WHITE))
                                                                .append(Text.literal(customBuyer).setStyle(Style.EMPTY.withColor(0xF7A8D8))));
                                                return 1;
                                            }))))
                    .then(ClientCommandManager.literal("random")
                            .then(ClientCommandManager.literal("on").executes(context -> {
                                masterEnabled = true;
                                buyerMode = "RANDOM";
                                saveSettings();
                                sendInfo(context.getSource(), "Random Online Buyer: ON (6-22x)", Formatting.GREEN);
                                return 1;
                            }))
                            .then(ClientCommandManager.literal("off").executes(context -> {
                                if ("RANDOM".equals(buyerMode)) buyerMode = "OFF";
                                saveSettings();
                                sendInfo(context.getSource(), "Random Online Buyer: OFF", Formatting.RED);
                                return 1;
                            })))
                    .then(ClientCommandManager.literal("block")
                            .then(ClientCommandManager.argument("name", StringArgumentType.word())
                                    .executes(context -> {
                                        String name = StringArgumentType.getString(context, "name").trim();
                                        sendInfo(context.getSource(), addToBlacklist(name) ? "Blocked: " + name : "Ghablan dar blacklist bood.", Formatting.YELLOW);
                                        return 1;
                                    })))
                    .then(ClientCommandManager.literal("unblock")
                            .then(ClientCommandManager.argument("name", StringArgumentType.word())
                                    .executes(context -> {
                                        String name = StringArgumentType.getString(context, "name").trim();
                                        sendInfo(context.getSource(), removeFromBlacklist(name) ? "Unblocked: " + name : "Dar blacklist peyda nashod.", Formatting.GREEN);
                                        return 1;
                                    })))
                    .then(ClientCommandManager.literal("fake").executes(context -> {
                        executeFakeSale(MinecraftClient.getInstance(), true);
                        return 1;
                    }))
                    .then(ClientCommandManager.literal("test").executes(context -> {
                        executeFakeSale(MinecraftClient.getInstance(), false);
                        return 1;
                    })));

            dispatcher.register(ClientCommandManager.literal("autoss")
                    .then(ClientCommandManager.literal("on").executes(context -> {
                        autoScreenshot = true;
                        saveSettings();
                        sendInfo(context.getSource(), "Auto-Screenshot: ON", Formatting.GREEN);
                        return 1;
                    }))
                    .then(ClientCommandManager.literal("off").executes(context -> {
                        autoScreenshot = false;
                        saveSettings();
                        sendInfo(context.getSource(), "Auto-Screenshot: OFF", Formatting.RED);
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
                    String replacementBuyer = "RANDOM".equals(buyerMode) ? getStickyRandomOnlinePlayer(oldBuyer) : customBuyer;
                    return replaceFirstInText(message, oldBuyer, replacementBuyer, new boolean[]{false});
                }
            }
            return message;
        });
    }

    private static void executeFakeSale(MinecraftClient client, boolean allowScreenshot) {
        if (client == null || client.player == null || client.getNetworkHandler() == null) return;
        String targetName = "RANDOM".equals(buyerMode) ? getStickyRandomOnlinePlayer(null) : customBuyer;
        client.player.sendMessage(buildDivarMessage(client.getNetworkHandler().getRegistryManager(), targetName), false);
        if (allowScreenshot && autoScreenshot) screenshotDelayTicks = 3;
    }

    private static MutableText buildDivarMessage(RegistryWrapper.WrapperLookup registryAccess, String targetName) {
        try {
            if (Files.exists(TEMPLATE_FILE)) {
                String json = Files.readString(TEMPLATE_FILE, StandardCharsets.UTF_8);
                MutableText savedText = Text.Serialization.fromJson(json, registryAccess);
                if (savedText != null) {
                    String plain = savedText.getString();
                    if (plain.startsWith("[Divar] ") && plain.contains(" just bought ")) {
                        String afterPrefix = plain.substring("[Divar] ".length());
                        int spaceIdx = afterPrefix.indexOf(' ');
                        if (spaceIdx > 0) {
                            return replaceFirstInText(savedText, afterPrefix.substring(0, spaceIdx), targetName, new boolean[]{false});
                        }
                    }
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

    private static String getStickyRandomOnlinePlayer(String excludeBuyer) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayNetworkHandler handler = client.getNetworkHandler();
        if (handler == null) return customBuyer;
        String selfName = client.getSession().getUsername();
        String playerEntityName = (client.player != null) ? client.player.getName().getString() : "";

        List<String> validOnlinePlayers = new ArrayList<>();
        for (PlayerListEntry entry : handler.getPlayerList()) {
            if (entry.getProfile() == null) continue;
            String name = entry.getProfile().getName();
            if (name == null || !name.matches("^[a-zA-Z0-9_]{3,16}$")) continue;
            if (name.equalsIgnoreCase(selfName) || name.equalsIgnoreCase(playerEntityName)) continue;
            if (isBlacklisted(name) || hasMavadforoshJob(entry)) continue;
            validOnlinePlayers.add(name);
        }
        if (validOnlinePlayers.isEmpty()) return customBuyer;

        if (!currentRandomBuyer.isEmpty() && remainingRandomUses > 0 && !isBlacklisted(currentRandomBuyer)
                && (excludeBuyer == null || !currentRandomBuyer.equalsIgnoreCase(excludeBuyer))) {
            for (String onlineName : validOnlinePlayers) {
                if (onlineName.equalsIgnoreCase(currentRandomBuyer)) {
                    remainingRandomUses--;
                    saveSettings();
                    return onlineName;
                }
            }
        }

        List<String> candidates = new ArrayList<>();
        for (String onlineName : validOnlinePlayers) {
            if (excludeBuyer == null || !onlineName.equalsIgnoreCase(excludeBuyer)) candidates.add(onlineName);
        }
        if (candidates.isEmpty()) return customBuyer;

        currentRandomBuyer = candidates.get(RANDOM.nextInt(candidates.size()));
        remainingRandomUses = (6 + RANDOM.nextInt(17)) - 1;
        saveSettings();
        return currentRandomBuyer;
    }

    private static boolean isBlacklisted(String name) {
        for (String blocked : blacklist) {
            if (blocked.equalsIgnoreCase(name)) return true;
        }
        return false;
    }

    private static boolean addToBlacklist(String name) {
        String clean = name.trim();
        if (clean.isEmpty() || isBlacklisted(clean)) return false;
        blacklist.add(clean);
        if (clean.equalsIgnoreCase(currentRandomBuyer)) {
            currentRandomBuyer = "";
            remainingRandomUses = 0;
            saveSettings();
        }
        saveBlacklist();
        return true;
    }

    private static boolean removeFromBlacklist(String name) {
        for (int i = 0; i < blacklist.size(); i++) {
            if (blacklist.get(i).equalsIgnoreCase(name.trim())) {
                blacklist.remove(i);
                saveBlacklist();
                return true;
            }
        }
        return false;
    }

    private static boolean hasMavadforoshJob(PlayerListEntry entry) {
        StringBuilder tabText = new StringBuilder();
        if (entry.getDisplayName() != null) tabText.append(entry.getDisplayName().getString()).append(" ");
        Team team = entry.getScoreboardTeam();
        if (team != null) {
            if (team.getPrefix() != null) tabText.append(team.getPrefix().getString()).append(" ");
            if (team.getSuffix() != null) tabText.append(team.getSuffix().getString()).append(" ");
        }
        String lower = tabText.toString().toLowerCase(Locale.ROOT);
        return lower.contains("mavadforosh") || lower.contains("mavad forosh");
    }

    private static void resetTimer() {
        if (timerPreset == 1) timerTicksRemaining = (120 + RANDOM.nextInt(181)) * 20;
        else if (timerPreset == 2) timerTicksRemaining = (180 + RANDOM.nextInt(241)) * 20;
        else if (timerPreset == 3) timerTicksRemaining = (300 + RANDOM.nextInt(301)) * 20;
        else timerTicksRemaining = -1;
    }

    private static String getTimerLabel() {
        return switch (timerPreset) {
            case 1 -> "2-5 min";
            case 2 -> "3-7 min";
            case 3 -> "5-10 min";
            default -> "OFF";
        };
    }

    private static void saveTemplate(Text message) {
        try {
            ClientPlayNetworkHandler handler = MinecraftClient.getInstance().getNetworkHandler();
            if (handler != null) {
                Files.writeString(TEMPLATE_FILE, Text.Serialization.toJsonString(message, handler.getRegistryManager()), StandardCharsets.UTF_8);
            }
        } catch (Exception ignored) {}
    }

    private static MutableText replaceFirstInText(Text text, String target, String replacement, boolean[] replaced) {
        MutableText result = text.copyContentOnly().setStyle(text.getStyle());
        String ownStr = result.getString();
        if (!replaced[0] && ownStr.contains(target)) {
            int idx = ownStr.indexOf(target);
            result = Text.literal(o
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
                            .append(Text.literal(masterEnabled ? "ON" : "OFF").formatted(masterEnabled ? Formatting.GREEN : Formatting.RED, Formatting.BOLD)),
                    btn -> { masterEnabled = !masterEnabled; saveSettings(); this.init(); })
                    .dimensions(leftX, top + 27, colW, 18).build());

            Formatting modeColor = switch (buyerMode) {
                case "RANDOM" -> Formatting.AQUA;
                case "CUSTOM" -> Formatting.LIGHT_PURPLE;
                default -> Formatting.GRAY;
            };
            String modeText = "RANDOM".equals(buyerMode) ? "RANDOM (6-22x)" : buyerMode;
            this.addDrawableChild(ButtonWidget.builder(
                    Text.literal("Mode: ").formatted(Formatting.WHITE).append(Text.literal(modeText).formatted(modeColor, Formatting.BOLD)),
                    btn -> {
                        buyerMode = "RANDOM".equals(buyerMode) ? "CUSTOM" : ("CUSTOM".equals(buyerMode) ? "OFF" : "RANDOM");
                        saveSettings();
                        this.init();
                    }).dimensions(leftX, top + 48, colW, 18).build());

            this.addDrawableChild(ButtonWidget.builder(
                    Text.literal("Quick Fake: ").formatted(Formatting.WHITE)
                            .append(Text.literal(quickFakeEnabled ? "ON" : "OFF").formatted(quickFakeEnabled ? Formatting.GREEN : Formatting.RED, Formatting.BOLD)),
                    btn -> { quickFakeEnabled = !quickFakeEnabled; saveSettings(); this.init(); })
                    .dimensions(leftX, top + 69, colW, 18).build());

            this.addDrawableChild(ButtonWidget.builder(
                    Text.literal("Auto SS: ").formatted(Formatting.WHITE)
                            .append(Text.literal(autoScreenshot ? "ON" : "OFF").formatted(autoScreenshot ? Formatting.GREEN : Formatting.RED, Formatting.BOLD)),
                    btn -> { autoScreenshot = !autoScreenshot; saveSettings(); this.init(); })
                    .dimensions(leftX, top + 90, colW, 18).build());

            this.addDrawableChild(ButtonWidget.builder(
                    Text.literal("Timer: ").formatted(Formatting.WHITE)
                            .append(Text.literal(getTimerLabel()).formatted(timerPreset > 0 ? Formatting.GOLD : Formatting.GRAY, Formatting.BOLD)),
                    btn -> { timerPreset = (timerPreset + 1) % 4; resetTimer(); saveSettings(); this.init(); })
                    .dimensions(leftX, top + 111, colW, 18).build());

            this.addDrawableChild(ButtonWidget.builder(Text.literal("Test").formatted(Formatting.YELLOW),
                    btn -> executeFakeSale(MinecraftClient.getInstance(), false))
                    .dimensions(leftX, top + 134, 80, 18).build());

            this.addDrawableChild(ButtonWidget.builder(Text.literal("Fake Sale").formatted(Formatting.AQUA, Formatting.BOLD),
                    btn -> { MinecraftClient mc = MinecraftClient.getInstance(); mc.setScreen(null); executeFakeSale(mc, true); })
                    .dimensions(leftX + 86, top + 134, 80, 18).build());

            int rightX = left + 184;

            this.customBuyerField = new TextFieldWidget(this.textRenderer, rightX, top + 36, 192, 16, Text.literal("Custom Buyer"));
            this.customBuyerField.setMaxLength(24);
            this.customBuyerField.setText(customBuyer);
            this.customBuyerField.setChangedListener(val -> {
                String trimmed = val.trim();
                if (!trimmed.isEmpty()) { customBuyer = trimmed; saveSettings(); }
            });
            this.addDrawableChild(this.customBuyerField);

            this.blacklistInputField = new TextFieldWidget(this.textRenderer, rightX, top + 66, 148, 16, Text.literal("Blacklist Name"));
            this.blacklistInputField.setMaxLength(24);
            this.addDrawableChild(this.blacklistInputField);

            this.addDrawableChild(ButtonWidget.builder(Text.literal("+ Add").formatted(Formatting.GREEN, Formatting.BOLD),
                    btn -> submitBlacklistInput())
                    .dimensions(rightX + 152, top + 66, 40, 16).build());

            int totalPages = Math.max(1, (int) Math.ceil(blacklist.size() / 6.0));
            if (blacklistPage >= totalPages) blacklistPage = totalPages - 1;
            int startIndex = blacklistPage * 6;
            for (int i = 0; i < 6; i++) {
                int idx = startIndex + i;
                if (idx >= blacklist.size()) break;
                String blockedName = blacklist.get(idx);
                int bx = rightX + ((i % 2) * 98);
                int by = top + 86 + ((i / 2) * 18);
                this.addDrawableChild(ButtonWidget.builder(
                        Text.literal("✕ " + blockedName).setStyle(Style.EMPTY.withColor(0xFF7675)),
                        btn -> { removeFromBlacklist(blockedName); this.init(); })
                        .dimensions(bx, by, 94, 16).build());
            }

            this.addDrawableChild(ButtonWidget.builder(Text.literal("<"), btn -> {
                if (blacklistPage > 0) { blacklistPage--; this.init(); }
            }).dimensions(rightX, top + 141, 22, 14).build());

            this.addDrawableChild(ButtonWidget.builder(Text.literal(">"), btn -> {
                int maxP = Math.max(0, (blacklist.size() - 1) / 6);
                if (blacklistPage < maxP) { blacklistPage++; this.init(); }
            }).dimensions(rightX + 170, top + 141, 22, 14).build());
        }

        private void submitBlacklistInput() {
            if (this.blacklistInputField == null) return;
            String val = this.blacklistInputField.getText().trim();
            if (!val.isEmpty()) {
                addToBlacklist(val);
                this.blacklistInputField.setText("");
                blacklistPage = Math.min(blacklistPage, Math.max(0, (blacklist.size() - 1) / 6));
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
            context.drawBorder(left + 8, statusTop, cardW - 16, statusBottom - statusTop, masterEnabled ? 0xFF1F4E5F : 0xFF4A202A);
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

            int totalPages = Math.max(1, (int) Math.ceil(blacklist.size() / 6.0));
            context.drawCenteredTextWithShadow(this.textRenderer,
                    Text.literal("Page " + (blacklistPage + 1) + "/" + totalPages).formatted(Formatting.GRAY), rightX + 96, top + 144, 0xAAAAAA);

            int sx = left + 14;
            int sy = top + 164;
            boolean activeSystem = masterEnabled && !"OFF".equals(buyerMode);
            MutableText statusHeader = Text.literal("STATUS OVERVIEW: ").setStyle(Style.EMPTY.withColor(0x5CE6FF).withBold(true))
                    .append(Text.literal(activeSystem ? "● SYSTEM ACTIVE" : (masterEnabled ? "● STANDBY (MODE OFF)" : "● SYSTEM DISABLED"))
                            .formatted(activeSystem ? Formatting.GREEN : (masterEnabled ? Formatting.YELLOW : Formatting.RED), Formatting.BOLD));
            context.drawTextWithShadow(this.textRenderer, statusHeader, sx, sy, 0xFFFFFF);

            boolean effectiveQuickFake = masterEnabled && quickFakeEnabled;
            MutableText line1 = Text.empty()
                    .append(Text.literal("Mod: ").formatted(Formatting.GRAY))
                    .append(Text.literal(masterEnabled ? "ON" : "OFF").formatted(masterEnabled ? Formatting.GREEN : Formatting.RED, Formatting.BOLD))
                    .append(Text.literal("  |  Mode: ").formatted(Formatting.DARK_GRAY))
                    .append(Text.literal(buyerMode).formatted("RANDOM".equals(buyerMode) ? Formatting.AQUA : ("CUSTOM".equals(buyerMode) ? Formatting.LIGHT_PURPLE : Formatting.RED), Formatting.BOLD))
                    .append(Text.literal("  |  QuickFake: ").formatted(Formatting.DARK_GRAY))
                    .append(Text.literal(effectiveQuickFake ? "ON" : "OFF").formatted(effectiveQuickFake ? Formatting.GREEN : Formatting.RED, Formatting.BOLD))
                    .append(Text.literal("  |  AutoSS: ").formatted(Formatting.DARK_GRAY))
                    .append(Text.literal(autoScreenshot ? "ON" : "OFF").formatted(autoScreenshot ? Formatting.GREEN : Formatting.RED, Formatting.BOLD));
            context.drawTextWithShadow(this.textRenderer, line1, sx, sy + 13, 0xFFFFFF);

            boolean effectiveTimer = masterEnabled && timerPreset > 0;
            String timerStatusStr = effectiveTimer
                    ? getTimerLabel() + (timerTicksRemaining > 0 ? String.format(" (%d:%02d)", (timerTicksRemaining / 20) / 60, (timerTicksRemaining / 20) % 60) : "")
                    : "OFF";
            MutableText line2 = Text.empty()
                    .append(Text.literal("Timer: ").formatted(Formatting.GRAY))
                    .append(Text.literal(timerStatusStr).formatted(effectiveTimer ? Formatting.GOLD : Formatting.RED, Formatting.BOLD))
                    .append(Text.literal("  |  Blacklist: ").formatted(Formatting.DARK_GRAY))
                    .append(Text.literal(blacklist.size() + " Blocked").formatted(blacklist.isEmpty() ? Formatting.GRAY : Formatting.YELLOW, Formatting.BOLD))
                    .append(Text.literal("  |  Anti-Mavadforosh: ").formatted(Formatting.DARK_GRAY))
                    .append(Text.literal("ON").formatted(Formatting.GREEN, Formatting.BOLD));
            context.drawTextWithShadow(this.textRenderer, line2, sx, sy + 26, 0xFFFFFF);

            String targetInfo = (!masterEnabled || "OFF".equals(buyerMode)) ? "None (Disabled)"
                    : ("RANDOM".equals(buyerMode)
                    ? ((!currentRandomBuyer.isEmpty() && remainingRandomUses > 0) ? currentRandomBuyer + " (" + remainingRandomUses + " uses left)" : "Auto Online (6-22x)")
                    : customBuyer + " (Custom)");
            boolean hasServerTemplate = Files.exists(TEMPLATE_FILE);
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
}
// END OF FILE
    
