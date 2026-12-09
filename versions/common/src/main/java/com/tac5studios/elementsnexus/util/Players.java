package com.tac5studios.elementsnexus.util;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.Objects;

public final class Players {
    private Players() {}

    /** The server a player is on. */
    @SuppressWarnings("resource") // levels belong to the server
    public static MinecraftServer server(ServerPlayer p) {
        return Objects.requireNonNull(p.level().getServer());
    }
}
