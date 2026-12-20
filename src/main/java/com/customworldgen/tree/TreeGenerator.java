package com.customworldgen.tree;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.type.Leaves;
import org.bukkit.block.data.type.Snow;
import org.bukkit.generator.LimitedRegion;

import java.util.Random;

/**
 * Fully reworked lush, proportional, asymmetric custom tree builders.
 *
 * Fixes the "thin matchstick" silhouettes seen in v1.1.0:
 * - Spruces/pines now have thick flared root buttresses, short natural lower trunks (2-5 blocks),
 *   wide tiered spreading branches, and full voluminous snowy crowns.
 * - Birches have thick pale mottled bases (birch/diorite/calcite), sturdy forked trunks,
 *   and layered broad leafy canopies.
 * - Sakura, autumn, and decorative organic trees have rich balanced proportions and persistent leaves.
 */
public final class TreeGenerator {

    private static final BlockFace[] CARDINALS = {BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST};

    private TreeGenerator() {}

    public static void generate(LimitedRegion region, int x, int y, int z, TreeStyle style, Random random, boolean snowOnLeaves) {
        if (!canSupportTree(region, x, y - 1, z)) {
            return;
        }
        anchorDown(region, x, y - 1, z, Material.DIRT);

        switch (style) {
            case TALL_NARROW_SPRUCE -> buildTallSpruce(region, x, y, z, random, snowOnLeaves);
            case WIDE_LOW_SPRUCE -> buildWideLowSpruce(region, x, y, z, random, snowOnLeaves);
            case GNARLED_SPRUCE -> buildGnarledSpruce(region, x, y, z, random, snowOnLeaves);
            case SPARSE_ASYMMETRIC_SPRUCE -> buildLushTieredSpruce(region, x, y, z, random, snowOnLeaves);
            case SLENDER_MOTTLED_SPRUCE -> buildFullAlpinePine(region, x, y, z, random, snowOnLeaves);
            case DETAILED_BIRCH -> buildDetailedBirch(region, x, y, z, random, snowOnLeaves);
            case CURVED_BRANCHING_BIRCH -> buildCurvedBranchingBirch(region, x, y, z, random, snowOnLeaves);
            case BROAD_CANOPY_BIRCH -> buildBroadCanopyBirch(region, x, y, z, random, snowOnLeaves);
            case SAKURA_COMPACT -> buildSakuraCompact(region, x, y, z, random, snowOnLeaves);
            case SAKURA_CURVED -> buildSakuraCurved(region, x, y, z, random, snowOnLeaves);
            case SAKURA_TALL_TIERED -> buildSakuraTallTiered(region, x, y, z, random, snowOnLeaves);
            case AUTUMN_SWEEPING -> buildAutumnSweeping(region, x, y, z, random, snowOnLeaves);
            case DECORATIVE_ORGANIC -> buildDecorativeOrganic(region, x, y, z, random, snowOnLeaves);
            case TWIN_TRUNK_ORGANIC -> buildTwinTrunkOrganic(region, x, y, z, random, snowOnLeaves);
        }
    }

