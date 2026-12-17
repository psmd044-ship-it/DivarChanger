package com.divarchanger;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.serialization.JsonOps;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.MerchantScreen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.client.util.ScreenshotRecorder;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.scoreboard.Team;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.MutableText;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.text.TextCodecs;
import net.minecraft.util.Formatting;
import net.minecraft.village.TradeOffer;
import net.minecraft.village.TradeOfferList;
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
    static final Path PRODUCTS_FILE = CONFIG_DIR.resolve("divarchanger_products.txt");
    static final Random RANDOM = new Random();

    static class ProductEntry {
        final String plainName;
        String jsonText;
        int count;
        long price;

        ProductEntry(String plainName, String jsonText, int count, long price) {
            this.plainName = plainName;
            this.jsonText = jsonText;
            this.count = Math.max(1, count);
            this.price = Math.max(1L, price);
        }
    }

    static KeyBinding openMenuKey;
    static KeyBinding quickFakeKey;
    static KeyBinding split4xKey;

    static String customBuyer = "Player123";
    static boolean masterEnabled = true;
    static String buyerMode = "RANDOM";
    static boolean quickFakeEnabled = true;
    static boolean split4xEnabled = true;
    static boolean autoScreenshot = true;
    static boolean autoRotateProducts = false;
    static boolean npcEnabled = true;
    static int timerPreset = 0;
    static int minRepeat = 6;
    static int maxRepeat = 22;
    static int selectedProductIndex = 0;
    static int draftCount = 4;
    static long draftPrice = 12L;

    static long fakeBankOffset = 0;
    static long lastKnownRealBalance = -1;

    static String currentRandomBuyer = "";
    static int remainingRandomUses = 0;
    static final List<String> blacklist = new ArrayList<>();
    static final List<ProductEntry> products = new ArrayList<>();

    static int pendingFakeSales = 0;
    static int fakeSaleCooldownTicks = 0;
    static final List<Long> screenshotQueue = new ArrayList<>();
    static int screenshotDelayTicks = -1;
    static boolean takeScreenshotThisFrame = false;
    public static boolean spoofBalanceActive = false;
    public static boolean renderingScoreboard = false;

    static int timerTicksRemaining = -1;
    static boolean pendingOpenMenu = false;
    static final List<int[]> clickQueue = new ArrayList<>();
    static int clickDelayTicks = 0;
    static long lastKeyMs = 0;
