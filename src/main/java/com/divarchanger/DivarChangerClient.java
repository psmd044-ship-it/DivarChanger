package com.divarchanger;

import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.text.MutableText;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public class DivarChangerClient implements ClientModInitializer {
    private static final Path CONFIG_FILE = FabricLoader.getInstance()
            .getConfigDir()
            .resolve("divarchanger_buyer.txt");

    private static String fakeBuyer = "Player123";

    @Override
    public void onInitializeClient() {
        loadBuyer();

        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {
            dispatcher.register(ClientCommandManager.literal("setbuyer")
                    .then(ClientCommandManager.argument("name", StringArgumentType.greedyString())
                            .executes(context -> {
                                fakeBuyer = StringArgumentType.getString(context, "name").trim();
                                saveBuyer();
                                context.getSource().sendFeedback(
                                        Text.literal("[DivarChanger] ").formatted(Formatting.GREEN)
                                                .append(Text.literal("Esm kharidar shod: ").formatted(Formatting.WHITE))
                                                .append(Text.literal(fakeBuyer).setStyle(Style.EMPTY.withColor(0xF3A6CE)))
                                );
                                return 1;
                            })
                    )
            );

            dispatcher.register(ClientCommandManager.literal("testdivar")
                    .executes(context -> {
                        MutableText preview = Text.empty()
                                .append(Text.literal("[").setStyle(Style.EMPTY.withColor(Formatting.GRAY).withBold(true)))
                                .append(Text.literal("Divar").setStyle(Style.EMPTY.withColor(Formatting.WHITE).withBold(true)))
                                .append(Text.literal("]").setStyle(Style.EMPTY.withColor(Formatting.GRAY).withBold(true)))
                                .append(Text.literal(" " + fakeBuyer).setStyle(Style.EMPTY.withColor(0xF3A6CE).withBold(false)))
                                .append(Text.literal(" just bought ").setStyle(Style.EMPTY.withColor(0xDCEEFF).withBold(false)))
                                .append(Text.literal("x4 ").setStyle(Style.EMPTY.withColor(0x6CE5FF).withBold(false)))
                                .append(Text.literal("سیگار ").setStyle(Style.EMPTY.withColor(Formatting.YELLOW).withBold(false)))
                                .append(Text.literal("بهمن ").setStyle(Style.EMPTY.withColor(0xE87A24).withBold(false)))
                                .append(Text.literal("for ").setStyle(Style.EMPTY.withColor(0xDCEEFF).withBold(true)))
                                .append(Text.literal("$12.").setStyle(Style.EMPTY.withColor(0x6CE5FF).withBold(true)));
                        context.getSource().sendFeedback(preview);
                        return 1;
                    })
            );
        });

        ClientReceiveMessageEvents.MODIFY_GAME.register((message, overlay) -> {
            if (overlay) {
                return message;
            }
            String plain = message.getString();
            if (plain.startsWith("[Divar] ") && plain.contains(" just bought ")) {
                String afterPrefix = plain.substring("[Divar] ".length());
                int spaceIdx = afterPrefix.indexOf(' ');
                if (spaceIdx > 0) {
                    String oldBuyer = afterPrefix.substring(0, spaceIdx);
                    return replaceInText(message, oldBuyer, fakeBuyer);
                }
            }
            return message;
        });
    }

    private static MutableText replaceInText(Text text, String target, String replacement) {
        if (!text.getString().contains(target)) {
            return text.copy();
        }
        MutableText result = text.copyContentOnly().setStyle(text.getStyle());
        String ownStr = result.getString();
        if (ownStr.contains(target)) {
            result = Text.literal(ownStr.replace(target, replacement)).setStyle(text.getStyle());
        }
        for (Text sibling : text.getSiblings()) {
            result.append(replaceInText(sibling, target, replacement));
        }
        return result;
    }

    private static void loadBuyer() {
        try {
            if (Files.exists(CONFIG_FILE)) {
                String saved = Files.readString(CONFIG_FILE, StandardCharsets.UTF_8).trim();
                if (!saved.isEmpty()) {
                    fakeBuyer = saved;
                }
            }
        } catch (Exception ignored) {
        }
    }

    private static void saveBuyer() {
        try {
            Files.writeString(CONFIG_FILE, fakeBuyer, StandardCharsets.UTF_8);
        } catch (Exception ignored) {
        }
    }
}
