package io.github.joeyschmoe.chippedvariants.client.workbench;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.jetbrains.annotations.Nullable;

import earth.terrarium.chipped.client.screens.WorkbenchScreen;
import earth.terrarium.chipped.common.menus.WorkbenchMenu;
import io.github.joeyschmoe.chippedvariants.variant.VariantShape;
import io.github.joeyschmoe.chippedvariants.workbench.ShapeConversion;
import io.github.joeyschmoe.chippedvariants.workbench.VariantWorkbenchMenu;
import io.github.joeyschmoe.chippedvariants.workbench.WorkbenchNetwork;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Chipped's workbench screen plus a row of shape buttons and the amounts ("64 -> 128").
 * The pattern list, search, preview and textures are all Chipped's, inherited and not copied.
 */
public class VariantWorkbenchScreen extends WorkbenchScreen {
    private static final int WHITE = 0xFFFFFF;
    private static final int RED = 0xFF6060;

    private final VariantWorkbenchMenu workbench;
    private final Inventory inventory;
    private final List<ShapeButton> shapeButtons = new ArrayList<>();

    public VariantWorkbenchScreen(WorkbenchMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.workbench = (VariantWorkbenchMenu) menu;
        this.inventory = inventory;
    }

    /** Also runs when the window is resized, which is why the search text is put back. */
    @Override
    protected void init() {
        String search = searchBox == null ? "" : searchBox.getValue();
        super.init();

        // null is the full block, then one button per shape, so a new shape gets one by itself.
        List<VariantShape> shapes = new ArrayList<>();
        shapes.add(null);
        shapes.addAll(Arrays.asList(VariantShape.values()));
        shapeButtons.clear();
        int x = leftPos + 247 - shapes.size() * ShapeButton.SIZE;
        for (VariantShape shape : shapes) {
            shapeButtons.add(addRenderableWidget(new ShapeButton(x, topPos + 6, shape, this::chooseShape)));
            x += ShapeButton.SIZE;
        }
        searchBox.setValue(search);
        refresh();
    }

    private void chooseShape(@Nullable VariantShape shape) {
        workbench.setShape(shape);
        refresh();
    }

    /** Rebuilds the pattern list and the shape buttons after the selection or shape changed. */
    private void refresh() {
        // The list is rebuilt by a private method of Chipped's that runs when the search text is
        // set, so setting the same text again is the way to reach it.
        searchBox.setValue(searchBox.getValue());
        searchBox.setEditable(workbench.hasSelection());
        updateShapeButtons();
    }

    private void updateShapeButtons() {
        for (ShapeButton button : shapeButtons) {
            button.update(workbench.options(button.shape()), button.shape() == workbench.shape());
        }
    }

    @Override
    protected void slotClicked(@Nullable Slot slot, int slotId, int mouseButton, ClickType type) {
        super.slotClicked(slot, slotId, mouseButton, type);
        updateShapeButtons();
    }

    /** Crafting happens on the server, so the list updates once the changed stack arrives here. */
    @Override
    protected void containerTick() {
        super.containerTick();
        if (workbench.refreshSelection()) refresh();
    }

    /** Runs when Chipped's Craft button is pressed. Shift converts every matching stack. */
    @Override
    public void craft() {
        ItemStack chosen = workbench.chosenStack();
        if (!workbench.hasSelection() || chosen.isEmpty() || workbench.selectedStack().is(chosen.getItem())) return;
        if (!hasShiftDown()
                && ShapeConversion.plan(inventory, workbench.selectedSlot(), chosen.getItem()).made() == 0) return;
        PacketDistributor.sendToServer(new WorkbenchNetwork.Craft(
                workbench.containerId, workbench.selectedSlot(), chosen.getItem(), hasShiftDown()));
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_STONECUTTER_TAKE_RESULT, 1, 1));
        setFocused(null);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        super.renderBg(graphics, partialTick, mouseX, mouseY);
        // Chipped only marks the selected stack once a pattern is chosen. Plain stone has no slab
        // of ours, so on the Slab tab nothing is chosen until you click one.
        if (workbench.hasSelection() && workbench.chosenStack().isEmpty()) {
            for (Slot slot : workbench.slots) {
                if (slot.getContainerSlot() != workbench.selectedSlot()) continue;
                int x = leftPos + slot.x;
                int y = topPos + slot.y;
                graphics.fill(x - 1, y - 1, x + 17, y + 17, YELLOW);
            }
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderAmounts(graphics);
    }

    /** At the bottom of the preview: what Craft will do with the selected stack, or why it can't. */
    private void renderAmounts(GuiGraphics graphics) {
        ItemStack selected = workbench.selectedStack();
        ItemStack chosen = workbench.chosenStack();
        if (selected.isEmpty() || selected.is(chosen.getItem())) return;

        Component text;
        int color = WHITE;
        if (chosen.isEmpty()) {
            if (workbench.results().isEmpty()) return;
            text = Component.translatable("text.chipped_variants.pick_pattern");
        } else {
            ShapeConversion.Plan plan = ShapeConversion.plan(inventory, workbench.selectedSlot(), chosen.getItem());
            int needed = ShapeConversion.smallestInput(selected.getItem(), chosen.getItem());
            if (plan.made() > 0) {
                text = Component.translatable("text.chipped_variants.amounts", plan.used(), plan.made());
            } else if (selected.getCount() < needed) {
                text = Component.translatable("text.chipped_variants.need", needed);
                color = RED;
            } else {
                text = Component.translatable("text.chipped_variants.no_room");
                color = RED;
            }
        }
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 300); // in front of the 3D preview, behind tooltips
        graphics.drawCenteredString(font, text, leftPos + 45, topPos + 88, color);
        graphics.pose().popPose();
    }
}
