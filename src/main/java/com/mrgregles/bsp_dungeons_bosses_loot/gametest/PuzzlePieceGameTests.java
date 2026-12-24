package com.mrgregles.bsp_dungeons_bosses_loot.gametest;

import com.mojang.authlib.GameProfile;
import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.block.DungeonBlocks;
import com.mrgregles.bsp_dungeons_bosses_loot.block.MarkedTileBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.block.PuzzlePieceBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.block.PuzzlePieceBlock.Kind;
import com.mrgregles.bsp_dungeons_bosses_loot.block.PuzzlePieceBlockEntity;
import com.mrgregles.bsp_dungeons_bosses_loot.block.TurningPlinthBlockEntity;
import com.mrgregles.bsp_dungeons_bosses_loot.compat.Create;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopySeal;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopySeals;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.Counterweights;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.TrapBlocks;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.TrapNearby;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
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
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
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
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.CopySealGameTests.check;

/**
 * The Puzzle Piece and the counterweights (DBL-2d7c; D270, D278 to D280, D282 to D286): a hand lifts a piece, sets it on
 * a free spot of its puzzle in a 0.6 s arc or back where it lies; one lift per player and per piece; a lift ends at 10 s,
 * 8 blocks, death, logging out, another world or creative; no spot outside the puzzle, a taken or blocked spot refuses, a
 * fluid or snow is cleared; a piece is never an item in any path and the copy keeps its pieces and weights (a duplication
 * test, as loot is tested); the pan lights and solves only at the gate's weight after a hand; the gate's weight always
 * has a way; the return sends every piece home at once, ending the lifts, and a start on the pan never solves before a
 * hand; a room not all loaded is left alone and a piece loaded later brings it home; arena pieces stand still; only cut
 * stones and mould plates turn and only mould plates turn over; it drops nothing, no survival player, blast, creature,
 * piston, contraption or drill breaks or moves it, only a creative player sets one down, and it has no recipe.
 */
