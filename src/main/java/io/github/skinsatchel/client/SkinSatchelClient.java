// SPDX-License-Identifier: MPL-2.0
package io.github.skinsatchel.client;

import com.mojang.blaze3d.platform.NativeImage;
import io.github.skinsatchel.core.Account;
import io.github.skinsatchel.core.Settings;
import io.github.skinsatchel.core.SkinCache;
import io.github.skinsatchel.core.SkinServices;
import io.github.skinsatchel.core.Turntable;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.core.ClientAsset;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

public class SkinSatchelClient implements ClientModInitializer {
    public static SkinSatchelClient INSTANCE;
    public final SkinServices services = new SkinServices();
    public SkinCache cache;
    public Path dir;
    public volatile Account account = Account.UNKNOWN;
    public volatile SkinCache.Entry active;
    public volatile String status = "";
    /** Bumped whenever screens should redraw. */
    public volatile int version;
    private Account override;
    public Settings settings;
    private final Map<String, Identifier> textures = new HashMap<>();

    @Override
    public void onInitializeClient() {
        INSTANCE = this;
        dir = FabricLoader.getInstance().getConfigDir().resolve("skinsatchel");
        settings = Settings.load(dir.resolve("settings.json"));
        try {
            cache = new SkinCache(dir.resolve("cache"));
            Path saved = dir.resolve("account.txt");
            if (Files.exists(saved)) override = Account.valueOf(Files.readString(saved).trim());
        } catch (IOException | IllegalArgumentException e) {
            if (cache == null) throw new IllegalStateException("SkinSatchel cannot open its cache", e);
        }
        ClientLifecycleEvents.CLIENT_STARTED.register(client -> refresh());
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            boolean title = screen instanceof TitleScreen, pause = screen instanceof PauseScreen;
            boolean ours = screen instanceof BoxedScreen;
            if (!title && !pause && !ours) return;
            if ((title && settings.titlePreview) || (pause && settings.pausePreview)) {
                // Just right of the centre button column, with a gap.
                int x = Math.min(width / 2 + (title ? 134 : 122), width - 84), y = height / 4 + 40;
                var preview = new SkinPreview(client, 70, 105, () -> skin(active), () -> settings.rotation, new Turntable());
                preview.setPosition(x + 5, y);
                Screens.getWidgets(screen).add(preview);
                Screens.getWidgets(screen).add(Button.builder(Component.literal("Change skin"),
                        b -> client.gui.setScreen(new SatchelScreen(screen))).bounds(x, y + 110, 80, 20).build());
            }
            SkinPreview.attach(screen);
            if (screen instanceof BoxedScreen boxed) {
                ScreenEvents.afterBackground(screen).register((s, graphics, mouseX, mouseY, delta) -> boxed.drawBoxes(graphics, settings.darkBackground));
            }
        });
    }

    public void saveSettings() {
        try {
            settings.save(dir.resolve("settings.json"));
        } catch (IOException e) {
            status = "Could not save settings";
        }
    }

    private static List<String> jvmArgs() {
        return ManagementFactory.getRuntimeMXBean().getInputArguments();
    }

    /** True when the token may be sent to Mojang. */
    boolean mojangSafe() {
        return jvmArgs().stream().noneMatch(a -> a.contains("authlib-injector"));
    }

    /** Runs a job off the render thread and reports the outcome. */
    public void run(String working, Job job) {
        status = working;
        version++;
        CompletableFuture.runAsync(() -> {
            try {
                status = job.run();
            } catch (Exception e) {
                status = "Failed: " + e.getMessage();
            }
            version++;
        });
    }

    public interface Job { String run() throws Exception; }

    public void refresh() {
        var user = Minecraft.getInstance().getUser();
        String name = user.getName();
        run("Checking account...", () -> {
            account = override != null ? override : Account.detect(jvmArgs(), name, user.getProfileId(),
                    () -> services.mojangProfile(user.getAccessToken()).isPresent(),
                    () -> services.elyIdMatches(name, user.getProfileId()));
            active = cache.recent(name).orElse(null);
            java.util.Optional<SkinServices.Skin> online = java.util.Optional.empty();
            if (account == Account.ELYBY) {
                online = services.elySkin(name);
            } else if (account == Account.MOJANG && mojangSafe()) {
                var profile = services.mojangProfile(user.getAccessToken());
                if (profile.isPresent()) online = services.mojangSkin(profile.get());
            }
            if (online.isEmpty()) return active == null ? "No cached skin yet" : "Using cached skin";
            active = cache.put(online.get().png(), "Current", name, online.get().slim());
            return "Skin fetched and cached";
        });
    }

    public void cycleAccount() {
        Account[] all = Account.values();
        int next = override == null ? 0 : override.ordinal() + 1;
        override = next >= Account.UNKNOWN.ordinal() ? null : all[next];
        try {
            if (override == null) Files.deleteIfExists(dir.resolve("account.txt"));
            else Files.writeString(dir.resolve("account.txt"), override.name());
        } catch (IOException e) {
            status = "Could not save the account choice";
        }
        refresh();
    }

    public String accountLabel() {
        return (override == null ? "Auto: " : "Set: ") + account.label;
    }

    public void wear(SkinCache.Entry entry) {
        var user = Minecraft.getInstance().getUser();
        run("Applying...", () -> {
            byte[] png = cache.read(entry);
            active = cache.put(png, entry.name(), user.getName(), entry.slim());
            if (account == Account.MOJANG && mojangSafe()) {
                services.mojangUpload(user.getAccessToken(), png, entry.slim());
                return "Uploaded to Mojang";
            }
            return account == Account.ELYBY ? "Preview only. Use \"Upload to ely.by\" in Edit to publish" : "Applied on your game";
        });
    }

    /** Call on the render thread only. */
    public PlayerSkin skin(SkinCache.Entry entry) {
        if (entry != null) {
            String key = entry.hash();
            if (textures.containsKey(key)) return skin(key, null, entry.slim());
            try {
                return skin(key, cache.read(entry), entry.slim());
            } catch (IOException ignored) {
                // fall through to the default skin
            }
        }
        return DefaultPlayerSkin.get(Minecraft.getInstance().getUser().getProfileId());
    }

    /** A skin for these bytes; also used for unsaved previews. Render thread only. */
    public PlayerSkin skin(String hash, byte[] png, boolean slim) {
        Identifier id = textures.get(hash);
        if (id == null) {
            try {
                id = Identifier.fromNamespaceAndPath("skinsatchel", "skin/" + hash);
                NativeImage image = NativeImage.read(new ByteArrayInputStream(png));
                Identifier label = id;
                Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(label::toString, image));
                textures.put(hash, id);
            } catch (IOException e) {
                return DefaultPlayerSkin.get(Minecraft.getInstance().getUser().getProfileId());
            }
        }
        return new PlayerSkin(new ClientAsset.DownloadedTexture(id, "local"), null, null,
                slim ? PlayerModelType.SLIM : PlayerModelType.WIDE, true);
    }
}
