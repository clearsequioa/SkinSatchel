// SPDX-License-Identifier: MPL-2.0
package io.github.skinsatchel.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.skinsatchel.core.Settings;
import io.github.skinsatchel.core.Turntable;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.PlayerSkinWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.entity.player.PlayerSkin;

import java.lang.reflect.Field;
import java.util.function.Supplier;

/** The vanilla skin widget, with its rotation driven by a Turntable. */
public class SkinPreview extends PlayerSkinWidget {
    // Private fields in the vanilla widget. If they are ever renamed, rotation settings stop working but nothing crashes.
    private static final Field PITCH = field("rotationX"), YAW = field("rotationY");
    private final Turntable turn;
    private final Supplier<Settings.Rotation> mode;
    private long last = System.nanoTime();

    public SkinPreview(Minecraft client, int width, int height, Supplier<PlayerSkin> skin,
                       Supplier<Settings.Rotation> mode, Turntable turn) {
        super(width, height, client.getEntityModels(), skin);
        this.mode = mode;
        this.turn = turn;
    }

    public static boolean canRotate() {
        return PITCH != null && YAW != null;
    }

    private static Field field(String name) {
        try {
            Field f = PlayerSkinWidget.class.getDeclaredField(name);
            f.setAccessible(true);
            return f;
        } catch (ReflectiveOperationException | RuntimeException e) {
            System.err.println("[SkinSatchel] Skin rotation unavailable: " + e);
            return null;
        }
    }

    private boolean contains(double x, double y) {
        return visible && x >= getX() && x < getX() + getWidth() && y >= getY() && y < getY() + getHeight();
    }

    private void step() {
        long now = System.nanoTime();
        float seconds = Math.min(0.1f, (now - last) / 1e9f);
        last = now;
        Settings settings = SkinSatchelClient.INSTANCE.settings;
        turn.step(mode.get(), Turntable.clock(settings.clockwise, settings.speed, now), seconds);
        apply();
    }

    private void apply() {
        if (!canRotate()) return;
        try {
            YAW.setFloat(this, turn.yaw());
            PITCH.setFloat(this, turn.pitch());
        } catch (IllegalAccessException ignored) {
            // setAccessible succeeded above
        }
    }

    /** Drives every preview on a screen. Call once per screen init. */
    static void attach(Screen screen) {
        ScreenEvents.beforeExtract(screen).register((s, graphics, mouseX, mouseY, delta) -> {
            if (s instanceof SatchelScreen satchel) satchel.animate();
            for (var widget : Screens.getWidgets(s)) if (widget instanceof SkinPreview p) p.step();
        });
        ScreenMouseEvents.allowMouseClick(screen).register((s, event) -> {
            for (var widget : Screens.getWidgets(s)) {
                if (widget instanceof SkinPreview p && event.button() == InputConstants.MOUSE_BUTTON_LEFT && p.contains(event.x(), event.y())) {
                    p.turn.press(p.mode.get());
                }
            }
            return true;
        });
        // Dragging is handled here, so it does not depend on how the vanilla widget takes focus.
        ScreenMouseEvents.allowMouseDrag(screen).register((s, event, dx, dy) -> {
            boolean used = false;
            for (var widget : Screens.getWidgets(s)) {
                if (widget instanceof SkinPreview p && p.turn.held()) {
                    p.turn.drag(dx, dy);
                    p.apply();
                    used = true;
                }
            }
            return !used;
        });
        ScreenMouseEvents.allowMouseRelease(screen).register((s, event) -> {
            for (var widget : Screens.getWidgets(s)) if (widget instanceof SkinPreview p) p.turn.release();
            return true;
        });
    }
}
