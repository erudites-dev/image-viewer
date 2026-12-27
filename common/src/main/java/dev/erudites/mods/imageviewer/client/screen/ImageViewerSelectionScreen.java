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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class ImageViewerSelectionScreen extends Screen {

    private static final int BUTTON_WIDTH = 200;
    private static final int BUTTON_HEIGHT = 20;
    private static final int BUTTON_SPACING = 4;

    private final List<CatalogPayload.Category> categories;
    private final boolean keepAspectRatio;
    private final String path;
    private final @Nullable Screen parent;

    private @Nullable AbstractScrollArea scrollArea;

    public ImageViewerSelectionScreen(final List<CatalogPayload.Category> categories, final boolean keepAspectRatio) {
        this(Component.translatable("screen.imageviewer.select_category"), categories, keepAspectRatio, "", null);
    }

    private ImageViewerSelectionScreen(
        final Component title,
        final List<CatalogPayload.Category> categories,
        final boolean keepAspectRatio,
        final String path,
        final @Nullable Screen parent
    ) {
        super(title);
        this.categories = List.copyOf(categories);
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
        Map<String, List<CatalogPayload.Category>> folders = new LinkedHashMap<>();
        for (CatalogPayload.Category category : this.categories) {
            if (this.isCurrentFolder(category)) {
                buttons.add(this.imagesButton(Component.translatable("label.imageviewer.main"), category));
            } else {
                String relative = category.name().substring(this.path.length());
                String folder = relative.split(CatalogPayload.PATH_SEPARATOR, 2)[0];
                folders.computeIfAbsent(folder, _ -> new ArrayList<>()).add(category);
            }
        }

        folders.forEach((folder, contents) -> {
            if (contents.size() == 1) {
                CatalogPayload.Category category = contents.getFirst();
                String relative = category.name().substring(this.path.length());
                buttons.add(this.imagesButton(Component.translatable("label.imageviewer.category", relative), category));
            } else {
                buttons.add(this.folderButton(folder, contents));
            }
        });

        return buttons;
    }

    private boolean isCurrentFolder(final CatalogPayload.Category category) {
        return this.path.isEmpty()
            ? category.isMain()
            : this.path.equals(category.name() + CatalogPayload.PATH_SEPARATOR);
    }

    private Button.Builder imagesButton(final Component label, final CatalogPayload.Category category) {
        return Button.builder(label, _ ->
            this.minecraft.gui.setScreen(new ImageViewerScreen(category.images(), this.keepAspectRatio))
        );
    }

    private Button.Builder folderButton(final String folder, final List<CatalogPayload.Category> contents) {
        String folderPath = this.path + folder;
        return Button.builder(Component.translatable("label.imageviewer.folder", folder), _ ->
            this.minecraft.gui.setScreen(new ImageViewerSelectionScreen(
                Component.literal(folderPath),
                contents,
                this.keepAspectRatio,
                folderPath + CatalogPayload.PATH_SEPARATOR,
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
