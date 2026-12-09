package com.tac5studios.elementsnexus.editor;

import com.tac5studios.elementsnexus.config.EditorConfig;
import com.tac5studios.elementsnexus.homes.Homes;
import com.tac5studios.elementsnexus.perms.Perm;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.server.permission.events.PermissionGatherEvent;
import net.neoforged.neoforge.server.permission.nodes.PermissionNode;
import net.neoforged.neoforge.server.permission.nodes.PermissionTypes;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Every permission node on the server, grouped by mod, with the tier that may hold it.
 * Collected from NeoForge's node list when the server starts.
 */
public final class NodeCatalog {

    /** One node as the editor shows it. tier = player, staff, admin or owner. */
    public record Node(String node, String mod, String group, String desc, boolean number, String tier, Object def) {}

    /** The home limit is written as nexus.home.limit.<n>; the editor shows it as one number. */
    public static final String HOME_LIMIT = "nexus.home.limit";

    private static final Map<String, Node> NODES = new LinkedHashMap<>();

    private static final Pattern ADMIN_WORDS = Pattern.compile("(^|[._])(admin|reload|config|setup|manage|console|debug|editor|storage|migrate)([._]|$)");
    private static final Pattern STAFF_WORDS = Pattern.compile("(^|[._])(mod|moderation|staff|bypass|vanish|spy|kick|ban|mute|jail|freeze|others|inspect|force|teleport|tp|gamemode|give)([._]|$)");

    private static final Map<String, String> NEXUS_DESC = Map.ofEntries(
            Map.entry("nexus.rank.set", "Set a player's rank"),
            Map.entry("nexus.rank.info", "See rank details"),
            Map.entry("nexus.rank.check", "Check a player's permissions"),
            Map.entry("nexus.rank.admin", "Create and edit ranks with /rank group"),
            Map.entry("nexus.msg.use", "Private messages and /ignore"),
            Map.entry("nexus.msg.spy", "Read other players' private messages"),
            Map.entry("nexus.staffchat.use", "Staff chat (/sc)"),
            Map.entry("nexus.chat.staff", "Staff chat color, links, no cooldown"),
            Map.entry("nexus.chat.filter.bypass", "Skip the chat filter"),
            Map.entry("nexus.chat.item", "Show an item in chat"),
            Map.entry("nexus.home.use", "Set and use homes"),
            Map.entry("nexus.home.others", "Use other players' homes"),
            Map.entry("nexus.teleport.bypass", "Skip warmup and combat lock"),
            Map.entry("nexus.kit.use", "Claim kits"),
            Map.entry("nexus.kit.admin", "Create and edit kits"),
            Map.entry("nexus.afk.use", "Use /afk"),
            Map.entry("nexus.afk.exempt", "Never marked or kicked as AFK"),
            Map.entry("nexus.mod.warn", "Warn players"),
            Map.entry("nexus.mod.mute", "Mute and unmute players"),
            Map.entry("nexus.mod.kick", "Kick players"),
            Map.entry("nexus.mod.ban", "Ban and temp-ban players"),
            Map.entry("nexus.mod.banip", "Ban IP addresses"),
            Map.entry("nexus.mod.freeze", "Freeze players"),
            Map.entry("nexus.mod.jail", "Jail players"),
            Map.entry("nexus.mod.jail.set", "Set the jail spot"),
            Map.entry("nexus.mod.inv", "Look in players' inventories"),
            Map.entry("nexus.mod.inv.edit", "Change players' inventories"),
            Map.entry("nexus.mod.history", "See a player's punishment history"),
            Map.entry("nexus.mod.exempt", "Can't be punished by other staff"),
            Map.entry("nexus.mod.vanish", "Vanish"),
            Map.entry("nexus.mod.vanish.see", "See vanished staff"),
            Map.entry("nexus.tp.use", "Staff teleport commands"),
            Map.entry("nexus.spawn.use", "Use /spawn"),
            Map.entry("nexus.spawn.set", "Set the spawn point"),
            Map.entry("nexus.warp.use", "Use warps"),
            Map.entry("nexus.warp.admin", "Create and delete warps"),
            Map.entry("nexus.back.use", "Use /back"),
            Map.entry("nexus.tpa.use", "Ask to teleport to players"),
            Map.entry("nexus.nick.self", "Set a nickname"),
            Map.entry("nexus.nick.others", "Set other players' nicknames"),
            Map.entry("nexus.nick.color", "Colors in nicknames"),
            Map.entry("nexus.nick.realname", "See who is behind a nickname"),
            Map.entry("nexus.rules.view", "Read the rules"),
            Map.entry("nexus.rules.edit", "Edit the rules"),
            Map.entry("nexus.vote", "Use /vote"),
            Map.entry("nexus.broadcast", "Server-wide broadcasts"),
            Map.entry("nexus.restartwarn", "Start a restart countdown"),
            Map.entry("nexus.admin", "/nexus admin command"),
            Map.entry("nexus.editor", "Open this editor"),
            Map.entry("nexus.sidepanel.toggle", "Turn the side panel on or off"),
            Map.entry("nexus.discord.link", "Link a Discord account"),
            Map.entry("nexus.live.use", "Announce going live"),
            Map.entry("nexus.live.admin", "Manage live creators"),
            Map.entry("nexus.pvp.toggle", "Turn their own PvP on or off"),
            Map.entry("nexus.pvp.server", "Server PvP switch, no PvP cooldown"),
            Map.entry("nexus.phantoms.toggle", "Turn their own phantoms on or off"),
            Map.entry("nexus.waystones.bypass", "Ignore the waystone rules"),
            Map.entry("nexus.limits.bypass", "Ignore the per-chunk block and entity limits"),
            Map.entry("nexus.holo", "Holograms"),
            Map.entry("nexus.commands.restricted", "Use the staff-only commands"),
            Map.entry(HOME_LIMIT, "How many homes")
    );