    /** Tall, stately alpine spruce with thick 2x2 lower trunk and lush layered boughs starting low. */
    private static void buildTallSpruce(LimitedRegion r, int x, int y, int z, Random rnd, boolean snow) {
        int height = 16 + rnd.nextInt(7);
        Material[] trunk = {Material.SPRUCE_LOG, Material.DARK_OAK_LOG};
        // Sturdy flared 2x2 + buttress base (prevents thin matchstick look)
        for (int dy = 0; dy < Math.min(6, height / 2); dy++) {
            setLog(r, x, y + dy, z, pick(rnd, trunk));
            setLog(r, x + 1, y + dy, z, pick(rnd, trunk));
            setLog(r, x, y + dy, z + 1, pick(rnd, trunk));
            setLog(r, x + 1, y + dy, z + 1, pick(rnd, trunk));
            if (dy == 0) {
                anchorDown(r, x + 1, y - 1, z, Material.DIRT);
                anchorDown(r, x, y - 1, z + 1, Material.DIRT);
                anchorDown(r, x + 1, y - 1, z + 1, Material.DIRT);
            }
        }
        for (int dy = 0; dy < height; dy++) {
            setLog(r, x, y + dy, z, dy < 5 ? pick(rnd, trunk) : Material.SPRUCE_LOG);
        }
        // Rich tiered crown starting only 3-4 blocks up!
        int crownStart = 3 + rnd.nextInt(2);
        Material[] leaves = {Material.SPRUCE_LEAVES, Material.DARK_OAK_LEAVES};
        for (int dy = crownStart; dy <= height + 2; dy++) {
            double p = (double) (dy - crownStart) / Math.max(1, height + 2 - crownStart);
            int maxR = (int) Math.round((1.0 - p) * 4.4);
            // Alternate wider & slightly narrower tiers for authentic spruce boughs
            int tierR = (dy - crownStart) % 3 == 2 ? Math.max(1, maxR - 1) : maxR;
            placeOrganicDisk(r, x, y + dy, z, Math.max(0, tierR), 0.80, leaves, rnd, snow && p > 0.15);
            // Protruding branch logs inside wide lower tiers
            if (dy < height - 5 && (dy - crownStart) % 3 == 0 && tierR >= 3) {
                for (BlockFace f : CARDINALS) {
                    if (rnd.nextDouble() < 0.75) {
                        setLog(r, x + f.getModX(), y + dy, z + f.getModZ(), Material.SPRUCE_LOG);
                        setLog(r, x + f.getModX() * 2, y + dy, z + f.getModZ() * 2, Material.SPRUCE_FENCE);
                    }
                }
            }
        }
        setLeaf(r, x, y + height + 3, z, Material.SPRUCE_LEAVES, snow);
        setLeaf(r, x, y + height + 4, z, Material.SPRUCE_LEAVES, snow);
    }

    /** Broad, cozy snow-laden low spruce. */
    private static void buildWideLowSpruce(LimitedRegion r, int x, int y, int z, Random rnd, boolean snow) {
        int height = 10 + rnd.nextInt(4);
        for (BlockFace f : CARDINALS) {
            setLog(r, x + f.getModX(), y, z + f.getModZ(), Material.SPRUCE_LOG);
            anchorDown(r, x + f.getModX(), y - 1, z + f.getModZ(), Material.DIRT);
        }
        for (int dy = 0; dy < height; dy++) {
            setLog(r, x, y + dy, z, Material.SPRUCE_LOG);
        }
        Material[] leaves = {Material.SPRUCE_LEAVES, Material.DARK_OAK_LEAVES};
        for (int dy = 2; dy <= height + 1; dy++) {
            double p = (double) (dy - 2) / Math.max(1, height - 1);
            int rad = (int) Math.ceil((1.0 - p) * 4.3);
            if (dy % 2 == 1 && rad > 1) rad--;
            placeOrganicDisk(r, x, y + dy, z, Math.max(0, rad), 0.84, leaves, rnd, snow);
        }
        setLeaf(r, x, y + height + 2, z, Material.SPRUCE_LEAVES, snow);
    }

    /** Full leaning mountain spruce with thick trunk and wind-swept dense boughs. */
    private static void buildGnarledSpruce(LimitedRegion r, int x, int y, int z, Random rnd, boolean snow) {
        int height = 12 + rnd.nextInt(4);
        int dirX = rnd.nextBoolean() ? 1 : -1;
        int cx = x, cz = z;
        for (BlockFace f : CARDINALS) {
            if (rnd.nextBoolean()) {
                setLog(r, x + f.getModX(), y, z + f.getModZ(), Material.DARK_OAK_LOG);
                anchorDown(r, x + f.getModX(), y - 1, z + f.getModZ(), Material.DIRT);
            }
        }
        Material[] leaves = {Material.SPRUCE_LEAVES, Material.AZALEA_LEAVES, Material.DARK_OAK_LEAVES};
        for (int dy = 0; dy < height; dy++) {
            setLog(r, cx, y + dy, cz, dy < 4 ? Material.DARK_OAK_LOG : Material.SPRUCE_LOG);
            if (dy > 2 && dy % 3 == 0) {
                cx = clampOffset(x, cx + dirX, 2);
            }
            if (dy >= 3) {
                double p = (double) (dy - 3) / Math.max(1, height - 3);
                int rad = Math.max(1, (int) Math.round((1.0 - p) * 3.8));
                placeOrganicDisk(r, cx, y + dy, cz, rad, 0.82, leaves, rnd, snow);
            }
        }
        setLeaf(r, cx, y + height, cz, Material.SPRUCE_LEAVES, snow);
        setLeaf(r, cx, y + height + 1, cz, Material.SPRUCE_LEAVES, snow);
    }