@GameTestHolder(BspDungeonsBossesLoot.MODID)
@PrefixGameTestTemplate(false)
public class PuzzlePieceGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;
    private static final String PIECE = "message.bsp_dungeons_bosses_loot.piece.";
    /** The Carvers' Deep page's stones (D279), on the sill in this order. */
    static final int[] STONES = {1, 2, 3, 5, 8};
    private static final int REST = PuzzlePieceBlock.MOVE_TICKS + 2;

    static BlockState piece(PuzzlePieceBlock block, Kind kind) {
        return block.defaultBlockState().setValue(PuzzlePieceBlock.KIND, kind);
    }

    static boolean isPieceItem(ItemStack s) {
        return s.getItem() instanceof BlockItem bi && bi.getBlock() instanceof PuzzlePieceBlock;
    }

    /**
     * The Carvers' Deep counterweights in the test box: six sill spots (the first five with the stones 1, 2, 3, 5 and 8,
     * the sixth free), a pan of four floor Marked Tiles with a spot over each, and the gate: a row of 17 wall tiles
     * (enough for any weight). Registered sill, pan spots, pan tiles, gate.
     */
    static final class Weights {
        final TurningPlinthGameTests.Room r;
        final GameTestHelper h;
        final BlockPos[] sill = {new BlockPos(3, 2, 4), new BlockPos(4, 2, 4), new BlockPos(5, 2, 4), new BlockPos(6, 2, 4), new BlockPos(7, 2, 4), new BlockPos(8, 2, 4)};
        final BlockPos[] pan = {new BlockPos(11, 2, 4), new BlockPos(12, 2, 4), new BlockPos(11, 2, 5), new BlockPos(12, 2, 5)};
        final BlockPos[] gate = new BlockPos[17];
        final List<ServerPlayer> players = new ArrayList<>();

        Weights(GameTestHelper h, boolean arena, BoundingBox box, BlockPos... absolute) {
            this.h = h;
            for (int k = 0; k < gate.length; k++) gate[k] = new BlockPos(3 + k, 3, 12);
            List<BlockPos> spots = new ArrayList<>(List.of(sill));
            spots.addAll(List.of(pan));
            for (BlockPos p : pan) spots.add(p.below());
            spots.addAll(List.of(gate));
            r = new TurningPlinthGameTests.Room(h, Counterweights.ID, arena, box, spots, absolute);
            for (BlockPos p : pan) h.setBlock(p.below(), DungeonBlocks.MARKED_TILE.get().defaultBlockState().setValue(MarkedTileBlock.FACING, Direction.UP));
            for (BlockPos g : gate) h.setBlock(g, DungeonBlocks.MARKED_TILE.get().defaultBlockState().setValue(MarkedTileBlock.FACING, Direction.NORTH));
            for (int i = 0; i < STONES.length; i++) {
                h.setBlock(sill[i], piece(DungeonBlocks.PUZZLE_PIECE.get(), Kind.WEIGHT));
                check(PuzzlePieceBlock.setData(r.level, r.abs(sill[i]), STONES[i], 0, 0), "the stone at " + sill[i] + " took no weight");
            }
        }

        Weights(GameTestHelper h, boolean arena) {
            this(h, arena, CopySealGameTests.wholeBox(h));
        }

        /** A survival player listening to the action bar, standing among the spots (within 8 blocks of each). */
        BossAltarGameTests.Listening player(GameType mode) {
            BossAltarGameTests.Listening p = new BossAltarGameTests.Listening(h, mode);
            stand(p, 9.5, 7.5);
            players.add(p);
            return p;
        }

        void stand(Player p, double x, double z) {
            BlockPos o = r.abs(BlockPos.ZERO);
            p.moveTo(o.getX() + x, o.getY() + 2, o.getZ() + z, 0, 0);
        }

        int target() {
            return Counterweights.target(r.seed(), STONES, pan.length);
        }

        boolean stone(BlockPos rel) {
            return h.getBlockState(rel).getBlock() instanceof PuzzlePieceBlock;
        }

        int weight(BlockPos rel) {
            return PuzzlePieceBlock.weight(r.level, r.abs(rel));
        }

        boolean lifted(BlockPos rel) {
            return stone(rel) && h.getBlockState(rel).getValue(PuzzlePieceBlock.LIFTED);
        }

        boolean moving(BlockPos rel) {
            return PuzzlePieceBlock.isMoving(r.level, r.abs(rel));
        }

        PuzzlePieceBlockEntity be(BlockPos rel) {
            return (PuzzlePieceBlockEntity) r.level.getBlockEntity(r.abs(rel));
        }

        MarkedTileBlock.Light tile(BlockPos rel) {
            return h.getBlockState(rel).getValue(MarkedTileBlock.LIGHT);
        }

        /** The sill spot or pan spot holding the stone of {@code weight}, or null. */
        BlockPos find(int weight) {
            for (BlockPos p : spots()) if (stone(p) && weight(p) == weight) return p;
            return null;
        }

        List<BlockPos> spots() {
            List<BlockPos> out = new ArrayList<>(List.of(sill));
            out.addAll(List.of(pan));
            return out;
        }

        int onPan() {
            int sum = 0;
            for (BlockPos p : pan) if (stone(p)) sum += weight(p);
            return sum;
        }

        /** A hand from {@code p} on the block at {@code rel}, on its top face, as the game takes a right-click (the events first). */
        InteractionResult hand(ServerPlayer p, BlockPos rel) {
            BlockPos a = r.abs(rel);
            BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(a).add(0, 0.5, 0), Direction.UP, a, false);
            return p.gameMode.useItemOn(p, r.level, p.getMainHandItem(), InteractionHand.MAIN_HAND, hit);
        }

        /** {@code p} clicks the top of the block under {@code spot}: the hand on that spot. */
        InteractionResult setAt(ServerPlayer p, BlockPos spot) {
            return hand(p, spot.below());
        }

        /** Every piece in the test box, by position. */
        List<BlockPos> everyPiece() {
            List<BlockPos> out = new ArrayList<>();
            for (int x = 0; x < 24; x++) for (int y = 0; y < 10; y++) for (int z = 0; z < 24; z++) {
                BlockPos p = new BlockPos(x, y, z);
                if (stone(p)) out.add(p);
            }
            return out;
        }

        /**
         * The duplication check (as loot is tested): {@code count} pieces in the box with the weights {@code weights},
         * no piece item fell since the test began and no player's inventory holds one.
         */
        void intact(int count, int[] weights, String when) {
            List<BlockPos> all = everyPiece();
            int[] w = all.stream().mapToInt(this::weight).sorted().toArray();
            int[] want = weights.clone();
            Arrays.sort(want);
            check(all.size() == count && Arrays.equals(w, want), when + ": the box holds pieces " + Arrays.toString(w) + ", not " + Arrays.toString(want));
            check(r.newItems().stream().noneMatch(e -> isPieceItem(e.getItem())), when + ": a piece's item lies in the box");
            for (ServerPlayer p : players) {
                check(!p.getInventory().hasAnyMatching(PuzzlePieceGameTests::isPieceItem), when + ": " + p.getName().getString() + " holds a piece's item");
                check(!isPieceItem(p.containerMenu.getCarried()), when + ": a player carries a piece's item");
            }
        }

        void finish() {
            for (ServerPlayer p : players) TrapNearby.removePlayerForTests(p);
            r.finish();
        }
    }

    // ---- lift, set, set back -----------------------------------------------------------------------------------------

    @GameTest(template = EMPTY, timeoutTicks = 200)
    public void a_hand_lifts_a_piece_sets_it_on_a_free_spot_in_an_arc_or_back_down_one_lift_per_player_and_per_piece(GameTestHelper h) {
        Weights w = new Weights(h, false, TrapBaseGameTests.absoluteBox(h, BlockPos.ZERO, new BlockPos(20, 9, 23)));
        BlockPos loose = new BlockPos(16, 2, 18), outside = new BlockPos(22, 2, 8);
        h.setBlock(loose, piece(DungeonBlocks.BLACKSTONE_PUZZLE_PIECE.get(), Kind.WEIGHT));
        h.setBlock(outside, piece(DungeonBlocks.BASALT_PUZZLE_PIECE.get(), Kind.SHARD));
        BossAltarGameTests.Listening a = w.player(GameType.SURVIVAL), b = w.player(GameType.ADVENTURE);
        ServerPlayer creative = MockPlayers.serverPlayer(h, GameType.CREATIVE), spectator = MockPlayers.serverPlayer(h, GameType.SPECTATOR);
        FakePlayer fake = FakePlayerFactory.get(w.r.level, new GameProfile(UUID.randomUUID(), "dbl_test_piece_hand"));
        fake.setGameMode(GameType.SURVIVAL);
        for (Player p : List.of(creative, spectator, fake)) w.stand(p, 9.5, 7.5);
        BlockPos eight = w.sill[4], five = w.sill[3], free = w.sill[5];
        h.startSequence()
                .thenExecuteAfter(3, () -> {
                    check(PuzzlePieceBlock.MOVE_TICKS == 12 && PuzzlePieceBlock.LIFT_TICKS == 4 && PuzzlePieceBlock.LIFT_FOR_TICKS == 200 && PuzzlePieceBlock.REACH == 8.0
                            && PuzzlePieceBlock.LIFTED_LIGHT == 4, "the piece's numbers are not D282's (a move 0.6 s, a lift 0.2 s, 10 s, 8 blocks, light 4)");
                    // the room was read on the first ticks: every stone at home, set for the seal's roll
                    for (int i = 0; i < 5; i++) {
                        check(w.r.abs(w.sill[i]).equals(w.be(w.sill[i]).home()) && w.be(w.sill[i]).roll() == TurningPlinthBlockEntity.rollOf(w.r.seed()),
                                "the stone at " + w.sill[i] + " has home " + w.be(w.sill[i]).home() + " and roll " + w.be(w.sill[i]).roll());
                    }
                    // not counted: creative, spectator, a block placer's fake player
                    for (Player p : List.of(creative, spectator, fake)) w.hand((ServerPlayer) p, eight);
                    check(!w.lifted(eight), "a creative, spectator or fake hand lifted a stone");
                    // a hand lifts it: raised, light 4, held by the hand
                    w.hand(a, eight);
                    check(w.lifted(eight) && PuzzlePieceBlock.holder(w.r.level, w.r.abs(eight)) == a && w.r.abs(eight).equals(PuzzlePieceBlock.held(w.r.level, a)),
                            "a hand did not lift the 8");
                    check(h.getBlockState(eight).getLightEmission(w.r.level, w.r.abs(eight)) == 4, "a lifted stone gives no light 4");
                    // one player per piece, one piece per player
                    w.hand(b, eight);
                    check(b.lastKey().equals(PIECE + "other") && PuzzlePieceBlock.holder(w.r.level, w.r.abs(eight)) == a, "a second player took the 8: " + b.lastKey());
                    w.hand(a, five);
                    check(a.lastKey().equals(PIECE + "taken") && !w.lifted(five) && w.lifted(eight), "a player lifted a second stone: " + a.lastKey());
                    w.hand(b, five);
                    check(w.lifted(five) && PuzzlePieceBlock.holder(w.r.level, w.r.abs(five)) == b, "an adventure player could not lift the 5");
                    // a hand on the stone it holds sets it back down where it lies; a sneaking hand too (the counterweights never turn a stone)
                    w.hand(a, eight);
                    check(!w.lifted(eight) && PuzzlePieceBlock.held(w.r.level, a) == null && w.stone(eight), "a hand on the lifted 8 did not set it back down");
                    a.setShiftKeyDown(true);
                    w.hand(a, eight);
                    w.hand(a, eight);
                    a.setShiftKeyDown(false);
                    check(!w.lifted(eight) && h.getBlockState(eight).getValue(PuzzlePieceBlock.TURN) == 0 && !h.getBlockState(eight).getValue(PuzzlePieceBlock.FLIPPED),
                            "a sneaking hand turned a stone or left it lifted");
                    // lifted, then a hand on the free sill spot: set there in an arc, with all it carries
                    w.hand(a, eight);
                    w.setAt(a, free);
                    check(w.stone(free) && !w.stone(eight) && w.weight(free) == 8 && !w.lifted(free) && w.moving(free), "the 8 did not move to the free spot");
                    check(w.r.abs(eight).equals(w.be(free).home()) && w.be(free).roll() == TurningPlinthBlockEntity.rollOf(w.r.seed()), "the 8 lost its home or roll in the move");
                    PuzzlePieceBlockEntity moved = w.be(free);
                    check(moved.fromX() == -1 && moved.fromY() == 0 && moved.fromZ() == 0 && moved.arcAt(w.r.level.getGameTime()) == 0, "the arc does not start at the old spot");
                    check(PuzzlePieceBlock.held(w.r.level, a) == null, "the move left the 8 held");
                    // a hand while it moves does nothing; the 5 is still held by the other player
                    w.hand(a, free);
                    check(!w.lifted(free) && w.lifted(five), "a hand on the moving 8 lifted it, or the 5 was set down");
                    // decoration: a piece the copy did not register and one outside every copy
                    check(w.hand(a, loose).consumesAction() && w.hand(a, outside).consumesAction() && !w.lifted(loose) && !w.lifted(outside), "a loose piece was lifted");
                    check(w.r.index.copiesAt(w.r.abs(outside)).isEmpty(), "the piece outside lies in a copy");
                    w.intact(7, new int[]{1, 2, 3, 5, 8, 1, 1}, "after the first move");
                })
                .thenExecuteAfter(PuzzlePieceBlock.MOVE_TICKS - 2, () -> {
                    w.hand(a, free);
                    check(!w.lifted(free), "a hand just before the arc ended lifted the 8");
                })
                .thenExecuteAfter(3, () -> {
                    check(!w.moving(free), "the arc did not end in 0.6 s");
                    // and back home: lifted, set on its own spot
                    w.hand(a, free);
                    w.setAt(a, eight);
                    check(w.stone(eight) && w.weight(eight) == 8 && !w.stone(free), "the 8 did not go back");
                    w.setAt(b, free);
                    check(w.stone(free) && w.weight(free) == 5 && !w.stone(five), "the adventure player could not set the 5");
                    w.intact(7, new int[]{1, 2, 3, 5, 8, 1, 1}, "after the second moves");
                    w.finish();
                })
                .thenSucceed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 320)
    public void a_lift_ends_after_ten_seconds_eight_blocks_away_or_when_its_player_dies_logs_out_leaves_the_world_or_turns_creative(GameTestHelper h) {
        Weights w = new Weights(h, false);
        BossAltarGameTests.Listening stays = w.player(GameType.SURVIVAL), far = w.player(GameType.SURVIVAL), dies = w.player(GameType.SURVIVAL),
                leaves = w.player(GameType.SURVIVAL), creative = w.player(GameType.SURVIVAL), travels = w.player(GameType.SURVIVAL);
        long[] liftedAt = new long[1];
        h.startSequence()
                .thenExecuteAfter(3, () -> {
                    BossAltarGameTests.Listening[] who = {stays, far, dies, leaves, creative};
                    for (int i = 0; i < 5; i++) {
                        w.hand(who[i], w.sill[i]);
                        check(w.lifted(w.sill[i]), "player " + i + " could not lift the stone at " + w.sill[i]);
                    }
                    liftedAt[0] = w.r.level.getGameTime();
                    // 7.5 blocks from its stone keeps the lift; 8.5 ends it
                    BlockPos s0 = w.sill[0], s1 = w.sill[1];
                    w.stand(stays, s0.getX() + 0.5 + 7.5, s0.getZ() + 0.5);
                    w.stand(far, s1.getX() + 0.5 + 8.5, s1.getZ() + 0.5);
                    dies.setHealth(0);
                    leaves.remove(Entity.RemovalReason.UNLOADED_WITH_PLAYER);
                    creative.setGameMode(GameType.CREATIVE);
                })
                .thenExecuteAfter(2, () -> {
                    check(w.lifted(w.sill[0]), "a lift ended with its player 7.5 blocks away");
                    check(!w.lifted(w.sill[1]), "a lift lasted with its player 8.5 blocks away");
                    check(!w.lifted(w.sill[2]), "a lift lasted after its player died");
                    check(!w.lifted(w.sill[3]), "a lift lasted after its player logged out");
                    check(!w.lifted(w.sill[4]), "a lift lasted after its player turned creative");
                    check(PuzzlePieceBlock.held(w.r.level, far) == null, "a player still holds a lift that ended");
                    // another world
                    w.hand(travels, w.sill[1]);
                    check(w.lifted(w.sill[1]), "the traveller could not lift the 2");
                    travels.setServerLevel(w.r.level.getServer().getLevel(Level.NETHER));
                })
                .thenExecuteAfter(2, () -> {
                    check(!w.lifted(w.sill[1]), "a lift lasted after its player left for another world");
                    w.intact(5, STONES, "after the lifts ended");
                })
                .thenExecuteAfter(PuzzlePieceBlock.LIFT_FOR_TICKS - 7, () -> {
                    check(w.r.level.getGameTime() < liftedAt[0] + PuzzlePieceBlock.LIFT_FOR_TICKS && w.lifted(w.sill[0]), "a lift ended before 10 s");
                })
                .thenExecuteAfter(5, () -> {
                    check(w.r.level.getGameTime() > liftedAt[0] + PuzzlePieceBlock.LIFT_FOR_TICKS && !w.lifted(w.sill[0]), "a lift lasted past 10 s (at "
                            + (w.r.level.getGameTime() - liftedAt[0]) + " ticks)");
                    check(PuzzlePieceBlock.held(w.r.level, stays) == null, "the player still holds a lift that ended at 10 s");
                    // and it may be lifted again
                    w.hand(stays, w.sill[0]);
                    check(w.lifted(w.sill[0]), "a stone whose lift ended at 10 s could not be lifted again");
                })
                .thenExecuteAfter(1, () -> {
                    w.intact(5, STONES, "at the end");
                    w.finish();
                })
                .thenSucceed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 200)
    public void a_piece_goes_only_to_a_free_spot_of_its_own_puzzle_and_a_blocked_spot_refuses_while_fluids_and_snow_are_cleared(GameTestHelper h) {
        Weights w = new Weights(h, false);
        BossAltarGameTests.Listening a = w.player(GameType.SURVIVAL);
        BlockPos one = w.sill[0], two = w.sill[1], unregistered = new BlockPos(15, 2, 4);
        h.startSequence()
                .thenExecuteAfter(3, () -> {
                    w.hand(a, one);
                    check(w.lifted(one), "the 1 was not lifted");
                    // a spot no copy registered: the hand goes on as anywhere, the stone stays lifted where it is
                    w.setAt(a, unregistered);
                    check(w.lifted(one) && !w.stone(unregistered), "the 1 went to a spot outside the puzzle");
                    // a spot something fills (cobblestone, a chest): "blocked", nothing moved, nothing cleared
                    h.setBlock(w.pan[0], Blocks.COBBLESTONE);
                    h.setBlock(w.pan[3], Blocks.CHEST);
                    w.hand(a, w.pan[0]);
                    check(a.lastKey().equals(PIECE + "blocked") && w.lifted(one) && h.getBlockState(w.pan[0]).is(Blocks.COBBLESTONE), "a filled spot took the 1: " + a.lastKey());
                    a.said.clear();
                    w.setAt(a, w.pan[3]);
                    check(w.lifted(one) && h.getBlockState(w.pan[3]).is(Blocks.CHEST), "a spot with a chest took the 1");
                    // water: the spot is free, the stone is set there and the water is gone
                    h.setBlock(w.pan[1], Blocks.WATER);
                    w.setAt(a, w.pan[1]);
                    check(w.stone(w.pan[1]) && w.weight(w.pan[1]) == 1 && !w.stone(one), "the 1 was not set in the water");
                    check(h.getBlockState(w.pan[1]).getFluidState().isEmpty(), "the water stayed in the stone's spot");
                })
                .thenExecuteAfter(REST, () -> {
                    // snow: cleared the same way
                    h.setBlock(w.pan[2], Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, 2));
                    w.hand(a, two);
                    w.setAt(a, w.pan[2]);
                    check(w.stone(w.pan[2]) && w.weight(w.pan[2]) == 2 && !h.getBlockState(w.pan[2]).is(Blocks.SNOW), "the 2 was not set on the snow");
                    // a spot of the room left empty: the placement guard keeps it (no survival block, no ghost)
                    check(w.r.index.isProtected(w.r.abs(one)) && h.getBlockState(one).isAir(), "the 1's old spot is not an empty protected spot");
                    w.intact(5, STONES, "after the sets");
                })
                .thenExecuteAfter(REST, () -> {
                    check(w.r.index.isSealed(w.r.copy.id()), "3 on the pan solved the puzzle");
                    h.setBlock(w.pan[0], Blocks.AIR);
                    h.setBlock(w.pan[3], Blocks.AIR);
                    w.finish();
                })
                .thenSucceed();
    }

    // ---- never an item -----------------------------------------------------------------------------------------------

    @GameTest(template = EMPTY, timeoutTicks = 300)
    public void a_piece_is_never_an_item_and_the_copy_keeps_its_pieces_and_weights_through_every_path(GameTestHelper h) {
        Weights w = new Weights(h, false);
        BossAltarGameTests.Listening a = w.player(GameType.SURVIVAL), b = w.player(GameType.SURVIVAL);
        ServerPlayer staff = MockPlayers.serverPlayer(h, GameType.CREATIVE);
        w.players.add(staff);
        w.stand(staff, 9.5, 7.5);
        h.startSequence()
                .thenExecuteAfter(3, () -> {
                    w.intact(5, STONES, "at the start");
                    // a held button: twenty hands in one tick on one stone (lift, set down, ...)
                    for (int i = 0; i < 20; i++) w.hand(a, w.sill[0]);
                    check(!w.lifted(w.sill[0]), "twenty hands left the 1 lifted");
                    w.intact(5, STONES, "after twenty hands");
                    // two players set their stones on the same free spot in the same tick: one goes, the other stays held
                    w.hand(a, w.sill[0]);
                    w.hand(b, w.sill[1]);
                    w.setAt(a, w.pan[0]);
                    w.setAt(b, w.pan[0]);
                    check(w.stone(w.pan[0]) && w.weight(w.pan[0]) == 1 && w.lifted(w.sill[1]) && !w.stone(w.sill[0]), "the race for one spot went wrong");
                    w.intact(5, STONES, "after the race");
                    // b's stone on another spot; then a stone is moved and the boss returns mid-arc, with a stone lifted
                    w.setAt(b, w.pan[1]);
                    w.hand(a, w.sill[2]);
                    w.setAt(a, w.pan[2]);
                    w.hand(b, w.sill[3]);
                    CopySeals.bossReturned(w.r.level, w.r.copy.id());
                    w.intact(5, STONES, "the return mid-arc");
                    for (int i = 0; i < 5; i++) check(w.stone(w.sill[i]) && w.weight(w.sill[i]) == STONES[i], "the return left the stone " + STONES[i] + " away from home");
                    check(PuzzlePieceBlock.held(w.r.level, b) == null && !w.lifted(w.sill[3]), "the return left a stone held");
                })
                .thenExecuteAfter(REST, () -> {
                    w.intact(5, STONES, "after the return's arcs");
                    // the catch-up path: every stone behind the roll (a fresh copy's), and one away from home
                    w.hand(a, w.sill[4]);
                    w.setAt(a, w.sill[5]);
                })
                .thenExecuteAfter(REST, () -> {
                    CompoundTag behind = new CompoundTag();
                    behind.putInt("roll", 7);
                    for (BlockPos p : w.everyPiece()) w.be(p).load(behind);
                    PuzzlePieceBlock.lift(w.r.level, w.r.abs(w.sill[0]), a);
                })
                .thenExecuteAfter(PuzzlePieceBlockEntity.CATCH_UP_TICKS + 2, () -> {
                    w.intact(5, STONES, "after the catch-up");
                    check(w.stone(w.sill[4]) && w.weight(w.sill[4]) == 8, "the catch-up did not bring the 8 home");
                    check(!w.lifted(w.sill[0]), "the catch-up left a stone lifted");
                    // staff break a stone in creative: it is gone, and no inventory or floor gains it
                    check(staff.gameMode.destroyBlock(w.r.abs(w.sill[2])), "a creative player could not break a stone");
                    check(!w.stone(w.sill[2]), "the broken stone is still there");
                    w.intact(4, new int[]{1, 2, 5, 8}, "after the creative break");
                    h.setBlock(w.sill[2], piece(DungeonBlocks.PUZZLE_PIECE.get(), Kind.WEIGHT));
                    PuzzlePieceBlock.setData(w.r.level, w.r.abs(w.sill[2]), 3, 0, 0);
                })
                .thenExecuteAfter(2, () -> {
                    w.intact(5, STONES, "at the end");
                    w.finish();
                })
                .thenSucceed();
    }

    // ---- the counterweights ------------------------------------------------------------------------------------------

    @GameTest(template = EMPTY, timeoutTicks = 400)
    public void the_counterweights_light_the_pan_and_solve_only_when_it_holds_the_gates_weight(GameTestHelper h) {
        Weights w = new Weights(h, false);
        BossAltarGameTests.Listening a = w.player(GameType.SURVIVAL);
        int t = w.target();
        check(t >= 6 && t <= 17, "the gate's weight is " + t + ", not 6 to 17 (D279)");
        // an answer of at most four stones
        int answer = 0;
        for (int m = 1; m < 32 && answer == 0; m++) {
            int sum = 0;
            for (int i = 0; i < 5; i++) if ((m >> i & 1) != 0) sum += STONES[i];
            if (sum == t && Integer.bitCount(m) <= 4) answer = m;
        }
        check(answer != 0, "no four stones weigh the gate's " + t);
        // the plan: the four heaviest onto the pan (too heavy at the end), then off what the answer lacks, then on what it needs
        List<int[]> moves = new ArrayList<>(); // {weight, to: 0..5 sill, 6..9 pan}
        for (int i = 1; i < 5; i++) moves.add(new int[]{STONES[i], 6 + (i - 1)});
        int[] at = {0, 6, 7, 8, 9}; // where each stone stands after the first four moves
        Set<Integer> taken = new HashSet<>(List.of(6, 7, 8, 9));
        List<Integer> freeSill = new ArrayList<>(List.of(1, 2, 3, 4, 5));
        for (int i = 1; i < 5; i++) {
            if ((answer >> i & 1) == 0) {
                int to = freeSill.remove(0);
                moves.add(new int[]{STONES[i], to});
                taken.remove(at[i]);
                at[i] = to;
            }
        }
        for (int i = 0; i < 5; i++) {
            if ((answer >> i & 1) != 0 && at[i] < 6) {
                int to = 6;
                while (taken.contains(to)) to++;
                taken.add(to);
                moves.add(new int[]{STONES[i], to});
                at[i] = to;
            }
        }
        List<BlockPos> spots = w.spots();
        boolean[] solved = {false};
        int finalT = t;
        GameTestSequence seq = h.startSequence().thenExecuteAfter(3, () -> {
            check(w.r.index.isSealed(w.r.copy.id()), "the copy is not sealed at the start");
            shows(w, finalT, false, "at the start");
        });
        for (int[] mv : moves) {
            seq = seq.thenExecuteAfter(REST, () -> {
                if (solved[0]) return;
                int sum = w.onPan();
                if (sum == finalT) {
                    check(w.r.index.seal(w.r.copy.id()).puzzleSolved(), "the pan holds the gate's " + finalT + " at rest and the puzzle is not solved");
                    solved[0] = true;
                    return;
                }
                check(w.r.index.isSealed(w.r.copy.id()), "the pan holding " + sum + " solved the gate's " + finalT);
                shows(w, finalT, false, "at rest with " + sum + " on the pan");
                BlockPos from = w.find(mv[0]), to = spots.get(mv[1]);
                w.hand(a, from);
                w.setAt(a, to);
                check(w.stone(to) && w.weight(to) == mv[0] && w.moving(to), "the " + mv[0] + " did not move to " + to);
                // while it moves its pan tile is dark and nothing solves, even at the gate's weight
                if (mv[1] >= 6) check(w.tile(to.below()) == MarkedTileBlock.Light.DIM, "a pan tile lit under a moving stone");
                check(w.r.index.isSealed(w.r.copy.id()), "the puzzle solved while a stone was still in its arc");
            });
        }
        seq.thenExecuteAfter(REST, () -> {
                    check(w.onPan() == finalT, "the plan did not bring the pan to " + finalT);
                    CopySeal seal = w.r.index.seal(w.r.copy.id());
                    check(seal.puzzleSolved() && seal.bossAlive() && !w.r.index.isSealed(w.r.copy.id()), "the pan at the gate's weight did not solve: " + seal);
                    shows(w, finalT, true, "solved");
                    // solved: every hand hears that the pan holds the weight, and nothing lifts
                    BlockPos s = w.find(STONES[0]) != null ? w.find(STONES[0]) : w.find(STONES[1]);
                    w.hand(a, s);
                    check(a.lastKey().equals(PIECE + "held") && !w.lifted(s), "a hand after the solve was " + a.lastKey());
                    w.finish();
                })
                .thenSucceed();
    }

    /** The pan's tiles lit under its stones at rest (red while too heavy, gold once solved), the gate's first {@code t} tiles pale (gold). */
    static void shows(Weights w, int t, boolean solved, String when) {
        boolean over = w.onPan() > t;
        for (BlockPos p : w.pan) {
            MarkedTileBlock.Light want = !w.stone(p) ? MarkedTileBlock.Light.DIM : solved ? MarkedTileBlock.Light.SOLVED : over ? MarkedTileBlock.Light.WRONG : MarkedTileBlock.Light.LIT;
            check(w.tile(p.below()) == want, when + ": the pan tile under " + p + " is " + w.tile(p.below()) + ", not " + want);
        }
        for (int k = 0; k < w.gate.length; k++) {
            MarkedTileBlock.Light want = k >= t ? MarkedTileBlock.Light.DIM : solved ? MarkedTileBlock.Light.SOLVED : MarkedTileBlock.Light.HALF;
            check(w.tile(w.gate[k]) == want, when + ": gate tile " + k + " is " + w.tile(w.gate[k]) + ", not " + want);
        }
    }

    @GameTest(template = EMPTY)
    public void the_gates_weight_rolls_from_six_to_seventeen_with_at_most_the_pans_stones(GameTestHelper h) {
        check(Counterweights.MIN_TARGET == 6 && Counterweights.MAX_TARGET == 17, "the gate's weights are " + Counterweights.MIN_TARGET + " to " + Counterweights.MAX_TARGET + " (D279: 6 to 17)");
        boolean[] seen = new boolean[18];
        for (long seed = 0; seed < 2000; seed++) {
            long s = seed * 0x9E3779B97F4A7C15L + 11;
            int t = Counterweights.target(s, STONES, 4);
            seen[Math.max(0, Math.min(17, t))] = true;
            check(t >= 6 && t <= 17, "seed " + s + ": the gate's weight is " + t);
            boolean way = false;
            for (int m = 1; m < 32; m++) {
                int sum = 0;
                for (int i = 0; i < 5; i++) if ((m >> i & 1) != 0) sum += STONES[i];
                way |= sum == t && Integer.bitCount(m) <= 4;
            }
            check(way, "seed " + s + ": no four stones weigh " + t);
            check(t == Counterweights.target(s, new int[]{8, 3, 1, 5, 2}, 4) && t == Counterweights.target(s, STONES, 4), "seed " + s + ": the weight depends on the stones' order or is not the same twice");
            // a pan of two: at most two stones
            int t2 = Counterweights.target(s, STONES, 2);
            boolean two = false;
            for (int i = 0; i < 5; i++) for (int j = i; j < 5; j++) two |= (i == j ? STONES[i] : STONES[i] + STONES[j]) == t2;
            check(t2 >= 6 && t2 <= 17 && two, "seed " + s + ": a pan of two weighs " + t2);
        }
        int kinds = 0;
        for (int v = 6; v <= 17; v++) if (seen[v]) kinds++;
        check(kinds >= 10, "the gate's weight takes only " + kinds + " values");
        check(Counterweights.target(1L, new int[0], 4) == 0 && Counterweights.target(1L, STONES, 0) == 0 && Counterweights.target(1L, new int[]{1, 2}, 4) == 0,
                "a room with no way still rolled a weight");
        h.succeed();
    }

    // ---- the return --------------------------------------------------------------------------------------------------

    @GameTest(template = EMPTY, timeoutTicks = 400)
    public void the_return_sends_every_piece_home_at_once_ends_the_lifts_and_a_start_on_the_pan_never_solves_before_a_hand(GameTestHelper h) {
        Weights w = new Weights(h, false);
        BossAltarGameTests.Listening a = w.player(GameType.SURVIVAL), b = w.player(GameType.SURVIVAL);
        int[] answer = new int[1];
        h.startSequence()
                .thenExecuteAfter(3, () -> {
                    // a roll whose weight none of this test's pans hold (5, 8), so no hand here solves it
                    for (int k = 0; k < 64 && (w.target() == 5 || w.target() == 8); k++) CopySeals.bossReturned(w.r.level, w.r.copy.id());
                    check(w.target() != 5 && w.target() != 8, "no roll away from 5 and 8");
                    w.hand(a, w.sill[4]);
                    w.setAt(a, w.pan[0]);
                })
                .thenExecuteAfter(REST, () -> {
                    w.hand(a, w.sill[0]);
                    w.setAt(a, w.sill[4]);
                })
                .thenExecuteAfter(REST, () -> {
                    // the 1 on the 8's home and the 8 on the 1's: a swap
                    w.hand(a, w.pan[0]);
                    w.setAt(a, w.sill[0]);
                    w.hand(b, w.sill[3]);
                    w.setAt(b, w.pan[1]);
                })
                .thenExecuteAfter(REST, () -> {
                    w.hand(a, w.sill[2]);
                    w.setAt(a, w.pan[2]);
                })
                .thenExecuteAfter(REST, () -> {
                    // cobblestone on the 3's home, a chest on the free spot, the 2 held
                    h.setBlock(w.sill[2], Blocks.COBBLESTONE);
                    h.setBlock(w.sill[5], Blocks.CHEST);
                    w.hand(b, w.sill[1]);
                    check(w.lifted(w.sill[1]) && w.weight(w.sill[0]) == 8 && w.weight(w.sill[4]) == 1 && w.weight(w.pan[1]) == 5 && w.weight(w.pan[2]) == 3,
                            "the stones are not where the test set them");
                    check(w.r.index.isSealed(w.r.copy.id()), "the pan holding 8 solved a gate of " + w.target());
                    long before = w.r.seed();
                    CopySeals.bossReturned(w.r.level, w.r.copy.id());
                    check(w.r.seed() != before, "the return did not roll");
                    for (int i = 0; i < 5; i++) {
                        check(w.stone(w.sill[i]) && w.weight(w.sill[i]) == STONES[i], "after the return the " + STONES[i] + " is not home at " + w.sill[i]);
                        check(w.be(w.sill[i]).roll() == TurningPlinthBlockEntity.rollOf(w.r.seed()), "the " + STONES[i] + " does not know the new roll");
                    }
                    for (BlockPos p : w.pan) check(!w.stone(p), "a stone stayed on the pan at " + p);
                    check(w.moving(w.sill[0]) && w.moving(w.sill[4]) && w.moving(w.sill[2]) && !w.moving(w.sill[1]), "the stones sent home do not arc, or one at home does");
                    check(!w.lifted(w.sill[1]) && PuzzlePieceBlock.held(w.r.level, b) == null, "the return left the 2 held");
                    check(h.getBlockState(w.sill[5]).is(Blocks.CHEST), "the return took the chest from a spot no stone calls home");
                    check(!w.r.index.seal(w.r.copy.id()).puzzleSolved() && w.r.index.isSealed(w.r.copy.id()), "the return left the puzzle solved");
                    w.intact(5, STONES, "after the return");
                    h.setBlock(w.sill[5], Blocks.AIR);
                })
                .thenExecuteAfter(REST, () -> {
                    shows(w, w.target(), false, "at rest after the return");
                    // the new weight set on the pan with no hand (a start the return could not check): never solves
                    int t = w.target();
                    for (int m = 1; m < 32 && answer[0] == 0; m++) {
                        int sum = 0;
                        for (int i = 0; i < 5; i++) if ((m >> i & 1) != 0) sum += STONES[i];
                        if (sum == t && Integer.bitCount(m) <= 4 && Integer.bitCount(m) < 5) answer[0] = m;
                    }
                    int k = 0;
                    for (int i = 0; i < 5; i++) {
                        if ((answer[0] >> i & 1) != 0) check(PuzzlePieceBlock.move(w.r.level, w.r.abs(w.sill[i]), w.r.abs(w.pan[k++])), "the rule's move refused");
                    }
                })
                .thenExecuteAfter(REST, () -> {
                    check(w.onPan() == w.target() && w.r.index.isSealed(w.r.copy.id()), "the gate's weight on the pan with no hand since the roll solved the puzzle");
                    // then a hand sets a stone (one the answer leaves on the sill) and the pan at rest solves
                    int i = 0;
                    while ((answer[0] >> i & 1) != 0) i++;
                    w.hand(a, w.sill[i]);
                    w.setAt(a, w.sill[5]);
                })
                .thenExecuteAfter(REST, () -> {
                    check(w.r.index.seal(w.r.copy.id()).puzzleSolved(), "a hand's set with the gate's weight on the pan did not solve");
                    w.intact(5, STONES, "at the end");
                    w.finish();
                })
                .thenSucceed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 200, batch = "dbl_piece_far")
    public void a_room_not_all_loaded_is_left_alone_and_nothing_loads_its_chunks(GameTestHelper h) {
        // a spot of the room far to the west, in land that is not loaded (its own batch: nothing runs beside it)
        BlockPos far = h.absolutePos(new BlockPos(5, 2, 5)).offset(-480, 0, 0);
        int fx = far.getX() >> 4, fz = far.getZ() >> 4;
        check(!h.getLevel().hasChunk(fx, fz), "the far chunk was already loaded; the test proves nothing");
        BoundingBox wide = new BoundingBox(far.getX() - 1, h.absolutePos(BlockPos.ZERO).getY(), h.absolutePos(BlockPos.ZERO).getZ(),
                h.absolutePos(new BlockPos(23, 9, 23)).getX(), h.absolutePos(new BlockPos(23, 9, 23)).getY(), h.absolutePos(new BlockPos(23, 9, 23)).getZ());
        Weights w = new Weights(h, false, wide, far);
        BossAltarGameTests.Listening a = w.player(GameType.SURVIVAL);
        h.startSequence()
                .thenExecuteAfter(PuzzlePieceBlockEntity.CATCH_UP_TICKS + 2, () -> {
                    for (BlockPos p : w.pan) check(w.tile(p.below()) == MarkedTileBlock.Light.DIM, "a pan tile of a room not all loaded was lit");
                    for (BlockPos g : w.gate) check(w.tile(g) == MarkedTileBlock.Light.DIM, "the gate of a room not all loaded was lit");
                    for (int i = 0; i < 5; i++) check(w.be(w.sill[i]).roll() == 0 && w.be(w.sill[i]).home() == null, "a stone of a room not all loaded was set for a roll");
                    w.hand(a, w.sill[0]);
                    check(!w.lifted(w.sill[0]), "a stone of a room not all loaded was lifted");
                    check(PuzzlePieceBlock.move(w.r.level, w.r.abs(w.sill[4]), w.r.abs(w.pan[0])), "the rule's move refused");
                    CopySeals.bossReturned(w.r.level, w.r.copy.id());
                    check(w.stone(w.pan[0]) && !w.stone(w.sill[4]), "the return moved a stone of a room not all loaded");
                    check(!w.r.level.hasChunk(fx, fz), "the return loaded the far chunk");
                })
                .thenExecuteAfter(PuzzlePieceBlockEntity.CATCH_UP_TICKS * 2, () -> {
                    check(w.stone(w.pan[0]) && w.be(w.pan[0]).roll() == 0, "a stone of a room not all loaded caught up");
                    check(!w.r.level.hasChunk(fx, fz), "the far chunk was loaded");
                    w.intact(5, STONES, "at the end");
                    w.finish();
                })
                .thenSucceed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 200)
    public void a_piece_loaded_after_the_return_away_from_home_brings_the_room_home_and_one_set_for_the_roll_stays(GameTestHelper h) {
        Weights w = new Weights(h, false);
        h.startSequence()
                .thenExecuteAfter(3, () -> {
                    // the 5 comes back from a chunk saved before the return: on the pan, its home the sill, its roll an old one
                    long seed = w.r.seed();
                    h.setBlock(w.sill[3], Blocks.AIR);
                    h.setBlock(w.pan[0], piece(DungeonBlocks.PUZZLE_PIECE.get(), Kind.WEIGHT));
                    CompoundTag old = new CompoundTag();
                    old.putInt("weight", 5);
                    old.put("home", NbtUtils.writeBlockPos(w.r.abs(w.sill[3])));
                    old.putInt("roll", TurningPlinthBlockEntity.rollOf(seed + 1));
                    w.be(w.pan[0]).load(old);
                    // the 1 comes back moved by a hand in this roll: on the free sill spot, its roll the present one
                    h.setBlock(w.sill[0], Blocks.AIR);
                    h.setBlock(w.sill[5], piece(DungeonBlocks.PUZZLE_PIECE.get(), Kind.WEIGHT));
                    CompoundTag now = new CompoundTag();
                    now.putInt("weight", 1);
                    now.put("home", NbtUtils.writeBlockPos(w.r.abs(w.sill[0])));
                    now.putInt("roll", TurningPlinthBlockEntity.rollOf(seed));
                    w.be(w.sill[5]).load(now);
                    check(w.stone(w.pan[0]) && w.weight(w.pan[0]) == 5 && w.stone(w.sill[5]) && w.weight(w.sill[5]) == 1, "the test's stones are not set");
                })
                .thenExecuteAfter(PuzzlePieceBlockEntity.CATCH_UP_TICKS + 2, () -> {
                    // the 5 behind the roll: the whole room went home (the 1 too: a room is sent home together)
                    check(w.stone(w.sill[3]) && w.weight(w.sill[3]) == 5 && !w.stone(w.pan[0]), "the 5 loaded later did not go home");
                    check(w.stone(w.sill[0]) && w.weight(w.sill[0]) == 1, "the room was not sent home together");
                    for (int i = 0; i < 5; i++) check(w.be(w.sill[i]).roll() == TurningPlinthBlockEntity.rollOf(w.r.seed()), "a stone does not know the roll after the catch-up");
                    w.intact(5, STONES, "after the catch-up");
                })
                .thenExecuteAfter(REST, () -> {
                    // now the 1 is moved off home in this roll (its roll the present one) and stays there
                    check(PuzzlePieceBlock.move(w.r.level, w.r.abs(w.sill[0]), w.r.abs(w.sill[5])), "the rule's move refused");
                })
                .thenExecuteAfter(PuzzlePieceBlockEntity.CATCH_UP_TICKS * 2, () -> {
                    check(w.stone(w.sill[5]) && w.weight(w.sill[5]) == 1 && !w.stone(w.sill[0]), "a stone set for the roll was sent home");
                    w.finish();
                })
                .thenSucceed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 100)
    public void an_arena_copys_pieces_stand_still(GameTestHelper h) {
        Weights w = new Weights(h, true);
        BossAltarGameTests.Listening a = w.player(GameType.SURVIVAL);
        h.setBlock(w.sill[5], piece(DungeonBlocks.PUZZLE_PIECE.get(), Kind.SHARD).setValue(PuzzlePieceBlock.LIFTED, true));
        h.startSequence()
                .thenExecuteAfter(3, () -> {
                    check(!w.lifted(w.sill[5]), "a piece loaded lifted with no one holding it stayed lifted");
                    check(w.hand(a, w.sill[0]).consumesAction() && !w.lifted(w.sill[0]), "a hand lifted an arena stone");
                    check(PuzzlePieceBlock.move(w.r.level, w.r.abs(w.sill[4]), w.r.abs(w.pan[0])), "the rule's move refused");
                    CopySeals.bossReturned(w.r.level, w.r.copy.id());
                    check(w.stone(w.pan[0]), "the return moved an arena stone");
                    for (int i = 0; i < 4; i++) check(w.be(w.sill[i]).roll() == 0 && w.be(w.sill[i]).home() == null, "an arena stone took a roll or a home");
                    for (BlockPos p : w.pan) check(w.tile(p.below()) == MarkedTileBlock.Light.DIM, "an arena pan tile lit");
                    w.finish();
                })
                .thenSucceed();
    }

    // ---- never broken or moved, set only by staff --------------------------------------------------------------------

    @GameTest(template = EMPTY, timeoutTicks = 200)
    public void a_piece_drops_nothing_and_no_survival_player_blast_creature_piston_create_or_water_breaks_or_moves_it(GameTestHelper h) throws ReflectiveOperationException {
        BlockPos registered = new BlockPos(6, 2, 6), loose = new BlockPos(16, 2, 16), broken = new BlockPos(12, 2, 2), wet = new BlockPos(9, 2, 12);
        TurningPlinthGameTests.Room r = new TurningPlinthGameTests.Room(h, Counterweights.ID, false, registered);
        h.setBlock(registered, piece(DungeonBlocks.PUZZLE_PIECE.get(), Kind.WEIGHT));
        h.setBlock(loose, piece(DungeonBlocks.BLACKSTONE_PUZZLE_PIECE.get(), Kind.MOULD));
        h.setBlock(broken, piece(DungeonBlocks.BASALT_PUZZLE_PIECE.get(), Kind.CAST));
        h.setBlock(wet, piece(DungeonBlocks.END_STONE_PUZZLE_PIECE.get(), Kind.CUT));
        h.setBlock(wet.east(), Blocks.WATER);
        ServerLevel level = r.level;
        BlockPos origin = r.abs(BlockPos.ZERO);
        ItemStack[] tools = {ItemStack.EMPTY, new ItemStack(Items.NETHERITE_PICKAXE), TrapBaseGameTests.tool(Items.NETHERITE_PICKAXE, Enchantments.SILK_TOUCH, 1),
                TrapBaseGameTests.tool(Items.DIAMOND_PICKAXE, Enchantments.BLOCK_FORTUNE, 3), TrapBaseGameTests.tool(Items.NETHERITE_AXE, Enchantments.SILK_TOUCH, 1)};
        Method breakable = Class.forName("com.simibubi.create.content.kinetics.base.BlockBreakingKineticBlockEntity").getMethod("isBreakable", BlockState.class, float.class);
        check(DungeonBlocks.puzzlePieces().size() == 4 && DungeonBlocks.puzzlePieces().stream().map(PuzzlePieceBlock::stone).distinct().count() == 4, "not four pieces in four stones");
        for (PuzzlePieceBlock block : DungeonBlocks.puzzlePieces()) {
            check(block.getExplosionResistance() >= 3600000.0F, block + " resists blasts as " + block.getExplosionResistance());
            check(!(Boolean) breakable.invoke(null, block.defaultBlockState(), 1.5F), "Create's drills may break " + block);
            List<BlockState> states = block.getStateDefinition().getPossibleStates();
            check(states.size() == 5 * 4 * 2 * 2 * 5, block + " has " + states.size() + " states"); // kind, turn, flipped, lifted, socket (D419)
            for (BlockState s : states) {
                check(s.getDestroySpeed(level, origin) == -1.0F, s + " has hardness " + s.getDestroySpeed(level, origin));
                check(s.getPistonPushReaction() == PushReaction.BLOCK, s + " does not block pistons");
                check(s.is(TrapBlocks.CREATE_NON_MOVABLE) && s.is(DungeonBlocks.CREATE_NON_BREAKABLE), s + " is not in Create's two tags");
                check(!s.is(BlockTags.MINEABLE_WITH_PICKAXE) && !s.is(BlockTags.MINEABLE_WITH_AXE) && !s.is(BlockTags.MINEABLE_WITH_SHOVEL) && !s.is(BlockTags.MINEABLE_WITH_HOE)
                        && !s.is(TrapBlocks.TAG), s + " is in a mineable tag or the trap tag");
                int light = s.getLightEmission(level, origin);
                check(light == (s.getValue(PuzzlePieceBlock.LIFTED) ? 4 : 0), s + " gives light " + light);
                check(!s.isSignalSource() && !s.hasAnalogOutputSignal(), s + " is a signal source or has a comparator output");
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
        h.assertBlockPresent(DungeonBlocks.PUZZLE_PIECE.get(), registered);
        Pig pig = h.spawnWithNoFreeWill(EntityType.PIG, new Vec3(10.5, 2, 10.5));
        check(!h.getBlockState(loose).canEntityDestroy(level, r.abs(loose), pig), "a creature may destroy a piece");
        check(MinecraftForge.EVENT_BUS.post(new LivingDestroyBlockEvent(pig, r.abs(registered), h.getBlockState(registered))), "a creature's break of the registered piece was not cancelled");
        pig.discard();
        BlockPos stone = new BlockPos(4, 2, 18);
        h.setBlock(stone, Blocks.STONE);
        for (BlockPos p : List.of(registered, loose, stone)) {
            BlockPos at = r.abs(p.above());
            level.explode(null, at.getX() + 0.5, at.getY() + 0.5, at.getZ() + 0.5, 2.0F, Level.ExplosionInteraction.TNT);
        }
        h.assertBlockPresent(DungeonBlocks.PUZZLE_PIECE.get(), registered);
        h.assertBlockPresent(DungeonBlocks.BLACKSTONE_PUZZLE_PIECE.get(), loose);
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
        check(!Create.createSaysMovementAllowed(level, r.abs(loose)), "Create may move a piece");
        check(Create.createSaysMovementAllowed(level, r.abs(createStone)), "the control: Create may not move stone");
        // staff break a piece: nothing drops and nothing reaches their inventory
        ServerPlayer staff = MockPlayers.serverPlayer(h, GameType.CREATIVE);
        check(staff.gameMode.destroyBlock(r.abs(broken)), "a creative player could not break a piece");
        h.assertBlockNotPresent(DungeonBlocks.BASALT_PUZZLE_PIECE.get(), broken);
        check(!staff.getInventory().hasAnyMatching(PuzzlePieceGameTests::isPieceItem) && !miner.getInventory().hasAnyMatching(PuzzlePieceGameTests::isPieceItem),
                "a player's inventory gained a piece");
        long started = level.getGameTime();
        h.succeedWhen(() -> {
            check(level.getGameTime() >= started + 20, "waiting for the water and the pistons");
            h.assertBlockPresent(Blocks.STONE, control.west(2));
            h.assertBlockPresent(DungeonBlocks.BLACKSTONE_PUZZLE_PIECE.get(), loose);
            check(!h.getBlockState(pushes).getValue(PistonBaseBlock.EXTENDED), "the piston against the piece extended");
            h.assertBlockPresent(DungeonBlocks.END_STONE_PUZZLE_PIECE.get(), wet);
            check(h.getBlockState(wet).getFluidState().isEmpty() && h.getBlockState(wet.east()).getFluidState().isSource(), "the water flowed into the piece or went");
            check(r.newItems().stream().noneMatch(e -> isPieceItem(e.getItem())), "a piece's item lies in the test box");
            h.setBlock(wet.east(), Blocks.AIR);
            r.finish();
        });
    }

    @GameTest(template = EMPTY)
    public void only_a_creative_player_sets_a_piece_down_only_cut_stones_and_mould_plates_turn_and_it_has_no_recipe(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        for (int x = 0; x < 24; x++) for (int z = 0; z < 24; z++) h.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
        BlockPos floor = new BlockPos(6, 1, 6);
        ServerPlayer survivor = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        ItemStack pieces = new ItemStack(DungeonBlocks.PUZZLE_PIECE_ITEM.get(), 2);
        place(h, survivor, pieces, floor);
        check(pieces.getCount() == 2 && h.getBlockState(floor.above()).isAir(), "a survival player set a piece down");
        FakePlayer fake = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "dbl_test_piece_setter"));
        fake.setGameMode(GameType.SURVIVAL);
        place(h, fake, pieces, floor);
        check(pieces.getCount() == 2 && h.getBlockState(floor.above()).isAir(), "a fake player set a piece down");
        ServerPlayer staff = MockPlayers.serverPlayer(h, GameType.CREATIVE);
        place(h, staff, new ItemStack(DungeonBlocks.END_STONE_PUZZLE_PIECE_ITEM.get()), floor);
        BlockState s = h.getBlockState(floor.above());
        check(s.is(DungeonBlocks.END_STONE_PUZZLE_PIECE.get()) && s.getValue(PuzzlePieceBlock.KIND) == Kind.WEIGHT && s.getValue(PuzzlePieceBlock.TURN) == 0
                && !s.getValue(PuzzlePieceBlock.FLIPPED) && !s.getValue(PuzzlePieceBlock.LIFTED), "a piece set by staff is " + s);
        check(PuzzlePieceBlock.weight(level, h.absolutePos(floor.above())) == 1, "a piece set by staff weighs " + PuzzlePieceBlock.weight(level, h.absolutePos(floor.above())));
        // what it carries is kept in bounds
        BlockPos at = h.absolutePos(floor.above());
        PuzzlePieceBlock.setData(level, at, 0, 17, -1);
        PuzzlePieceBlockEntity be = (PuzzlePieceBlockEntity) level.getBlockEntity(at);
        check(be.weight() == 1 && be.glyph() == 1 && be.cells() == (1 << 25) - 1, "out-of-range data was kept: " + be.weight() + ", " + be.glyph() + ", " + be.cells());
        PuzzlePieceBlock.setData(level, at, 9, 15, 0);
        check(be.weight() == 8 && be.glyph() == 15, "a weight over 8 was kept");
        // turning: only a cut stone or a mould plate turns a quarter, only a mould plate turns over
        Kind[] kinds = Kind.values();
        for (int i = 0; i < kinds.length; i++) {
            BlockPos p = new BlockPos(3 + 3 * i, 2, 14);
            h.setBlock(p, piece(DungeonBlocks.PUZZLE_PIECE.get(), kinds[i]));
            boolean turned = PuzzlePieceBlock.turn(level, h.absolutePos(p)), flipped = PuzzlePieceBlock.flip(level, h.absolutePos(p));
            check(turned == (kinds[i] == Kind.CUT || kinds[i] == Kind.MOULD) && flipped == (kinds[i] == Kind.MOULD), kinds[i] + " turned " + turned + ", turned over " + flipped);
            BlockState t = h.getBlockState(p);
            check(t.getValue(PuzzlePieceBlock.TURN) == (turned ? 1 : 0) && t.getValue(PuzzlePieceBlock.FLIPPED) == flipped, kinds[i] + " stands as " + t);
        }
        // a structure turned turns the piece with it
        BlockState cut = piece(DungeonBlocks.PUZZLE_PIECE.get(), Kind.CUT);
        check(cut.rotate(Rotation.CLOCKWISE_90).getValue(PuzzlePieceBlock.TURN) == 1 && cut.rotate(Rotation.COUNTERCLOCKWISE_90).getValue(PuzzlePieceBlock.TURN) == 3,
                "a turned structure does not turn its pieces");
        int checked = 0;
        for (Recipe<?> recipe : level.getRecipeManager().getRecipes()) {
            checked++;
            ItemStack out = recipe.getResultItem(level.registryAccess());
            check(!isPieceItem(out), recipe.getId() + " makes " + out);
        }
        check(checked > 100, "only " + checked + " recipes were found: the recipe list was not read");
        h.succeed();
    }

    /** {@code player} uses {@code stack} on the top of the block at {@code rel}. */
    private static InteractionResult place(GameTestHelper h, ServerPlayer player, ItemStack stack, BlockPos rel) {
        BlockPos abs = h.absolutePos(rel);
        player.moveTo(abs.getX() + 0.5, abs.getY() + 1, abs.getZ() + 0.5, 0, 0);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        Vec3 hit = Vec3.atCenterOf(abs).add(0, 0.5, 0);
        return player.gameMode.useItemOn(player, h.getLevel(), stack, InteractionHand.MAIN_HAND, new BlockHitResult(hit, Direction.UP, abs, false));
    }
}
