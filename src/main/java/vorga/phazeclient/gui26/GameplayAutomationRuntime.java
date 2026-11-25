package vorga.phazeclient.gui26;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import org.lwjgl.glfw.GLFW;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;

import vorga.phazeclient.gui26.remote.ServerPolicy;

/** Tick/state-machine ports of the server-sensitive 1.21.4 utility modules. */
public final class GameplayAutomationRuntime {
    private static final Map<String, Boolean> KEY_STATE = new HashMap<>();
    private static long lastNear;
    private static long lastFeed;
    private static boolean respawnRequested;
    private static boolean respawnCommandPending;
    private static int eatingSlot = -1;
    private static int eatingPrevious = -1;
    private static int eatingSource = -1;
    private static Item eatingItem;
    private static int eatingCount;
    private static int eatingHunger;
    private static boolean eatingStartedUsing;
    private static long eatingStartedAt;
    private static long eatingNextUse;
    private static long eatingNextBite;
    private static final int POTION_REFRESH_TICKS = 200;
    private static final long POTION_TIMEOUT_MS = 4_000L;
    private static final long POTION_RETRY_MS = 250L;
    private static final long POTION_USE_RETRY_MS = 150L;
    private static PotionDrinkState potionState = PotionDrinkState.IDLE;
    private static Holder<MobEffect> activePotionEffect;
    private static int potionOriginalSlot = -1;
    private static int potionActiveHotbar = -1;
    private static int potionSourceScreenSlot = -1;
    private static boolean potionStartedUsing;
    private static long potionStateStarted;
    private static long potionNextAttempt;
    private static long potionNextUseAttempt;
    private static long sneakUntil;
    private static int reissueState;
    private static long reissueStateSince;
    private static long reissueLastCycle;
    private static int swapStage;
    private static int swapKind;
    private static int swapSource = -1;
    private static long swapAt;
    private static boolean swapReturnItem;
    private static Component swapItemName = Component.empty();
    private static long lastElytraSwap;

    private enum PotionDrinkState { IDLE, PREPARING, DRINKING }
    private record PotionSlot(int screenSlot, int hotbarSlot, boolean inHotbar) { }

    private GameplayAutomationRuntime() { }

    public static void tick(Minecraft minecraft) {
        if (minecraft.player == null || minecraft.level == null) {
            releaseControlledKeys(minecraft);
            resetTransient();
            return;
        }
        hotkeys(minecraft);
        autoNear(minecraft);
        autoRespawn(minecraft);
        autoEat(minecraft);
        autoPotion(minecraft);
        autoReissue(minecraft);
        tickSwap(minecraft);
        tickShiftTap(minecraft);
    }

