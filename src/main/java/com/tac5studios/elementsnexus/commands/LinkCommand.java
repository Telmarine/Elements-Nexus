package com.tac5studios.elementsnexus.commands;

import com.tac5studios.elementsnexus.messages.Msg;
import com.mojang.brigadier.CommandDispatcher;
import com.tac5studios.elementsnexus.config.Features;
import com.tac5studios.elementsnexus.discord.Discord;
import com.tac5studios.elementsnexus.perms.Perm;
import com.tac5studios.elementsnexus.util.Text;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.server.level.ServerPlayer;

/**
 * /link         - get a code to link your Discord account
 * /link remove  - unlink it
 */
public final class LinkCommand {

    private LinkCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> d) {
        if (!Features.on("discord", "link")) return;
        d.register(Commands.literal("link")
                .requires(s -> s.getPlayer() != null && Perm.has(s, Perm.DISCORD_LINK))
                .executes(c -> {
                    if (!Discord.running()) {
                        c.getSource().sendFailure(Text.color(Msg.get("link.offline", "Discord is not connected right now.")));
                        return 0;
                    }
                    ServerPlayer p = java.util.Objects.requireNonNull(c.getSource().getPlayer());
                    String code = Discord.newCode(p);
                    c.getSource().sendSuccess(() -> Text.color(Msg.get("link.code", "&7In Discord, send &f!link {code} &7to the bot (in a server channel it can see, or in a DM). The code works for 10 minutes.", "code", code)), false);
                    return 1;
                })
                .then(Commands.literal("remove").executes(c -> {
                    ServerPlayer p = java.util.Objects.requireNonNull(c.getSource().getPlayer());
                    if (Discord.linkedUser(p.getUUID()) == null) {
                        c.getSource().sendFailure(Text.color(Msg.get("link.not_linked", "Your account is not linked.")));
                        return 0;
                    }
                    Discord.unlink(p.getUUID());
                    c.getSource().sendSuccess(() -> Text.color(Msg.get("link.unlinked", "&7Your Discord account is no longer linked.")), false);
                    return 1;
                })));
    }
}
