package com.mrgregles.bsp_dungeons_bosses_loot.structure;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;

import javax.annotation.Nullable;
import java.util.Optional;

/**
 * Our own structure type (D355): a dungeon copy made of one {@link CopyPiece}, read from a dungeon file (D354). A copy's
 * page origin (the footprint's middle) stands at the middle of its start chunk, at the generator's surface there; its
 * rolls come from its seed, drawn from the start's random, when the start is made, with no block read (D352). A copy
 * whose box would reach below the world's floor or above its roof is raised or lowered until it fits (a flat world's
 * surface is too low for a copy's lowest level; BSP-Region Guard then moves it onto its arena's ground).
 *
 * <p>After each chunk it is written in, {@link #afterPlace} hands the copy's record to {@link CopyRegistrar}'s queue; the
 * server thread registers it at its next tick (D357).
 *
 * <p>Its JSON ({@code data/<namespace>/worldgen/structure/<id>.json}, written by {@code tools/gen_structures.py}) names
 * the dungeon file in {@code dungeon}, as {@code bsp_dungeons_bosses_loot:carvers_deep/1s}.
 *
 * <p>With new land (DBL-4a): the game reads {@link #biomes()} for where a form may stand: the JSON's biomes without the
 * seas, rivers and beaches, and none while its dungeon is switched off ({@link NaturalGeneration}). The game asks it at
 * the copy's middle; {@link #findGenerationPoint} asks the context's own biome test across the whole footprint too, every
 * {@link #BIOME_STEP} blocks with its edges (D492, D524), so a copy never reaches into the sea or across a river, and
 * refuses a start whose footprint corners lie more than {@link #MOST_SLOPE} blocks above or below the middle's surface
 * (D523); a form whose JSON says {@code "footprint": "middle_half"} is read so over its middle half only ({@link Footprint}, D591). Of a dungeon's forms, only the one {@link FormPick} names at a start stands there (D527, D528): the size rolled
 * first and kept. {@code /place structure} and BSP-Region Guard pass a test that accepts every biome, so none of these
 * rules stops them and the form they name is the one placed ({@link #natural}).
 */
public final class DungeonStructure extends Structure {
    public static final Codec<DungeonStructure> CODEC = RecordCodecBuilder.create(i -> i.group(settingsCodec(i),
            ResourceLocation.CODEC.fieldOf("dungeon").forGetter(s -> s.dungeon),
            Footprint.CODEC.optionalFieldOf("footprint", Footprint.WHOLE).forGetter(s -> s.footprint)).apply(i, DungeonStructure::new));

    /**
     * D591: how much of a form's footprint the land rule (D492, D524) and the slope bar (D523) read with new land: all of it,
     * or its middle half, a quarter of its width and depth in from each side (the First Reliquary, whose cathedral lies
     * buried in its middle and whose 160-block footprint touched water or a slope at almost every start). The middle itself
     * is read either way. Its JSON's {@code footprint}, {@code whole} when left out.
     */
    public enum Footprint implements net.minecraft.util.StringRepresentable {
        WHOLE("whole"), MIDDLE_HALF("middle_half");

        public static final Codec<Footprint> CODEC = net.minecraft.util.StringRepresentable.fromEnum(Footprint::values);
        private final String name;

        Footprint(String name) {
            this.name = name;
        }

        @Override
        public String getSerializedName() {
            return name;
        }

        /** The part of a footprint from ({@code minX}, {@code minZ}) to ({@code maxX}, {@code maxZ}) the rules read, as {minX, minZ, maxX, maxZ}. */
        public int[] read(int minX, int minZ, int maxX, int maxZ) {
            if (this == WHOLE) return new int[]{minX, minZ, maxX, maxZ};
            int ix = (maxX - minX + 1) / 4, iz = (maxZ - minZ + 1) / 4;
            return new int[]{minX + ix, minZ + iz, maxX - ix, maxZ - iz};
        }
    }

    private final ResourceLocation dungeon;
    private final Footprint footprint;
    private volatile NaturalGeneration.Biomes natural;

    public DungeonStructure(StructureSettings settings, ResourceLocation dungeon) {
        this(settings, dungeon, Footprint.WHOLE);
    }

    public DungeonStructure(StructureSettings settings, ResourceLocation dungeon, Footprint footprint) {
        super(settings);
        this.dungeon = dungeon;
        this.footprint = footprint;
    }

    /** How much of the footprint the land rule and the slope bar read with new land (D591). */
    public Footprint footprint() {
        return footprint;
    }

    /** Where a form may stand with new land and for {@code /locate} (D492, D493): see {@link NaturalGeneration.Biomes}. */
    @Override
    public HolderSet<Biome> biomes() {
        NaturalGeneration.Biomes b = natural;
        if (b == null) {
            String name = NaturalGeneration.dungeonOf(dungeon);
            natural = b = new NaturalGeneration.Biomes(super.biomes(), () -> NaturalGeneration.on(name));
        }
        return b;
    }