    private static void hotkeys(Minecraft minecraft) {
        if (minecraft.gui.screen() instanceof CreativeModeInventoryScreen) {
            if (pressed(minecraft, "elytrautility", "Keybind", "elytra")) beginElytraSwap(minecraft);
            return;
        }
        if (minecraft.gui.screen() != null) {
            KEY_STATE.clear();
            return;
        }
        if (pressed(minecraft, "auc_helper", "Bind", "auc")) {
            ItemStack held = minecraft.player.getMainHandItem();
            if (held.isEmpty()) {
                minecraft.player.sendOverlayMessage(Component.literal("§c[Auc Helper] hand is empty"));
            } else if (minecraft.getConnection() != null) {
                String query = cleanName(held);
                if (!query.isBlank()) minecraft.getConnection().sendCommand("ah search " + query);
            }
        }
        for (int i = 1; i <= 8; i++) {
            if (!pressed(minecraft, "binds", "Bind " + i + " Key", "bind" + i)) continue;
            String message = PhazeRuntime.text("binds", "Bind " + i + " Message").trim();
            if (message.isEmpty() || minecraft.getConnection() == null) continue;
            if (message.startsWith("/")) minecraft.getConnection().sendCommand(message.substring(1));
            else minecraft.getConnection().sendChat(message);
        }
        if (pressed(minecraft, "autoswap", "Keybind", "autoswap")) beginAutoSwap(minecraft);
        if (pressed(minecraft, "elytrautility", "Keybind", "elytra")) beginElytraSwap(minecraft);

        fastSelect(minecraft, "Chorus Key", s -> s.is(Items.CHORUS_FRUIT));
        fastSelect(minecraft, "Enderpearl Key", s -> s.is(Items.ENDER_PEARL));
        fastSelect(minecraft, "Healing Potion Key", GameplayAutomationRuntime::isHealingPotion);
        // These are the exact 1.21.4 visibility predicates. Hidden binds must
        // not remain live merely because an older config still contains a key.
        if (!ServerPolicy.isServerSegment("fillcube")) {
            fastNamed(minecraft, "Trapka Key", Items.NETHERITE_SCRAP, "трапка");
            fastNamed(minecraft, "Disorientation Key", Items.ENDER_EYE, "дезориентация");
            fastNamed(minecraft, "Plate Key", Items.DRIED_KELP, "пласт");
            fastNamed(minecraft, "Revealing Dust Key", Items.SUGAR, "явная пыль");
        }
        if (!ServerPolicy.isServerSegment("funtime")) {
            fastNamed(minecraft, "Ball Lightning Key", Items.NETHER_STAR, "шаровая молния");
            fastNamed(minecraft, "Slime Lump Key", Items.SLIME_BALL, "ком слизи");
            fastNamed(minecraft, "Turtle Grip Key", Items.TURTLE_SCUTE, "черепаший захват");
            fastNamed(minecraft, "Spider Fate Key", Items.COBWEB, "паучья судьба");
            fastNamed(minecraft, "Stun Key", Items.ENDER_EYE, "стан");
            fastNamed(minecraft, "Magnetic Sphere Key", Items.FIREWORK_STAR, "магнитный шар");
            fastNamed(minecraft, "Explosive Trapka Key", Items.PRISMARINE_SHARD, "взрывная трапка");
            fastNamed(minecraft, "Explosive Thing Key", Items.FIRE_CHARGE, "взрывная штучка");
            fastNamed(minecraft, "Star Stun Key", Items.NETHER_STAR, "стан звезды");
            fastSelect(minecraft, "Snow Lump Key", s -> s.is(Items.SNOWBALL));
        }
    }

    private static boolean pressed(Minecraft minecraft, String module, String setting, String stateKey) {
        if (!PhazeRuntime.enabled(module)) return false;
        int key = (int)Math.round(PhazeRuntime.number(module, setting));
        boolean down = BindKeyUtil.down(minecraft, key);
        boolean old = KEY_STATE.put(stateKey, down) == Boolean.TRUE;
        return down && !old;
    }

    private static void fastNamed(Minecraft minecraft, String setting, Item item, String needle) {
        fastSelect(minecraft, setting, stack -> stack.is(item)
                && cleanName(stack).toLowerCase(Locale.ROOT).contains(needle));
    }

    private static void fastSelect(Minecraft minecraft, String setting, Predicate<ItemStack> predicate) {
        if (!pressed(minecraft, "fast_swap", setting, "fast:" + setting)) return;
        for (int i = 0; i < 9; i++) {
            if (predicate.test(minecraft.player.getInventory().getItem(i))) {
                minecraft.player.getInventory().setSelectedSlot(i);
                return;
            }
        }
    }

    private static void autoNear(Minecraft minecraft) {
        if (!PhazeRuntime.enabled("autonear") || minecraft.getConnection() == null) return;
        long now = System.currentTimeMillis();
        long delay = Math.max(10L, Math.round(PhazeRuntime.number("autonear", "Delay"))) * 1000L;
        if (now - lastNear >= delay) {
            minecraft.getConnection().sendCommand("near max");
            lastNear = now;
        }
    }

