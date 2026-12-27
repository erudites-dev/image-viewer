package dev.erudites.mods.imageviewer.network.payload;

import dev.erudites.mods.imageviewer.ImageViewer;
import dev.erudites.mods.imageviewer.network.ImageHashes;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.List;

public record CatalogPayload(boolean keepAspectRatio, Category root) implements CustomPacketPayload {
    public static final int MAX_NAME_LENGTH = 256;
    public static final int MAX_DEPTH = 128;
    public static final int MAX_CHILDREN_PER_CATEGORY = 1024;
    public static final int MAX_IMAGES_PER_CATEGORY = 4096;

    public static final Type<CatalogPayload> TYPE = new Type<>(ImageViewer.payloadId("catalog"));

    public record Entry(String hash, int size) {
        public static final StreamCodec<ByteBuf, Entry> CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(ImageHashes.HEX_LENGTH),
            Entry::hash,
            ByteBufCodecs.VAR_INT,
            Entry::size,
            Entry::new
        );
    }

    public record Category(String name, List<Entry> images, List<Category> children) {
        public static final Category EMPTY = new Category("", List.of(), List.of());
        public static final StreamCodec<ByteBuf, Category> CODEC = codec(MAX_DEPTH);

        private static StreamCodec<ByteBuf, Category> codec(final int remainingDepth) {
            StreamCodec<ByteBuf, List<Category>> childrenCodec = remainingDepth == 0
                ? ByteBufCodecs.<ByteBuf, Category>list(0).apply(StreamCodec.unit(EMPTY))
                : codec(remainingDepth - 1).apply(ByteBufCodecs.list(MAX_CHILDREN_PER_CATEGORY));
            return StreamCodec.composite(
                ByteBufCodecs.stringUtf8(MAX_NAME_LENGTH),
                Category::name,
                Entry.CODEC.apply(ByteBufCodecs.list(MAX_IMAGES_PER_CATEGORY)),
                Category::images,
                childrenCodec,
                Category::children,
                Category::new
            );
        }

        public boolean isEmpty() {
            return this.images.isEmpty() && this.children.isEmpty();
        }

        public boolean isPassThrough() {
            return this.images.isEmpty() && this.children.size() == 1;
        }
    }

    public static final StreamCodec<ByteBuf, CatalogPayload> CODEC = StreamCodec.composite(
        ByteBufCodecs.BOOL,
        CatalogPayload::keepAspectRatio,
        Category.CODEC,
        CatalogPayload::root,
        CatalogPayload::new
    );

    @Override
    public Type<CatalogPayload> type() {
        return TYPE;
    }
}
