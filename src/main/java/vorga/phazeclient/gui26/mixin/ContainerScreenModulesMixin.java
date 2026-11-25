package vorga.phazeclient.gui26.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.client.renderer.RenderPipelines;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import vorga.phazeclient.gui26.PhazeRuntime;
import vorga.phazeclient.gui26.BindKeyUtil;
import vorga.phazeclient.gui26.InventoryModuleOverlay;
import vorga.phazeclient.gui26.render.PhazeCanvas;

@Mixin(AbstractContainerScreen.class)
abstract class ContainerScreenModulesMixin<T extends AbstractContainerMenu> {
    @Shadow protected T menu;
    @Shadow protected int leftPos;
    @Shadow protected int topPos;
    @Shadow protected Slot hoveredSlot;
    @Shadow protected abstract void slotClicked(Slot slot, int slotId, int mouseButton, ContainerInput input);
    private long phaze$lastScrolledSlotAt;
    private final java.util.Set<Integer> phaze$transferredSlots = new java.util.HashSet<>();
    private boolean phaze$shiftDragActive;
    private static final Identifier PHAZE_SHULKER_PANEL =
            Identifier.fromNamespaceAndPath("phaze", "shulker_box_tooltip");
    private static final Identifier PHAZE_SLOT_BACK =
            Identifier.withDefaultNamespace("container/slot_highlight_back");
    private static final Identifier PHAZE_SLOT_FRONT =
            Identifier.withDefaultNamespace("container/slot_highlight_front");
    private static final ItemStack[] PHAZE_SHULKER_ITEMS = new ItemStack[27];
    private static ItemStack phaze$lastShulkerStack;
    private static ItemContainerContents phaze$lastShulkerContents;
    private static int phaze$lastShulkerTick = Integer.MIN_VALUE;
    private static int phaze$shulkerItemCount;

