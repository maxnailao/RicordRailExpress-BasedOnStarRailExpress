package io.wifi.starrailexpress.mapbackground;

import io.wifi.starrailexpress.SRE;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.HashMap;
import java.util.Map;

public final class MapBackgroundNetwork {
    public static final int CHUNK_BYTES = 24 * 1024;
    public static final int MAX_FILE_BYTES = 12 * 1024 * 1024;
    static final int MAX_TRANSFER_BYTES = 1024 * 1024;
    public static final int MAX_IMAGES = 512;
    public static final int MAX_KEY_LENGTH = 160;
    public static final int MAX_PIXELS = 8_388_608;
    public static final int MAX_DIMENSION = 4096;
    private static final int HASH_LENGTH = 64;

    private MapBackgroundNetwork() {
    }

    public static void register() {
        PayloadTypeRegistry.playS2C().register(Manifest.ID, Manifest.CODEC);
        PayloadTypeRegistry.playC2S().register(Request.ID, Request.CODEC);
        PayloadTypeRegistry.playS2C().register(Chunk.ID, Chunk.CODEC);
    }

    public static String normalizeKey(String path) {
        StringBuilder normalized = new StringBuilder(path.length());
        for (int i = 0; i < path.length(); i++) {
            char c = Character.toLowerCase(path.charAt(i));
            boolean valid = c == '/' || c == '_' || c == '-' || c == '.'
                    || (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9');
            normalized.append(valid ? c : '_');
        }
        return normalized.toString();
    }

    public record Asset(String hash, int size) {
        public boolean valid() {
            return size > 0 && size <= MAX_TRANSFER_BYTES && hash.matches("[0-9a-f]{64}");
        }
    }

    public record Manifest(Map<String, Asset> images) implements CustomPacketPayload {
        public static final Type<Manifest> ID = new Type<>(SRE.id("map_background_manifest_v2"));
        public static final StreamCodec<FriendlyByteBuf, Manifest> CODEC = CustomPacketPayload.codec(
                Manifest::write, Manifest::read);

        private static Manifest read(FriendlyByteBuf buffer) {
            int count = buffer.readVarInt();
            if (count < 0 || count > MAX_IMAGES) {
                throw new IllegalArgumentException("Invalid map background manifest count");
            }
            Map<String, Asset> images = new HashMap<>();
            for (int i = 0; i < count; i++) {
                String key = buffer.readUtf(MAX_KEY_LENGTH);
                Asset asset = new Asset(buffer.readUtf(HASH_LENGTH), buffer.readVarInt());
                if (asset.valid()) {
                    images.put(key, asset);
                }
            }
            return new Manifest(Map.copyOf(images));
        }

        private void write(FriendlyByteBuf buffer) {
            buffer.writeVarInt(images.size());
            images.forEach((key, asset) -> {
                buffer.writeUtf(key, MAX_KEY_LENGTH);
                buffer.writeUtf(asset.hash(), HASH_LENGTH);
                buffer.writeVarInt(asset.size());
            });
        }

        @Override
        public Type<Manifest> type() {
            return ID;
        }
    }

    public record Request(String hash, int offset, int serial) implements CustomPacketPayload {
        public static final Type<Request> ID = new Type<>(SRE.id("map_background_request_v2"));
        public static final StreamCodec<FriendlyByteBuf, Request> CODEC = CustomPacketPayload.codec(
                Request::write, buffer -> new Request(buffer.readUtf(HASH_LENGTH), buffer.readVarInt(), buffer.readVarInt()));

        private void write(FriendlyByteBuf buffer) {
            buffer.writeUtf(hash, HASH_LENGTH);
            buffer.writeVarInt(offset);
            buffer.writeVarInt(serial);
        }

        @Override
        public Type<Request> type() {
            return ID;
        }
    }

    public record Chunk(int offset, int serial, byte[] data) implements CustomPacketPayload {
        public static final Type<Chunk> ID = new Type<>(SRE.id("map_background_chunk_v2"));
        public static final StreamCodec<FriendlyByteBuf, Chunk> CODEC = CustomPacketPayload.codec(
                Chunk::write, buffer -> new Chunk(buffer.readVarInt(), buffer.readVarInt(), buffer.readByteArray(CHUNK_BYTES)));

        private void write(FriendlyByteBuf buffer) {
            buffer.writeVarInt(offset);
            buffer.writeVarInt(serial);
            buffer.writeByteArray(data);
        }

        @Override
        public Type<Chunk> type() {
            return ID;
        }
    }
}
