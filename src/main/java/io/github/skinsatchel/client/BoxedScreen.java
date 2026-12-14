// SPDX-License-Identifier: MPL-2.0
package io.github.skinsatchel.client;

import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** Shared look: darker background and every piece of text in a flat square box. */
public abstract class BoxedScreen extends Screen {
    protected final Screen parent;
    protected final SkinSatchelClient mod = SkinSatchelClient.INSTANCE;
    private final List<int[]> boxes = new ArrayList<>();

    protected BoxedScreen(String title, Screen parent) {
        super(Component.literal(title));
        this.parent = parent;
    }

    @Override
    protected void init() {
        boxes.clear();
    }

    /** Text centred on cx. */
    protected void label(String text, int cx, int y) {
        if (text.isEmpty()) return;
        labelAt(text, cx - font.width(text) / 2, y);
    }

    protected void labelAt(String text, int x, int y) {
        int w = font.width(text);
        // Letters fill y to y+7, so this leaves the same space above and below.
        boxes.add(new int[]{x - 6, y - 5, x + w + 6, y + 12});
        addRenderableWidget(new StringWidget(x, y, w, 10, Component.literal(text), font));
    }

    protected Button button(String text, int x, int y, int w, Runnable action) {
        return addRenderableWidget(Button.builder(Component.literal(text), b -> action.run()).bounds(x, y, w, 20).build());
    }

    void drawBoxes(GuiGraphicsExtractor graphics, boolean dark) {
        if (dark) graphics.fill(0, 0, width, height, 0x99000000);
        // A see-through dark square with an outline behind each skin; it moves with the skin.
        for (var widget : Screens.getWidgets(this)) {
            if (!(widget instanceof SkinPreview p) || !p.visible) continue;
            int x0 = p.getX() - 6, y0 = p.getY() - 6, x1 = p.getX() + p.getWidth() + 6, y1 = p.getY() + p.getHeight() + 6;
            graphics.fill(x0, y0, x1, y1, 0x90000000);
            graphics.fill(x0, y0, x1, y0 + 1, 0xFF8A9A9E);
            graphics.fill(x0, y1 - 1, x1, y1, 0xFF8A9A9E);
            graphics.fill(x0, y0 + 1, x0 + 1, y1 - 1, 0xFF8A9A9E);
            graphics.fill(x1 - 1, y0 + 1, x1, y1 - 1, 0xFF8A9A9E);
        }
        for (int[] b : boxes) {
            // Like the unselected tabs on Create New World: black edge, grey line, mostly opaque black.
            frame(graphics, b[0], b[1], b[2], b[3], 0xFF000000);
            frame(graphics, b[0] + 1, b[1] + 1, b[2] - 1, b[3] - 1, 0xFF6F6F6F);
            graphics.fill(b[0] + 2, b[1] + 2, b[2] - 2, b[3] - 2, 0xD0000000);
        }
    }

    private static void frame(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int colour) {
        g.fill(x0, y0, x1, y0 + 1, colour);
        g.fill(x0, y1 - 1, x1, y1, colour);
        g.fill(x0, y0 + 1, x0 + 1, y1 - 1, colour);
        g.fill(x1 - 1, y0 + 1, x1, y1 - 1, colour);
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().gui.setScreen(parent);
    }
}
