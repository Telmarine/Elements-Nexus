package com.tac5studios.elementsnexus.compat;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.OwnableEntity;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.status.ServerStatus;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.players.PlayerList;

import java.util.Collection;
import java.util.Date;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/** The calls that differ between the Minecraft versions this jar runs on. One class per version range. */
public interface Compat {

    // ---------- entities ----------

    /** Make an entity from saved data (id included), not yet added to the world. */
    Entity loadEntity(CompoundTag tag, ServerLevel level);

    /** Set position and rotation without moving through the world. */
    void moveTo(Entity e, double x, double y, double z, float yaw, float pitch);

    /** True when a tameable mob has an owner. */
    boolean hasOwner(OwnableEntity e);

    /** Stop the held item from being used on the clicked block. */
    void denyUseItem(PlayerInteractEvent.RightClickBlock e);

    // ---------- permissions and sound ----------

    boolean hasOp(net.minecraft.server.level.ServerPlayer player, int level);

    boolean hasOp(CommandSourceStack source, int level);

    /** A sound only this player hears, at their position. */
    void notifySound(net.minecraft.server.level.ServerPlayer player, net.minecraft.sounds.SoundEvent sound, net.minecraft.sounds.SoundSource source, float volume, float pitch);

    // ---------- chat ----------

    ClickEvent openUrl(String url);

    ClickEvent runCommand(String command);

    ClickEvent suggestCommand(String command);

    HoverEvent showText(Component text);

    // ---------- NBT (FTB imports) ----------

    Set<String> nbtKeys(CompoundTag t);

    /** "" when missing. */
    String nbtString(CompoundTag t, String key);

    int nbtInt(CompoundTag t, String key);

    float nbtFloat(CompoundTag t, String key);

    boolean nbtBool(CompoundTag t, String key);

    /** Empty when missing. */
    CompoundTag nbtCompound(CompoundTag t, String key);

    byte nbtByte(NumericTag n);

    CompoundTag parseSnbt(String text) throws Exception;

    // ---------- player profiles, ops and bans ----------

    /** A player who has joined before, from the server's name cache. */
    Optional<Profile> cached(MinecraftServer server, String name);

    Optional<Profile> cached(MinecraftServer server, UUID id);

    boolean isOp(MinecraftServer server, Profile p);

    boolean isBanned(MinecraftServer server, Profile p);

    void ban(MinecraftServer server, Profile p, Date created, String source, Date until, String reason);

    void unban(MinecraftServer server, Profile p);

    void ipBan(MinecraftServer server, String ip, Date created, String source, Date until, String reason);

    void ipUnban(MinecraftServer server, String ip);

    /** Looks the player up in the ban list, which drops their entry when it has expired. */
    void dropExpiredBan(PlayerList list, Object profile);

    /** The players named by a GameProfileArgument. */
    Collection<Profile> profileArgs(CommandContext<CommandSourceStack> c, String arg) throws CommandSyntaxException;

    /** The server list entry with the hidden players taken out of the count and the sample. */
    ServerStatus.Players hide(ServerStatus.Players p, int hidden, Predicate<UUID> isHidden);

    // ---------- world ----------

    BlockPos spawnPos(ServerLevel level);

    float spawnAngle(ServerLevel level);
}
