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
    private static String buyerMode = "RANDOM"; // RANDOM, CUSTOM, OFF
    private static boolean quickFakeEnabled = true;
    private static boolean autoScreenshot = false;
    private static int timerPreset = 0; // 0: OFF, 1: 2-5m, 2: 3-7m, 3: 5-10m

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
                "key.divarchanger.open_menu",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_K,
                "category.divarchanger"
        ));

        quickFakeKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.divarchanger.quick_fake",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_G,
                "category.divarchanger"
        ));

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
                    .executes(context -> {
                        pendingOpenMenu = true;
                        return 1;
                    })
                    .then(ClientCommandManager.literal("menu")
                            .executes(context -> {
                                pendingOpenMenu = true;
                                return 1;
                            })
                    )
                    .then(ClientCommandManager.literal("on")
                            .executes(context -> {
                                masterEnabled = true;
                                if ("OFF".equals(buyerMode)) {
                                    buyerMode = "RANDOM";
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
                                                        Text.literal("[DV] ").formatted(Formatting.GREEN, Formatting.BOLD)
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
                    .then(ClientCommandManager.literal("block")
                            .then(ClientCommandManager.argument("name", StringArgumentType.word())
                                    .executes(context -> {
                                        String name = StringArgumentType.getString(context, "name").trim();
                                        if (addToBlacklist(name)) {
                                            sendInfo(context.getSource(), "Blocked: " + name, Formatting.YELLOW);
                                        } else {
                                            sendInfo(context.getSource(), "Ghablan dar blacklist bood.", Formatting.GRAY);
                                        }
                                        return 1;
                                    })
                            )
                    )
                    .then(ClientCommandManager.literal("unblock")
                            .then(ClientCommandManager.argument("name", StringArgumentType.word())
                                    .executes(context -> {
                                        String name = StringArgumentType.getString(context, "name").trim();
                                        if (removeFromBlacklist(name)) {
                                            sendInfo(context.getSource(), "Unblocked: " + name, Formatting.GREEN);
                                        } else {
                                            sendInfo(context.getSource(), "Dar blacklist peyda nashod.", Formatting.GRAY);
                                        }
                                        return 1;
                                    })
                            )
                    )
                    .then(ClientCommandManager.literal("fake")
                            .executes(context -> {
                                executeFakeSale(MinecraftClient.getInstance(), true);
                                return 1;
                            })
                    )
                    .then(ClientCommandManager.literal("test")
                            .executes(context -> {
                                executeFakeSale(MinecraftClient.getInstance(), false);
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

    private static void executeFakeSale(MinecraftClient client, boolean allowScreenshot) {
        if (client == null || client.player == null || client.getNetworkHandler() == null) {
            return;
        }
        String targetName = "RANDOM".equals(buyerMode)
                ? getStickyRandomOnlinePlayer(null)
                : customBuyer;

        MutableText msg = buildDivarMessage(client.getNetworkHandler().getRegistryManager(), targetName);
        client.player.sendMessage(msg, false);

        if (allowScreenshot && autoScreenshot) {
            screenshotDelayTicks = 3;
        }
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
                Text.literal("[DV] ").formatted(color, Formatting.BOLD)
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
            if (isBlacklisted(name) || hasMavadforoshJob(entry)) {
                continue;
            }
            validOnlinePlayers.add(name);
        }

        if (validOnlinePlayers.isEmpty()) {
            return customBuyer;
        }

        if (!currentRandomBuyer.isEmpty()
                && remainingRandomUses > 0
                && !isBlacklisted(currentRandomBuyer)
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
            if (excludeBuyer == null || !onlineName.equalsIgnoreCase(excludeBuyer)) {
                candidates.add(onlineName);
            }
        }
        if (candidates.isEmpty()) {
            return customBuyer;
        }

        currentRandomBuyer = candidates.get(RANDOM.nextInt(candidates.size()));
        int totalBatch = 6 + RANDOM.nextInt(17);
        remainingRandomUses = totalBatch - 1;
        
