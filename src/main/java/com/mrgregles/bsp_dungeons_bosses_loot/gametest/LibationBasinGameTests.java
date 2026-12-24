package com.mrgregles.bsp_dungeons_bosses_loot.gametest;

import com.mojang.authlib.GameProfile;
import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.block.DungeonBlocks;
import com.mrgregles.bsp_dungeons_bosses_loot.block.LibationBasinBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.block.LibationBasinBlockEntity;
import com.mrgregles.bsp_dungeons_bosses_loot.block.MarkedTileBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.block.PuzzleLeverBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.block.PuzzleLeverBlock.Notch;
import com.mrgregles.bsp_dungeons_bosses_loot.block.PuzzleLeverBlock.Ways;
import com.mrgregles.bsp_dungeons_bosses_loot.block.TurningPlinthBlockEntity;
import com.mrgregles.bsp_dungeons_bosses_loot.compat.Create;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopySeal;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopySeals;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.LibationBasins;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.LibationBasins.Roll;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.PuzzleRules;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.TrapBlocks;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.TrapNearby;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.AbstractCauldronBlock;
import net.minecraft.world.level.block.BucketPickup;
import net.minecraft.world.level.block.LiquidBlockContainer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.entity.living.LivingDestroyBlockEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.lang.reflect.Method;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.CopySealGameTests.check;

/**
 * The Libation Basin and the libation basins (DBL-2d7d; D271, D281 to D286): a hand chooses a basin (never an empty one;
 * one choice per player and per basin, ended at 10 s, 8 blocks, death, logging out, another world or creative) and pours
 * it into another, moving min(its water, the other's room) measures in 0.9 s (a full one refuses), once per pour; the
 * water in the room never changes; buckets and bottles take nothing and fill nothing and it is no cauldron; the spill
 * lever (a pull) sets the basins back to the start; the named basin holding the measure after a pour solves the puzzle
 * once, and a start holding it before any pour is set back instead; the roll always has a way of four to nine pours; the
 * return sets new sizes and a new measure only with the whole room loaded, and a basin loaded later brings the room to
 * the start; arena basins stand still; it drops nothing, no survival player, blast, creature, piston, contraption, drill
 * or water breaks or moves it, only a creative player sets one down, and it has no recipe.
 */
