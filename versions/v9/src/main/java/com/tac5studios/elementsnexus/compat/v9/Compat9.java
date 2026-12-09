package com.tac5studios.elementsnexus.compat.v9;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.tac5studios.elementsnexus.compat.Profile;
import com.tac5studios.elementsnexus.compat.v6.Compat6;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.GameProfileArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.status.ServerStatus;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.players.NameAndId;
import net.minecraft.server.players.PlayerList;
import net.minecraft.server.players.UserBanListEntry;

import java.util.Collection;
import java.util.Date;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;

/** Minecraft 1.21.9 - 1.21.10: players are NameAndId in the ban, op and name lists. */
@SuppressWarnings("unused") // loaded by name in V
public class Compat9 extends Compat6 {

    private static Profile of(NameAndId n) {
        return new Profile(n.id(), n.name());
    }

    private static NameAndId nid(Profile p) {
        return new NameAndId(p.id(), p.name() == null ? "" : p.name());
    }

    @Override
    public Optional<Profile> cached(MinecraftServer server, String name) {
        return server.services().nameToIdCache().get(name).map(Compat9::of);
    }

    @Override
    public Optional<Profile> cached(MinecraftServer server, UUID id) {
        return server.services().nameToIdCache().get(id).map(Compat9::of);
    }

    @Override
    public boolean isOp(MinecraftServer server, Profile p) {
        return server.getPlayerList().isOp(nid(p));
    }

    @Override
    public boolean isBanned(MinecraftServer server, Profile p) {
        return server.getPlayerList().getBans().get(nid(p)) != null; // get() drops an expired entry
    }

    @Override
    public void ban(MinecraftServer server, Profile p, Date created, String source, Date until, String reason) {
        server.getPlayerList().getBans().add(new UserBanListEntry(nid(p), created, source, until, reason));
    }

    @Override
    public void unban(MinecraftServer server, Profile p) {
        server.getPlayerList().getBans().remove(nid(p));
    }

    @Override
    public void dropExpiredBan(PlayerList list, Object profile) {
        if (profile instanceof NameAndId n) list.getBans().get(n);
    }

    @Override
    public Collection<Profile> profileArgs(CommandContext<CommandSourceStack> c, String arg) throws CommandSyntaxException {
        return GameProfileArgument.getGameProfiles(c, arg).stream().map(Compat9::of).toList();
    }

    @Override
    public ServerStatus.Players hide(ServerStatus.Players p, int hidden, Predicate<UUID> isHidden) {
        List<NameAndId> sample = p.sample().stream().filter(n -> !isHidden.test(n.id())).toList();
        return new ServerStatus.Players(p.max(), Math.max(0, p.online() - hidden), sample);
    }

    @Override
    public BlockPos spawnPos(ServerLevel level) {
        return level.getRespawnData().pos();
    }

    @Override
    public float spawnAngle(ServerLevel level) {
        return level.getRespawnData().yaw();
    }

    @Override
    public void ipBan(net.minecraft.server.MinecraftServer server, String ip, java.util.Date created, String source, java.util.Date until, String reason) {
        server.getPlayerList().getIpBans().add(new net.minecraft.server.players.IpBanListEntry(ip, created, source, until, reason));
    }

    @Override
    public void ipUnban(net.minecraft.server.MinecraftServer server, String ip) {
        server.getPlayerList().getIpBans().remove(ip);
    }
}
