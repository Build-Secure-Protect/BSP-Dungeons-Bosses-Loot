package com.mrgregles.bsp_dungeons_bosses_loot.gametest;

import com.mojang.authlib.GameProfile;
import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.block.DungeonBlocks;
import com.mrgregles.bsp_dungeons_bosses_loot.block.MarkedTileBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.block.PuzzleLeverBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.block.PuzzleLeverBlock.Light;
import com.mrgregles.bsp_dungeons_bosses_loot.block.PuzzleLeverBlock.Notch;
import com.mrgregles.bsp_dungeons_bosses_loot.block.PuzzleLeverBlock.Ways;
import com.mrgregles.bsp_dungeons_bosses_loot.block.PuzzleLeverBlockEntity;
import com.mrgregles.bsp_dungeons_bosses_loot.block.TurningPlinthBlockEntity;
import com.mrgregles.bsp_dungeons_bosses_loot.compat.Create;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopySeal;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopySeals;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.PouringChannels;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.PuzzleAct;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.PuzzleRules;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.TrapBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ComparatorBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.ComparatorBlockEntity;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.entity.living.LivingDestroyBlockEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.CopySealGameTests.check;

/**
 * The Puzzle Lever and the pouring channels (DBL-2d7b; D269, D275 to D277, D281 to D286): a hand throws a lever one notch
 * in order for each kind (three-way left, both, right and back the way it came; two-way; a pull that springs back after
 * 0.6 s), once per throw; it gives no redstone signal at any notch and no signal moves it; the pouring channels' rule
 * reads the sluices together, lights the moulds the gold fills once they are all at rest, and solves only when the gold
 * fills exactly the gate's moulds after a hand; the answer always has a way; a start that fills the gate before any hand
 * is thrown to the next try; the return throws the sluices to a start short of the gate, only where loaded, and a lever
 * loaded later catches up; arena levers stand still; it drops nothing, no survival player, blast, creature, piston,
 * contraption, drill or water breaks or moves it, only a creative player sets one down, and it has no recipe.
 */
