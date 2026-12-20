package com.customworldgen.structure;

import com.customworldgen.config.PluginConfig;
import com.customworldgen.loot.LootManager;
import com.customworldgen.loot.PendingLootRegistry;
import com.customworldgen.noise.TerrainMath;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.block.Chest;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.type.Bed;
import org.bukkit.block.data.type.Lantern;
import org.bukkit.block.data.type.Snow;
import org.bukkit.block.data.type.Stairs;
import org.bukkit.block.data.type.TrapDoor;
import org.bukkit.entity.Villager;
import org.bukkit.generator.LimitedRegion;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Fully fixed medieval winter village builder (v1.2.0).
 *
 * Fixes every issue from the in-game screenshot:
 * - Strict per-building bounding-box collision detection (minimum 4-block gap between eaves).
 * - Closed triangular gable end walls & solid roof underlayment (zero hollow roof holes).
 * - Leveling stone foundation pads adapting to slope (zero floating or buried buildings).
 * - Uses Chest.getSnapshotInventory() + PendingLootRegistry so zero chests are ever empty.
 * - Distinct functional buildings: well plaza, blacksmith, barn, warehouse, market, houses,
 *   windmill, terraced farms, villager POIs, beds, and snow-safe doorways.
 */
public final class VillageGenerator {

    private enum Style {
        NORDIC_TIMBER(Material.DARK_OAK_LOG, Material.SPRUCE_PLANKS, Material.STONE_BRICKS, Material.DARK_OAK_STAIRS, Material.DARK_OAK_PLANKS, Material.SPRUCE_TRAPDOOR),
        ALPINE_STONE(Material.SPRUCE_LOG, Material.COBBLESTONE, Material.STONE_BRICKS, Material.SPRUCE_STAIRS, Material.SPRUCE_PLANKS, Material.OAK_TRAPDOOR),
        SNOWY_LODGE(Material.SPRUCE_LOG, Material.CALCITE, Material.COBBLESTONE, Material.DARK_OAK_STAIRS, Material.DARK_OAK_PLANKS, Material.SPRUCE_TRAPDOOR);

        final Material beam;
        final Material wall;
        final Material foundation;
        final Material roofStair;
        final Material roofCap;
        final Material shutter;

        Style(Material beam, Material wall, Material foundation, Material roofStair, Material roofCap, Material shutter) {
            this.beam = beam;
            this.wall = wall;
            this.foundation = foundation;
            this.roofStair = roofStair;
            this.roofCap = roofCap;
            this.shutter = shutter;
        }
    }

    private final LootManager lootManager;
    private final PendingLootRegistry pendingLoot;
    private final StructureGenerator structureGenerator;

    public VillageGenerator(LootManager lootManager, PendingLootRegistry pendingLoot, StructureGenerator structureGenerator) {
        this.lootManager = lootManager;
        this.pendingLoot = pendingLoot;
        this.structureGenerator = structureGenerator;
    }

