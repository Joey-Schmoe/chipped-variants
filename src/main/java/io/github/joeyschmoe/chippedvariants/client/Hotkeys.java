package io.github.joeyschmoe.chippedvariants.client;

import java.util.List;

import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import com.mojang.blaze3d.platform.InputConstants;

import earth.terrarium.chipped.client.screens.WorkbenchScreen;
import io.github.joeyschmoe.chippedvariants.tidy.TidyNetwork;
import io.github.joeyschmoe.chippedvariants.workbench.WorkbenchNetwork;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.client.settings.KeyModifier;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The mod's three keys. In an inventory screen they work on the stack under the mouse, while playing on
 * the main-hand stack. They only tell the server what was pressed; the server does the rest.
 */
public final class Hotkeys {
    /** V: opens Chipped's workbench for the stack. */
    private static final KeyMapping WORKBENCH = key("workbench", KeyModifier.NONE);
    /** Shift+V: turns the stack into its plain form. */
    private static final KeyMapping TIDY_STACK = key("tidy_stack", KeyModifier.SHIFT);
    /**
     * Alt+V: turns everything in the inventory into its plain form, or everything in the open chest if
     * the mouse is over its slots. Not Ctrl, the default key for sprinting.
     */
    private static final KeyMapping TIDY_ALL = key("tidy_all", KeyModifier.ALT);

    /** With Shift and Alt both held, the first one wins: it changes the least. */
    private static final List<KeyMapping> KEYS = List.of(TIDY_STACK, TIDY_ALL, WORKBENCH);

    private Hotkeys() {}

    /** UNIVERSAL: it works both in menus and while playing. */
    private static KeyMapping key(String name, KeyModifier modifier) {
        return new KeyMapping("key.chipped_variants." + name, KeyConflictContext.UNIVERSAL, modifier,
                InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_V, "key.categories.chipped_variants");
    }

    public static void register(RegisterKeyMappingsEvent event) {
        KEYS.forEach(event::register);
    }

    /** While playing. The game only counts clicks of a key mapping when no screen is open. */
    public static void onTick(ClientTickEvent.Post event) {
        KeyMapping pressed = null;
        for (KeyMapping key : KEYS) {
            while (key.consumeClick()) {
                if (pressed == null) pressed = key;
            }
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (pressed == null || minecraft.player == null || minecraft.screen != null) return;
        send(pressed, minecraft.player, new Target(true, minecraft.player.getInventory().selected), true);
    }

    /** "Post" = only if the screen didn't use the key itself, e.g. for typing in an anvil. */
    public static void onKey(ScreenEvent.KeyPressed.Post event) {
        if (press(event.getScreen(), InputConstants.getKey(event.getKeyCode(), event.getScanCode()))) event.setCanceled(true);
    }

    /** For players who bind one to a mouse button. "Pre", because a screen uses every click on a slot. */
    public static void onMouse(ScreenEvent.MouseButtonPressed.Pre event) {
        if (press(event.getScreen(), InputConstants.Type.MOUSE.getOrCreate(event.getButton()))) event.setCanceled(true);
    }

    /** True if it was one of our keys and it did something. */
    private static boolean press(Screen screen, InputConstants.Key button) {
        LocalPlayer player = Minecraft.getInstance().player;
        KeyMapping pressed = find(button);
        if (pressed == null || player == null || !(screen instanceof AbstractContainerScreen<?> container)) return false;
        // In the workbench, clicking a stack selects it already.
        if (pressed == WORKBENCH && screen instanceof WorkbenchScreen) return false;
        if (screen.getFocused() instanceof EditBox box && box.canConsumeInput()) return false;
        Slot slot = container.getSlotUnderMouse();
        boolean overChest = slot != null && !(slot.container instanceof Inventory) && TidyNetwork.isChest(player.containerMenu);
        return send(pressed, player, target(player, container), !overChest);
    }

    /**
     * Which of our keys this is. A key without Shift or Alt also matches while those are held, so one that
     * asks for them goes first. That way swapping V and Shift+V in the controls menu works too.
     */
    @Nullable
    private static KeyMapping find(InputConstants.Key button) {
        KeyMapping found = null;
        for (KeyMapping key : KEYS) {
            if (!key.isActiveAndMatches(button)) continue;
            if (key.getKeyModifier() != KeyModifier.NONE) return key;
            if (found == null) found = key;
        }
        return found;
    }

    /** @param ownInventory for Alt+V: convert the player's inventory, not the open chest */
    private static boolean send(KeyMapping pressed, LocalPlayer player, @Nullable Target target, boolean ownInventory) {
        int containerId = player.containerMenu.containerId;
        if (pressed == TIDY_ALL) {
            PacketDistributor.sendToServer(new TidyNetwork.All(containerId, ownInventory));
            return true;
        }
        if (target == null) return false;
        Slot slot = target.inInventory() ? null : player.containerMenu.getSlot(target.slot());
        if (!WorkbenchNetwork.isSupported(player.level(), slot == null ? player.getInventory().getItem(target.slot()) : slot.getItem())) return false;
        PacketDistributor.sendToServer(pressed == TIDY_STACK
                ? new TidyNetwork.One(containerId, target.inInventory(), target.slot())
                : new WorkbenchNetwork.Open(containerId, target.inInventory(), target.slot()));
        return true;
    }

    /** A slot of the inventory (0-35), or of the open menu, e.g. a chest slot. */
    private record Target(boolean inInventory, int slot) {}

    /** The stack under the mouse, or null if there's none that our keys can work on. */
    @Nullable
    private static Target target(LocalPlayer player, AbstractContainerScreen<?> screen) {
        Slot slot = screen.getSlotUnderMouse();
        if (slot == null || !slot.hasItem()) return null;
        // Found by the stack itself, because the creative screen wraps inventory slots in its own slots
        // with different numbers.
        for (int i = 0; i < Inventory.INVENTORY_SIZE; i++) {
            if (player.getInventory().getItem(i) == slot.getItem()) return new Target(true, i);
        }
        // Armor, offhand, and the creative item list, which only exists on the client.
        if (slot.container instanceof Inventory || screen instanceof CreativeModeInventoryScreen) return null;
        return new Target(false, slot.index);
    }
}
