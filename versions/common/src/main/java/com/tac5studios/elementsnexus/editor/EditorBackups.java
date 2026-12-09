package com.tac5studios.elementsnexus.editor;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.tac5studios.elementsnexus.ElementsNexus;
import com.tac5studios.elementsnexus.config.EditorConfig;
import com.tac5studios.elementsnexus.ranks.Ranks;
import com.tac5studios.elementsnexus.storage.Storage;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/** Copies of the ranks (and who is in them) taken before the editor changes anything. */
final class EditorBackups {

    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    private EditorBackups() {}

    static Path dir(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve("elements_nexus").resolve("editor_backups");
    }

    /**
     * Save ranks.json + users.json into one file. kept = true for the one-time layout backup,
     * which is never deleted; the others are trimmed to backups_kept.
     */
    static void save(MinecraftServer server, String label, boolean kept) {
        JsonObject o = new JsonObject();
        Map<String, Map<String, JsonElement>> all = Storage.get().snapshot();
        JsonObject ranks = new JsonObject();
        all.getOrDefault(Ranks.RANKS, Map.of()).forEach(ranks::add);
        JsonObject users = new JsonObject();
        all.getOrDefault(Ranks.USERS, Map.of()).forEach(users::add);
        o.add("ranks", ranks);
        o.add("users", users);
        Path d = dir(server);
        Path f = d.resolve((kept ? "" : "save-") + label + "-" + LocalDateTime.now().format(STAMP) + ".json");
        try {
            Files.createDirectories(d);
            Files.writeString(f, new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(o), StandardCharsets.UTF_8);
        } catch (IOException e) {
            ElementsNexus.LOGGER.error("[Nexus] Could not write the editor backup {}.", f, e);
            return;
        }
        if (!kept) trim(d);
    }

    private static void trim(Path d) {
        try (Stream<Path> s = Files.list(d)) {
            List<Path> saves = s.filter(p -> p.getFileName().toString().startsWith("save-")).sorted().toList();
            int extra = saves.size() - EditorConfig.BACKUPS_KEPT.get();
            for (int i = 0; i < extra; i++) Files.deleteIfExists(saves.get(i));
        } catch (IOException e) {
            ElementsNexus.LOGGER.warn("[Nexus] Could not trim old editor backups: {}", e.toString());
        }
    }
}
