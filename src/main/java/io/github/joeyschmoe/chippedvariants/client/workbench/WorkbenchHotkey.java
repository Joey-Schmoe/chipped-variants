package io.github.joeyschmoe.chippedvariants.client.workbench;

import org.lwjgl.glfw.GLFW;

import com.mojang.blaze3d.platform.InputConstants;

import io.github.joeyschmoe.chippedvariants.workbench.ShapeConversion;
import io.github.joeyschmoe.chippedvariants.workbench.WorkbenchNetwork;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.network.PacketDistributor;

/** The key that opens our workbench for the item under the mouse, in any inventory screen. */
public final class WorkbenchHotkey {
    /** KeyConflictContext.GUI: it only counts as a conflict with keys that also work in menus. */
    public static final KeyMapping KEY = new KeyMapping("key.chipped_variants.workbench",
            KeyConflictContext.GUI, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_V,
            "key.categories.chipped_variants");

    private WorkbenchHotkey() {}

    /** "Post" = only if the screen didn't use the key itself, e.g. for typing in an anvil. */
    public static void onKey(ScreenEvent.KeyPressed.Post event) {
        if (KEY.isActiveAndMatches(InputConstants.getKey(event.getKeyCode(), event.getScanCode()))
                && open(event.getScreen())) {
            event.setCanceled(true);
        }
    }

    /** For players who bind it to a mouse button. "Pre", because a screen uses every click on a slot. */
    public static void onMouse(ScreenEvent.MouseButtonPressed.Pre event) {
        if (KEY.isActiveAndMatches(InputConstants.Type.MOUSE.getOrCreate(event.getButton()))
                && open(event.getScreen())) {
            event.setCanceled(true);
        }
    }

    private static boolean open(Screen screen) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || !(screen instanceof AbstractContainerScreen<?> container)) return false;
        // In our own workbench, clicking a stack already does this.
        if (screen instanceof VariantWorkbenchScreen) return false;
        if (screen.getFocused() instanceof EditBox box && box.canConsumeInput()) return false;

        Slot slot = container.getSlotUnderMouse();
        if (slot == null || !slot.hasItem()
                || !ShapeConversion.isSupported(minecraft.player.level(), slot.getItem().getItem())) return false;

        int containerId = minecraft.player.containerMenu.containerId;
        int inventorySlot = inventorySlot(minecraft.player.getInventory(), slot);
        if (inventorySlot >= 0) {
            PacketDistributor.sendToServer(new WorkbenchNetwork.Open(containerId, true, inventorySlot));
            return true;
        }
        // Armor, offhand, and the creative item list, which only exists on the client.
        if (slot.container instanceof Inventory || screen instanceof CreativeModeInventoryScreen) return false;
        PacketDistributor.sendToServer(new WorkbenchNetwork.Open(containerId, false, slot.index));
        return true;
    }

    /**
     * Finds the stack by identity, because the creative screen wraps inventory slots in its own
     * slots with different numbers. Returns -1 if it isn't in the main inventory or hotbar.
     */
    private static int inventorySlot(Inventory inventory, Slot slot) {
        for (int i = 0; i < ShapeConversion.INVENTORY_SLOTS; i++) {
            if (inventory.getItem(i) == slot.getItem()) return i;
        }
        return -1;
    }
}
