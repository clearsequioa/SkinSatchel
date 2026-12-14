// SPDX-License-Identifier: MPL-2.0
package io.github.skinsatchel.client;

import io.github.skinsatchel.core.Account;
import io.github.skinsatchel.core.SkinCache;
import io.github.skinsatchel.core.SkinServices;
import io.github.skinsatchel.core.Turntable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** Add or edit one skin. Nothing is written to the cache until Save. */
public class EditScreen extends BoxedScreen {
    private static final String ELY_UPLOAD = "https://ely.by/skins/add";

    private enum Source {
        FILE("PNG file", "Full path, or drop a file here"),
        MOJANG("Username", "Minecraft (Mojang) username"),
        ELY("Ely.by username", "Ely.by nickname"),
        URL("URL", "https:// link to a PNG"),
        UUID("UUID", "Mojang player UUID");
        final String label, hint;
        Source(String label, String hint) { this.label = label; this.hint = hint; }
    }

    private final SkinCache.Entry original;
    private final Turntable turn = new Turntable();
    private Source type = Source.FILE;
    private String name, source = "";
    private boolean slim;
    private volatile byte[] png;
    private volatile Boolean loadedSlim;
    private volatile int request;
    private int seen, wait = -1;

    public EditScreen(Screen parent, SkinCache.Entry entry) {
        super(entry == null ? "Add skin" : "Edit skin", parent);
        this.original = entry;
        this.name = entry == null ? "New skin" : entry.name();
        this.slim = entry != null && entry.slim();
        if (entry != null) {
            try {
                png = SkinSatchelClient.INSTANCE.cache.read(entry);
            } catch (IOException e) {
                SkinSatchelClient.INSTANCE.status = "Could not read that skin";
            }
        }
    }

    @Override
    protected void init() {
        super.init();
        seen = mod.version;
        int left = width / 2 - 60;
        labelAt(title.getString(), 12, 12);
        var preview = new SkinPreview(minecraft, 90, 140, () -> {
            byte[] shown = png;
            return shown == null ? mod.skin(null) : mod.skin(SkinCache.hash(shown), shown, slim);
        }, () -> mod.settings.menuRotation, turn);
        preview.setPosition(width / 2 - 170, height / 2 - 85);
        addRenderableWidget(preview);

        labelAt("Name", left + 5, 28);
        box("Name", left, 43, name, v -> name = v);
        button("Source: " + type.label, left, 68, 220, () -> {
            type = Source.values()[(type.ordinal() + 1) % Source.values().length];
            source = "";
            request++;
            wait = -1;
            rebuildWidgets();
        });
        labelAt(type.hint, left + 5, 94);
        box(type.hint, left, 109, source, v -> {
            source = v;
            request++;
            wait = 20; // load one second after typing stops
        });
        button(slim ? "Model: Slim" : "Model: Classic", left, 134, 108, () -> {
            slim = !slim;
            rebuildWidgets();
        });
        button("Load", left + 112, 134, 108, this::load);
        // The button follows the detected account type.
        if (mod.account == Account.ELYBY) {
            button("Upload to ely.by", left, 158, 108, this::upload);
            button("Refresh ely.by", left + 112, 158, 108, mod::refresh);
        } else if (mod.account == Account.MOJANG) {
            button("Upload to Mojang", left, 158, 220, this::uploadMojang);
        } else {
            button("Use offline", left, 158, 220, this::useOffline);
        }
        label(mod.status, width / 2, height - 46);
        button("Save", width / 2 - 102, height - 28, 100, this::save);
        button("Cancel", width / 2 + 2, height - 28, 100, this::onClose);
    }

    private void box(String text, int x, int y, String value, java.util.function.Consumer<String> change) {
        var box = new EditBox(font, x, y, 220, 20, Component.literal(text));
        box.setMaxLength(512);
        box.setValue(value);
        box.setResponder(change);
        addRenderableWidget(box);
    }