    /** Asymmetric multi-tier spruce with full foliage and subtle hanging pale moss. */
    private static void buildLushTieredSpruce(LimitedRegion r, int x, int y, int z, Random rnd, boolean snow) {
        int height = 14 + rnd.nextInt(5);
        for (BlockFace f : CARDINALS) {
            setLog(r, x + f.getModX(), y, z + f.getModZ(), Material.SPRUCE_LOG);
            anchorDown(r, x + f.getModX(), y - 1, z + f.getModZ(), Material.DIRT);
        }
        for (int dy = 0; dy < height; dy++) {
            setLog(r, x, y + dy, z, Material.SPRUCE_LOG);
        }
        Material[] leaves = {Material.SPRUCE_LEAVES, Material.DARK_OAK_LEAVES};
        for (int dy = 3; dy <= height; dy++) {
            double p = (double) (dy - 3) / Math.max(1, height - 3);
            int rad = (int) Math.round((1.0 - p) * 4.0);
            int ox = rnd.nextInt(3) - 1;
            int oz = rnd.nextInt(3) - 1;
            if ((dy - 3) % 2 == 0) {
                placeOrganicDisk(r, x + (rad >= 2 ? ox : 0), y + dy, z + (rad >= 2 ? oz : 0), Math.max(1, rad), 0.78, leaves, rnd, snow);
                if (rad >= 2 && rnd.nextDouble() < 0.4) {
                    placeHanging(r, x + ox * 2, y + dy - 1, z + oz * 2, 1 + rnd.nextInt(2), Material.PALE_HANGING_MOSS);
                }
            } else {
                placeOrganicDisk(r, x, y + dy, z, Math.max(0, rad - 1), 0.75, leaves, rnd, false);
            }
        }
        setLeaf(r, x, y + height + 1, z, Material.SPRUCE_LEAVES, snow);
    }

    /** Full northern pine with sturdy trunk, warm branch stubs, and layered green canopy. */
    private static void buildFullAlpinePine(LimitedRegion r, int x, int y, int z, Random rnd, boolean snow) {
        int height = 13 + rnd.nextInt(5);
        Material[] bark = {Material.SPRUCE_LOG, Material.DARK_OAK_LOG};
        for (int dx = 0; dx <= 1; dx++) {
            for (int dz = 0; dz <= 1; dz++) {
                anchorDown(r, x + dx, y - 1, z + dz, Material.DIRT);
                for (int dy = 0; dy < 4; dy++) {
                    setLog(r, x + dx, y + dy, z + dz, pick(rnd, bark));
                }
            }
        }
        for (int dy = 0; dy < height; dy++) {
            setLog(r, x, y + dy, z, pick(rnd, bark));
        }
        // Only 3-4 blocks of bare trunk before lush canopy begins
        int crownStart = 4;
        Material[] leaves = {Material.SPRUCE_LEAVES, Material.OAK_LEAVES, Material.AZALEA_LEAVES};
        for (int dy = crownStart; dy <= height + 2; dy++) {
            double p = (double) (dy - crownStart) / Math.max(1, height + 2 - crownStart);
            int rad = Math.max(1, (int) Math.round((1.0 - p) * 3.8));
            if (dy == crownStart + 2 || dy == crownStart + 5) rad = Math.min(4, rad + 1);
            placeOrganicDisk(r, x, y + dy, z, rad, 0.80, leaves, rnd, snow && p > 0.25);
        }
        setLeaf(r, x, y + height + 3, z, Material.SPRUCE_LEAVES, snow);
    }

