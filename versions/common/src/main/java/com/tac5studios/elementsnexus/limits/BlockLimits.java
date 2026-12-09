package com.tac5studios.elementsnexus.limits;

import com.tac5studios.elementsnexus.ElementsNexus;
import com.tac5studios.elementsnexus.config.Features;
import com.tac5studios.elementsnexus.config.LimitsConfig;
import com.tac5studios.elementsnexus.perms.Perm;
import com.tac5studios.elementsnexus.util.Text;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.event.level.BlockEvent;

import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Per-chunk block limits (features.toml [block_limits], numbers in limits.toml [blocks]).
 * Only new placements by players are refused; nothing already placed is removed.
 * Players with nexus.limits.bypass ignore them.
 * <p>
 * Elements: Claims has the same limits; when it's installed the overlap guard turns these off.
 */
@EventBusSubscriber(modid = ElementsNexus.MOD_ID, value = Dist.DEDICATED_SERVER)
@SuppressWarnings("unused") // handlers are called by the event bus
public final class BlockLimits {

    private static final String F = "block_limits";

    private record Builtin(String label, ModConfigSpec.IntValue max, Set<Block> blocks) {}

    private static List<Builtin> builtins;

    private BlockLimits() {}

    private static List<Builtin> builtins() {
        if (builtins == null) {
            builtins = List.of(
                    new Builtin("hoppers", LimitsConfig.HOPPERS, Set.of(Blocks.HOPPER)),
                    new Builtin("observers", LimitsConfig.OBSERVERS, Set.of(Blocks.OBSERVER)),
                    new Builtin("pistons", LimitsConfig.PISTONS, Set.of(Blocks.PISTON, Blocks.STICKY_PISTON)),
                    new Builtin("comparators", LimitsConfig.COMPARATORS, Set.of(Blocks.COMPARATOR)),
                    new Builtin("repeaters", LimitsConfig.REPEATERS, Set.of(Blocks.REPEATER)),
                    new Builtin("droppers and dispensers", LimitsConfig.DROPPERS, Set.of(Blocks.DROPPER, Blocks.DISPENSER)),
                    new Builtin("redstone lamps", LimitsConfig.LAMPS, Set.of(Blocks.REDSTONE_LAMP)),
                    new Builtin("furnaces", LimitsConfig.FURNACES, Set.of(Blocks.FURNACE, Blocks.BLAST_FURNACE, Blocks.SMOKER)),
                    new Builtin("beacons", LimitsConfig.BEACONS, Set.of(Blocks.BEACON)),
                    new Builtin("spawners", LimitsConfig.SPAWNERS, Set.of(Blocks.SPAWNER)));
        }
        return builtins;
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onPlace(BlockEvent.EntityPlaceEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || !(e.getLevel() instanceof Level level)) return;
        if (!Features.on(F) || Perm.has(p, Perm.LIMITS_BYPASS)) return;
        String why = refusal(level, e.getPos(), e.getPlacedBlock());
        if (why == null) return;
        e.setCanceled(true);
        p.displayClientMessage(Text.color(why), true);
        p.inventoryMenu.sendAllDataToRemote();
    }

    /** The refusal text when the chunk is now over a limit for this block (the new block is already counted), else null. */
    private static String refusal(Level level, BlockPos pos, BlockState placed) {
        LevelChunk chunk = level.getChunkAt(pos);
        for (Builtin b : builtins()) {
            if (!b.blocks().contains(placed.getBlock())) continue;
            String why = check(chunk, placed, s -> b.blocks().contains(s.getBlock()), b.max().get(), b.label());
            if (why != null) return why;
        }
        for (String entry : LimitsConfig.CUSTOM_BLOCKS.get()) {
            int eq = entry.lastIndexOf('=');
            if (eq <= 0) continue;
            String target = entry.substring(0, eq).trim();
            int max;
            try {
                max = Integer.parseInt(entry.substring(eq + 1).trim());
            } catch (NumberFormatException ex) {
                continue;
            }
            Predicate<BlockState> test = matcher(target);
            if (test == null || !test.test(placed)) continue;
            String why = check(chunk, placed, test, max, label(target));
            if (why != null) return why;
        }
        return null;
    }

    private static String check(LevelChunk chunk, BlockState placed, Predicate<BlockState> test, int max, String label) {
        if (max < 0 || count(chunk, placed, test) <= max) return null;
        return LimitsConfig.MSG_BLOCKS.get().replace("{limit}", label).replace("{max}", String.valueOf(max));
    }

    private static Predicate<BlockState> matcher(String target) {
        if (target.startsWith("#")) {
            ResourceLocation rl = ResourceLocation.tryParse(target.substring(1));
            if (rl == null) return null;
            TagKey<Block> tag = TagKey.create(Registries.BLOCK, rl);
            return s -> s.is(tag);
        }
        ResourceLocation rl = ResourceLocation.tryParse(target);
        if (rl == null || !BuiltInRegistries.BLOCK.containsKey(rl)) return null;
        Block block = BuiltInRegistries.BLOCK.getValue(rl);
        return s -> s.is(block);
    }

    /** "create:mechanical_drill" -> "mechanical drills" style label for the message. */
    private static String label(String target) {
        String s = target.startsWith("#") ? target.substring(1) : target;
        int c = s.indexOf(':');
        return (c >= 0 ? s.substring(c + 1) : s).replace('_', ' ').replace('/', ' ');
    }

    /**
     * Matching blocks in the chunk. Blocks with a block entity are counted from the chunk's block entity list;
     * others from the section palettes, skipping sections that can't hold the block.
     */
    private static int count(LevelChunk chunk, BlockState placed, Predicate<BlockState> test) {
        int n = 0;
        if (placed.hasBlockEntity()) {
            for (BlockEntity be : chunk.getBlockEntities().values()) if (test.test(be.getBlockState())) n++;
            return n;
        }
        for (LevelChunkSection sec : chunk.getSections()) {
            if (sec == null || sec.hasOnlyAir() || !sec.maybeHas(test)) continue;
            for (int y = 0; y < 16; y++)
                for (int z = 0; z < 16; z++)
                    for (int x = 0; x < 16; x++)
                        if (test.test(sec.getBlockState(x, y, z))) n++;
        }
        return n;
    }
}
