package com.mrgregles.bsp_dungeons_bosses_loot.structure;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.server.ServerLifecycleHooks;

import javax.annotation.Nullable;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * One dungeon version and form as {@code tools/gen_structures.py} writes it (D354, D367): a gzipped NBT file at
 * {@code data/<namespace>/dungeons/<dungeon>/<id>.nbt}, read once, the first time a copy of it is made or placed, and kept
 * in this packed form (int arrays, about 8 bytes a cell). Every position is packed {@code x | z << 8 | y << 16} from the
 * copy's lowest corner. Immutable once read, so any worldgen thread may use it.
 *
 * <p>The palette's Lootr chest is a vanilla chest with the same table, facing and type where Lootr is absent (D16, D358);
 * a block no mod registers makes the whole file unreadable (logged, and no copy of it is made).
 */
@Mod.EventBusSubscriber(modid = BspDungeonsBossesLoot.MODID)
public final class DungeonFile {
    /** The format this reader knows (the generator's {@code FORMAT}). */
    public static final int FORMAT = 1;
    static final ResourceLocation LOOTR_CHEST = new ResourceLocation("lootr", "lootr_chest");
    static final ResourceLocation CHEST = new ResourceLocation("minecraft", "chest");
    private static final Map<ResourceLocation, Optional<DungeonFile>> CACHE = new ConcurrentHashMap<>();

    public final ResourceLocation id;
    public final String dungeon;
    public final String form;
    /** The copy's size each way: x, y, z. */
    public final int sizeX, sizeY, sizeZ;
    /** Where the page's origin (the footprint's middle, standing level on the surface) lies from the lowest corner. */
    public final int originX, originY, originZ;
    /** The first palette's block states (D442): what an older copy, or a copy that rolled palette 0, writes. */
    public final BlockState[] states;
    /**
     * Every palette's block states, the first being {@link #states} (D440, D442): entry i of each names the block that palette
     * writes where the first writes entry i, so the cells are the same whichever palette a copy rolls (D443).
     */
    public final BlockState[][] palettes;
    /**
     * Every palette's block states in each turn (D372): {@code turned[turn][palette][entry]}, the state turned as the game
     * turns a block ({@code BlockState.rotate}), worked out once when the file is read.
     */
    private final BlockState[][][] turned;
    /** The palettes' names (the first "A" when the file names none). */
    public final List<String> paletteNames;
    /** Each palette entry's block entity data, or null; the same in every palette. */
    public final CompoundTag[] blockData;
    /**
     * Whether each palette entry leaves its cell open: anything but a whole block (carved air, a ladder, a rail, a slab,
     * a fence, the copy's own lava), so a fluid of the land beside it could pour into the copy or stand open to it (D371).
     */
    public final boolean[] open;
    public final List<Column> columns;
    public final List<TrapSpotData> traps;
    public final List<Puzzle> puzzles;
    public final List<Room> rooms;
    public final Parts parts;
    /** The ore candidates of a form that has ore (D82, D434), or null (a small form, a file with none). */
    @Nullable
    public final Ores ores;
    /** How many cells the file holds in all (base and every overlay), and the bytes its arrays take in memory. */
    public final int cells;
    public final long bytes;

    /** A 16 by 16 column of the base, from the copy's lowest corner. */
    public record Column(int x, int z, int[] pos, int[] state) {
    }

    /** Cells to write: positions and palette indexes. */
    public record Cells(int[] pos, int[] state) {
        static Cells of(CompoundTag t) {
            int[] pos = t.getIntArray("pos"), state = t.getIntArray("state");
            if (pos.length != state.length) throw new IllegalArgumentException("pos and state differ in length");
            return new Cells(pos, state);
        }
    }

    /** A trap block a variant places, to record as one of the copy's trap spots. */
    public record TrapRow(int pos, ResourceLocation block, Direction facing, String look) {
    }

    /** One variant of a trap spot: its kind, band (mild, mid, deadly), pit depth, cells, trap blocks, Sealing Rooms and pits (D479). */
    public record TrapVariant(String kind, String band, int depth, Cells cells, List<TrapRow> traps, List<BoundingBox> rooms, List<Pit> pits) {
        public TrapVariant(String kind, String band, int depth, Cells cells, List<TrapRow> traps, List<BoundingBox> rooms) {
            this(kind, band, depth, cells, traps, rooms, List.of());
        }
    }

