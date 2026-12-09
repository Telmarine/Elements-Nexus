package com.tac5studios.elementsnexus.commands;

import com.tac5studios.elementsnexus.messages.Msg;
import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.tac5studios.elementsnexus.config.Features;
import com.tac5studios.elementsnexus.homes.Homes;
import com.tac5studios.elementsnexus.perms.Perm;
import com.tac5studios.elementsnexus.teleport.Teleports;
import com.tac5studios.elementsnexus.teleport.Teleports.Spot;
import com.tac5studios.elementsnexus.util.Text;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.server.level.ServerPlayer;

import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/**
 * /home [name]              go home ("home" if no name, or your only home)
 * /home <player>:<name>     staff: visit someone else's home
 * /sethome [name]
 * /delhome <name>
 * /homes [player]           list (staff can list someone else's)
 */
@SuppressWarnings("resource") // levels belong to the server
public final class HomeCommand {

    private HomeCommand() {}

    private static final SuggestionProvider<CommandSourceStack> MY_HOMES = (c, b) -> {
        ServerPlayer p = c.getSource().getPlayer();
        return SharedSuggestionProvider.suggest(p == null ? java.util.List.of() : Homes.of(p.getUUID()).keySet(), b);
    };

    public static void register(CommandDispatcher<CommandSourceStack> d) {
        if (!Features.on("homes")) return;

        if (Features.on("homes", "home")) {
            d.register(Commands.literal("home").requires(HomeCommand::canUse)
                    .executes(c -> home(c, null))
                    .then(Commands.argument("name", StringArgumentType.greedyString()).suggests(MY_HOMES)
                            .executes(c -> home(c, StringArgumentType.getString(c, "name")))));
        }
        if (Features.on("homes", "sethome")) {
            d.register(Commands.literal("sethome").requires(HomeCommand::canUse)
                    .executes(c -> sethome(c, "home"))
                    .then(Commands.argument("name", StringArgumentType.word())
                            .executes(c -> sethome(c, StringArgumentType.getString(c, "name")))));
        }
        if (Features.on("homes", "delhome")) {
            d.register(Commands.literal("delhome").requires(HomeCommand::canUse)
                    .then(Commands.argument("name", StringArgumentType.word()).suggests(MY_HOMES)
                            .executes(HomeCommand::delhome)));
        }
        if (Features.on("homes", "homes_list")) {
            var homes = Commands.literal("homes").requires(HomeCommand::canUse).executes(c -> list(c, null));
            if (Features.on("homes", "visit_others")) {
                homes.then(Commands.argument("player", StringArgumentType.word())
                        .requires(s -> Perm.has(s, Perm.HOME_OTHERS))
                        .suggests((c, b) -> SharedSuggestionProvider.suggest(c.getSource().getOnlinePlayerNames(), b))
                        .executes(c -> list(c, StringArgumentType.getString(c, "player"))));
            }
            d.register(homes);
        }
    }

    private static boolean canUse(CommandSourceStack s) {
        return s.getPlayer() != null && Perm.has(s, Perm.HOME_USE);
    }

    // ---------- /home ----------

    private static int home(CommandContext<CommandSourceStack> c, String arg) {
        ServerPlayer p = java.util.Objects.requireNonNull(c.getSource().getPlayer());
        String name = arg == null ? null : arg.trim().toLowerCase(Locale.ROOT);

        // Someone else's home: player:name
        if (name != null && name.contains(":")) {
            if (!Features.on("homes", "visit_others") || !Perm.has(p, Perm.HOME_OTHERS)) {
                return fail(c, Msg.get("homes.no_visit", "You can't visit other players' homes."));
            }
            String[] parts = name.split(":", 2);
            Optional<GameProfile> who = RankCommand.profile(c.getSource().getServer(), parts[0]);
            if (who.isEmpty()) return fail(c, Msg.get("general.no_account", "No Minecraft account with that name."));
            Spot s = Homes.of(who.get().getId()).get(parts[1]);
            if (s == null) return fail(c, Msg.get("homes.other_missing", "{player} has no home called {home}.", "player", who.get().getName(), "home", parts[1]));
            Teleports.go(p, s, Msg.get("homes.other_place", "{player}'s home {home}", "player", who.get().getName(), "home", parts[1]));
            return 1;
        }

        TreeMap<String, Spot> homes = Homes.of(p.getUUID());
        if (homes.isEmpty()) return fail(c, Msg.get("homes.none_yet", "You have no homes yet. Use /sethome to set one."));
        if (name == null) name = homes.size() == 1 ? homes.firstKey() : "home";
        Spot s = homes.get(name);
        if (s == null) return fail(c, Msg.get("homes.missing_list", "You have no home called {home}. Your homes: {homes}", "home", name, "homes", String.join(", ", homes.keySet())));
        if (Homes.blockedWorld(p, s.dim())) return fail(c, Msg.get("homes.blocked_world", "Homes don't work in {world}. Delete it with /delhome {home}.", "world", Teleports.worldName(s.dim()), "home", name));
        Teleports.go(p, s, Msg.get("homes.place", "home {home}", "home", name));
        return 1;
    }

