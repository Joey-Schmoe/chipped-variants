package io.github.joeyschmoe.chippedvariants.client.workbench;

import java.util.List;
import java.util.function.Consumer;

import org.jetbrains.annotations.Nullable;

import earth.terrarium.chipped.client.screens.SlotWidget;
import earth.terrarium.chipped.client.screens.WorkbenchScreen;
import io.github.joeyschmoe.chippedvariants.variant.VariantShape;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** One shape in the workbench, shown as an example item. Hidden if the selected item has none. */
class ShapeButton extends AbstractButton {
    static final int SIZE = 18;

    @Nullable
    private final VariantShape shape;
    private final Consumer<VariantShape> onChoose;
    private ItemStack icon = ItemStack.EMPTY;
    private boolean chosen;

    /** @param shape null for the full block */
    ShapeButton(int x, int y, @Nullable VariantShape shape, Consumer<VariantShape> onChoose) {
        super(x, y, SIZE, SIZE, Component.translatable(
                "shape.chipped_variants." + (shape == null ? "block" : shape.jsonName())));
        this.shape = shape;
        this.onChoose = onChoose;
        setTooltip(Tooltip.create(getMessage()));
    }

    @Nullable
    VariantShape shape() {
        return shape;
    }

    void update(List<Item> options, boolean chosen) {
        this.visible = !options.isEmpty();
        this.icon = options.isEmpty() ? ItemStack.EMPTY : new ItemStack(options.getFirst());
        this.chosen = chosen;
    }

    @Override
    public void onPress() {
        onChoose.accept(shape);
    }

    @Override
    protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.blit(SlotWidget.TEXTURE, getX(), getY(), 0, 0, SIZE, SIZE, SIZE, SIZE);
        if (chosen) graphics.fill(getX(), getY(), getX() + SIZE, getY() + SIZE, WorkbenchScreen.YELLOW);
        graphics.renderItem(icon, getX() + 1, getY() + 1);
        if (isHoveredOrFocused()) AbstractContainerScreen.renderSlotHighlight(graphics, getX() + 1, getY() + 1, 0);
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        defaultButtonNarrationText(output);
    }
}