// === END PART 1A ===
    @Override
    public void onInitializeClient() {
        loadSettings();
        loadBlacklist();
        loadProducts();
        syncDraftFromSelected();
        resetTimer();

        openMenuKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.divarchanger.open_menu", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_K, KeyBinding.Category.MISC));
        quickFakeKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.divarchanger.quick_fake", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_G, KeyBinding.Category.MISC));
        split4xKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.divarchanger.split_4x", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_H, KeyBinding.Category.MISC));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (pendingOpenMenu) {
                pendingOpenMenu = false;
                client.setScreen(new DivarConfigScreen(null));
                return;
            }
            while (openMenuKey.wasPressed()) {
                if (System.currentTimeMillis() - lastKeyMs > 120) {
                    lastKeyMs = System.currentTimeMillis();
                    client.setScreen(new DivarConfigScreen(client.currentScreen));
                }
            }
            while (quickFakeKey.wasPressed()) {
                if (System.currentTimeMillis() - lastKeyMs > 120 && masterEnabled && quickFakeEnabled && client.player != null) {
                    lastKeyMs = System.currentTimeMillis();
                    enqueueFakeSale();
                }
            }
            while (split4xKey.wasPressed()) {
                if (System.currentTimeMillis() - lastKeyMs > 120 && client.player != null) {
                    lastKeyMs = System.currentTimeMillis();
                    splitActiveHotbarSlotToTarget(client);
                }
            }

            if (masterEnabled && npcEnabled && client.currentScreen instanceof MerchantScreen ms) {
                disableAllTrades(ms);
            }

            if (client.currentScreen != null) {
                clickQueue.clear();
            } else if (!clickQueue.isEmpty() && client.player != null && client.interactionManager != null) {
                if (clickDelayTicks > 0) {
                    clickDelayTicks--;
                } else {
                    int[] act = clickQueue.remove(0);
                    client.interactionManager.clickSlot(client.player.playerScreenHandler.syncId, act[0], act[1], SlotActionType.PICKUP, client.player);
                    clickDelayTicks = 2;
                }
            }

            if (fakeSaleCooldownTicks > 0) {
                fakeSaleCooldownTicks--;
            } else if (pendingFakeSales > 0 && client.player != null) {
                pendingFakeSales--;
                executeFakeSale(client, true);
                if (pendingFakeSales > 0) fakeSaleCooldownTicks = 6;
            }

            if (screenshotDelayTicks > 0) {
                screenshotDelayTicks--;
            } else if (screenshotDelayTicks == 0) {
                screenshotDelayTicks = -1;
                if (!screenshotQueue.isEmpty()) {
                    long priceToAdd = screenshotQueue.remove(0);
                    if (priceToAdd > 0) { fakeBankOffset += priceToAdd; saveSettings(); }
                    takeScreenshotThisFrame = true;
                    if (!screenshotQueue.isEmpty()) screenshotDelayTicks = 5;
                }
            }

            if (masterEnabled && timerPreset > 0 && client.player != null && client.world != null) {
                if (timerTicksRemaining > 0) timerTicksRemaining--;
                else { enqueueFakeSale(); resetTimer(); }
            }
        });

        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {
            dispatcher.register(ClientCommandManager.literal("dv")
                    .executes(c -> { pendingOpenMenu = true; return 1; })
                    .then(ClientCommandManager.literal("menu").executes(c -> { pendingOpenMenu = true; return 1; }))
                    .then(ClientCommandManager.literal("npc")
                            .executes(c -> {
                                npcEnabled = !npcEnabled;
                                saveSettings();
                                if (npcEnabled && !masterEnabled) {
                                    sendInfo(c.getSource(), "NPC Complete: ON (Mod khamoosh ast - /dv on bezan)", Formatting.YELLOW);
                                } else {
                                    sendInfo(c.getSource(), "NPC Complete: " + (npcEnabled ? "ON" : "OFF"),
                                            npcEnabled ? Formatting.GREEN : Formatting.RED);
                                }
                                return 1;
                            })
                            .then(ClientCommandManager.literal("on").executes(c -> {
                                npcEnabled = true;
                                saveSettings();
                                if (masterEnabled) {
                                    sendInfo(c.getSource(), "NPC Complete: ON", Formatting.GREEN);
                                } else {
                                    sendInfo(c.getSource(), "NPC Complete: ON (Mod khamoosh ast - /dv on bezan)", Formatting.YELLOW);
                                }
                                return 1;
                            }))
                            .then(ClientCommandManager.literal("off").executes(c -> {
                                npcEnabled = false;
                                saveSettings();
                                sendInfo(c.getSource(), "NPC Complete: OFF", Formatting.RED);
                                return 1;
                            })))
                    .then(ClientCommandManager.literal("split").executes(c -> { splitActiveHotbarSlotToTarget(MinecraftClient.getInstance()); return 1; }))
                    .then(ClientCommandManager.literal("spilit").executes(c -> { splitActiveHotbarSlotToTarget(MinecraftClient.getInstance()); return 1; }))
                    .then(ClientCommandManager.literal("additem")
                            .executes(c -> {
                                String added = addMainHandProduct(MinecraftClient.getInstance(), draftCount, draftPrice);
                                if (added != null) sendInfo(c.getSource(), "Added: " + added + " (x" + draftCount + " • $" + draftPrice + ")", Formatting.GREEN);
                                else sendInfo(c.getSource(), "Dastet khalie! Ye mahsool begir dastet.", Formatting.RED);
                                return 1;
                            })
                            .then(ClientCommandManager.argument("count", IntegerArgumentType.integer(1, 640))
                                    .then(ClientCommandManager.argument("price", LongArgumentType.longArg(1L, 1000000000L))
                                            .executes(c -> {
                                                int cnt = IntegerArgumentType.getInteger(c, "count");
                                                long prc = LongArgumentType.getLong(c, "price");
                                                String added = addMainHandProduct(MinecraftClient.getInstance(), cnt, prc);
                                                if (added != null) sendInfo(c.getSource(), "Added: " + added + " (x" + cnt + " • $" + prc + ")", Formatting.GREEN);
                                                else sendInfo(c.getSource(), "Dastet khalie! Ye mahsool begir dastet.", Formatting.RED);
                                                return 1;
                                            }))))
                    .then(ClientCommandManager.literal("on").executes(c -> {
                        masterEnabled = true; if ("OFF".equals(buyerMode)) buyerMode = "RANDOM"; saveSettings();
                        sendInfo(c.getSource(), "Mod Roshan Shod (" + buyerMode + ")", Formatting.GREEN); return 1;
                    }))
                    .then(ClientCommandManager.literal("off").executes(c -> {
                        masterEnabled = false; saveSettings();
                        sendInfo(c.getSource(), "Mod Khamoosh Shod (OFF)", Formatting.RED); return 1;
                    }))
                    .then(ClientCommandManager.literal("custom")
                            .then(ClientCommandManager.literal("set")
                                    .then(ClientCommandManager.argument("name", StringArgumentType.greedyString()).executes(c -> {
                                        customBuyer = StringArgumentType.getString(c, "name").trim();
                                        masterEnabled = true; buyerMode = "CUSTOM"; saveSettings();
                                        sendInfo(c.getSource(), "Custom Buyer: " + customBuyer, Formatting.GREEN); return 1;
                                    }))))
                    .then(ClientCommandManager.literal("block")
                            .then(ClientCommandManager.argument("name", StringArgumentType.word()).executes(c -> {
                                String n = StringArgumentType.getString(c, "name").trim();
                                sendInfo(c.getSource(), addToBlacklist(n) ? "Blocked: " + n : "Already blocked.", Formatting.YELLOW); return 1;
                            })))
                    .then(ClientCommandManager.literal("fake").executes(c -> { enqueueFakeSale(); return 1; }))
                    .then(ClientCommandManager.literal("test").executes(c -> { executeFakeSale(MinecraftClient.getInstance(), false); return 1; })));
        });

        ClientReceiveMessageEvents.MODIFY_GAME.register((message, overlay) -> {
            if (overlay) return message;
            String plain = Formatting.strip(message.getString());
            if (plain != null && plain.startsWith("[Divar] ") && plain.contains(" just bought ")) {
                if (autoScreenshot) queueScreenshot(0L);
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
// === END PART 1B ===
    public static boolean handleRawKeyPress(int action, KeyInput input) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.player == null || client.currentScreen != null) return false;

        boolean isMenu = openMenuKey != null && openMenuKey.matchesKey(input);
        boolean isQuick = masterEnabled && quickFakeEnabled && quickFakeKey != null && quickFakeKey.matchesKey(input);
        boolean isSplit = masterEnabled && split4xEnabled && split4xKey != null && split4xKey.matchesKey(input);

        if (!isMenu && !isQuick && !isSplit) return false;

        if (action == GLFW.GLFW_PRESS) {
            long now = System.currentTimeMillis();
            if (now - lastKeyMs >= 120) {
                lastKeyMs = now;
                if (isMenu) client.setScreen(new DivarConfigScreen(null));
                else if (isQuick) enqueueFakeSale();
                else splitActiveHotbarSlotToTarget(client);
            }
        }
        return true;
    }

    static void disableAllTrades(MerchantScreen ms) {
        try {
            TradeOfferList recipes = ms.getScreenHandler().getRecipes();
            if (recipes == null || recipes.isEmpty()) return;
            for (TradeOffer offer : recipes) {
                if (offer != null && !offer.isDisabled()) {
                    offer.disable();
                }
            }
        } catch (Exception ignored) {}
    }

    public static void onFrameStart() {
        renderingScoreboard = false;
        if (takeScreenshotThisFrame) spoofBalanceActive = true;
    }

    public static void onFrameEnd() {
        if (takeScreenshotThisFrame) {
            takeScreenshotThisFrame = false;
            spoofBalanceActive = false;
            MinecraftClient client = MinecraftClient.getInstance();
            if (client != null && client.getFramebuffer() != null) {
                ScreenshotRecorder.saveScreenshot(client.runDirectory, client.getFramebuffer(), text -> {});
            }
        }
    }

    public static Text transformScoreboardText(Text text) {
        String raw = text.getString();
        String stripped = Formatting.strip(raw);
        if (stripped == null) return text;
        String clean = stripped.trim();
        if (clean.matches("^\\$[0-9,]+$")) {
            try {
                long realVal = Long.parseLong(clean.replace("$", "").replace(",", ""));
                lastKnownRealBalance = realVal;
                if (spoofBalanceActive && fakeBankOffset > 0) {
                    String formatted = String.format(Locale.US, "$%,d", realVal + fakeBankOffset);
                    return Text.literal(formatted).setStyle(Style.EMPTY.withColor(Formatting.GREEN));
                }
            } catch (Exception ignored) {}
        }
        return text;
    }

    static void enqueueFakeSale() {
        pendingFakeSales++;
        if (pendingFakeSales == 1 && fakeSaleCooldownTicks == 0) {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc != null && mc.player != null) {
                pendingFakeSales = 0;
                executeFakeSale(mc, true);
                fakeSaleCooldownTicks = 6;
            }
        }
    }

    static void queueScreenshot(long priceToAdd) {
        screenshotQueue.add(priceToAdd);
        if (screenshotDelayTicks < 0) screenshotDelayTicks = 3;
    }

    static ProductEntry getSelectedProduct() {
        if (products.isEmpty()) ensureDefaultProduct();
        if (selectedProductIndex < 0 || selectedProductIndex >= products.size()) selectedProductIndex = 0;
        return products.get(selectedProductIndex);
    }

    static void syncDraftFromSelected() {
        ProductEntry sel = getSelectedProduct();
        draftCount = sel.count;
        draftPrice = sel.price;
    }

    static void executeFakeSale(MinecraftClient client, boolean allowScreenshot) {
        if (client == null || client.player == null || client.getNetworkHandler() == null) return;
        if (products.isEmpty()) ensureDefaultProduct();
        int idx = (autoRotateProducts && products.size() > 1) ? RANDOM.nextInt(products.size()) : selectedProductIndex;
        if (idx < 0 || idx >= products.size()) idx = 0;
        ProductEntry entry = products.get(idx);

        String target = "RANDOM".equals(buyerMode) ? getStickyRandomOnlinePlayer(null) : customBuyer;
        client.player.sendMessage(buildDivarMessage(client.getNetworkHandler().getRegistryManager(), target, entry), false);
        if (allowScreenshot && autoScreenshot) queueScreenshot(entry.price);
    }

    static MutableText buildDivarMessage(RegistryWrapper.WrapperLookup registryAccess, String targetName, ProductEntry entry) {
        MutableText itemText = null;
        if (entry.jsonText != null && !entry.jsonText.isEmpty()) {
            try {
                JsonElement el = JsonParser.parseString(entry.jsonText);
                Text parsed = TextCodecs.CODEC.parse(registryAccess.getOps(JsonOps.INSTANCE), el).result().orElse(null);
                if (parsed != null) itemText = parsed.copy();
            } catch (Exception ignored) {}
        }
        if (itemText == null) {
            if ("سیگار بهمن".equals(entry.plainName)) {
                itemText = Text.empty()
                        .append(Text.literal("سیگار ").setStyle(Style.EMPTY.withColor(Formatting.YELLOW)))
                        .append(Text.literal("بهمن").setStyle(Style.EMPTY.withColor(0xE87A24)));
            } else {
                itemText = Text.literal(entry.plainName).setStyle(Style.EMPTY.withColor(Formatting.YELLOW));
            }
        }

        String priceStr = String.format(Locale.US, "$%,d.", entry.price);
        return Text.empty()
                .append(Text.literal("[").setStyle(Style.EMPTY.withColor(Formatting.GRAY).withBold(true)))
                .append(Text.literal("Divar").setStyle(Style.EMPTY.withColor(Formatting.WHITE).withBold(true)))
                .append(Text.literal("]").setStyle(Style.EMPTY.withColor(Formatting.GRAY).withBold(true)))
                .append(Text.literal(" " + targetName).setStyle(Style.EMPTY.withColor(0xF7A8D8).withBold(false)))
                .append(Text.literal(" just bought ").setStyle(Style.EMPTY.withColor(0xE2F1FF).withBold(false)))
                .append(Text.literal("x" + entry.count + " ").setStyle(Style.EMPTY.withColor(0x5CE6FF).withBold(false)))
                .append(itemText)
                .append(Text.literal(" for ").setStyle(Style.EMPTY.withColor(0xE2F1FF).withBold(true)))
                .append(Text.literal(priceStr).setStyle(Style.EMPTY.withColor(0x5CE6FF).withBold(true)));
    }

    static String addMainHandProduct(MinecraftClient client, int count, long price) {
        if (client == null || client.player == null || client.getNetworkHandler() == null) return null;
        ItemStack stack = client.player.getMainHandStack();
        if (stack == null || stack.isEmpty()) return null;
        Text itemName = stack.getName();
        String stripped = Formatting.strip(itemName.getString());
        if (stripped == null || stripped.trim().isEmpty()) return null;
        String plain = stripped.trim();

        String json = "";
        try {
            JsonElement el = TextCodecs.CODEC.encodeStart(
                    client.getNetworkHandler().getRegistryManager().getOps(JsonOps.INSTANCE), itemName).result().orElse(null);
            if (el != null) json = el.toString();
        } catch (Exception ignored) {}

        int cleanCount = Math.max(1, count);
        long cleanPrice = Math.max(1L, price);

        for (int i = 0; i < products.size(); i++) {
            if (products.get(i).plainName.equalsIgnoreCase(plain)) {
                products.set(i, new ProductEntry(plain, json, cleanCount, cleanPrice));
                selectedProductIndex = i;
                syncDraftFromSelected();
                saveProducts(); saveSettings();
                return plain;
            }
        }
        products.add(new ProductEntry(plain, json, cleanCount, cleanPrice));
        selectedProductIndex = products.size() - 1;
        syncDraftFromSelected();
        saveProducts(); saveSettings();
        return plain;
    }

    static void deleteSelectedProduct() {
        if (products.isEmpty()) return;
        products.remove(selectedProductIndex);
        if (products.isEmpty()) ensureDefaultProduct();
        if (selectedProductIndex >= products.size()) selectedProductIndex = Math.max(0, products.size() - 1);
        syncDraftFromSelected();
        saveProducts(); saveSettings();
    }

    static int getTargetSplitCount(ItemStack sample) {
        if (sample != null && !sample.isEmpty()) {
            String stripped = Formatting.strip(sample.getName().getString());
            if (stripped != null) {
                String itemName = stripped.trim().toLowerCase(Locale.ROOT);
                for (ProductEntry p : products) {
                    if (itemName.contains(p.plainName.toLowerCase(Locale.ROOT))) {
                        return Math.max(1, Math.min(64, p.count));
                    }
                }
            }
        }
        return Math.max(1, Math.min(64, getSelectedProduct().count));
    }

    static void splitActiveHotbarSlotToTarget(MinecraftClient client) {
        if (client == null || client.player == null || client.interactionManager == null) return;
        if (!masterEnabled || !split4xEnabled) {
            client.player.sendMessage(Text.literal("[DV] ").formatted(Formatting.RED, Formatting.BOLD)
                    .append(Text.literal("Mod ya Split dar panel khamoosh ast!").formatted(Formatting.WHITE)), false);
            return;
        }
        if (client.currentScreen != null || !clickQueue.isEmpty()) return;
        int hotbarIdx = client.player.getInventory().getSelectedSlot();
        if (hotbarIdx < 0 || hotbarIdx > 8) return;
        int targetSlot = 36 + hotbarIdx;
        ItemStack current = client.player.getInventory().getStack(hotbarIdx);

        if (!current.isEmpty()) {
            int desired = getTargetSplitCount(current);
            int goal = Math.min(desired, current.getMaxCount());
            int count = current.getCount();
            if (count == goal) return;
            if (count > goal) {
                int destSlot = findMergeOrEmptySlot(client, current, targetSlot, count - goal);
                if (destSlot == -1) return;
                clickQueue.add(new int[]{targetSlot, 0});
                for (int i = 0; i < goal; i++) clickQueue.add(new int[]{targetSlot, 1});
                clickQueue.add(new int[]{destSlot, 0});
                return;
            }
            int needed = goal - count;
            int srcSlot = findMatchingSourceSlot(client, current, targetSlot, needed);
            if (srcSlot == -1) return;
            clickQueue.add(new int[]{srcSlot, 0});
            for (int i = 0; i < needed; i++) clickQueue.add(new int[]{targetSlot, 1});
            clickQueue.add(new int[]{srcSlot, 0});
            return;
        }

        int srcSlot = findPullSourceSlot(client, targetSlot);
        if (srcSlot == -1) return;
        ItemStack srcStack = client.player.playerScreenHandler.getSlot(srcSlot).getStack();
        int goal = Math.min(getTargetSplitCount(srcStack), srcStack.getMaxCount());
        if (srcStack.getCount() < goal) return;
        clickQueue.add(new int[]{srcSlot, 0});
        if (srcStack.getCount() == goal) {
            clickQueue.add(new int[]{targetSlot, 0});
        } else {
            for (int i = 0; i < goal; i++) clickQueue.add(new int[]{targetSlot, 1});
            clickQueue.add(new int[]{srcSlot, 0});
        }
    }

    static int findMergeOrEmptySlot(MinecraftClient client, ItemStack stack, int excludeSlot, int rem) {
        for (int s = 9; s <= 35; s++) {
            ItemStack st = client.player.playerScreenHandler.getSlot(s).getStack();
            if (!st.isEmpty() && ItemStack.areItemsAndComponentsEqual(st, stack) && st.getCount() + rem <= st.getMaxCount()) return s;
        }
        for (int s = 9; s <= 35; s++) {
            if (client.player.playerScreenHandler.getSlot(s).getStack().isEmpty()) return s;
        }
        for (int s = 36; s <= 44; s++) {
            if (s != excludeSlot && client.player.playerScreenHandler.getSlot(s).getStack().isEmpty()) return s;
        }
        return -1;
    }

    static int findMatchingSourceSlot(MinecraftClient client, ItemStack target, int excludeSlot, int minNeeded) {
        for (int s = 9; s <= 35; s++) {
            ItemStack st = client.player.playerScreenHandler.getSlot(s).getStack();
            if (!st.isEmpty() && ItemStack.areItemsAndComponentsEqual(st, target) && st.getCount() >= minNeeded) return s;
        }
        for (int s = 36; s <= 44; s++) {
            if (s == excludeSlot) continue;
            ItemStack st = client.player.playerScreenHandler.getSlot(s).getStack();
            if (!st.isEmpty() && ItemStack.areItemsAndComponentsEqual(st, target) && st.getCount() >= minNeeded) return s;
        }
        return -1;
    }

    static int findPullSourceSlot(MinecraftClient client, int excludeSlot) {
        String activeName = getSelectedProduct().plainName.toLowerCase(Locale.ROOT);
        for (int s = 9; s <= 35; s++) {
            ItemStack st = client.player.playerScreenHandler.getSlot(s).getStack();
            String n = Formatting.strip(st.getName().getString());
            if (!st.isEmpty() && st.getCount() >= getTargetSplitCount(st) && n != null && n.toLowerCase(Locale.ROOT).contains(activeName)) return s;
        }
        for (int s = 9; s <= 35; s++) {
            ItemStack st = client.player.playerScreenHandler.getSlot(s).getStack();
            if (!st.isEmpty() && st.getCount() >= getTargetSplitCount(st)) return s;
        }
        for (int s = 36; s <= 44; s++) {
            if (s == excludeSlot) continue;
            ItemStack st = client.player.playerScreenHandler.getSlot(s).getStack();
            if (!st.isEmpty() && st.getCount() >= getTargetSplitCount(st)) return s;
        }
        return -1;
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
            String n = e.getProfile().name();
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
        int lo = Math.max(1, minRepeat);
        int hi = Math.max(lo, maxRepeat);
        remainingRandomUses = (lo + RANDOM.nextInt(hi - lo + 1)) - 1;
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
        saveBlacklist(); return true;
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
        return switch (timerPreset) { case 1 -> "2-5m"; case 2 -> "3-7m"; case 3 -> "5-10m"; default -> "OFF"; };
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

    static void ensureDefaultProduct() {
        products.add(new ProductEntry("سیگار بهمن", "", 4, 12L));
    }

    static void loadProducts() {
        products.clear();
        try {
            if (Files.exists(PRODUCTS_FILE)) {
                for (String line : Files.readAllLines(PRODUCTS_FILE, StandardCharsets.UTF_8)) {
                    String[] parts = line.split("\\|\\|\\|", 4);
                    if (parts.length == 4) {
                        products.add(new ProductEntry(parts[0], parts[3], Integer.parseInt(parts[1]), Long.parseLong(parts[2])));
                    } else if (parts.length == 2) {
                        products.add(new ProductEntry(parts[0], parts[1], 4, 12L));
                    }
                }
            }
        } catch (Exception ignored) {}
        if (products.isEmpty()) { ensureDefaultProduct(); saveProducts(); }
        if (selectedProductIndex >= products.size()) selectedProductIndex = 0;
    }

    static void saveProducts() {
        try {
            List<String> lines = new ArrayList<>();
            for (ProductEntry p : products) lines.add(p.plainName + "|||" + p.count + "|||" + p.price + "|||" + p.jsonText);
            Files.write(PRODUCTS_FILE, lines, StandardCharsets.UTF_8);
        } catch (Exception ignored) {}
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
                split4xEnabled = Boolean.parseBoolean(p.getProperty("split4xEnabled", "true"));
                autoScreenshot = Boolean.parseBoolean(p.getProperty("autoScreenshot", "true"));
                autoRotateProducts = Boolean.parseBoolean(p.getProperty("autoRotateProducts", "false"));
                npcEnabled = Boolean.parseBoolean(p.getProperty("npcEnabled", "true"));
                timerPreset = Integer.parseInt(p.getProperty("timerPreset", "0"));
                minRepeat = Integer.parseInt(p.getProperty("minRepeat", "6"));
                maxRepeat = Integer.parseInt(p.getProperty("maxRepeat", "22"));
                selectedProductIndex = Integer.parseInt(p.getProperty("selectedProductIndex", "0"));
                fakeBankOffset = Long.parseLong(p.getProperty("fakeBankOffset", "0"));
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
            p.setProperty("split4xEnabled", Boolean.toString(split4xEnabled));
            p.setProperty("autoScreenshot", Boolean.toString(autoScreenshot));
            p.setProperty("autoRotateProducts", Boolean.toString(autoRotateProducts));
            p.setProperty("npcEnabled", Boolean.toString(npcEnabled));
            p.setProperty("timerPreset", Integer.toString(timerPreset));
            p.setProperty("minRepeat", Integer.toString(minRepeat));
            p.setProperty("maxRepeat", Integer.toString(maxRepeat));
            p.setProperty("selectedProductIndex", Integer.toString(selectedProductIndex));
            p.setProperty("fakeBankOffset", Long.toString(fakeBankOffset));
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
// === END PART 1C (FINAL) ===
