package com.mrgregles.bsp_dungeons_bosses_loot.structure;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyParts;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.PitLid;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.TrapSpot;
import it.unimi.dsi.fastutil.longs.Long2IntMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Clearable;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SpawnerBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

import net.minecraftforge.common.util.BlockSnapshot;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;

/**
 * The one piece of a dungeon copy (D355): the copy's file, its lowest corner, its seed and its rolls. Its box is the
 * copy's box. {@link #postProcess} writes only the cells inside the chunk box it is given, the base's columns there first
 * and then the rolled overlays there (each trap spot's variant, the puzzle, each room's dressing) and the rolled ore veins
 * there (D434), so no chunk is ever
 * read or written outside it and none is loaded for it. {@link #move} moves the corner with the box, so every position
 * the copy writes and records moves with it (BSP-Region Guard moves pieces before placing them).
 *
 * <p>The copy is written in its rolled turn ({@link CopyRolls#turn}, {@link Turn}; D372, D496): every cell lands where
 * the turn puts it inside the turned box, whose lowest corner is {@link #corner}, in its state turned as the game turns a
 * block; the record turns every position, box and facing alike. The game's own orientation ({@code setOrientation})
 * mirrors north and south, so it stays unset and {@link #getRotation} answers the turn instead (D503).
 *
 * <p>A chest's block entity data carries its tier's table (D358); each container gets a loot seed from the copy's seed
 * and its place, so a copy rolls the same loot seed wherever its chunks are made first.
 */
public final class CopyPiece extends StructurePiece {
    /** Written with no neighbour updates and no shape updates of neighbours: nothing beside the cell is read for it. */
    static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    /** The land's plain ground a fluid of the land beside a copy may become (D371; {@code tools/gen_copy_tags.py}). */
    public static final TagKey<Block> LAND_SEALS = TagKey.create(Registries.BLOCK, new ResourceLocation(BspDungeonsBossesLoot.MODID, "land_seals"));

    private final ResourceLocation file;
    private BlockPos corner;
    private final long seed;
    private final CopyRolls rolls;
    /**
     * A copy placed under water or lava by command (D548): its sealed cells are this stone, with a sea lantern in a roof
     * over open cells now and then. Never saved: only the placing job sets it, on the piece it writes with; worldgen and
     * BSP-Region Guard never do.
     */
    @Nullable
    private BlockState underSeal;

    public CopyPiece(DungeonFile file, BlockPos corner, long seed, CopyRolls rolls) {
        super(DungeonStructures.COPY_PIECE.get(), 0, box(file, corner, rolls.turn()));
        this.file = file.id;
        this.corner = corner.immutable();
        this.seed = seed;
        this.rolls = rolls;
        setOrientation(null);
    }

    public CopyPiece(StructurePieceSerializationContext context, CompoundTag tag) {
        super(DungeonStructures.COPY_PIECE.get(), tag);
        this.file = ResourceLocation.tryParse(tag.getString("file"));
        this.corner = new BlockPos(tag.getInt("cx"), tag.getInt("cy"), tag.getInt("cz"));
        this.seed = tag.getLong("seed");
        this.rolls = CopyRolls.load(tag.getCompound("rolls"));
        setOrientation(null);
    }

    /** The copy's box: from its lowest corner, the page's width and depth swapped on a quarter turn. */
    static BoundingBox box(DungeonFile file, BlockPos corner, int turn) {
        return Turn.of(file, turn).whole(corner, file.sizeY);
    }

    /** The copy's turn (D503): BSP-Region Guard asks a piece which way it faces before it places it. */
    @Override
    public Rotation getRotation() {
        int t = rolls.turn();
        return t >= 0 && t < Turn.TURNS ? Turn.rotation(t) : Rotation.NONE;
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        tag.putString("file", String.valueOf(file));
        tag.putInt("cx", corner.getX());
        tag.putInt("cy", corner.getY());
        tag.putInt("cz", corner.getZ());
        tag.putLong("seed", seed);
        tag.put("rolls", rolls.save());
    }

    @Override
    public void move(int x, int y, int z) {
        super.move(x, y, z);
        corner = corner.offset(x, y, z);
    }

    /** Seals the land's fluids beside this piece with {@code stone} (D548), lighting its roofs: a copy placed under water or lava. */
    public CopyPiece underFluid(BlockState stone) {
        this.underSeal = stone;
        return this;
    }

