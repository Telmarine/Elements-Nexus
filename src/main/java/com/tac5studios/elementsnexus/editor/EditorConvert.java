package com.tac5studios.elementsnexus.editor;

import com.google.gson.JsonObject;
import com.tac5studios.elementsnexus.ElementsNexus;
import com.tac5studios.elementsnexus.ranks.Rank;
import com.tac5studios.elementsnexus.ranks.Ranks;
import com.tac5studios.elementsnexus.storage.Storage;
import net.minecraft.server.MinecraftServer;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * One-time switch to the editor's rank layout, the first time /nexus editor is used:
 * player ranks inherit up the ladder (the rank below), staff ranks never inherit.
 * Nobody gains or loses anything: every node a rank decides is checked before and after,
 * and any difference is written into the rank. A backup is always taken first.
 */
final class EditorConvert {

    private static final String STATE = "editor";
    private static final List<String> WARN = new ArrayList<>();

    private EditorConvert() {}

    /** The old auto-made 'member' rank: removed when it isn't the default, nobody holds it and nothing inherits it. */
    private static void dropStrayMember(List<String> report) {
        if (!Ranks.exists("member") || "member".equals(Ranks.defaultRankName())) return;
        for (String other : Ranks.names()) {
            Rank r = Ranks.rank(other);
            if (r != null && r.inherits.contains("member")) return;
        }
        for (String id : Storage.get().keys(Ranks.USERS)) {
            com.tac5studios.elementsnexus.ranks.UserData u = Storage.get().get(Ranks.USERS, id, com.tac5studios.elementsnexus.ranks.UserData.class);
            if (u != null && "member".equals(u.rank)) return;
        }
        Ranks.deleteRank("member");
        report.add("Removed the unused 'member' rank.");
    }

    static boolean done() {
        JsonObject o = Storage.get().get(STATE, "state", JsonObject.class);
        return o != null && o.has("converted") && o.get("converted").getAsBoolean();
    }

