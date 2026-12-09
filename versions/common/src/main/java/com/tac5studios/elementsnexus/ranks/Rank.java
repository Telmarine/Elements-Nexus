package com.tac5studios.elementsnexus.ranks;

import com.google.gson.annotations.SerializedName;

import java.util.ArrayList;
import java.util.List;

/** One rank as saved in the store ("ranks" collection, key = rank name). */
public class Rank {
    /** Shown before the player's name in chat, e.g. "&6[VIP] ". */
    public String prefix = "";
    /** Rank color for the tab list and nametags, e.g. "&6" or "&#FFD700". */
    public String color = "&7";
    /** Chat message color for this rank, e.g. "&b" or "&#2ECC71". Empty = use chat.toml's color. */
    @SerializedName("chat_color")
    public String chatColor = "";
    /** Higher = more important. Used for tab list order. */
    public int priority = 0;
    /** Ranks this one gets permissions from. */
    public List<String> inherits = new ArrayList<>();
    /** Permission nodes. "-node" = denied. "feature.*" = everything under it. */
    public List<String> permissions = new ArrayList<>();
    /** Commands run (as the console) when a player ranks up to this rank. {player} = their name. */
    @SerializedName("on_promote")
    public List<String> onPromote = new ArrayList<>();
    /** Announce rank-ups to this rank in game and on Discord. */
    public boolean announce = true;
    /** Staff rank. Staff ranks never inherit and can be given staff, admin or owner nodes (set in the web editor). */
    public boolean staff = false;
    /** Access tier of a staff rank: 0 = staff, 3 = senior admin (OP 3 nodes), 4 = owner (every node). */
    public int op = 0;
    /** Players with no rank get the default rank. */
    @SerializedName("default")
    public boolean isDefault = false;
}
