package dev.erudites.mods.imageviewer.server;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import dev.erudites.mods.imageviewer.ImageViewer;
import dev.erudites.mods.imageviewer.network.payload.CatalogPayload;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;

public record FolderSettings(@Nullable String name, int order) {

    public static final String FILE_NAME = "folder.json";

    private static final Gson GSON = new Gson();
    private static final FolderSettings DEFAULT = new FolderSettings(null, 0);

    public static FolderSettings load(final Path folder) {
        Path file = folder.resolve(FILE_NAME);
        if (!Files.exists(file)) {
            return DEFAULT;
        }
        try (Reader reader = Files.newBufferedReader(file)) {
            FolderSettings settings = GSON.fromJson(reader, FolderSettings.class);
            return settings == null ? DEFAULT : settings.normalize(file);
        } catch (IOException | JsonParseException e) {
            ImageViewer.LOGGER.warn("Failed to load {}, using defaults", file, e);
            return DEFAULT;
        }
    }

    public String displayName(final String fallback) {
        return this.name == null ? fallback : this.name;
    }

    private FolderSettings normalize(final Path file) {
        if (this.name == null || this.name.isBlank()) {
            return new FolderSettings(null, this.order);
        }
        String stripped = this.name.strip();
        if (stripped.length() > CatalogPayload.MAX_NAME_LENGTH) {
            ImageViewer.LOGGER.warn("Ignoring name in {}: longer than {} characters", file, CatalogPayload.MAX_NAME_LENGTH);
            return new FolderSettings(null, this.order);
        }
        return new FolderSettings(stripped, this.order);
    }
}