    /** D523: the most a footprint corner's surface may lie above or below the middle's, for a start with new land. */
    public static final int MOST_SLOPE = 12;
    /** D524: how far apart the land rule reads the biome across a footprint (its edges always read). */
    public static final int BIOME_STEP = 16;

    /** The places across a footprint the land rule reads, along one axis: every {@link #BIOME_STEP} blocks from its low edge, and its high edge. */
    static int[] steps(int min, int max) {
        int n = (max - min) / BIOME_STEP + 1;
        boolean edge = min + (n - 1) * BIOME_STEP != max;
        int[] out = new int[edge ? n + 1 : n];
        for (int i = 0; i < n; i++) out[i] = min + i * BIOME_STEP;
        if (edge) out[n] = max;
        return out;
    }

    /**
     * Whether the biome test {@code context} carries accepts the footprint at height {@code y}: its corners, its edges and
     * across it, every {@link #BIOME_STEP} blocks (D492, D524), so a river between the corners refuses it too.
     */
    static boolean footprintStands(GenerationContext context, int minX, int minZ, int maxX, int maxZ, int y) {
        int qy = QuartPos.fromBlock(y);
        int[] xs = steps(minX, maxX), zs = steps(minZ, maxZ);
        for (int px : xs) {
            for (int pz : zs) {
                Holder<Biome> biome = context.biomeSource().getNoiseBiome(QuartPos.fromBlock(px), qy, QuartPos.fromBlock(pz), context.randomState().sampler());
                if (!context.validBiome().test(biome)) return false;
            }
        }
        return true;
    }

    /**
     * Whether {@code context} is the game making a start with new land (or {@code /locate} asking where it would): its biome
     * test refuses the void, as a dungeon's biomes always do; {@code /place structure} and BSP-Region Guard pass one that
     * accepts every biome (D523).
     */
    static boolean natural(GenerationContext context) {
        return context.registryAccess().registryOrThrow(Registries.BIOME).getHolder(Biomes.THE_VOID).map(v -> !context.validBiome().test(v)).orElse(true);
    }

    /** Whether each corner's surface lies at most {@link #MOST_SLOPE} blocks above or below {@code y}, the middle's (D523). */
    static boolean slopeStands(GenerationContext context, int minX, int minZ, int maxX, int maxZ, int y) {
        int[][] corners = {{minX, minZ}, {maxX, minZ}, {minX, maxZ}, {maxX, maxZ}};
        for (int[] c : corners) {
            int h = context.chunkGenerator().getBaseHeight(c[0], c[1], Heightmap.Types.WORLD_SURFACE_WG, context.heightAccessor(), context.randomState());
            if (Math.abs(h - y) > MOST_SLOPE) return false;
        }
        return true;
    }

    public ResourceLocation dungeon() {
        return dungeon;
    }

    /** The lowest corner of a copy of {@code file} turned {@code turn} whose page origin stands at ({@code x}, {@code z}), its lowest level at {@code cornerY}. */
    public static BlockPos footprintCorner(DungeonFile file, Turn turn, int x, int cornerY, int z) {
        return new BlockPos(x - turn.x(file.originX, file.originZ), cornerY, z - turn.z(file.originX, file.originZ));
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        Optional<GenerationStub> own = rulesPoint(context);
        if (own.isEmpty() || !natural(context)) return own;
        // with new land, only the form the mod's own pick names stands here, whichever form the game asks first (D528)
        ResourceLocation id = context.registryAccess().registryOrThrow(Registries.STRUCTURE).getKey(this);
        return id != null && FormPick.named(context, NaturalGeneration.dungeonOf(dungeon)).filter(id::equals).isPresent() ? own : Optional.empty();
    }

    /**
     * Where this form would stand at {@code context}'s start chunk by its own rules alone, with the game's own test of the
     * biome at its start (as {@link #findValidGenerationPoint} made it before D528): the land, slope and switch rules, but
     * not the pick among a dungeon's forms ({@link FormPick}).
     */
    public Optional<GenerationStub> ownPoint(GenerationContext context) {
        return rulesPoint(context).filter(stub -> middleStands(stub, context));
    }

    /** The game's own test of the biome at a start's position ({@code Structure.isValidBiome}, which is private). */
    static boolean middleStands(GenerationStub stub, GenerationContext context) {
        BlockPos p = stub.position();
        return context.validBiome().test(context.chunkGenerator().getBiomeSource().getNoiseBiome(QuartPos.fromBlock(p.getX()), QuartPos.fromBlock(p.getY()),
                QuartPos.fromBlock(p.getZ()), context.randomState().sampler()));
    }