    /** Custom asymmetric birch with thick pale mottled base (birch/diorite/calcite) and broad layered pads. */
    private static void buildDetailedBirch(LimitedRegion r, int x, int y, int z, Random rnd, boolean snow) {
        int height = 10 + rnd.nextInt(4);
        Material[] baseMat = {Material.BIRCH_LOG, Material.DIORITE, Material.CALCITE};
        for (BlockFace f : CARDINALS) {
            setLog(r, x + f.getModX(), y, z + f.getModZ(), pick(rnd, baseMat));
            if (rnd.nextBoolean()) setLog(r, x + f.getModX(), y + 1, z + f.getModZ(), pick(rnd, baseMat));
            anchorDown(r, x + f.getModX(), y - 1, z + f.getModZ(), Material.DIRT);
        }
        int cx = x, cz = z;
        for (int dy = 0; dy < height; dy++) {
            setLog(r, cx, y + dy, cz, dy < 3 ? pick(rnd, baseMat) : Material.BIRCH_LOG);
            if (dy == 3 && rnd.nextDouble() < 0.55) {
                cx = clampOffset(x, cx + rnd.nextInt(3) - 1, 1);
                cz = clampOffset(z, cz + rnd.nextInt(3) - 1, 1);
            }
        }
        Material[] leaves = {Material.BIRCH_LEAVES, Material.OAK_LEAVES, Material.AZALEA_LEAVES};
        for (int i = 0; i < 4; i++) {
            double angle = (Math.PI * 0.5) * i + (rnd.nextDouble() - 0.5) * 0.5;
            int by = y + 4 + rnd.nextInt(Math.max(1, height - 5));
            int bx = cx + (int) Math.round(Math.cos(angle) * 2);
            int bz = cz + (int) Math.round(Math.sin(angle) * 2);
            setLog(r, (cx + bx) / 2, by, (cz + bz) / 2, Material.BIRCH_LOG);
            setLog(r, bx, by + 1, bz, Material.BIRCH_LOG);
            placeFlatPad(r, bx, by + 2, bz, 2 + rnd.nextInt(2), leaves, rnd, snow);
        }
        placeFlatPad(r, cx, y + height, cz, 3, leaves, rnd, snow);
    }

    private static void buildCurvedBranchingBirch(LimitedRegion r, int x, int y, int z, Random rnd, boolean snow) {
        int height = 9 + rnd.nextInt(4);
        int leanX = rnd.nextBoolean() ? 1 : -1;
        int cx = x, cz = z;
        for (BlockFace f : CARDINALS) {
            if (rnd.nextBoolean()) {
                setLog(r, x + f.getModX(), y, z + f.getModZ(), Material.DIORITE);
                anchorDown(r, x + f.getModX(), y - 1, z + f.getModZ(), Material.DIRT);
            }
        }
        for (int dy = 0; dy < height; dy++) {
            setLog(r, cx, y + dy, cz, dy < 2 ? Material.DIORITE : Material.BIRCH_LOG);
            if (dy == 3 || dy == 6) cx = clampOffset(x, cx + leanX, 2);
        }
        Material[] leaves = {Material.BIRCH_LEAVES, Material.PALE_OAK_LEAVES};
        placeFlatPad(r, cx, y + height, cz, 3, leaves, rnd, snow);
        placeFlatPad(r, clampOffset(x, cx - leanX * 2, 2), y + height - 2, cz, 2, leaves, rnd, snow);
    }

    private static void buildBroadCanopyBirch(LimitedRegion r, int x, int y, int z, Random rnd, boolean snow) {
        int height = 9 + rnd.nextInt(3);
        for (BlockFace f : CARDINALS) {
            setLog(r, x + f.getModX(), y, z + f.getModZ(), Material.BIRCH_LOG);
            anchorDown(r, x + f.getModX(), y - 1, z + f.getModZ(), Material.DIRT);
        }
        for (int dy = 0; dy < height; dy++) {
            setLog(r, x, y + dy, z, dy < 2 ? Material.CALCITE : Material.BIRCH_LOG);
        }
        Material[] leaves = {Material.BIRCH_LEAVES, Material.OAK_LEAVES};
        for (int dy = height - 3; dy <= height + 2; dy++) {
            int rad = dy == height - 1 || dy == height ? 4 : (dy == height + 2 ? 2 : 3);
            placeOrganicDisk(r, x, y + dy, z, rad, 0.84, leaves, rnd, snow && dy >= height);
        }
    }

    private static void buildSakuraCompact(LimitedRegion r, int x, int y, int z, Random rnd, boolean snow) {
        int height = 6 + rnd.nextInt(3);
        for (int dy = 0; dy < height; dy++) {
            setLog(r, x, y + dy, z, Material.CHERRY_LOG);
        }
        Material[] petals = {Material.CHERRY_LEAVES};
        for (int dy = height - 2; dy <= height + 1; dy++) {
            placeOrganicDisk(r, x, y + dy, z, dy == height + 1 ? 2 : 3, 0.84, petals, rnd, snow && dy >= height);
        }
    }

    private static void buildSakuraCurved(LimitedRegion r, int x, int y, int z, Random rnd, boolean snow) {
        int height = 8 + rnd.nextInt(3);
        int dirX = rnd.nextBoolean() ? 1 : -1;
        int cx = x, cz = z;
        for (int dy = 0; dy < height; dy++) {
            setLog(r, cx, y + dy, cz, Material.CHERRY_LOG);
            if (dy == 2 || dy == 5) cx = clampOffset(x, cx + dirX, 2);
        }
        Material[] petals = {Material.CHERRY_LEAVES};
        placeFlatPad(r, cx, y + height, cz, 3, petals, rnd, snow);
        placeFlatPad(r, clampOffset(x, cx - dirX * 2, 2), y + height - 2, cz, 2, petals, rnd, snow);
    }