    /** A pit a variant digs (D479): its plate's packed position and its lid's trapdoors'. */
    public record Pit(int plate, int[] lid) {
    }

    /** A trap spot: its place, the corridor's axis, its level (1 to 4) and the variants the export kept. */
    public record TrapSpotData(int pos, String axis, int level, int width, List<TrapVariant> variants) {
    }

    /** One puzzle of the pool: its page code, its rule ("" for none: never rolled, D342), cells, spots in the rule's order, stones' weights. */
    public record Puzzle(String code, String rule, Cells cells, int[] spots, Map<Integer, Integer> weights) {
    }

    /** A dressed room: its box, the page's kind, and each kind's dressing (D353). */
    public record RoomVariant(String kind, Cells cells) {
    }

    public record Room(BoundingBox box, String kind, List<RoomVariant> variants) {
    }

    public record Chest(int pos, String tier, String table) {
    }

    public record Altar(BoundingBox box, int master, Direction facing, int step) {
    }

    public record VaultDoor(BoundingBox box, int master, Direction facing) {
    }

    /**
     * The ore candidates (D82, D434): wall cells of the base beside its carved air, outside the page's keep boxes and three
     * blocks from any door, as the exporter finds them, each with its level (1 to 4; 3 and 4 lie in deepslate); the
     * palette entries of each ore the kit rolls, two a kind: on levels 1 and 2, then on 3 and 4 ({@code states}; the
     * Carvers' Deep's Magnatite is one kind, the First Reliquary's Tetrium and Illyrium two, D570), each the same block in
     * every palette and whole, so a copy's land seals are the same with ore or without; and how many levels the form has.
     */
    public record Ores(String kit, int levels, int[] pos, byte[] level, int[] states) {
        /** The first kind's palette entry on levels 1 and 2. */
        public int upper() {
            return states[0];
        }

        /** The first kind's palette entry on levels 3 and 4. */
        public int lower() {
            return states[1];
        }

        /** How many kinds of ore the file names. */
        public int kinds() {
            return states.length / 2;
        }

        /** The palette entry candidate {@code i} is written with when it becomes ore of the first kind. */
        public int state(int i) {
            return state(i, 0);
        }

        /** The palette entry candidate {@code i} is written with when it becomes ore of {@code kind}. */
        public int state(int i, int kind) {
            return states[2 * kind + (level[i] >= 3 ? 1 : 0)];
        }
    }

    /** The copy's parts, every position from the lowest corner; {@code entrance} -1 for none. */
    public record Parts(int entrance, List<Chest> chests, int[] guards, int[] boss, @Nullable Altar altar, List<VaultDoor> vaultDoors, List<BoundingBox> vaults) {
    }