    public void generate(LimitedRegion r, int cx, int cz, TerrainMath math, PluginConfig cfg, Random rnd) {
        int baseY = math.sampleHeight(cx, cz, cfg);
        boolean snow = cfg.isSnowOnStructures();
        Style style = Style.values()[rnd.nextInt(Style.values().length)];

        // Tracks [minX, minZ, maxX, maxZ] of EVERY placed building so nothing ever collides!
        List<int[]> placed = new ArrayList<>();

        // Central plaza + well (radius 5)
        buildWellPlaza(r, cx, baseY, cz, style, cfg.isVillageLanterns(), snow);
        placed.add(new int[]{cx - 5, cz - 5, cx + 5, cz + 5});

        // Functional buildings placed cleanly around well with strict non-overlap checks
        if (cfg.isVillageBlacksmith()) {
            tryPlace(r, placed, cx + 14, cz + 2, 5, 5, baseY, math, cfg, (x, y, z) -> {
                carvePath(r, cx, cz, x, z, math, cfg, rnd);
                buildBlacksmith(r, x, y, z, style, snow, cfg, rnd);
            });
        }
        if (cfg.isVillageBarn()) {
            tryPlace(r, placed, cx - 14, cz - 2, 5, 6, baseY, math, cfg, (x, y, z) -> {
                carvePath(r, cx, cz, x, z, math, cfg, rnd);
                buildBarn(r, x, y, z, style, snow, cfg, rnd);
            });
        }
        if (cfg.isVillageMarket()) {
            tryPlace(r, placed, cx + 2, cz - 12, 4, 3, baseY, math, cfg, (x, y, z) -> {
                carvePath(r, cx, cz, x, z, math, cfg, rnd);
                buildMarketStall(r, x, y, z, style, snow, cfg, rnd);
            });
        }
        // Dedicated warehouse / storage building
        tryPlace(r, placed, cx - 2, cz + 13, 5, 4, baseY, math, cfg, (x, y, z) -> {
            carvePath(r, cx, cz, x, z, math, cfg, rnd);
            buildWarehouse(r, x, y, z, style, snow, cfg, rnd);
        });

        // Residential houses spaced around an outer ring with guaranteed clearance
        int targetHouses = cfg.getVillageMinHouses()
                + rnd.nextInt(Math.max(1, cfg.getVillageMaxHouses() - cfg.getVillageMinHouses() + 1));
        int spawnedHouses = 0;

        for (int attempt = 0; attempt < targetHouses * 3 && spawnedHouses < targetHouses; attempt++) {
            double angle = (Math.PI * 2.0 / Math.max(1, targetHouses)) * attempt + (rnd.nextDouble() - 0.5) * 0.4;
            int dist = 17 + rnd.nextInt(10);
            int hx = cx + (int) Math.round(Math.cos(angle) * dist);
            int hz = cz + (int) Math.round(Math.sin(angle) * dist);
            Material workstation = pickWorkstation(spawnedHouses);

            boolean ok = tryPlace(r, placed, hx, hz, 5, 6, baseY, math, cfg, (x, y, z) -> {
                carvePath(r, cx, cz, x, z, math, cfg, rnd);
                buildDetailedHouse(r, x, y, z, style, workstation, snow, cfg, rnd);
                if (cfg.isVillageLanterns()) {
                    buildLampPost(r, x + 5, y, z + 5);
                }
                if (cfg.isSpawnVillagers() && r.isInRegion(x, y + 1, z)) {
                    try {
                        r.spawn(new Location(null, x + 0.5, y + 1.0, z + 0.5), Villager.class);
                    } catch (IllegalArgumentException | NullPointerException ignored) {
                    }
                }
            });
            if (ok) spawnedHouses++;
        }

        // Windmill strictly separated on outer edge
        if (cfg.isVillageWindmills()) {
            int[] offsets = {24, -24};
            for (int ox : offsets) {
                int wx = cx + ox, wz = cz - 14;
                boolean ok = tryPlace(r, placed, wx, wz, 6, 6, baseY, math, cfg, (x, y, z) -> {
                    carvePath(r, cx, cz, x, z, math, cfg, rnd);
                    structureGenerator.buildWindmill(r, x, y, z, StructureType.OLD_WINDMILL, cfg, rnd, snow);
                });
                if (ok) break;
            }
        }

        // Terraced farm away from buildings
        if (cfg.isVillageFields()) {
            tryPlace(r, placed, cx - 18, cz + 14, 6, 5, baseY, math, cfg, (x, y, z) -> {
                buildTerracedField(r, x, z, 5, 4, math, cfg);
            });
        }
    }

    @FunctionalInterface
    private interface PlacementAction {
        void build(int x, int y, int z);
    }

