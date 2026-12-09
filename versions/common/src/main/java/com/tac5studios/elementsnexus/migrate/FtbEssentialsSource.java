package com.tac5studios.elementsnexus.migrate;

import com.tac5studios.elementsnexus.compat.V;
import com.tac5studios.elementsnexus.teleport.Teleports.Spot;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.stream.Stream;

/** FTB Essentials: world/ftbessentials/playerdata/<uuid>.snbt and data.snbt. */
public class FtbEssentialsSource implements Migrations.Source {

    @Override public String id() { return "ftb_essentials"; }
    @Override public String label() { return "FTB Essentials"; }

    private static Path dir(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve("ftbessentials");
    }

    @Override
    public boolean found(MinecraftServer server) {
        return Files.isDirectory(dir(server));
    }

    @Override
    public void run(Importer im) throws Exception {
        Path players = dir(im.server).resolve("playerdata");
        if (Files.isDirectory(players)) {
            try (Stream<Path> files = Files.list(players)) {
                for (Path f : (Iterable<Path>) files::iterator) {
                    String name = f.getFileName().toString();
                    if (!name.endsWith(".snbt")) continue;
                    UUID id = Importer.uuid(name.substring(0, name.length() - 5));
                    CompoundTag t = Snbt.read(im, f);
                    if (id == null || t == null) continue;
                    CompoundTag homes = V.C.nbtCompound(t, "homes");
                    for (String h : V.C.nbtKeys(homes)) im.home(id, h, spot(V.C.nbtCompound(homes, h)));
                    if (t.contains("nick")) im.nick(id, V.C.nbtString(t, "nick"));
                    if (V.C.nbtBool(t, "muted")) im.mute(id, 0, "Imported from FTB Essentials", "");
                }
            }
        }
        CompoundTag data = Snbt.read(im, dir(im.server).resolve("data.snbt"));
        if (data != null) {
            CompoundTag warps = V.C.nbtCompound(data, "warps");
            for (String w : V.C.nbtKeys(warps)) im.warp(w, spot(V.C.nbtCompound(warps, w)));
            if (!V.C.nbtCompound(data, "kits").isEmpty()) im.note("FTB Essentials kits were not imported. Make them again with /kit create.");
        }
    }

    /** FTB saves block positions, so stand in the middle of the block. */
    private static Spot spot(CompoundTag t) {
        if (!t.contains("x")) return null;
        String dim = V.C.nbtString(t, "dim");
        if (dim.isEmpty()) dim = "minecraft:overworld";
        return new Spot(dim, V.C.nbtInt(t, "x") + 0.5, V.C.nbtInt(t, "y"), V.C.nbtInt(t, "z") + 0.5, V.C.nbtFloat(t, "yRot"), V.C.nbtFloat(t, "xRot"));
    }
}