@GameTestHolder(BspDungeonsBossesLoot.MODID)
@PrefixGameTestTemplate(false)
public class PuzzleLeverGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;
    private static final String HELD = "message.bsp_dungeons_bosses_loot.lever.held";

    static BlockState lever(PuzzleLeverBlock block, AttachFace face, Direction facing, Ways ways, Notch notch) {
        return block.defaultBlockState().setValue(PuzzleLeverBlock.FACE, face).setValue(PuzzleLeverBlock.FACING, facing)
                .setValue(PuzzleLeverBlock.WAYS, ways).setValue(PuzzleLeverBlock.NOTCH, notch);
    }

    static BlockState floorLever(Ways ways, Notch notch) {
        return lever(DungeonBlocks.PUZZLE_LEVER.get(), AttachFace.FLOOR, Direction.SOUTH, ways, notch);
    }

    static Notch notch(TurningPlinthGameTests.Room r, BlockPos rel) {
        return r.h.getBlockState(rel).getValue(PuzzleLeverBlock.NOTCH);
    }

    static PuzzleLeverBlockEntity be(TurningPlinthGameTests.Room r, BlockPos rel) {
        return (PuzzleLeverBlockEntity) r.level.getBlockEntity(r.abs(rel));
    }

    static boolean moving(TurningPlinthGameTests.Room r, BlockPos rel) {
        return PuzzleLeverBlock.isMoving(r.level, r.abs(rel));
    }

    /** Whether any sluice of {@code c} is swinging. */
    static boolean swinging(Channels c) {
        for (BlockPos s : c.sluices) if (moving(c.r, s)) return true;
        return false;
    }

    // ---- the notches ---------------------------------------------------------------------------------------------------

    @GameTest(template = EMPTY, timeoutTicks = 200)
    public void a_hand_throws_a_lever_one_notch_in_order_for_each_kind_once_per_throw_and_a_pull_springs_back(GameTestHelper h) {
        String id = "dbl_test_lever_" + UUID.randomUUID();
        List<PuzzleAct> heard = new ArrayList<>();
        PuzzleRules.register(id, act -> {
            heard.add(act);
            PuzzleLeverBlock.throwOnce(act.level(), act.spot()); // this test's rule throws whatever is handed
        });
        BlockPos three = new BlockPos(4, 2, 4), two = new BlockPos(8, 2, 4), pull = new BlockPos(12, 2, 4), loose = new BlockPos(14, 2, 8), outside = new BlockPos(20, 2, 4);
        TurningPlinthGameTests.Room r = new TurningPlinthGameTests.Room(h, id, false, TrapBaseGameTests.absoluteBox(h, BlockPos.ZERO, new BlockPos(15, 9, 23)), List.of(three, two, pull));
        h.setBlock(three, floorLever(Ways.THREE, Notch.LEFT));
        h.setBlock(two, lever(DungeonBlocks.BASALT_PUZZLE_LEVER.get(), AttachFace.WALL, Direction.EAST, Ways.TWO, Notch.LEFT));
        h.setBlock(pull, lever(DungeonBlocks.END_STONE_PUZZLE_LEVER.get(), AttachFace.CEILING, Direction.NORTH, Ways.PULL, Notch.LEFT));
        h.setBlock(loose, floorLever(Ways.THREE, Notch.LEFT));
        h.setBlock(outside, floorLever(Ways.THREE, Notch.LEFT));
        check(PuzzleLeverBlock.THROW_TICKS == 6 && PuzzleLeverBlock.HOLD_TICKS == 12, "a throw takes " + PuzzleLeverBlock.THROW_TICKS + " ticks and a pull holds "
                + PuzzleLeverBlock.HOLD_TICKS + " (D282: 0.3 s and 0.6 s)");
        // the order (D277): three-way left, both, right and back the way it came; two-way between left and right; a pull out only
        check(PuzzleLeverBlock.next(Ways.THREE, Notch.LEFT, null) == Notch.BOTH && PuzzleLeverBlock.next(Ways.THREE, Notch.BOTH, Notch.LEFT) == Notch.RIGHT
                && PuzzleLeverBlock.next(Ways.THREE, Notch.RIGHT, Notch.BOTH) == Notch.BOTH && PuzzleLeverBlock.next(Ways.THREE, Notch.BOTH, Notch.RIGHT) == Notch.LEFT
                && PuzzleLeverBlock.next(Ways.THREE, Notch.BOTH, null) == Notch.LEFT, "a three-way lever's notches are out of order");
        check(PuzzleLeverBlock.next(Ways.TWO, Notch.LEFT, null) == Notch.RIGHT && PuzzleLeverBlock.next(Ways.TWO, Notch.RIGHT, Notch.LEFT) == Notch.LEFT
                && PuzzleLeverBlock.next(Ways.PULL, Notch.LEFT, null) == Notch.RIGHT && PuzzleLeverBlock.next(Ways.PULL, Notch.RIGHT, Notch.LEFT) == null,
                "a two-way lever or a pull moves out of order");
        ServerPlayer player = MockPlayers.serverPlayer(h, GameType.SURVIVAL), adventurer = MockPlayers.serverPlayer(h, GameType.ADVENTURE);
        ServerPlayer creative = MockPlayers.serverPlayer(h, GameType.CREATIVE), spectator = MockPlayers.serverPlayer(h, GameType.SPECTATOR);
        FakePlayer fake = FakePlayerFactory.get(r.level, new GameProfile(UUID.randomUUID(), "dbl_test_lever_hand"));
        fake.setGameMode(GameType.SURVIVAL);
        // one notch a hand; a second hand while it moves does nothing
        check(r.hand(player, three).consumesAction() && heard.size() == 1 && heard.get(0).player() == player, "the hand was heard as " + heard);
        check(notch(r, three) == Notch.BOTH && moving(r, three), "a hand threw the three-way lever to " + notch(r, three));
        r.hand(player, three);
        check(notch(r, three) == Notch.BOTH && heard.size() == 1, "a second hand while it moved was taken");
        check(r.hand(adventurer, two).consumesAction() && notch(r, two) == Notch.RIGHT, "an adventure player's hand did not throw the two-way lever");
        check(r.hand(player, pull).consumesAction() && notch(r, pull) == Notch.RIGHT && heard.size() == 3, "a hand did not pull the pull");
        // not counted: creative, a block placer's fake player, a spectator
        check(r.hand(creative, three) == InteractionResult.PASS && r.hand(fake, three) == InteractionResult.PASS && r.hand(spectator, three) == InteractionResult.PASS
                && heard.size() == 3, "a creative, fake or spectator hand was taken");
        // decoration: a lever the copy did not register and one outside every copy take the click and do nothing
        check(r.hand(player, loose).consumesAction() && r.hand(player, outside).consumesAction(), "a hand on a loose lever was passed by");
        check(notch(r, loose) == Notch.LEFT && notch(r, outside) == Notch.LEFT && heard.size() == 3, "a loose lever moved or was heard");
        check(r.index.copiesAt(r.abs(outside)).isEmpty(), "the lever outside lies in a copy");
        h.startSequence()
                .thenExecuteAfter(PuzzleLeverBlock.THROW_TICKS - 2, () -> {
                    r.hand(player, three);
                    check(notch(r, three) == Notch.BOTH && heard.size() == 3, "a hand just before the throw ended was taken");
                })
                .thenExecuteAfter(3, () -> {
                    // the throws have ended; the pull holds out for its 0.6 s and a hand on it does nothing
                    check(!moving(r, three) && !moving(r, two) && moving(r, pull), "the throws did not end, or the pull is at rest, after 0.35 s");
                    r.hand(player, three);
                    check(notch(r, three) == Notch.RIGHT, "from both the lever went to " + notch(r, three) + ", not on to the right");
                    r.hand(player, two);
                    check(notch(r, two) == Notch.LEFT, "the two-way lever went to " + notch(r, two));
                    r.hand(player, pull);
                    check(notch(r, pull) == Notch.RIGHT && heard.size() == 5, "a hand on the pull while it held was taken");
                })
                .thenExecuteAfter(PuzzleLeverBlock.THROW_TICKS + 1, () -> {
                    check(notch(r, pull) == Notch.RIGHT, "the pull sprang back before 0.6 s");
                    r.hand(player, three);
                    check(notch(r, three) == Notch.BOTH, "from right the lever went to " + notch(r, three));
                })
                .thenExecuteAfter(PuzzleLeverBlock.THROW_TICKS + 1, () -> {
                    // the pull sprang back at 0.9 s and is still swinging home
                    check(notch(r, pull) == Notch.LEFT && moving(r, pull), "the pull did not spring back: " + notch(r, pull));
                    r.hand(player, pull);
                    check(notch(r, pull) == Notch.LEFT && heard.size() == 6, "a hand on the pull on its way back was taken");
                    r.hand(player, three);
                    check(notch(r, three) == Notch.LEFT, "from both, having come from the right, the lever went to " + notch(r, three) + ", not back to the left");
                    check(be(r, three).came() == Notch.BOTH, "the lever does not know the notch it came from");
                })
                .thenExecuteAfter(PuzzleLeverBlock.THROW_TICKS, () -> {
                    check(!moving(r, pull), "the pull still moves 1.2 s after its throw");
                    r.hand(player, pull);
                    check(notch(r, pull) == Notch.RIGHT, "the pull could not be pulled again");
                    // the setters: nothing for what is no lever or a block not loaded, which is never loaded for this
                    BlockPos stone = r.abs(new BlockPos(2, 1, 2));
                    check(PuzzleLeverBlock.throwOnce(r.level, stone) == null && !PuzzleLeverBlock.setLight(r.level, stone, Light.LIT)
                            && !PuzzleLeverBlock.setNotch(r.level, stone, Notch.LEFT, 1L), "a stone took a lever's throw or light");
                    check(!PuzzleLeverBlock.setNotch(r.level, r.abs(two), Notch.BOTH, 1L) && notch(r, two) == Notch.LEFT, "a two-way lever was set to both");
                    BlockPos far = r.abs(three).offset(-200_000, 0, 0);
                    check(!r.level.hasChunk(far.getX() >> 4, far.getZ() >> 4), "the far chunk is loaded before the test");
                    check(PuzzleLeverBlock.throwOnce(r.level, far) == null && !PuzzleLeverBlock.setNotch(r.level, far, Notch.LEFT, 1L)
                            && !PuzzleLeverBlock.setLight(r.level, far, Light.LIT) && !PuzzleLeverBlock.isMoving(r.level, far), "an unloaded lever was set");
                    check(!r.level.hasChunk(far.getX() >> 4, far.getZ() >> 4), "setting an unloaded lever loaded its chunk");
                    PuzzleRules.unregister(id);
                    r.finish();
                })
                .thenSucceed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 200)
    public void a_lever_gives_no_redstone_signal_at_any_notch_and_no_signal_moves_it(GameTestHelper h) {
        String id = "dbl_test_lever_" + UUID.randomUUID();
        List<PuzzleAct> heard = new ArrayList<>();
        PuzzleRules.register(id, act -> {
            heard.add(act);
            PuzzleLeverBlock.throwOnce(act.level(), act.spot());
        });
        BlockPos at = new BlockPos(6, 2, 6), powered = new BlockPos(12, 2, 6);
        TurningPlinthGameTests.Room r = new TurningPlinthGameTests.Room(h, id, false, at, powered);
        h.setBlock(at, floorLever(Ways.THREE, Notch.LEFT));
        h.setBlock(powered, floorLever(Ways.TWO, Notch.LEFT));
        // a lamp beside the lever, and a comparator reading it (its back toward the lever) with a lamp at its front
        BlockPos lamp = at.north(), comparator = at.east(), comparatorLamp = at.east(2);
        h.setBlock(lamp, Blocks.REDSTONE_LAMP);
        h.setBlock(comparator, Blocks.COMPARATOR.defaultBlockState().setValue(ComparatorBlock.FACING, Direction.WEST));
        h.setBlock(comparatorLamp, Blocks.REDSTONE_LAMP);
        // every state of every lever: no signal, weak or strong, on any side; no comparator output
        for (PuzzleLeverBlock block : DungeonBlocks.puzzleLevers()) {
            for (BlockState s : block.getStateDefinition().getPossibleStates()) {
                check(!s.isSignalSource() && !s.hasAnalogOutputSignal(), s + " is a signal source or has a comparator output");
                for (Direction d : Direction.values()) {
                    check(s.getSignal(r.level, r.abs(at), d) == 0 && s.getDirectSignal(r.level, r.abs(at), d) == 0, s + " gives a signal toward " + d);
                }
            }
        }
        // a redstone block beside the second lever: no signal moves it
        h.setBlock(powered.east(), Blocks.REDSTONE_BLOCK);
        ServerPlayer player = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        Runnable dark = () -> {
            for (Direction d : Direction.values()) check(r.level.getSignal(r.abs(at), d) == 0, "the lever at " + notch(r, at) + " gives a signal toward " + d);
            check(!h.getBlockState(lamp).getValue(RedstoneLampBlock.LIT) && !h.getBlockState(comparatorLamp).getValue(RedstoneLampBlock.LIT),
                    "a lamp lit by the lever at " + notch(r, at));
            check(((ComparatorBlockEntity) r.level.getBlockEntity(r.abs(comparator))).getOutputSignal() == 0, "the comparator reads the lever at " + notch(r, at));
        };
        h.startSequence()
                .thenExecuteAfter(4, () -> {
                    dark.run();
                    r.hand(player, at);
                    check(notch(r, at) == Notch.BOTH, "the lever was not thrown to both");
                })
                .thenExecuteAfter(PuzzleLeverBlock.THROW_TICKS + 2, () -> {
                    dark.run();
                    r.hand(player, at);
                    check(notch(r, at) == Notch.RIGHT, "the lever was not thrown to the right");
                })
                .thenExecuteAfter(PuzzleLeverBlock.THROW_TICKS + 2, () -> {
                    dark.run();
                    check(notch(r, powered) == Notch.LEFT && !moving(r, powered) && heard.size() == 2, "a redstone signal moved a lever or reached the rule");
                    PuzzleRules.unregister(id);
                    r.finish();
                })
                .thenSucceed();
    }

    // ---- the pouring channels ------------------------------------------------------------------------------------------

    /**
     * The Kiln's pouring channels in the test box: three sluices (blackstone wall levers on the north wall, the top fork
     * first), four moulds (floor tiles) and the gate (four wall tiles), registered in that order.
     */
    static final class Channels {
        final TurningPlinthGameTests.Room r;
        final BlockPos[] sluices = {new BlockPos(8, 4, 3), new BlockPos(5, 3, 3), new BlockPos(11, 3, 3)};
        final BlockPos[] moulds = {new BlockPos(4, 1, 9), new BlockPos(7, 1, 9), new BlockPos(10, 1, 9), new BlockPos(13, 1, 9)};
        final BlockPos[] gate = {new BlockPos(16, 3, 3), new BlockPos(17, 3, 3), new BlockPos(18, 3, 3), new BlockPos(19, 3, 3)};

        Channels(GameTestHelper h, boolean arena, BoundingBox box, BlockPos... absolute) {
            List<BlockPos> spots = new ArrayList<>(List.of(sluices));
            spots.addAll(List.of(moulds));
            spots.addAll(List.of(gate));
            r = new TurningPlinthGameTests.Room(h, PouringChannels.ID, arena, box, spots, absolute);
            for (BlockPos m : moulds) h.setBlock(m, DungeonBlocks.BLACKSTONE_MARKED_TILE.get().defaultBlockState().setValue(MarkedTileBlock.FACING, Direction.UP));
            for (BlockPos g : gate) h.setBlock(g, DungeonBlocks.BLACKSTONE_MARKED_TILE.get().defaultBlockState().setValue(MarkedTileBlock.FACING, Direction.SOUTH));
        }

        Channels(GameTestHelper h, boolean arena) {
            this(h, arena, CopySealGameTests.wholeBox(h));
        }

        /** Sets the sluices (no event, as a structure would) at {@code notches}, in {@code light}. */
        void set(Notch[] notches, Light light) {
            for (int i = 0; i < sluices.length; i++) {
                r.h.setBlock(sluices[i], PuzzleLeverGameTests.lever(DungeonBlocks.BLACKSTONE_PUZZLE_LEVER.get(), AttachFace.WALL, Direction.SOUTH, Ways.THREE, notches[i]).setValue(PuzzleLeverBlock.LIGHT, light));
            }
        }

        /** Marks the sluices as set for the seal's present roll where they stand (so no catch-up throws them). */
        void settle() {
            for (BlockPos s : sluices) check(PuzzleLeverBlock.setNotch(r.level, r.abs(s), notch(r, s), r.seed()), "the sluice at " + s + " could not be settled");
        }

        Notch[] notches() {
            Notch[] out = new Notch[sluices.length];
            for (int i = 0; i < out.length; i++) out[i] = notch(r, sluices[i]);
            return out;
        }

        long target() {
            return PouringChannels.target(r.seed(), sluices.length);
        }

        MarkedTileBlock.Light tile(BlockPos rel) {
            return r.h.getBlockState(rel).getValue(MarkedTileBlock.LIGHT);
        }

        Light lever(int i) {
            return r.h.getBlockState(sluices[i]).getValue(PuzzleLeverBlock.LIGHT);
        }

        /** The moulds lit for the gold's way {@code filled} (teal, or gold once solved), the gate pale for {@code target}. */
        void shows(long filled, long target, boolean solved, String when) {
            for (int k = 0; k < moulds.length; k++) {
                boolean full = (filled >> k & 1) != 0;
                MarkedTileBlock.Light want = !full ? MarkedTileBlock.Light.DIM : solved ? MarkedTileBlock.Light.SOLVED : MarkedTileBlock.Light.LIT;
                check(tile(moulds[k]) == want, when + ": mould " + k + " is " + tile(moulds[k]) + ", not " + want);
            }
            for (int k = 0; k < gate.length; k++) {
                boolean wanted = (target >> k & 1) != 0;
                MarkedTileBlock.Light want = !wanted ? MarkedTileBlock.Light.DIM : solved ? MarkedTileBlock.Light.SOLVED : MarkedTileBlock.Light.HALF;
                check(tile(gate[k]) == want, when + ": gate tile " + k + " is " + tile(gate[k]) + ", not " + want);
            }
            for (int i = 0; i < sluices.length; i++) check(lever(i) == (solved ? Light.SOLVED : Light.LIT), when + ": sluice " + i + " is " + lever(i));
        }

        /** The first start from try {@code from} on whose gold does not fill the gate's moulds, as the rule rolls it. */
        Notch[] start(long seed, int from) {
            long target = PouringChannels.target(seed, sluices.length);
            Notch[] s = new Notch[sluices.length];
            for (int t = from; t < from + PouringChannels.TRIES; t++) {
                for (int i = 0; i < s.length; i++) s[i] = PouringChannels.startNotch(seed, t, r.abs(sluices[i]));
                if (PouringChannels.flow(s) != target) return s;
            }
            return s;
        }
    }

    /**
     * Throws the sluices from {@code from} (the way back from both not known) toward {@code answer}, a hand at a time with
     * every sluice at rest between: while one moves the moulds are dark; at rest the moulds the gold fills are lit and the
     * gate shows its moulds; the first rest whose gold fills exactly the gate's moulds solves the puzzle, and no hand is
     * needed after. Ends with the puzzle solved.
     */
    static GameTestSequence drive(GameTestSequence seq, Channels c, Player p, Notch[] from, Notch[] answer) {
        List<Integer> hands = new ArrayList<>();
        for (int i = 0; i < from.length; i++) {
            Notch at = from[i], came = null;
            for (int k = 0; k < 3 && at != answer[i]; k++) {
                hands.add(i);
                Notch nx = PuzzleLeverBlock.next(Ways.THREE, at, came);
                came = at;
                at = nx;
            }
        }
        Notch[] sim = from.clone();
        Notch[] came = new Notch[from.length];
        boolean[] solved = {false};
        for (int i : hands) {
            seq = seq.thenExecuteAfter(PuzzleLeverBlock.THROW_TICKS + 2, () -> {
                if (solved[0]) return;
                long target = c.target();
                check(Arrays.equals(c.notches(), sim), "the sluices stand at " + Arrays.toString(c.notches()) + ", not " + Arrays.toString(sim));
                if (PouringChannels.flow(sim) == target) {
                    check(c.r.index.seal(c.r.copy.id()).puzzleSolved(), "the gold filled exactly the gate's moulds and did not solve the puzzle");
                    solved[0] = true;
                    return;
                }
                check(c.r.index.isSealed(c.r.copy.id()), "the puzzle was solved by the gold filling " + PouringChannels.flow(sim) + ", not the gate's " + target);
                c.shows(PouringChannels.flow(sim), target, false, "at rest at " + Arrays.toString(sim));
                c.r.hand(p, c.sluices[i]);
                Notch nx = PuzzleLeverBlock.next(Ways.THREE, sim[i], came[i]);
                came[i] = sim[i];
                sim[i] = nx;
                check(notch(c.r, c.sluices[i]) == nx && moving(c.r, c.sluices[i]), "a hand threw sluice " + i + " to " + notch(c.r, c.sluices[i]) + ", not " + nx);
                c.shows(0, target, false, "while sluice " + i + " moves");
            });
        }
        return seq.thenExecuteAfter(PuzzleLeverBlock.THROW_TICKS + 2, () -> {
            check(PouringChannels.flow(c.notches()) == c.target(), "the hands did not bring the gold to the gate's moulds");
            CopySeal seal = c.r.index.seal(c.r.copy.id());
            check(seal.puzzleSolved() && seal.bossAlive() && !c.r.index.isSealed(c.r.copy.id()), "the gold in the gate's moulds did not solve the puzzle: " + seal);
            c.shows(c.target(), c.target(), true, "solved");
        });
    }

    @GameTest(template = EMPTY, timeoutTicks = 300)
    public void the_pouring_channels_light_the_moulds_at_rest_and_solve_only_when_the_gold_fills_exactly_the_gates_moulds(GameTestHelper h) {
        Channels c = new Channels(h, false);
        Notch[] start = {Notch.LEFT, Notch.LEFT, Notch.LEFT};
        c.set(start, Light.DIM);
        c.settle();
        Notch[] answer = PouringChannels.answer(c.r.seed(), 3);
        check(Long.bitCount(c.target()) == 2 && PouringChannels.flow(start) == 1, "three sluices' gate wants " + Long.toBinaryString(c.target()) + " (two of four moulds)");
        BossAltarGameTests.Listening player = new BossAltarGameTests.Listening(h, GameType.SURVIVAL);
        GameTestSequence seq = h.startSequence().thenExecuteAfter(2, () -> {
            // the room loaded: all at the left, the gold runs into the first mould only
            c.shows(1, c.target(), false, "at the start");
            check(c.r.index.isSealed(c.r.copy.id()), "the copy is not sealed at the start");
        });
        seq = drive(seq, c, player, start, answer);
        seq.thenExecuteAfter(1, () -> {
                    // solved: every hand hears that the moulds are full, and nothing moves
                    Notch was = notch(c.r, c.sluices[1]);
                    c.r.hand(player, c.sluices[1]);
                    check(player.lastKey().equals(HELD) && notch(c.r, c.sluices[1]) == was && !moving(c.r, c.sluices[1]), "a hand after the solve was "
                            + player.lastKey() + ", notch " + notch(c.r, c.sluices[1]));
                    PuzzleLeverBlock.Light l = c.lever(0);
                    check(l == Light.SOLVED, "the sluices are not gold");
                    c.r.finish();
                })
                .thenSucceed();
    }

    @GameTest(template = EMPTY)
    public void the_gold_follows_the_tree_and_every_roll_has_a_way(GameTestHelper h) {
        Notch L = Notch.LEFT, B = Notch.BOTH, R = Notch.RIGHT;
        // seven sluices in three rows feed eight moulds (kilPA); a sluice at left sends the gold to its first channel
        check(PouringChannels.flow(new Notch[]{L, L, L, L, L, L, L}) == 1, "all left does not fill the first mould alone");
        check(PouringChannels.flow(new Notch[]{R, R, R, R, R, R, R}) == 1 << 7, "all right does not fill the last mould alone");
        check(PouringChannels.flow(new Notch[]{B, B, B, B, B, B, B}) == 0xFF, "all both does not fill every mould");
        check(PouringChannels.flow(new Notch[]{B, L, R, L, L, L, L}) == (1 | 1 << 6), "both, left, right fills " + PouringChannels.flow(new Notch[]{B, L, R, L, L, L, L}));
        // the concepts page: three sluices from left, right, right to both, left, left fill the 1st and 3rd moulds
        check(PouringChannels.flow(new Notch[]{L, R, R}) == 1 << 1 && PouringChannels.flow(new Notch[]{B, L, L}) == (1 | 1 << 2), "the page's three sluices run wrong");
        check(PouringChannels.flow(new Notch[]{L}) == 1 && PouringChannels.flow(new Notch[]{R}) == 2 && PouringChannels.flow(new Notch[]{B}) == 3, "one sluice runs wrong");
        check(PouringChannels.MIN_WANTED == 2 && PouringChannels.TRIES == 16, "the gate wants at least " + PouringChannels.MIN_WANTED + ", the return tries " + PouringChannels.TRIES);
        // every roll: the gate wants from two to half the moulds (at least two), always the answer's gold, the same each time
        for (int n = 1; n <= 15; n++) {
            int most = Math.max(2, (n + 1) / 2);
            for (long seed = 0; seed < 300; seed++) {
                long s = seed * 0x9E3779B97F4A7C15L + n;
                Notch[] answer = PouringChannels.answer(s, n);
                long target = PouringChannels.target(s, n);
                int k = Long.bitCount(target);
                check(answer.length == n && target == PouringChannels.flow(answer) && k >= 2 && k <= most, n + " sluices, seed " + s + ": the gate wants " + k + " moulds");
                check(Arrays.equals(answer, PouringChannels.answer(s, n)), "the answer is not the same twice");
            }
        }
        // the starts: the same for the same roll, try and place, and all three notches come up
        BlockPos p = h.absolutePos(new BlockPos(3, 2, 3));
        boolean[] seen = new boolean[3];
        for (int t = 0; t < 60; t++) {
            Notch s = PouringChannels.startNotch(42L, t, p.offset(t, 0, 0));
            check(s == PouringChannels.startNotch(42L, t, p.offset(t, 0, 0)), "a start is not the same twice");
            seen[s.ordinal()] = true;
        }
        check(seen[0] && seen[1] && seen[2], "the starts never use every notch");
        h.succeed();
    }

    // ---- the return --------------------------------------------------------------------------------------------------

    @GameTest(template = EMPTY, timeoutTicks = 400)
    public void a_start_that_fills_the_gate_before_any_hand_is_thrown_on_and_the_return_rolls_a_start_short_of_the_gate(GameTestHelper h) {
        Channels c = new Channels(h, false);
        long seed0 = c.r.seed();
        Notch[] answer = PouringChannels.answer(seed0, 3);
        // the sluices stand at the answer with no hand since the roll (a start never checked): no solve, thrown to the next try
        c.set(answer, Light.LIT);
        c.settle();
        Notch[] next = c.start(seed0, 1);
        ServerPlayer player = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        GameTestSequence seq = h.startSequence().thenExecuteAfter(2, () -> {
            check(c.r.index.isSealed(c.r.copy.id()), "gold in the gate's moulds before any hand solved the puzzle");
            check(Arrays.equals(c.notches(), next), "the start filling the gate was thrown to " + Arrays.toString(c.notches()) + ", not the next try " + Arrays.toString(next));
        });
        seq = drive(seq, c, player, next, answer);
        seq.thenExecuteAfter(1, () -> {
                    // twelve returns: each throws the sluices to the first start short of the new gate, unsolved, the levers teal;
                    // the moulds are dark only while a sluice swings (D300): a return whose start is where every sluice already
                    // stands at rest moves nothing, and the gold runs at once, short of the gate (about 1 in 27 at the first return)
                    for (int k = 0; k < 12; k++) {
                        Notch[] before = c.notches();
                        boolean swinging = swinging(c);
                        CopySeals.bossReturned(c.r.level, c.r.copy.id());
                        long seed = c.r.seed();
                        Notch[] want = c.start(seed, 0);
                        check(Arrays.equals(c.notches(), want), "after return " + k + " the sluices stand at " + Arrays.toString(c.notches()) + ", not " + Arrays.toString(want));
                        check(PouringChannels.flow(want) != PouringChannels.target(seed, 3), "return " + k + "'s start fills the gate");
                        check(!c.r.index.seal(c.r.copy.id()).puzzleSolved() && c.r.index.isSealed(c.r.copy.id()), "the return left the puzzle solved");
                        boolean moved = swinging || !Arrays.equals(before, want);
                        check(swinging(c) == moved, "after return " + k + " from " + Arrays.toString(before) + " to " + Arrays.toString(want) + " a sluice "
                                + (moved ? "should swing and none does" : "swings though none was thrown"));
                        c.shows(moved ? 0 : PouringChannels.flow(want), PouringChannels.target(seed, 3), false, "after return " + k + (moved ? " (a sluice swings)" : " (no sluice moved)"));
                        for (BlockPos s : c.sluices) check(be(c.r, s).roll() == TurningPlinthBlockEntity.rollOf(seed), "a sluice does not know it was set for this roll");
                    }
                })
                .thenExecuteAfter(PuzzleLeverBlock.THROW_TICKS + 2, () -> {
                    // at rest after the last return: the gold runs, short of the gate
                    long seed = c.r.seed();
                    check(c.r.index.isSealed(c.r.copy.id()), "the start at rest solved the puzzle");
                    c.shows(PouringChannels.flow(c.notches()), PouringChannels.target(seed, 3), false, "at rest after the returns");
                    // the same roll's start again, every sluice already there at rest (as a return that rolls where they stand,
                    // on every run): nothing swings, the gold runs at once short of the gate, unsolved and sealed
                    Notch[] want = c.start(seed, 0);
                    check(Arrays.equals(c.notches(), want) && !swinging(c), "the sluices are not at rest at the start " + Arrays.toString(want));
                    PouringChannels.RULE.reset(c.r.level, c.r.copy, seed);
                    check(Arrays.equals(c.notches(), want) && !swinging(c), "a start where every sluice stands threw a sluice: " + Arrays.toString(c.notches()));
                    check(!c.r.index.seal(c.r.copy.id()).puzzleSolved() && c.r.index.isSealed(c.r.copy.id()), "a start where every sluice stands solved the puzzle");
                    c.shows(PouringChannels.flow(want), PouringChannels.target(seed, 3), false, "a start where every sluice stands");
                    c.r.finish();
                })
                .thenSucceed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 300, batch = "dbl_lever_far")
    public void the_return_throws_only_loaded_sluices_and_a_sluice_loaded_later_catches_up(GameTestHelper h) {
        // a spot of the room far to the west, in land that is not loaded (its own batch: nothing runs beside it)
        BlockPos far = h.absolutePos(new BlockPos(5, 2, 5)).offset(-480, 0, 0);
        int fx = far.getX() >> 4, fz = far.getZ() >> 4;
        check(!h.getLevel().hasChunk(fx, fz), "the far chunk was already loaded; the test proves nothing");
        BoundingBox wide = new BoundingBox(far.getX() - 1, h.absolutePos(BlockPos.ZERO).getY(), h.absolutePos(BlockPos.ZERO).getZ(),
                h.absolutePos(new BlockPos(23, 9, 23)).getX(), h.absolutePos(new BlockPos(23, 9, 23)).getY(), h.absolutePos(new BlockPos(23, 9, 23)).getZ());
        Channels c = new Channels(h, false, wide, far);
        c.set(new Notch[]{Notch.LEFT, Notch.LEFT, Notch.LEFT}, Light.DIM);
        c.settle();
        long[] seed = new long[1];
        h.startSequence()
                .thenExecuteAfter(2, () -> {
                    // the room is never whole: the rule lights nothing
                    for (BlockPos t : c.moulds) check(c.tile(t) == MarkedTileBlock.Light.DIM, "a mould of a room not all loaded was lit");
                    for (BlockPos t : c.gate) check(c.tile(t) == MarkedTileBlock.Light.DIM, "the gate of a room not all loaded was lit");
                    for (int i = 0; i < 3; i++) check(c.lever(i) == Light.DIM, "a sluice of a room not all loaded was lit");
                })
                .thenExecuteAfter(1, () -> {
                    CopySeals.bossReturned(c.r.level, c.r.copy.id());
                    seed[0] = c.r.seed();
                    // not checked against the gate (the room is not all loaded): the first try, as the far sluice would take it
                    for (BlockPos s : c.sluices) {
                        Notch want = PouringChannels.startNotch(seed[0], 0, c.r.abs(s));
                        check(notch(c.r, s) == want && be(c.r, s).roll() == TurningPlinthBlockEntity.rollOf(seed[0]), "after the return the sluice at " + s + " stands at "
                                + notch(c.r, s) + ", not " + want);
                        check(c.lever(Arrays.asList(c.sluices).indexOf(s)) == Light.LIT, "a sluice is not lit after the return");
                    }
                    check(!c.r.level.hasChunk(fx, fz), "the return loaded the far chunk");
                })
                .thenExecuteAfter(PuzzleLeverBlock.THROW_TICKS + 2, () -> {
                    // a sluice loaded after the return (a fresh block entity: never set for this roll) catches up on its first tick
                    // set at a notch that is not its start, so only the catch-up can bring it there
                    Notch other = PouringChannels.startNotch(seed[0], 0, c.r.abs(c.sluices[1])) == Notch.LEFT ? Notch.RIGHT : Notch.LEFT;
                    h.setBlock(c.sluices[1], Blocks.AIR);
                    h.setBlock(c.sluices[1], lever(DungeonBlocks.BLACKSTONE_PUZZLE_LEVER.get(), AttachFace.WALL, Direction.SOUTH, Ways.THREE, other));
                    check(be(c.r, c.sluices[1]).roll() == 0, "a fresh lever knows a roll");
                })
                .thenExecuteAfter(2, () -> {
                    Notch want = PouringChannels.startNotch(seed[0], 0, c.r.abs(c.sluices[1]));
                    check(notch(c.r, c.sluices[1]) == want, "the sluice loaded later stands at " + notch(c.r, c.sluices[1]) + ", not the start " + want);
                    check(be(c.r, c.sluices[1]).roll() == TurningPlinthBlockEntity.rollOf(seed[0]), "the sluice loaded later does not know its roll");
                    for (BlockPos g : c.gate) check(c.tile(g) == MarkedTileBlock.Light.DIM, "the gate of a room not all loaded was lit");
                    check(!c.r.level.hasChunk(fx, fz), "the far chunk was loaded");
                    c.r.finish();
                })
                .thenSucceed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 100)
    public void an_arena_copys_levers_stand_still_and_dark(GameTestHelper h) {
        Channels c = new Channels(h, true);
        Notch[] start = {Notch.BOTH, Notch.RIGHT, Notch.LEFT};
        c.set(start, Light.LIT);
        ServerPlayer player = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        h.startSequence()
                .thenExecuteAfter(2, () -> {
                    for (int i = 0; i < 3; i++) check(c.lever(i) == Light.DIM, "an arena sluice stays lit");
                    check(c.r.hand(player, c.sluices[0]).consumesAction() && notch(c.r, c.sluices[0]) == Notch.BOTH && !moving(c.r, c.sluices[0]), "a hand threw an arena sluice");
                    CopySeals.bossReturned(c.r.level, c.r.copy.id());
                    check(Arrays.equals(c.notches(), start) && !moving(c.r, c.sluices[1]), "the return moved an arena sluice");
                    for (BlockPos s : c.sluices) check(be(c.r, s).roll() == 0, "an arena sluice took a roll");
                    for (BlockPos m : c.moulds) check(c.tile(m) == MarkedTileBlock.Light.DIM, "an arena mould lit");
                    c.r.finish();
                })
                .thenSucceed();
    }

    // ---- never an item, never broken or moved -------------------------------------------------------------------------

    @GameTest(template = EMPTY, timeoutTicks = 200)
    public void a_lever_drops_nothing_and_no_survival_player_blast_creature_piston_create_or_water_breaks_or_moves_it(GameTestHelper h) throws ReflectiveOperationException {
        BlockPos registered = new BlockPos(6, 2, 6), loose = new BlockPos(16, 2, 16), broken = new BlockPos(12, 2, 2), wall = new BlockPos(4, 3, 14), wet = new BlockPos(9, 2, 12);
        TurningPlinthGameTests.Room r = new TurningPlinthGameTests.Room(h, PouringChannels.ID, false, registered);
        h.setBlock(registered, floorLever(Ways.THREE, Notch.LEFT));
        h.setBlock(loose, lever(DungeonBlocks.BLACKSTONE_PUZZLE_LEVER.get(), AttachFace.FLOOR, Direction.EAST, Ways.TWO, Notch.RIGHT));
        h.setBlock(broken, lever(DungeonBlocks.BASALT_PUZZLE_LEVER.get(), AttachFace.FLOOR, Direction.NORTH, Ways.PULL, Notch.LEFT));
        // a wall lever with nothing behind it, and a floor lever beside a water source
        h.setBlock(wall, lever(DungeonBlocks.END_STONE_PUZZLE_LEVER.get(), AttachFace.WALL, Direction.SOUTH, Ways.THREE, Notch.BOTH));
        h.setBlock(wet, floorLever(Ways.THREE, Notch.RIGHT));
        h.setBlock(wet.east(), Blocks.WATER);
        ServerLevel level = r.level;
        BlockPos origin = r.abs(BlockPos.ZERO);
        ItemStack[] tools = {ItemStack.EMPTY, new ItemStack(Items.NETHERITE_PICKAXE), TrapBaseGameTests.tool(Items.NETHERITE_PICKAXE, Enchantments.SILK_TOUCH, 1),
                TrapBaseGameTests.tool(Items.DIAMOND_PICKAXE, Enchantments.BLOCK_FORTUNE, 3), TrapBaseGameTests.tool(Items.NETHERITE_AXE, Enchantments.SILK_TOUCH, 1)};
        Method breakable = Class.forName("com.simibubi.create.content.kinetics.base.BlockBreakingKineticBlockEntity").getMethod("isBreakable", BlockState.class, float.class);
        check(DungeonBlocks.puzzleLevers().size() == 4 && DungeonBlocks.puzzleLevers().stream().map(PuzzleLeverBlock::stone).distinct().count() == 4, "not four levers in four stones");
        int[] lights = {0, 4, 7};
        for (PuzzleLeverBlock block : DungeonBlocks.puzzleLevers()) {
            check(block.getExplosionResistance() >= 3600000.0F, block + " resists blasts as " + block.getExplosionResistance());
            check(!(Boolean) breakable.invoke(null, block.defaultBlockState(), 1.5F), "Create's drills may break " + block);
            List<BlockState> states = block.getStateDefinition().getPossibleStates();
            check(states.size() == 3 * 4 * 3 * 3 * 3, block + " has " + states.size() + " states");
            for (BlockState s : states) {
                check(s.getDestroySpeed(level, origin) == -1.0F, s + " has hardness " + s.getDestroySpeed(level, origin));
                check(s.getPistonPushReaction() == PushReaction.BLOCK, s + " does not block pistons");
                check(s.is(TrapBlocks.CREATE_NON_MOVABLE) && s.is(DungeonBlocks.CREATE_NON_BREAKABLE), s + " is not in Create's two tags");
                check(!s.is(BlockTags.MINEABLE_WITH_PICKAXE) && !s.is(BlockTags.MINEABLE_WITH_AXE) && !s.is(BlockTags.MINEABLE_WITH_SHOVEL) && !s.is(BlockTags.MINEABLE_WITH_HOE)
                        && !s.is(TrapBlocks.TAG), s + " is in a mineable tag or the trap tag");
                int light = s.getLightEmission(level, origin);
                check(light == lights[s.getValue(PuzzleLeverBlock.LIGHT).ordinal()], s + " gives light " + light);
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
        h.assertBlockPresent(DungeonBlocks.PUZZLE_LEVER.get(), registered);
        Pig pig = h.spawnWithNoFreeWill(EntityType.PIG, new Vec3(10.5, 2, 10.5));
        check(!h.getBlockState(loose).canEntityDestroy(level, r.abs(loose), pig), "a creature may destroy a lever");
        check(MinecraftForge.EVENT_BUS.post(new LivingDestroyBlockEvent(pig, r.abs(registered), h.getBlockState(registered))), "a creature's break of the registered lever was not cancelled");
        pig.discard();
        BlockPos stone = new BlockPos(4, 2, 18);
        h.setBlock(stone, Blocks.STONE);
        for (BlockPos p : List.of(registered, loose, stone)) {
            BlockPos at = r.abs(p.above());
            level.explode(null, at.getX() + 0.5, at.getY() + 0.5, at.getZ() + 0.5, 2.0F, Level.ExplosionInteraction.TNT);
        }
        h.assertBlockPresent(DungeonBlocks.PUZZLE_LEVER.get(), registered);
        h.assertBlockPresent(DungeonBlocks.BLACKSTONE_PUZZLE_LEVER.get(), loose);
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
        check(!Create.createSaysMovementAllowed(level, r.abs(loose)), "Create may move a lever");
        check(Create.createSaysMovementAllowed(level, r.abs(createStone)), "the control: Create may not move stone");
        ServerPlayer staff = MockPlayers.serverPlayer(h, GameType.CREATIVE);
        check(staff.gameMode.destroyBlock(r.abs(broken)), "a creative player could not break a lever");
        h.assertBlockNotPresent(DungeonBlocks.BASALT_PUZZLE_LEVER.get(), broken);
        long started = level.getGameTime();
        h.succeedWhen(() -> {
            check(level.getGameTime() >= started + 20, "waiting for the water and the pistons");
            h.assertBlockPresent(Blocks.STONE, control.west(2));
            h.assertBlockPresent(DungeonBlocks.BLACKSTONE_PUZZLE_LEVER.get(), loose);
            check(!h.getBlockState(pushes).getValue(PistonBaseBlock.EXTENDED), "the piston against the lever extended");
            h.assertBlockPresent(DungeonBlocks.END_STONE_PUZZLE_LEVER.get(), wall);
            h.assertBlockPresent(DungeonBlocks.PUZZLE_LEVER.get(), wet);
            check(h.getBlockState(wet.east()).getFluidState().isSource(), "the water source went");
            for (PuzzleLeverBlock block : DungeonBlocks.puzzleLevers()) {
                Item item = block.asItem();
                check(r.newItems().stream().noneMatch(e -> e.getItem().is(item)), "a lever's item lies in the test box");
            }
            h.setBlock(wet.east(), Blocks.AIR);
            r.finish();
        });
    }

    @GameTest(template = EMPTY)
    public void only_a_creative_player_sets_a_lever_down_on_the_face_clicked_its_front_toward_them_and_it_has_no_recipe(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        for (int x = 0; x < 24; x++) for (int z = 0; z < 24; z++) h.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
        BlockPos floor = new BlockPos(6, 1, 6);
        ServerPlayer survivor = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        ItemStack levers = new ItemStack(DungeonBlocks.PUZZLE_LEVER_ITEM.get(), 2);
        place(h, survivor, levers, floor, Direction.UP, 0);
        check(levers.getCount() == 2 && h.getBlockState(floor.above()).isAir(), "a survival player set a lever down");
        FakePlayer fake = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "dbl_test_lever_setter"));
        fake.setGameMode(GameType.SURVIVAL);
        place(h, fake, levers, floor, Direction.UP, 0);
        check(levers.getCount() == 2 && h.getBlockState(floor.above()).isAir(), "a fake player set a lever down");
        // a creative player: on a floor its front toward them (yaw 0 looks south: the front faces north), a three-way lever at the left
        ServerPlayer staff = MockPlayers.serverPlayer(h, GameType.CREATIVE);
        float[] yaws = {0, 90, 180, 270};
        Direction[] fronts = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
        for (int i = 0; i < yaws.length; i++) {
            BlockPos at = new BlockPos(2 + 3 * i, 1, 12);
            place(h, staff, new ItemStack(DungeonBlocks.END_STONE_PUZZLE_LEVER_ITEM.get()), at, Direction.UP, yaws[i]);
            BlockState s = h.getBlockState(at.above());
            check(s.is(DungeonBlocks.END_STONE_PUZZLE_LEVER.get()) && s.getValue(PuzzleLeverBlock.FACE) == AttachFace.FLOOR && s.getValue(PuzzleLeverBlock.FACING) == fronts[i]
                    && s.getValue(PuzzleLeverBlock.WAYS) == Ways.THREE && s.getValue(PuzzleLeverBlock.NOTCH) == Notch.LEFT && s.getValue(PuzzleLeverBlock.LIGHT) == Light.DIM,
                    "a lever set by a player looking along " + yaws[i] + " is " + s);
            check(level.getBlockEntity(h.absolutePos(at.above())) instanceof PuzzleLeverBlockEntity, "the set lever has no block entity");
        }
        // on a wall: facing out of it; under a ceiling: hanging, its front toward them
        BlockPos post = new BlockPos(6, 2, 18), roof = new BlockPos(14, 4, 18);
        h.setBlock(post, Blocks.STONE);
        h.setBlock(roof, Blocks.STONE);
        place(h, staff, new ItemStack(DungeonBlocks.PUZZLE_LEVER_ITEM.get()), post, Direction.SOUTH, 0);
        BlockState onWall = h.getBlockState(post.south());
        check(onWall.is(DungeonBlocks.PUZZLE_LEVER.get()) && onWall.getValue(PuzzleLeverBlock.FACE) == AttachFace.WALL && onWall.getValue(PuzzleLeverBlock.FACING) == Direction.SOUTH,
                "a lever set on a wall is " + onWall);
        place(h, staff, new ItemStack(DungeonBlocks.PUZZLE_LEVER_ITEM.get()), roof, Direction.DOWN, 180);
        BlockState hanging = h.getBlockState(roof.below());
        check(hanging.is(DungeonBlocks.PUZZLE_LEVER.get()) && hanging.getValue(PuzzleLeverBlock.FACE) == AttachFace.CEILING && hanging.getValue(PuzzleLeverBlock.FACING) == Direction.SOUTH,
                "a lever set under a ceiling is " + hanging);
        // the plate lies against what it is set on: on the floor, on the wall behind it (north of a lever facing south), under the ceiling
        AABB onFloor = plate(h, new BlockPos(2, 2, 12)), wallPlate = plate(h, post.south()), ceilingPlate = plate(h, roof.below());
        check(onFloor.minY == 0 && onFloor.maxY < 0.2, "a floor lever's plate is " + onFloor);
        check(wallPlate.minZ == 0 && wallPlate.maxZ < 0.2 && wallPlate.minY > 0, "a wall lever's plate is " + wallPlate);
        check(ceilingPlate.maxY == 1 && ceilingPlate.minY > 0.8, "a ceiling lever's plate is " + ceilingPlate);
        // a structure turned or mirrored turns the lever with it; its notch stays
        BlockState south = floorLever(Ways.THREE, Notch.RIGHT);
        check(south.rotate(Rotation.CLOCKWISE_90).getValue(PuzzleLeverBlock.FACING) == Direction.WEST && south.mirror(Mirror.LEFT_RIGHT).getValue(PuzzleLeverBlock.FACING) == Direction.NORTH
                && south.rotate(Rotation.CLOCKWISE_90).getValue(PuzzleLeverBlock.NOTCH) == Notch.RIGHT, "a turned or mirrored lever faces the wrong way");
        int checked = 0;
        for (Recipe<?> recipe : level.getRecipeManager().getRecipes()) {
            checked++;
            ItemStack out = recipe.getResultItem(level.registryAccess());
            for (PuzzleLeverBlock b : DungeonBlocks.puzzleLevers()) check(!out.is(b.asItem()), recipe.getId() + " makes " + out);
        }
        check(checked > 100, "only " + checked + " recipes were found: the recipe list was not read");
        h.succeed();
    }

    /** The collision shape's bounds of the lever at {@code rel}, in its block. */
    private static AABB plate(GameTestHelper h, BlockPos rel) {
        return h.getBlockState(rel).getCollisionShape(h.getLevel(), h.absolutePos(rel), CollisionContext.empty()).bounds();
    }

    /** {@code player}, looking along {@code yaw}, uses {@code stack} on face {@code face} of the block at {@code rel}. */
    private static InteractionResult place(GameTestHelper h, ServerPlayer player, ItemStack stack, BlockPos rel, Direction face, float yaw) {
        BlockPos abs = h.absolutePos(rel);
        player.moveTo(abs.getX() + 0.5, abs.getY() + 1, abs.getZ() + 0.5, yaw, 0);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        Vec3 hit = Vec3.atCenterOf(abs).add(face.getStepX() * 0.5, face.getStepY() * 0.5, face.getStepZ() * 0.5);
        return player.gameMode.useItemOn(player, h.getLevel(), stack, InteractionHand.MAIN_HAND, new BlockHitResult(hit, face, abs, false));
    }
}