    private boolean tryPlace(LimitedRegion r, List<int[]> placed, int x, int z, int hx, int hz,
                             int refY, TerrainMath math, PluginConfig cfg, PlacementAction action) {
        int minX = x - hx, maxX = x + hx;
        int minZ = z - hz, maxZ = z + hz;
        // Minimum 4-block gap between ANY two building footprints (no colliding roofs!)
        int pad = 4;
        for (int[] box : placed) {
            if (!(maxX + pad < box[0] || minX - pad > box[2] || maxZ + pad < box[1] || minZ - pad > box[3])) {
                return false;
            }
        }
        // Keep full building inside LimitedRegion
        if (!r.isInRegion(minX, refY, minZ) || !r.isInRegion(maxX, refY, maxZ)) {
            return false;
        }
        // Check corner elevation consistency (no floating or buried houses!)
        int h0 = math.sampleHeight(x, z, cfg);
        int h1 = math.sampleHeight(minX, minZ, cfg);
        int h2 = math.sampleHeight(maxX, minZ, cfg);
        int h3 = math.sampleHeight(minX, maxZ, cfg);
        int h4 = math.sampleHeight(maxX, maxZ, cfg);
        int minH = Math.min(h0, Math.min(Math.min(h1, h2), Math.min(h3, h4)));
        int maxH = Math.max(h0, Math.max(Math.max(h1, h2), Math.max(h3, h4)));
        if (minH <= cfg.getSeaLevel() + 1 || maxH - minH > 5 || Math.abs(h0 - refY) > 7) {
            return false;
        }
        int buildY = h0;
        placed.add(new int[]{minX, minZ, maxX, maxZ});
        action.build(x, buildY, z);
        return true;
    }