    /**
     * Whether a sealed cell at {@code at} over a copy placed under water or lava is a sea lantern: a cell of a roof (an open
     * cell of the copy right below it) on a fixed lattice, one in five, so every row or column of a roof meets one.
     */
    static boolean roofLantern(BlockPos at, Long2IntMap written, DungeonFile f) {
        if (Math.floorMod(at.getX() + 2 * at.getZ(), 5) != 0) return false;
        long below = BlockPos.asLong(at.getX(), at.getY() - 1, at.getZ());
        return written.containsKey(below) && f.open[written.get(below)];
    }

    public ResourceLocation fileId() {
        return file;
    }

    public BlockPos corner() {
        return corner;
    }

    public long seed() {
        return seed;
    }

    public CopyRolls rolls() {
        return rolls;
    }

    /** The copy's file, if it reads and these rolls fit it; else null (logged by the file, or here). */
    @Nullable
    DungeonFile data() {
        DungeonFile f = file == null ? null : DungeonFile.get(file);
        if (f != null && !rolls.fits(f)) {
            BspDungeonsBossesLoot.LOGGER.error("BSP-Dungeons-Bosses-Loot: the copy at {} rolled {} which no longer fits {}; it is not written", corner, rolls, file);
            return null;
        }
        return f;
    }

