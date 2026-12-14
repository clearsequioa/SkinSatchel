// SPDX-License-Identifier: MPL-2.0
package io.github.skinsatchel.core;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public final class Settings {
    public enum Rotation {
        DRAG("Original (drag)"), SPIN("Auto rotate"), SPIN_AND_DRAG("Auto rotate + drag"), STATIC("Static");
        public final String label;
        Rotation(String label) { this.label = label; }
        public boolean spins() { return this == SPIN || this == SPIN_AND_DRAG; }
        public boolean drags() { return this == DRAG || this == SPIN_AND_DRAG; }
        public Rotation next() { return values()[(ordinal() + 1) % values().length]; }
    }

    public Rotation rotation = Rotation.DRAG;
    public Rotation menuRotation = Rotation.DRAG;
    public boolean clockwise = true;
    public int speed = 2; // 1 slow, 2 normal, 3 fast
    public boolean titlePreview = true, pausePreview = true, darkBackground = true;

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public static Settings load(Path file) {
        try {
            Settings s = GSON.fromJson(Files.readString(file), Settings.class);
            if (s == null) return new Settings();
            if (s.rotation == null) s.rotation = Rotation.DRAG;
            if (s.menuRotation == null) s.menuRotation = Rotation.DRAG;
            s.speed = Math.max(1, Math.min(3, s.speed));
            return s;
        } catch (IOException | RuntimeException e) {
            return new Settings();
        }
    }

    public void save(Path file) throws IOException {
        Files.createDirectories(file.getParent());
        Files.writeString(file, GSON.toJson(this));
    }
}
