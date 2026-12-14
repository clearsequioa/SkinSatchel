// SPDX-License-Identifier: MPL-2.0
package io.github.skinsatchel.client;

import io.github.skinsatchel.core.Turntable;
import net.minecraft.client.gui.screens.Screen;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The carousel. */
public class SatchelScreen extends BoxedScreen {
    private record Card(SkinPreview preview, int offset) {}

    private final List<Card> cards = new ArrayList<>();
    private final Map<String, Turntable> turns = new HashMap<>();
    private int index = -1, seen, centreY, bigHeight;
    private float slide; // how many places the cards still have to travel
    private long last = System.nanoTime();

    public SatchelScreen(Screen parent) {
        super("SkinSatchel", parent);
    }

    @Override
    protected void init() {
        super.init();
        seen = mod.version;
        cards.clear();
        var list = mod.cache.all();
        if (index < 0 || index >= list.size()) index = list.size() - 1;
        int mid = width / 2, areaTop = 42, areaBottom = height - 72;
        bigHeight = Math.min(130, areaBottom - areaTop);
        centreY = (areaTop + areaBottom) / 2;

        labelAt("SkinSatchel", 12, 12);
        button(mod.accountLabel(), width - 212, 6, 140, mod::cycleAccount);
        button("Settings", width - 68, 6, 60, () -> minecraft.gui.setScreen(SettingsScreen.create(this)));
        if (list.isEmpty()) label("No skins yet. Use + Add skin.", mid, centreY);
        // One extra card on each side, so there is something to slide in.
        for (int offset = -2; offset <= 2; offset++) {
            int i = index + offset;
            if (i < 0 || i >= list.size()) continue;
            var entry = list.get(i);
            var preview = new SkinPreview(minecraft, 60, 90, () -> mod.skin(entry),
                    () -> mod.settings.menuRotation, turns.computeIfAbsent(entry.hash(), h -> new Turntable()));
            cards.add(new Card(preview, offset));
            addRenderableWidget(preview);
        }
        place();
        if (index >= 0) label(list.get(index).name() + "  (" + (index + 1) + "/" + list.size() + ")", mid, Math.min(centreY + bigHeight / 2 + 12, height - 62));
        button("<", mid - 178, centreY - 10, 20, () -> move(-1));
        button(">", mid + 158, centreY - 10, 20, () -> move(1));
        label(mod.status, mid, height - 44);
        int y = height - 26;
        button("+ Add skin", mid - 162, y, 78, () -> minecraft.gui.setScreen(new EditScreen(this, null)));
        button("Edit", mid - 80, y, 78, () -> {
            if (index >= 0) minecraft.gui.setScreen(new EditScreen(this, mod.cache.all().get(index)));
        });
        button("Wear", mid + 2, y, 78, () -> {
            if (index >= 0) {
                mod.wear(mod.cache.all().get(index));
                index = -1;
            }
        });
        button("Done", mid + 84, y, 78, this::onClose);
    }

    /** Positions and sizes follow the slide, so cards glide and grow into the middle. */
    private void place() {
        for (Card card : cards) {
            float at = card.offset() + slide;
            float side = Math.min(1, Math.abs(at));
            int w = Math.round(90 - 30 * side);
            int h = Math.round(bigHeight * (1 - 0.3f * side));
            var p = card.preview();
            p.setWidth(w);
            p.setHeight(h);
            p.setPosition(width / 2 + Math.round(at * 100) - w / 2, centreY - h / 2);
            p.visible = Math.abs(at) <= 1.4f;
        }
    }

    /** Called once per frame. */
    void animate() {
        long now = System.nanoTime();
        float seconds = Math.min(0.1f, (now - last) / 1e9f);
        last = now;
        if (slide == 0) return;
        slide = Turntable.ease(slide, seconds);
        place();
    }

    private void move(int by) {
        int next = Math.clamp(index + by, 0, Math.max(0, mod.cache.all().size() - 1));
        if (next == index) return;
        slide = Math.clamp(slide + next - index, -1f, 1f);
        index = next;
        rebuildWidgets();
    }

    @Override
    public void tick() {
        if (seen != mod.version) rebuildWidgets();
    }
}