    private static void autoRespawn(Minecraft minecraft) {
        if (!PhazeRuntime.enabled("auto_respawn")) {
            respawnRequested = respawnCommandPending = false;
            return;
        }
        if (minecraft.gui.screen() instanceof DeathScreen) {
            if (!respawnRequested) {
                minecraft.player.respawn();
                minecraft.gui.setScreen(null);
                respawnRequested = true;
                respawnCommandPending = PhazeRuntime.bool("auto_respawn", "Command Toggle")
                        && !PhazeRuntime.text("auto_respawn", "Command Text").isBlank();
            }
            return;
        }
        if (!minecraft.player.isDeadOrDying()) {
            respawnRequested = false;
            if (respawnCommandPending && minecraft.getConnection() != null) {
                String command = PhazeRuntime.text("auto_respawn", "Command Text").trim();
                minecraft.getConnection().sendCommand(command.startsWith("/") ? command.substring(1) : command);
                respawnCommandPending = false;
            }
        }
    }

    private static void autoEat(Minecraft minecraft) {
        if (!PhazeRuntime.enabled("auto_eat") || minecraft.gameMode == null) {
            finishEat(minecraft);
            return;
        }
        if (PhazeRuntime.bool("auto_eat", "Use /feed Command")) {
            finishEat(minecraft);
            int threshold = (int)Math.round(PhazeRuntime.number("auto_eat", "Hunger Threshold"));
            if (minecraft.gui.screen() == null && minecraft.player.getFoodData().getFoodLevel() <= threshold
                    && minecraft.getConnection() != null && System.currentTimeMillis() - lastFeed > 2_000L) {
                minecraft.getConnection().sendCommand("feed");
                lastFeed = System.currentTimeMillis();
            }
            return;
        }
        if (eatingSlot >= 0) {
            tickEating(minecraft);
            return;
        }
        if (minecraft.gui.screen() != null || minecraft.player.isUsingItem()
                || potionState != PotionDrinkState.IDLE || swapStage != 0
                || System.currentTimeMillis() < eatingNextBite) return;
        int threshold = (int)Math.round(PhazeRuntime.number("auto_eat", "Hunger Threshold"));
        if (minecraft.player.getFoodData().getFoodLevel() > threshold) return;
        Inventory inventory = minecraft.player.getInventory();
        int selected = inventory.getSelectedSlot();
        Predicate<ItemStack> food = stack -> !stack.isEmpty() && stack.get(DataComponents.FOOD) != null;
        int found = food.test(inventory.getItem(selected)) ? selected : findInventory(minecraft, food);
        if (found < 0) return;
        eatingSlot = eatingPrevious = selected;
        eatingSource = found == selected ? -1 : found < 9 ? found + 36 : found;
        if (eatingSource >= 0) {
            minecraft.gameMode.handleContainerInput(minecraft.player.inventoryMenu.containerId, eatingSource,
                    eatingSlot, ContainerInput.SWAP, minecraft.player);
        }
        ItemStack held = inventory.getItem(selected);
        if (!food.test(held)) { finishEat(minecraft); return; }
        eatingItem = held.getItem();
        eatingCount = held.getCount();
        eatingHunger = minecraft.player.getFoodData().getFoodLevel();
        eatingStartedUsing = false;
        eatingStartedAt = System.currentTimeMillis();
        eatingNextUse = eatingStartedAt + 50L;
    }

    private static void tickEating(Minecraft minecraft) {
        long now = System.currentTimeMillis();
        if (minecraft.player.getInventory().getSelectedSlot() != eatingSlot) {
            finishEat(minecraft);
            return;
        }
        ItemStack held = minecraft.player.getInventory().getItem(eatingSlot);
        if (minecraft.player.getFoodData().getFoodLevel() > eatingHunger || held.isEmpty()
                || held.getItem() != eatingItem || held.getCount() < eatingCount
                || held.get(DataComponents.FOOD) == null || now - eatingStartedAt >= 10_000L) {
            finishEat(minecraft);
            return;
        }
        minecraft.options.keyUse.setDown(true);
        if (minecraft.player.isUsingItem()) {
            eatingStartedUsing = true;
        } else if (eatingStartedUsing) {
            eatingStartedUsing = false;
            eatingNextUse = now + 250L;
        } else if (now >= eatingNextUse) {
            minecraft.gameMode.useItem(minecraft.player, InteractionHand.MAIN_HAND);
            eatingStartedUsing = minecraft.player.isUsingItem();
            eatingNextUse = now + 250L;
        }
    }

