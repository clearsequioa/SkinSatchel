// SPDX-License-Identifier: MPL-2.0
package io.github.skinsatchel.core;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

/** Blocking web calls. Always call off the render thread. */
public final class SkinServices {
    public record Skin(byte[] png, boolean slim) {}

    private static final String MOJANG = "https://api.minecraftservices.com/minecraft/profile";
    private static final String ELY = "skinsystem.ely.by";
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5))
            .followRedirects(HttpClient.Redirect.NORMAL).build();

    private HttpResponse<byte[]> send(HttpRequest.Builder request) throws IOException {
        try {
            return http.send(request.timeout(Duration.ofSeconds(10)).build(), HttpResponse.BodyHandlers.ofByteArray());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException(e);
        }
    }

    private static JsonObject json(HttpResponse<byte[]> r) {
        return JsonParser.parseString(new String(r.body(), StandardCharsets.UTF_8)).getAsJsonObject();
    }

    /** The profile if Mojang accepts the token, empty otherwise. */
    public Optional<JsonObject> mojangProfile(String token) {
        try {
            var r = send(HttpRequest.newBuilder(URI.create(MOJANG)).header("Authorization", "Bearer " + token));
            return r.statusCode() == 200 ? Optional.of(json(r)) : Optional.empty();
        } catch (IOException | RuntimeException e) {
            return Optional.empty();
        }
    }

    public Optional<Skin> mojangSkin(JsonObject profile) throws IOException {
        if (!profile.has("skins")) return Optional.empty();
        for (JsonElement element : profile.getAsJsonArray("skins")) {
            JsonObject s = element.getAsJsonObject();
            if ("ACTIVE".equals(s.get("state").getAsString())) {
                return download(s.get("url").getAsString(), "SLIM".equalsIgnoreCase(s.get("variant").getAsString()));
            }
        }
        return Optional.empty();
    }

    /** HTTPS first, then the plain HTTP address given in Ely.by's docs. */
    private HttpResponse<byte[]> ely(String path) throws IOException {
        try {
            return send(HttpRequest.newBuilder(URI.create("https://" + ELY + path)));
        } catch (IOException e) {
            return send(HttpRequest.newBuilder(URI.create("http://" + ELY + path)));
        }
    }

    public boolean elyIdMatches(String name, UUID id) {
        try {
            var r = ely("/profile/" + safe(name));
            return r.statusCode() == 200
                    && json(r).get("id").getAsString().replace("-", "").equalsIgnoreCase(id.toString().replace("-", ""));
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    public Optional<Skin> elySkin(String name) throws IOException {
        var r = ely("/textures/" + safe(name));
        if (r.statusCode() != 200 || !json(r).has("SKIN")) return Optional.empty();
        JsonObject s = json(r).getAsJsonObject("SKIN");
        boolean slim = s.has("metadata") && s.getAsJsonObject("metadata").has("model")
                && "slim".equals(s.getAsJsonObject("metadata").get("model").getAsString());
        return download(s.get("url").getAsString(), slim);
    }

    public Optional<Skin> mojangByName(String name) throws IOException {
        var r = send(HttpRequest.newBuilder(URI.create("https://api.mojang.com/users/profiles/minecraft/" + safe(name))));
        return r.statusCode() == 200 ? mojangById(json(r).get("id").getAsString()) : Optional.empty();
    }

    public Optional<Skin> mojangById(String uuid) throws IOException {
        String id = uuid.replace("-", "");
        if (!id.matches("[0-9a-fA-F]{32}")) throw new IOException("That is not a UUID");
        var r = send(HttpRequest.newBuilder(URI.create("https://sessionserver.mojang.com/session/minecraft/profile/" + id)));
        if (r.statusCode() != 200) return Optional.empty();
        String value = json(r).getAsJsonArray("properties").get(0).getAsJsonObject().get("value").getAsString();
        JsonObject textures = JsonParser.parseString(new String(java.util.Base64.getDecoder().decode(value), StandardCharsets.UTF_8))
                .getAsJsonObject().getAsJsonObject("textures");
        if (!textures.has("SKIN")) return Optional.empty();
        JsonObject s = textures.getAsJsonObject("SKIN");
        boolean slim = s.has("metadata") && "slim".equals(s.getAsJsonObject("metadata").get("model").getAsString());
        return download(s.get("url").getAsString(), slim);
    }

    /** A direct link to a PNG that the player typed. HTTPS only, and never reads more than a skin's worth. */
    public byte[] fromUrl(String address) throws IOException {
        if (!address.startsWith("https://")) throw new IOException("Use an https:// link");
        try {
            var request = HttpRequest.newBuilder(URI.create(address)).timeout(Duration.ofSeconds(10)).build();
            var r = http.send(request, HttpResponse.BodyHandlers.ofInputStream());
            try (var in = r.body()) {
                byte[] png = in.readNBytes(65537);
                if (r.statusCode() != 200 || !SkinCache.isSkin(png)) throw new IOException("No 64x64 skin at that link");
                return png;
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException(e);
        } catch (IllegalArgumentException e) {
            throw new IOException("That link is not valid");
        }
    }

    private static String safe(String name) throws IOException {
        if (!name.matches("[A-Za-z0-9_.-]{1,32}")) throw new IOException("Unsupported username");
        return name;
    }

    public static boolean trusted(URI url) {
        String host = url.getHost();
        return host != null && ("http".equals(url.getScheme()) || "https".equals(url.getScheme()))
                && (host.equals("ely.by") || host.endsWith(".ely.by") || host.equals("textures.minecraft.net"));
    }

    private Optional<Skin> download(String address, boolean slim) throws IOException {
        URI url = URI.create(address);
        if (!trusted(url)) throw new IOException("Untrusted skin host");
        var r = send(HttpRequest.newBuilder(url));
        return r.statusCode() == 200 && SkinCache.isSkin(r.body()) ? Optional.of(new Skin(r.body(), slim)) : Optional.empty();
    }

    public void mojangUpload(String token, byte[] png, boolean slim) throws IOException {
        String boundary = "satchel" + UUID.randomUUID();
        var body = new ByteArrayOutputStream();
        body.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"variant\"\r\n\r\n"
                + (slim ? "slim" : "classic") + "\r\n--" + boundary
                + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"skin.png\"\r\nContent-Type: image/png\r\n\r\n")
                .getBytes(StandardCharsets.UTF_8));
        body.write(png);
        body.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
        var r = send(HttpRequest.newBuilder(URI.create(MOJANG + "/skins"))
                .header("Authorization", "Bearer " + token)
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray())));
        if (r.statusCode() / 100 != 2) throw new IOException("Mojang refused the upload (" + r.statusCode() + ")");
    }
}
