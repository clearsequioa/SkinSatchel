// SPDX-License-Identifier: MPL-2.0
package io.github.skinsatchel.client;

import io.github.skinsatchel.core.Settings;
import me.shedaniel.clothconfig2.api.AbstractConfigListEntry;
import me.shedaniel.clothconfig2.api.ConfigBuilder;
import me.shedaniel.clothconfig2.api.ConfigCategory;
import me.shedaniel.clothconfig2.api.ConfigEntryBuilder;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.lang.reflect.Field;
import java.util.function.Consumer;

/** Cloth Config screen: tabs, search, a Reset button per row, Cancel and Save. */
public final class SettingsScreen {
    private SettingsScreen() {}

    public static Screen create(Screen parent) {
        SkinSatchelClient mod = SkinSatchelClient.INSTANCE;
        Settings s = mod.settings;
        Settings defaults = new Settings();
        ConfigBuilder builder = ConfigBuilder.create()
                .setParentScreen(parent)
                .setTitle(text("SkinSatchel"))
                .setTransparentBackground(true)
                .setSavingRunnable(mod::saveSettings);
        ConfigEntryBuilder entry = builder.entryBuilder();

        ConfigCategory rotation = builder.getOrCreateCategory(text("Rotation"));
        rotation.addEntry(mode(entry, "Skin selection", "Rotation in the skin menus.", s.menuRotation, v -> s.menuRotation = v));
        rotation.addEntry(mode(entry, "Title screen and pause menu", "Rotation on those two screens.",
                s.rotation, v -> s.rotation = v));
        rotation.addEntry(entry.startBooleanToggle(text("Spin clockwise"), s.clockwise)
                .setDefaultValue(defaults.clockwise)
                .setTooltip(text("Choose No for counter-clockwise."))
                .setSaveConsumer(v -> s.clockwise = v)
                .build());
        rotation.addEntry(speedSlider(entry, s));

        // A drop-down that explains the modes, so the tooltips can stay short.
        var help = entry.startSubCategory(text("What do the rotation modes do?"));
        help.setExpanded(false);
        help.add(entry.startTextDescription(text("Original: drag to turn. It returns to the front.")).build());
        help.add(entry.startTextDescription(text("Auto rotate: spins by itself.")).build());
        help.add(entry.startTextDescription(text("Auto rotate + drag: spins, and you can drag it. "
                + "When released, it rejoins the spin.")).build());
        help.add(entry.startTextDescription(text("Static: always faces the front.")).build());
        rotation.addEntry(help.build());

        ConfigCategory display = builder.getOrCreateCategory(text("Display"));
        display.addEntry(toggle(entry, "Title screen skin", "Show your skin on the title screen.",
                s.titlePreview, v -> s.titlePreview = v));
        display.addEntry(toggle(entry, "Pause menu skin", "Show your skin in the pause menu.",
                s.pausePreview, v -> s.pausePreview = v));
        display.addEntry(toggle(entry, "Darker background", "Dim the SkinSatchel menus.",
                s.darkBackground, v -> s.darkBackground = v));
        return builder.build();
    }

    /** Slow, Normal and Fast. The knob locks to the left, middle or right. */
    private static AbstractConfigListEntry<?> speedSlider(ConfigEntryBuilder entry, Settings s) {
        String[] names = {"Slow", "Normal", "Fast"};
        AbstractConfigListEntry<?>[] built = new AbstractConfigListEntry<?>[1];
        built[0] = entry.startIntSlider(text("Spin speed"), (s.speed - 1) * 100, 0, 200)
                .setDefaultValue(100)
                .setTextGetter(v -> {
                    int step = Math.round(v / 100f);
                    if (built[0] != null) snap(built[0], step / 2.0);
                    return text(names[step]);
                })
                .setTooltip(text("How fast skins spin."))
                .setSaveConsumer(v -> s.speed = Math.round(v / 100f) + 1)
                .build();
        return built[0];
    }

    /** Moves the knob to an exact stop. Uses the vanilla slider's position field. */
    private static void snap(AbstractConfigListEntry<?> row, double position) {
        for (Object child : row.children()) {
            if (child instanceof AbstractSliderButton slider) {
                try {
                    Field value = AbstractSliderButton.class.getDeclaredField("value");
                    value.setAccessible(true);
                    value.setDouble(slider, position);
                } catch (ReflectiveOperationException | RuntimeException e) {
                    System.err.println("[SkinSatchel] Slider cannot snap: " + e);
                }
            }
        }
    }

    private static Component text(String value) {
        return Component.literal(value);
    }

    private static AbstractConfigListEntry<?> mode(ConfigEntryBuilder entry, String name,
            String help, Settings.Rotation value, Consumer<Settings.Rotation> save) {
        return entry.startEnumSelector(text(name), Settings.Rotation.class, value)
                .setDefaultValue(Settings.Rotation.DRAG)
                .setEnumNameProvider(v -> text(((Settings.Rotation) v).label))
                .setTooltip(text(help))
                .setSaveConsumer(save)
                .build();
    }

    private static AbstractConfigListEntry<?> toggle(ConfigEntryBuilder entry, String name,
            String help, boolean value, Consumer<Boolean> save) {
        return entry.startBooleanToggle(text(name), value)
                .setDefaultValue(true)
                .setTooltip(text(help))
                .setSaveConsumer(save)
                .build();
    }
}