    public static boolean isAutoEating() {
        return PhazeRuntime.enabled("auto_eat") && eatingSlot >= 0;
    }

    private static void finishEat(Minecraft minecraft) {
        if (eatingSlot < 0) return;
        int activeSlot = eatingSlot;
        eatingSlot = -1;
        minecraft.options.keyUse.setDown(false);
        if (minecraft.player != null && minecraft.gameMode != null) {
            if (minecraft.player.isUsingItem()) minecraft.gameMode.releaseUsingItem(minecraft.player);
            if (eatingSource >= 0) minecraft.gameMode.handleContainerInput(
                    minecraft.player.inventoryMenu.containerId, eatingSource, activeSlot, ContainerInput.SWAP, minecraft.player);
        }
        eatingSlot = eatingPrevious = -1;
        eatingSource = -1;
        eatingItem = null;
        eatingStartedUsing = false;
        eatingStartedAt = eatingNextUse = 0L;
        eatingNextBite = System.currentTimeMillis() + 500L;
    }

    private static void autoPotion(Minecraft minecraft) {
        if (!PhazeRuntime.enabled("autopotion") || minecraft.gui.screen() != null
                || minecraft.player == null || minecraft.level == null || minecraft.gameMode == null) {
            cleanupPotion(minecraft, false);
            return;
        }

        if (potionState != PotionDrinkState.IDLE) {
            tickActivePotion(minecraft);
            return;
        }

        long now = System.currentTimeMillis();
        if (now < potionNextAttempt || minecraft.player.isUsingItem() || eatingSlot >= 0 || swapStage != 0) return;

        Holder<MobEffect> needed = null;
        if (PhazeRuntime.bool("autopotion", "Invisibility") && needsEffect(minecraft, MobEffects.INVISIBILITY))
            needed = MobEffects.INVISIBILITY;
        else if (PhazeRuntime.bool("autopotion", "Speed") && needsEffect(minecraft, MobEffects.SPEED))
            needed = MobEffects.SPEED;
        if (needed == null) return;

        PotionSlot slot = findPotionSlot(minecraft, needed);
        if (slot == null) return;
        startPotion(minecraft, needed, slot, now);
    }

    private static void tickActivePotion(Minecraft minecraft) {
        lockPotionSlot(minecraft);
        long now = System.currentTimeMillis();
        if (now - potionStateStarted > POTION_TIMEOUT_MS) {
            cleanupPotion(minecraft, false);
            return;
        }
        if (potionState == PotionDrinkState.PREPARING) {
            if (!potionHas(minecraft.player.getMainHandItem(), activePotionEffect)) {
                cleanupPotion(minecraft, false);
                return;
            }
            minecraft.gameMode.useItem(minecraft.player, InteractionHand.MAIN_HAND);
            minecraft.options.keyUse.setDown(true);
            potionState = PotionDrinkState.DRINKING;
            potionNextUseAttempt = now + POTION_USE_RETRY_MS;
            return;
        }
        minecraft.options.keyUse.setDown(true);
        if (minecraft.player.isUsingItem()) {
            potionStartedUsing = true;
            return;
        }
        if (potionStartedUsing) {
            cleanupPotion(minecraft, true);
        } else if (now >= potionNextUseAttempt) {
            minecraft.gameMode.useItem(minecraft.player, InteractionHand.MAIN_HAND);
            potionNextUseAttempt = now + POTION_USE_RETRY_MS;
        }
    }

