// SPDX-License-Identifier: MPL-2.0
package io.github.skinsatchel.core;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.BooleanSupplier;

/** The account gate. Order matters: the session token is only sent to Mojang when nothing redirects authentication. */
public enum Account {
    MOJANG("Mojang account"), ELYBY("Ely.by account"), OFFLINE("Offline account"), UNKNOWN("Unverified account");

    public final String label;
    Account(String label) { this.label = label; }

    public static UUID offlineId(String name) {
        return UUID.nameUUIDFromBytes(("OfflinePlayer:" + name).getBytes(StandardCharsets.UTF_8));
    }

    /**
     * @param mojangAccepts true only if Mojang accepted the session token
     * @param elyIdMatches  true only if Ely.by's profile for this name has the same UUID
     */
    public static Account detect(List<String> jvmArgs, String name, UUID id,
                                 BooleanSupplier mojangAccepts, BooleanSupplier elyIdMatches) {
        for (String raw : jvmArgs) {
            String arg = raw.toLowerCase(Locale.ROOT);
            if (arg.startsWith("-javaagent:") && arg.contains("authlib-injector")) {
                String target = arg.substring(arg.lastIndexOf('=') + 1);
                return target.matches("(https?://)?([a-z0-9-]+\\.)*ely\\.by(/.*)?") ? ELYBY : UNKNOWN;
            }
        }
        if (offlineId(name).equals(id)) return OFFLINE;
        if (mojangAccepts.getAsBoolean()) return MOJANG;
        if (elyIdMatches.getAsBoolean()) return ELYBY;
        return UNKNOWN;
    }
}