    // ---------- /sethome ----------

    private static int sethome(CommandContext<CommandSourceStack> c, String raw) {
        ServerPlayer p = java.util.Objects.requireNonNull(c.getSource().getPlayer());
        String name = raw.toLowerCase(Locale.ROOT);
        if (!Homes.VALID_NAME.matcher(name).matches()) return fail(c, Msg.get("homes.bad_name", "Home names use a-z, 0-9, _ and - (max 16)."));
        String here = p.level().dimension().location().toString();
        if (Homes.blockedWorld(p, here)) return fail(c, Msg.get("homes.no_set_world", "You can't set a home in {world}.", "world", Teleports.worldName(here)));
        TreeMap<String, Spot> homes = Homes.of(p.getUUID());
        int limit = Homes.limit(p);
        if (!homes.containsKey(name) && homes.size() >= limit) {
            return fail(c, Msg.get("homes.full", "You have {count}/{limit} homes. Delete one with /delhome first.", "count", homes.size(), "limit", limit));
        }
        boolean moved = homes.put(name, Spot.of(p)) != null;
        Homes.save(p.getUUID(), homes);
        String count = limit == Homes.UNLIMITED ? homes.size() + "" : homes.size() + "/" + limit;
        return ok(c, moved ? Msg.get("homes.moved", "&aHome {home} moved here. &7({count})", "home", name, "count", count)
                : Msg.get("homes.set", "&aHome {home} set. &7({count})", "home", name, "count", count));
    }

    // ---------- /delhome ----------

    private static int delhome(CommandContext<CommandSourceStack> c) {
        ServerPlayer p = java.util.Objects.requireNonNull(c.getSource().getPlayer());
        String name = StringArgumentType.getString(c, "name").toLowerCase(Locale.ROOT);
        TreeMap<String, Spot> homes = Homes.of(p.getUUID());
        if (homes.remove(name) == null) return fail(c, Msg.get("homes.missing", "You have no home called {home}.", "home", name));
        Homes.save(p.getUUID(), homes);
        return ok(c, Msg.get("homes.deleted", "&aHome {home} deleted.", "home", name));
    }

    // ---------- /homes ----------

    private static int list(CommandContext<CommandSourceStack> c, String player) {
        ServerPlayer me = java.util.Objects.requireNonNull(c.getSource().getPlayer());
        String who = me.getGameProfile().getName();
        TreeMap<String, Spot> homes;
        String limitText;
        if (player == null) {
            homes = Homes.of(me.getUUID());
            int limit = Homes.limit(me);
            limitText = limit == Homes.UNLIMITED ? Msg.get("homes.no_limit", "no limit") : homes.size() + "/" + limit;
        } else {
            Optional<GameProfile> prof = RankCommand.profile(c.getSource().getServer(), player);
            if (prof.isEmpty()) return fail(c, Msg.get("general.no_account", "No Minecraft account with that name."));
            homes = Homes.of(prof.get().getId());
            who = prof.get().getName();
            limitText = homes.size() + "";
        }
        if (homes.isEmpty()) return ok(c, player == null ? Msg.get("homes.list_none", "&7You have no homes.") : Msg.get("homes.list_none_other", "&7{player} has no homes.", "player", who));
        StringBuilder sb = new StringBuilder(player == null ? Msg.get("homes.list_head", "&6Your homes &7({limit}):", "limit", limitText)
                : Msg.get("homes.list_head_other", "&6{player}'s homes &7({limit}):", "player", who, "limit", limitText));
        for (Map.Entry<String, Spot> e : homes.entrySet()) {
            Spot s = e.getValue();
            sb.append("\n").append(Msg.get("homes.list_entry", "&7- &f{home} &8{world} {x}, {y}, {z}", "home", e.getKey(),
                    "world", Teleports.worldName(s.dim()), "x", (int) Math.floor(s.x()), "y", (int) Math.floor(s.y()), "z", (int) Math.floor(s.z())));
        }
        return ok(c, sb.toString());
    }

    private static int ok(CommandContext<CommandSourceStack> c, String msg) {
        c.getSource().sendSuccess(() -> Text.color(msg), false);
        return 1;
    }

    private static int fail(CommandContext<CommandSourceStack> c, String msg) {
        c.getSource().sendFailure(Text.color(msg));
        return 0;
    }
}