    private static void startPotion(Minecraft minecraft, Holder<MobEffect> effect,
                                    PotionSlot slot, long now) {
        potionOriginalSlot = minecraft.player.getInventory().getSelectedSlot();
        potionActiveHotbar = slot.inHotbar() ? slot.hotbarSlot() : potionOriginalSlot;
        potionSourceScreenSlot = slot.inHotbar() ? -1 : slot.screenSlot();
        activePotionEffect = effect;
        potionStartedUsing = false;
        potionStateStarted = now;
        potionNextUseAttempt = 0L;
        if (!slot.inHotbar()) {
            minecraft.gameMode.handleContainerInput(
                    minecraft.player.inventoryMenu.containerId, slot.screenSlot(),
                    potionActiveHotbar, ContainerInput.SWAP, minecraft.player);
        }
        selectHotbar(minecraft, potionActiveHotbar);
        potionState = PotionDrinkState.PREPARING;
    }

    private static boolean needsEffect(Minecraft minecraft, Holder<MobEffect> effect) {
        var active = minecraft.player.getEffect(effect);
        return active == null || (!active.isInfiniteDuration() && active.getDuration() <= POTION_REFRESH_TICKS);
    }

    private static PotionSlot findPotionSlot(Minecraft minecraft, Holder<MobEffect> effect) {
        for (int slot = 36; slot <= 44; slot++) {
            if (potionHas(minecraft.player.inventoryMenu.getSlot(slot).getItem(), effect))
                return new PotionSlot(slot, slot - 36, true);
        }
        for (int slot = 9; slot <= 35; slot++) {
            if (potionHas(minecraft.player.inventoryMenu.getSlot(slot).getItem(), effect))
                return new PotionSlot(slot, -1, false);
        }
        return null;
    }

    private static void lockPotionSlot(Minecraft minecraft) {
        if (potionActiveHotbar >= 0
                && minecraft.player.getInventory().getSelectedSlot() != potionActiveHotbar)
            selectHotbar(minecraft, potionActiveHotbar);
    }

    private static void selectHotbar(Minecraft minecraft, int slot) {
        if (minecraft.player == null || slot < 0 || slot > 8) return;
        minecraft.player.getInventory().setSelectedSlot(slot);
        if (minecraft.getConnection() != null)
            minecraft.getConnection().send(new ServerboundSetCarriedItemPacket(slot));
    }

    private static void cleanupPotion(Minecraft minecraft, boolean completed) {
        if (potionState == PotionDrinkState.IDLE && potionActiveHotbar < 0) return;
        minecraft.options.keyUse.setDown(false);
        if (minecraft.player != null && minecraft.gameMode != null) {
            if (potionSourceScreenSlot >= 0 && potionActiveHotbar >= 0
                    && potionSourceScreenSlot < minecraft.player.inventoryMenu.slots.size()) {
                minecraft.gameMode.handleContainerInput(
                        minecraft.player.inventoryMenu.containerId, potionSourceScreenSlot,
                        potionActiveHotbar, ContainerInput.SWAP, minecraft.player);
            }
            if (potionOriginalSlot >= 0) selectHotbar(minecraft, potionOriginalSlot);
        }
        potionState = PotionDrinkState.IDLE;
        activePotionEffect = null;
        potionOriginalSlot = potionActiveHotbar = potionSourceScreenSlot = -1;
        potionStartedUsing = false;
        potionStateStarted = potionNextUseAttempt = 0L;
        potionNextAttempt = System.currentTimeMillis()
                + (completed ? POTION_RETRY_MS : POTION_RETRY_MS * 2L);
    }

