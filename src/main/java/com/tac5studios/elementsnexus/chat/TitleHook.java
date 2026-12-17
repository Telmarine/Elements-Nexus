package com.tac5studios.elementsnexus.chat;

import com.tac5studios.elementsnexus.ElementsNexus;
import com.tac5studios.elementsnexus.config.Features;
import com.tac5studios.elementsnexus.ranks.Ranks;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.ModList;

import java.lang.reflect.Method;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Reads a player's active title from the Title Scrolls mod, if it is installed.
 * Uses reflection so Elements: Nexus never needs Title Scrolls to load.
 */
public final class TitleHook {

    private static boolean tried;
    private static Object attachment;   // AttachmentType<PlayerTitleData>
    private static Object registry;     // TitleReloadListener
    private static Method getDef;       // TitleReloadListener.get(String) -> Optional<TitleDefinition>
    private static Method display;      // TitleDefinition.display()
    private static Method active;       // PlayerTitleData.activeTitle() -> Optional<String>
    private static Method chatColor;    // TitleDefinition.chatColor() (Title Scrolls 1.0.1+), may be missing
    private static Method withoutIcons; // Deco.withoutIcons(String), may be missing
    private static Method chatTitle;    // TitleScrollsApi.chatTitle(ServerPlayer), may be missing
    private static Method hasRankDesign;// TitleScrollsApi.hasRankDesign(String), may be missing
    private static Method rankTag;      // TitleScrollsApi.rankTag(String), may be missing

    private TitleHook() {}

    /** The active title text with its colors and without icons, or "" if none (or Title Scrolls is not installed). */
    public static String title(ServerPlayer player) {
        if (!setup()) return "";
        try {
            @SuppressWarnings("unchecked")
            Object data = player.getData((net.neoforged.neoforge.attachment.AttachmentType<Object>) attachment);
            Optional<?> id = (Optional<?>) active.invoke(data);
            if (id.isEmpty()) return "";
            Optional<?> def = (Optional<?>) getDef.invoke(registry, id.get());
            if (def.isEmpty()) return "";
            String text = String.valueOf(display.invoke(def.get()));
            return withoutIcons == null ? text : String.valueOf(withoutIcons.invoke(null, text));
        } catch (Exception e) {
            return "";
        }
    }

    /** The active title as chat text with its icons, or null if none or this Title Scrolls version can't give it. */
    public static Component chatTitle(ServerPlayer player) {
        if (!setup() || chatTitle == null) return null;
        try {
            return (Component) chatTitle.invoke(null, player);
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * True while Nexus leaves designed rank tags to Title Scrolls (features.toml [tablist] title_scrolls_rank_tags).
     * Title Scrolls calls this and only draws rank tags when it returns true.
     */
    public static boolean handsOverRankTags() {
        return Features.on("ranks") && Features.on("tablist", "title_scrolls_rank_tags");
    }

    /** True when the player's rank has a tag designed in Title Scrolls and Nexus hands rank tags over. */
    public static boolean designedRank(ServerPlayer player) {
        if (!handsOverRankTags() || !setup() || hasRankDesign == null) return false;
        String rank = Ranks.rankOf(player.getUUID());
        if (rank.isEmpty()) return false;
        try {
            return (boolean) hasRankDesign.invoke(null, rank);
        } catch (Exception e) {
            return false;
        }
    }

    /** The player's designed rank tag as chat text, or null when the rank has none. */
    public static Component rankTag(ServerPlayer player) {
        if (!designedRank(player) || rankTag == null) return null;
        try {
            return (Component) rankTag.invoke(null, Ranks.rankOf(player.getUUID()));
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * The chat text color of the player's active title (the title's "chat_color", e.g. "&b" or "&#FFD700"),
     * or "" if there is none, the title has no chat color, or this Title Scrolls version doesn't have it.
     */
    public static String chatColor(ServerPlayer player) {
        if (!setup() || chatColor == null) return "";
        try {
            @SuppressWarnings("unchecked")
            Object data = player.getData((net.neoforged.neoforge.attachment.AttachmentType<Object>) attachment);
            Optional<?> id = (Optional<?>) active.invoke(data);
            if (id.isEmpty()) return "";
            Optional<?> def = (Optional<?>) getDef.invoke(registry, id.get());
            if (def.isEmpty()) return "";
            Object c = chatColor.invoke(def.get());
            if (c instanceof Optional<?> o) c = o.orElse(null);
            return c == null ? "" : String.valueOf(c).trim();
        } catch (Exception e) {
            return "";
        }
    }

    /** True when Title Scrolls is installed and its titles can be read. */
    public static boolean available() {
        return setup();
    }

    private static boolean setup() {
        if (tried) return attachment != null;
        tried = true;
        if (!ModList.get().isLoaded("titlescrolls")) return false;
        try {
            String pkg = titleScrollsPackage();
            Class<?> attachments = Class.forName(pkg + ".registry.ModAttachments");
            Object holder = attachments.getField("PLAYER_TITLES").get(null);
            Object type = ((Supplier<?>) holder).get();
            Class<?> main = Class.forName(pkg + ".TitleScrolls");
            Object reg = main.getField("TITLE_REGISTRY").get(null);
            Method g = reg.getClass().getMethod("get", String.class);
            Class<?> defClass = Class.forName(pkg + ".data.TitleDefinition");
            Method d = defClass.getMethod("display");
            Class<?> dataClass = Class.forName(pkg + ".data.PlayerTitleData");
            Method a = dataClass.getMethod("activeTitle");
            try {
                chatColor = defClass.getMethod("chatColor");
            } catch (NoSuchMethodException old) {
                chatColor = null; // Title Scrolls before 1.0.1: titles have no chat color
            }
            try {
                withoutIcons = Class.forName(pkg + ".deco.Deco").getMethod("withoutIcons", String.class);
                Class<?> api = Class.forName(pkg + ".api.TitleScrollsApi");
                chatTitle = api.getMethod("chatTitle", ServerPlayer.class);
                hasRankDesign = api.getMethod("hasRankDesign", String.class);
                rankTag = api.getMethod("rankTag", String.class);
            } catch (ClassNotFoundException | NoSuchMethodException old) {
                withoutIcons = null; // Title Scrolls before plates and icons
                chatTitle = null;
                hasRankDesign = null;
                rankTag = null;
            }
            registry = reg;
            getDef = g;
            display = d;
            active = a;
            attachment = type;
            ElementsNexus.LOGGER.info("[Nexus] Title Scrolls found. {title} works in chat.");
            return true;
        } catch (Exception e) {
            ElementsNexus.LOGGER.warn("[Nexus] Title Scrolls is installed but its titles could not be read: {}", e.toString());
            return false;
        }
    }

    /** Title Scrolls' Java package: com.tac5studios.codextitlescrolls since the Codex rename, com.tenko.titlescrolls before. */
    private static String titleScrollsPackage() throws ClassNotFoundException {
        for (String pkg : new String[]{"com.tac5studios.codextitlescrolls", "com.tenko.titlescrolls"}) {
            try {
                Class.forName(pkg + ".TitleScrolls");
                return pkg;
            } catch (ClassNotFoundException ignored) {
            }
        }
        throw new ClassNotFoundException("Title Scrolls main class");
    }
}