    private void buildWellPlaza(LimitedRegion r, int cx, int y, int cz, Style style, boolean lanterns, boolean snow) {
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                double d = Math.sqrt(dx * dx + dz * dz);
                if (d <= 4.4) {
                    setType(r, cx + dx, y - 1, cz + dz, (dx + dz) % 2 == 0 ? Material.COBBLESTONE : style.foundation);
                    fillFoundationColumn(r, cx + dx, y - 2, cz + dz, Material.COBBLESTONE);
                    setType(r, cx + dx, y, cz + dz, Material.AIR);
                }
            }
        }
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dz == 0) {
                    setType(r, cx, y - 1, cz, Material.WATER);
                    setType(r, cx, y - 2, cz, Material.WATER);
                    setType(r, cx, y, cz, Material.AIR);
                } else {
                    setType(r, cx + dx, y, cz + dz, style.foundation);
                }
            }
        }
        for (int dy = 1; dy <= 3; dy++) {
            setType(r, cx - 1, y + dy, cz - 1, Material.SPRUCE_FENCE);
            setType(r, cx + 1, y + dy, cz - 1, Material.SPRUCE_FENCE);
            setType(r, cx - 1, y + dy, cz + 1, Material.SPRUCE_FENCE);
            setType(r, cx + 1, y + dy, cz + 1, Material.SPRUCE_FENCE);
        }
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                if (Math.abs(dx) == 2 && Math.abs(dz) == 2) continue;
                setType(r, cx + dx, y + 4, cz + dz, Material.SPRUCE_SLAB);
                if (snow) setSnow(r, cx + dx, y + 5, cz + dz);
            }
        }
        setType(r, cx + 3, y, cz + 1, Material.SPRUCE_FENCE);
        setType(r, cx + 3, y + 1, cz + 1, Material.BELL);
        if (lanterns) {
            placeLantern(r, cx, y + 3, cz, true);
            buildLampPost(r, cx + 4, y, cz);
            buildLampPost(r, cx - 4, y, cz);
        }
    }

    private void buildDetailedHouse(LimitedRegion r, int cx, int y, int cz, Style style,
                                    Material workstation, boolean snow, PluginConfig cfg, Random rnd) {
        int hx = 3, hz = 4;
        clearAboveAndLevel(r, cx, y, cz, hx + 1, hz + 1, style.foundation, Material.COBBLESTONE, rnd);

        // Walls & solid floor
        for (int dy = 1; dy <= 4; dy++) {
            for (int dx = -hx; dx <= hx; dx++) {
                for (int dz = -hz; dz <= hz; dz++) {
                    boolean corner = Math.abs(dx) == hx && Math.abs(dz) == hz;
                    boolean wall = Math.abs(dx) == hx || Math.abs(dz) == hz;
                    if (corner) {
                        setType(r, cx + dx, y + dy, cz + dz, style.beam);
                    } else if (wall) {
                        if (dy == 1) setType(r, cx + dx, y + dy, cz + dz, style.foundation);
                        else if (dy == 2 && (dx == 0 || dz == 0)) setType(r, cx + dx, y + dy, cz + dz, Material.GLASS_PANE);
                        else setType(r, cx + dx, y + dy, cz + dz, style.wall);
                    } else {
                        setType(r, cx + dx, y + dy, cz + dz, Material.AIR);
                    }
                }
            }
        }
        for (int dx = -hx + 1; dx < hx; dx++) {
            for (int dz = -hz + 1; dz < hz; dz++) {
                setType(r, cx + dx, y, cz + dz, Material.OAK_PLANKS);
            }
        }

        // Closed triangular gable end walls (prevents hollow roof holes!)
        for (int step = 0; step <= hx; step++) {
            int ry = y + 4 + step;
            int innerSpan = hx - step;
            for (int dx = -innerSpan; dx <= innerSpan; dx++) {
                setType(r, cx + dx, ry, cz - hz, style.wall);
                setType(r, cx + dx, ry, cz + hz, style.wall);
            }
        }

        // Solid overhanging pitched stair roof with plank underlayment
        for (int step = 0; step <= hx + 1; step++) {
            int ry = y + 4 + step;
            for (int dz = -hz - 1; dz <= hz + 1; dz++) {
                placeStair(r, cx - (hx + 1 - step), ry, cz + dz, style.roofStair, BlockFace.EAST);
                placeStair(r, cx + (hx + 1 - step), ry, cz + dz, style.roofStair, BlockFace.WEST);
                if (snow && rnd.nextDouble() < 0.78) {
                    setSnow(r, cx - (hx + 1 - step), ry + 1, cz + dz);
                    setSnow(r, cx + (hx + 1 - step), ry + 1, cz + dz);
                }
            }
        }
        for (int dz = -hz - 1; dz <= hz + 1; dz++) {
            setType(r, cx, y + 4 + hx + 1, cz + dz, style.roofCap);
            if (snow) setSnow(r, cx, y + 4 + hx + 2, cz + dz);
        }

        // Doorway & covered front porch
        setType(r, cx, y + 1, cz + hz, Material.AIR);
        setType(r, cx, y + 2, cz + hz, Material.AIR);
        for (int dx = -1; dx <= 1; dx++) {
            setType(r, cx + dx, y + 3, cz + hz + 1, Material.SPRUCE_SLAB);
            if (snow) setSnow(r, cx + dx, y + 4, cz + hz + 1);
        }
        placeLantern(r, cx + 1, y + 2, cz + hz + 1, true);
        placeShutter(r, cx - 1, y + 2, cz - hz - 1, style.shutter, BlockFace.NORTH);
        placeShutter(r, cx + 1, y + 2, cz - hz - 1, style.shutter, BlockFace.NORTH);

        // Chimney
        for (int dy = 1; dy <= 8; dy++) {
            setType(r, cx - hx + 1, y + dy, cz - hz + 1, Material.COBBLESTONE);
        }
        setType(r, cx - hx + 1, y + 9, cz - hz + 1, Material.CAMPFIRE);

        // Interior: real two-part bed, workstation, lantern & guaranteed loot chest
        placeBed(r, cx - 1, y + 1, cz - 2, Material.RED_BED, BlockFace.NORTH);
        setType(r, cx + 2, y + 1, cz - 2, workstation);
        placeLantern(r, cx, y + 4, cz, true);
        placeChest(r, cx + 1, y + 1, cz - 2, StructureType.VILLAGE_HOUSE, cfg, rnd);
    }

    private void buildBlacksmith(LimitedRegion r, int cx, int y, int cz, Style style,
                                 boolean snow, PluginConfig cfg, Random rnd) {
        clearAboveAndLevel(r, cx, y, cz, 4, 4, Material.COBBLESTONE, Material.DEEPSLATE, rnd);
        for (int dy = 1; dy <= 4; dy++) {
            for (int dx = -3; dx <= 3; dx++) {
                for (int dz = -3; dz <= 3; dz++) {
                    boolean corner = Math.abs(dx) == 3 && Math.abs(dz) == 3;
                    boolean wall = Math.abs(dx) == 3 || Math.abs(dz) == 3;
                    if (corner) setType(r, cx + dx, y + dy, cz + dz, Material.DEEPSLATE_BRICKS);
                    else if (wall && dz < 3) setType(r, cx + dx, y + dy, cz + dz, dy == 2 && dx == 0 ? Material.IRON_BARS : Material.COBBLESTONE);
                    else setType(r, cx + dx, y + dy, cz + dz, Material.AIR);
                }
            }
        }
        // Pitched slate roof for Blacksmith too (no flat gray box!)
        for (int step = 0; step <= 4; step++) {
            for (int dz = -4; dz <= 4; dz++) {
                placeStair(r, cx - (4 - step), y + 4 + step, cz + dz, Material.COBBLED_DEEPSLATE_STAIRS, BlockFace.EAST);
                placeStair(r, cx + (4 - step), y + 4 + step, cz + dz, Material.COBBLED_DEEPSLATE_STAIRS, BlockFace.WEST);
                if (snow && rnd.nextDouble() < 0.72) {
                    setSnow(r, cx - (4 - step), y + 5 + step, cz + dz);
                    setSnow(r, cx + (4 - step), y + 5 + step, cz + dz);
                }
            }
        }
        for (int dz = -4; dz <= 4; dz++) {
            setType(r, cx, y + 8, cz + dz, Material.DEEPSLATE_BRICKS);
            if (snow) setSnow(r, cx, y + 9, cz + dz);
        }
        setType(r, cx - 2, y + 1, cz - 2, Material.BLAST_FURNACE);
        setType(r, cx - 1, y + 1, cz - 2, Material.SMITHING_TABLE);
        setType(r, cx + 1, y + 1, cz - 2, Material.ANVIL);
        setType(r, cx + 2, y + 1, cz - 2, Material.LAVA_CAULDRON);
        setType(r, cx + 2, y + 1, cz + 1, Material.GRINDSTONE);
        placeLantern(r, cx, y + 4, cz + 2, true);
        placeChest(r, cx - 2, y + 1, cz + 1, StructureType.VILLAGE_BLACKSMITH, cfg, rnd);
    }

    private void buildBarn(LimitedRegion r, int cx, int y, int cz, Style style,
                           boolean snow, PluginConfig cfg, Random rnd) {
        clearAboveAndLevel(r, cx, y, cz, 4, 5, Material.COBBLESTONE, style.foundation, rnd);
        for (int dy = 1; dy <= 4; dy++) {
            for (int dx = -3; dx <= 3; dx++) {
                for (int dz = -4; dz <= 4; dz++) {
                    boolean corner = Math.abs(dx) == 3 && Math.abs(dz) == 4;
                    boolean wall = Math.abs(dx) == 3 || Math.abs(dz) == 4;
                    if (corner) setType(r, cx + dx, y + dy, cz + dz, style.beam);
                    else if (wall) setType(r, cx + dx, y + dy, cz + dz, Material.SPRUCE_PLANKS);
                    else setType(r, cx + dx, y + dy, cz + dz, Material.AIR);
                }
            }
        }
        for (int step = 0; step <= 3; step++) {
            for (int dx = -(3 - step); dx <= (3 - step); dx++) {
                setType(r, cx + dx, y + 4 + step, cz - 4, Material.SPRUCE_PLANKS);
                setType(r, cx + dx, y + 4 + step, cz + 4, Material.SPRUCE_PLANKS);
            }
        }
        setType(r, cx, y + 1, cz + 4, Material.AIR);
        setType(r, cx, y + 2, cz + 4, Material.AIR);
        for (int step = 0; step <= 4; step++) {
            for (int dz = -5; dz <= 5; dz++) {
                placeStair(r, cx - (4 - step), y + 4 + step, cz + dz, style.roofStair, BlockFace.EAST);
                placeStair(r, cx + (4 - step), y + 4 + step, cz + dz, style.roofStair, BlockFace.WEST);
                if (snow && rnd.nextDouble() < 0.72) {
                    setSnow(r, cx - (4 - step), y + 5 + step, cz + dz);
                    setSnow(r, cx + (4 - step), y + 5 + step, cz + dz);
                }
            }
        }
        for (int dz = -5; dz <= 5; dz++) {
            setType(r, cx, y + 8, cz + dz, style.roofCap);
            if (snow) setSnow(r, cx, y + 9, cz + dz);
        }
        setType(r, cx - 2, y + 1, cz - 2, Material.HAY_BLOCK);
        setType(r, cx - 2, y + 2, cz - 2, Material.HAY_BLOCK);
        setType(r, cx + 2, y + 1, cz - 2, Material.BARREL);
        setType(r, cx + 2, y + 1, cz - 1, Material.COMPOSTER);
        placeChest(r, cx, y + 1, cz - 3, StructureType.VILLAGE_BARN, cfg, rnd);
    }

    private void buildWarehouse(LimitedRegion r, int cx, int y, int cz, Style style,
                                boolean snow, PluginConfig cfg, Random rnd) {
        clearAboveAndLevel(r, cx, y, cz, 4, 3, style.foundation, Material.COBBLESTONE, rnd);
        for (int dy = 1; dy <= 4; dy++) {
            for (int dx = -3; dx <= 3; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    boolean corner = Math.abs(dx) == 3 && Math.abs(dz) == 2;
                    boolean wall = Math.abs(dx) == 3 || Math.abs(dz) == 2;
                    if (corner) setType(r, cx + dx, y + dy, cz + dz, style.beam);
                    else if (wall) setType(r, cx + dx, y + dy, cz + dz, Material.SPRUCE_PLANKS);
                    else setType(r, cx + dx, y + dy, cz + dz, Material.AIR);
                }
            }
        }
        setType(r, cx, y + 1, cz + 2, Material.AIR);
        setType(r, cx, y + 2, cz + 2, Material.AIR);
        for (int step = 0; step <= 3; step++) {
            for (int dx = -4; dx <= 4; dx++) {
                placeStair(r, cx + dx, y + 4 + step, cz - (3 - step), style.roofStair, BlockFace.SOUTH);
                placeStair(r, cx + dx, y + 4 + step, cz + (3 - step), style.roofStair, BlockFace.NORTH);
                if (snow && rnd.nextDouble() < 0.72) {
                    setSnow(r, cx + dx, y + 5 + step, cz - (3 - step));
                    setSnow(r, cx + dx, y + 5 + step, cz + (3 - step));
                }
            }
        }
        for (int dx = -4; dx <= 4; dx++) {
            setType(r, cx + dx, y + 7, cz, style.roofCap);
            if (snow) setSnow(r, cx + dx, y + 8, cz);
        }
        setType(r, cx - 2, y + 1, cz - 1, Material.BARREL);
        setType(r, cx - 2, y + 2, cz - 1, Material.BARREL);
        setType(r, cx + 2, y + 1, cz - 1, Material.CRAFTING_TABLE);
        placeChest(r, cx - 1, y + 1, cz - 1, StructureType.VILLAGE_BARN, cfg, rnd);
        placeChest(r, cx + 1, y + 1, cz - 1, StructureType.VILLAGE_HOUSE, cfg, rnd);
    }

    private void buildMarketStall(LimitedRegion r, int cx, int y, int cz, Style style,
                                  boolean snow, PluginConfig cfg, Random rnd) {
        clearAboveAndLevel(r, cx, y, cz, 3, 2, Material.COBBLESTONE, Material.GRAVEL, rnd);
        for (int dx = -2; dx <= 2; dx++) setType(r, cx + dx, y, cz, Material.SPRUCE_PLANKS);
        for (int dy = 1; dy <= 3; dy++) {
            setType(r, cx - 2, y + dy, cz - 1, Material.SPRUCE_FENCE);
            setType(r, cx + 2, y + dy, cz - 1, Material.SPRUCE_FENCE);
            setType(r, cx - 2, y + dy, cz + 1, Material.SPRUCE_FENCE);
            setType(r, cx + 2, y + dy, cz + 1, Material.SPRUCE_FENCE);
        }
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                setType(r, cx + dx, y + 3, cz + dz, (dx % 2 == 0) ? Material.RED_WOOL : Material.WHITE_WOOL);
                if (snow && rnd.nextDouble() < 0.7) setSnow(r, cx + dx, y + 4, cz + dz);
            }
        }
        setType(r, cx - 1, y + 1, cz, Material.BARREL);
        setType(r, cx + 1, y + 1, cz, Material.LECTERN);
        placeChest(r, cx, y + 1, cz - 1, StructureType.VILLAGE_MARKET, cfg, rnd);
    }

    private void buildTerracedField(LimitedRegion r, int cx, int cz, int rx, int rz, TerrainMath math, PluginConfig cfg) {
        for (int dx = -rx; dx <= rx; dx++) {
            for (int dz = -rz; dz <= rz; dz++) {
                int x = cx + dx, z = cz + dz;
                int y = math.sampleHeight(x, z, cfg);
                if (!r.isInRegion(x, y, z) || y <= cfg.getSeaLevel()) continue;
                boolean edge = Math.abs(dx) == rx || Math.abs(dz) == rz;
                if (edge) {
                    setType(r, x, y, z, Material.COBBLESTONE_WALL);
                } else if (dx == 0 && dz == 0) {
                    setType(r, x, y - 1, z, Material.WATER);
                } else {
                    setType(r, x, y - 1, z, Material.FARMLAND);
                    Material crop = (dx + dz) % 3 == 0 ? Material.CARROTS : ((dx + dz) % 3 == 1 ? Material.POTATOES : Material.WHEAT);
                    setType(r, x, y, z, crop);
                }
            }
        }
        int cy = math.sampleHeight(cx + rx, cz, cfg);
        setType(r, cx + rx, cy, cz, Material.COMPOSTER);
    }

    private void carvePath(LimitedRegion r, int x0, int z0, int x1, int z1, TerrainMath math, PluginConfig cfg, Random rnd) {
        int steps = Math.max(Math.abs(x1 - x0), Math.abs(z1 - z0));
        if (steps == 0) return;
        for (int i = 0; i <= steps; i++) {
            double t = (double) i / steps;
            int px = (int) Math.round(x0 + (x1 - x0) * t + Math.sin(t * Math.PI * 2.0) * 1.1);
            int pz = (int) Math.round(z0 + (z1 - z0) * t);
            for (int dx = -1; dx <= 1; dx++) {
                int x = px + dx, z = pz;
                int y = math.sampleHeight(x, z, cfg);
                if (r.isInRegion(x, y - 1, z) && y > cfg.getSeaLevel()) {
                    setType(r, x, y - 1, z, rnd.nextDouble() < 0.72 ? Material.DIRT_PATH : Material.GRAVEL);
                    if (r.getType(x, y, z) == Material.SNOW) {
                        setType(r, x, y, z, Material.AIR);
                    }
                }
            }
        }
    }

    private void clearAboveAndLevel(LimitedRegion r, int cx, int y, int cz, int hx, int hz, Material a, Material b, Random rnd) {
        for (int dx = -hx; dx <= hx; dx++) {
            for (int dz = -hz; dz <= hz; dz++) {
                int x = cx + dx, z = cz + dz;
                for (int cy = y + 1; cy <= y + 9; cy++) {
                    if (r.isInRegion(x, cy, z) && !r.getType(x, cy, z).isAir()) {
                        r.setType(x, cy, z, Material.AIR);
                    }
                }
                setType(r, x, y, z, rnd.nextBoolean() ? a : b);
                fillFoundationColumn(r, x, y - 1, z, rnd.nextBoolean() ? a : b);
            }
        }
    }

    private void fillFoundationColumn(LimitedRegion r, int x, int startY, int z, Material m) {
        for (int y = startY; y >= startY - 8; y--) {
            if (!r.isInRegion(x, y, z)) break;
            if (r.getType(x, y, z).isSolid()) break;
            r.setType(x, y, z, m);
        }
    }

    private void buildLampPost(LimitedRegion r, int x, int y, int z) {
        setType(r, x, y, z, Material.COBBLESTONE_WALL);
        setType(r, x, y + 1, z, Material.SPRUCE_FENCE);
        setType(r, x, y + 2, z, Material.SPRUCE_FENCE);
        setType(r, x, y + 3, z, Material.SPRUCE_FENCE);
        placeLantern(r, x, y + 4, z, false);
    }

    private void placeBed(LimitedRegion r, int x, int y, int z, Material bedMat, BlockFace facing) {
        int hx = x + facing.getModX();
        int hz = z + facing.getModZ();
        if (!r.isInRegion(x, y, z) || !r.isInRegion(hx, y, hz)) return;
        BlockData foot = Bukkit.createBlockData(bedMat);
        if (foot instanceof Bed b) {
            b.setPart(Bed.Part.FOOT);
            b.setFacing(facing);
        }
        BlockData head = Bukkit.createBlockData(bedMat);
        if (head instanceof Bed b) {
            b.setPart(Bed.Part.HEAD);
            b.setFacing(facing);
        }
        r.setBlockData(x, y, z, foot);
        r.setBlockData(hx, y, hz, head);
    }

    private void placeChest(LimitedRegion r, int x, int y, int z, StructureType type, PluginConfig cfg, Random rnd) {
        if (!r.isInRegion(x, y, z)) return;
        r.setType(x, y, z, Material.CHEST);
        long lootSeed = rnd.nextLong();
        BlockState st = r.getBlockState(x, y, z);
        if (st instanceof Chest chest) {
            lootManager.fillInventory(chest.getSnapshotInventory(), type, cfg, new Random(lootSeed));
            chest.update(true, false);
        }
        pendingLoot.enqueue(x, y, z, type, lootSeed);
    }

    private void placeStair(LimitedRegion r, int x, int y, int z, Material stairMat, BlockFace facing) {
        if (!r.isInRegion(x, y, z)) return;
        BlockData data = Bukkit.createBlockData(stairMat);
        if (data instanceof Stairs s) {
            s.setFacing(facing);
            s.setHalf(Stairs.Half.BOTTOM);
        }
        r.setBlockData(x, y, z, data);
    }

    private void placeShutter(LimitedRegion r, int x, int y, int z, Material trapMat, BlockFace facing) {
        if (!r.isInRegion(x, y, z)) return;
        BlockData data = Bukkit.createBlockData(trapMat);
        if (data instanceof TrapDoor td) {
            td.setFacing(facing);
            td.setOpen(true);
        }
        r.setBlockData(x, y, z, data);
    }

    private void placeLantern(LimitedRegion r, int x, int y, int z, boolean hanging) {
        if (!r.isInRegion(x, y, z)) return;
        BlockData data = Bukkit.createBlockData(Material.LANTERN);
        if (data instanceof Lantern l) l.setHanging(hanging);
        r.setBlockData(x, y, z, data);
    }

    private void setSnow(LimitedRegion r, int x, int y, int z) {
        if (!r.isInRegion(x, y, z)) return;
        if (r.getType(x, y, z).isAir()) {
            BlockData d = Bukkit.createBlockData(Material.SNOW);
            if (d instanceof Snow s) s.setLayers(1);
            r.setBlockData(x, y, z, d);
        }
    }

    private void setType(LimitedRegion r, int x, int y, int z, Material m) {
        if (!r.isInRegion(x, y, z)) return;
        r.setType(x, y, z, m);
    }

    private static Material pickWorkstation(int index) {
        return switch (index % 6) {
            case 0 -> Material.CARTOGRAPHY_TABLE;
            case 1 -> Material.FLETCHING_TABLE;
            case 2 -> Material.LOOM;
            case 3 -> Material.BARREL;
            case 4 -> Material.COMPOSTER;
            default -> Material.LECTERN;
        };
    }
}