    private static void autoReissue(Minecraft minecraft) {
        if (!PhazeRuntime.enabled("autoreissue") || minecraft.getConnection() == null) {
            reissueState = 0;
            reissueStateSince = reissueLastCycle = 0L;
            return;
        }
        long now = System.currentTimeMillis();
        long interval = Math.max(1L, Math.round(
                PhazeRuntime.number("autoreissue", "Interval"))) * 1000L;
        long timeout = Math.max(15_000L, interval + 10_000L);
        if (reissueState != 0 && now - reissueStateSince >= timeout) {
            closeScreens(minecraft);
            reissueState = 0;
            reissueStateSince = 0L;
            reissueLastCycle = now;
            return;
        }

        switch (reissueState) {
            case 0 -> {
                if (now - reissueLastCycle >= interval) {
                    closeScreens(minecraft);
                    reissueState = 1;
                    reissueStateSince = now;
                }
            }
            case 1 -> {
                closeScreens(minecraft);
                if (minecraft.gui.screen() == null && now - reissueStateSince >= 150L) {
                    minecraft.getConnection().sendCommand("ah");
                    reissueState = 2;
                    reissueStateSince = now;
                }
            }
            case 2 -> {
                if (now - reissueStateSince >= interval && clickAuctionSlot(minecraft, 6, 2, 47)) {
                    reissueState = 3;
                    reissueStateSince = now;
                }
            }
            case 3 -> {
                if (now - reissueStateSince >= 1_000L && clickAuctionSlot(minecraft, 6, 8, 53)) {
                    reissueState = 4;
                    reissueStateSince = now;
                }
            }
            case 4 -> {
                if (now - reissueStateSince >= 1_000L && clickAuctionSlot(minecraft, 6, 2, 47)) {
                    closeScreens(minecraft);
                    reissueLastCycle = now;
                    reissueState = 0;
                    reissueStateSince = 0L;
                }
            }
            default -> reissueState = 0;
        }
    }

    private static void closeScreens(Minecraft minecraft) {
        if (minecraft.player == null) return;
        if (minecraft.gui.screen() instanceof AbstractContainerScreen<?>)
            minecraft.player.closeContainer();
        if (minecraft.gui.screen() != null) minecraft.gui.setScreen(null);
    }

    private static boolean clickAuctionSlot(Minecraft minecraft, int row, int column, int fallback) {
        if (!(minecraft.gui.screen() instanceof AbstractContainerScreen<?> screen)) return false;
        AbstractContainerMenu menu = screen.getMenu();
        int containerSlots = menu instanceof ChestMenu chest
                ? chest.getRowCount() * 9 : Math.min(menu.slots.size(), 54);
        int resolved = containerSlots >= row * 9 && column >= 1 && column <= 9
                ? (row - 1) * 9 + column - 1 : fallback;
        if (resolved < 0 || resolved >= menu.slots.size()) return false;
        minecraft.gameMode.handleContainerInput(menu.containerId, resolved, 0,
                ContainerInput.PICKUP, minecraft.player);
        return true;
    }

    private static void beginAutoSwap(Minecraft minecraft) {
        if (swapStage != 0 || eatingSlot >= 0 || potionState != PotionDrinkState.IDLE) return;
        String rule = PhazeRuntime.text("autoswap", "Swap Type");
        String offhandName = cleanName(minecraft.player.getOffhandItem());
        Predicate<ItemStack> target = autoSwapTarget(rule, offhandName);
        if (target == null) return;
        int inventoryIndex = findInventory(minecraft, target);
        if (inventoryIndex < 0) return;
        swapSource = inventoryIndex < 9 ? inventoryIndex + 36 : inventoryIndex;
        swapItemName = minecraft.player.getInventory().getItem(inventoryIndex).getHoverName().copy();
        swapReturnItem = !minecraft.player.getOffhandItem().isEmpty();
        swapKind = 1;
        swapStage = 1;
        swapAt = System.currentTimeMillis() + 50L;
        minecraft.gui.setScreen(new InventoryScreen(minecraft.player));
    }