    private Optional<GenerationStub> rulesPoint(GenerationContext context) {
        DungeonFile file = DungeonFile.get(dungeon);
        if (file == null) return Optional.empty();
        ChunkPos chunk = context.chunkPos();
        int x = chunk.getMiddleBlockX(), z = chunk.getMiddleBlockZ();
        int y = context.chunkGenerator().getBaseHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, context.heightAccessor(), context.randomState());
        // a copy that would reach below the world's floor (a flat world) or above its roof is raised or lowered to fit
        int min = context.heightAccessor().getMinBuildHeight(), max = context.heightAccessor().getMaxBuildHeight();
        if (file.sizeY > max - min) return Optional.empty();
        int cornerY = net.minecraft.util.Mth.clamp(y - file.originY, min, max - file.sizeY);
        long seed = context.random().nextLong();
        CopyRolls rolls = CopyRolls.roll(file, seed);
        // the copy turns about its middle (D496): the page's origin stays at the chunk's middle, the box round it turned
        Turn turn = Turn.of(file, rolls.turn());
        BlockPos corner = footprintCorner(file, turn, x, cornerY, z);
        BlockPos origin = turn.at(corner, file.originX, file.originY, file.originZ);
        // the turned footprint (or its middle half, D591), at the middle's height, stands where the middle may, across it as
        // at its corners (D492, D524)
        int maxX = corner.getX() + turn.width() - 1, maxZ = corner.getZ() + turn.depth() - 1;
        int[] r = footprint.read(corner.getX(), corner.getZ(), maxX, maxZ);
        if (!footprintStands(context, r[0], r[1], r[2], r[3], origin.getY())) return Optional.empty();
        // with new land, no corner's surface far above or below the middle's (D523), the corners of the part read (D591)
        if (natural(context) && !slopeStands(context, r[0], r[1], r[2], r[3], y)) return Optional.empty();
        return Optional.of(new GenerationStub(origin, builder -> builder.addPiece(new CopyPiece(file, corner, seed, rolls))));
    }

    @Override
    public void afterPlace(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random, BoundingBox chunkBox, ChunkPos chunkPos,
                           PiecesContainer pieces) {
        ResourceLocation id = level.registryAccess().registryOrThrow(Registries.STRUCTURE).getKey(this);
        String name = id == null ? dungeon.toString() : id.toString();
        for (StructurePiece piece : pieces.pieces()) {
            if (piece instanceof CopyPiece copy) {
                CopyRecord record = copy.record(name);
                if (record != null) CopyRegistrar.offer(level.getLevel().dimension(), record);
            }
        }
    }

    /**
     * The palette letter (A, B, C) of the copy registered under {@code key} (D449, for {@code /dbl_dev seal}): its structure's
     * file rolls from the key's salt, the copy's seed, as its start rolled it (D352: the rolls come from the seed alone).
     * Null when the key names no dungeon structure or file that reads (a dev room's copy has no key).
     */
    @Nullable
    public static String paletteOf(ServerLevel level, @Nullable String key) {
        if (key == null) return null;
        String[] part = key.split("\\|");
        if (part.length != 4) return null;
        ResourceLocation id = ResourceLocation.tryParse(part[1]);
        if (id == null) return null;
        long salt;
        try {
            salt = Long.parseUnsignedLong(part[3], 16);
        } catch (NumberFormatException e) {
            return null;
        }
        // the record names its structure by its registry name, or by its dungeon file where it has none
        ResourceLocation fileId = level.registryAccess().registryOrThrow(Registries.STRUCTURE).get(id) instanceof DungeonStructure d ? d.dungeon() : id;
        DungeonFile file = DungeonFile.get(fileId);
        if (file == null) return null;
        return file.paletteNames.get(CopyRolls.roll(file, salt).palette());
    }

    /** {@link #turnOf}'s answer for a copy whose start is not loaded now. */
    public static final int TURN_UNKNOWN = -1;

    /**
     * The turn (0 to 3 quarters clockwise) of the copy registered under {@code key} (D504, for {@code /dbl_dev seal}), read
     * from its saved start in its middle chunk (a copy {@code /dbl place} made: from its placement's record): {@link #TURN_UNKNOWN} while that chunk is not loaded (nothing is loaded for
     * it) or holds no piece of that seed; null when the key names no copy a structure made (a dev room's copy has no key).
     */
    @Nullable
    public static Integer turnOf(ServerLevel level, @Nullable String key) {
        if (key == null) return null;
        String[] part = key.split("\\|");
        if (part.length != 4) return null;
        String[] xyz = part[2].split(",");
        long salt;
        int x, z;
        try {
            salt = Long.parseUnsignedLong(part[3], 16);
            if (xyz.length != 3) return null;
            x = Integer.parseInt(xyz[0]);
            z = Integer.parseInt(xyz[2]);
        } catch (NumberFormatException e) {
            return null;
        }
        // a copy /dbl place made keeps no start: its turn is in the placement's record (DBL-5a)
        Integer placed = com.mrgregles.bsp_dungeons_bosses_loot.place.Placements.turnOf(level, key);
        if (placed != null) return placed;
        net.minecraft.world.level.chunk.LevelChunk chunk = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
        if (chunk == null) return TURN_UNKNOWN;
        for (net.minecraft.world.level.levelgen.structure.StructureStart start : chunk.getAllStarts().values()) {
            for (StructurePiece piece : start.getPieces()) {
                if (piece instanceof CopyPiece copy && copy.seed() == salt) return copy.rolls().turn();
            }
        }
        return TURN_UNKNOWN;
    }

    @Override
    public StructureType<?> type() {
        return DungeonStructures.DUNGEON.get();
    }
}