    /** Returns a short report for the owner. */
    static List<String> run(MinecraftServer server) {
        List<String> report = new ArrayList<>();
        WARN.clear();
        EditorBackups.save(server, "before-editor-layout", true);
        dropStrayMember(report);

        List<String> names = new ArrayList<>(Ranks.names());
        Map<String, Rank> before = new HashMap<>();
        for (String n : names) before.put(n, copy(Ranks.rank(n)));

        // Which ranks are staff: anything that decides a staff, admin or owner node as allowed.
        Set<String> staff = new LinkedHashSet<>();
        Set<String> nodes = nodeSet(before);
        for (String n : names) {
            if (n.equals(Ranks.defaultRankName())) continue;
            List<List<String>> layers = layers(n, before);
            for (String node : nodes) {
                NodeCatalog.Node info = NodeCatalog.get(node);
                boolean high = info == null ? node.equals("*") : !info.tier().equals("player");
                if (high && Boolean.TRUE.equals(decide(layers, node))) {
                    staff.add(n);
                    break;
                }
            }
        }

        // Before: what every rank decides today.
        Map<String, Map<String, Object>> was = new HashMap<>();
        for (String n : names) was.put(n, decisions(layers(n, before), nodes));

        // Staff: copy in everything they get through inheritance, then stop inheriting.
        List<String> staffOrder = names.stream().filter(staff::contains)
                .sorted(Comparator.comparingInt(n -> before.get(n).priority)).toList();
        for (String n : staffOrder) {
            Rank r = Ranks.rank(n);
            LinkedHashSet<String> flat = new LinkedHashSet<>();
            for (List<String> layer : layers(n, before)) flat.addAll(layer);
            r.permissions = new ArrayList<>(flat);
            r.inherits = new ArrayList<>();
            r.staff = true;
            r.op = 0;
            boolean admin = false;
            for (String node : nodes) {
                NodeCatalog.Node info = NodeCatalog.get(node);
                if (info != null && (info.tier().equals("admin") || info.tier().equals("owner"))
                        && Boolean.TRUE.equals(decide(List.of(r.permissions), node))) admin = true;
            }
            if (r.permissions.contains("*")) r.op = 4;
            else if (admin) r.op = 3;
            fix(r, n, List.of(r.permissions), was.get(n), nodes);
            Ranks.saveRank(n, r);
        }
        if (!staffOrder.isEmpty()) {
            String top = staffOrder.get(staffOrder.size() - 1);
            Rank r = Ranks.rank(top);
            r.op = 4;
            Ranks.saveRank(top, r);
        }

        // Players: default rank first, then by priority. Each inherits the one below.
        String def = Ranks.defaultRankName();
        List<String> ladder = new ArrayList<>(names.stream().filter(n -> !staff.contains(n))
                .sorted(Comparator.comparingInt((String n) -> n.equals(def) ? Integer.MIN_VALUE : before.get(n).priority)).toList());
        String below = null;
        for (String n : ladder) {
            Rank r = Ranks.rank(n);
            r.staff = false;
            r.op = 0;
            r.inherits = below == null ? new ArrayList<>() : new ArrayList<>(List.of(below));
            Ranks.saveRank(n, r);
            List<List<String>> lower = below == null ? List.of() : layers(below, null);
            fix(r, n, withOwn(r, lower), was.get(n), nodes);
            trim(r, lower, nodes);
            Ranks.saveRank(n, r);
            below = n;
        }

        // Priorities: players first in ladder order, then staff.
        int p = 1;
        for (String n : ladder) setPriority(n, p++);
        for (String n : staffOrder) setPriority(n, p++);

        JsonObject o = new JsonObject();
        o.addProperty("converted", true);
        o.addProperty("at", Instant.now().toString());
        Storage.get().put(STATE, "state", o);
        Ranks.changed();

        report.add("&7Player ladder: &f" + String.join(" > ", ladder));
        report.add("&7Staff ranks: &f" + (staffOrder.isEmpty() ? "none" : String.join(", ", staffOrder)));
        report.addAll(WARN);
        ElementsNexus.LOGGER.info("[Nexus] Ranks moved to the editor layout. Ladder: {}. Staff: {}.", ladder, staffOrder);
        return report;
    }

    // ---------- checks ----------

    /** Every node worth checking: known nodes plus plain nodes the ranks mention. */
    private static Set<String> nodeSet(Map<String, Rank> ranks) {
        Set<String> out = new LinkedHashSet<>();
        for (NodeCatalog.Node n : NodeCatalog.all()) if (!n.number()) out.add(n.node());
        for (Rank r : ranks.values()) {
            for (String e : r.permissions) {
                String p = e.startsWith("-") ? e.substring(1) : e;
                if (p.contains("=") || p.endsWith("*")) continue;
                out.add(p);
            }
        }
        out.add("*");
        return out;
    }

    /** The rank's own list, then the ranks it inherits from, nearest first. */
    private static List<List<String>> layers(String rank, Map<String, Rank> from) {
        List<List<String>> out = new ArrayList<>();
        java.util.ArrayDeque<String> todo = new java.util.ArrayDeque<>(List.of(rank));
        Set<String> seen = new java.util.HashSet<>();
        while (!todo.isEmpty()) {
            String n = todo.poll();
            if (!seen.add(n)) continue;
            Rank r = from != null ? from.get(n) : Ranks.rank(n);
            if (r == null) continue;
            out.add(List.copyOf(r.permissions));
            todo.addAll(r.inherits);
        }
        return out;
    }

    private static List<List<String>> withOwn(Rank r, List<List<String>> lower) {
        List<List<String>> out = new ArrayList<>();
        out.add(r.permissions);
        out.addAll(lower);
        return out;
    }

    private static Boolean decide(List<List<String>> layers, String node) {
        for (List<String> l : layers) {
            Boolean v = Ranks.match(l, node);
            if (v != null) return v;
        }
        return null;
    }

    private static String value(List<List<String>> layers, String node) {
        String key = node + "=";
        for (List<String> l : layers) for (String e : l) if (e.startsWith(key)) return e.substring(key.length());
        return null;
    }

