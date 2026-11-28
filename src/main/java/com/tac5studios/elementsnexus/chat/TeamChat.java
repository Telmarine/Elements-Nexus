package com.tac5studios.elementsnexus.chat;

import com.tac5studios.elementsnexus.config.Features;
import com.tac5studios.elementsnexus.hooks.Teams;
import com.tac5studios.elementsnexus.perms.Perm;
import com.tac5studios.elementsnexus.util.Fancy;
import com.tac5studios.elementsnexus.util.Text;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;

import java.util.UUID;

/**
 * Team and ally chat (Elements: Teams) in Nexus's chat style. Never sent to Discord.
 * Elements: Teams calls {@link #send} for /tc and /ac when Nexus is installed.
 */
public final class TeamChat {

    private TeamChat() {}

    /** The {team} piece for chat, the tab list and the side panel, or "" when the player has no team. */
    public static String piece(ServerPlayer p) {
        String tag = Teams.tag(p);
        if (tag.isEmpty()) return "";
        return Chat.file().str("teams.tag", "&8[{tag}&8] ").replace("{tag}", tag);
    }

    /**
     * Send one message to the player's team ("team") or their team and allies ("ally").
     * Returns false when Nexus doesn't handle it (feature off, no team mod), so the team mod sends it itself.
     */
    public static boolean send(ServerPlayer from, String channel, String message) {
        if (!Features.on("chat") || !Teams.on()) return false;
        if (!"team".equals(channel) && !"ally".equals(channel)) return false;
        if (Chat.muted.test(from)) {
            from.sendSystemMessage(Component.literal("You are muted.").withStyle(ChatFormatting.RED));
            return true;
        }
        String text = message;
        if (Features.on("chat", "filter") && !Perm.has(from, ChatFilter.bypassNode())) {
            ChatFilter.Result r = ChatFilter.check(text);
            if (r.kind() == ChatFilter.Kind.BLOCK) {
                from.sendSystemMessage(Component.literal("That message was not sent. Please keep chat friendly.")
                        .withStyle(ChatFormatting.RED));
                return true;
            }
            text = r.text();
        }
        String fmt = "ally".equals(channel)
                ? Chat.file().str("teams.ally_chat", "&d[Ally] {team}&f{player}&7: &f{message}")
                : Chat.file().str("teams.team_chat", "&a[Team] {rank} &f{player}&7: &f{message}");
        fmt = fmt.replace("{rank}", Chat.rankPrefix(from))
                .replace("{team}", piece(from))
                .replace("{player}", com.tac5studios.elementsnexus.nick.Nick.display(from));
        int at = fmt.indexOf("{message}");
        String before = at < 0 ? fmt : fmt.substring(0, at);
        String after = at < 0 ? "" : fmt.substring(at + "{message}".length());
        MutableComponent line = Component.empty()
                .append(Text.colorNoLinks(Fancy.apply(before, 0)))
                .append(Chat.message(from.server, "&f", text, Perm.has(from, Perm.CHAT_STAFF)))
                .append(Text.color(Fancy.apply(after, 0)));
        from.server.sendSystemMessage(line); // console
        boolean sentToSelf = false;
        for (UUID id : Teams.recipients(from, channel)) {
            ServerPlayer to = from.server.getPlayerList().getPlayer(id);
            if (to == null) continue;
            to.sendSystemMessage(line);
            if (to == from) sentToSelf = true;
        }
        if (!sentToSelf) from.sendSystemMessage(line);
        return true;
    }
}
