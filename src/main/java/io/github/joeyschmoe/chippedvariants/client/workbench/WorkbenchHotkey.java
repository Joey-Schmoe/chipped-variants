package io.github.joeyschmoe.chippedvariants.client.workbench;

import org.lwjgl.glfw.GLFW;

import earth.terrarium.chipped.client.screens.WorkbenchScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.world.inventory.Slot;

/** What the workbench hotkey does on the client once the server has opened the workbench. */
public final class WorkbenchHotkey {
    private WorkbenchHotkey() {}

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
