package com.tac5studios.elementsnexus.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.tac5studios.elementsnexus.ElementsNexus;
import com.tac5studios.elementsnexus.config.EditorConfig;
import com.tac5studios.elementsnexus.config.Features;
import com.tac5studios.elementsnexus.ranks.Rank;
import com.tac5studios.elementsnexus.ranks.Ranks;
import com.tac5studios.elementsnexus.ranks.UserData;
import com.tac5studios.elementsnexus.storage.Storage;
import com.tac5studios.elementsnexus.util.Text;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * /nexus editor: pack the ranks, encrypt them, hand them to the relay, give the owner a link,
 * then wait for the page's Save and apply it.
 */
public final class EditorSession {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private static ScheduledExecutorService poller;

    /** The one open session, or null. */
    private static Session current;

    private record Session(String id, String token, byte[] key, long expires, UUID owner, String ownerName,
                           JsonObject sent, ScheduledFuture<?>[] task) {}

    private EditorSession() {}

    // ---------- open ----------

    @SuppressWarnings("resource") // the poller is shut down in stop()
    public static int open(CommandSourceStack src) {
        MinecraftServer server = src.getServer();
        if (!Features.on("ranks")) {
            src.sendFailure(Component.literal("Ranks are turned off in features.toml, so there is nothing to edit."));
            return 0;
        }
        if (NodeCatalog.all().isEmpty()) {
            src.sendFailure(Component.literal("The permission list isn't ready yet. Try again in a moment."));
            return 0;
        }
        List<String> converted = null;
        if (!EditorConvert.done()) converted = EditorConvert.run(server);

        JsonObject data = build(server);
        byte[] key = new byte[32];
        RANDOM.nextBytes(key);
        byte[] body;
        try {
            body = encrypt(key, data.toString().getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            src.sendFailure(Component.literal("Couldn't prepare the editor session: " + e.getMessage()));
            return 0;
        }

        close();
        UUID owner = src.getPlayer() == null ? null : src.getPlayer().getUUID();
        String ownerName = src.getTextName();
        List<String> report = converted;
        src.sendSuccess(() -> Text.color("&7Opening the editor..."), false);
        String relay = relay();
        int minutes = EditorConfig.SESSION_MINUTES.get();
        HttpRequest req = HttpRequest.newBuilder(URI.create(relay + "/session?minutes=" + minutes))
                .timeout(Duration.ofSeconds(15))
                .header("Content-Type", "application/octet-stream")
                .POST(HttpRequest.BodyPublishers.ofByteArray(body)).build();
        HTTP.sendAsync(req, HttpResponse.BodyHandlers.ofString()).whenComplete((res, err) -> server.execute(() -> {
            if (err != null) {
                tell(server, owner, src, "&cThe editor relay can't be reached right now. Use the /rank commands in game, or try again later.");
                return;
            }
            if (res.statusCode() == 429) {
                tell(server, owner, src, "&cOnly one editor session can be opened per minute. Try again shortly.");
                return;
            }
            if (res.statusCode() != 200) {
                tell(server, owner, src, "&cThe editor relay refused the session (" + res.statusCode() + ").");
                return;
            }
            JsonObject r = JsonParser.parseString(res.body()).getAsJsonObject();
            String id = r.get("id").getAsString();
            String token = r.get("token").getAsString();
            long expires = System.currentTimeMillis() + r.get("expires_in").getAsLong() * 1000L;
            ScheduledFuture<?>[] task = new ScheduledFuture<?>[1];
            current = new Session(id, token, key, expires, owner, ownerName, data, task);
            task[0] = poller().scheduleWithFixedDelay(() -> poll(server), EditorConfig.CHECK_SECONDS.get(),
                    EditorConfig.CHECK_SECONDS.get(), TimeUnit.SECONDS);

            String link = page() + "#" + id + "." + Base64.getUrlEncoder().withoutPadding().encodeToString(key);
            if (report != null) {
                tell(server, owner, src, "&6Your ranks were moved to the editor layout. Nobody gained or lost anything. A backup is in world/elements_nexus/editor_backups/.");
                for (String line : report) tell(server, owner, src, line);
            }
            Component click = Component.literal("[Open the permission editor]")
                    .withStyle(s -> s.withColor(ChatFormatting.AQUA).withUnderlined(true)
                            .withClickEvent(new ClickEvent(ClickEvent.Action.OPEN_URL, link))
                            .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal("Opens in your browser"))));
            ServerPlayer p = owner == null ? null : server.getPlayerList().getPlayer(owner);
            if (p != null) {
                p.sendSystemMessage(click);
                p.sendSystemMessage(Text.color("&7The link works once, on one device, for " + minutes + " minutes. Don't share it. Save on the page applies the changes here."));
            } else {
                ElementsNexus.LOGGER.info("[Nexus] Editor link (works once, {} minutes): {}", minutes, link);
            }
        }));
        return 1;
    }

    /** Close the open session. */
    public static int close() {
        Session s = current;
        current = null;
        if (s == null) return 0;
        if (s.task()[0] != null) s.task()[0].cancel(false);
        HttpRequest req = HttpRequest.newBuilder(URI.create(relay() + "/session/" + s.id()))
                .timeout(Duration.ofSeconds(10)).header("Authorization", "Bearer " + s.token()).DELETE().build();
        HTTP.sendAsync(req, HttpResponse.BodyHandlers.discarding());
        return 1;
    }

    public static boolean isOpen() {
        return current != null;
    }

    /** Server stopping: close the session and the poller. */
    public static void stop() {
        close();
        if (poller != null) poller.shutdownNow();
        poller = null;
    }

    // ---------- wait for Save ----------

    private static void poll(MinecraftServer server) {
        Session s = current;
        if (s == null) return;
        if (System.currentTimeMillis() > s.expires() + 60_000) {
            server.execute(() -> {
                if (current != s) return;
                close();
                tell(server, s.owner(), null, "&7The editor link expired without a Save. Nothing was changed.");
            });
            return;
        }
        HttpRequest req = HttpRequest.newBuilder(URI.create(relay() + "/session/" + s.id() + "/result"))
                .timeout(Duration.ofSeconds(15)).header("Authorization", "Bearer " + s.token()).GET().build();
        HttpResponse<byte[]> res;
        try {
            res = HTTP.send(req, HttpResponse.BodyHandlers.ofByteArray());
        } catch (Exception e) {
            return; // try again next time
        }
        if (res.statusCode() == 202) return;
        if (res.statusCode() == 404 || res.statusCode() == 410) {
            server.execute(() -> {
                if (current != s) return;
                current = null;
                if (s.task()[0] != null) s.task()[0].cancel(false);
                tell(server, s.owner(), null, "&7The editor session closed without a Save. Nothing was changed.");
            });
            return;
        }
        if (res.statusCode() != 200) return;
        JsonObject result;
        try {
            result = JsonParser.parseString(new String(decrypt(s.key(), res.body()), StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (Exception e) {
            server.execute(() -> tell(server, s.owner(), null, "&cThe editor sent something that couldn't be read. Nothing was changed."));
            current = null;
            if (s.task()[0] != null) s.task()[0].cancel(false);
            return;
        }
        current = null;
        if (s.task()[0] != null) s.task()[0].cancel(false);
        server.execute(() -> {
            List<String> lines = EditorApply.apply(server, s.sent(), result, s.ownerName());
            for (String l : lines) tell(server, s.owner(), null, l);
        });
    }

    // ---------- what the page gets ----------

    private static JsonObject build(MinecraftServer server) {
        JsonObject o = new JsonObject();
        o.addProperty("v", 1);
        String name = EditorConfig.SERVER_NAME.get().trim();
        o.addProperty("server", name.isEmpty() ? "Nexus" : name);
        o.addProperty("expires", System.currentTimeMillis() + EditorConfig.SESSION_MINUTES.get() * 60_000L);
        o.addProperty("backups", Features.on("editor", "backups"));
        o.addProperty("backups_kept", EditorConfig.BACKUPS_KEPT.get());
        o.add("ranks", ranks());
        o.add("players", players(server));
        o.add("mods", mods());
        return o;
    }

    /** Player ladder first (bottom up), then staff, each by priority. */
    static List<String> ordered() {
        String def = Ranks.defaultRankName();
        List<String> names = new ArrayList<>(Ranks.names());
        names.sort(Comparator.comparing((String n) -> Ranks.rank(n).staff)
                .thenComparingInt(n -> n.equals(def) ? Integer.MIN_VALUE : Ranks.rank(n).priority));
        return names;
    }

    static JsonArray ranks() {
        JsonArray a = new JsonArray();
        String def = Ranks.defaultRankName();
        for (String n : ordered()) {
            Rank r = Ranks.rank(n);
            RankModel m = RankModel.of(r);
            JsonObject j = new JsonObject();
            j.addProperty("id", n);
            j.addProperty("name", RankModel.display(n));
            j.addProperty("color", RankModel.hex(r.color));
            j.addProperty("kind", r.staff ? "staff" : "player");
            j.addProperty("op", r.staff ? r.op : 0);
            j.addProperty("prefix", Text.color(r.prefix).getString().trim());
            j.addProperty("default", n.equals(def));
            JsonObject perms = new JsonObject();
            m.perms.forEach(perms::addProperty);
            JsonObject nums = new JsonObject();
            m.numbers.forEach(nums::addProperty);
            j.add("perms", perms);
            j.add("numbers", nums);
            j.addProperty("extras", m.extras.size());
            a.add(j);
        }
        return a;
    }

    /** Everyone with a rank set, plus everyone online. */
    static JsonArray players(MinecraftServer server) {
        Map<String, JsonObject> out = new LinkedHashMap<>();
        for (String key : Storage.get().keys(Ranks.USERS)) {
            UserData u = Storage.get().get(Ranks.USERS, key, UserData.class);
            if (u == null || u.rank == null || u.rank.isEmpty() || !Ranks.exists(u.rank)) continue;
            out.put(key, player(key, u.name, u.rank, false));
        }
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            String key = p.getUUID().toString();
            out.put(key, player(key, p.getGameProfile().getName(), Ranks.rankOf(p.getUUID()), true));
        }
        JsonArray a = new JsonArray();
        out.values().forEach(a::add);
        return a;
    }

    private static JsonObject player(String uuid, String name, String rank, boolean online) {
        JsonObject j = new JsonObject();
        j.addProperty("uuid", uuid);
        j.addProperty("name", name == null ? "" : name);
        j.addProperty("rank", rank);
        j.addProperty("online", online);
        return j;
    }

    private static JsonArray mods() {
        Map<String, JsonArray> byMod = new LinkedHashMap<>();
        List<NodeCatalog.Node> all = NodeCatalog.all();
        all.sort(Comparator.comparing((NodeCatalog.Node n) -> !n.mod().equals("elements_nexus")).thenComparing(NodeCatalog.Node::mod)
                .thenComparing(NodeCatalog.Node::node));
        for (NodeCatalog.Node n : all) {
            JsonObject j = new JsonObject();
            j.addProperty("node", n.node());
            j.addProperty("desc", n.desc());
            j.addProperty("group", n.group());
            j.addProperty("type", n.number() ? "int" : "bool");
            j.addProperty("tier", n.tier());
            if (n.def() instanceof Boolean b) j.addProperty("def", b);
            else if (n.def() instanceof Integer i) j.addProperty("def", i);
            byMod.computeIfAbsent(n.mod(), k -> new JsonArray()).add(j);
        }
        JsonArray a = new JsonArray();
        byMod.forEach((mod, nodes) -> {
            JsonObject m = new JsonObject();
            String name = NodeCatalog.modName(mod);
            m.addProperty("id", mod);
            m.addProperty("name", name);
            m.addProperty("sym", NodeCatalog.modSymbol(name));
            m.add("nodes", nodes);
            a.add(m);
        });
        return a;
    }

    // ---------- helpers ----------

    private static String relay() {
        return EditorConfig.RELAY_URL.get().trim().replaceAll("/+$", "");
    }

    private static String page() {
        String p = EditorConfig.PAGE_URL.get().trim();
        String defRelay = "https://nexus-editor-relay.tempest-a2e.workers.dev";
        if (!relay().equals(defRelay)) p += (p.contains("?") ? "&" : "?") + "relay=" + URLEncoder.encode(relay(), StandardCharsets.UTF_8);
        return p;
    }

    private static ScheduledExecutorService poller() {
        if (poller == null || poller.isShutdown()) {
            poller = Executors.newSingleThreadScheduledExecutor(r -> {
                Thread t = new Thread(r, "Nexus editor");
                t.setDaemon(true);
                return t;
            });
        }
        return poller;
    }

    private static void tell(MinecraftServer server, UUID owner, CommandSourceStack src, String msg) {
        ServerPlayer p = owner == null ? null : server.getPlayerList().getPlayer(owner);
        if (p != null) p.sendSystemMessage(Text.color(msg));
        else if (src != null && src.getPlayer() == null) src.sendSystemMessage(Text.color(msg));
        else ElementsNexus.LOGGER.info("[Nexus] {}", Text.color(msg).getString());
    }

    private static byte[] encrypt(byte[] key, byte[] plain) throws Exception {
        byte[] iv = new byte[12];
        RANDOM.nextBytes(iv);
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, iv));
        byte[] ct = c.doFinal(plain);
        byte[] out = new byte[12 + ct.length];
        System.arraycopy(iv, 0, out, 0, 12);
        System.arraycopy(ct, 0, out, 12, ct.length);
        return out;
    }

    private static byte[] decrypt(byte[] key, byte[] data) throws Exception {
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, data, 0, 12));
        return c.doFinal(data, 12, data.length - 12);
    }

    static JsonElement copy(JsonElement e) {
        return e == null ? null : e.deepCopy();
    }
}