    /**
     * Writes the copy's cells inside {@code chunkBox}. In worldgen ({@code level} a {@link WorldGenRegion}) blocks are set in
     * the chunk being made, as every structure's are, and no block's placing logic runs. In a world already running
     * ({@code /place structure}, BSP-Region Guard's arenas, through any level that hands its writes to the real one on
     * the server thread) the same holds: the writes are captured as block snapshots, so no block's placing logic runs
     * (a rail's or a tripwire's would read a neighbouring chunk, and so load it), and each block is then sent to the
     * clients with no neighbour or shape updates. A copy is so the same however it is placed.
     */
    @Override
    public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random, BoundingBox chunkBox, ChunkPos chunkPos, BlockPos pivot) {
        DungeonFile f = data();
        if (f == null) return;
        ServerLevel server = level instanceof WorldGenRegion ? null : level.getLevel();
        if (server == null || !server.getServer().isSameThread()) {
            forEachCell(f, chunkBox, (pos, state) -> place(level, f, pos, state));
            noSpawners(level, chunkBox, chunkPos);
            sealLandFluids(level, f, chunkBox);
            return;
        }
        boolean was = server.captureBlockSnapshots;
        int from = server.capturedBlockSnapshots.size();
        server.captureBlockSnapshots = true;
        List<BlockSnapshot> ours;
        try {
            forEachCell(f, chunkBox, (pos, state) -> place(level, f, pos, state));
            noSpawners(level, chunkBox, chunkPos);
            sealLandFluids(level, f, chunkBox);
        } finally {
            server.captureBlockSnapshots = was;
            List<BlockSnapshot> all = server.capturedBlockSnapshots;
            ours = new ArrayList<>(all.subList(Math.min(from, all.size()), all.size()));
            all.subList(Math.min(from, all.size()), all.size()).clear();
        }
        for (BlockSnapshot snap : ours) {
            BlockPos pos = snap.getPos();
            server.markAndNotifyBlock(pos, server.getChunkAt(pos), snap.getReplacedBlock(), server.getBlockState(pos), FLAGS, 512);
        }
    }

    /**
     * No spawner stands in a copy (D20): any spawner inside the copy's box in this chunk (a vanilla monster room grown in
     * the land before the copy was written, at its later generation step) becomes air. Only this chunk's block entities
     * are looked at.
     */
    private void noSpawners(WorldGenLevel level, BoundingBox chunkBox, ChunkPos chunkPos) {
        for (BlockPos p : List.copyOf(level.getChunk(chunkPos.x, chunkPos.z).getBlockEntitiesPos())) {
            if (boundingBox.isInside(p) && chunkBox.isInside(p) && level.getBlockState(p).getBlock() instanceof SpawnerBlock) {
                level.setBlock(p, Blocks.AIR.defaultBlockState(), FLAGS);
            }
        }
    }

    /**
     * No fluid of the land pours into a copy (D371): every cell of the land inside {@code chunkBox} (one the copy does not
     * write) that holds water or lava and touches one of the copy's open cells (carved air, or any cell the copy writes
     * that is not a whole block) by a face becomes the plain ground around it ({@link #sealWith}); a waterlogged block of
     * the land keeps its block and loses its water. The copy's open cells come from its file, so a fluid at a chunk's
     * edge is sealed beside open cells of the next chunk too, without that chunk being read; nothing outside
     * {@code chunkBox} is read or written, and the copy's own fluids (a lava pit) are its own cells, never touched.
     *
     * @return how many cells were sealed
     */
    int sealLandFluids(WorldGenLevel level, DungeonFile f, BoundingBox chunkBox) {
        Long2IntOpenHashMap written = new Long2IntOpenHashMap();
        // under a fluid the copy's cells are read three further out: lava's fire reaches two up and two across (D554)
        int margin = underSeal != null ? 3 : 1;
        BoundingBox around = new BoundingBox(chunkBox.minX() - margin, chunkBox.minY() - margin, chunkBox.minZ() - margin, chunkBox.maxX() + margin,
                chunkBox.maxY() + margin, chunkBox.maxZ() + margin);
        forEachCell(f, around, (pos, state) -> written.put(pos.asLong(), state.intValue()));
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(), n = new BlockPos.MutableBlockPos();
        int sealed = 0;
        for (Long2IntMap.Entry cell : written.long2IntEntrySet()) {
            if (!f.open[cell.getIntValue()]) continue;
            p.set(cell.getLongKey());
            for (Direction d : Direction.values()) {
                n.setWithOffset(p, d);
                if (!chunkBox.isInside(n) || written.containsKey(n.asLong())) continue;
                BlockState land = level.getBlockState(n);
                if (land.getFluidState().isEmpty()) continue;
                BlockState with;
                if (land.hasProperty(BlockStateProperties.WATERLOGGED)) with = land.setValue(BlockStateProperties.WATERLOGGED, false);
                else if (underSeal != null) with = roofLantern(n, written, f) ? Blocks.SEA_LANTERN.defaultBlockState() : underSeal;
                else with = sealWith(level, chunkBox, n);
                level.setBlock(n, with, FLAGS);
                sealed++;
            }
        }
        if (underSeal != null) sealed += sealLavaFire(level, f, chunkBox, written);
        return sealed;
    }

    /**
     * Under a fluid (D554): every lava cell of the land inside {@code chunkBox} from which lava's own fire could reach the
     * copy becomes the copy's stone too. Lava sets fire, on a random tick, in an air cell one or two cells up and up to
     * one or two across from it that has something burnable beside it, or on top of a burnable block beside it; so a lava
     * cell is sealed when a cell one up and one across, or two up and two across, is an air cell of the copy, or a cell
     * of the land beside a copy block that burns. Read from the copy's page (and this chunk box's lava) only.
     *
     * @return how many cells were sealed
     */
    private int sealLavaFire(WorldGenLevel level, DungeonFile f, BoundingBox chunkBox, Long2IntMap written) {
        boolean[] air = new boolean[f.states.length], burns = new boolean[f.states.length];
        for (int i = 0; i < f.states.length; i++) {
            BlockState s = f.state(rolls.palette(), i, rolls.turn());
            air[i] = s.isAir();
            burns[i] = s.getFlammability(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, Direction.UP) > 0;
        }
        BlockPos.MutableBlockPos q = new BlockPos.MutableBlockPos();
        int sealed = 0;
        for (BlockPos n : BlockPos.betweenClosed(chunkBox.minX(), chunkBox.minY(), chunkBox.minZ(), chunkBox.maxX(), chunkBox.maxY(), chunkBox.maxZ())) {
            if (written.containsKey(n.asLong()) || !level.getFluidState(n).is(FluidTags.LAVA)) continue;
            if (!fireReaches(n, written, air, burns, q)) continue;
            level.setBlock(n, roofLantern(n, written, f) ? Blocks.SEA_LANTERN.defaultBlockState() : underSeal, FLAGS);
            sealed++;
        }
        return sealed;
    }

    /** Whether lava at {@code n} could set fire where it reaches the copy (see {@link #sealLavaFire}). */
    static boolean fireReaches(BlockPos n, Long2IntMap written, boolean[] air, boolean[] burns, BlockPos.MutableBlockPos q) {
        for (int dy = 1; dy <= 2; dy++) {
            for (int dx = -dy; dx <= dy; dx++) {
                for (int dz = -dy; dz <= dy; dz++) {
                    q.set(n.getX() + dx, n.getY() + dy, n.getZ() + dz);
                    long at = q.asLong();
                    if (written.containsKey(at)) {
                        if (air[written.get(at)]) return true;
                        continue;
                    }
                    for (Direction d : Direction.values()) {
                        long by = BlockPos.offset(at, d);
                        if (written.containsKey(by) && burns[written.get(by)]) return true;
                    }
                }
            }
        }
        return false;
    }

    /**
     * What a sealed fluid at {@code at} becomes: the commonest block of plain ground (the tag {@link #LAND_SEALS}: the
     * land's, or the copy's own wall where it is plain stone) touching it by a face inside {@code chunkBox} (on a tie, the
     * one that reached that count first, looking below, above, north, south, west, east); with none, {@link #ground}.
     */
    static BlockState sealWith(WorldGenLevel level, BoundingBox chunkBox, BlockPos at) {
        Block best = null;
        int most = 0;
        Block[] seen = new Block[6];
        int[] count = new int[6];
        BlockPos.MutableBlockPos q = new BlockPos.MutableBlockPos();
        for (Direction d : Direction.values()) {
            q.setWithOffset(at, d);
            if (!chunkBox.isInside(q)) continue;
            BlockState s = level.getBlockState(q);
            if (!s.is(LAND_SEALS)) continue;
            int i = 0;
            while (seen[i] != null && seen[i] != s.getBlock()) i++;
            seen[i] = s.getBlock();
            if (++count[i] > most) {
                most = count[i];
                best = seen[i];
            }
        }
        return best != null ? best.defaultBlockState() : ground(at.getY());
    }

    /** The land's ground where nothing of it touches a sealed fluid: deepslate below height 0, stone from 0 up. */
    public static BlockState ground(int y) {
        return y < 0 ? Blocks.DEEPSLATE.defaultBlockState() : Blocks.STONE.defaultBlockState();
    }

    /** How many cells the copy writes inside {@code chunkBox} (base and rolled overlays): the per-chunk budget's count (D359). */
    public int cellsIn(BoundingBox chunkBox) {
        DungeonFile f = data();
        if (f == null) return 0;
        int[] n = {0};
        forEachCell(f, chunkBox, (pos, state) -> n[0]++);
        return n[0];
    }

    /** How many cell writes the copy makes in each chunk it reaches (base and rolled overlays; a cell an overlay writes again counts twice). */
    public Map<ChunkPos, Integer> writesByChunk() {
        DungeonFile f = data();
        Map<ChunkPos, Integer> out = new LinkedHashMap<>();
        if (f != null) forEachCell(f, boundingBox, (pos, state) -> out.merge(new ChunkPos(pos), 1, Integer::sum));
        return out;
    }

    /** Every cell the copy writes, in the order it writes them (a later cell at a place overrides an earlier), as palette indexes. */
    public Map<BlockPos, Integer> cells() {
        DungeonFile f = data();
        Map<BlockPos, Integer> out = new LinkedHashMap<>();
        if (f != null) forEachCell(f, boundingBox, (pos, state) -> out.put(pos.immutable(), state));
        return out;
    }

    /** Each cell inside {@code box}: the base's columns that reach it, then each rolled overlay, then the rolled ore. */
    private void forEachCell(DungeonFile f, BoundingBox box, BiConsumer<BlockPos, Integer> action) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        Turn turn = Turn.of(f, rolls.turn());
        for (DungeonFile.Column column : f.columns) {
            // the column's 16 by 16 of the page, turned, wholly outside the box: skipped
            BoundingBox c = turn.box(corner, column.x() * 16, 0, column.z() * 16, column.x() * 16 + 15, 0, column.z() * 16 + 15);
            if (c.minX() > box.maxX() || c.maxX() < box.minX() || c.minZ() > box.maxZ() || c.maxZ() < box.minZ()) continue;
            cells(turn, column.pos(), column.state(), box, p, action);
        }
        for (int i = 0; i < rolls.traps().length; i++) {
            if (rolls.traps()[i] < 0) continue;
            DungeonFile.Cells c = f.traps.get(i).variants().get(rolls.traps()[i]).cells();
            cells(turn, c.pos(), c.state(), box, p, action);
        }
        if (rolls.puzzle() >= 0) {
            DungeonFile.Cells c = f.puzzles.get(rolls.puzzle()).cells();
            cells(turn, c.pos(), c.state(), box, p, action);
        }
        for (int i = 0; i < rolls.rooms().length; i++) {
            if (rolls.rooms()[i] < 0) continue;
            DungeonFile.Cells c = f.rooms.get(i).variants().get(rolls.rooms()[i]).cells();
            cells(turn, c.pos(), c.state(), box, p, action);
        }
        // last, the rolled ore veins (D434, D570): candidates no rolled overlay writes, each vein in its kind's ore for its level
        DungeonFile.Ores ores = f.ores;
        if (ores != null) {
            int k = 0;
            for (int v = 0; v < rolls.veins().length; v++) {
                int kind = rolls.kinds()[v];
                for (int j = 0; j < rolls.veins()[v] && k < rolls.ores().length; j++, k++) {
                    int i = rolls.ores()[k];
                    turn.set(p, corner, ores.pos()[i]);
                    if (box.isInside(p)) action.accept(p, ores.state(i, kind));
                }
            }
        }
    }

    private void cells(Turn turn, int[] pos, int[] state, BoundingBox box, BlockPos.MutableBlockPos p, BiConsumer<BlockPos, Integer> action) {
        for (int i = 0; i < pos.length; i++) {
            turn.set(p, corner, pos[i]);
            if (box.isInside(p)) action.accept(p, state[i]);
        }
    }

    /**
     * Writes one cell: a block entity there first gives up its contents (nothing drops), then the block, then its data.
     *
     * <p>In worldgen ({@code level} a {@link WorldGenRegion}) the land's block entity at the cell is dropped whole first
     * (D487): a chunk still being made keeps a real block entity under any new block that holds one, so the copy's block
     * would carry the land's (a monster room's chest under a copy's chest or statue). Then, where the written block makes
     * no block entity at that state and place (the other parts of a multi-block), worldgen's placeholder there is removed
     * (D486), so the chunk, once whole, never tries to load one there and logs nothing.
     */
    private void place(WorldGenLevel level, DungeonFile f, BlockPos pos, int index) {
        boolean worldgen = level instanceof WorldGenRegion;
        if (level.getBlockState(pos).hasBlockEntity()) {
            if (worldgen) level.getChunk(pos).removeBlockEntity(pos);
            else Clearable.tryClear(level.getBlockEntity(pos));
        }
        BlockState state = f.state(rolls.palette(), index, rolls.turn());
        level.setBlock(pos, state, FLAGS);
        if (worldgen && state.hasBlockEntity() && !makesBlockEntity(state, pos)) level.getChunk(pos).removeBlockEntity(pos);
        CompoundTag data = f.blockData[index];
        if (data == null) return;
        BlockEntity be = level.getBlockEntity(pos);
        if (be == null) return;
        CompoundTag tag = data.copy();
        if (tag.contains("LootTable")) tag.putLong("LootTableSeed", lootSeed(pos));
        be.load(tag);
        be.setChanged();
    }

    /** Whether {@code state}'s block makes a block entity at that state and place (D486): the block itself is asked. */
    static boolean makesBlockEntity(BlockState state, BlockPos pos) {
        return state.getBlock() instanceof EntityBlock block && block.newBlockEntity(pos, state) != null;
    }

    /** A container's loot seed:from the copy's seed and the container's place in it, never from the chunk order. */
    long lootSeed(BlockPos pos) {
        long h = seed ^ 0x6A09E667F3BCC909L;
        h = (h ^ (pos.getX() - corner.getX())) * 0x9E3779B97F4A7C15L;
        h = (h ^ (pos.getY() - corner.getY())) * 0xBF58476D1CE4E5B9L;
        h = (h ^ (pos.getZ() - corner.getZ())) * 0x94D049BB133111EBL;
        return h ^ (h >>> 31);
    }

    /**
     * The copy's record (D357) in world positions as the piece stands now, or null when its file does not read.
     *
     * @param structure the structure's id, for the key
     */
    @Nullable
    public CopyRecord record(String structure) {
        DungeonFile f = data();
        if (f == null) return null;
        DungeonFile.Parts parts = f.parts;
        Turn turn = Turn.of(f, rolls.turn());
        BlockPos origin = turn.at(corner, f.originX, f.originY, f.originZ);
        List<TrapSpot> spots = new ArrayList<>();
        List<BoundingBox> rooms = new ArrayList<>();
        List<PitLid> pits = new ArrayList<>();
        for (int i = 0; i < rolls.traps().length; i++) {
            if (rolls.traps()[i] < 0) continue;
            DungeonFile.TrapVariant v = f.traps.get(i).variants().get(rolls.traps()[i]);
            for (DungeonFile.TrapRow row : v.traps()) {
                spots.add(new TrapSpot(turn.at(corner, row.pos()), row.block(), turn.facing(row.facing()), row.look(), writtenAt(f, rolls.palette(), rolls.turn(), v.cells(), row.pos())));
            }
            for (BoundingBox r : v.rooms()) rooms.add(turn.box(corner, r));
            for (DungeonFile.Pit p : v.pits()) pits.add(new PitLid(turn.at(corner, p.plate()), java.util.Arrays.stream(p.lid()).mapToObj(l -> turn.at(corner, l)).toList()));
        }
        Map<BlockPos, String> tables = new LinkedHashMap<>();
        BlockPos legendary = null;
        List<BlockPos> chests = new ArrayList<>();
        for (DungeonFile.Chest c : parts.chests()) {
            BlockPos p = turn.at(corner, c.pos());
            tables.put(p, c.table());
            if ("L".equals(c.tier()) && legendary == null) legendary = p;
            else chests.add(p);
        }
        String puzzle = "";
        List<BlockPos> puzzleSpots = new ArrayList<>();
        Map<BlockPos, Integer> weights = new LinkedHashMap<>();
        if (rolls.puzzle() >= 0) {
            DungeonFile.Puzzle pz = f.puzzles.get(rolls.puzzle());
            puzzle = pz.rule();
            for (int s : pz.spots()) puzzleSpots.add(turn.at(corner, s));
            for (Map.Entry<Integer, Integer> w : pz.weights().entrySet()) weights.put(turn.at(corner, w.getKey()), w.getValue());
        }
        List<BoundingBox> doors = parts.vaultDoors().stream().map(d -> turn.box(corner, d.box())).toList();
        List<BoundingBox> vaults = parts.vaults().stream().map(v -> turn.box(corner, v)).toList();
        BoundingBox altar = parts.altar() == null ? null : turn.box(corner, parts.altar().box());
        CopyParts copyParts = new CopyParts(doors, altar, legendary, chests, puzzle, puzzleSpots, vaults);
        List<BlockPos> guards = new ArrayList<>();
        for (int g : parts.guards()) guards.add(turn.at(corner, g));
        List<BlockPos> boss = new ArrayList<>();
        for (int b : parts.boss()) boss.add(turn.at(corner, b));
        return new CopyRecord(structure, origin, seed, new BoundingBox(boundingBox.minX(), boundingBox.minY(), boundingBox.minZ(), boundingBox.maxX(), boundingBox.maxY(), boundingBox.maxZ()),
                parts.entrance() < 0 ? null : turn.at(corner, parts.entrance()), List.copyOf(spots), List.copyOf(rooms), copyParts, List.copyOf(guards), List.copyOf(boss),
                Map.copyOf(tables), Map.copyOf(weights), List.copyOf(pits));
    }

    /**
     * The state an overlay writes at its packed position {@code p} (its last write there) in {@code palette}, turned as the
     * copy is, or null when it writes none there.
     */
    @Nullable
    private static BlockState writtenAt(DungeonFile f, int palette, int turn, DungeonFile.Cells cells, int p) {
        BlockState found = null;
        for (int i = 0; i < cells.pos().length; i++) if (cells.pos()[i] == p) found = f.state(palette, cells.state()[i], turn);
        return found;
    }

    /** The copy's turn over its file's page, or null when its file does not read. */
    @Nullable
    public Turn turn() {
        DungeonFile f = data();
        return f == null ? null : Turn.of(f, rolls.turn());
    }

    /** Where the page's packed position {@code p} stands in the world as the piece stands now, or null when its file does not read. */
    @Nullable
    public BlockPos at(int p) {
        Turn t = turn();
        return t == null ? null : t.at(corner, p);
    }
}
