package dev.erudites.mods.imageviewer.client.screen;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractContainerWidget;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

public abstract class AbstractScrollArea extends AbstractContainerWidget {

    public static final int SCROLLBAR_WIDTH = 6;

    private static final int MIN_SCROLLER_HEIGHT = 32;
    private static final ResourceLocation SCROLLER_SPRITE = ResourceLocation.withDefaultNamespace("widget/scroller");
    private static final ResourceLocation SCROLLER_BACKGROUND_SPRITE = ResourceLocation.withDefaultNamespace("widget/scroller_background");

    private double scrollAmount;
    private boolean scrolling;

    protected AbstractScrollArea(final int x, final int y, final int width, final int height, final Component message) {
        super(x, y, width, height, message);
    }

    protected abstract int contentHeight();

    protected abstract double scrollRate();

    public double scrollAmount() {
        return this.scrollAmount;
    }

    public void setScrollAmount(final double scrollAmount) {
        this.scrollAmount = Math.clamp(scrollAmount, 0.0, this.maxScrollAmount());
    }

    public void refreshScrollAmount() {
        this.setScrollAmount(this.scrollAmount);
    }

    public int maxScrollAmount() {
        return Math.max(0, this.contentHeight() - this.getHeight());
    }

    @Override
    public boolean mouseClicked(final double mouseX, final double mouseY, final int button) {
        if (!this.isMouseOver(mouseX, mouseY)) {
            return false;
        }
        this.scrolling = this.isValidClickButton(button) && this.isOverScrollbar(mouseX, mouseY);
        return this.scrolling || super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseReleased(final double mouseX, final double mouseY, final int button) {
        if (this.isValidClickButton(button)) {
            this.scrolling = false;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(final double mouseX, final double mouseY, final int button, final double dragX, final double dragY) {
        if (!this.scrolling) {
            return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
        }
        if (mouseY < this.getY()) {
            this.setScrollAmount(0.0);
        } else if (mouseY > this.getBottom()) {
            this.setScrollAmount(this.maxScrollAmount());
        } else {
            int track = Math.max(1, this.getHeight() - this.scrollerHeight());
            this.setScrollAmount(this.scrollAmount + dragY * Math.max(1.0, (double) this.maxScrollAmount() / track));
        }
        return true;
    }

    @Override
    public boolean mouseScrolled(final double mouseX, final double mouseY, final double scrollX, final double scrollY) {
        this.setScrollAmount(this.scrollAmount - scrollY * this.scrollRate());
        return true;
    }

    protected void renderScrollbar(final GuiGraphics guiGraphics) {
        if (this.maxScrollAmount() == 0) {
            return;
        }
        int x = this.scrollbarX();
        int scrollerHeight = this.scrollerHeight();
        int scrollerY = this.getY() + (int) (this.scrollAmount * (this.getHeight() - scrollerHeight) / this.maxScrollAmount());
        RenderSystem.enableBlend();
        guiGraphics.blitSprite(SCROLLER_BACKGROUND_SPRITE, x, this.getY(), SCROLLBAR_WIDTH, this.getHeight());
        guiGraphics.blitSprite(SCROLLER_SPRITE, x, scrollerY, SCROLLBAR_WIDTH, scrollerHeight);
        RenderSystem.disableBlend();
    }

    private boolean isOverScrollbar(final double mouseX, final double mouseY) {
        return this.maxScrollAmount() > 0
            && mouseX >= this.scrollbarX()
            && mouseX < this.getRight()
            && mouseY >= this.getY()
            && mouseY < this.getBottom();
    }

    private int scrollbarX() {
        return this.getRight() - SCROLLBAR_WIDTH;
    }

    private int scrollerHeight() {
        int proportional = this.getHeight() * this.getHeight() / Math.max(1, this.contentHeight());
        return Math.min(Math.max(proportional, MIN_SCROLLER_HEIGHT), this.getHeight());
    }
}