    private DungeonFile(ResourceLocation id, CompoundTag root, boolean lootr) {
        this.id = id;
        if (root.getInt("format") != FORMAT) throw new IllegalArgumentException("format " + root.getInt("format") + ", not " + FORMAT);
        dungeon = root.getString("dungeon");
        form = root.getString("id");
        int[] size = root.getIntArray("size"), origin = root.getIntArray("origin");
        if (size.length != 3 || origin.length != 3) throw new IllegalArgumentException("no size or origin");
        sizeX = size[0];
        sizeY = size[1];
        sizeZ = size[2];
        if (sizeX < 1 || sizeY < 1 || sizeZ < 1 || sizeX > 256 || sizeY > 256 || sizeZ > 256) throw new IllegalArgumentException("size " + sizeX + " " + sizeY + " " + sizeZ);
        originX = origin[0];
        originY = origin[1];
        originZ = origin[2];
        ListTag palette = root.getList("palette", Tag.TAG_COMPOUND);
        states = new BlockState[palette.size()];
        blockData = new CompoundTag[palette.size()];
        for (int i = 0; i < states.length; i++) {
            CompoundTag entry = palette.getCompound(i);
            states[i] = state(entry, lootr);
            blockData[i] = entry.contains("nbt", Tag.TAG_COMPOUND) ? entry.getCompound("nbt").copy() : null;
        }
        ListTag more = root.getList("palettes", Tag.TAG_LIST);
        palettes = new BlockState[1 + more.size()][];
        palettes[0] = states;
        for (int p = 0; p < more.size(); p++) {
            ListTag list = more.getList(p);
            if (list.size() != states.length) throw new IllegalArgumentException("palette " + (p + 1) + " has " + list.size() + " entries, not " + states.length);
            palettes[p + 1] = new BlockState[states.length];
            for (int i = 0; i < states.length; i++) palettes[p + 1][i] = state(list.getCompound(i), lootr);
        }
        turned = new BlockState[Turn.TURNS][palettes.length][];
        for (int t = 0; t < Turn.TURNS; t++) {
            for (int p = 0; p < palettes.length; p++) {
                turned[t][p] = new BlockState[states.length];
                for (int i = 0; i < states.length; i++) turned[t][p][i] = turn(palettes[p][i], Turn.rotation(t));
            }
        }
        List<String> names = new ArrayList<>();
        for (Tag t : root.getList("palette_names", Tag.TAG_STRING)) names.add(t.getAsString());
        if (names.isEmpty()) names.add("A");
        if (names.size() != palettes.length) throw new IllegalArgumentException(names.size() + " palette names for " + palettes.length + " palettes");
        paletteNames = List.copyOf(names);
        open = new boolean[states.length];
        for (int i = 0; i < states.length; i++) {
            open[i] = !states[i].isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
            // every palette leaves the same cells open, so the land's fluids are sealed alike whichever a copy rolls (D371)
            for (BlockState[] pal : palettes)
                if (open[i] == pal[i].isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO))
                    throw new IllegalArgumentException("entry " + i + " is a whole block in one palette and not in another: " + states[i] + ", " + pal[i]);
        }
        long count = 0, mem = (long) states.length * 64 * palettes.length;
        List<Column> cols = new ArrayList<>();
        for (Tag t : root.getList("columns", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) t;
            Cells cells = check(Cells.of(c));
            cols.add(new Column(c.getInt("x"), c.getInt("z"), cells.pos(), cells.state()));
            count += cells.pos().length;
        }
        columns = List.copyOf(cols);
        List<TrapSpotData> spots = new ArrayList<>();
        for (Tag t : root.getList("traps", Tag.TAG_COMPOUND)) {
            CompoundTag s = (CompoundTag) t;
            List<TrapVariant> variants = new ArrayList<>();
            for (Tag v : s.getList("variants", Tag.TAG_COMPOUND)) {
                CompoundTag vt = (CompoundTag) v;
                List<TrapRow> rows = new ArrayList<>();
                for (Tag r : vt.getList("traps", Tag.TAG_COMPOUND)) {
                    CompoundTag rt = (CompoundTag) r;
                    ResourceLocation block = ResourceLocation.tryParse(rt.getString("block"));
                    Direction facing = Direction.byName(rt.getString("facing"));
                    if (block == null || facing == null) throw new IllegalArgumentException("a trap row " + rt);
                    rows.add(new TrapRow(inside(rt.getInt("pos")), block, facing, rt.getString("look")));
                }
                List<BoundingBox> rooms = new ArrayList<>();
                for (Tag r : vt.getList("rooms", Tag.TAG_INT_ARRAY)) rooms.add(box(((net.minecraft.nbt.IntArrayTag) r).getAsIntArray()));
                // files written before pits were recorded (D479) have none
                List<Pit> pits = new ArrayList<>();
                for (Tag r : vt.getList("pits", Tag.TAG_COMPOUND)) {
                    CompoundTag pt = (CompoundTag) r;
                    int[] lid = pt.getIntArray("lid");
                    if (lid.length == 0 || lid.length > com.mrgregles.bsp_dungeons_bosses_loot.copy.PitLid.MAX_LID) throw new IllegalArgumentException("a pit with " + lid.length + " trapdoors");
                    for (int i = 0; i < lid.length; i++) lid[i] = inside(lid[i]);
                    pits.add(new Pit(inside(pt.getInt("plate")), lid));
                }
                Cells cells = check(Cells.of(vt));
                count += cells.pos().length;
                variants.add(new TrapVariant(vt.getString("kind"), vt.getString("band"), vt.getInt("depth"), cells, List.copyOf(rows), List.copyOf(rooms), List.copyOf(pits)));
            }
            spots.add(new TrapSpotData(inside(s.getInt("pos")), s.getString("axis"), s.getInt("level"), s.getInt("width"), List.copyOf(variants)));
        }
        traps = List.copyOf(spots);
        List<Puzzle> pz = new ArrayList<>();
        for (Tag t : root.getList("puzzles", Tag.TAG_COMPOUND)) {
            CompoundTag p = (CompoundTag) t;
            Map<Integer, Integer> weights = new java.util.LinkedHashMap<>();
            for (Tag w : p.getList("weights", Tag.TAG_COMPOUND)) weights.put(inside(((CompoundTag) w).getInt("pos")), ((CompoundTag) w).getInt("weight"));
            int[] spotsOf = p.getIntArray("spots");
            for (int s : spotsOf) inside(s);
            Cells cells = check(Cells.of(p));
            count += cells.pos().length;
            pz.add(new Puzzle(p.getString("code"), p.getString("rule"), cells, spotsOf, Map.copyOf(weights)));
        }
        puzzles = List.copyOf(pz);
        List<Room> rs = new ArrayList<>();
        for (Tag t : root.getList("rooms", Tag.TAG_COMPOUND)) {
            CompoundTag r = (CompoundTag) t;
            List<RoomVariant> variants = new ArrayList<>();
            for (Tag v : r.getList("variants", Tag.TAG_COMPOUND)) {
                Cells cells = check(Cells.of((CompoundTag) v));
                count += cells.pos().length;
                variants.add(new RoomVariant(((CompoundTag) v).getString("kind"), cells));
            }
            rs.add(new Room(box(r.getIntArray("box")), r.getString("kind"), List.copyOf(variants)));
        }
        rooms = List.copyOf(rs);
        parts = parts(root.getCompound("parts"));
        ores = root.contains("ores", Tag.TAG_COMPOUND) ? ores(root.getCompound("ores")) : null;
        if (ores != null) mem += ores.pos().length * 5L;
        cells = (int) count;
        bytes = mem + count * 8L;
    }

    private Parts parts(CompoundTag p) {
        List<Chest> chests = new ArrayList<>();
        for (Tag t : p.getList("chests", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) t;
            chests.add(new Chest(inside(c.getInt("pos")), c.getString("tier"), c.getString("table")));
        }
        Altar altar = null;
        if (p.contains("altar", Tag.TAG_COMPOUND)) {
            CompoundTag a = p.getCompound("altar");
            altar = new Altar(box(a.getIntArray("box")), inside(a.getInt("master")), facing(a.getString("facing")), inside(a.getInt("step")));
        }
        List<VaultDoor> doors = new ArrayList<>();
        for (Tag t : p.getList("vault_doors", Tag.TAG_COMPOUND)) {
            CompoundTag d = (CompoundTag) t;
            doors.add(new VaultDoor(box(d.getIntArray("box")), inside(d.getInt("master")), facing(d.getString("facing"))));
        }
        List<BoundingBox> vaults = new ArrayList<>();
        for (Tag t : p.getList("vaults", Tag.TAG_INT_ARRAY)) vaults.add(box(((net.minecraft.nbt.IntArrayTag) t).getAsIntArray()));
        int[] guards = p.getIntArray("guards"), boss = p.getIntArray("boss");
        for (int g : guards) inside(g);
        for (int b : boss) inside(b);
        return new Parts(p.contains("entrance", Tag.TAG_INT) ? inside(p.getInt("entrance")) : -1, List.copyOf(chests), guards, boss, altar, List.copyOf(doors), List.copyOf(vaults));
    }

    /** The ore candidates, each inside the copy with a level from 1 to the form's, and each ore entry whole in every palette, two a kind the kit rolls. */
    private Ores ores(CompoundTag o) {
        int[] pos = o.getIntArray("pos");
        byte[] level = o.getByteArray("level");
        int levels = o.getInt("levels");
        if (pos.length != level.length) throw new IllegalArgumentException("the ore candidates' pos and level differ in length");
        if (levels < 1 || levels > 4) throw new IllegalArgumentException("ore over " + levels + " levels");
        for (int i = 0; i < pos.length; i++) {
            inside(pos[i]);
            if (level[i] < 1 || level[i] > levels) throw new IllegalArgumentException("an ore candidate on level " + level[i] + " of " + levels);
        }
        int[] state = o.getIntArray("state");
        String kit = o.getString("kit");
        int kinds = CopyRolls.kindsOf(kit);
        if (kinds < 1) throw new IllegalArgumentException("the ore kit " + kit + " is one no copy rolls");
        if (state.length != 2 * kinds) throw new IllegalArgumentException("the ores name " + state.length + " palette entries, not " + 2 * kinds + " for the kit " + kit);
        for (int s : state) {
            if (s < 0 || s >= states.length) throw new IllegalArgumentException("the ore's state " + s + " is not in the palette");
            if (open[s]) throw new IllegalArgumentException("the ore's state " + states[s] + " is not a whole block");
            for (BlockState[] pal : palettes) if (pal[s] != states[s]) throw new IllegalArgumentException("the ore is " + states[s] + " in one palette and " + pal[s] + " in another");
        }
        return new Ores(kit, levels, pos, level, state);
    }

    private static Direction facing(String name) {
        Direction d = Direction.byName(name);
        if (d == null) throw new IllegalArgumentException("no facing " + name);
        return d;
    }

    /** The cells, every position inside the copy and every state in the palette. */
    private Cells check(Cells c) {
        for (int i = 0; i < c.pos().length; i++) {
            inside(c.pos()[i]);
            if (c.state()[i] < 0 || c.state()[i] >= states.length) throw new IllegalArgumentException("state " + c.state()[i] + " is not in the palette");
        }
        return c;
    }

    private int inside(int p) {
        if ((p & 255) >= sizeX || (p >> 8 & 255) >= sizeZ || (p >> 16 & 255) >= sizeY || p >>> 24 != 0) throw new IllegalArgumentException("position " + p + " lies outside the copy");
        return p;
    }

    private BoundingBox box(int[] b) {
        if (b.length != 6) throw new IllegalArgumentException("a box of " + b.length);
        BoundingBox box = new BoundingBox(b[0], b[1], b[2], b[3], b[4], b[5]);
        if (b[0] < 0 || b[1] < 0 || b[2] < 0 || b[3] >= sizeX || b[4] >= sizeY || b[5] >= sizeZ) throw new IllegalArgumentException("the box " + box + " lies outside the copy");
        return box;
    }

    /**
     * The block state of a palette entry. A Lootr chest is a vanilla chest with the same properties where Lootr is
     * absent ({@code lootr} false); any other block no mod registers is refused.
     */
    static BlockState state(CompoundTag entry, boolean lootr) {
        ResourceLocation name = ResourceLocation.tryParse(entry.getString("Name"));
        if (name == null) throw new IllegalArgumentException("a palette entry with no name: " + entry);
        CompoundTag e = entry;
        if (name.equals(LOOTR_CHEST) && !lootr) {
            e = entry.copy();
            e.putString("Name", CHEST.toString());
            name = CHEST;
        }
        if (!BuiltInRegistries.BLOCK.containsKey(name)) throw new IllegalArgumentException("no mod registers the block " + name);
        return NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), e);
    }

    /** Whether Lootr's chest is registered in this game. */
    static boolean lootrPresent() {
        return BuiltInRegistries.BLOCK.containsKey(LOOTR_CHEST);
    }

    // ---- positions -------------------------------------------------------------------------------------------------

    public static int x(int p) {
        return p & 255;
    }

    public static int z(int p) {
        return p >> 8 & 255;
    }

    public static int y(int p) {
        return p >> 16 & 255;
    }

    /** The file's position {@code p} in the world, for a copy whose lowest corner is {@code corner}. */
    public static BlockPos at(BlockPos corner, int p) {
        return corner.offset(x(p), y(p), z(p));
    }

    /** The file's box in the world, for a copy whose lowest corner is {@code corner}. */
    public static BoundingBox at(BlockPos corner, BoundingBox b) {
        return b.moved(corner.getX(), corner.getY(), corner.getZ());
    }

    /** How many palettes a copy of this file may roll (D440). */
    public int paletteCount() {
        return palettes.length;
    }

    /** The block state palette {@code palette} writes for entry {@code index}. */
    public BlockState state(int palette, int index) {
        return palettes[palette][index];
    }

    /**
     * {@code state} turned {@code rotation} as the game turns a block ({@code BlockState.rotate}); a block whose own turn
     * leaves a horizontal facing as it was (the game's decorated pot has none in 1.20.1) has that facing turned too.
     */
    static BlockState turn(BlockState state, net.minecraft.world.level.block.Rotation rotation) {
        BlockState out = state.rotate(rotation);
        if (rotation == net.minecraft.world.level.block.Rotation.NONE) return out;
        for (net.minecraft.world.level.block.state.properties.DirectionProperty facing : List.of(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING,
                net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING)) {
            if (!state.hasProperty(facing) || !out.hasProperty(facing)) continue;
            Direction d = state.getValue(facing);
            if (d.getAxis().isHorizontal() && out.getValue(facing) == d) out = out.setValue(facing, rotation.rotate(d));
        }
        return out;
    }

    /** The block state palette {@code palette} writes for entry {@code index} in a copy turned {@code turn} quarters clockwise. */
    public BlockState state(int palette, int index, int turn) {
        return turned[turn][palette][index];
    }

    /** The puzzles a copy may roll: those whose rule is not empty (D342). */
    public List<Puzzle> ruledPuzzles() {
        return puzzles.stream().filter(p -> !p.rule().isEmpty()).toList();
    }

    // ---- reading ---------------------------------------------------------------------------------------------------

    /** The file for {@code id} (as {@code bsp_dungeons_bosses_loot:carvers_deep/1s}), read the first time it is asked for; null when it is missing or unreadable (logged once). */
    @Nullable
    public static DungeonFile get(ResourceLocation id) {
        return CACHE.computeIfAbsent(id, DungeonFile::load).orElse(null);
    }

    private static Optional<DungeonFile> load(ResourceLocation id) {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) return Optional.empty();
        return read(server.getResourceManager(), id, lootrPresent());
    }

    /** Reads the file for {@code id} from {@code resources}, timing it; empty (logged) when it is missing or does not read. */
    static Optional<DungeonFile> read(ResourceManager resources, ResourceLocation id, boolean lootr) {
        ResourceLocation path = new ResourceLocation(id.getNamespace(), "dungeons/" + id.getPath() + ".nbt");
        long start = System.nanoTime();
        Optional<Resource> resource = resources.getResource(path);
        if (resource.isEmpty()) {
            BspDungeonsBossesLoot.LOGGER.error("BSP-Dungeons-Bosses-Loot: the dungeon file {} is missing; no copy of {} is made", path, id);
            return Optional.empty();
        }
        try (InputStream in = resource.get().open()) {
            DungeonFile file = new DungeonFile(id, NbtIo.readCompressed(in), lootr);
            BspDungeonsBossesLoot.LOGGER.info("BSP-Dungeons-Bosses-Loot: read the dungeon file {} in {} ms: {} x {} x {}, {} cells, about {} KiB in memory",
                    id, String.format("%.1f", (System.nanoTime() - start) / 1e6), file.sizeX, file.sizeY, file.sizeZ, file.cells, file.bytes / 1024);
            return Optional.of(file);
        } catch (Exception e) {
            BspDungeonsBossesLoot.LOGGER.error("BSP-Dungeons-Bosses-Loot: the dungeon file {} does not read; no copy of {} is made", path, id, e);
            return Optional.empty();
        }
    }

    /** A file read from a tag (the GameTests' own forms, as with Lootr absent). */
    public static DungeonFile of(ResourceLocation id, CompoundTag root, boolean lootr) {
        return new DungeonFile(id, root, lootr);
    }

    /** Puts {@code file} under its id, so copies of it read it from here (the GameTests' own forms). */
    public static void put(DungeonFile file) {
        CACHE.put(file.id, Optional.of(file));
    }

    /** Forgets every file read once a data pack reload has applied: each is read again when next used. */
    @SubscribeEvent
    public static void onReload(AddReloadListenerEvent event) {
        event.addListener(new net.minecraft.server.packs.resources.SimplePreparableReloadListener<Void>() {
            @Override
            protected Void prepare(ResourceManager resources, net.minecraft.util.profiling.ProfilerFiller profiler) {
                return null;
            }

            @Override
            protected void apply(Void nothing, ResourceManager resources, net.minecraft.util.profiling.ProfilerFiller profiler) {
                CACHE.clear();
            }
        });
    }
}