    private void load() {
        wait = -1;
        String from = source.trim().replace("\"", "");
        if (from.isEmpty()) return;
        Source kind = type;
        int mine = ++request;
        mod.run("Loading...", () -> {
            byte[] bytes;
            Boolean model = null;
            if (kind == Source.FILE) {
                Path file = Path.of(from);
                if (!Files.isRegularFile(file)) throw new IOException("File not found");
                if (Files.size(file) > 65536) throw new IOException("File is too large for a skin");
                bytes = Files.readAllBytes(file);
                if (!SkinCache.isSkin(bytes)) throw new IOException("Not a 64x64 skin PNG");
            } else if (kind == Source.URL) {
                bytes = mod.services.fromUrl(from);
            } else {
                var found = switch (kind) {
                    case MOJANG -> mod.services.mojangByName(from);
                    case UUID -> mod.services.mojangById(from);
                    default -> mod.services.elySkin(from);
                };
                SkinServices.Skin skin = found.orElseThrow(() -> new IOException("No skin found"));
                bytes = skin.png();
                model = skin.slim();
            }
            if (mine != request) return mod.status; // the player has typed something newer
            png = bytes;
            loadedSlim = model;
            return "Preview loaded. Press Save to keep it";
        });
    }

    /** Writes the previewed skin to the cache, replacing the one being edited. */
    private SkinCache.Entry store(byte[] bytes) throws IOException {
        String user = Minecraft.getInstance().getUser().getName();
        var saved = mod.cache.put(bytes, name, user, slim);
        if (original != null && !original.hash().equals(saved.hash())) mod.cache.remove(original.hash());
        if (original != null && mod.active != null && mod.active.hash().equals(original.hash())) mod.active = saved;
        return saved;
    }

    private void save() {
        byte[] bytes = png;
        if (bytes != null) {
            try {
                store(bytes);
            } catch (IOException e) {
                report("Failed: " + e.getMessage());
                return;
            }
        }
        onClose();
    }

    private void report(String message) {
        mod.status = message;
        mod.version++;
    }

    private void uploadMojang() {
        byte[] bytes = png;
        boolean model = slim;
        if (bytes == null) {
            report("Load a skin first");
            return;
        }
        if (!mod.mojangSafe()) {
            report("This launcher redirects sign-in, so nothing was sent");
            return;
        }
        String token = Minecraft.getInstance().getUser().getAccessToken();
        mod.run("Uploading to Mojang...", () -> {
            mod.services.mojangUpload(token, bytes, model);
            mod.active = store(bytes);
            return "Uploaded to Mojang";
        });
    }

    private void useOffline() {
        byte[] bytes = png;
        if (bytes == null) {
            report("Load a skin first");
            return;
        }
        try {
            mod.active = store(bytes);
            report("Saved. Only you can see this skin");
        } catch (IOException e) {
            report("Failed: " + e.getMessage());
        }
    }

    /** Puts the PNG somewhere easy to pick, then shows Minecraft's own "open this link?" screen. */
    private void upload() {
        byte[] bytes = png;
        if (bytes != null) {
            try {
                Path out = mod.dir.resolve("upload").resolve("skin.png");
                Files.createDirectories(out.getParent());
                Files.write(out, bytes);
                mod.status = "Choose config/skinsatchel/upload/skin.png on the site";
            } catch (IOException e) {
                mod.status = "Could not export the skin";
            }
            mod.version++;
        }
        ConfirmLinkScreen.confirmLinkNow(this, URI.create(ELY_UPLOAD), true);
    }

    @Override
    public void onFilesDrop(List<Path> files) {
        if (files.isEmpty()) return;
        type = Source.FILE;
        source = files.getFirst().toString();
        rebuildWidgets();
        load();
    }

    @Override
    public void tick() {
        if (wait > 0 && --wait == 0 && source.trim().length() >= 3) load();
        if (loadedSlim != null) {
            slim = loadedSlim;
            loadedSlim = null;
            rebuildWidgets();
        }
        if (seen != mod.version) rebuildWidgets();
    }
}