    @Inject(method = "extractSlots", at = @At("TAIL"))
    private void phaze$inventoryModuleFills(GuiGraphicsExtractor graphics, int mouseX, int mouseY, CallbackInfo ci) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) return;
        PhazeCanvas canvas = new PhazeCanvas(graphics);
        for (Slot slot : menu.slots) {
            if (slot.container != minecraft.player.getInventory()) continue;
            int color = InventoryModuleOverlay.color(slot.getItem());
            if ((color >>> 24) == 0) continue;
            canvas.roundedRect(leftPos + slot.x, topPos + slot.y, 16.0F, 16.0F, 1.0F, .5F, color);
        }
        phaze$tryTransfer(mouseX, mouseY);
    }

    @Inject(method = "extractTooltip", at = @At("HEAD"), cancellable = true)
    private void phaze$shulkerTooltip(GuiGraphicsExtractor graphics, int mouseX, int mouseY, CallbackInfo ci) {
        if (phaze$shulkerPreview(graphics, mouseX, mouseY)) ci.cancel();
    }

    private boolean phaze$shulkerPreview(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        if (!PhazeRuntime.enabled("shulker_preview") || hoveredSlot == null || !hoveredSlot.hasItem()) return false;
        var stack = hoveredSlot.getItem();
        if (!(stack.getItem() instanceof BlockItem blockItem)
                || !(blockItem.getBlock() instanceof ShulkerBoxBlock)) return false;
        boolean visible = PhazeRuntime.bool("shulker_preview", "Always Show");
        if (!visible) {
            int key = (int)Math.round(PhazeRuntime.number("shulker_preview", "Show Bind"));
            visible = BindKeyUtil.down(Minecraft.getInstance(), key);
        }
        if (!visible) return false;
        ItemContainerContents contents = stack.get(DataComponents.CONTAINER);
        if (contents == null) return false;
        final int width = 176;
        final int height = 68;
        int x = mouseX + 14;
        if (x + width > graphics.guiWidth()) x = mouseX - 14 - width;
        int y = mouseY - height / 2;
        y = Math.max(4, Math.min(graphics.guiHeight() - 4 - height, y));

        int tint = -1;
        if (PhazeRuntime.bool("shulker_preview", "Color By Shulker")) {
            DyeColor dye = ((ShulkerBoxBlock) blockItem.getBlock()).getColor();
            if (dye == null) tint = 0xFF977FD7;
            else {
                int rgb = dye.getTextureDiffuseColor();
                int r = Math.max(38, (rgb >>> 16) & 0xFF);
                int g = Math.max(38, (rgb >>> 8) & 0xFF);
                int b = Math.max(38, rgb & 0xFF);
                tint = 0xFF000000 | r << 16 | g << 8 | b;
            }
        }

        graphics.nextStratum();
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, PHAZE_SHULKER_PANEL,
                x, y, width, height, tint);

        Minecraft minecraft = Minecraft.getInstance();
        int tick = minecraft.level == null ? 0 : (int)minecraft.level.getGameTime();
        if (stack != phaze$lastShulkerStack || contents != phaze$lastShulkerContents
                || tick != phaze$lastShulkerTick) {
            phaze$lastShulkerStack = stack;
            phaze$lastShulkerContents = contents;
            phaze$lastShulkerTick = tick;
            int index = 0;
            // The 1.21.4 preview uses ContainerComponent.streamNonEmpty(),
            // therefore its compact 9x3 preview intentionally skips gaps.
            var iterator = contents.nonEmptyItemCopyStream().iterator();
            while (iterator.hasNext() && index < PHAZE_SHULKER_ITEMS.length)
                PHAZE_SHULKER_ITEMS[index++] = iterator.next();
            phaze$shulkerItemCount = index;
            while (index < PHAZE_SHULKER_ITEMS.length) PHAZE_SHULKER_ITEMS[index++] = null;
        }

        int relX = mouseX + 1 - x - 8;
        int relY = mouseY + 1 - y - 8;
        int hovered = -1;
        if (relX >= 0 && relY >= 0) {
            int col = relX / 18;
            int row = relY / 18;
            if (col < 9 && row < 3) hovered = row * 9 + col;
        }
        for (int i = 0; i < phaze$shulkerItemCount; i++) {
            ItemStack item = PHAZE_SHULKER_ITEMS[i];
            if (item == null || item.isEmpty()) continue;
            int itemX = x + 8 + i % 9 * 18;
            int itemY = y + 8 + i / 9 * 18;
            if (i == hovered)
                graphics.blitSprite(RenderPipelines.GUI_TEXTURED, PHAZE_SLOT_BACK,
                        itemX - 4, itemY - 4, 24, 24);
            graphics.item(item, itemX, itemY);
            if (item.getCount() != 1 || item.isBarVisible()
                    || minecraft.player.getCooldowns().getCooldownPercent(item, 0.0F) > 0.0F)
                graphics.itemDecorations(minecraft.font, item, itemX, itemY);
            if (i == hovered)
                graphics.blitSprite(RenderPipelines.GUI_TEXTURED, PHAZE_SLOT_FRONT,
                        itemX - 4, itemY - 4, 24, 24);
        }
        return true;
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"))
    private void phaze$beginItemScroller(MouseButtonEvent event, boolean doubleClick, CallbackInfoReturnable<Boolean> cir) {
        if (event.button() != GLFW.GLFW_MOUSE_BUTTON_LEFT) return;
        phaze$shiftDragActive = PhazeRuntime.enabled("item_scroller") && phaze$shiftDown();
        phaze$transferredSlots.clear();
        phaze$lastScrolledSlotAt = 0L;
    }

    @Inject(method = "mouseDragged", at = @At("HEAD"), cancellable = true)
    private void phaze$itemScroller(MouseButtonEvent event, double dragX, double dragY,
                                    CallbackInfoReturnable<Boolean> cir) {
        if (!PhazeRuntime.enabled("item_scroller") || event.button() != GLFW.GLFW_MOUSE_BUTTON_LEFT) return;
        if (!phaze$shiftDown() || (Object)this instanceof CreativeModeInventoryScreen) return;
        if (!phaze$shiftDragActive) {
            phaze$shiftDragActive = true;
            phaze$transferredSlots.clear();
            phaze$lastScrolledSlotAt = 0L;
        }
        int steps = Math.max(1, (int)Math.ceil(Math.hypot(dragX, dragY) / 4.0));
        for (int i = 0; i <= steps; i++) {
            double t = i / (double)steps;
            if (phaze$tryTransfer(event.x() - dragX + dragX * t, event.y() - dragY + dragY * t)) {
                cir.setReturnValue(true);
                return;
            }
        }
    }

    @Inject(method = "mouseReleased", at = @At("HEAD"))
    private void phaze$resetItemScroller(MouseButtonEvent event, CallbackInfoReturnable<Boolean> cir) {
        if (event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            phaze$shiftDragActive = false;
            phaze$transferredSlots.clear();
        }
    }

    private static boolean phaze$shiftDown() {
        long window = Minecraft.getInstance().getWindow().handle();
        return GLFW.glfwGetKey(window, GLFW.GLFW_KEY_LEFT_SHIFT) == GLFW.GLFW_PRESS
                || GLFW.glfwGetKey(window, GLFW.GLFW_KEY_RIGHT_SHIFT) == GLFW.GLFW_PRESS;
    }

    private boolean phaze$tryTransfer(double mouseX, double mouseY) {
        if (!PhazeRuntime.enabled("item_scroller") || (Object)this instanceof CreativeModeInventoryScreen) return false;
        long window = Minecraft.getInstance().getWindow().handle();
        if (GLFW.glfwGetMouseButton(window, GLFW.GLFW_MOUSE_BUTTON_LEFT) != GLFW.GLFW_PRESS) {
            phaze$shiftDragActive = false;
            phaze$transferredSlots.clear();
            return false;
        }
        if (!phaze$shiftDragActive || !phaze$shiftDown()) return false;
        long now = System.nanoTime();
        long delay = Math.max(5L, Math.min(50L, Math.round(PhazeRuntime.number("item_scroller", "Delay (ms)"))));
        if (now - phaze$lastScrolledSlotAt < delay * 1_000_000L) return false;
        for (Slot slot : menu.slots) {
            if (!slot.isActive() || !slot.hasItem() || phaze$transferredSlots.contains(slot.index)) continue;
            double x = mouseX - leftPos - slot.x;
            double y = mouseY - topPos - slot.y;
            if (x < -1.0 || x >= 17.0 || y < -1.0 || y >= 17.0) continue;
            phaze$transferredSlots.add(slot.index);
            phaze$lastScrolledSlotAt = now;
            slotClicked(slot, slot.index, 0, ContainerInput.QUICK_MOVE);
            return true;
        }
        return false;
    }
}
