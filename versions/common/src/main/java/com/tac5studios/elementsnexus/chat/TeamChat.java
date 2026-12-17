package com.tac5studios.elementsnexus.chat;

import com.tac5studios.elementsnexus.util.Players;
import com.tac5studios.elementsnexus.compat.V;
import com.tac5studios.elementsnexus.messages.Msg;
import com.tac5studios.elementsnexus.config.Features;
import com.tac5studios.elementsnexus.hooks.Teams;
import com.tac5studios.elementsnexus.perms.Perm;
import com.tac5studios.elementsnexus.util.Fancy;
import com.tac5studios.elementsnexus.util.Text;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Team and ally chat (Elements: Teams) in Nexus's chat style. Never sent to Discord.
 * Elements: Teams calls {@link #send} for /tc and /ac when Nexus is installed.
 */
@SuppressWarnings("resource") // the server and its levels stay open
public final class TeamChat {

    private TeamChat() {}

    /** The {team} piece for chat, the tab list and the side panel, or "" when the player has no team. */
    public static String piece(ServerPlayer p) {
        String tag = Teams.tag(p);
        if (tag.isEmpty()) return "";
        return Chat.file().str("teams.tag", "&8[{tag}&8] ").replace("{tag}", tag);
    }

    /** Stands in for {team} until the line is built, so the tag can get its own hover. */
    static final String MARK = "\u0000team\u0000";

    private static final List<String> HOVER = List.of(
            "&b&l{name}",
            "&7Leader: &f{leader}",
            "&7Members: &f{members} &8({online} online)",
            "&7Allies: &f{allies}");

    /** The {team} tag as its own piece of text, with the team's details on hover. */
    public static MutableComponent component(ServerPlayer p) {
        String piece = piece(p);
        MutableComponent tag = Text.colorNoLinks(Fancy.apply(piece, 0));
        if (piece.isEmpty()) return tag;
        List<String> lines = Chat.file().has("teams.hover") ? Chat.file().strings("teams.hover") : HOVER;
        if (lines.isEmpty()) return tag;
        Map<String, String> info = Teams.info(p);
        if (info.isEmpty()) return tag;
        List<String> out = new ArrayList<>();
        for (String l : lines) {
            String line = l.replace("{tag}", Teams.tag(p));
            boolean missing = false;
            for (String key : List.of("name", "leader", "members", "online", "allies", "level", "score")) {
                if (!line.contains("{" + key + "}")) continue;
                String v = info.get(key);
                if (v == null) missing = true;
                else line = line.replace("{" + key + "}", v);
            }
            if (!missing) out.add(line);
        }
        if (out.isEmpty()) return tag;
        Component hover = Text.color(String.join("\n", out));
        return Component.empty().append(tag).withStyle(s -> s.withHoverEvent(
                V.C.showText(hover)));
    }

    private static final List<String> MARKS = List.of(MARK, Chat.RANK_MARK, Chat.TITLE_MARK);

    /**
     * Turn a line's head into text. {team} (MARK) becomes the hoverable team tag; the rank tag and title
     * stand-ins become the Title Scrolls text with its icons.
     */
    static MutableComponent head(ServerPlayer p, String before) {
        MutableComponent out = Component.empty();
        String rest = before;
        while (true) {
            int at = -1;
            String mark = null;
            for (String m : MARKS) {
                int i = rest.indexOf(m);
                if (i >= 0 && (at < 0 || i < at)) {
                    at = i;
                    mark = m;
                }
            }
            if (mark == null) break;
            out.append(Text.colorNoLinks(Fancy.apply(rest.substring(0, at), 0)));
            out.append(markText(p, mark));
            rest = rest.substring(at + mark.length());
        }
        return out.append(Text.colorNoLinks(Fancy.apply(rest, 0)));
    }

    private static Component markText(ServerPlayer p, String mark) {
        if (mark.equals(MARK)) return component(p);
        Component c = mark.equals(Chat.RANK_MARK) ? TitleHook.rankTag(p) : TitleHook.chatTitle(p);
        if (c != null) return c;
        return Text.colorNoLinks(Fancy.apply(mark.equals(Chat.RANK_MARK) ? Chat.rankPrefix(p) : TitleHook.title(p), 0));
    }

    /**
     * Send one message to the player's team ("team") or their team and allies ("ally").
     * Returns false when Nexus doesn't handle it (feature off, no team mod), so the team mod sends it itself.
     */
    public static boolean send(ServerPlayer from, String channel, String message) {
        if (!Features.on("chat") || !Teams.on()) return false;
        if (!"team".equals(channel) && !"ally".equals(channel)) return false;
        if (Chat.muted.test(from)) {
            from.sendSystemMessage(Text.color(Msg.get("chat.muted", "&cYou are muted.")));
            return true;
        }
        String text = message;
        if (Features.on("chat", "filter") && !Perm.has(from, ChatFilter.bypassNode())) {
            ChatFilter.Result r = ChatFilter.check(text);
            if (r.kind() == ChatFilter.Kind.BLOCK) {
                from.sendSystemMessage(Text.color(Msg.get("chat.filtered", "&cThat message was not sent. Please keep chat friendly.")));
                return true;
            }
            text = r.text();
        }
        String fmt = "ally".equals(channel)
                ? Chat.file().str("teams.ally_chat", "&d[Ally] {team}&f{player}&7: &f{message}")
                : Chat.file().str("teams.team_chat", "&a[Team] {rank} &f{player}&7: &f{message}");
        fmt = fmt.replace("{rank}", Chat.rankPart(from))
                .replace("{team}", MARK)
                .replace("{player}", com.tac5studios.elementsnexus.nick.Nick.display(from));
        int at = fmt.indexOf("{message}");
        String before = at < 0 ? fmt : fmt.substring(0, at);
        String after = at < 0 ? "" : fmt.substring(at + "{message}".length());
        MutableComponent line = Component.empty()
                .append(head(from, before))
                .append(Chat.message(Players.server(from), "&f", text, Perm.has(from, Perm.CHAT_STAFF)))
                .append(Text.color(Fancy.apply(after, 0)));
        Players.server(from).sendSystemMessage(line); // console
        boolean sentToSelf = false;
        for (UUID id : Teams.recipients(from, channel)) {
            ServerPlayer to = Players.server(from).getPlayerList().getPlayer(id);
            if (to == null) continue;
            to.sendSystemMessage(line);
            if (to == from) sentToSelf = true;
        }
        if (!sentToSelf) from.sendSystemMessage(line);
        return true;
    }
}
