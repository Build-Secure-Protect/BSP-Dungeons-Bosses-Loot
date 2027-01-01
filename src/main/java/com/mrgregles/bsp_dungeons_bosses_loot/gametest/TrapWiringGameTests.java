package com.mrgregles.bsp_dungeons_bosses_loot.gametest;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyIndex;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyParts;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.DungeonCopy;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.PitLid;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.CopyPiece;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.CopyRecord;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.CopyRolls;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.DungeonFile;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.PitLids;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.level.block.BasePressurePlateBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.RedStoneWireBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.TripWireBlock;
import net.minecraft.world.level.block.TripWireHookBlock;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.CarversDeepCopyGameTests.Placed;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.CarversDeepCopyGameTests.seedOf;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.CarversDeepFormGameTests.FORMS;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.CarversDeepFormGameTests.cell;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.CarversDeepFormGameTests.file;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.CopySealGameTests.check;

/**
 * The vanilla traps work in the world by themselves (D363, DBL-3b2).
 *
 * <ul>
 * <li>Arrow traps (D480): two tripwire hooks facing each other across the corridor at the string's ends, the string
 * between them attached, and redstone in a channel behind each wall lying on the block each hook hangs on and on the
 * block behind every dispenser, as every form's file writes them; in a placed copy, a creature walking into the string
 * makes every dispenser of that trap shoot once, and no other trap's.</li>
 * <li>Pits (D479): each pit variant records its plate and the nine trapdoors of its lid, shut, the plate on a solid
 * block; a registered copy knows its pits, saved and read back with it and forgotten with it; in a placed copy, a
 * creature on the plate opens the whole lid, the middle too, and it shuts about a second after the plate is let go
 * or when the plate is taken away; a block set in a lid cell, and a trapdoor of no pit, are left as they are.</li>
 * </ul>
 *
 * <p>Vanilla's stone plate and tripwire are pressed by any creature standing in them, a player as a pig, so the placed
 * copies' traps are sprung by a pig standing still in the cell (invulnerable, with no speed). The test server's mock
 * players are not in the level, so a plate or a string never sees them. Batches: {@code dbl_trap_wiring} (no world) and
 * {@code dbl_trap_wiring_far} (far slots 60 and 61).
 */
