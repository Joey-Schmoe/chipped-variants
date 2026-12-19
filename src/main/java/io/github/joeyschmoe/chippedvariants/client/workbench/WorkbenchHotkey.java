package io.github.joeyschmoe.chippedvariants.client.workbench;

import org.lwjgl.glfw.GLFW;

import com.mojang.blaze3d.platform.InputConstants;

import earth.terrarium.chipped.client.screens.WorkbenchScreen;
import io.github.joeyschmoe.chippedvariants.workbench.WorkbenchNetwork;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The key that opens Chipped's workbench: for the item under the mouse in an inventory screen,
 * or for the main-hand item while playing.
 */
public final class WorkbenchHotkey {
    /** UNIVERSAL: it works both in menus and while playing. */
    public static final KeyMapping KEY = new KeyMapping("key.chipped_variants.workbench",
            KeyConflictContext.UNIVERSAL, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_V,
            "key.categories.chipped_variants");

    private WorkbenchHotkey() {}

    /** While playing. The game only counts clicks of a key mapping when no screen is open. */
    public static void onTick(ClientTickEvent.Post event) {
        boolean pressed = false;
        while (KEY.consumeClick()) pressed = true;
        Minecraft minecraft = Minecraft.getInstance();
        if (!pressed || minecraft.player == null || minecraft.screen != null) return;
        if (WorkbenchNetwork.isSupported(minecraft.player.level(), minecraft.player.getMainHandItem())) {
            PacketDistributor.sendToServer(new WorkbenchNetwork.Open(
                    minecraft.player.containerMenu.containerId, true, minecraft.player.getInventory().selected));
        }
    }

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
        // In the workbench, clicking a stack already does this.
        if (screen instanceof WorkbenchScreen) return false;
        if (screen.getFocused() instanceof EditBox box && box.canConsumeInput()) return false;

        Slot slot = container.getSlotUnderMouse();
        if (slot == null || !WorkbenchNetwork.isSupported(minecraft.player.level(), slot.getItem())) return false;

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
        for (int i = 0; i < Inventory.INVENTORY_SIZE; i++) {
            if (inventory.getItem(i) == slot.getItem()) return i;
        }
        return -1;
    }

    /**
     * Selects a stack in the workbench that just opened, by clicking its slot as the player would.
     * A real click makes Chipped's screen and both copies of its menu (client and server) do
     * everything they normally do, with no need to reach into Chipped's private code.
     */
    public static void select(int containerId, int menuSlot) {
        if (!(Minecraft.getInstance().screen instanceof WorkbenchScreen screen)
                || screen.getMenu().containerId != containerId
                || menuSlot < 0 || menuSlot >= screen.getMenu().slots.size()) return;
        Slot slot = screen.getMenu().getSlot(menuSlot);
        double x = screen.getGuiLeft() + slot.x + 8;
        double y = screen.getGuiTop() + slot.y + 8;
        screen.mouseClicked(x, y, GLFW.GLFW_MOUSE_BUTTON_LEFT);
        screen.mouseReleased(x, y, GLFW.GLFW_MOUSE_BUTTON_LEFT);
    }
}