@GameTestHolder(BspDungeonsBossesLoot.MODID)
@PrefixGameTestTemplate(false)
public class LibationBasinGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;
    private static final String BASIN = "message.bsp_dungeons_bosses_loot.basin.";
    /** A pour's time and a margin of two ticks. */
    private static final int REST = 18 + 2;

    /**
     * The libation basins in the test box: three basins in a row (temple stone, blackstone, end stone), a spill lever (a
     * floor pull) in front of them, a three-way lever beside it (lit, never thrown by this rule), and the wall: a tile over
     * each basin naming it, then a tally of twelve; registered in that order.
     */
    static final class Basins {
        final TurningPlinthGameTests.Room r;
        final GameTestHelper h;
        final BlockPos[] basins = {new BlockPos(6, 2, 7), new BlockPos(9, 2, 7), new BlockPos(12, 2, 7)};
        final BlockPos spill = new BlockPos(9, 2, 10), sluice = new BlockPos(15, 2, 10);
        final BlockPos[] names = {new BlockPos(6, 4, 5), new BlockPos(9, 4, 5), new BlockPos(12, 4, 5)};
        final BlockPos[] tally = new BlockPos[12];
        final List<ServerPlayer> players = new ArrayList<>();

        Basins(GameTestHelper h, boolean arena, BoundingBox box, BlockPos... absolute) {
            this.h = h;
            for (int k = 0; k < tally.length; k++) tally[k] = new BlockPos(4 + k, 6, 5);
            List<BlockPos> spots = new ArrayList<>(List.of(basins));
            spots.add(spill);
            spots.add(sluice);
            spots.addAll(List.of(names));
            spots.addAll(List.of(tally));
            r = new TurningPlinthGameTests.Room(h, LibationBasins.ID, arena, box, spots, absolute);
            LibationBasinBlock[] stones = {DungeonBlocks.LIBATION_BASIN.get(), DungeonBlocks.BLACKSTONE_LIBATION_BASIN.get(), DungeonBlocks.END_STONE_LIBATION_BASIN.get()};
            for (int i = 0; i < 3; i++) h.setBlock(basins[i], stones[i].defaultBlockState());
            h.setBlock(spill, PuzzleLeverGameTests.lever(DungeonBlocks.PUZZLE_LEVER.get(), AttachFace.FLOOR, Direction.NORTH, Ways.PULL, Notch.LEFT));
            h.setBlock(sluice, PuzzleLeverGameTests.lever(DungeonBlocks.PUZZLE_LEVER.get(), AttachFace.FLOOR, Direction.NORTH, Ways.THREE, Notch.LEFT));
            for (BlockPos t : names) r.tile(t, Direction.SOUTH);
            for (BlockPos t : tally) r.tile(t, Direction.SOUTH);
        }

        Basins(GameTestHelper h, boolean arena) {
            this(h, arena, CopySealGameTests.wholeBox(h));
        }

        /** A player listening to the action bar, standing in front of the basins (within 8 blocks of each). */
        BossAltarGameTests.Listening player(GameType mode) {
            BossAltarGameTests.Listening p = new BossAltarGameTests.Listening(h, mode);
            stand(p, 9.5, 9.5);
            players.add(p);
            return p;
        }

        void stand(Player p, double x, double z) {
            BlockPos o = r.abs(BlockPos.ZERO);
            p.moveTo(o.getX() + x, o.getY() + 2, o.getZ() + z, 0, 0);
        }

        Roll roll() {
            return LibationBasins.roll(r.seed());
        }

        int level(int i) {
            return LibationBasinBlock.level(r.level, r.abs(basins[i]));
        }

        int size(int i) {
            return LibationBasinBlock.size(r.level, r.abs(basins[i]));
        }

        int[] levels() {
            return new int[]{level(0), level(1), level(2)};
        }

        int[] sizes() {
            return new int[]{size(0), size(1), size(2)};
        }

        boolean chosen(int i) {
            return h.getBlockState(basins[i]).getValue(LibationBasinBlock.CHOSEN);
        }

        boolean pouring(int i) {
            return LibationBasinBlock.isPouring(r.level, r.abs(basins[i]));
        }

        LibationBasinBlockEntity be(int i) {
            return (LibationBasinBlockEntity) r.level.getBlockEntity(r.abs(basins[i]));
        }

        LibationBasinBlock.Light light(int i) {
            return h.getBlockState(basins[i]).getValue(LibationBasinBlock.LIGHT);
        }

        MarkedTileBlock.Light tile(BlockPos rel) {
            return h.getBlockState(rel).getValue(MarkedTileBlock.LIGHT);
        }

        Notch notch(BlockPos rel) {
            return h.getBlockState(rel).getValue(PuzzleLeverBlock.NOTCH);
        }

        boolean sealed() {
            return r.index.isSealed(r.copy.id());
        }

        /** A hand from {@code p} on the block at {@code rel}, on its top face, as the game takes a right-click (the item's use after the block's). */
        InteractionResult hand(ServerPlayer p, BlockPos rel) {
            BlockPos a = r.abs(rel);
            BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(a).add(0, 0.5, 0), Direction.UP, a, false);
            return p.gameMode.useItemOn(p, r.level, p.getMainHandItem(), InteractionHand.MAIN_HAND, hit);
        }

        InteractionResult hand(ServerPlayer p, int basin) {
            return hand(p, basins[basin]);
        }

        /** The basins at the start of the seal's roll: its sizes, the first full, none chosen, each set for the roll. */
        void atStart(String when) {
            Roll roll = roll();
            check(Arrays.equals(sizes(), roll.sizes()), when + ": the sizes are " + Arrays.toString(sizes()) + ", not " + Arrays.toString(roll.sizes()));
            check(Arrays.equals(levels(), roll.start()), when + ": the water stands " + Arrays.toString(levels()) + ", not the start " + Arrays.toString(roll.start()));
            for (int i = 0; i < 3; i++) {
                check(!chosen(i), when + ": basin " + i + " is still chosen");
                check(be(i).roll() == TurningPlinthBlockEntity.rollOf(r.seed()), when + ": basin " + i + " does not know it was set for this roll");
            }
        }

        /** The water in the room is the first basin's size: a pour never makes or loses any. */
        void intact(String when) {
            int sum = level(0) + level(1) + level(2);
            check(sum == size(0), when + ": the basins hold " + sum + " measures, not " + size(0) + " " + Arrays.toString(levels()));
        }

        /** The basins at {@code levels}, the gems and levers teal (gold once solved), the wall naming the basin and its measure. */
        void shows(int[] want, boolean solved, String when) {
            Roll roll = roll();
            check(Arrays.equals(levels(), want), when + ": the water stands " + Arrays.toString(levels()) + ", not " + Arrays.toString(want));
            LibationBasinBlock.Light gems = solved ? LibationBasinBlock.Light.SOLVED : LibationBasinBlock.Light.LIT;
            for (int i = 0; i < 3; i++) check(light(i) == gems, when + ": basin " + i + "'s gems are " + light(i) + ", not " + gems);
            PuzzleLeverBlock.Light lever = solved ? PuzzleLeverBlock.Light.SOLVED : PuzzleLeverBlock.Light.LIT;
            check(h.getBlockState(spill).getValue(PuzzleLeverBlock.LIGHT) == lever && h.getBlockState(sluice).getValue(PuzzleLeverBlock.LIGHT) == lever, when + ": the levers are not " + lever);
            MarkedTileBlock.Light on = solved ? MarkedTileBlock.Light.SOLVED : MarkedTileBlock.Light.HALF;
            for (int k = 0; k < 3; k++) {
                MarkedTileBlock.Light w = k == roll.basin() ? on : MarkedTileBlock.Light.DIM;
                check(tile(names[k]) == w, when + ": the name tile over basin " + k + " is " + tile(names[k]) + ", not " + w);
            }
            for (int k = 0; k < tally.length; k++) {
                MarkedTileBlock.Light w = k < roll.measure() ? on : MarkedTileBlock.Light.DIM;
                check(tile(tally[k]) == w, when + ": tally tile " + k + " is " + tile(tally[k]) + ", not " + w + " (measure " + roll.measure() + ")");
            }
        }

        /** Sets the basins (as a rule would, for the seal's roll) at the roll's sizes holding {@code water}. */
        void setWater(int... water) {
            Roll roll = roll();
            for (int i = 0; i < 3; i++) check(LibationBasinBlock.setStart(r.level, r.abs(basins[i]), roll.sizes()[i], water[i], r.seed()), "basin " + i + " took no start");
        }

        /** Levels for every basin that hold no measure the wall names: one each, two in the named basin if its measure is one. */
        int[] someWater() {
            Roll roll = roll();
            int[] w = {1, 1, 1};
            if (roll.measure() == 1) w[roll.basin()] = 2;
            return w;
        }

        void dark(String when) {
            for (int i = 0; i < 3; i++) check(light(i) == LibationBasinBlock.Light.DIM, when + ": basin " + i + " is lit");
            for (BlockPos t : names) check(tile(t) == MarkedTileBlock.Light.DIM, when + ": a name tile is lit");
            for (BlockPos t : tally) check(tile(t) == MarkedTileBlock.Light.DIM, when + ": a tally tile is lit");
        }

        void finish() {
            for (ServerPlayer p : players) TrapNearby.removePlayerForTests(p);
            r.finish();
        }
    }

    /** The shortest pours (basin i into basin j) that bring basin {@code basin} of {@code sizes} to {@code measure} from the start. */
    static List<int[]> plan(int[] sizes, int basin, int measure) {
        int[] start = {sizes[0], 0, 0};
        Map<Integer, int[]> prev = new HashMap<>();
        ArrayDeque<int[]> queue = new ArrayDeque<>();
        prev.put(key(start), null);
        queue.add(start);
        int found = -1;
        while (!queue.isEmpty()) {
            int[] s = queue.poll();
            if (s[basin] == measure) {
                found = key(s);
                break;
            }
            for (int i = 0; i < 3; i++) {
                for (int j = 0; j < 3; j++) {
                    if (i == j || s[i] == 0 || s[j] == sizes[j]) continue;
                    int[] n = LibationBasins.pour(s, sizes, i, j);
                    if (!prev.containsKey(key(n))) {
                        prev.put(key(n), new int[]{key(s), i, j});
                        queue.add(n);
                    }
                }
            }
        }
        List<int[]> out = new ArrayList<>();
        for (int k = found; k >= 0 && prev.get(k) != null; k = prev.get(k)[0]) out.add(0, new int[]{prev.get(k)[1], prev.get(k)[2]});
        return out;
    }

    private static int key(int[] s) {
        return s[0] * 256 + s[1] * 16 + s[2];
    }

    /**
     * Pours by hand from {@code from} along {@code pours} (choose basin i, then a hand on basin j), each at rest after the
     * last: at rest the water stands as simulated and the copy is sealed; a pour moves min(the giver's water, the taker's
     * room), both pour for 0.9 s, the choice ends and the copy stays sealed while it pours. Ends at rest after the last.
     */
    static GameTestSequence drive(GameTestSequence seq, Basins b, ServerPlayer p, int[] from, List<int[]> pours) {
        int[] sim = from.clone();
        for (int[] ij : pours) {
            seq = seq.thenExecuteAfter(REST, () -> {
                check(Arrays.equals(b.levels(), sim), "the water stands " + Arrays.toString(b.levels()) + ", not " + Arrays.toString(sim));
                check(b.sealed(), "the puzzle was solved at " + Arrays.toString(sim) + " before the measure");
                b.shows(sim, false, "at rest at " + Arrays.toString(sim));
                b.intact("at rest at " + Arrays.toString(sim));
                b.hand(p, ij[0]);
                check(b.chosen(ij[0]), "basin " + ij[0] + " was not chosen at " + Arrays.toString(sim));
                b.hand(p, ij[1]);
                int[] n = LibationBasins.pour(sim, b.sizes(), ij[0], ij[1]);
                System.arraycopy(n, 0, sim, 0, 3);
                check(Arrays.equals(b.levels(), sim) && b.pouring(ij[0]) && b.pouring(ij[1]) && !b.chosen(ij[0]), "pouring " + ij[0] + " into " + ij[1]
                        + " left " + Arrays.toString(b.levels()) + ", not " + Arrays.toString(sim));
                check(b.sealed(), "the puzzle was solved while the water poured");
            });
        }
        return seq;
    }

    // ---- choose and pour ---------------------------------------------------------------------------------------------

    @GameTest(template = EMPTY, timeoutTicks = 200)
    public void a_hand_chooses_a_basin_and_pours_it_into_another_moving_the_least_of_its_water_and_the_others_room_once_per_pour(GameTestHelper h) {
        Basins b = new Basins(h, false, TrapBaseGameTests.absoluteBox(h, BlockPos.ZERO, new BlockPos(17, 9, 23)));
        BlockPos loose = new BlockPos(15, 2, 16), outside = new BlockPos(20, 2, 16);
        h.setBlock(loose, DungeonBlocks.LIBATION_BASIN.get().defaultBlockState().setValue(LibationBasinBlock.SIZE, 8).setValue(LibationBasinBlock.LEVEL, 8));
        h.setBlock(outside, DungeonBlocks.LIBATION_BASIN.get().defaultBlockState().setValue(LibationBasinBlock.SIZE, 8).setValue(LibationBasinBlock.LEVEL, 8));
        // D282's numbers as literals: a pour 0.9 s, a choice 10 s or 8 blocks, lights 4 and 7, sizes 3 to 12
        check(LibationBasinBlock.POUR_TICKS == 18 && LibationBasinBlock.CHOOSE_FOR_TICKS == 200 && LibationBasinBlock.REACH == 8.0, "a pour takes "
                + LibationBasinBlock.POUR_TICKS + " ticks, a choice " + LibationBasinBlock.CHOOSE_FOR_TICKS + " or " + LibationBasinBlock.REACH + " blocks");
        check(LibationBasinBlock.Light.LIT.light == 4 && LibationBasinBlock.Light.SOLVED.light == 7 && LibationBasinBlock.MIN_SIZE == 3 && LibationBasinBlock.MAX_SIZE == 12,
                "the lights or sizes are not D282's");
        BossAltarGameTests.Listening a = b.player(GameType.SURVIVAL), c = b.player(GameType.ADVENTURE);
        ServerPlayer creative = MockPlayers.serverPlayer(h, GameType.CREATIVE), spectator = MockPlayers.serverPlayer(h, GameType.SPECTATOR);
        FakePlayer fake = FakePlayerFactory.get(b.r.level, new GameProfile(UUID.randomUUID(), "dbl_test_basin_hand"));
        fake.setGameMode(GameType.SURVIVAL);
        int[] sim = new int[3];
        h.startSequence()
                .thenExecuteAfter(REST + 1, () -> {
                    // the room loaded: the basins at the roll's start, lit; the wall names the basin and its measure
                    b.atStart("at the start");
                    b.shows(b.roll().start(), false, "at the start");
                    check(b.sealed(), "the copy is not sealed at the start");
                    int[] s = b.sizes();
                    // not counted: creative, a block placer's fake player, a spectator
                    check(b.r.hand(creative, b.basins[0]) == InteractionResult.PASS && b.r.hand(fake, b.basins[0]) == InteractionResult.PASS
                            && b.r.hand(spectator, b.basins[0]) == InteractionResult.PASS && !b.chosen(0), "a creative, fake or spectator hand was taken");
                    // an empty basin cannot be chosen
                    b.hand(a, 1);
                    check(!b.chosen(1) && a.lastKey().equals(BASIN + "empty"), "an empty basin was chosen: " + a.lastKey());
                    check(!LibationBasinBlock.choose(b.r.level, b.r.abs(b.basins[1]), a) && !b.chosen(1), "the block let an empty basin be chosen");
                    // a hand chooses; another player's hand on it hears "other"; its own hand sets it down
                    check(b.hand(a, 0).consumesAction() && b.chosen(0) && LibationBasinBlock.chooser(b.r.level, b.r.abs(b.basins[0])) == a
                            && b.r.abs(b.basins[0]).equals(LibationBasinBlock.chosen(b.r.level, a)), "a hand did not choose basin I");
                    b.hand(c, 0);
                    check(b.chosen(0) && c.lastKey().equals(BASIN + "other") && LibationBasinBlock.chosen(b.r.level, c) == null, "a second player took the chosen basin: " + c.lastKey());
                    b.hand(a, 0);
                    check(!b.chosen(0) && LibationBasinBlock.chosen(b.r.level, a) == null, "a hand on the chosen basin did not set it down");
                    // choose and pour: I into II moves the least of I's water and II's room
                    b.hand(a, 0);
                    b.hand(a, 1);
                    int[] want = LibationBasins.pour(b.roll().start(), s, 0, 1);
                    check(Arrays.equals(b.levels(), want) && want[1] == Math.min(s[0], s[1]), "I into II left " + Arrays.toString(b.levels()) + ", not " + Arrays.toString(want));
                    check(b.pouring(0) && b.pouring(1) && !b.pouring(2) && !b.chosen(0) && LibationBasinBlock.chosen(b.r.level, a) == null, "the pour did not end the choice or is not pouring");
                    b.intact("after the first pour");
                    // a hand on either while they pour does nothing
                    b.hand(c, 1);
                    b.hand(a, 0);
                    check(!b.chosen(0) && !b.chosen(1) && Arrays.equals(b.levels(), want), "a hand on a pouring basin was taken");
                    // decoration: a basin the copy did not register and one outside every copy take the click and do nothing
                    check(b.hand(a, loose).consumesAction() && b.hand(a, outside).consumesAction(), "a hand on a loose basin was passed by");
                    check(!h.getBlockState(loose).getValue(LibationBasinBlock.CHOSEN) && !h.getBlockState(outside).getValue(LibationBasinBlock.CHOSEN)
                            && h.getBlockState(loose).getValue(LibationBasinBlock.LEVEL) == 8, "a loose basin was chosen or changed");
                    check(b.r.index.copiesAt(b.r.abs(outside)).isEmpty(), "the basin outside lies in a copy");
                    System.arraycopy(want, 0, sim, 0, 3);
                })
                .thenExecuteAfter(LibationBasinBlock.POUR_TICKS - 3, () -> {
                    check(b.pouring(1), "the pour ended before 0.9 s");
                    b.hand(c, 1);
                    check(!b.chosen(1), "a hand just before the pour ended was taken");
                })
                .thenExecuteAfter(5, () -> {
                    check(!b.pouring(0) && !b.pouring(1), "the pour still runs after 0.9 s");
                    b.shows(sim, false, "after the first pour");
                    // a full basin refuses a pour: II is full; the chosen basin stays chosen
                    b.hand(c, 0);
                    check(b.chosen(0), "basin I was not chosen");
                    b.hand(c, 1);
                    check(c.lastKey().equals(BASIN + "full") && b.chosen(0) && Arrays.equals(b.levels(), sim), "a pour into a full basin was taken: " + c.lastKey());
                    // I into III: the least of I's water and III's room
                    b.hand(c, 2);
                    int[] want = LibationBasins.pour(sim, b.sizes(), 0, 2);
                    check(Arrays.equals(b.levels(), want) && want[2] == Math.min(sim[0], b.size(2)), "I into III left " + Arrays.toString(b.levels()) + ", not " + Arrays.toString(want));
                    b.intact("after the second pour");
                    System.arraycopy(want, 0, sim, 0, 3);
                    // a player holding a choice: a hand on a basin that pours does nothing, not even a word
                    b.hand(a, 1);
                    check(b.chosen(1), "basin II was not chosen");
                    a.said.clear();
                    b.hand(a, 2);
                    check(a.said.isEmpty() && b.chosen(1) && Arrays.equals(b.levels(), want), "a hand on a pouring basin while holding a choice was taken: " + a.lastKey());
                })
                .thenExecuteAfter(REST, () -> {
                    // one choice per player: a, holding II, chooses nothing else; a hand on another basin pours II into it
                    check(b.chosen(1), "basin II's choice ended early");
                    b.hand(a, 0);
                    int[] want = LibationBasins.pour(sim, b.sizes(), 1, 0);
                    check(Arrays.equals(b.levels(), want) && !b.chosen(0) && !b.chosen(1), "II into I left " + Arrays.toString(b.levels()) + ", not " + Arrays.toString(want));
                    b.intact("after the third pour");
                    // the setters: nothing for what is no basin or a block not loaded, which is never loaded for this
                    BlockPos stone = b.r.abs(new BlockPos(2, 1, 2));
                    check(!LibationBasinBlock.setLight(b.r.level, stone, LibationBasinBlock.Light.LIT) && !LibationBasinBlock.setStart(b.r.level, stone, 5, 5, 1L)
                            && LibationBasinBlock.pour(b.r.level, stone, b.r.abs(b.basins[0])) == 0 && !LibationBasinBlock.choose(b.r.level, stone, a), "a stone took a basin's setting");
                    BlockPos far = b.r.abs(b.basins[0]).offset(-200_000, 0, 0);
                    check(!b.r.level.hasChunk(far.getX() >> 4, far.getZ() >> 4), "the far chunk is loaded before the test");
                    check(!LibationBasinBlock.setStart(b.r.level, far, 5, 5, 1L) && !LibationBasinBlock.setLight(b.r.level, far, LibationBasinBlock.Light.LIT)
                            && LibationBasinBlock.level(b.r.level, far) == -1 && !LibationBasinBlock.isPouring(b.r.level, far), "an unloaded basin was set");
                    check(!b.r.level.hasChunk(far.getX() >> 4, far.getZ() >> 4), "setting an unloaded basin loaded its chunk");
                    b.finish();
                })
                .thenSucceed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 400)
    public void a_choice_ends_after_ten_seconds_eight_blocks_away_or_when_its_player_dies_logs_out_leaves_the_world_or_turns_creative(GameTestHelper h) {
        Basins b = new Basins(h, false);
        BossAltarGameTests.Listening stays = b.player(GameType.SURVIVAL), far = b.player(GameType.SURVIVAL), dies = b.player(GameType.SURVIVAL),
                leaves = b.player(GameType.SURVIVAL), creative = b.player(GameType.SURVIVAL), travels = b.player(GameType.SURVIVAL);
        long[] chosenAt = new long[1];
        h.startSequence()
                .thenExecuteAfter(REST + 1, () -> b.setWater(b.someWater()))
                .thenExecuteAfter(REST, () -> {
                    BossAltarGameTests.Listening[] who = {stays, far, dies};
                    for (int i = 0; i < 3; i++) {
                        b.hand(who[i], i);
                        check(b.chosen(i), "player " + i + " could not choose basin " + i);
                    }
                    chosenAt[0] = b.r.level.getGameTime();
                    // 7.5 blocks from its basin keeps the choice; 8.5 ends it
                    BlockPos b0 = b.basins[0], b1 = b.basins[1];
                    b.stand(stays, b0.getX() + 0.5 + 7.5, b0.getZ() + 0.5);
                    b.stand(far, b1.getX() + 0.5 + 8.5, b1.getZ() + 0.5);
                    dies.setHealth(0);
                })
                .thenExecuteAfter(2, () -> {
                    check(b.chosen(0), "a choice ended with its player 7.5 blocks away");
                    check(!b.chosen(1), "a choice lasted with its player 8.5 blocks away");
                    check(!b.chosen(2), "a choice lasted after its player died");
                    check(LibationBasinBlock.chosen(b.r.level, far) == null, "a player still holds a choice that ended");
                    b.hand(leaves, 1);
                    b.hand(creative, 2);
                    check(b.chosen(1) && b.chosen(2), "the next players could not choose");
                    leaves.remove(Entity.RemovalReason.UNLOADED_WITH_PLAYER);
                    creative.setGameMode(GameType.CREATIVE);
                })
                .thenExecuteAfter(2, () -> {
                    check(!b.chosen(1), "a choice lasted after its player logged out");
                    check(!b.chosen(2), "a choice lasted after its player turned creative");
                    b.hand(travels, 1);
                    check(b.chosen(1), "the traveller could not choose");
                    travels.setServerLevel(b.r.level.getServer().getLevel(Level.NETHER));
                })
                .thenExecuteAfter(2, () -> check(!b.chosen(1), "a choice lasted after its player left for another world"))
                .thenExecuteAfter(LibationBasinBlock.CHOOSE_FOR_TICKS - 9, () ->
                        check(b.r.level.getGameTime() < chosenAt[0] + LibationBasinBlock.CHOOSE_FOR_TICKS && b.chosen(0), "a choice ended before 10 s"))
                .thenExecuteAfter(6, () -> {
                    check(b.r.level.getGameTime() > chosenAt[0] + LibationBasinBlock.CHOOSE_FOR_TICKS && !b.chosen(0), "a choice lasted past 10 s (at "
                            + (b.r.level.getGameTime() - chosenAt[0]) + " ticks)");
                    check(LibationBasinBlock.chosen(b.r.level, stays) == null, "the player still holds a choice that ended at 10 s");
                    b.hand(stays, 0);
                    check(b.chosen(0), "a basin whose choice ended at 10 s could not be chosen again");
                    // one choice per player, whoever asks: the block refuses a second while the first holds
                    check(!b.chosen(1) && b.level(1) > 0 && !b.pouring(1) && !LibationBasinBlock.choose(b.r.level, b.r.abs(b.basins[1]), stays) && !b.chosen(1),
                            "a player holding a choice chose a second basin");
                    check(Arrays.equals(b.levels(), b.someWater()), "the water moved while the choices came and went");
                    b.finish();
                })
                .thenSucceed();
    }

    // ---- never a water source ---------------------------------------------------------------------------------------

    @GameTest(template = EMPTY, timeoutTicks = 200)
    public void buckets_and_bottles_take_nothing_and_fill_nothing_and_it_is_no_cauldron(GameTestHelper h) {
        Basins b = new Basins(h, false);
        BossAltarGameTests.Listening a = b.player(GameType.SURVIVAL);
        BlockPos above = b.basins[0].above();
        h.startSequence()
                .thenExecuteAfter(REST + 1, () -> {
                    int full = b.level(0);
                    // a hand holding a bucket, an empty bucket or a bottle is the block's use: it chooses, the item is untouched
                    for (Item item : List.of(Items.WATER_BUCKET, Items.BUCKET, Items.GLASS_BOTTLE, Items.LAVA_BUCKET, Items.POWDER_SNOW_BUCKET)) {
                        ItemStack stack = new ItemStack(item);
                        a.setItemInHand(InteractionHand.MAIN_HAND, stack);
                        check(b.hand(a, 0).consumesAction(), "a hand with " + item + " was passed by");
                        check(a.getMainHandItem().is(item) && a.getMainHandItem().getCount() == 1 && !a.getInventory().hasAnyMatching(s -> s.is(Items.POTION)),
                                "a hand with " + item + " came away with " + a.getMainHandItem());
                        check(b.level(0) == full && b.chosen(0), "a hand with " + item + " changed the water or chose nothing");
                        b.hand(a, 0);
                        check(!b.chosen(0), "a second hand with " + item + " did not set the basin down");
                        b.hand(a, 1);
                        check(b.level(1) == 0 && !b.chosen(1), "a hand with " + item + " filled the empty basin");
                    }
                    // sneaking, the item's own use runs: an empty bucket and a bottle find no water in it, a water bucket
                    // pours above it (as against any block), never into it
                    a.setShiftKeyDown(true);
                    BlockPos at = b.r.abs(b.basins[0]);
                    a.moveTo(at.getX() + 0.5, at.getY() + 1.5, at.getZ() + 0.5, 0, 90);
                    for (Item item : List.of(Items.BUCKET, Items.GLASS_BOTTLE)) {
                        ItemStack stack = new ItemStack(item);
                        a.setItemInHand(InteractionHand.MAIN_HAND, stack);
                        b.hand(a, 0);
                        a.gameMode.useItem(a, b.r.level, stack, InteractionHand.MAIN_HAND);
                        check(a.getMainHandItem().is(item) && !a.getInventory().hasAnyMatching(s -> s.is(Items.WATER_BUCKET) || s.is(Items.POTION)),
                                "a sneaking hand with " + item + " took water: " + a.getMainHandItem());
                        check(b.level(0) == full && !b.chosen(0), "a sneaking hand with " + item + " changed the basin");
                    }
                    ItemStack water = new ItemStack(Items.WATER_BUCKET);
                    a.setItemInHand(InteractionHand.MAIN_HAND, water);
                    a.gameMode.useItem(a, b.r.level, water, InteractionHand.MAIN_HAND);
                    check(b.level(0) == full && h.getBlockState(b.basins[0]).getFluidState().isEmpty(), "a water bucket filled the basin");
                    check(h.getBlockState(above).getFluidState().isSource(), "the sneaking water bucket was not poured above the basin, as against a block");
                    a.setShiftKeyDown(false);
                    h.setBlock(above, Blocks.AIR);
                    // a dispenser's way: a bucket emptied into the basin's own block places nothing
                    check(!((BucketItem) Items.WATER_BUCKET).emptyContents(null, b.r.level, at, null), "a water bucket emptied into the basin's block");
                    check(b.level(0) == full && h.getBlockState(b.basins[0]).getBlock() instanceof LibationBasinBlock, "a dispensed bucket changed the basin");
                    // never a fluid, never a cauldron: no state holds a fluid, takes one, is picked up, or catches rain or snow
                    for (LibationBasinBlock block : DungeonBlocks.libationBasins()) {
                        Object any = block;
                        check(!(any instanceof BucketPickup) && !(any instanceof LiquidBlockContainer) && !(any instanceof AbstractCauldronBlock), block + " is a bucket's block or a cauldron");
                        for (BlockState s : block.getStateDefinition().getPossibleStates()) {
                            check(s.getFluidState().isEmpty() && !s.canBeReplaced(Fluids.WATER) && !s.canBeReplaced(Fluids.LAVA), s + " holds or takes a fluid");
                        }
                    }
                    BlockState before = h.getBlockState(b.basins[0]);
                    for (Biome.Precipitation weather : Biome.Precipitation.values()) before.getBlock().handlePrecipitation(before, b.r.level, at, weather);
                    check(h.getBlockState(b.basins[0]) == before, "rain or snow changed the basin");
                })
                .thenExecuteAfter(40, () -> {
                    // the spilt water drained away round the font; the basin is as it was
                    check(b.level(0) == b.size(0) && h.getBlockState(b.basins[0]).getFluidState().isEmpty(), "the spilt water reached the basin");
                    b.finish();
                })
                .thenSucceed();
    }

    // ---- the spill lever and the solve -------------------------------------------------------------------------------

    @GameTest(template = EMPTY, timeoutTicks = 600)
    public void the_spill_lever_sets_the_start_and_the_named_basin_holding_the_measure_solves_once(GameTestHelper h) {
        Basins b = new Basins(h, false);
        BossAltarGameTests.Listening a = b.player(GameType.SURVIVAL), c = b.player(GameType.SURVIVAL);
        // the copy's roll is known once it is registered: the shortest pours to the measure, driven below
        Roll first = b.roll();
        List<int[]> plan = plan(first.sizes(), first.basin(), first.measure());
        GameTestSequence seq = h.startSequence()
                .thenExecuteAfter(REST + 1, () -> {
                    Roll roll = b.roll();
                    check(Arrays.equals(roll.sizes(), first.sizes()) && roll.measure() == first.measure(), "the roll changed during the test");
                    check(plan.size() >= 4 && plan.size() <= 9 && plan.size() == LibationBasins.fewestPours(roll.sizes(), roll.basin(), roll.measure()),
                            "the measure takes " + plan.size() + " pours");
                    // two pours, then c chooses
                    b.hand(a, 0);
                    b.hand(a, 1);
                })
                .thenExecuteAfter(REST, () -> {
                    b.hand(a, 1);
                    b.hand(a, 2);
                })
                .thenExecuteAfter(REST, () -> {
                    check(!Arrays.equals(b.levels(), b.roll().start()), "two pours left the start");
                    int poured = b.level(0) > 0 ? 0 : 1;
                    b.hand(c, poured);
                    check(b.chosen(poured), "c could not choose");
                    // the three-way lever is lit and never thrown
                    b.hand(a, b.sluice);
                    check(b.notch(b.sluice) == Notch.LEFT, "the rule threw a three-way lever");
                    // the spill lever: pulled, the basins back to the start at once (drawn over a pour's time), every choice ended
                    b.hand(a, b.spill);
                    check(b.notch(b.spill) == Notch.RIGHT, "the spill lever was not pulled");
                    b.atStart("after the spill");
                    check(LibationBasinBlock.chosen(b.r.level, c) == null && b.pouring(0), "the spill kept a choice or drew nothing");
                    // while it moves a hand does nothing
                    b.hand(a, 0);
                    check(!b.chosen(0), "a hand while the start filled was taken");
                })
                .thenExecuteAfter(REST, () -> {
                    check(b.notch(b.spill) == Notch.LEFT, "the spill lever did not spring back");
                    b.shows(b.roll().start(), false, "at rest after the spill");
                    check(b.sealed(), "the spill solved the puzzle");
                });
        seq = drive(seq, b, a, first.start(), plan);
        seq.thenExecuteAfter(LibationBasinBlock.POUR_TICKS - 3, () -> check(b.sealed(), "the puzzle was solved before the last pour ended"))
                .thenExecuteAfter(5, () -> {
                    Roll roll = b.roll();
                    check(b.level(roll.basin()) == roll.measure(), "the plan did not bring basin " + roll.basin() + " to " + roll.measure());
                    CopySeal seal = b.r.index.seal(b.r.copy.id());
                    check(seal.puzzleSolved() && seal.bossAlive() && !b.sealed(), "the measure did not solve the puzzle: " + seal);
                    int[] now = b.levels();
                    b.shows(now, true, "solved");
                    // solved once: every hand hears the line, nothing is chosen or pulled, and a look changes nothing
                    for (int i = 0; i < 3; i++) {
                        a.said.clear();
                        b.hand(a, i);
                        check(a.lastKey().equals(BASIN + "held") && !b.chosen(i), "a hand on basin " + i + " after the solve was " + a.lastKey());
                    }
                    b.hand(a, b.spill);
                    check(a.lastKey().equals(BASIN + "held") && b.notch(b.spill) == Notch.LEFT, "the spill lever moved after the solve");
                    PuzzleRules.look(b.r.level, b.r.abs(b.basins[0]));
                    check(Arrays.equals(b.levels(), now) && b.r.index.seal(b.r.copy.id()).puzzleSolved(), "a look after the solve changed the room");
                    b.shows(now, true, "after a look");
                    b.intact("solved");
                    b.finish();
                })
                .thenSucceed();
    }

    @GameTest(template = EMPTY)
    public void the_roll_always_names_a_measure_of_four_to_nine_pours_and_a_pour_moves_the_least_of_water_and_room(GameTestHelper h) {
        check(LibationBasins.MIN_POURS == 4 && LibationBasins.MAX_POURS == 9 && LibationBasins.SIZES.length == 8, "the roll's numbers are not relPI's");
        // the page's example: 8, 5 and 3; basin II holds 4 after six pours, never fewer
        check(LibationBasins.fewestPours(new int[]{8, 5, 3}, 1, 4) == 6, "the page's measure takes " + LibationBasins.fewestPours(new int[]{8, 5, 3}, 1, 4) + " pours");
        check(plan(new int[]{8, 5, 3}, 1, 4).size() == 6, "the page's plan is not six pours");
        // a pour moves the least of the giver's water and the taker's room
        int[] sizes = {12, 7, 5};
        for (int x = 0; x <= 12; x++) for (int y = 0; y <= 7; y++) for (int z = 0; z <= 5; z++) {
            int[] s = {x, y, z};
            for (int i = 0; i < 3; i++) for (int j = 0; j < 3; j++) {
                if (i == j) continue;
                int[] n = LibationBasins.pour(s, sizes, i, j);
                int m = Math.min(s[i], sizes[j] - s[j]);
                check(n[i] == s[i] - m && n[j] == s[j] + m && n[3 - i - j] == s[3 - i - j], "pouring " + i + " into " + j + " from " + Arrays.toString(s) + " gave " + Arrays.toString(n));
            }
        }
        // every set has measures to roll
        for (int[] set : LibationBasins.SIZES) check(!LibationBasins.goals(set).isEmpty() && set[0] > set[1] && set[1] > set[2], Arrays.toString(set) + " has no measure or is out of order");
        // 2,000 seeds: one of the sets, a measure of 4 to 9 pours never reached sooner, the same twice; the sets, the basins named and the measures vary
        Set<Integer> setsSeen = new HashSet<>(), basinsSeen = new HashSet<>(), measures = new HashSet<>();
        for (long k = 0; k < 2000; k++) {
            long seed = k * 0x9E3779B97F4A7C15L + 17;
            Roll roll = LibationBasins.roll(seed);
            int set = -1;
            for (int i = 0; i < 8; i++) if (Arrays.equals(LibationBasins.SIZES[i], roll.sizes())) set = i;
            check(set >= 0, "seed " + seed + " rolled sizes " + Arrays.toString(roll.sizes()));
            check(roll.basin() >= 0 && roll.basin() < 3 && roll.measure() >= 1 && roll.measure() <= roll.sizes()[roll.basin()], "seed " + seed + " named " + roll);
            int pours = LibationBasins.fewestPours(roll.sizes(), roll.basin(), roll.measure());
            check(pours >= 4 && pours <= 9, "seed " + seed + ": basin " + roll.basin() + " holds " + roll.measure() + " after " + pours + " pours");
            check(roll.start()[roll.basin()] != roll.measure(), "seed " + seed + ": the start holds the measure");
            Roll again = LibationBasins.roll(seed);
            check(Arrays.equals(again.sizes(), roll.sizes()) && again.basin() == roll.basin() && again.measure() == roll.measure(), "seed " + seed + " rolled twice differently");
            setsSeen.add(set);
            basinsSeen.add(roll.basin());
            measures.add(roll.measure());
        }
        check(setsSeen.size() == 8 && basinsSeen.size() == 3 && measures.size() >= 6, "the rolls used " + setsSeen.size() + " sets, " + basinsSeen.size() + " basins, "
                + measures.size() + " measures");
        h.succeed();
    }

    // ---- the return --------------------------------------------------------------------------------------------------

    @GameTest(template = EMPTY, timeoutTicks = 300)
    public void a_start_holding_the_measure_before_any_pour_is_set_back_and_the_return_rolls_new_sizes_and_a_new_measure(GameTestHelper h) {
        Basins b = new Basins(h, false);
        BossAltarGameTests.Listening a = b.player(GameType.SURVIVAL);
        h.startSequence()
                .thenExecuteAfter(REST + 1, () -> {
                    // the named basin made to hold the measure with no pour since the roll (a start never checked)
                    Roll roll = b.roll();
                    int[] w = {0, 0, 0};
                    w[roll.basin()] = roll.measure();
                    b.setWater(w);
                })
                .thenExecuteAfter(REST, () -> {
                    check(b.sealed(), "the measure in the named basin before any pour solved the puzzle");
                    b.atStart("after a start holding the measure");
                })
                .thenExecuteAfter(REST, () -> {
                    b.shows(b.roll().start(), false, "at rest at the start");
                    b.hand(a, 0);
                    check(b.chosen(0), "basin I could not be chosen");
                    // twelve returns: each sets the new roll's sizes and start, ends the choices, names a new measure
                    Set<String> rolls = new HashSet<>();
                    for (int k = 0; k < 12; k++) {
                        CopySeals.bossReturned(b.r.level, b.r.copy.id());
                        b.atStart("after return " + k);
                        check(!b.r.index.seal(b.r.copy.id()).puzzleSolved() && b.sealed(), "the return left the puzzle solved");
                        check(LibationBasinBlock.chosen(b.r.level, a) == null, "a choice outlasted return " + k);
                        Roll roll = b.roll();
                        rolls.add(Arrays.toString(roll.sizes()) + roll.basin() + "/" + roll.measure());
                    }
                    check(rolls.size() >= 2, "twelve returns rolled one start: " + rolls);
                })
                .thenExecuteAfter(REST, () -> {
                    b.shows(b.roll().start(), false, "at rest after the returns");
                    check(b.sealed(), "the start at rest solved the puzzle");
                    b.finish();
                })
                .thenSucceed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 200)
    public void a_basin_loaded_after_the_return_away_from_its_start_brings_the_room_to_the_start(GameTestHelper h) {
        Basins b = new Basins(h, false);
        BossAltarGameTests.Listening a = b.player(GameType.SURVIVAL);
        h.startSequence()
                .thenExecuteAfter(REST + 1, () -> {
                    b.atStart("at the start");
                    b.hand(a, 0);
                    b.hand(a, 1);
                })
                .thenExecuteAfter(REST, () -> {
                    b.hand(a, 0);
                    check(b.chosen(0), "basin I could not be chosen");
                    // basin II comes back from a chunk saved before the return: a fresh block entity (no roll), away from its start
                    h.setBlock(b.basins[1], Blocks.AIR);
                    h.setBlock(b.basins[1], DungeonBlocks.BLACKSTONE_LIBATION_BASIN.get().defaultBlockState().setValue(LibationBasinBlock.SIZE, 12).setValue(LibationBasinBlock.LEVEL, 7));
                    check(b.be(1).roll() == 0, "a fresh basin knows a roll");
                })
                .thenExecuteAfter(LibationBasinBlockEntity.CATCH_UP_TICKS + 2, () -> {
                    // the whole room set to the start together, the choice ended
                    b.atStart("after the catch-up");
                    check(LibationBasinBlock.chosen(b.r.level, a) == null, "the catch-up kept a choice");
                })
                .thenExecuteAfter(REST, () -> {
                    b.shows(b.roll().start(), false, "at rest after the catch-up");
                    // basin III, long loaded, made to hold an old roll away from its start: the half-second ask brings the room back
                    CompoundTag old = new CompoundTag();
                    old.putInt("roll", TurningPlinthBlockEntity.rollOf(b.r.seed() + 1));
                    b.be(2).load(old);
                    h.setBlock(b.basins[2], h.getBlockState(b.basins[2]).setValue(LibationBasinBlock.SIZE, 11).setValue(LibationBasinBlock.LEVEL, 9));
                    check(b.be(2).roll() != TurningPlinthBlockEntity.rollOf(b.r.seed()) && b.size(2) == 11, "basin III was not made stale");
                })
                .thenExecuteAfter(LibationBasinBlockEntity.CATCH_UP_TICKS + 2, () -> {
                    b.atStart("after the half-second catch-up");
                    b.finish();
                })
                .thenSucceed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 200, batch = "dbl_basin_far")
    public void a_room_not_all_loaded_is_left_alone_and_nothing_loads_its_chunks(GameTestHelper h) {
        // a spot of the room far to the west, in land that is not loaded (its own batch: nothing runs beside it)
        BlockPos far = h.absolutePos(new BlockPos(5, 2, 5)).offset(-480, 0, 0);
        int fx = far.getX() >> 4, fz = far.getZ() >> 4;
        check(!h.getLevel().hasChunk(fx, fz), "the far chunk was already loaded; the test proves nothing");
        BoundingBox wide = new BoundingBox(far.getX() - 1, h.absolutePos(BlockPos.ZERO).getY(), h.absolutePos(BlockPos.ZERO).getZ(),
                h.absolutePos(new BlockPos(23, 9, 23)).getX(), h.absolutePos(new BlockPos(23, 9, 23)).getY(), h.absolutePos(new BlockPos(23, 9, 23)).getZ());
        Basins b = new Basins(h, false, wide, far);
        h.setBlock(b.basins[0], DungeonBlocks.LIBATION_BASIN.get().defaultBlockState().setValue(LibationBasinBlock.SIZE, 9).setValue(LibationBasinBlock.LEVEL, 4));
        BossAltarGameTests.Listening a = b.player(GameType.SURVIVAL);
        h.startSequence()
                .thenExecuteAfter(LibationBasinBlockEntity.CATCH_UP_TICKS + 2, () -> {
                    b.dark("a room not all loaded");
                    for (int i = 0; i < 3; i++) check(b.be(i).roll() == 0, "a basin of a room not all loaded was set for a roll");
                    b.hand(a, 0);
                    check(!b.chosen(0), "a basin of a room not all loaded was chosen");
                    b.hand(a, b.spill);
                    check(b.notch(b.spill) == Notch.LEFT, "the spill lever of a room not all loaded was pulled");
                    CopySeals.bossReturned(b.r.level, b.r.copy.id());
                    check(b.size(0) == 9 && b.level(0) == 4 && b.size(1) == 3 && b.level(1) == 0, "the return set a basin of a room not all loaded");
                    check(!b.r.level.hasChunk(fx, fz), "the return loaded the far chunk");
                })
                .thenExecuteAfter(LibationBasinBlockEntity.CATCH_UP_TICKS * 2, () -> {
                    check(b.size(0) == 9 && b.level(0) == 4 && b.be(0).roll() == 0, "a basin of a room not all loaded caught up");
                    b.dark("still");
                    check(!b.r.level.hasChunk(fx, fz), "the far chunk was loaded");
                    b.finish();
                })
                .thenSucceed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 100)
    public void an_arena_copys_basins_stand_still_and_dark(GameTestHelper h) {
        Basins b = new Basins(h, true);
        h.setBlock(b.basins[0], DungeonBlocks.LIBATION_BASIN.get().defaultBlockState().setValue(LibationBasinBlock.SIZE, 8).setValue(LibationBasinBlock.LEVEL, 8)
                .setValue(LibationBasinBlock.CHOSEN, true).setValue(LibationBasinBlock.LIGHT, LibationBasinBlock.Light.LIT));
        BossAltarGameTests.Listening a = b.player(GameType.SURVIVAL);
        h.startSequence()
                .thenExecuteAfter(3, () -> {
                    b.dark("an arena copy");
                    check(!b.chosen(0), "an arena basin loaded chosen stays chosen");
                    check(b.hand(a, 0).consumesAction() && !b.chosen(0), "a hand chose an arena basin");
                    b.hand(a, b.spill);
                    check(b.notch(b.spill) == Notch.LEFT, "a hand pulled an arena spill lever");
                    CopySeals.bossReturned(b.r.level, b.r.copy.id());
                    check(b.size(0) == 8 && b.level(0) == 8 && b.size(1) == 3 && b.level(1) == 0, "the return set an arena basin");
                    for (int i = 0; i < 3; i++) check(b.be(i).roll() == 0, "an arena basin took a roll");
                    b.dark("after the return");
                    b.finish();
                })
                .thenSucceed();
    }

    // ---- never an item, never broken or moved -------------------------------------------------------------------------

    @GameTest(template = EMPTY, timeoutTicks = 200)
    public void a_basin_drops_nothing_and_no_survival_player_blast_creature_piston_create_or_water_breaks_or_moves_it(GameTestHelper h) throws ReflectiveOperationException {
        BlockPos registered = new BlockPos(6, 2, 6), loose = new BlockPos(16, 2, 16), broken = new BlockPos(12, 2, 2), wet = new BlockPos(9, 2, 12);
        TurningPlinthGameTests.Room r = new TurningPlinthGameTests.Room(h, LibationBasins.ID, false, registered);
        h.setBlock(registered, DungeonBlocks.LIBATION_BASIN.get().defaultBlockState());
        h.setBlock(loose, DungeonBlocks.BLACKSTONE_LIBATION_BASIN.get().defaultBlockState().setValue(LibationBasinBlock.SIZE, 12));
        h.setBlock(broken, DungeonBlocks.BASALT_LIBATION_BASIN.get().defaultBlockState());
        h.setBlock(wet, DungeonBlocks.END_STONE_LIBATION_BASIN.get().defaultBlockState().setValue(LibationBasinBlock.SIZE, 12));
        h.setBlock(wet.east(), Blocks.WATER);
        ServerLevel level = r.level;
        BlockPos origin = r.abs(BlockPos.ZERO);
        ItemStack[] tools = {ItemStack.EMPTY, new ItemStack(Items.NETHERITE_PICKAXE), TrapBaseGameTests.tool(Items.NETHERITE_PICKAXE, Enchantments.SILK_TOUCH, 1),
                TrapBaseGameTests.tool(Items.DIAMOND_PICKAXE, Enchantments.BLOCK_FORTUNE, 3), TrapBaseGameTests.tool(Items.NETHERITE_AXE, Enchantments.SILK_TOUCH, 1)};
        Method breakable = Class.forName("com.simibubi.create.content.kinetics.base.BlockBreakingKineticBlockEntity").getMethod("isBreakable", BlockState.class, float.class);
        check(DungeonBlocks.libationBasins().size() == 4 && DungeonBlocks.libationBasins().stream().map(LibationBasinBlock::stone).distinct().count() == 4, "not four basins in four stones");
        int[] lights = {0, 4, 7};
        for (LibationBasinBlock block : DungeonBlocks.libationBasins()) {
            check(block.getExplosionResistance() >= 3600000.0F, block + " resists blasts as " + block.getExplosionResistance());
            check(!(Boolean) breakable.invoke(null, block.defaultBlockState(), 1.5F), "Create's drills may break " + block);
            List<BlockState> states = block.getStateDefinition().getPossibleStates();
            check(states.size() == 4 * 10 * 13 * 2 * 3, block + " has " + states.size() + " states");
            for (BlockState s : states) {
                check(s.getDestroySpeed(level, origin) == -1.0F, s + " has hardness " + s.getDestroySpeed(level, origin));
                check(s.getPistonPushReaction() == PushReaction.BLOCK, s + " does not block pistons");
                check(s.is(TrapBlocks.CREATE_NON_MOVABLE) && s.is(DungeonBlocks.CREATE_NON_BREAKABLE), s + " is not in Create's two tags");
                check(!s.is(BlockTags.MINEABLE_WITH_PICKAXE) && !s.is(BlockTags.MINEABLE_WITH_AXE) && !s.is(BlockTags.MINEABLE_WITH_SHOVEL) && !s.is(BlockTags.MINEABLE_WITH_HOE)
                        && !s.is(TrapBlocks.TAG) && !s.is(BlockTags.CAULDRONS), s + " is in a mineable tag, the trap tag or the cauldrons");
                int water = Math.min(s.getValue(LibationBasinBlock.LEVEL), s.getValue(LibationBasinBlock.SIZE));
                int light = s.getLightEmission(level, origin);
                check(light == (water > 0 ? lights[s.getValue(LibationBasinBlock.LIGHT).ordinal()] : 0), s + " gives light " + light);
                check(!s.isSignalSource() && !s.hasAnalogOutputSignal(), s + " gives a signal or a comparator output");
                if (s.getValue(LibationBasinBlock.FACING) != Direction.SOUTH || s.getValue(LibationBasinBlock.CHOSEN)) continue;
                for (ItemStack tool : tools) {
                    LootParams.Builder params = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(origin)).withParameter(LootContextParams.TOOL, tool);
                    check(s.getDrops(params).isEmpty(), s + " drops something to " + tool);
                }
                LootParams.Builder blast = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(origin))
                        .withParameter(LootContextParams.TOOL, ItemStack.EMPTY).withParameter(LootContextParams.EXPLOSION_RADIUS, 4.0F);
                check(s.getDrops(blast).isEmpty(), s + " drops something to a blast");
            }
            ItemStack picked = block.getCloneItemStack(level, origin, block.defaultBlockState());
            check(picked.is(block.asItem()) && block.asItem() != Items.AIR, block + " picks as " + picked);
        }
        ServerPlayer miner = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        miner.setItemInHand(InteractionHand.MAIN_HAND, TrapBaseGameTests.tool(Items.NETHERITE_PICKAXE, Enchantments.BLOCK_EFFICIENCY, 5));
        miner.setOnGround(true);
        miner.addEffect(new MobEffectInstance(MobEffects.DIG_SPEED, 6000, 1));
        for (BlockPos p : List.of(registered, loose)) {
            float progress = h.getBlockState(p).getDestroyProgress(miner, level, r.abs(p));
            check(progress == 0.0F, "a survival player's pickaxe makes progress " + progress + " on " + p);
        }
        miner.gameMode.destroyBlock(r.abs(registered));
        h.assertBlockPresent(DungeonBlocks.LIBATION_BASIN.get(), registered);
        Pig pig = h.spawnWithNoFreeWill(EntityType.PIG, new Vec3(10.5, 2, 10.5));
        check(!h.getBlockState(loose).canEntityDestroy(level, r.abs(loose), pig), "a creature may destroy a basin");
        check(MinecraftForge.EVENT_BUS.post(new LivingDestroyBlockEvent(pig, r.abs(registered), h.getBlockState(registered))), "a creature's break of the registered basin was not cancelled");
        pig.discard();
        BlockPos stone = new BlockPos(4, 2, 18);
        h.setBlock(stone, Blocks.STONE);
        for (BlockPos p : List.of(registered, loose, stone)) {
            BlockPos at = r.abs(p.above());
            level.explode(null, at.getX() + 0.5, at.getY() + 0.5, at.getZ() + 0.5, 2.0F, Level.ExplosionInteraction.TNT);
        }
        h.assertBlockPresent(DungeonBlocks.LIBATION_BASIN.get(), registered);
        h.assertBlockPresent(DungeonBlocks.BLACKSTONE_LIBATION_BASIN.get(), loose);
        h.assertBlockNotPresent(Blocks.STONE, stone);
        BlockState piston = Blocks.PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.WEST);
        BlockPos pushes = new BlockPos(17, 2, 16), control = new BlockPos(21, 2, 20);
        h.setBlock(pushes, piston);
        h.setBlock(control, piston);
        h.setBlock(control.west(), Blocks.STONE);
        h.setBlock(pushes.above(), Blocks.REDSTONE_BLOCK);
        h.setBlock(control.above(), Blocks.REDSTONE_BLOCK);
        BlockPos createStone = new BlockPos(2, 2, 20);
        h.setBlock(createStone, Blocks.STONE);
        check(!Create.createSaysMovementAllowed(level, r.abs(loose)), "Create may move a basin");
        check(Create.createSaysMovementAllowed(level, r.abs(createStone)), "the control: Create may not move stone");
        ServerPlayer staff = MockPlayers.serverPlayer(h, GameType.CREATIVE);
        check(staff.gameMode.destroyBlock(r.abs(broken)), "a creative player could not break a basin");
        h.assertBlockNotPresent(DungeonBlocks.BASALT_LIBATION_BASIN.get(), broken);
        long started = level.getGameTime();
        h.succeedWhen(() -> {
            check(level.getGameTime() >= started + 20, "waiting for the water and the pistons");
            h.assertBlockPresent(Blocks.STONE, control.west(2));
            h.assertBlockPresent(DungeonBlocks.BLACKSTONE_LIBATION_BASIN.get(), loose);
            check(!h.getBlockState(pushes).getValue(PistonBaseBlock.EXTENDED), "the piston against the basin extended");
            h.assertBlockPresent(DungeonBlocks.END_STONE_LIBATION_BASIN.get(), wet);
            check(h.getBlockState(wet).getValue(LibationBasinBlock.LEVEL) == 0 && h.getBlockState(wet).getFluidState().isEmpty(), "the water beside a basin flowed into it");
            check(h.getBlockState(wet.east()).getFluidState().isSource(), "the water source went");
            for (LibationBasinBlock block : DungeonBlocks.libationBasins()) {
                Item item = block.asItem();
                check(r.newItems().stream().noneMatch(e -> e.getItem().is(item)), "a basin's item lies in the test box");
            }
            h.setBlock(wet.east(), Blocks.AIR);
            r.finish();
        });
    }

    @GameTest(template = EMPTY)
    public void only_a_creative_player_sets_a_basin_down_its_front_toward_them_and_it_has_no_recipe(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        for (int x = 0; x < 24; x++) for (int z = 0; z < 24; z++) h.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
        BlockPos floor = new BlockPos(6, 1, 6);
        ServerPlayer survivor = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        ItemStack basins = new ItemStack(DungeonBlocks.LIBATION_BASIN_ITEM.get(), 2);
        place(h, survivor, basins, floor, 0);
        check(basins.getCount() == 2 && h.getBlockState(floor.above()).isAir(), "a survival player set a basin down");
        FakePlayer fake = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "dbl_test_basin_setter"));
        fake.setGameMode(GameType.SURVIVAL);
        place(h, fake, basins, floor, 0);
        check(basins.getCount() == 2 && h.getBlockState(floor.above()).isAir(), "a fake player set a basin down");
        // a creative player: its front toward them (yaw 0 looks south: the front faces north), empty, of the smallest size, dark
        ServerPlayer staff = MockPlayers.serverPlayer(h, GameType.CREATIVE);
        float[] yaws = {0, 90, 180, 270};
        Direction[] fronts = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
        for (int i = 0; i < yaws.length; i++) {
            BlockPos at = new BlockPos(2 + 3 * i, 1, 12);
            place(h, staff, new ItemStack(DungeonBlocks.END_STONE_LIBATION_BASIN_ITEM.get()), at, yaws[i]);
            BlockState s = h.getBlockState(at.above());
            check(s.is(DungeonBlocks.END_STONE_LIBATION_BASIN.get()) && s.getValue(LibationBasinBlock.FACING) == fronts[i] && s.getValue(LibationBasinBlock.SIZE) == 3
                    && s.getValue(LibationBasinBlock.LEVEL) == 0 && !s.getValue(LibationBasinBlock.CHOSEN) && s.getValue(LibationBasinBlock.LIGHT) == LibationBasinBlock.Light.DIM,
                    "a basin set by a player looking along " + yaws[i] + " is " + s);
            check(level.getBlockEntity(h.absolutePos(at.above())) instanceof LibationBasinBlockEntity, "the set basin has no block entity");
        }
        // the bowl is as deep as the size: a measure a sixteenth below the rim
        for (int size = 3; size <= 12; size++) {
            BlockState s = DungeonBlocks.LIBATION_BASIN.get().defaultBlockState().setValue(LibationBasinBlock.SIZE, size);
            double floorY = s.getShape(level, h.absolutePos(floor)).clip(new Vec3(0.5, 2, 0.5), new Vec3(0.5, -1, 0.5), BlockPos.ZERO).getLocation().y;
            check(Math.abs(floorY - (LibationBasinBlock.RIM - size) / 16.0) < 1e-6, "a basin of " + size + " has its floor at " + floorY);
        }
        // a structure turned or mirrored turns the basin with it; its size and water stay
        BlockState south = DungeonBlocks.LIBATION_BASIN.get().defaultBlockState().setValue(LibationBasinBlock.SIZE, 7).setValue(LibationBasinBlock.LEVEL, 5);
        check(south.rotate(Rotation.CLOCKWISE_90).getValue(LibationBasinBlock.FACING) == Direction.WEST && south.mirror(Mirror.LEFT_RIGHT).getValue(LibationBasinBlock.FACING) == Direction.NORTH
                && south.rotate(Rotation.CLOCKWISE_90).getValue(LibationBasinBlock.LEVEL) == 5 && south.rotate(Rotation.CLOCKWISE_90).getValue(LibationBasinBlock.SIZE) == 7,
                "a turned or mirrored basin faces the wrong way or lost its water");
        int checked = 0;
        for (Recipe<?> recipe : level.getRecipeManager().getRecipes()) {
            checked++;
            ItemStack out = recipe.getResultItem(level.registryAccess());
            for (LibationBasinBlock b : DungeonBlocks.libationBasins()) check(!out.is(b.asItem()), recipe.getId() + " makes " + out);
        }
        check(checked > 100, "only " + checked + " recipes were found: the recipe list was not read");
        h.succeed();
    }

    /** {@code player}, looking along {@code yaw}, uses {@code stack} on the top of the block at {@code rel}. */
    private static InteractionResult place(GameTestHelper h, ServerPlayer player, ItemStack stack, BlockPos rel, float yaw) {
        BlockPos abs = h.absolutePos(rel);
        player.moveTo(abs.getX() + 0.5, abs.getY() + 1, abs.getZ() + 0.5, yaw, 0);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        Vec3 hit = Vec3.atCenterOf(abs).add(0, 0.5, 0);
        return player.gameMode.useItemOn(player, h.getLevel(), stack, InteractionHand.MAIN_HAND, new BlockHitResult(hit, Direction.UP, abs, false));
    }
}
