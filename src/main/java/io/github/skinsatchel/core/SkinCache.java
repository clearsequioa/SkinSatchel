// SPDX-License-Identifier: MPL-2.0
package io.github.skinsatchel.core;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;

/** Skins on disk: one PNG per hash plus index.json, newest entry last. Never stores tokens. */
public final class SkinCache {
    public record Entry(String hash, String name, String username, boolean slim) {}

    private static final Gson GSON = new Gson();
    private final Path dir;
    private final List<Entry> entries = new ArrayList<>();

    public SkinCache(Path dir) throws IOException {
        this.dir = dir;
        Files.createDirectories(dir);
        Path index = dir.resolve("index.json");
        if (!Files.exists(index)) return;
        try {
            List<Entry> saved = GSON.fromJson(Files.readString(index), new TypeToken<List<Entry>>() {}.getType());
            if (saved != null) for (Entry e : saved) {
                if (e != null && e.hash() != null && e.hash().matches("[0-9a-f]{64}") && Files.exists(png(e.hash()))) entries.add(e);
            }
        } catch (RuntimeException broken) {
            Files.move(index, dir.resolve("index.broken.json"), StandardCopyOption.REPLACE_EXISTING);
        }
    }

    /** Modern skins only: 64x64 PNG under 64 KiB. */
    public static boolean isSkin(byte[] b) {
        if (b == null || b.length < 33 || b.length > 65536) return false;
        ByteBuffer buf = ByteBuffer.wrap(b);
        if (buf.getLong(0) != 0x89504E470D0A1A0AL || buf.getInt(12) != 0x49484452) return false;
        int w = buf.getInt(16), h = buf.getInt(20);
        return w == 64 && h == 64;
    }

    public synchronized Entry put(byte[] bytes, String name, String username, boolean slim) throws IOException {
        if (!isSkin(bytes)) throw new IOException("Not a 64x64 skin PNG");
        String hash = hash(bytes);
        write(png(hash), bytes);
        entries.removeIf(e -> e.hash().equals(hash));
        Entry entry = new Entry(hash, name, username, slim);
        entries.add(entry);
        save();
        return entry;
    }

    public synchronized void remove(String hash) throws IOException {
        if (entries.removeIf(e -> e.hash().equals(hash))) {
            Files.deleteIfExists(png(hash));
            save();
        }
    }

    /** Newest skin for this username, otherwise the newest skin of all. */
    public synchronized Optional<Entry> recent(String username) {
        for (int i = entries.size() - 1; i >= 0; i--) {
            if (username.equalsIgnoreCase(entries.get(i).username())) return Optional.of(entries.get(i));
        }
        return entries.isEmpty() ? Optional.empty() : Optional.of(entries.getLast());
    }

    public synchronized List<Entry> all() { return List.copyOf(entries); }

    public byte[] read(Entry e) throws IOException { return Files.readAllBytes(png(e.hash())); }

    public Path png(String hash) { return dir.resolve(hash + ".png"); }

    public static String hash(byte[] b) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(b));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private void save() throws IOException {
        write(dir.resolve("index.json"), GSON.toJson(entries).getBytes(StandardCharsets.UTF_8));
    }

    private void write(Path target, byte[] bytes) throws IOException {
        Path temp = Files.createTempFile(dir, "tmp", null);
        Files.write(temp, bytes);
        Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
    }
}
