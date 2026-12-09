package com.tac5studios.elementsnexus.config;

import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.List;

/**
 * config/elements_nexus/editor.toml - the web editor for ranks and permissions (/nexus editor).
 * Switches: features.toml [editor] enabled and backups.
 */
public final class EditorConfig {

    public static final ModConfigSpec SPEC;

    public static final ModConfigSpec.ConfigValue<String> PAGE_URL;
    public static final ModConfigSpec.ConfigValue<String> RELAY_URL;
    public static final ModConfigSpec.ConfigValue<String> SERVER_NAME;
    public static final ModConfigSpec.IntValue SESSION_MINUTES;
    public static final ModConfigSpec.IntValue CHECK_SECONDS;
    public static final ModConfigSpec.IntValue BACKUPS_KEPT;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> ADMIN_MODS;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> OWNER_MODS;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();

        b.push("editor");
        PAGE_URL = b.comment(
                "The editor page. Leave as is unless you host your own copy."
        ).define("page_url", "https://telmarine.github.io/nexus-editor/");
        RELAY_URL = b.comment(
                "The relay that carries editor sessions between the server and the page.",
                "Sessions are encrypted before they leave the server and the key only lives in the link,",
                "so the relay never sees your ranks. Leave as is unless you run your own relay."
        ).define("relay_url", "https://nexus-editor-relay.tempest-a2e.workers.dev");
        SERVER_NAME = b.comment(
                "Name shown at the top of the editor page. Empty = Nexus."
        ).define("server_name", "");
        SESSION_MINUTES = b.comment(
                "Minutes an editor link stays open."
        ).defineInRange("session_minutes", 15, 5, 60);
        CHECK_SECONDS = b.comment(
                "How often the server checks for a Save while a session is open."
        ).defineInRange("check_seconds", 3, 1, 30);
        BACKUPS_KEPT = b.comment(
                "How many rank backups to keep when backups are on (features.toml [editor] backups).",
                "Backups go in world/elements_nexus/editor_backups/. The oldest is deleted past this number."
        ).defineInRange("backups_kept", 5, 1, 50);
        b.pop();

        b.push("locked_mods");
        ADMIN_MODS = b.comment(
                "Mod ids whose permissions only OP 3 and OP 4 ranks can be given (never player ranks or regular staff).",
                "The editor shows them locked for everyone else, and the server refuses them on save."
        ).defineListAllowEmpty("admin", () -> List.of("worldedit", "fastasyncworldedit", "axiom", "chunky", "ftbbackups2"),
                () -> "", o -> o instanceof String);
        OWNER_MODS = b.comment(
                "Mod ids whose permissions only OP 4 (owner) ranks can be given."
        ).defineListAllowEmpty("owner", () -> List.of("spark"), () -> "", o -> o instanceof String);
        b.pop();

        SPEC = b.build();
    }

    private EditorConfig() {}
}