@GameTestHolder(BspDungeonsBossesLoot.MODID)
@PrefixGameTestTemplate(false)
public class TrapWiringGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;
    static final Set<String> ARROWS = Set.of("arrows", "slowing arrows", "poison arrows");

    static String kindOf(DungeonFile f, int spot, CopyRolls r) {
        int v = r.traps()[spot];
        return v < 0 ? "" : f.traps.get(spot).variants().get(v).kind();
    }

    /** The base of a form with no overlay rolled, by world position, for a copy whose lowest corner is {@code corner}. */
    private static Map<BlockPos, Integer> base(DungeonFile f, BlockPos corner) {
        int[] none = new int[f.traps.size()], dressed = new int[f.rooms.size()];
        Arrays.fill(none, -1);
        Arrays.fill(dressed, -1);
        return new CopyPiece(f, corner, seedOf(0), new CopyRolls(none, -1, dressed, 0)).cells();
    }

    // ---- every form's file ---------------------------------------------------------------------------------------------

    @GameTest(template = EMPTY, batch = "dbl_trap_wiring")
    public void every_arrow_trap_of_every_form_is_wired_and_every_pit_recorded(GameTestHelper h) {
        BlockPos corner = new BlockPos(2000, 10, 2000);
        int arrows = 0, pits = 0, dispensers = 0;
        for (String form : FORMS) {
            DungeonFile f = file(form);
            Map<BlockPos, Integer> base = base(f, corner);
            int ground = corner.getY() + f.originY;
            for (DungeonFile.TrapSpotData spot : f.traps) {
                for (DungeonFile.TrapVariant v : spot.variants()) {
                    String what = form + "'s trap spot at " + cell(spot.pos()) + ": its " + v.kind() + (v.kind().endsWith("pit") ? " " + v.depth() : "");
                    Map<BlockPos, BlockState> over = new HashMap<>();
                    for (int c = 0; c < v.cells().pos().length; c++) over.put(DungeonFile.at(corner, v.cells().pos()[c]), f.state(0, v.cells().state()[c]));
                    java.util.function.Function<BlockPos, BlockState> at = p -> {
                        if (over.containsKey(p)) return over.get(p);
                        Integer s = base.get(p);
                        return s == null ? (p.getY() < ground ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState()) : f.state(0, s);
                    };
                    java.util.function.Predicate<BlockPos> solid = p -> at.apply(p).isCollisionShapeFullBlock(h.getLevel(), p);
                    if (ARROWS.contains(v.kind())) {
                        arrows++;
                        check(v.pits().isEmpty(), what + " records a pit");
                        List<BlockPos> hooks = new ArrayList<>();
                        for (Map.Entry<BlockPos, BlockState> e : over.entrySet()) if (e.getValue().getBlock() instanceof TripWireHookBlock) hooks.add(e.getKey());
                        check(hooks.size() == 2, what + " has " + hooks.size() + " tripwire hooks");
                        BlockState h0 = at.apply(hooks.get(0)), h1 = at.apply(hooks.get(1));
                        Direction f0 = h0.getValue(TripWireHookBlock.FACING);
                        check(h0.getValue(TripWireHookBlock.ATTACHED) && h1.getValue(TripWireHookBlock.ATTACHED), what + "'s hooks are not attached");
                        check(h1.getValue(TripWireHookBlock.FACING) == f0.getOpposite(), what + "'s hooks face " + f0 + " and " + h1.getValue(TripWireHookBlock.FACING));
                        BlockPos from = h0.getValue(TripWireHookBlock.FACING) == f0 ? hooks.get(0) : hooks.get(1);
                        BlockPos q = from.relative(f0);
                        int strings = 0;
                        while (at.apply(q).getBlock() instanceof TripWireBlock) {
                            check(at.apply(q).getValue(TripWireBlock.ATTACHED), what + "'s string at " + q + " is not attached");
                            // joined both ways along its line, to the next string or the hook (as vanilla's shape)
                            check(at.apply(q).getValue(net.minecraft.world.level.block.PipeBlock.PROPERTY_BY_DIRECTION.get(f0)) && at.apply(q).getValue(net.minecraft.world.level.block.PipeBlock.PROPERTY_BY_DIRECTION.get(f0.getOpposite())),
                                    what + "'s string at " + q + " is not joined along its line");
                            strings++;
                            q = q.relative(f0);
                        }
                        check(strings > 0 && q.equals(hooks.get(1)), what + "'s string does not run from hook to hook (" + strings + " long)");
                        for (BlockPos hook : hooks) {
                            BlockPos back = hook.relative(at.apply(hook).getValue(TripWireHookBlock.FACING).getOpposite());
                            check(solid.test(back), what + ": its hook at " + hook + " hangs on " + at.apply(back));
                            check(at.apply(back.above()).getBlock() instanceof RedStoneWireBlock, what + ": no redstone on the block its hook at " + hook + " hangs on");
                        }
                        int here = 0;
                        for (Map.Entry<BlockPos, BlockState> e : over.entrySet()) {
                            BlockState s = e.getValue();
                            if (s.getBlock() instanceof RedStoneWireBlock) check(s.getValue(RedStoneWireBlock.POWER) == 0, what + ": its redstone at " + e.getKey() + " is written powered");
                            if (!(s.getBlock() instanceof DispenserBlock)) continue;
                            here++;
                            check(!s.getValue(DispenserBlock.TRIGGERED), what + ": its dispenser at " + e.getKey() + " is written triggered");
                            BlockPos back = e.getKey().relative(s.getValue(DispenserBlock.FACING).getOpposite());
                            check(solid.test(back), what + ": the block behind its dispenser at " + e.getKey() + " is " + at.apply(back));
                            check(at.apply(back.above()).getBlock() instanceof RedStoneWireBlock, what + ": no redstone on the block behind its dispenser at " + e.getKey());
                        }
                        check(here >= 4, what + " has " + here + " dispensers");
                        dispensers += here;
                    } else if (v.kind().endsWith("pit")) {
                        pits++;
                        check(v.pits().size() == 1, what + " records " + v.pits().size() + " pits");
                        DungeonFile.Pit pit = v.pits().get(0);
                        check(pit.lid().length == 9, what + "'s lid has " + pit.lid().length + " trapdoors");
                        for (int c : pit.lid()) {
                            BlockState s = at.apply(DungeonFile.at(corner, c));
                            check(s.getBlock() instanceof TrapDoorBlock && !s.getValue(TrapDoorBlock.OPEN), what + "'s lid at " + cell(c) + " is " + s);
                        }
                        BlockPos plate = DungeonFile.at(corner, pit.plate());
                        check(at.apply(plate).getBlock() instanceof BasePressurePlateBlock, what + "'s plate at " + cell(pit.plate()) + " is " + at.apply(plate));
                        check(solid.test(plate.below()), what + "'s plate stands on " + at.apply(plate.below()));
                    } else {
                        check(v.pits().isEmpty(), what + " records a pit");
                    }
                }
            }
        }
        // 44 spots, each with its three arrow kinds and its pits (shallow and deep at their depths, spike, lava)
        check(arrows == CarversDeepTrapSpotGameTests.SPOTS * 3, arrows + " arrow traps checked, not " + CarversDeepTrapSpotGameTests.SPOTS * 3);
        check(pits >= CarversDeepTrapSpotGameTests.SPOTS * 4, pits + " pits checked, fewer than " + CarversDeepTrapSpotGameTests.SPOTS * 4);
        BspDungeonsBossesLoot.LOGGER.info("DBL-3b2: {} arrow traps ({} dispensers) and {} pits checked in the nine forms", arrows, dispensers, pits);
        h.succeed();
    }

    // ---- the copy index ------------------------------------------------------------------------------------------------

    @GameTest(template = EMPTY, batch = "dbl_trap_wiring")
    public void a_copys_pits_are_registered_saved_read_back_and_forgotten_with_it(GameTestHelper h) {
        CopyIndex index = new CopyIndex();
        BoundingBox box = new BoundingBox(0, 0, 0, 40, 40, 40);
        PitLid a = new PitLid(new BlockPos(5, 10, 5), lid(new BlockPos(5, 9, 7))), b = new PitLid(new BlockPos(20, 10, 5), lid(new BlockPos(20, 9, 7)));
        DungeonCopy copy = index.register("k1", box, false, List.of(), null, List.of(), CopyParts.NONE, List.of(), List.of(a, b));
        check(index.pits(copy.id()).equals(List.of(a, b)), "the copy's pits: " + index.pits(copy.id()));
        check(a.equals(index.pitAt(a.plate())) && b.equals(index.pitAt(b.plate())), "the pits are found by their plates");
        check(index.pitAt(a.plate().above()) == null && index.pitAt(a.lid().get(0)) == null, "a block that is no pit's plate finds a pit");
        // refused: a pit outside the bounds, two pits on one plate
        refused(() -> index.register("k2", new BoundingBox(100, 0, 0, 140, 40, 40), false, List.of(), null, List.of(), CopyParts.NONE, List.of(),
                List.of(new PitLid(new BlockPos(5, 10, 5), lid(new BlockPos(5, 9, 7))))), "a pit outside the copy's bounds");
        refused(() -> index.register("k3", new BoundingBox(100, 0, 0, 140, 40, 40), false, List.of(), null, List.of(), CopyParts.NONE, List.of(),
                List.of(new PitLid(new BlockPos(105, 10, 5), lid(new BlockPos(105, 9, 7))), new PitLid(new BlockPos(105, 10, 5), lid(new BlockPos(108, 9, 7))))), "two pits on one plate");
        check(index.byKey("k2") == null && index.byKey("k3") == null, "a refused copy was registered");
        // saved and read back; a saved pit outside the bounds is left out
        CompoundTag tag = index.save(new CompoundTag());
        CompoundTag keyed = tag.getList("keys", 10).getCompound(0);
        ListTag saved = keyed.getList("pits", 10);
        check(saved.size() == 2, saved.size() + " pits saved");
        CompoundTag stray = saved.getCompound(0).copy();
        stray.putLong("plate", new BlockPos(500, 10, 5).asLong());
        saved.add(stray);
        CopyIndex loaded = CopyIndex.load(tag);
        DungeonCopy back = loaded.byKey("k1");
        check(back != null && loaded.pits(back.id()).equals(List.of(a, b)), "read back: " + (back == null ? "no copy" : loaded.pits(back.id())));
        check(a.equals(loaded.pitAt(a.plate())) && loaded.pitAt(new BlockPos(500, 10, 5)) == null, "read back, found by plate, the stray left out");
        // a copy saved before pits: none
        keyed.remove("pits");
        CopyIndex old = CopyIndex.load(tag);
        check(old.byKey("k1") != null && old.pits(old.byKey("k1").id()).isEmpty() && old.pitAt(a.plate()) == null, "a copy saved before pits has some");
        // forgotten with the copy, and with every copy
        check(loaded.remove(back.id()) && loaded.pitAt(a.plate()) == null && loaded.pits(back.id()).isEmpty(), "a removed copy's pits are still known");
        index.clearAll();
        check(index.pitAt(b.plate()) == null, "pits outlive clearAll");
        h.succeed();
    }

    private static List<BlockPos> lid(BlockPos first) {
        List<BlockPos> out = new ArrayList<>();
        for (int dx = -1; dx <= 1; dx++) for (int dz = 0; dz <= 2; dz++) out.add(first.offset(dx, 0, dz));
        return out;
    }

    private static void refused(Runnable r, String what) {
        try {
            r.run();
        } catch (IllegalArgumentException expected) {
            return;
        }
        throw new net.minecraft.gametest.framework.GameTestAssertException(what + " was registered");
    }

    // ---- placed copies -------------------------------------------------------------------------------------------------

    /** A pig standing still in {@code cell} (feet at its floor), which presses a plate and trips a string as a player does. */
    static Pig standing(ServerLevel level, BlockPos cell) {
        Pig pig = EntityType.PIG.create(level);
        check(pig != null, "no pig");
        pig.moveTo(cell.getX() + 0.5, cell.getY(), cell.getZ() + 0.5, 0, 0);
        pig.setInvulnerable(true);
        pig.setSilent(true);
        pig.setPersistenceRequired();
        pig.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
        level.addFreshEntity(pig);
        return pig;
    }

    /** A pig standing in {@code cell} of the copy {@code p}, taken away with the copy's own cleanup when a step fails. */
    private static Pig pig(Placed p, BlockPos cell) {
        Pig pig = standing(p.level, cell);
        p.spawned.add(pig);
        return pig;
    }

    /** Fails (to be waited on) until every chunk the copy stands in has loaded its creatures, a few ticks after its blocks. */
    private static void creaturesLoaded(Placed p) {
        for (ChunkPos cp : p.chunks) check(p.level.areEntitiesLoaded(cp.toLong()), "the copy's chunk " + cp + " has not loaded its creatures yet");
    }

    /**
     * Takes away every creature and arrow in and around the copy's box but players, before the copy is written. A kept test
     * world may hold an earlier run's pig (invulnerable and never despawning, left where a failed step stopped) and its
     * arrows; such a pig in a string or on a plate springs the trap as the copy is written, or holds the string down so the
     * test's own pig never springs it. They load with the chunks' creatures, after the box is cleared, so this waits for
     * those ({@link #creaturesLoaded}).
     */
    private static void clearLeftovers(Placed p) {
        for (Entity e : p.level.getEntities((Entity) null, AABB.of(p.box).inflate(4), e -> !(e instanceof Player))) e.discard();
    }

    private static boolean open(ServerLevel level, BlockPos p) {
        BlockState s = level.getBlockState(p);
        return s.getBlock() instanceof TrapDoorBlock && s.getValue(TrapDoorBlock.OPEN);
    }

    private static void run(Placed p, Runnable r) {
        check(p != null, "the copy was not placed");
        try {
            r.run();
        } catch (RuntimeException e) {
            p.finish();
            throw e;
        }
    }

    private static Placed placed(Placed[] c) {
        check(c[0] != null, "the copy was not placed");
        return c[0];
    }

    @GameTest(template = EMPTY, timeoutTicks = 900, batch = "dbl_trap_wiring_far")
    public void a_placed_copys_pit_opens_whole_while_its_plate_is_pressed_and_shuts_after(GameTestHelper h) {
        DungeonFile f = file("1s");
        Placed[] c = new Placed[1];
        PitLid[] pit = new PitLid[1];
        List<Pig> pigs = new ArrayList<>();
        // a step after a failed one fails cleanly (a null here would stop the test server)
        java.util.function.Supplier<PitLid> known = () -> {
            check(pit[0] != null, "spot 0's pit is not known");
            return pit[0];
        };
        BlockPos ownPlate = h.absolutePos(new BlockPos(1, 2, 1)), ownDoor = h.absolutePos(new BlockPos(4, 1, 1));
        GameTestSequence seq = h.startSequence();
        seq.thenExecute(() -> {
                    c[0] = new Placed(h, "1s", r -> kindOf(f, 0, r).endsWith("pit"), 60, 2);
                })
                .thenWaitUntil(() -> creaturesLoaded(placed(c)))
                .thenExecute(() -> {
                    clearLeftovers(placed(c));
                    c[0].placeAll();
                    // a plate and a trapdoor of no pit, in the test's own space: the trapdoor three from the plate's block, as a lid lies
                    h.setBlock(new BlockPos(1, 1, 1), Blocks.STONE);
                    h.setBlock(new BlockPos(1, 2, 1), Blocks.STONE_PRESSURE_PLATE);
                    h.setBlock(new BlockPos(4, 1, 1), Blocks.SPRUCE_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.HALF, net.minecraft.world.level.block.state.properties.Half.TOP));
                })
                .thenWaitUntil(() -> placed(c).registered())
                .thenExecute(() -> run(c[0], () -> {
                    Placed p = placed(c);
                    DungeonCopy copy = p.registered();
                    CopyIndex index = CopyIndex.get(p.level);
                    CopyRecord rec = p.record();
                    check(index.pits(copy.id()).equals(rec.pits()), "the copy knows " + index.pits(copy.id()) + ", its record " + rec.pits());
                    int rolled = 0;
                    for (int i = 0; i < f.traps.size(); i++) if (kindOf(f, i, p.piece.rolls()).endsWith("pit")) rolled++;
                    check(rec.pits().size() == rolled, rec.pits().size() + " pits recorded, " + rolled + " rolled");
                    DungeonFile.Pit fp = f.traps.get(0).variants().get(p.piece.rolls().traps()[0]).pits().get(0);
                    pit[0] = index.pitAt(DungeonFile.at(p.piece.corner(), fp.plate()));
                    check(pit[0] != null && known.get().lid().size() == 9, "spot 0's pit is not known by its plate");
                    for (BlockPos l : known.get().lid()) check(p.level.getBlockState(l).getBlock() instanceof TrapDoorBlock && !open(p.level, l), "the lid at " + l + " is " + p.level.getBlockState(l));
                    check(p.level.getBlockState(known.get().plate()).getBlock() instanceof BasePressurePlateBlock, "the plate is " + p.level.getBlockState(known.get().plate()));
                    // a player's block in a lid cell: left as it is
                    p.level.setBlock(known.get().lid().get(0), Blocks.COBBLESTONE.defaultBlockState(), Block.UPDATE_ALL);
                    pigs.add(pig(p, known.get().plate()));
                    pigs.add(pig(p, ownPlate));
                }))
                .thenWaitUntil(() -> {
                    Placed p = placed(c);
                    check(p.level.getBlockState(known.get().plate()).getValue(BlockStateProperties.POWERED), "the pit's plate is not pressed yet");
                    for (BlockPos l : known.get().lid().subList(1, 9)) check(open(p.level, l), "the lid at " + l + " is not open yet");
                })
                .thenExecute(() -> run(c[0], () -> {
                    Placed p = placed(c);
                    check(open(p.level, known.get().lid().get(4)), "the lid's middle is shut");
                    check(p.level.getBlockState(known.get().lid().get(0)).is(Blocks.COBBLESTONE), "the player's block in the lid became " + p.level.getBlockState(known.get().lid().get(0)));
                    check(p.level.getBlockState(ownPlate).getValue(BlockStateProperties.POWERED), "the test's own plate is not pressed");
                    check(!open(p.level, ownDoor), "a trapdoor of no pit opened");
                    pigs.get(0).discard();
                }))
                // a stone plate lets go at its next look, at most 20 ticks on
                .thenWaitUntil(() -> {
                    Placed p = placed(c);
                    for (BlockPos l : known.get().lid().subList(1, 9)) check(!open(p.level, l), "the lid at " + l + " is still open");
                    check(!p.level.getBlockState(known.get().plate()).getValue(BlockStateProperties.POWERED), "the plate still pressed");
                })
                .thenExecute(() -> run(c[0], () -> pigs.add(pig(placed(c), known.get().plate()))))
                .thenWaitUntil(() -> check(open(placed(c).level, known.get().lid().get(4)), "the lid did not open again"))
                .thenExecute(() -> run(c[0], () -> {
                    Placed p = placed(c);
                    // the plate taken away while pressed: the lid shuts at once
                    p.level.setBlock(known.get().plate(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                    for (BlockPos l : known.get().lid().subList(1, 9)) check(!open(p.level, l), "the lid at " + l + " stayed open with its plate gone");
                    check(!PitLids.plateChanged(p.level, known.get().plate(), p.level.getBlockState(known.get().plate())), "a shut lid moved");
                    for (Pig pig : pigs) pig.discard();
                    p.finish();
                }))
                .thenSucceed();
    }

    // 4800 ticks (DBL-8c3a, as DBL-T1's shade test): its far chunk's creatures load off the server thread, and a server that
    // has fallen behind (after a batch that places many large copies) races through a short limit in a second
    @GameTest(template = EMPTY, timeoutTicks = 4800, batch = "dbl_trap_wiring_far")
    public void a_placed_copys_arrow_traps_fire_every_dispenser_when_their_string_is_walked_into(GameTestHelper h) {
        DungeonFile f = file("1l");
        Placed[] c = new Placed[1];
        // the large Open Pit's spots 3 (the level-3 corridor moved off the cutting chamber, D480) and 4, both arrow traps
        int[] spots = {3, 4};
        Map<Integer, List<BlockPos>> disp = new HashMap<>();
        Map<Integer, BlockPos> string = new HashMap<>();
        List<Pig> pigs = new ArrayList<>();
        // a step after a failed one fails cleanly (a null here would stop the test server)
        java.util.function.IntFunction<List<BlockPos>> ds = s -> {
            check(disp.containsKey(s), "spot " + s + "'s dispensers were not found");
            return disp.get(s);
        };
        java.util.function.IntFunction<BlockPos> sa = s -> {
            check(string.containsKey(s), "spot " + s + "'s string was not found");
            return string.get(s);
        };
        GameTestSequence seq = h.startSequence();
        seq.thenExecute(() -> {
                    c[0] = new Placed(h, "1l", r -> ARROWS.contains(kindOf(f, 3, r)) && ARROWS.contains(kindOf(f, 4, r)), 61, 2);
                })
                .thenWaitUntil(() -> creaturesLoaded(placed(c)))
                .thenExecute(() -> {
                    clearLeftovers(placed(c));
                    c[0].placeAll();
                })
                .thenWaitUntil(() -> placed(c).registered())
                .thenExecute(() -> run(c[0], () -> {
                    Placed p = placed(c);
                    for (int s : spots) {
                        DungeonFile.TrapVariant v = f.traps.get(s).variants().get(p.piece.rolls().traps()[s]);
                        List<BlockPos> d = new ArrayList<>(), w = new ArrayList<>();
                        for (int i = 0; i < v.cells().pos().length; i++) {
                            BlockPos at = DungeonFile.at(p.piece.corner(), v.cells().pos()[i]);
                            BlockState st = p.level.getBlockState(at);
                            if (st.getBlock() instanceof DispenserBlock) d.add(at);
                            if (st.getBlock() instanceof TripWireBlock) w.add(at);
                        }
                        check(d.size() >= 4 && w.size() == 3, "spot " + s + " (" + v.kind() + ") has " + d.size() + " dispensers and " + w.size() + " strings");
                        for (BlockPos q : d) check(arrows(p.level, q) == 16, "spot " + s + "'s dispenser at " + q + " holds " + arrows(p.level, q) + " arrows");
                        disp.put(s, d);
                        string.put(s, w.get(1));
                    }
                }))
                // nothing fires by itself
                .thenIdle(30)
                .thenExecute(() -> run(c[0], () -> {
                    Placed p = placed(c);
                    for (int s : spots) for (BlockPos q : ds.apply(s)) check(arrows(p.level, q) == 16, "spot " + s + "'s dispenser at " + q + " fired by itself");
                    pigs.add(pig(p, sa.apply(3)));
                }))
                .thenWaitUntil(() -> {
                    for (BlockPos q : ds.apply(3)) check(arrows(placed(c).level, q) == 15, "spot 3's dispenser at " + q + " holds " + arrows(placed(c).level, q));
                })
                .thenExecute(() -> run(c[0], () -> {
                    Placed p = placed(c);
                    check(p.level.getBlockState(sa.apply(3)).getValue(TripWireBlock.POWERED), "spot 3's string is not tripped");
                    for (BlockPos q : ds.apply(4)) check(arrows(p.level, q) == 16, "spot 4's dispenser at " + q + " fired with spot 3's string");
                    int shot = p.level.getEntitiesOfClass(AbstractArrow.class, AABB.of(p.box)).size();
                    check(shot >= ds.apply(3).size(), shot + " arrows in flight or landed, fewer than spot 3's " + ds.apply(3).size() + " dispensers");
                    pigs.add(pig(p, sa.apply(4)));
                }))
                .thenWaitUntil(() -> {
                    for (BlockPos q : ds.apply(4)) check(arrows(placed(c).level, q) == 15, "spot 4's dispenser at " + q + " holds " + arrows(placed(c).level, q));
                })
                .thenExecute(() -> run(c[0], () -> {
                    Placed p = placed(c);
                    // one shot each: the string stays tripped while the pig stands in it
                    for (BlockPos q : ds.apply(3)) check(arrows(p.level, q) == 15, "spot 3's dispenser at " + q + " fired again");
                    for (Pig pig : pigs) pig.discard();
                    for (AbstractArrow a : p.level.getEntitiesOfClass(AbstractArrow.class, AABB.of(p.box).inflate(4))) a.discard();
                    p.finish();
                }))
                .thenSucceed();
    }

    private static int arrows(ServerLevel level, BlockPos p) {
        if (!(level.getBlockEntity(p) instanceof DispenserBlockEntity d)) return -1;
        int n = 0;
        for (int i = 0; i < d.getContainerSize(); i++) n += d.getItem(i).getCount();
        return n;
    }
}
