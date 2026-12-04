package com.divarchanger;

import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.util.ScreenshotRecorder;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.scoreboard.Team;
import net.minecraft.text.MutableText;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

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
    private static final Path TEMPLATE_FILE = CONFIG_DIR.resolve("divarchanger_template.json");

    private static final Random RANDOM = new Random();

    private static String customBuyer = "Player123";
    private static boolean masterEnabled = true;
    private static String buyerMode = "CUSTOM"; // CUSTOM, RANDOM, OFF
    private static boolean autoScreenshot = false;

    private static String currentRandomBuyer = "";
    private static int remainingRandomUses = 0;

    private static int screenshotDelayTicks = -1;

    @Override
    public void onInitializeClient() {
        loadSettings();

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (screenshotDelayTicks > 0) {
                screenshotDelayTicks--;
            } else if (screenshotDelayTicks == 0) {
                screenshotDelayTicks = -1;
                if (client.getFramebuffer() != null) {
                    ScreenshotRecorder.saveScreenshot(client.runDirectory, client.getFramebuffer(), text -> {});
                }
            }
        });

        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {
            dispatcher.register(ClientCommandManager.literal("divar")
                    .then(ClientCommandManager.literal("on")
                            .executes(context -> {
                                masterEnabled = true;
                                if ("OFF".equals(buyerMode)) {
                                    buyerMode = "CUSTOM";
                                }
                                saveSettings();
                                sendInfo(context.getSource(), "Mod Roshan Shod (Mode: " + buyerMode + ")", Formatting.GREEN);
                                return 1;
                            })
                    )
                    .then(ClientCommandManager.literal("off")
                            .executes(context -> {
                                masterEnabled = false;
                                saveSettings();
                                sendInfo(context.getSource(), "Mod Kamel Khamoosh Shod (OFF)", Formatting.RED);
                                return 1;
                            })
                    )
                    .then(ClientCommandManager.literal("custom")
                            .then(ClientCommandManager.literal("on")
                                    .executes(context -> {
                                        masterEnabled = true;
                                        buyerMode = "CUSTOM";
                                        saveSettings();
                                        sendInfo(context.getSource(), "Custom Buyer: ON (" + customBuyer + ")", Formatting.GREEN);
                                        return 1;
                                    })
                            )
                            .then(ClientCommandManager.literal("off")
                                    .executes(context -> {
                                        if ("CUSTOM".equals(buyerMode)) {
                                            buyerMode = "OFF";
                                        }
                                        saveSettings();
                                        sendInfo(context.getSource(), "Custom Buyer: OFF", Formatting.RED);
                                        return 1;
                                    })
                            )
                            .then(ClientCommandManager.literal("set")
                                    .then(ClientCommandManager.argument("name", StringArgumentType.greedyString())
                                            .executes(context -> {
                                                customBuyer = StringArgumentType.getString(context, "name").trim();
                                                masterEnabled = true;
                                                buyerMode = "CUSTOM";
                                                saveSettings();
                                                context.getSource().sendFeedback(
                                                        Text.literal("[Divar] ").formatted(Formatting.GREEN, Formatting.BOLD)
                                                                .append(Text.literal("Custom Buyer shod: ").formatted(Formatting.WHITE))
                                                                .append(Text.literal(customBuyer).setStyle(Style.EMPTY.withColor(0xF7A8D8)))
                                                );
                                                return 1;
                                            })
                                    )
                            )
                    )
                    .then(ClientCommandManager.literal("random")
                            .then(ClientCommandManager.literal("on")
                                    .executes(context -> {
                                        masterEnabled = true;
                                        buyerMode = "RANDOM";
                                        saveSettings();
                                        sendInfo(context.getSource(), "Random Online Buyer: ON (6-22x)", Formatting.GREEN);
                                        return 1;
                                    })
                            )
                            .then(ClientCommandManager.literal("off")
                                    .executes(context -> {
                                        if ("RANDOM".equals(buyerMode)) {
                                            buyerMode = "OFF";
                                        }
                                        saveSettings();
                                        sendInfo(context.getSource(), "Random Online Buyer: OFF", Formatting.RED);
                                        return 1;
                                    })
                            )
                    )
                    .then(ClientCommandManager.literal("fake")
                            .executes(context -> {
                                String targetName = "RANDOM".equals(buyerMode)
                                        ? getStickyRandomOnlinePlayer(null)
                                        : customBuyer;

                                context.getSource().sendFeedback(buildDivarMessage(registryAccess, targetName));
                                if (autoScreenshot) {
                                    screenshotDelayTicks = 3;
                                }
                                return 1;
                            })
                    )
                    .then(ClientCommandManager.literal("test")
                            .executes(context -> {
                                String targetName = "RANDOM".equals(buyerMode)
                                        ? getStickyRandomOnlinePlayer(null)
                                        : customBuyer;

                                context.getSource().sendFeedback(buildDivarMessage(registryAccess, targetName));
                                return 1;
                            })
                    )
            );

            dispatcher.register(ClientCommandManager.literal("autoss")
                    .then(ClientCommandManager.literal("on")
                            .executes(context -> {
                                autoScreenshot = true;
                                saveSettings();
                                sendInfo(context.getSource(), "Auto-Screenshot: ON", Formatting.GREEN);
                                return 1;
                            })
                    )
                    .then(ClientCommandManager.literal("off")
                            .executes(context -> {
                                autoScreenshot = false;
                                saveSettings();
                                sendInfo(context.getSource(), "Auto-Screenshot: OFF", Formatting.RED);
                                return 1;
                            })
                    )
            );
        });

        ClientReceiveMessageEvents.MODIFY_GAME.register((message, overlay) -> {
            if (overlay) {
                return message;
            }
            String plain = message.getString();
            if (plain.startsWith("[Divar] ") && plain.contains(" just bought ")) {
                saveTemplate(message);

                if (autoScreenshot) {
                    screenshotDelayTicks = 3;
                }

                if (!masterEnabled || "OFF".equals(buyerMode)) {
                    return message;
                }

                String afterPrefix = plain.substring("[Divar] ".length());
                int spaceIdx = afterPrefix.indexOf(' ');
                if (spaceIdx > 0) {
                    String oldBuyer = afterPrefix.substring(0, spaceIdx);
                    String replacementBuyer = "RANDOM".equals(buyerMode)
                            ? getStickyRandomOnlinePlayer(oldBuyer)
                            : customBuyer;
                    return replaceFirstInText(message, oldBuyer, replacementBuyer, new boolean[]{false});
                }
            }
            return message;
        });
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
                            String oldBuyer = afterPrefix.substring(0, spaceIdx);
                            return replaceFirstInText(savedText, oldBuyer, targetName, new boolean[]{false});
                        }
                    }
                }
            }
        } catch (Exception ignored) {
        }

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
        source.sendFeedback(
                Text.literal("[Divar] ").formatted(color, Formatting.BOLD)
                        .append(Text.literal(text).formatted(Formatting.WHITE))
        );
    }

    private static String getStickyRandomOnlinePlayer(String excludeBuyer) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayNetworkHandler handler = client.getNetworkHandler();
        if (handler == null) {
            return customBuyer;
        }
        String selfName = client.getSession().getUsername();
        String playerEntityName = (client.player != null) ? client.player.getName().getString() : "";

        List<String> validOnlinePlayers = new ArrayList<>();
        for (PlayerListEntry entry : handler.getPlayerList()) {
            if (entry.getProfile() == null) {
                continue;
            }
            String name = entry.getProfile().getName();
            if (name == null || !name.matches("^[a-zA-Z0-9_]{3,16}$")) {
                continue;
            }
            if (name.equalsIgnoreCase(selfName) || name.equalsIgnoreCase(playerEntityName)) {
                continue;
            }
            if (hasMavadforoshJob(entry)) {
                continue;
            }
            validOnlinePlayers.add(name);
        }

        if (validOnlinePlayers.isEmpty()) {
            return customBuyer;
        }

        // Check if current sticky player is still valid, online, and has remaining uses (6 to 22)
        if (!currentRandomBuyer.isEmpty()
                && remainingRandomUses > 0
                && (excludeBuyer == null || !currentRandomBuyer.equalsIgnoreCase(excludeBuyer))) {
            for (String onlineName : validOnlinePlayers) {
                if (onlineName.equalsIgnoreCase(currentRandomBuyer)) {
                    remainingRandomUses--;
                    saveSettings();
                    return onlineName;
                }
            }
        }

        // Pick a new random player from online list (excluding real buyer if any)
        List<String> candidates = new ArrayList<>();
        for (String onlineName : validOnlinePlayers) {
            if (excludeBuyer == null || !onlineName.equalsIgnoreCase(excludeBuyer)) {
                candidates.add(onlineName);
            }
        }
        if (candidates.isEmpty()) {
            return customBuyer;
        }

        currentRandomBuyer = candidates.get(RANDOM.nextInt(candidates.size()));
        int totalBatch = 6 + RANDOM.nextInt(17); // 6 to 22 inclusive
        remainingRandomUses = totalBatch - 1;
        saveSettings();
        return currentRandomBuyer;
    }

    private static boolean hasMavadforoshJob(PlayerListEntry entry) {
        StringBuilder tabText = new StringBuilder();
        if (entry.getDisplayName() != null) {
            tabText.append(entry.getDisplayName().getString()).append(" ");
        }
        Team team = entry.getScoreboardTeam();
        if (team != null) {
            if (team.getPrefix() != null) {
                tabText.append(team.getPrefix().getString()).append(" ");
            }
            if (team.getSuffix() != null) {
                tabText.append(team.getSuffix().getString()).append(" ");
            }
        }
        String lower = tabText.toString().toLowerCase(Locale.ROOT);
        return lower.contains("mavadforosh") || lower.contains("mavad forosh");
    }

    private static void saveTemplate(Text message) {
        try {
            ClientPlayNetworkHandler handler = MinecraftClient.getInstance().getNetworkHandler();
            if (handler != null) {
                String json = Text.Serialization.toJsonString(message, handler.getRegistryManager());
                Files.writeString(TEMPLATE_FILE, json, StandardCharsets.UTF_8);
            }
        } catch (Exception ignored) {
        }
    }

    private static MutableText replaceFirstInText(Text text, String target, String replacement, boolean[] replaced) {
        MutableText result = text.copyContentOnly().setStyle(text.getStyle());
        String ownStr = result.getString();
        if (!replaced[0] && ownStr.contains(target)) {
            int idx = ownStr.indexOf(target);
            String newStr = ownStr.substring(0, idx) + replacement + ownStr.substring(idx + target.length());
            result = Text.literal(newStr).setStyle(text.getStyle());
            replaced[0] = true;
        }
        for (Text sibling : text.getSiblings()) {
            result.append(replaceFirstInText(sibling, target, replacement, replaced));
        }
        return result;
    }

    private static void loadSettings() {
        try {
            if (Files.exists(SETTINGS_FILE)) {
                Properties props = new Properties();
                try (InputStream in = Files.newInputStream(SETTINGS_FILE)) {
                    props.load(in);
                }
                customBuyer = props.getProperty("customBuyer", "Player123");
                masterEnabled = Boolean.parseBoolean(props.getProperty("masterEnabled", "true"));
                buyerMode = props.getProperty("buyerMode", "CUSTOM");
                autoScreenshot = Boolean.parseBoolean(props.getProperty("autoScreenshot", "false"));
                currentRandomBuyer = props.getProperty("currentRandomBuyer", "");
                remainingRandomUses = Integer.parseInt(props.getProperty("remainingRandomUses", "0"));
            }
        } catch (Exception ignored) {
        }
    }

    private static void saveSettings() {
        try {
            Properties props = new Properties();
            props.setProperty("customBuyer", customBuyer);
            props.setProperty("masterEnabled", Boolean.toString(masterEnabled));
            props.setProperty("buyerMode", buyerMode);
            props.setProperty("autoScreenshot", Boolean.toString(autoScreenshot));
            props.setProperty("currentRandomBuyer", currentRandomBuyer);
            props.setProperty("remainingRandomUses", Integer.toString(remainingRandomUses));
            try (OutputStream out = Files.newOutputStream(SETTINGS_FILE)) {
                props.store(out, "DivarChanger Settings");
            }
        } catch (Exception ignored) {
        }
    }
                                              }
