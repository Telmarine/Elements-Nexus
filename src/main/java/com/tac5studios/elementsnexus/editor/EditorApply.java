package com.tac5studios.elementsnexus.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;
import com.tac5studios.elementsnexus.ElementsNexus;
import com.tac5studios.elementsnexus.config.Features;
import com.tac5studios.elementsnexus.discord.Discord;
import com.tac5studios.elementsnexus.moderation.StaffLog;
import com.tac5studios.elementsnexus.ranks.Rank;
import com.tac5studios.elementsnexus.ranks.Ranks;
import com.tac5studios.elementsnexus.ranks.UserData;
import com.tac5studios.elementsnexus.storage.Storage;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Applies a Save from the editor. Only what was changed on the page is applied, on top of the
 * ranks as they are now, so anything changed in game while the page was open is kept.
 * A node changed both in game and on the page keeps the in-game value and is reported.
 */
final class EditorApply {

    private EditorApply() {}

    static List<String> apply(MinecraftServer server, JsonObject sent, JsonObject result, String by) {
        List<String> out = new ArrayList<>();
        List<String> notes = new ArrayList<>();
        if (!result.has("v") || result.get("v").getAsInt() != 1) {
            out.add("&cThe editor page and this Nexus don't match. Nothing was changed.");
            return out;
        }
        if (Features.on("editor", "backups")) EditorBackups.save(server, "editor", false);

        Map<String, JsonObject> before = byId(sent.getAsJsonArray("ranks"));
        Map<String, JsonObject> after = byId(result.getAsJsonArray("ranks"));
        Map<String, String> keyOf = new HashMap<>(); // page id -> store key
        int changes = 0;

        // Deleted on the page
        for (String id : before.keySet()) {
            if (after.containsKey(id) || !Ranks.exists(id)) continue;
            clearUsers(id);
            Ranks.deleteRank(id);
            notes.add("deleted " + id);
            changes++;
        }

        // Kept or created
        for (Map.Entry<String, JsonObject> e : after.entrySet()) {
            String id = e.getKey();
            JsonObject now = e.getValue();
            JsonObject was = before.get(id);
            boolean staff = "staff".equals(str(now, "kind"));
            int op = staff ? Math.max(0, Math.min(4, now.get("op").getAsInt())) : 0;
            String tier = !staff ? "player" : op >= 4 ? "owner" : op >= 3 ? "admin" : "staff";

            if (was == null) { // new rank
                String key = freeKey(RankModel.key(str(now, "name")));
                Rank r = new Rank();
                r.color = RankModel.code(str(now, "color"));
                r.prefix = r.color + "[" + str(now, "name") + "] ";
                r.staff = staff;
                r.op = op;
                RankModel m = new RankModel();
                copyNodes(now, m, tier, notes, key);
                r.permissions = m.toList();
                Ranks.saveRank(key, r);
                keyOf.put(id, key);
                notes.add("created " + key);
                changes++;
                continue;
            }
            if (!Ranks.exists(id)) {
                notes.add(id + " was deleted in game while the editor was open, so its changes were skipped");
                continue;
            }
            Rank r = Ranks.rank(id);
            String key = id;

            if (!Objects.equals(str(now, "color"), str(was, "color"))) {
                String code = RankModel.code(str(now, "color"));
                r.prefix = r.prefix.replace(r.color, code);
                r.color = code;
                changes++;
            }
            if (!Objects.equals(str(now, "kind"), str(was, "kind")) || now.get("op").getAsInt() != was.get("op").getAsInt()) {
                r.staff = staff;
                r.op = op;
                if (staff) r.inherits = new ArrayList<>();
                changes++;
            }

            // Node changes, one by one
            RankModel cur = RankModel.of(r);
            JsonObject np = now.getAsJsonObject("perms"), wp = was.getAsJsonObject("perms");
            Set<String> keys = new LinkedHashSet<>(np.keySet());
            keys.addAll(wp.keySet());
            for (String node : keys) {
                Boolean a = np.has(node) ? np.get(node).getAsBoolean() : null;
                Boolean b = wp.has(node) ? wp.get(node).getAsBoolean() : null;
                if (Objects.equals(a, b)) continue;
                if (!Objects.equals(cur.perms.get(node), b)) {
                    notes.add(node + " on " + id + " was changed in game too; kept the in-game setting");
                    continue;
                }
                if (Boolean.TRUE.equals(a) && refused(node, tier)) {
                    notes.add(node + " can't be given to " + id + " (" + tier + " tier); skipped");
                    continue;
                }
                if (a == null) cur.perms.remove(node);
                else cur.perms.put(node, a);
                changes++;
            }
            JsonObject nn = now.getAsJsonObject("numbers"), wn = was.getAsJsonObject("numbers");
            keys = new LinkedHashSet<>(nn.keySet());
            keys.addAll(wn.keySet());
            for (String node : keys) {
                Integer a = nn.has(node) ? nn.get(node).getAsInt() : null;
                Integer b = wn.has(node) ? wn.get(node).getAsInt() : null;
                if (Objects.equals(a, b)) continue;
                if (!Objects.equals(cur.numbers.get(node), b)) {
                    notes.add(node + " on " + id + " was changed in game too; kept the in-game value");
                    continue;
                }
                if (a != null && refused(node, tier)) {
                    notes.add(node + " can't be given to " + id + " (" + tier + " tier); skipped");
                    continue;
                }
                if (a == null) cur.numbers.remove(node);
                else cur.numbers.put(node, Math.max(0, a));
                changes++;
            }
            // A tier change can make nodes the rank already had off limits
            cur.perms.entrySet().removeIf(x -> {
                boolean drop = x.getValue() && refused(x.getKey(), tier);
                if (drop) notes.add(x.getKey() + " removed from " + id + " (not allowed at " + tier + " tier)");
                return drop;
            });
            r.permissions = cur.toList();
            Ranks.saveRank(id, r);

            // Rename last, so everything above lands on the old key first
            String wanted = RankModel.key(str(now, "name"));
            if (!wanted.equals(id)) {
                if (Ranks.exists(wanted)) notes.add("couldn't rename " + id + " to " + wanted + " (that name is taken)");
                else {
                    rename(id, wanted);
                    key = wanted;
                    notes.add("renamed " + id + " to " + wanted);
                    changes++;
                }
            }
            keyOf.put(id, key);
        }

        // Ladder and priorities, in the page's order (ranks made in game meanwhile go on top)
        List<String> players = new ArrayList<>(), staff = new ArrayList<>();
        for (Map.Entry<String, JsonObject> e : after.entrySet()) {
            String key = keyOf.get(e.getKey());
            if (key == null || !Ranks.exists(key)) continue;
            (Ranks.rank(key).staff ? staff : players).add(key);
        }
        for (String n : Ranks.names()) {
            if (players.contains(n) || staff.contains(n)) continue;
            (Ranks.rank(n).staff ? staff : players).add(n);
        }
        if (!orderOf(sent).equals(orderOf(result))) changes++;
        layout(players, staff);

        // Players
        Map<String, JsonObject> pBefore = byPlayer(sent.getAsJsonArray("players"));
        for (JsonElement el : result.getAsJsonArray("players")) {
            JsonObject p = el.getAsJsonObject();
            JsonObject was = pBefore.get(playerKey(p));
            String rank = str(p, "rank");
            if (was != null && Objects.equals(rank, str(was, "rank"))) continue;
            UUID uuid = resolve(server, p);
            if (uuid == null) {
                notes.add("couldn't find a player called " + str(p, "name"));
                continue;
            }
            String key = rank.isEmpty() ? "" : keyOf.getOrDefault(rank, rank);
            if (!key.isEmpty() && !Ranks.exists(key)) {
                notes.add("rank for " + str(p, "name") + " no longer exists; skipped");
                continue;
            }
            UserData u = Ranks.user(uuid);
            if (u.name == null || u.name.isEmpty()) u.name = str(p, "name");
            u.rank = key;
            Ranks.saveUser(uuid, u);
            changes++;
        }

        if (Ranks.defaultRankName() == null && !players.isEmpty()) Ranks.setDefault(players.getFirst());
        Ranks.changed();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) server.getCommands().sendCommands(p);