    private NodeCatalog() {}

    /** Collect every mod's nodes. Runs last, after all mods have added theirs. */
    public static void onGatherNodes(PermissionGatherEvent.Nodes e) {
        build(e.getNodes());
    }

    private static synchronized void build(Collection<PermissionNode<?>> all) {
        NODES.clear();
        Map<String, Perm.Who> nexus = Perm.defaults();
        UUID nobody = new UUID(0, 0);
        for (PermissionNode<?> n : all) {
            String name = n.getNodeName();
            boolean number = n.getType() == PermissionTypes.INTEGER;
            if (!number && n.getType() != PermissionTypes.BOOLEAN) continue; // text nodes stay in the ranks untouched
            String mod = name.contains(".") ? name.substring(0, name.indexOf('.')) : name;
            String tier;
            Object def;
            Perm.Who who = nexus.get(name);
            if (who != null) {
                mod = "elements_nexus";
                tier = switch (who) {
                    case PLAYER -> "player";
                    case STAFF -> "staff";
                    case ADMIN -> "admin";
                    case OWNER -> "owner";
                };
                def = who == Perm.Who.PLAYER;
            } else {
                def = resolve(n, nobody);
                tier = guessTier(mod, name, def);
            }
            String desc = NEXUS_DESC.get(name);
            if (desc == null && n.getDescription() != null) desc = n.getDescription().getString();
            if (desc == null && n.getReadableName() != null) desc = n.getReadableName().getString();
            NODES.put(name, new Node(name, mod, group(name), desc == null ? "" : desc, number, tier, def));
        }
        NODES.put(HOME_LIMIT, new Node(HOME_LIMIT, "elements_nexus", "HOMES", NEXUS_DESC.get(HOME_LIMIT), true, "player", null));
    }

    private static Object resolve(PermissionNode<?> n, UUID nobody) {
        try {
            return n.getDefaultResolver().resolve(null, nobody);
        } catch (RuntimeException e) {
            return n.getType() == PermissionTypes.INTEGER ? null : Boolean.FALSE;
        }
    }

    private static String guessTier(String mod, String name, Object def) {
        String m = mod.toLowerCase(Locale.ROOT);
        if (EditorConfig.OWNER_MODS.get().contains(m)) return "owner";
        if (EditorConfig.ADMIN_MODS.get().contains(m)) return "admin";
        if (Boolean.TRUE.equals(def)) return "player";
        String path = name.toLowerCase(Locale.ROOT);
        if (ADMIN_WORDS.matcher(path).find()) return "admin";
        if (STAFF_WORDS.matcher(path).find()) return "staff";
        return "player";
    }

    /** Second part of the node, e.g. nexus.chat.use -> CHAT. */
    private static String group(String name) {
        String[] p = name.split("\\.");
        if (p.length < 3) return "GENERAL";
        return p[1].toUpperCase(Locale.ROOT);
    }

    public static synchronized Node get(String node) {
        return NODES.get(node);
    }

    public static synchronized boolean has(String node) {
        return NODES.containsKey(node);
    }

    public static synchronized List<Node> all() {
        return new ArrayList<>(NODES.values());
    }

    /** True if a rank of this tier may hold this node. */
    public static boolean allowed(String rankTier, String nodeTier) {
        return rank(rankTier) >= rank(nodeTier);
    }

    private static int rank(String tier) {
        return switch (tier) {
            case "owner" -> 3;
            case "admin" -> 2;
            case "staff" -> 1;
            default -> 0;
        };
    }

    /** A mod's display name, e.g. elements_nexus -> Elements: Nexus. */
    public static String modName(String id) {
        return ModList.get().getModContainerById(id).map(c -> c.getModInfo().getDisplayName()).orElse(id);
    }

    /** Two letters for the mod's tile. */
    public static String modSymbol(String name) {
        String[] words = name.replace(":", " ").trim().split("\\s+");
        String s = words.length > 1 ? words[words.length - 1] : words[0];
        if (s.length() < 2) return s.toUpperCase(Locale.ROOT);
        return Character.toUpperCase(s.charAt(0)) + s.substring(1, 2).toLowerCase(Locale.ROOT);
    }

    /** Homes' limit node prefix (nexus.home.limit.). */
    static String homePrefix() {
        return Homes.LIMIT_NODE;
    }
}
