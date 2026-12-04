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
    static final Path CONFIG_DIR = FabricLoader.getInstance().getConfigDir();
    static final Path SETTINGS_FILE = CONFIG_DIR.resolve("divarchanger_settings.properties");
    static final Path BLACKLIST_FILE = CONFIG_DIR.resolve("divarchanger_blacklist.txt");
    static final Path TEMPLATE_FILE = CONFIG_DIR.resolve("divarchanger_template.json");
    static final Random RANDOM = new Random();

    static KeyBinding openMenuKey;
    static KeyBinding quickFakeKey;

    static String customBuyer = "Player123";
    static boolean masterEnabled = true;
    static String buyerMode = "RANDOM";
    static boolean quickFakeEnabled = true;
    static boolean autoScreenshot = false;
    static int timerPreset = 0;

    static String currentRandomBuyer = "";
    static int remainingRandomUses = 0;
    static final List<String> blacklist = new ArrayList<>();

    static int screenshotDelayTicks = -1;
    static int timerTicksRemaining = -1;
    static boolean pendingOpenMenu = false;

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
// --- END OF 1A ---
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
                                masterEnabled = true; buyerMode = "CUSTOM"; saveSettings();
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
                                                masterEnabled = true; buyerMode = "CUSTOM"; saveSettings();
                                                context.getSource().sendFeedback(Text.literal("[DV] ").formatted(Formatting.GREEN, Formatting.BOLD)
                                                        .append(Text.literal("Custom Buyer shod: ").formatted(Formatting.WHITE))
                                                        .append(Text.literal(customBuyer).setStyle(Style.EMPTY.withColor(0xF7A8D8))));
                                                return 1;
                                            }))))
                    .then(ClientCommandManager.literal("random")
                            .then(ClientCommandManager.literal("on").executes(context -> {
                                masterEnabled = true; buyerMode = "RANDOM"; saveSettings();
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
                            .then(ClientCommandManager.argument("name", StringArgumentType.word()).executes(context -> {
                                String name = StringArgumentType.getString(context, "name").trim();
                                sendInfo(context.getSource(), addToBlacklist(name) ? "Blocked: " + name : "Ghablan dar blacklist bood.", Formatting.YELLOW);
                                return 1;
                            })))
                    .then(ClientCommandManager.literal("unblock")
                            .then(ClientCommandManager.argument("name", StringArgumentType.word()).executes(context -> {
                                String name = StringArgumentType.getString(context, "name").trim();
                                sendInfo(context.getSource(), removeFromBlacklist(name) ? "Unblocked: " + name : "Dar blacklist peyda nashod.", Formatting.GREEN);
                                return 1;
                            })))
                    .then(ClientCommandManager.literal("fake").executes(context -> { executeFakeSale(MinecraftClient.getInstance(), true); return 1; }))
                    .then(ClientCommandManager.literal("test").executes(context -> { executeFakeSale(MinecraftClient.getInstance(), false); return 1; })));

            dispatcher.register(ClientCommandManager.literal("autoss")
                    .then(ClientCommandManager.literal("on").executes(context -> {
                        autoScreenshot = true; saveSettings();
                        sendInfo(context.getSource(), "Auto-Screenshot: ON", Formatting.GREEN);
                        return 1;
                    }))
                    .then(ClientCommandManager.literal("off").executes(context -> {
                        autoScreenshot = false; saveSettings();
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
                    String rep = "RANDOM".equals(buyerMode) ? getStickyRandomOnlinePlayer(oldBuyer) : customBuyer;
                    return replaceFirstInText(message, oldBuyer, rep, new boolean[]{false});
                }
            }
            return message;
        });
    }

    static void executeFakeSale(MinecraftClient client, boolean allowScreenshot) {
        if (client == null || client.player == null || client.getNetworkHandler() == null) return;
        String target = "RANDOM".equals(buyerMode) ? getStickyRandomOnlinePlayer(null) : customBuyer;
        client.player.sendMessage(buildDivarMessage(client.getNetworkHandler().getRegistryManager(), target), false);
        if (allowScreenshot && autoScreenshot) screenshotDelayTicks = 3;
    }

    static MutableText buildDivarMessage(RegistryWrapper.WrapperLookup registryAccess, String targetName) {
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

    static void sendInfo(FabricClientCommandSource source, String text, Formatting color) {
        source.sendFeedback(Text.literal("[DV] ").formatted(color, Formatting.BOLD).append(Text.literal(text).formatted(Formatting.WHITE)));
    }

    static String getStickyRandomOnlinePlayer(String excludeBuyer) {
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

    static boolean isBlacklisted(String name) {
        for (String b : blacklist) if (b.equalsIgnoreCase(name)) return true;
        return false;
    }

    static boolean addToBlacklist(String name) {
        String clean = name.trim();
        if (clean.isEmpty() || isBlacklisted(clean)) return false;
        blacklist.add(clean);
        if (clean.equalsIgnoreCase(currentRandomBuyer)) { currentRandomBuyer = ""; remainingRandomUses = 0; saveSettings(); }
        saveBlacklist();
        return true;
    }

    static boolean removeFromBlacklist(String name) {
        for (int i = 0; i < blacklist.size(); i++) {
            if (blacklist.get(i).equalsIgnoreCase(name.trim())) { blacklist.remove(i); saveBlacklist(); return true; }
        }
        return false;
    }

    static boolean hasMavadforoshJob(PlayerListEntry entry) {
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

    static void resetTimer() {
        timerTicksRemaining = switch (timerPreset) {
            case 1 -> (120 + RANDOM.nextInt(181)) * 20;
            case 2 -> (180 + RANDOM.nextInt(241)) * 20;
            case 3 -> (300 + RANDOM.nextInt(301)) * 20;
            default -> -1;
        };
    }

    static String getTimerLabel() {
        return switch (timerPreset) { case 1 -> "2-5 min"; case 2 -> "3-7 min"; case 3 -> "5-10 min"; default -> "OFF"; };
    }

    static void saveTemplate(Text msg) {
        try {
            ClientPlayNetworkHandler h = MinecraftClient.getInstance().getNetworkHandler();
            if (h != null) Files.writeString(TEMPLATE_FILE, Text.Serialization.toJsonString(msg, h.getRegistryManager()), StandardCharsets.UTF_8);
        } catch (Exception ignored) {}
    }

    static MutableText replaceFirstInText(Text text, String target, String rep, boolean[] done) {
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

    static void loadSettings() {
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

    static void saveSettings() {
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

    static void loadBlacklist() {
        try {
            blacklist.clear();
            if (Files.exists(BLACKLIST_FILE)) {
                for (String l : Files.readAllLines(BLACKLIST_FILE, StandardCharsets.UTF_8)) {
                    if (!l.trim().isEmpty() && !isBlacklisted(l.trim())) blacklist.add(l.trim());
                }
            }
        } catch (Exception ignored) {}
    }

    static void saveBlacklist() {
        try { Files.write(BLACKLIST_FILE, blacklist, StandardCharsets.UTF_8); } catch (Exception ignored) {}
    }
}
// --- END OF 1B ---
    
