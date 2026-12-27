package dev.erudites.mods.imageviewer.server;

import dev.erudites.mods.imageviewer.ImageViewer;
import dev.erudites.mods.imageviewer.network.ImageHashes;
import dev.erudites.mods.imageviewer.network.payload.CatalogPayload;

import java.io.IOException;
import java.nio.file.DirectoryIteratorException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public final class ImageCatalog {

    public record Image(String hash, int size, Path path) {}

    public record Category(String name, List<Image> images, List<Category> children) {}

    private record Subfolder(Path path, FolderSettings settings) {}

    private record HashCacheKey(Path path, long size, long modifiedMillis) {}

    private static final Comparator<Path> IMAGE_ORDER = Comparator
        .comparing((Path path) -> extractDigits(path.getFileName().toString()), ImageCatalog::compareNumeric)
        .thenComparing(path -> path.getFileName().toString());

    private static final Comparator<Subfolder> FOLDER_ORDER = Comparator
        .comparingInt((Subfolder folder) -> folder.settings().order())
        .thenComparing(folder -> folder.path().getFileName().toString());

    private static final Category EMPTY_ROOT = new Category("", List.of(), List.of());

    private final Category root;
    private final Map<String, Image> byHash;
    private final Map<HashCacheKey, String> hashCache;

    private ImageCatalog(final Category root, final Map<HashCacheKey, String> hashCache) {
        this.root = root;
        this.byHash = new HashMap<>();
        this.index(root);
        this.hashCache = hashCache;
    }

    private void index(final Category category) {
        for (Image image : category.images()) {
            this.byHash.putIfAbsent(image.hash(), image);
        }
        category.children().forEach(this::index);
    }

    public static ImageCatalog empty() {
        return new ImageCatalog(EMPTY_ROOT, Map.of());
    }

    public static ImageCatalog scan(final Path imagesDir, final int maxImageBytes, final ImageCatalog previous) {
        Scanner scanner = new Scanner(maxImageBytes, previous.hashCache);
        Category root = EMPTY_ROOT;
        try {
            Files.createDirectories(imagesDir);
            root = scanner.scanCategory(imagesDir, FolderSettings.load(imagesDir).displayName(""), 0);
        } catch (IOException e) {
            ImageViewer.LOGGER.error("Failed to scan image directory {}", imagesDir, e);
        }
        return new ImageCatalog(root, scanner.hashes);
    }

    private static final class Scanner {
        private final int maxImageBytes;
        private final Map<HashCacheKey, String> previousHashes;
        private final Map<HashCacheKey, String> hashes = new HashMap<>();
        private final Set<Path> ancestors = new HashSet<>();

        private Scanner(final int maxImageBytes, final Map<HashCacheKey, String> previousHashes) {
            this.maxImageBytes = maxImageBytes;
            this.previousHashes = previousHashes;
        }

        private Category scanCategory(final Path dir, final String name, final int depth) throws IOException {
            Path realPath = dir.toRealPath();
            if (!this.ancestors.add(realPath)) {
                ImageViewer.LOGGER.warn("Skipping folder {}: it links back to one of its parent folders", dir);
                return new Category(name, List.of(), List.of());
            }
            try {
                List<Path> files = new ArrayList<>();
                List<Subfolder> subfolders = new ArrayList<>();
                try (DirectoryStream<Path> stream = Files.newDirectoryStream(dir)) {
                    for (Path path : stream) {
                        if (Files.isDirectory(path)) {
                            subfolders.add(new Subfolder(path, FolderSettings.load(path)));
                        } else if (Files.isRegularFile(path) && isSupportedImage(path.getFileName().toString())) {
                            files.add(path);
                        }
                    }
                } catch (DirectoryIteratorException e) {
                    throw e.getCause();
                }
                files.sort(IMAGE_ORDER);
                subfolders.sort(FOLDER_ORDER);
                return new Category(name, this.scanImages(dir, files), this.scanChildren(dir, subfolders, depth));
            } finally {
                this.ancestors.remove(realPath);
            }
        }

        private List<Category> scanChildren(final Path dir, final List<Subfolder> subfolders, final int depth) {
            if (depth >= CatalogPayload.MAX_DEPTH) {
                if (!subfolders.isEmpty()) {
                    ImageViewer.LOGGER.warn("Skipping folders in {}: nested deeper than {} levels", dir, CatalogPayload.MAX_DEPTH);
                }
                return List.of();
            }
            List<Category> children = new ArrayList<>();
            for (Subfolder subfolder : subfolders) {
                Path path = subfolder.path();
                try {
                    Category category = this.scanCategory(path, subfolder.settings().displayName(path.getFileName().toString()), depth + 1);
                    if (category.images().isEmpty() && category.children().isEmpty()) {
                        continue;
                    }
                    if (children.size() >= CatalogPayload.MAX_CHILDREN_PER_CATEGORY) {
                        ImageViewer.LOGGER.warn("Skipping remaining folders in {}: more than {}", dir, CatalogPayload.MAX_CHILDREN_PER_CATEGORY);
                        break;
                    }
                    children.add(category);
                } catch (IOException e) {
                    ImageViewer.LOGGER.error("Failed to scan folder {}", path, e);
                }
            }
            return List.copyOf(children);
        }

        private List<Image> scanImages(final Path dir, final List<Path> files) {
            List<Image> images = new ArrayList<>();
            for (Path file : files) {
                if (images.size() >= CatalogPayload.MAX_IMAGES_PER_CATEGORY) {
                    ImageViewer.LOGGER.warn("Skipping remaining images in {}: more than {}", dir, CatalogPayload.MAX_IMAGES_PER_CATEGORY);
                    break;
                }
                try {
                    BasicFileAttributes attributes = Files.readAttributes(file, BasicFileAttributes.class);
                    long size = attributes.size();
                    if (size <= 0 || size > this.maxImageBytes) {
                        ImageViewer.LOGGER.warn("Skipping image {}: size {} bytes exceeds maxImageBytes {}", file, size, this.maxImageBytes);
                        continue;
                    }
                    HashCacheKey key = new HashCacheKey(file.toAbsolutePath().normalize(), size, attributes.lastModifiedTime().toMillis());
                    String hash = this.previousHashes.get(key);
                    if (hash == null) {
                        hash = ImageHashes.sha256(file);
                    }
                    this.hashes.put(key, hash);
                    images.add(new Image(hash, (int) size, file));
                } catch (IOException e) {
                    ImageViewer.LOGGER.error("Failed to read image {}", file, e);
                }
            }
            return List.copyOf(images);
        }
    }

    public Category root() {
        return this.root;
    }

    public int imageCount() {
        return this.byHash.size();
    }

    public Optional<Image> find(final String hash) {
        return Optional.ofNullable(this.byHash.get(hash));
    }

    public boolean contains(final String hash) {
        return this.byHash.containsKey(hash);
    }

    public CatalogPayload toPayload(final boolean keepAspectRatio) {
        return new CatalogPayload(keepAspectRatio, toPayload(this.root));
    }

    private static CatalogPayload.Category toPayload(final Category category) {
        return new CatalogPayload.Category(
            category.name(),
            category.images().stream()
                .map(image -> new CatalogPayload.Entry(image.hash(), image.size()))
                .toList(),
            category.children().stream()
                .map(ImageCatalog::toPayload)
                .toList()
        );
    }

    public static boolean isSupportedImage(final String fileName) {
        String lower = fileName.toLowerCase(Locale.ROOT);
        return lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".jpeg");
    }

    private static String extractDigits(final String name) {
        return name.replaceAll("[^0-9]", "").replaceFirst("^0+(?=.)", "");
    }

    private static int compareNumeric(final String a, final String b) {
        if (a.isEmpty() || b.isEmpty()) {
            return Boolean.compare(!a.isEmpty(), !b.isEmpty());
        }
        int byLength = Integer.compare(a.length(), b.length());
        return byLength != 0 ? byLength : a.compareTo(b);
    }
}
