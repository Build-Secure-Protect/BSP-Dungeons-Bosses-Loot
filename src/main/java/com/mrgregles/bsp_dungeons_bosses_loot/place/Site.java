package com.mrgregles.bsp_dungeons_bosses_loot.place;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.compat.BspCore;
import com.mrgregles.bsp_dungeons_bosses_loot.compat.RegionGuard;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyIndex;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.DungeonCopy;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.CopyPiece;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.CopyRolls;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.DungeonFile;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.DungeonStructure;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.Turn;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.phys.AABB;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A site for a copy placed by command (DBL-5a1): the form, its seed and rolls, where its middle stands, its box and the
 * box with a one-block ring round it (the land saved with it, D43, D382), and what the site report says of it (D533).
 *
 * <p>The copy's middle stands on the real ground at the middle, the motion-blocking surface with leaves left out (D534),
 * its page origin there as worldgen stands it on the generator's surface; the box is not raised or lowered to fit.
 *
 * <p><b>Refused</b> (nothing is placed): land not loaded (nothing is loaded to read it), a box that does not fit the world's
 * height, a ring outside the world border, overlapping another copy (registered, being placed, or a structure start
 * of new land that reaches into the land), water or lava over part of the footprint, or both of them over it, a player
 * inside the ring; a copy under water or lava whose airlock fits nowhere at its entrance, or whose well meets no fluid.
 * <b>Warned</b> only (D11, staff decide): Shatter Totems within the steal radius plus 32 of the box, Region Guard's regions
 * and claims the ring overlaps, a no-totem server, and a footprint corner whose ground lies more than
 * {@link DungeonStructure#MOST_SLOPE} blocks above or below the middle's.
 *
 * <p><b>Under water or lava</b> (DBL-5a3, D547 to D551): when one fluid lies on every column of the footprint, the copy
 * stands on the bed under it (the ocean-floor surface at the middle), the land's fluids beside it sealed with its own stone
 * (D548), and an {@link Airlock} stands at its entrance (D549); the report says so, and under lava warns that reaching
 * it needs fire resistance (D550). The ring then reaches {@link #UNDER_MARGIN} blocks round the box, and round the
 * airlock too: that land is held, saved and put back with the copy's.
 *
 * <p>Only loaded land is read: every chunk is asked first, and none is loaded for it.
 */
public final class Site {
    /** How far past the steal radius a totem is still warned about (D533). */
    public static final int TOTEM_MARGIN = 32;
    /** How far round a copy under water or lava its land reaches (D554): as far as lava's fire reaches toward it. */
    public static final int UNDER_MARGIN = 3;

    public enum Kind {
        NOT_LOADED(true), HEIGHT(true), BORDER(true), OVERLAP(true), FLUID(true), PLAYER(true), AIRLOCK(true),
        TOTEM(false), NO_TOTEM_SERVER(false), REGION(false), REGION_UNKNOWN(false), SLOPE(false), UNDER(false), LAVA(false);

        public final boolean refuses;

        Kind(boolean refuses) {
            this.refuses = refuses;
        }
    }

    /** One line of the report: what it is and its words. */
    public record Note(Kind kind, Component text) {
    }

    public final ResourceLocation form;
    public final DungeonFile file;
    public final long seed;
    public final CopyRolls rolls;
    /** The middle's column and the real surface there (the first free block above the ground); the surface is unknown (0) while the middle's land is not loaded. */
    public final int x, z, surface;
    /** The copy's lowest corner, box, and box with a one-block ring (inside the world's height); null while the middle's land is not loaded. */
    @Nullable
    public final BlockPos corner;
    @Nullable
    public final BoundingBox box, ring;
    public final List<Note> notes;
    /** The fluid the copy stands under (water or lava), or null on dry land. */
    @Nullable
    public final Fluid under;
    /** Under a fluid, where the airlock stands, or null when it fits nowhere. */
    @Nullable
    public final Airlock.Spot airlock;
    /** The airlock's well top ({@link Airlock#wellTop}), {@link Airlock#NO_WELL} when it has none. */
    public final int wellTop;

    private Site(ResourceLocation form, DungeonFile file, long seed, CopyRolls rolls, int x, int z, int surface, @Nullable BlockPos corner,
                 @Nullable BoundingBox box, @Nullable BoundingBox ring, List<Note> notes) {
        this(form, file, seed, rolls, x, z, surface, corner, box, ring, notes, null, null, Airlock.NO_WELL);
    }

    private Site(ResourceLocation form, DungeonFile file, long seed, CopyRolls rolls, int x, int z, int surface, @Nullable BlockPos corner,
                 @Nullable BoundingBox box, @Nullable BoundingBox ring, List<Note> notes, @Nullable Fluid under, @Nullable Airlock.Spot airlock, int wellTop) {
        this.form = form;
        this.file = file;
        this.seed = seed;
        this.rolls = rolls;
        this.x = x;
        this.z = z;
        this.surface = surface;
        this.corner = corner;
        this.box = box;
        this.ring = ring;
        this.notes = List.copyOf(notes);
        this.under = under;
        this.airlock = airlock;
        this.wellTop = wellTop;
    }

    /** Whether anything in the report refuses the site. */
    public boolean refused() {
        for (Note n : notes) if (n.kind().refuses) return true;
        return false;
    }

    public boolean has(Kind kind) {
        for (Note n : notes) if (n.kind() == kind) return true;
        return false;
    }

    /** The copy the site would write: the form's file at the corner, with the seed's rolls. */
    public CopyPiece piece() {
        if (corner == null) throw new IllegalStateException("no corner for a site whose land is not loaded");
        return new CopyPiece(file, corner, seed, rolls);
    }

    public int turn() {
        return rolls.turn();
    }

    /** The form's file, or null when the id names no dungeon structure whose file reads. */
    @Nullable
    public static DungeonFile fileOf(ServerLevel level, ResourceLocation form) {
        Structure s = level.registryAccess().registryOrThrow(Registries.STRUCTURE).get(form);
        return s instanceof DungeonStructure d ? DungeonFile.get(d.dungeon()) : null;
    }

    /** The copy's lowest corner when its middle stands at ({@code x}, {@code z}) on the surface {@code surface}. */
    public static BlockPos cornerAt(DungeonFile file, CopyRolls rolls, int x, int surface, int z) {
        return DungeonStructure.footprintCorner(file, Turn.of(file, rolls.turn()), x, surface - file.originY, z);
    }

    /** The smallest box holding {@code a} and {@code b}, cut to the world's height. */
    static BoundingBox span(ServerLevel level, BoundingBox a, BoundingBox b) {
        return new BoundingBox(Math.min(a.minX(), b.minX()), Math.max(Math.min(a.minY(), b.minY()), level.getMinBuildHeight()), Math.min(a.minZ(), b.minZ()),
                Math.max(a.maxX(), b.maxX()), Math.min(Math.max(a.maxY(), b.maxY()), level.getMaxBuildHeight() - 1), Math.max(a.maxZ(), b.maxZ()));
    }

    /** The box with a one-block ring round it, cut to the world's height. */
    public static BoundingBox ring(ServerLevel level, BoundingBox box) {
        return new BoundingBox(box.minX() - 1, Math.max(box.minY() - 1, level.getMinBuildHeight()), box.minZ() - 1,
                box.maxX() + 1, Math.min(box.maxY() + 1, level.getMaxBuildHeight() - 1), box.maxZ() + 1);
    }

    /** Whether every chunk {@code box} touches is loaded. Nothing is loaded for this. */
    public static boolean loaded(ServerLevel level, BoundingBox box) {
        for (int cx = box.minX() >> 4; cx <= box.maxX() >> 4; cx++) {
            for (int cz = box.minZ() >> 4; cz <= box.maxZ() >> 4; cz++) {
                if (!level.hasChunk(cx, cz)) return false;
            }
        }
        return true;
    }

    /** Whether the box's columns lie inside {@code border} (as a block placed there would). */
    public static boolean insideBorder(WorldBorder border, BoundingBox box) {
        return border.isWithinBounds(new BlockPos(box.minX(), 0, box.minZ())) && border.isWithinBounds(new BlockPos(box.maxX(), 0, box.maxZ()));
    }

    /**
     * The site of {@code form} rolled from {@code seed} with its middle at ({@code x}, {@code z}), on the real surface there
     * (D534), or on the bed when water or lava lies on the middle (D551). {@code players} are those who may not stand
     * inside; {@code busy} the rings of copies being placed now.
     */
    public static Site survey(ServerLevel level, ResourceLocation form, long seed, int x, int z, Collection<? extends Player> players, Collection<BoundingBox> busy) {
        DungeonFile file = fileOf(level, form);
        if (file == null) throw new IllegalArgumentException("no dungeon structure " + form);
        CopyRolls rolls = CopyRolls.roll(file, seed);
        if (!level.hasChunk(x >> 4, z >> 4)) {
            return new Site(form, file, seed, rolls, x, z, 0, null, null, null, List.of(new Note(Kind.NOT_LOADED, msg("not_loaded", x, z))));
        }
        int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        if (!level.getFluidState(new BlockPos(x, surface - 1, z)).isEmpty()) surface = level.getHeight(Heightmap.Types.OCEAN_FLOOR, x, z);
        return at(level, form, file, seed, rolls, x, z, surface, players, busy);
    }

    /** As {@link #survey}, with the surface given: the job's own check, at the corner its report named. */
    public static Site at(ServerLevel level, ResourceLocation form, long seed, int x, int z, int surface, Collection<? extends Player> players, Collection<BoundingBox> busy) {
        DungeonFile file = fileOf(level, form);
        if (file == null) throw new IllegalArgumentException("no dungeon structure " + form);
        return at(level, form, file, seed, CopyRolls.roll(file, seed), x, z, surface, players, busy);
    }

    private static Site at(ServerLevel level, ResourceLocation form, DungeonFile file, long seed, CopyRolls rolls, int x, int z, int surface,
                           Collection<? extends Player> players, Collection<BoundingBox> busy) {
        BlockPos corner = cornerAt(file, rolls, x, surface, z);
        BoundingBox box = Turn.of(file, rolls.turn()).whole(corner, file.sizeY);
        BoundingBox ring = ring(level, box);
        List<Note> notes = new ArrayList<>();
        if (!loaded(level, ring)) {
            notes.add(new Note(Kind.NOT_LOADED, msg("not_loaded", x, z)));
            return new Site(form, file, seed, rolls, x, z, surface, corner, box, ring, notes);
        }
        // D551: one fluid on every column of the footprint puts the copy under it; on some columns, or both fluids, refuses
        int[] fluid = fluidColumns(level, box);
        int columns = box.getXSpan() * box.getZSpan();
        Fluid under = null;
        Airlock.Spot lock = null;
        int wellTop = Airlock.NO_WELL;
        if (fluid[0] == columns) under = Fluids.WATER;
        else if (fluid[1] == columns) under = Fluids.LAVA;
        else if (fluid[0] > 0 && fluid[1] > 0 && fluid[0] + fluid[1] == columns) notes.add(new Note(Kind.FLUID, msg("fluid_mixed")));
        else if (fluid[0] + fluid[1] > 0) notes.add(new Note(Kind.FLUID, msg("fluid", fluid[0] + fluid[1], columns)));
        if (under != null) {
            // D554: lava's fire reaches the copy from up to three blocks out, so under a fluid the land held, sealed and
            // put back reaches that far round the box
            ring = span(level, ring, new BoundingBox(box.minX() - UNDER_MARGIN, box.minY() - UNDER_MARGIN, box.minZ() - UNDER_MARGIN,
                    box.maxX() + UNDER_MARGIN, box.maxY() + UNDER_MARGIN, box.maxZ() + UNDER_MARGIN));
            if (!loaded(level, ring)) {
                notes.add(new Note(Kind.NOT_LOADED, msg("not_loaded", x, z)));
                return new Site(form, file, seed, rolls, x, z, surface, corner, box, ring, notes, under, null, Airlock.NO_WELL);
            }
            Airlock.Copy copy = Airlock.copyOf(new CopyPiece(file, corner, seed, rolls), file);
            lock = Airlock.find(copy, under.isSame(Fluids.LAVA));
            if (lock == null) {
                notes.add(new Note(Kind.AIRLOCK, msg("airlock_none")));
            } else {
                // the airlock's land is held, saved and put back with the copy's (D548, D549)
                BoundingBox reach = Airlock.reach(lock);
                ring = span(level, ring, new BoundingBox(reach.minX() - 1, reach.minY() - 1, reach.minZ() - 1, reach.maxX() + 1, reach.maxY() + 1, reach.maxZ() + 1));
                if (!loaded(level, ring)) {
                    notes.add(new Note(Kind.NOT_LOADED, msg("not_loaded", lock.door().getX(), lock.door().getZ())));
                    return new Site(form, file, seed, rolls, x, z, surface, corner, box, ring, notes, under, lock, wellTop);
                }
                if (reach.minY() < level.getMinBuildHeight() || reach.maxY() >= level.getMaxBuildHeight()) {
                    notes.add(new Note(Kind.HEIGHT, msg("height", reach.minY(), reach.maxY(), level.getMinBuildHeight(), level.getMaxBuildHeight() - 1)));
                } else {
                    wellTop = Airlock.wellTop(level, lock, under, copy);
                    if (wellTop == Airlock.NO_WELL) notes.add(new Note(Kind.AIRLOCK, msg("airlock_well", fluidName(under), Airlock.WELL_MOST)));
                }
                notes.add(new Note(Kind.UNDER, msg("under", fluidName(under), lock.door().getX(), lock.door().getY(), lock.door().getZ())));
                if (under == Fluids.LAVA) notes.add(new Note(Kind.LAVA, msg("under_lava")));
            }
        }
        if (box.minY() < level.getMinBuildHeight() || box.maxY() >= level.getMaxBuildHeight()) {
            notes.add(new Note(Kind.HEIGHT, msg("height", box.minY(), box.maxY(), level.getMinBuildHeight(), level.getMaxBuildHeight() - 1)));
        }
        if (!insideBorder(level.getWorldBorder(), ring)) notes.add(new Note(Kind.BORDER, msg("border")));
        overlaps(level, ring, busy, notes);
        AABB inside = AABB.of(ring);
        for (Player p : players) {
            if (p.getBoundingBox().intersects(inside)) notes.add(new Note(Kind.PLAYER, msg("player", p.getGameProfile().getName())));
        }
        warnings(level, box, ring, x, z, surface, under != null, notes);
        return new Site(form, file, seed, rolls, x, z, surface, corner, box, ring, notes, under, lock, wellTop);
    }

    /** Registered copies, copies being placed, and starts of new land whose copies reach into {@code ring}. */
    private static void overlaps(ServerLevel level, BoundingBox ring, Collection<BoundingBox> busy, List<Note> notes) {
        Set<BoundingBox> known = new HashSet<>();
        for (DungeonCopy c : CopyIndex.get(level).all()) {
            known.add(c.box());
            if (c.box().intersects(ring)) notes.add(new Note(Kind.OVERLAP, msg("overlap_copy", c.id())));
        }
        for (BoundingBox b : busy) if (b.intersects(ring)) notes.add(new Note(Kind.OVERLAP, msg("overlap_job")));
        // a copy made with new land whose index entry is not there yet (its middle chunk not loaded since): its references
        // in this land's chunks name its start's chunk; that chunk is read only if it is loaded
        Set<Long> seen = new HashSet<>();
        for (int cx = ring.minX() >> 4; cx <= ring.maxX() >> 4; cx++) {
            for (int cz = ring.minZ() >> 4; cz <= ring.maxZ() >> 4; cz++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null) continue;
                for (Map.Entry<Structure, LongSet> e : chunk.getAllReferences().entrySet()) {
                    if (!(e.getKey() instanceof DungeonStructure)) continue;
                    for (long start : e.getValue()) {
                        if (!seen.add(start)) continue;
                        ChunkPos sc = new ChunkPos(start);
                        LevelChunk at = level.getChunkSource().getChunkNow(sc.x, sc.z);
                        if (at == null) {
                            notes.add(new Note(Kind.OVERLAP, msg("overlap_unloaded", sc.getMiddleBlockX(), sc.getMiddleBlockZ())));
                            continue;
                        }
                        StructureStart s = at.getStartForStructure(e.getKey());
                        if (s == null || !s.isValid() || known.contains(s.getBoundingBox()) || !s.getBoundingBox().intersects(ring)) continue;
                        notes.add(new Note(Kind.OVERLAP, msg("overlap_new_land", sc.getMiddleBlockX(), sc.getMiddleBlockZ())));
                    }
                }
            }
        }
    }

    /**
     * How many of the footprint's columns have water on top, and how many lava (still or flowing, or a block holding it,
     * as kelp or a waterlogged block holds water).
     */
    static int[] fluidColumns(ServerLevel level, BoundingBox box) {
        int[] n = new int[2];
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int px = box.minX(); px <= box.maxX(); px++) {
            for (int pz = box.minZ(); pz <= box.maxZ(); pz++) {
                int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, px, pz);
                p.set(px, top - 1, pz);
                FluidState f = level.getFluidState(p);
                if (f.is(FluidTags.WATER)) n[0]++;
                else if (f.is(FluidTags.LAVA)) n[1]++;
            }
        }
        return n;
    }

    /** The fluid's name in the report's words. */
    static Component fluidName(Fluid fluid) {
        return msg(fluid.isSame(Fluids.LAVA) ? "fluid_lava" : "fluid_water");
    }

    private static void warnings(ServerLevel level, BoundingBox box, BoundingBox ring, int x, int z, int surface, boolean under, List<Note> notes) {
        // Shatter Totems: asked well beyond the steal radius, then each measured from the box
        int half = (int) Math.ceil(Math.hypot(box.getXSpan(), box.getZSpan()) / 2 + box.getYSpan());
        BspCore.TotemNews news = BspCore.totemsNear(level, new BlockPos(x, surface, z), 256 + half);
        if (news.asked()) {
            int reach = news.stealRadius() + TOTEM_MARGIN;
            int count = 0;
            double nearest = Double.MAX_VALUE;
            for (BlockPos t : news.totems()) {
                double d = distance(box, t);
                if (d <= reach) {
                    count++;
                    nearest = Math.min(nearest, d);
                }
            }
            if (count > 0) notes.add(new Note(Kind.TOTEM, msg("totem", count, reach, (int) Math.floor(nearest))));
            if (news.noTotemServer()) notes.add(new Note(Kind.NO_TOTEM_SERVER, msg("no_totem_server")));
        }
        RegionGuard.Overlaps regions = RegionGuard.overlapping(level, ring);
        if (regions.asked() && !regions.names().isEmpty()) notes.add(new Note(Kind.REGION, msg("region", String.join(", ", regions.names()))));
        else if (!regions.asked() && RegionGuard.present()) notes.add(new Note(Kind.REGION_UNKNOWN, msg("region_unknown")));
        int most = 0;
        int[][] corners = {{box.minX(), box.minZ()}, {box.maxX(), box.minZ()}, {box.minX(), box.maxZ()}, {box.maxX(), box.maxZ()}};
        // under a fluid the ground is the bed's (D551)
        Heightmap.Types ground = under ? Heightmap.Types.OCEAN_FLOOR : Heightmap.Types.MOTION_BLOCKING_NO_LEAVES;
        for (int[] c : corners) most = Math.max(most, Math.abs(level.getHeight(ground, c[0], c[1]) - surface));
        if (most > DungeonStructure.MOST_SLOPE) notes.add(new Note(Kind.SLOPE, msg("slope", most, DungeonStructure.MOST_SLOPE)));
    }

    /** The straight-line distance from {@code p} to the nearest cell of {@code b} (0 inside it). */
    static double distance(BoundingBox b, BlockPos p) {
        double dx = Math.max(0, Math.max(b.minX() - p.getX(), p.getX() - b.maxX()));
        double dy = Math.max(0, Math.max(b.minY() - p.getY(), p.getY() - b.maxY()));
        double dz = Math.max(0, Math.max(b.minZ() - p.getZ(), p.getZ() - b.maxZ()));
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    static net.minecraft.network.chat.MutableComponent msg(String key, Object... args) {
        return Component.translatable("message." + BspDungeonsBossesLoot.MODID + ".place." + key, args);
    }
}
