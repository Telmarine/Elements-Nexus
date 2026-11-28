package com.tac5studios.elementsnexus.hooks;

import com.tac5studios.elementsnexus.ElementsNexus;
import com.tac5studios.elementsnexus.config.Features;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.neoforged.fml.ModList;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * The player's team for {team}, and team / ally chat channels.
 * Works with Elements: Teams, FTB Teams (party teams) or Argonauts (guilds), whichever is installed (in that order),
 * all reached by reflection. Chat channels only come from Elements: Teams; the others have their own team chat.
 * Without any of them, nobody has a team and {team} is blank.
 */
public final class Teams {

    private static final List<String> MODS = List.of("elements_teams", "ftbteams", "argonauts");

    private interface Provider {
        /** The team's colored tag or name with & codes, or null when the player has no team. */
        String tag(ServerPlayer p) throws ReflectiveOperationException;

        /** "team", "ally" or "" (Elements: Teams only). */
        default String channel(ServerPlayer p) throws ReflectiveOperationException {
            return "";
        }

        /** Who gets a message in this channel (Elements: Teams only). */
        default List<UUID> recipients(ServerPlayer p, String channel) throws ReflectiveOperationException {
            return List.of();
        }
    }

    private static boolean tried;
    private static Provider provider;

    private Teams() {}

    private static Provider provider() {
        if (tried) return provider;
        tried = true;
        for (String id : MODS) {
            if (!ModList.get().isLoaded(id)) continue;
            try {
                provider = switch (id) {
                    case "elements_teams" -> new ElementsTeams();
                    case "ftbteams" -> new FtbTeams();
                    default -> new Argonauts();
                };
                ElementsNexus.LOGGER.info("[Nexus] Team tags come from {}.", id);
                return provider;
            } catch (ReflectiveOperationException | LinkageError ex) {
                ElementsNexus.LOGGER.warn("[Nexus] Team link to {} failed: {}", id, ex.toString());
            }
        }
        return null;
    }

    /** True when a team mod is installed and the chat.teams_hook switch is on. */
    public static boolean on() {
        return Features.on("chat", "teams_hook") && provider() != null;
    }

    /** The player's team tag with & codes (e.g. "&bFOX"), or "" when they have no team. */
    public static String tag(ServerPlayer p) {
        if (!on()) return "";
        try {
            String t = provider.tag(p);
            return t == null ? "" : t;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
            return "";
        }
    }

    /** The chat channel the player has switched to: "team", "ally" or "". */
    public static String channel(ServerPlayer p) {
        if (!on()) return "";
        try {
            String c = provider.channel(p);
            return c == null ? "" : c;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
            return "";
        }
    }

    public static List<UUID> recipients(ServerPlayer p, String channel) {
        if (!on()) return List.of();
        try {
            List<UUID> r = provider.recipients(p, channel);
            return r == null ? List.of() : r;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
            return List.of();
        }
    }

    // ---------- Elements: Teams ----------

    private static final class ElementsTeams implements Provider {
        private final Method active, tag, channel, recipients;

        ElementsTeams() throws ReflectiveOperationException {
            Class<?> c = Class.forName("com.tac5studios.elementsteams.api.TeamsAPI");
            active = c.getMethod("active");
            tag = c.getMethod("tag", UUID.class);
            channel = c.getMethod("chatChannel", UUID.class);
            recipients = c.getMethod("recipients", UUID.class, String.class);
        }

        @Override
        public String tag(ServerPlayer p) throws ReflectiveOperationException {
            if (!(boolean) active.invoke(null)) return null;
            String t = (String) tag.invoke(null, p.getUUID());
            return t == null || t.isEmpty() ? null : t;
        }

        @Override
        public String channel(ServerPlayer p) throws ReflectiveOperationException {
            return (boolean) active.invoke(null) ? (String) channel.invoke(null, p.getUUID()) : "";
        }

        @Override
        @SuppressWarnings("unchecked")
        public List<UUID> recipients(ServerPlayer p, String ch) throws ReflectiveOperationException {
            return (List<UUID>) recipients.invoke(null, p.getUUID(), ch);
        }
    }

    // ---------- FTB Teams (party teams; everyone's personal team is ignored) ----------

    private static final class FtbTeams implements Provider {
        private final Method api, manager, forPlayer, shortName, isParty;

        FtbTeams() throws ReflectiveOperationException {
            api = Class.forName("dev.ftb.mods.ftbteams.api.FTBTeamsAPI").getMethod("api");
            manager = Class.forName("dev.ftb.mods.ftbteams.api.FTBTeamsAPI$API").getMethod("getManager");
            forPlayer = Class.forName("dev.ftb.mods.ftbteams.api.TeamManager").getMethod("getTeamForPlayerID", UUID.class);
            Class<?> team = Class.forName("dev.ftb.mods.ftbteams.api.Team");
            shortName = team.getMethod("getShortName");
            isParty = team.getMethod("isPartyTeam");
        }

        @Override
        public String tag(ServerPlayer p) throws ReflectiveOperationException {
            Optional<?> t = (Optional<?>) forPlayer.invoke(manager.invoke(api.invoke(null)), p.getUUID());
            if (t.isEmpty() || !(boolean) isParty.invoke(t.get())) return null;
            return com.tac5studios.elementsnexus.chat.Chat.file().str("teams.name_color", "&b") + shortName.invoke(t.get());
        }
    }

    // ---------- Argonauts (guilds) ----------

    private static final class Argonauts implements Provider {
        private final Object api;
        private final Method forPlayer, displayName;

        Argonauts() throws ReflectiveOperationException {
            Class<?> apiCls = Class.forName("earth.terrarium.argonauts.api.teams.guild.GuildApi");
            api = apiCls.getField("API").get(null);
            forPlayer = apiCls.getMethod("getPlayerGuild", Level.class, UUID.class);
            displayName = Class.forName("earth.terrarium.argonauts.api.teams.Team").getMethod("displayName");
        }

        @Override
        public String tag(ServerPlayer p) throws ReflectiveOperationException {
            Optional<?> g = (Optional<?>) forPlayer.invoke(api, p.level(), p.getUUID());
            if (g.isEmpty()) return null;
            return com.tac5studios.elementsnexus.chat.Chat.file().str("teams.name_color", "&b")
                    + ((Component) displayName.invoke(g.get())).getString();
        }
    }
}
