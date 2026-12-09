package com.tac5studios.elementsnexus.compat.v3;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.tac5studios.elementsnexus.compat.Profile;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.GameProfileArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.status.ServerStatus;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.players.PlayerList;
import net.minecraft.server.players.UserBanListEntry;

import java.util.Collection;
import java.util.Date;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;

/** Profile, op and ban calls for 1.21.3 - 1.21.8 (GameProfile based). Shared by Compat3, Compat5 and Compat6. */
public final class GameProfiles {

    private GameProfiles() {}

    static Profile of(GameProfile g) {
        return new Profile(g.getId(), g.getName());
    }

    static GameProfile game(Profile p) {
        return new GameProfile(p.id(), p.name() == null ? "" : p.name());
    }

    public static Optional<Profile> cached(MinecraftServer server, String name) {
        var cache = server.getProfileCache();
        return cache == null ? Optional.empty() : cache.get(name).map(GameProfiles::of);
    }

    public static Optional<Profile> cached(MinecraftServer server, UUID id) {
        var cache = server.getProfileCache();
        return cache == null ? Optional.empty() : cache.get(id).map(GameProfiles::of);
    }

    public static boolean isOp(MinecraftServer server, Profile p) {
        return server.getPlayerList().isOp(game(p));
    }

    public static boolean isBanned(MinecraftServer server, Profile p) {
        return server.getPlayerList().getBans().get(game(p)) != null; // get() drops an expired entry
    }

    public static void ban(MinecraftServer server, Profile p, Date created, String source, Date until, String reason) {
        server.getPlayerList().getBans().add(new UserBanListEntry(game(p), created, source, until, reason));
    }

    public static void unban(MinecraftServer server, Profile p) {
        server.getPlayerList().getBans().remove(game(p));
    }

    public static void dropExpiredBan(PlayerList list, Object profile) {
        if (profile instanceof GameProfile g) list.getBans().get(g);
    }

    public static Collection<Profile> profileArgs(CommandContext<CommandSourceStack> c, String arg) throws CommandSyntaxException {
        return GameProfileArgument.getGameProfiles(c, arg).stream().map(GameProfiles::of).toList();
    }

    public static ServerStatus.Players hide(ServerStatus.Players p, int hidden, Predicate<UUID> isHidden) {
        List<GameProfile> sample = p.sample().stream().filter(g -> !isHidden.test(g.getId())).toList();
        return new ServerStatus.Players(p.max(), Math.max(0, p.online() - hidden), sample);
    }

    public static BlockPos spawnPos(ServerLevel level) {
        return level.getSharedSpawnPos();
    }

    public static float spawnAngle(ServerLevel level) {
        return level.getSharedSpawnAngle();
    }
}
