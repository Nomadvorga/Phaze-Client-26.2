package vorga.phazeclient.gui26;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.KeyMapping;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.InteractionHand;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.world.phys.HitResult;
import vorga.phazeclient.base.util.Lang;

import java.util.EnumMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Tick-driven ports for small 1.21.4 utility modules. */
public final class UtilityModuleRuntime {
    private static final EquipmentSlot[] ARMOR = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };
    private static final Map<EquipmentSlot, Boolean> ARMOR_BELOW = new EnumMap<>(EquipmentSlot.class);
    private static final Map<EquipmentSlot, Integer> ARMOR_LAST_REMAINING = new EnumMap<>(EquipmentSlot.class);
    private static final Map<EquipmentSlot, String> ARMOR_LAST_NAME = new EnumMap<>(EquipmentSlot.class);
    private static final List<EquipmentSlot> ARMOR_REPEAT_SLOTS = new ArrayList<>(4);
    private static final long ARMOR_ALERT_COOLDOWN_MS = 4_000L;
    private static long armorLastAlert;
    private static long armorNextRepeat;
    private static int armorRepeatsLeft;
    private static final Map<String, Integer> TOTEM_LOSSES = new ConcurrentHashMap<>();
    private static final Map<String, Long> TOTEM_LAST_USE = new ConcurrentHashMap<>();
    private static int clickTicks;
    private static boolean breakingBlock;
    private static ItemStack warnedPickaxe;
    private static int warnedPickaxeSlot = -1;
    private static Object currentWorld;
    private static volatile long trapEndsAt;
    private static volatile Component trapItemName = Component.literal("Trap");

    private UtilityModuleRuntime() { }

    public static void tick(Minecraft minecraft) {
        if (currentWorld != minecraft.level) {
            currentWorld = minecraft.level;
            TOTEM_LOSSES.clear();
            TOTEM_LAST_USE.clear();
            trapEndsAt = 0L;
            warnedPickaxe = null;
            resetArmorNotifier();
            releaseClick(minecraft);
        }
        if (minecraft.player == null) {
            resetArmorNotifier();
            warnedPickaxe = null;
            releaseClick(minecraft);
            return;
        }
        armorNotifier(minecraft);
        mouseClicker(minecraft);
        if (!PhazeRuntime.enabled("pickaxe_notifier")) warnedPickaxe = null;
        pruneTotems();
        if (!PhazeRuntime.enabled("trap_timer")) {
            trapEndsAt = 0L;
            trapItemName = Component.literal("Trap");
        }
    }

    private static void armorNotifier(Minecraft minecraft) {
        if (!PhazeRuntime.enabled("armor_notifier")) {
            resetArmorNotifier();
            return;
        }
        long now = System.currentTimeMillis();
        double threshold = Math.max(1.0, Math.min(50.0,
                PhazeRuntime.number("armor_notifier", "Threshold (%)"))) / 100.0;
        List<EquipmentSlot> crossed = null;
        List<EquipmentSlot> broken = null;
        for (EquipmentSlot slot : ARMOR) {
            ItemStack stack = minecraft.player.getItemBySlot(slot);
            boolean previous = ARMOR_BELOW.getOrDefault(slot, false);
            int oldRemaining = ARMOR_LAST_REMAINING.getOrDefault(slot, -1);
            boolean present = !stack.isEmpty() && stack.isDamageableItem();
            if (present) {
                int remaining = stack.getMaxDamage() - stack.getDamageValue();
                boolean below = remaining <= Math.ceil(stack.getMaxDamage() * threshold);
                if (below && !previous) {
                    if (crossed == null) crossed = new ArrayList<>(4);
                    crossed.add(slot);
                }
                ARMOR_BELOW.put(slot, below);
                ARMOR_LAST_REMAINING.put(slot, remaining);
                ARMOR_LAST_NAME.put(slot, stack.getHoverName().getString());
            } else {
                if (oldRemaining > 0 && previous) {
                    if (broken == null) broken = new ArrayList<>(4);
                    broken.add(slot);
                }
                ARMOR_BELOW.put(slot, false);
                ARMOR_LAST_REMAINING.put(slot, -1);
            }
        }

        if (broken != null) {
            minecraft.player.playSound(SoundEvents.ITEM_BREAK.value(), 1.0F, 1.0F);
            if (PhazeRuntime.bool("armor_notifier", "Show in Chat")) {
                for (EquipmentSlot slot : broken) sendArmorMessage(minecraft,
                        ARMOR_LAST_NAME.getOrDefault(slot, armorFallbackName(slot)), " broke!", ChatFormatting.RED);
            }
            ARMOR_REPEAT_SLOTS.removeAll(broken);
            if (ARMOR_REPEAT_SLOTS.isEmpty()) armorRepeatsLeft = 0;
        }

        if (armorRepeatsLeft > 0) {
            ARMOR_REPEAT_SLOTS.removeIf(slot -> {
                ItemStack stack = minecraft.player.getItemBySlot(slot);
                return stack.isEmpty() || !stack.isDamageableItem();
            });
            if (ARMOR_REPEAT_SLOTS.isEmpty()) armorRepeatsLeft = 0;
        }

        if (armorRepeatsLeft > 0 && now >= armorNextRepeat) {
            playArmorPing(minecraft);
            if (PhazeRuntime.bool("armor_notifier", "Show in Chat")) {
                for (EquipmentSlot slot : ARMOR_REPEAT_SLOTS) {
                    ItemStack stack = minecraft.player.getItemBySlot(slot);
                    String name = stack.isEmpty()
                            ? ARMOR_LAST_NAME.getOrDefault(slot, armorFallbackName(slot))
                            : stack.getHoverName().getString();
                    sendArmorMessage(minecraft, name, " almost broke!", ChatFormatting.WHITE);
                }
            }
            armorRepeatsLeft--;
            armorNextRepeat = now + armorRepeatDelayMs();
        }

        if (crossed != null && now - armorLastAlert >= ARMOR_ALERT_COOLDOWN_MS) {
            playArmorPing(minecraft);
            if (PhazeRuntime.bool("armor_notifier", "Show in Chat")) {
                for (EquipmentSlot slot : crossed) {
                    ItemStack stack = minecraft.player.getItemBySlot(slot);
                    sendArmorMessage(minecraft, stack.isEmpty() ? armorFallbackName(slot)
                            : stack.getHoverName().getString(), " almost broke!", ChatFormatting.WHITE);
                }
            }
            armorLastAlert = now;
            ARMOR_REPEAT_SLOTS.clear();
            if (PhazeRuntime.bool("armor_notifier", "Repeat")) {
                armorRepeatsLeft = Math.max(2, Math.min(10,
                        (int)Math.round(PhazeRuntime.number("armor_notifier", "Number of Repetitions"))));
                ARMOR_REPEAT_SLOTS.addAll(crossed);
                armorNextRepeat = now + armorRepeatDelayMs();
            } else {
                armorRepeatsLeft = 0;
            }
        }
    }

    private static long armorRepeatDelayMs() {
        return Math.max(3L, Math.min(30L,
                Math.round(PhazeRuntime.number("armor_notifier", "Repeat Delay")))) * 1_000L;
    }

    private static void playArmorPing(Minecraft minecraft) {
        minecraft.player.playSound(SoundEvents.NOTE_BLOCK_PLING.value(), 1.6F, .9F);
    }

    private static void sendArmorMessage(Minecraft minecraft, String pieceName,
                                         String suffix, ChatFormatting suffixColor) {
        Component message = Component.literal("[Phaze] ").withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD)
                .append(Component.literal(pieceName + suffix).withStyle(suffixColor));
        minecraft.player.sendSystemMessage(message);
    }

    private static String armorFallbackName(EquipmentSlot slot) {
        return switch (slot) {
            case HEAD -> "Helmet";
            case CHEST -> "Chestplate";
            case LEGS -> "Leggings";
            case FEET -> "Boots";
            default -> "Armor";
        };
    }

    private static void resetArmorNotifier() {
        ARMOR_BELOW.clear();
        ARMOR_LAST_REMAINING.clear();
        ARMOR_LAST_NAME.clear();
        ARMOR_REPEAT_SLOTS.clear();
        armorRepeatsLeft = 0;
        armorNextRepeat = 0L;
    }

    private static void mouseClicker(Minecraft minecraft) {
        if (!PhazeRuntime.enabled("mouseclicker") || minecraft.gui.screen() != null
                || minecraft.gameMode == null || minecraft.level == null) {
            releaseClick(minecraft);
            clickTicks = 0;
            return;
        }
        boolean right = PhazeRuntime.text("mouseclicker", "Hand").equalsIgnoreCase("Right");
        if (!right && minecraft.hitResult != null && minecraft.hitResult.getType() == HitResult.Type.BLOCK) {
            minecraft.options.keyAttack.setDown(true);
            if (!breakingBlock) {
                breakingBlock = true;
                clickTicks = 0;
                click(minecraft.options.keyAttack);
            }
            return;
        }
        releaseClick(minecraft);
        int delay = Math.max(1, Math.min(100, (int)Math.round(PhazeRuntime.number("mouseclicker", "Click Delay"))));
        if (++clickTicks < delay) return;
        clickTicks = 0;
        click(right ? minecraft.options.keyUse : minecraft.options.keyAttack);
    }

    private static void click(KeyMapping mapping) {
        KeyMapping.click(InputConstants.getKey(mapping.saveString()));
    }

    private static void releaseClick(Minecraft minecraft) {
        if (!breakingBlock) return;
        minecraft.options.keyAttack.setDown(false);
        if (minecraft.gameMode != null) minecraft.gameMode.stopDestroyBlock();
        breakingBlock = false;
    }

    public static void onAttackBlock(Minecraft minecraft) {
        if (!PhazeRuntime.enabled("pickaxe_notifier")) {
            warnedPickaxe = null;
            return;
        }
        if (minecraft.player == null || minecraft.gameMode == null) return;
        ItemStack stack = minecraft.player.getMainHandItem();
        if (!stack.is(ItemTags.PICKAXES) || !stack.isDamageableItem()) {
            warnedPickaxe = null;
            return;
        }
        int remaining = stack.getMaxDamage() - stack.getDamageValue();
        int threshold = Math.max(1, (int)Math.round(PhazeRuntime.number("pickaxe_notifier", "Durability Threshold")));
        if (remaining >= threshold) {
            warnedPickaxe = null;
            return;
        }
        int selected = minecraft.player.getInventory().getSelectedSlot();
        if (stack == warnedPickaxe && selected == warnedPickaxeSlot) return;
        warnedPickaxe = stack;
        warnedPickaxeSlot = selected;
        boolean switched = false;
        if (PhazeRuntime.bool("pickaxe_notifier", "Auto Switch")) {
            int slot = Math.max(0, Math.min(8,
                    (int)Math.round(PhazeRuntime.number("pickaxe_notifier", "Swap Slot")) - 1));
            if (slot != selected) {
                minecraft.player.getInventory().setSelectedSlot(slot);
                if (minecraft.getConnection() != null)
                    minecraft.getConnection().send(new ServerboundSetCarriedItemPacket(slot));
                switched = true;
            }
        }
        Component warning = Component.literal("[Phaze] ").withStyle(ChatFormatting.GOLD)
                .append(Component.literal("Pickaxe durability: " + remaining
                        + (switched ? " (switched)" : "")).withStyle(ChatFormatting.RED));
        minecraft.player.sendSystemMessage(warning);
        if (PhazeRuntime.bool("pickaxe_notifier", "Play Sound"))
            minecraft.player.playSound(SoundEvents.NOTE_BLOCK_PLING.value(), 1.0F, 1.25F);
    }

    public static void recordTotemUse(LivingEntity entity) {
        if (!PhazeRuntime.enabled("totem_tracker") || !(entity instanceof Player player)) return;
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || player == minecraft.player) return;
        double radius = Math.max(8.0, PhazeRuntime.number("totem_tracker", "Radius"));
        if (player.distanceToSqr(minecraft.player) > radius * radius) return;
        String name = player.getName().getString();
        if (name.isBlank()) return;
        int count = TOTEM_LOSSES.merge(name, 1, Integer::sum);
        TOTEM_LAST_USE.put(name, System.currentTimeMillis());
        if (PhazeRuntime.bool("totem_tracker", "Chat Notify")) {
            Component line = Component.literal("[Phaze] ").withStyle(ChatFormatting.GOLD)
                    .append(Component.literal(name).withStyle(ChatFormatting.WHITE))
                    .append(Component.literal(" lost a totem ").withStyle(ChatFormatting.GRAY))
                    .append(Component.literal("(-" + count + ')').withStyle(ChatFormatting.RED));
            minecraft.execute(() -> minecraft.gui.hud.getChat().addClientSystemMessage(line));
        }
    }

    public static int totemLosses(String displayedName) {
        if (!PhazeRuntime.enabled("totem_tracker")
                || !PhazeRuntime.bool("totem_tracker", "Nametag Suffix")
                || displayedName == null) return 0;
        for (Map.Entry<String, Integer> entry : TOTEM_LOSSES.entrySet())
            if (!entry.getKey().isBlank() && displayedName.contains(entry.getKey())) return entry.getValue();
        return 0;
    }

    public static void onUseItem(Player player, InteractionHand hand) {
        if (!PhazeRuntime.enabled("trap_timer") || player == null) return;
        ItemStack stack = player.getItemInHand(hand);
        String needle = PhazeRuntime.text("trap_timer", "Trap Name");
        if (!stack.is(Items.NETHERITE_SCRAP) || needle.isBlank()
                || !stack.getHoverName().getString().toLowerCase(java.util.Locale.ROOT)
                .contains(needle.toLowerCase(java.util.Locale.ROOT))) return;
        long duration = PhazeRuntime.text("trap_timer", "Trap Type").equalsIgnoreCase("Dragon")
                ? 20_000L : 15_000L;
        trapEndsAt = System.currentTimeMillis() + duration;
        trapItemName = stack.getHoverName().copy();
    }

    public static Component trapTimerText() {
        if (!PhazeRuntime.enabled("trap_timer") || trapEndsAt <= System.currentTimeMillis()) return null;
        float seconds = (trapEndsAt - System.currentTimeMillis()) / 1000.0F;
        Component value = Component.literal(Lang.t("trap_timer.prefix"))
                .append(trapItemName.copy())
                .append(Component.literal(Lang.t("trap_timer.middle")))
                .append(Component.literal(String.format(java.util.Locale.ROOT, "%.1f", seconds)))
                .append(Component.literal(Lang.t("trap_timer.suffix")));
        if (!PhazeRuntime.bool("trap_timer", "Background")
                && PhazeRuntime.bool("trap_timer", "Show Brackets"))
            value = Component.literal("[").append(value).append(Component.literal("]"));
        return value;
    }

    private static void pruneTotems() {
        long resetSeconds = Math.max(0L, Math.round(PhazeRuntime.number("totem_tracker", "Reset Cooldown")));
        if (resetSeconds == 0L) return;
        long cutoff = System.currentTimeMillis() - resetSeconds * 1000L;
        TOTEM_LAST_USE.entrySet().removeIf(entry -> {
            if (entry.getValue() >= cutoff) return false;
            TOTEM_LOSSES.remove(entry.getKey());
            return true;
        });
    }
}
