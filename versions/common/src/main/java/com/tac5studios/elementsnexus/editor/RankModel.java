package com.tac5studios.elementsnexus.editor;

import com.tac5studios.elementsnexus.ranks.Rank;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A rank the way the editor sees it: yes/no nodes, number nodes, and everything else ("extras")
 * that the editor doesn't show but must keep (wildcards, unknown nodes, text values).
 */
final class RankModel {

    final Map<String, Boolean> perms = new LinkedHashMap<>();
    final Map<String, Integer> numbers = new LinkedHashMap<>();
    final List<String> extras = new ArrayList<>();

    private static final String[] LEGACY = {
            "000000", "0000AA", "00AA00", "00AAAA", "AA0000", "AA00AA", "FFAA00", "AAAAAA",
            "555555", "5555FF", "55FF55", "55FFFF", "FF5555", "FF55FF", "FFFF55", "FFFFFF"};
    private static final Pattern HEX = Pattern.compile("&#([0-9a-fA-F]{6})");
    private static final Pattern CODE = Pattern.compile("&([0-9a-fA-F])");

    /** Split a rank's node list. */
    static RankModel of(Rank r) {
        RankModel m = new RankModel();
        String home = NodeCatalog.homePrefix();
        for (String e : r.permissions) {
            boolean deny = e.startsWith("-");
            String p = deny ? e.substring(1) : e;
            int eq = p.indexOf('=');
            if (eq > 0) {
                String k = p.substring(0, eq);
                NodeCatalog.Node n = NodeCatalog.get(k);
                Integer v = n != null && n.number() ? parseInt(p.substring(eq + 1)) : null;
                if (v != null && !deny) m.numbers.put(k, v);
                else m.extras.add(e);
                continue;
            }
            if (p.startsWith(home) && !deny) {
                Integer v = parseInt(p.substring(home.length()));
                if (v != null) {
                    m.numbers.merge(NodeCatalog.HOME_LIMIT, v, Math::max);
                    continue;
                }
            }
            NodeCatalog.Node n = NodeCatalog.get(p);
            if (n != null && !n.number()) m.perms.put(p, !deny);
            else m.extras.add(e);
        }
        return m;
    }

    /** Back to a node list: extras first, then the editor's nodes. */
    List<String> toList() {
        List<String> out = new ArrayList<>(extras);
        perms.forEach((k, v) -> out.add(v ? k : "-" + k));
        numbers.forEach((k, v) -> out.add(k.equals(NodeCatalog.HOME_LIMIT) ? NodeCatalog.homePrefix() + v : k + "=" + v));
        return out;
    }

    private static Integer parseInt(String s) {
        try {
            return Integer.parseInt(s.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    // ---------- colors ----------

    /** "&6" or "&#FFD700" -> "#FFD700". Unknown -> gray. */
    static String hex(String color) {
        if (color != null) {
            Matcher h = HEX.matcher(color);
            if (h.find()) return "#" + h.group(1).toUpperCase(Locale.ROOT);
            Matcher c = CODE.matcher(color);
            if (c.find()) return "#" + LEGACY[Integer.parseInt(c.group(1), 16)];
        }
        return "#AAAAAA";
    }

    /** "#FFD700" -> "&6" when it is a classic color, else "&#FFD700". */
    static String code(String hex) {
        String h = hex.replace("#", "").toUpperCase(Locale.ROOT);
        if (!h.matches("[0-9A-F]{6}")) return "&7";
        for (int i = 0; i < LEGACY.length; i++) if (LEGACY[i].equals(h)) return "&" + Integer.toHexString(i);
        return "&#" + h;
    }

    /** Rank names become store keys: lower case, letters, digits and _ only. */
    static String key(String name) {
        String k = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_").replaceAll("^_+|_+$", "");
        if (k.isEmpty()) k = "rank";
        return k.length() > 32 ? k.substring(0, 32) : k;
    }

    /** "_" and lower case read badly in the editor; show "sr_mod" as "Sr Mod". */
    static String display(String key) {
        StringBuilder sb = new StringBuilder();
        for (String w : key.split("_")) {
            if (w.isEmpty()) continue;
            if (!sb.isEmpty()) sb.append(' ');
            sb.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
        }
        return sb.isEmpty() ? key : sb.toString();
    }

    static String tier(Rank r) {
        if (!r.staff) return "player";
        return r.op >= 4 ? "owner" : r.op >= 3 ? "admin" : "staff";
    }
}
