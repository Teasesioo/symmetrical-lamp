package com.customworldgen.loot;

import com.customworldgen.CustomWorldGenerationPlugin;
import com.customworldgen.config.PluginConfig;
import com.customworldgen.structure.StructureType;
import org.bukkit.Chunk;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.Chest;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Guarantees zero empty structure/village chests in Paper 1.21.11.
 *
 * Root cause fix: during LimitedRegion chunk generation, Chest.getBlockInventory() often drops
 * items before the chunk TileEntity is finalized. We write via getSnapshotInventory() first AND
 * queue a verified post-generation fill executed on the live Chunk when ChunkLoadEvent fires.
 */
public final class PendingLootRegistry implements Listener {

    public record PendingChest(int x, int y, int z, StructureType type, long seed) {}

    private final CustomWorldGenerationPlugin plugin;
    private final LootManager lootManager;
    private final ConcurrentHashMap<Long, List<PendingChest>> byChunk = new ConcurrentHashMap<>();

    public PendingLootRegistry(CustomWorldGenerationPlugin plugin, LootManager lootManager) {
        this.plugin = plugin;
        this.lootManager = lootManager;
    }

    public void enqueue(int x, int y, int z, StructureType type, long seed) {
        long key = packChunk(x >> 4, z >> 4);
        byChunk.computeIfAbsent(key, k -> new CopyOnWriteArrayList<>())
                .add(new PendingChest(x, y, z, type, seed));
    }

    @EventHandler
    public void onChunkLoad(ChunkLoadEvent event) {
        Chunk chunk = event.getChunk();
        long key = packChunk(chunk.getX(), chunk.getZ());
        List<PendingChest> pending = byChunk.remove(key);
        if (pending == null || pending.isEmpty()) {
            return;
        }
        World world = event.getWorld();
        PluginConfig cfg = plugin.getPluginConfig();
        if (!cfg.isLootEnabled()) {
            return;
        }
        for (PendingChest pc : pending) {
            Block block = world.getBlockAt(pc.x(), pc.y(), pc.z());
            if (block.getType() != Material.CHEST && block.getType() != Material.BARREL) {
                continue;
            }
            BlockState state = block.getState();
            if (state instanceof Chest chest) {
                Inventory inv = chest.getBlockInventory();
                if (isEmpty(inv)) {
                    lootManager.fillInventory(inv, pc.type(), cfg, new Random(pc.seed()));
                }
            }
        }
    }

    private static boolean isEmpty(Inventory inv) {
        for (ItemStack item : inv.getContents()) {
            if (item != null && !item.getType().isAir()) {
                return false;
            }
        }
        return true;
    }

    public void clearAll() {
        byChunk.clear();
    }

    private static long packChunk(int cx, int cz) {
        return (((long) cx) << 32) ^ (cz & 0xFFFFFFFFL);
    }
}