    private static void buildSakuraTallTiered(LimitedRegion r, int x, int y, int z, Random rnd, boolean snow) {
        int height = 11 + rnd.nextInt(4);
        for (BlockFace f : CARDINALS) {
            if (rnd.nextBoolean()) setLog(r, x + f.getModX(), y, z + f.getModZ(), Material.CHERRY_LOG);
        }
        for (int dy = 0; dy < height; dy++) {
            setLog(r, x, y + dy, z, Material.CHERRY_LOG);
        }
        Material[] petals = {Material.CHERRY_LEAVES};
        for (int dy = 4; dy <= height + 1; dy += 3) {
            int ox = rnd.nextInt(3) - 1;
            int oz = rnd.nextInt(3) - 1;
            int rad = dy >= height ? 2 : 3;
            placeFlatPad(r, x + ox, y + dy, z + oz, rad, petals, rnd, snow);
        }
    }

    private static void buildAutumnSweeping(LimitedRegion r, int x, int y, int z, Random rnd, boolean snow) {
        int height = 9 + rnd.nextInt(3);
        int dirX = rnd.nextBoolean() ? 1 : -1;
        int cx = x, cz = z;
        for (BlockFace f : CARDINALS) {
            if (rnd.nextBoolean()) {
                setLog(r, x + f.getModX(), y, z + f.getModZ(), Material.ACACIA_LOG);
                anchorDown(r, x + f.getModX(), y - 1, z + f.getModZ(), Material.DIRT);
            }
        }
        for (int dy = 0; dy < height; dy++) {
            setLog(r, cx, y + dy, cz, Material.ACACIA_LOG);
            if (dy == 3 || dy == 6) cx = clampOffset(x, cx + dirX, 2);
        }
        Material[] autumnLeaves = {Material.ORANGE_TERRACOTTA, Material.ORANGE_WOOL, Material.ACACIA_LEAVES, Material.OAK_LEAVES};
        placeFlatPad(r, cx, y + height, cz, 3, autumnLeaves, rnd, snow);
        placeFlatPad(r, clampOffset(x, cx - dirX * 2, 2), y + height - 2, cz, 2, autumnLeaves, rnd, snow);
        for (int i = 0; i < 3; i++) {
            placeHanging(r, cx + rnd.nextInt(5) - 2, y + height - 1, cz + rnd.nextInt(5) - 2, 2 + rnd.nextInt(2), Material.VINE);
        }
    }

    private static void buildDecorativeOrganic(LimitedRegion r, int x, int y, int z, Random rnd, boolean snow) {
        int height = 10 + rnd.nextInt(4);
        Material[] trunk = {Material.SPRUCE_LOG, Material.DARK_OAK_LOG};
        for (BlockFace f : CARDINALS) {
            setLog(r, x + f.getModX(), y, z + f.getModZ(), pick(rnd, trunk));
            anchorDown(r, x + f.getModX(), y - 1, z + f.getModZ(), Material.DIRT);
        }
        for (int dy = 0; dy < height; dy++) {
            setLog(r, x, y + dy, z, pick(rnd, trunk));
        }
        Material[] foliage = {Material.AZALEA_LEAVES, Material.OAK_LEAVES, Material.SPRUCE_LEAVES};
        placeOrganicDisk(r, x, y + height - 4, z, 3, 0.80, foliage, rnd, false);
        placeOrganicDisk(r, x + 1, y + height - 2, z - 1, 3, 0.82, foliage, rnd, snow);
        placeOrganicDisk(r, x, y + height, z, 3, 0.84, foliage, rnd, snow);
        placeOrganicDisk(r, x, y + height + 1, z, 2, 0.78, foliage, rnd, snow);
    }