    private static int homes(List<List<String>> layers) {
        int best = -1;
        String pre = NodeCatalog.homePrefix();
        for (List<String> l : layers) {
            for (String e : l) {
                if (!e.startsWith(pre)) continue;
                String v = e.substring(pre.length());
                if (v.equals("unlimited") || v.equals("*")) return Integer.MAX_VALUE;
                try {
                    best = Math.max(best, Integer.parseInt(v));
                } catch (NumberFormatException ignored) {
                }
            }
        }
        return best;
    }

    private static Map<String, Object> decisions(List<List<String>> layers, Set<String> nodes) {
        Map<String, Object> out = new HashMap<>();
        for (String n : nodes) out.put(n, decide(layers, n));
        for (List<String> l : layers) {
            for (String e : l) {
                int eq = e.indexOf('=');
                if (eq > 0 && !e.startsWith("-")) out.putIfAbsent("=" + e.substring(0, eq), value(layers, e.substring(0, eq)));
            }
        }
        out.put("#homes", homes(layers));
        return out;
    }

    /** Add entries so the rank decides exactly what it did before. */
    private static void fix(Rank r, String name, List<List<String>> after, Map<String, Object> before, Set<String> nodes) {
        List<List<String>> now = new ArrayList<>(after);
        now.set(0, r.permissions);
        for (String n : nodes) {
            Object b = before.get(n);
            if (Objects.equals(b, decide(now, n))) continue;
            if (b != null) r.permissions.add((Boolean) b ? n : "-" + n);
            else {
                NodeCatalog.Node info = NodeCatalog.get(n);
                boolean def = info != null && Boolean.TRUE.equals(info.def());
                r.permissions.add(def ? n : "-" + n);
            }
        }
        for (Map.Entry<String, Object> e : before.entrySet()) {
            if (!e.getKey().startsWith("=")) continue;
            String node = e.getKey().substring(1);
            Object b = e.getValue();
            if (Objects.equals(b, value(now, node))) continue;
            r.permissions.removeIf(x -> x.startsWith(node + "="));
            if (b != null) {
                r.permissions.add(0, node + "=" + b);
            } else {
                NodeCatalog.Node info = NodeCatalog.get(node);
                if (info != null && info.def() instanceof Integer d) r.permissions.add(0, node + "=" + d);
                else WARN.add("&e" + name + " now gets " + node + " from the rank below (it had no value before). Check it in the editor.");
            }
        }
    }

    /** Drop entries the rank below already gives, one at a time, as long as nothing changes. */
    private static void trim(Rank r, List<List<String>> lower, Set<String> nodes) {
        Map<String, Object> target = decisions(withOwn(r, lower), nodes);
        for (String e : new ArrayList<>(r.permissions)) {
            r.permissions.remove(e);
            if (!decisions(withOwn(r, lower), nodes).equals(target)) r.permissions.add(e);
        }
        // Keep only the highest home limit, and only if it raises the one below.
        String pre = NodeCatalog.homePrefix();
        int mine = homes(List.of(r.permissions));
        int theirs = homes(lower);
        r.permissions.removeIf(x -> x.startsWith(pre));
        if (mine > theirs && mine >= 0) r.permissions.add(mine == Integer.MAX_VALUE ? pre + "unlimited" : pre + mine);
    }

    private static void setPriority(String n, int p) {
        Rank r = Ranks.rank(n);
        if (r.priority == p) return;
        r.priority = p;
        Ranks.saveRank(n, r);
    }

    private static Rank copy(Rank r) {
        Rank c = new Rank();
        c.prefix = r.prefix;
        c.color = r.color;
        c.chatColor = r.chatColor;
        c.priority = r.priority;
        c.inherits = new ArrayList<>(r.inherits);
        c.permissions = new ArrayList<>(r.permissions);
        c.onPromote = new ArrayList<>(r.onPromote);
        c.announce = r.announce;
        c.isDefault = r.isDefault;
        c.staff = r.staff;
        c.op = r.op;
        return c;
    }
}
