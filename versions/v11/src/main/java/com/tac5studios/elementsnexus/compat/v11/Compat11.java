package com.tac5studios.elementsnexus.compat.v11;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.tac5studios.elementsnexus.compat.Compat;
import com.tac5studios.elementsnexus.compat.Profile;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.GameProfileArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.protocol.status.ServerStatus;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permission;
import net.minecraft.server.permissions.PermissionLevel;
import net.minecraft.server.permissions.PermissionSet;
import net.minecraft.server.players.NameAndId;
import net.minecraft.server.players.PlayerList;
import net.minecraft.server.players.UserBanListEntry;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.TriState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.OwnableEntity;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

import java.net.URI;
import java.util.Collection;
import java.util.Date;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/** Minecraft 1.21.11 (and, with the 26.x renames applied, the 26.x jars). */
@SuppressWarnings("unused") // loaded by name in V
public class Compat11 implements Compat {


    @Override
    public Entity loadEntity(CompoundTag tag, ServerLevel level) {
        return EntityType.loadEntityRecursive(tag, level, EntitySpawnReason.LOAD, e -> e);
    }

    @Override
    public void moveTo(Entity e, double x, double y, double z, float yaw, float pitch) {
        e.snapTo(x, y, z, yaw, pitch);
    }

    @Override
    public boolean hasOwner(OwnableEntity e) {
        return e.getOwnerReference() != null;
    }

    @Override
    public void denyUseItem(PlayerInteractEvent.RightClickBlock e) {
        e.setUseItem(TriState.FALSE);
    }

    @Override
    public ClickEvent openUrl(String url) {
        try {
            return new ClickEvent.OpenUrl(URI.create(url));
        } catch (IllegalArgumentException e) {
            return null; // not a valid link: no click action
        }
    }

    @Override
    public ClickEvent runCommand(String command) {
        return new ClickEvent.RunCommand(command);
    }

    @Override
    public ClickEvent suggestCommand(String command) {
        return new ClickEvent.SuggestCommand(command);
    }

    @Override
    public HoverEvent showText(Component text) {
        return new HoverEvent.ShowText(text);
    }

    @Override
    public Set<String> nbtKeys(CompoundTag t) {
        return t.keySet();
    }

    @Override
    public String nbtString(CompoundTag t, String key) {
        return t.getStringOr(key, "");
    }

    @Override
    public int nbtInt(CompoundTag t, String key) {
        return t.getIntOr(key, 0);
    }

    @Override
    public float nbtFloat(CompoundTag t, String key) {
        return t.getFloatOr(key, 0f);
    }

    @Override
    public boolean nbtBool(CompoundTag t, String key) {
        return t.getBooleanOr(key, false);
    }

    @Override
    public CompoundTag nbtCompound(CompoundTag t, String key) {
        return t.getCompoundOrEmpty(key);
    }

    @Override
    public byte nbtByte(NumericTag n) {
        return n.byteValue();
    }

    @Override
    public CompoundTag parseSnbt(String text) throws Exception {
        return TagParser.parseCompoundFully(text);
    }


    private static Profile of(NameAndId n) {
        return new Profile(n.id(), n.name());
    }

    private static NameAndId nid(Profile p) {
        return new NameAndId(p.id(), p.name() == null ? "" : p.name());
    }

    @Override
    public Optional<Profile> cached(MinecraftServer server, String name) {
        return server.services().nameToIdCache().get(name).map(Compat11::of);
    }

    @Override
    public Optional<Profile> cached(MinecraftServer server, UUID id) {
        return server.services().nameToIdCache().get(id).map(Compat11::of);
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
        return GameProfileArgument.getGameProfiles(c, arg).stream().map(Compat11::of).toList();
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

    @Override
    public boolean hasOp(ServerPlayer player, int level) {
        return opLevel(player.permissions(), level);
    }

    @Override
    public boolean hasOp(CommandSourceStack source, int level) {
        return opLevel(source.permissions(), level);
    }

    /** Op levels are checked through permission sets from 1.21.11 on. */
    private static boolean opLevel(PermissionSet permissions, int level) {
        return permissions.hasPermission(new Permission.HasCommandLevel(PermissionLevel.byId(level)));
    }

    @Override
    public void notifySound(ServerPlayer player, SoundEvent sound, SoundSource source, float volume, float pitch) {
        player.connection.send(new ClientboundSoundPacket(BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound), source,
                player.getX(), player.getY(), player.getZ(), volume, pitch, player.getRandom().nextLong()));
    }
}