    private static void buildTwinTrunkOrganic(LimitedRegion r, int x, int y, int z, Random rnd, boolean snow) {
        Material[] trunk = {Material.DARK_OAK_LOG, Material.SPRUCE_LOG};
        Material[] foliage = {Material.OAK_LEAVES, Material.AZALEA_LEAVES, Material.SPRUCE_LEAVES};
        int[] offsets = {-1, 1};
        for (int off : offsets) {
            int cx = x + off;
            int cz = z;
            anchorDown(r, cx, y - 1, cz, Material.DIRT);
            int h = 8 + rnd.nextInt(3);
            for (int dy = 0; dy < h; dy++) {
                setLog(r, cx, y + dy, cz, pick(rnd, trunk));
                if (dy == 3) cx += off;
            }
            placeFlatPad(r, cx, y + h, cz, 3, foliage, rnd, snow);
            placeOrganicDisk(r, cx, y + h - 3, cz, 2, 0.78, foliage, rnd, false);
        }
    }

    private static void placeOrganicDisk(LimitedRegion r, int cx, int y, int cz, int radius, double fillChance,
                                         Material[] palette, Random rnd, boolean snow) {
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                double dist = Math.sqrt(dx * dx + dz * dz);
                if (dist <= radius + 0.35 && (dist < radius - 0.15 || rnd.nextDouble() < fillChance)) {
                    setLeaf(r, cx + dx, y, cz + dz, pick(rnd, palette), snow && rnd.nextDouble() < 0.72);
                }
            }
        }
    }

    private static void placeFlatPad(LimitedRegion r, int cx, int y, int cz, int radius,
                                     Material[] palette, Random rnd, boolean snow) {
        placeOrganicDisk(r, cx, y, cz, radius, 0.82, palette, rnd, snow);
        if (radius >= 2) {
            placeOrganicDisk(r, cx, y + 1, cz, Math.max(1, radius - 1), 0.65, palette, rnd, snow);
        }
    }

    private static void placeHanging(LimitedRegion r, int x, int startY, int z, int length, Material mat) {
        for (int i = 0; i < length; i++) {
            int y = startY - i;
            if (!r.isInRegion(x, y, z)) return;
            if (r.getType(x, y, z).isAir()) {
                r.setType(x, y, z, mat);
            } else {
                return;
            }
        }
    }

    private static void anchorDown(LimitedRegion r, int x, int startY, int z, Material mat) {
        for (int i = 0; i < 4; i++) {
            int y = startY - i;
            if (!r.isInRegion(x, y, z)) return;
            Material m = r.getType(x, y, z);
            if (m.isAir() || m == Material.SNOW || m == Material.SHORT_GRASS) {
                r.setType(x, y, z, mat);
            } else {
                return;
            }
        }
    }

    private static boolean canSupportTree(LimitedRegion r, int x, int y, int z) {
        if (!r.isInRegion(x, y, z)) return false;
        Material m = r.getType(x, y, z);
        return m == Material.GRASS_BLOCK || m == Material.SNOW_BLOCK || m == Material.DIRT
                || m == Material.COARSE_DIRT || m == Material.PODZOL || m == Material.MOSS_BLOCK
                || m == Material.TERRACOTTA || m == Material.ORANGE_TERRACOTTA
                || m == Material.STONE || m == Material.TUFF || m == Material.ANDESITE;
    }

    private static void setLog(LimitedRegion r, int x, int y, int z, Material m) {
        if (!r.isInRegion(x, y, z)) return;
        Material cur = r.getType(x, y, z);
        if (cur.isAir() || cur == Material.SNOW || cur == Material.SHORT_GRASS || cur == Material.FERN || isLeaf(cur)) {
            r.setType(x, y, z, m);
        }
    }

    private static void setLeaf(LimitedRegion r, int x, int y, int z, Material m, boolean snowCap) {
        if (!r.isInRegion(x, y, z)) return;
        Material cur = r.getType(x, y, z);
        if (cur.isAir() || cur == Material.SNOW || cur == Material.SHORT_GRASS) {
            BlockData data = Bukkit.createBlockData(m);
            if (data instanceof Leaves leaves) {
                leaves.setPersistent(true);
            }
            r.setBlockData(x, y, z, data);
            if (snowCap && r.isInRegion(x, y + 1, z) && r.getType(x, y + 1, z).isAir()) {
                BlockData snowData = Bukkit.createBlockData(Material.SNOW);
                if (snowData instanceof Snow snow) {
                    snow.setLayers(1);
                }
                r.setBlockData(x, y + 1, z, snowData);
            }
        }
    }

    private static int clampOffset(int origin, int val, int maxOffset) {
        return Math.max(origin - maxOffset, Math.min(origin + maxOffset, val));
    }

    private static boolean isLeaf(Material m) {
        return m.name().endsWith("_LEAVES");
    }

    private static Material pick(Random rnd, Material[] arr) {
        return arr[rnd.nextInt(arr.length)];
    }
}