    private static Predicate<ItemStack> autoSwapTarget(String rule, String currentItem) {
        String current = currentItem == null ? "" : currentItem.toLowerCase(Locale.ROOT);
        Predicate<ItemStack> sphere = named("сфера");
        Predicate<ItemStack> talisman = named("талисман");
        Predicate<ItemStack> totem = stack -> stack.is(Items.TOTEM_OF_UNDYING);
        if (current.isBlank()) {
            if (rule.equals("Talisman -> Talisman")) return firstAvailable(talisman, totem, sphere);
            return firstAvailable(totem, talisman, sphere);
        }
        if (current.contains("тотем") || current.equalsIgnoreCase("Totem of Undying")) {
            if (rule.equals("Sphere -> Totem") || rule.equals("Sphere -> Talisman")) return sphere;
            if (rule.equals("Talisman -> Totem")) return talisman;
            return null;
        }
        if (current.contains("талисман")) {
            if (rule.equals("Talisman -> Talisman")) return talisman;
            if (rule.equals("Talisman -> Totem")) return totem;
            if (rule.equals("Sphere -> Talisman")) return sphere;
            return null;
        }
        if (current.contains("сфера")) {
            if (rule.equals("Sphere -> Sphere")) return sphere;
            if (rule.equals("Sphere -> Totem")) return firstAvailable(totem, talisman);
            if (rule.equals("Sphere -> Talisman")) return firstAvailable(talisman, totem);
        }
        return null;
    }

