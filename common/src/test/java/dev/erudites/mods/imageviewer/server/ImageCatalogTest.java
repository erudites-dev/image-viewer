package dev.erudites.mods.imageviewer.server;

import dev.erudites.mods.imageviewer.network.ImageHashes;
import dev.erudites.mods.imageviewer.network.payload.CatalogPayload;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ImageCatalogTest {

    private static final int MAX_BYTES = 1024;

    @TempDir
    Path directory;

    @Test
    void ordersImagesByNumberInFileName() throws IOException {
        this.write("10.png", "ten");
        this.write("2.png", "two");
        this.write("cover.png", "cover");
        this.write("1.jpg", "one");
        this.write("99999999999999999999.jpeg", "huge number");

        ImageCatalog catalog = ImageCatalog.scan(this.directory, MAX_BYTES, ImageCatalog.empty());

        assertEquals(List.of("cover.png", "1.jpg", "2.png", "10.png", "99999999999999999999.jpeg"), this.fileNames(catalog));
    }

    @Test
    void buildsTreeFromNestedFolders() throws IOException {
        this.write("1.png", "root");
        this.write("rules/1.png", "rules");
        this.write("rules/pvp/arena/1.png", "arena");
        this.write("empty/nested/readme.txt", "not an image");
        this.write("alpha/1.PNG", "alpha");

        ImageCatalog catalog = this.scan();

        assertEquals(List.of("alpha", "rules"), categoryNames(catalog.root()));
        ImageCatalog.Category pvp = catalog.root().children().get(1).children().getFirst();
        assertEquals("pvp", pvp.name());
        assertTrue(pvp.images().isEmpty());
        assertEquals(List.of("arena"), categoryNames(pvp));
        assertTrue(catalog.contains(ImageHashes.sha256("arena".getBytes())));
    }

    @Test
    void appliesFolderSettings() throws IOException {
        this.write("folder.json", "{\"name\": \"Home\"}");
        this.write("a/1.png", "a");
        this.write("b/1.png", "b");
        this.write("c/1.png", "c");
        this.write("c/folder.json", "{\"name\": \"서버 규칙\", \"order\": -1}");
        this.write("a/folder.json", "{\"order\": 10}");
        this.write("c/x/1.png", "x");
        this.write("c/y/1.png", "y");
        this.write("c/x/folder.json", "{\"order\": 1}");

        ImageCatalog catalog = this.scan();

        assertEquals("Home", catalog.root().name());
        assertEquals(List.of("서버 규칙", "b", "a"), categoryNames(catalog.root()));
        assertEquals(List.of("y", "x"), categoryNames(catalog.root().children().getFirst()));
    }

    @Test
    void ignoresInvalidFolderSettings() throws IOException {
        this.write("a/1.png", "a");
        this.write("a/folder.json", "{\"order\": \"first\"}");
        this.write("b/1.png", "b");
        this.write("b/folder.json", "{");
        this.write("c/1.png", "c");
        this.write("c/folder.json", "");
        this.write("d/1.png", "d");
        this.write("d/folder.json", "{\"name\": \"  \"}");
        this.write("e/1.png", "e");
        this.write("e/folder.json", "{\"name\": \"" + "x".repeat(CatalogPayload.MAX_NAME_LENGTH + 1) + "\"}");

        assertEquals(List.of("a", "b", "c", "d", "e"), categoryNames(this.scan().root()));
    }

    @Test
    void picksUpFolderSettingsChangesOnRescan() throws IOException {
        this.write("a/1.png", "a");
        ImageCatalog first = this.scan();
        this.write("a/folder.json", "{\"name\": \"Renamed\"}");

        ImageCatalog second = ImageCatalog.scan(this.directory, MAX_BYTES, first);

        assertEquals(List.of("Renamed"), categoryNames(second.root()));
    }

    @Test
    void skipsUnsupportedOversizedAndEmptyFiles() throws IOException {
        this.write("1.png", "ok");
        this.write("2.gif", "gif");
        this.write("3.png", "x".repeat(MAX_BYTES + 1));
        this.write("4.png", "");

        ImageCatalog catalog = ImageCatalog.scan(this.directory, MAX_BYTES, ImageCatalog.empty());

        assertEquals(List.of("1.png"), this.fileNames(catalog));
    }

    @Test
    void indexesImagesByContentHash() throws IOException {
        this.write("1.png", "same");
        this.write("other/1.png", "same");

        ImageCatalog catalog = ImageCatalog.scan(this.directory, MAX_BYTES, ImageCatalog.empty());
        String hash = ImageHashes.sha256("same".getBytes());

        assertTrue(catalog.contains(hash));
        assertEquals(4, catalog.find(hash).orElseThrow().size());
        assertFalse(catalog.contains("0".repeat(ImageHashes.HEX_LENGTH)));
    }

    @Test
    void reusesHashesOfUnchangedFiles() throws IOException {
        Path file = this.write("1.png", "aaaa");
        FileTime modified = Files.getLastModifiedTime(file);
        ImageCatalog first = ImageCatalog.scan(this.directory, MAX_BYTES, ImageCatalog.empty());

        Files.writeString(file, "bbbb");
        Files.setLastModifiedTime(file, modified);
        ImageCatalog second = ImageCatalog.scan(this.directory, MAX_BYTES, first);

        assertEquals(this.hashes(first), this.hashes(second));
    }

    @Test
    void rehashesModifiedFiles() throws IOException {
        Path file = this.write("1.png", "aaaa");
        ImageCatalog first = ImageCatalog.scan(this.directory, MAX_BYTES, ImageCatalog.empty());

        Files.writeString(file, "bbbbb");
        ImageCatalog second = ImageCatalog.scan(this.directory, MAX_BYTES, first);

        assertEquals(List.of(ImageHashes.sha256("bbbbb".getBytes())), this.hashes(second));
    }

    @Test
    void convertsToPayload() throws IOException {
        this.write("1.png", "main");
        this.write("rules/1.png", "rule");

        CatalogPayload payload = ImageCatalog.scan(this.directory, MAX_BYTES, ImageCatalog.empty()).toPayload(true);

        assertTrue(payload.keepAspectRatio());
        assertEquals(1, payload.root().images().size());
        assertEquals(new CatalogPayload.Entry(ImageHashes.sha256("rule".getBytes()), 4), payload.root().children().getFirst().images().getFirst());
    }

    private Path write(final String relativePath, final String content) throws IOException {
        Path file = this.directory.resolve(relativePath);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content);
        return file;
    }

    private ImageCatalog scan() {
        return ImageCatalog.scan(this.directory, MAX_BYTES, ImageCatalog.empty());
    }

    private static List<String> categoryNames(final ImageCatalog.Category category) {
        return category.children().stream().map(ImageCatalog.Category::name).toList();
    }

    private List<String> fileNames(final ImageCatalog catalog) {
        return catalog.root().images().stream()
            .map(image -> image.path().getFileName().toString())
            .toList();
    }

    private List<String> hashes(final ImageCatalog catalog) {
        return catalog.root().images().stream().map(ImageCatalog.Image::hash).toList();
    }
}
