package com.tac5studios.elementsnexus.compat.v5;

import com.tac5studios.elementsnexus.compat.Compat;
import com.tac5studios.elementsnexus.compat.v3.GameProfiles;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.TriState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.OwnableEntity;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

import java.net.URI;
import java.util.Set;

/** Minecraft 1.21.5 (and the base for later versions). */
public class Compat5 implements Compat {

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
    // ---------- profiles (1.21.3 - 1.21.8) ----------

    @Override
    public java.util.Optional<com.tac5studios.elementsnexus.compat.Profile> cached(net.minecraft.server.MinecraftServer server, String name) {
        return GameProfiles.cached(server, name);
    }

    @Override
    public java.util.Optional<com.tac5studios.elementsnexus.compat.Profile> cached(net.minecraft.server.MinecraftServer server, java.util.UUID id) {
        return GameProfiles.cached(server, id);
    }

    @Override
    public boolean isOp(net.minecraft.server.MinecraftServer server, com.tac5studios.elementsnexus.compat.Profile p) {
        return GameProfiles.isOp(server, p);
    }

    @Override
    public boolean isBanned(net.minecraft.server.MinecraftServer server, com.tac5studios.elementsnexus.compat.Profile p) {
        return GameProfiles.isBanned(server, p);
    }

    @Override
    public void ban(net.minecraft.server.MinecraftServer server, com.tac5studios.elementsnexus.compat.Profile p, java.util.Date created, String source, java.util.Date until, String reason) {
        GameProfiles.ban(server, p, created, source, until, reason);
    }

    @Override
    public void unban(net.minecraft.server.MinecraftServer server, com.tac5studios.elementsnexus.compat.Profile p) {
        GameProfiles.unban(server, p);
    }

    @Override
    public void dropExpiredBan(net.minecraft.server.players.PlayerList list, Object profile) {
        GameProfiles.dropExpiredBan(list, profile);
    }

    @Override
    public java.util.Collection<com.tac5studios.elementsnexus.compat.Profile> profileArgs(com.mojang.brigadier.context.CommandContext<net.minecraft.commands.CommandSourceStack> c, String arg)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        return GameProfiles.profileArgs(c, arg);
    }

    @Override
    public net.minecraft.network.protocol.status.ServerStatus.Players hide(net.minecraft.network.protocol.status.ServerStatus.Players p, int hidden, java.util.function.Predicate<java.util.UUID> isHidden) {
        return GameProfiles.hide(p, hidden, isHidden);
    }

    @Override
    public net.minecraft.core.BlockPos spawnPos(ServerLevel level) {
        return GameProfiles.spawnPos(level);
    }

    @Override
    public float spawnAngle(ServerLevel level) {
        return GameProfiles.spawnAngle(level);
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
    public boolean hasOp(net.minecraft.server.level.ServerPlayer player, int level) {
        return player.hasPermissions(level);
    }

    @Override
    public boolean hasOp(net.minecraft.commands.CommandSourceStack source, int level) {
        return source.hasPermission(level);
    }

    @Override
    public void notifySound(net.minecraft.server.level.ServerPlayer player, net.minecraft.sounds.SoundEvent sound, net.minecraft.sounds.SoundSource source, float volume, float pitch) {
        player.playNotifySound(sound, source, volume, pitch);
    }
}
