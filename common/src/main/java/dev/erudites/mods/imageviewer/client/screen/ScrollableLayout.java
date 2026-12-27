package dev.erudites.mods.imageviewer.client.screen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractContainerWidget;
import net.minecraft.client.gui.components.AbstractScrollArea;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.layouts.Layout;
import net.minecraft.client.gui.layouts.LayoutElement;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.network.chat.CommonComponents;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

public class ScrollableLayout implements Layout {

    private static final int SCROLLBAR_SPACING = 4;
    private static final int SCROLLBAR_RESERVE = SCROLLBAR_SPACING + AbstractScrollArea.SCROLLBAR_WIDTH;
    private static final double SCROLL_RATE = 10.0;

    private final Layout content;
    private final Container container;
    private int maxHeight;

    public ScrollableLayout(final Minecraft minecraft, final Layout content, final int maxHeight) {
        this.content = content;
        this.maxHeight = maxHeight;
        this.container = new Container(minecraft, content, maxHeight);
    }

    public void setMaxHeight(final int maxHeight) {
        this.maxHeight = maxHeight;
        this.container.setHeight(Math.min(this.content.getHeight(), maxHeight));
        this.container.refreshScrollAmount();
    }

    @Override
    public void arrangeElements() {
        this.content.arrangeElements();
        this.container.setWidth(this.content.getWidth() + 2 * SCROLLBAR_RESERVE);
        this.setMaxHeight(this.maxHeight);
    }

    @Override
    public void visitChildren(final Consumer<LayoutElement> visitor) {
        visitor.accept(this.container);
    }

    @Override
    public void setX(final int x) {
        this.container.setX(x);
    }

    @Override
    public void setY(final int y) {
        this.container.setY(y);
    }

    @Override
    public int getX() {
        return this.container.getX();
    }

    @Override
    public int getY() {
        return this.container.getY();
    }

    @Override
    public int getWidth() {
        return this.container.getWidth();
    }

    @Override
    public int getHeight() {
        return this.container.getHeight();
    }

    private static final class Container extends AbstractContainerWidget {
        private final Minecraft minecraft;
        private final Layout content;
        private final List<AbstractWidget> children = new ArrayList<>();

        private Container(final Minecraft minecraft, final Layout content, final int height) {
            super(0, 0, content.getWidth() + 2 * SCROLLBAR_RESERVE, height, CommonComponents.EMPTY);
            this.minecraft = minecraft;
            this.content = content;
            content.visitWidgets(this.children::add);
        }

        @Override
        public List<? extends GuiEventListener> children() {
            return this.children;
        }

        @Override
        protected int contentHeight() {
            return this.content.getHeight();
        }

        @Override
        protected double scrollRate() {
            return SCROLL_RATE;
        }

        @Override
        public void setX(final int x) {
            super.setX(x);
            this.content.setX(x + SCROLLBAR_RESERVE);
        }

        @Override
        public void setY(final int y) {
            super.setY(y);
            this.updateContentY();
        }

        @Override
        public void setScrollAmount(final double scrollAmount) {
            super.setScrollAmount(scrollAmount);
            this.updateContentY();
        }

        private void updateContentY() {
            this.content.setY(this.getY() - (int) this.scrollAmount());
        }

        @Override
        public void setFocused(final @Nullable GuiEventListener focused) {
            super.setFocused(focused);
            if (focused != null && this.minecraft.getLastInputType().isKeyboard()) {
                this.scrollTo(focused.getRectangle());
            }
        }

        private void scrollTo(final ScreenRectangle target) {
            int above = this.getY() - target.top();
            int below = target.bottom() - this.getBottom();
            if (above > 0) {
                this.setScrollAmount(this.scrollAmount() - above - SCROLL_RATE);
            } else if (below > 0) {
                this.setScrollAmount(this.scrollAmount() + below + SCROLL_RATE);
            }
        }

        @Override
        protected void renderWidget(final GuiGraphics guiGraphics, final int mouseX, final int mouseY, final float partialTick) {
            guiGraphics.enableScissor(this.getX(), this.getY(), this.getRight(), this.getBottom());
            for (AbstractWidget child : this.children) {
                child.render(guiGraphics, mouseX, mouseY, partialTick);
            }
            guiGraphics.disableScissor();
            this.renderScrollbar(guiGraphics);
        }

        @Override
        protected void updateWidgetNarration(final NarrationElementOutput output) {
            for (AbstractWidget child : this.children) {
                if (this.isFocused() ? child.isFocused() : child.isHovered()) {
                    child.updateNarration(output);
                    return;
                }
            }
        }
    }
}