        String summary = changes + " change(s)" + (notes.isEmpty() ? "" : ": " + String.join("; ", notes));
        StaffLog.add(server.createCommandSourceStack(), "editor save", null, by, summary, null);
        Discord.staffNotice("**Ranks edited in the web editor** by " + by + " - " + changes + " change(s)");
        ElementsNexus.LOGGER.info("[Nexus] Editor save by {}: {}", by, summary);

        out.add("&aEditor changes applied: " + changes + " change(s).");
        for (String n : notes) out.add("&7- " + n);
        return out;
    }

    // ---------- helpers ----------

    /** Player ranks inherit the one below; staff never inherit. Priorities follow the order. */
    private static void layout(List<String> players, List<String> staff) {
        int p = 1;
        String below = null;
        for (String n : players) {
            Rank r = Ranks.rank(n);
            r.staff = false;
            r.op = 0;
            r.inherits = below == null ? new ArrayList<>() : new ArrayList<>(List.of(below));
            r.priority = p++;
            Ranks.saveRank(n, r);
            below = n;
        }
        for (String n : staff) {
            Rank r = Ranks.rank(n);
            r.inherits = new ArrayList<>();
            r.priority = p++;
            Ranks.saveRank(n, r);
        }
    }

    private static void copyNodes(JsonObject now, RankModel m, String tier, List<String> notes, String key) {
        for (Map.Entry<String, JsonElement> e : now.getAsJsonObject("perms").entrySet()) {
            boolean v = e.getValue().getAsBoolean();
            if (v && refused(e.getKey(), tier)) {
                notes.add(e.getKey() + " can't be given to " + key + " (" + tier + " tier); skipped");
                continue;
            }
            m.perms.put(e.getKey(), v);
        }
        for (Map.Entry<String, JsonElement> e : now.getAsJsonObject("numbers").entrySet()) {
            if (refused(e.getKey(), tier)) continue;
            m.numbers.put(e.getKey(), Math.max(0, e.getValue().getAsInt()));
        }
    }

    /** Unknown nodes are allowed only for owner ranks. */
    private static boolean refused(String node, String tier) {
        NodeCatalog.Node n = NodeCatalog.get(node);
        return !NodeCatalog.allowed(tier, n == null ? "owner" : n.tier());
    }

    private static void rename(String from, String to) {
        Rank r = Ranks.rank(from);
        boolean def = r.isDefault;
        Ranks.deleteRank(from); // also drops it from other ranks' inherit lists
        Ranks.saveRank(to, r);
        if (def) Ranks.setDefault(to);
        for (String key : Storage.get().keys(Ranks.USERS)) {
            UserData u = Storage.get().get(Ranks.USERS, key, UserData.class);
            if (u != null && from.equals(u.rank)) {
                u.rank = to;
                Storage.get().put(Ranks.USERS, key, u);
            }
        }
    }

    private static void clearUsers(String rank) {
        for (String key : Storage.get().keys(Ranks.USERS)) {
            UserData u = Storage.get().get(Ranks.USERS, key, UserData.class);
            if (u != null && rank.equals(u.rank)) {
                u.rank = "";
                Storage.get().put(Ranks.USERS, key, u);
            }
        }
    }

    private static String freeKey(String base) {
        String k = base;
        int i = 2;
        while (Ranks.exists(k)) k = base + "_" + i++;
        return k;
    }

    private static UUID resolve(MinecraftServer server, JsonObject p) {
        String uuid = str(p, "uuid").replace("-", "");
        if (uuid.matches("[0-9a-fA-F]{32}")) {
            return UUID.fromString(uuid.replaceFirst("(\\w{8})(\\w{4})(\\w{4})(\\w{4})(\\w{12})", "$1-$2-$3-$4-$5"));
        }
        String name = str(p, "name");
        if (name.isEmpty()) return null;
        ServerPlayer online = server.getPlayerList().getPlayerByName(name);
        if (online != null) return online.getUUID();
        for (String key : Storage.get().keys(Ranks.USERS)) {
            UserData u = Storage.get().get(Ranks.USERS, key, UserData.class);
            if (u != null && name.equalsIgnoreCase(u.name)) return UUID.fromString(key);
        }
        Optional<GameProfile> prof = server.getProfileCache() == null ? Optional.empty() : server.getProfileCache().get(name);
        return prof.map(GameProfile::getId).orElse(null);
    }

    private static Map<String, JsonObject> byId(JsonArray a) {
        Map<String, JsonObject> m = new LinkedHashMap<>();
        if (a != null) for (JsonElement e : a) m.put(str(e.getAsJsonObject(), "id"), e.getAsJsonObject());
        return m;
    }

    private static Map<String, JsonObject> byPlayer(JsonArray a) {
        Map<String, JsonObject> m = new HashMap<>();
        if (a != null) for (JsonElement e : a) m.put(playerKey(e.getAsJsonObject()), e.getAsJsonObject());
        return m;
    }

    private static String playerKey(JsonObject p) {
        return str(p, "uuid").toLowerCase(Locale.ROOT) + "|" + str(p, "name").toLowerCase(Locale.ROOT);
    }

    private static List<String> orderOf(JsonObject data) {
        List<String> out = new ArrayList<>();
        for (JsonElement e : data.getAsJsonArray("ranks")) out.add(str(e.getAsJsonObject(), "id"));
        return out;
    }

    private static String str(JsonObject o, String k) {
        return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : "";
    }
}
