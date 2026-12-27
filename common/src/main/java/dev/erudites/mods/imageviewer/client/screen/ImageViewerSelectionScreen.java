package dev.erudites.mods.imageviewer.client.screen;

import dev.erudites.mods.imageviewer.network.payload.CatalogPayload;
import net.minecraft.client.gui.components.AbstractScrollArea;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ScrollableLayout;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public class ImageViewerSelectionScreen extends Screen {

    private static final int BUTTON_WIDTH = 200;
    private static final int BUTTON_HEIGHT = 20;
    private static final int BUTTON_SPACING = 4;
    private static final String PATH_SEPARATOR = "/";

    private final CatalogPayload.Category category;
    private final boolean keepAspectRatio;
    private final String path;
    private final @Nullable Screen parent;

    private @Nullable AbstractScrollArea scrollArea;

    public ImageViewerSelectionScreen(final CatalogPayload.Category root, final boolean keepAspectRatio) {
        this(Component.translatable("screen.imageviewer.select_category"), root, keepAspectRatio, "", null);
    }

    private ImageViewerSelectionScreen(
        final Component title,
        final CatalogPayload.Category category,
        final boolean keepAspectRatio,
        final String path,
        final @Nullable Screen parent
    ) {
        super(title);
        this.category = category;
        this.keepAspectRatio = keepAspectRatio;
        this.path = path;
        this.parent = parent;
    }

    @Override
    protected void init() {
        super.init();
        double scrollAmount = this.scrollArea == null ? 0.0 : this.scrollArea.scrollAmount();

        HeaderAndFooterLayout layout = new HeaderAndFooterLayout(this);
        layout.addTitleHeader(this.title, this.font);
        if (this.parent != null) {
            layout.addToFooter(Button.builder(CommonComponents.GUI_BACK, _ -> this.onClose()).size(BUTTON_WIDTH, BUTTON_HEIGHT).build());
        }

        LinearLayout list = LinearLayout.vertical().spacing(BUTTON_SPACING);
        for (Button.Builder button : this.createButtons()) {
            list.addChild(button.size(BUTTON_WIDTH, BUTTON_HEIGHT).build());
        }
        list.arrangeElements();

        int contentHeight = layout.getContentHeight();
        ScrollableLayout scrollLayout = new ScrollableLayout(this.minecraft, list, contentHeight);
        scrollLayout.setMaxHeight(contentHeight);
        layout.addToContents(scrollLayout);
        layout.arrangeElements();
        scrollLayout.setY(layout.getHeaderHeight() + (contentHeight - scrollLayout.getHeight()) / 2);
        scrollLayout.visitWidgets(widget -> {
            if (widget instanceof AbstractScrollArea area) {
                area.setScrollAmount(scrollAmount);
                this.scrollArea = area;
            }
        });
        layout.visitWidgets(this::addRenderableWidget);
    }

    private List<Button.Builder> createButtons() {
        List<Button.Builder> buttons = new ArrayList<>();
        if (!this.category.images().isEmpty()) {
            buttons.add(this.imagesButton(this.ownImagesLabel(), this.category));
        }
        for (CatalogPayload.Category child : this.category.children()) {
            CatalogPayload.Category target = child;
            StringBuilder label = new StringBuilder(child.name());
            while (target.isPassThrough()) {
                target = target.children().getFirst();
                label.append(PATH_SEPARATOR).append(target.name());
            }
            buttons.add(target.children().isEmpty()
                ? this.imagesButton(Component.translatable("label.imageviewer.category", label.toString()), target)
                : this.categoryButton(label.toString(), target));
        }
        return buttons;
    }

    private Component ownImagesLabel() {
        return this.parent == null && !this.category.name().isEmpty()
            ? Component.translatable("label.imageviewer.category", this.category.name())
            : Component.translatable("label.imageviewer.main");
    }

    private Button.Builder imagesButton(final Component label, final CatalogPayload.Category target) {
        return Button.builder(label, _ ->
            this.minecraft.gui.setScreen(new ImageViewerScreen(target.images(), this.keepAspectRatio))
        );
    }

    private Button.Builder categoryButton(final String label, final CatalogPayload.Category target) {
        String targetPath = this.path + label;
        return Button.builder(Component.translatable("label.imageviewer.folder", label), _ ->
            this.minecraft.gui.setScreen(new ImageViewerSelectionScreen(
                Component.literal(targetPath),
                target,
                this.keepAspectRatio,
                targetPath + PATH_SEPARATOR,
                this
            ))
        );
    }

    @Override
    public void onClose() {
        this.minecraft.gui.setScreen(this.parent);
    }

    @Override
    public boolean isInGameUi() {
        return true;
    }
}