    @SafeVarargs
    private static Predicate<ItemStack> firstAvailable(Predicate<ItemStack>... choices) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) return choices[0];
        for (Predicate<ItemStack> choice : choices)
            if (findInventory(minecraft, choice) >= 0) return choice;
        return choices[0];
    }

    private static void beginElytraSwap(Minecraft minecraft) {
        long now = System.currentTimeMillis();
        if (swapStage != 0 || eatingSlot >= 0 || potionState != PotionDrinkState.IDLE
                || now - lastElytraSwap < 200L) return;
        boolean wearingElytra = minecraft.player.getItemBySlot(EquipmentSlot.CHEST).is(Items.ELYTRA);
        int index = findInventory(minecraft, wearingElytra
                ? stack -> !stack.is(Items.ELYTRA) && stack.get(DataComponents.EQUIPPABLE) != null
                    && stack.get(DataComponents.EQUIPPABLE).slot() == EquipmentSlot.CHEST
                : stack -> stack.is(Items.ELYTRA));
        if (index < 0) return;
        swapSource = index < 9 ? index + 36 : index;
        swapKind = 2;
        swapStage = 1;
        swapAt = now + 120L;
        lastElytraSwap = now;
        minecraft.gui.setScreen(new InventoryScreen(minecraft.player));
    }

    private static void tickSwap(Minecraft minecraft) {
        if (swapStage == 0 || System.currentTimeMillis() < swapAt) return;
        long now = System.currentTimeMillis();
        if (swapKind == 2) {
            if (swapStage == 1) {
                int id = minecraft.player.inventoryMenu.containerId;
                click(minecraft, id, swapSource);
                click(minecraft, id, 6);
                click(minecraft, id, swapSource);
                swapStage = 2;
                swapAt = now + 180L;
            } else finishSwap(minecraft, false);
            return;
        }
        if (swapKind != 1) {
            finishSwap(minecraft, false);
            return;
        }
        if (swapStage == 1) click(minecraft, minecraft.player.inventoryMenu.containerId, swapSource);
        else if (swapStage == 2) click(minecraft, minecraft.player.inventoryMenu.containerId, 45);
        else if (swapStage == 3 && swapReturnItem)
            click(minecraft, minecraft.player.inventoryMenu.containerId, swapSource);
        else {
            finishSwap(minecraft, true);
            return;
        }
        swapStage++;
        if (!swapReturnItem && swapStage == 3) swapStage = 4;
        swapAt = now + 50L;
    }

    private static void click(Minecraft minecraft, int containerId, int slot) {
        minecraft.gameMode.handleContainerInput(containerId, slot, 0, ContainerInput.PICKUP, minecraft.player);
    }

    private static void finishSwap(Minecraft minecraft, boolean notify) {
        if (notify && !swapItemName.getString().isBlank())
            minecraft.player.sendOverlayMessage(Component.literal("Swap to ").append(swapItemName));
        minecraft.player.closeContainer();
        minecraft.gui.setScreen(null);
        swapStage = swapKind = 0;
        swapSource = -1;
        swapReturnItem = false;
        swapItemName = Component.empty();
    }

    public static void triggerShiftTap() {
        if (PhazeRuntime.enabled("shifttap"))
            sneakUntil = System.currentTimeMillis() + Math.max(10L,
                    Math.round(PhazeRuntime.number("shifttap", "Sneak Duration")));
    }

    private static void tickShiftTap(Minecraft minecraft) {
        boolean active = PhazeRuntime.enabled("shifttap") && System.currentTimeMillis() < sneakUntil;
        if (active) minecraft.options.keyShift.setDown(true);
        else if (sneakUntil != 0L) {
            minecraft.options.keyShift.setDown(false);
            sneakUntil = 0L;
        }
    }

    private static int findHotbar(Minecraft minecraft, Predicate<ItemStack> predicate) {
        for (int i = 0; i < 9; i++) if (predicate.test(minecraft.player.getInventory().getItem(i))) return i;
        return -1;
    }

    private static int findInventory(Minecraft minecraft, Predicate<ItemStack> predicate) {
        Inventory inventory = minecraft.player.getInventory();
        for (int i = 0; i < 36; i++) if (predicate.test(inventory.getItem(i))) return i;
        return -1;
    }

    private static Predicate<ItemStack> named(String needle) {
        return stack -> cleanName(stack).toLowerCase(Locale.ROOT).contains(needle);
    }

    private static String cleanName(ItemStack stack) {
        return stack == null || stack.isEmpty() ? "" : stack.getHoverName().getString().replaceAll("§.", "").trim();
    }

    private static boolean isHealingPotion(ItemStack stack) {
        if (!stack.is(Items.POTION) && !stack.is(Items.SPLASH_POTION)
                && !stack.is(Items.LINGERING_POTION)) return false;
        PotionContents contents = stack.get(DataComponents.POTION_CONTENTS);
        if (contents == null) return false;
        for (var instance : contents.getAllEffects())
            if (instance.getEffect().equals(MobEffects.INSTANT_HEALTH)) return true;
        return false;
    }

    private static boolean potionHas(ItemStack stack, Holder<MobEffect> effect) {
        if (!stack.is(Items.POTION)) return false;
        PotionContents contents = stack.get(DataComponents.POTION_CONTENTS);
        if (contents == null) return false;
        for (var instance : contents.getAllEffects()) if (instance.getEffect().equals(effect)) return true;
        return false;
    }

    private static void releaseControlledKeys(Minecraft minecraft) {
        if (minecraft.options != null) {
            if (potionState != PotionDrinkState.IDLE || eatingSlot >= 0) minecraft.options.keyUse.setDown(false);
            if (sneakUntil != 0L) minecraft.options.keyShift.setDown(false);
        }
    }

    private static void resetTransient() {
        KEY_STATE.clear();
        eatingSlot = eatingPrevious = -1;
        eatingSource = -1;
        eatingItem = null;
        eatingStartedUsing = false;
        eatingStartedAt = eatingNextUse = eatingNextBite = 0L;
        potionState = PotionDrinkState.IDLE;
        activePotionEffect = null;
        potionOriginalSlot = potionActiveHotbar = potionSourceScreenSlot = -1;
        potionStartedUsing = false;
        potionStateStarted = potionNextUseAttempt = 0L;
        respawnRequested = respawnCommandPending = false;
        reissueState = swapStage = swapKind = 0;
        reissueStateSince = reissueLastCycle = 0L;
        swapSource = -1;
        swapReturnItem = false;
        swapItemName = Component.empty();
        sneakUntil = 0L;
    }
}
