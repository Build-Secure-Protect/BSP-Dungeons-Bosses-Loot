package com.mrgregles.bsp_dungeons_bosses_loot.gametest;

import com.mojang.authlib.GameProfile;
import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyIndex;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyParts;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.DungeonCopy;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.ProtectedSpots;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.entity.living.LivingDestroyBlockEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.CopySealGameTests.check;

/**
 * Protected spots (D211, DBL-2d1): every block of a copy's vault doors and altar, its chests and its puzzle spots refuses
 * a survival or adventure player's break (a block breaker's fake player too), explosions, pistons and creatures, while a
 * creative player still breaks it; a block beside them is not protected; nothing loads a chunk.
 */
@GameTestHolder(BspDungeonsBossesLoot.MODID)
@PrefixGameTestTemplate(false)
public class ProtectedSpotsGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;

    /** Stone at every protected spot of {@link CopySealGameTests#parts} and at each control block; returns the copy. */
    private static DungeonCopy stoneCopy(GameTestHelper h, List<BlockPos> rel) {
        for (BlockPos p : rel) h.setBlock(p, Blocks.STONE);
        return CopyIndex.get(h.getLevel()).register(CopySealGameTests.wholeBox(h), false, List.of(), null, List.of(), CopySealGameTests.parts(h, "dbl_test_none"));
    }

    // a door block, an altar block, the Legendary chest's spot, a chest's spot, a puzzle spot; and blocks beside them
    private static final List<BlockPos> GUARDED = List.of(new BlockPos(3, 2, 10), new BlockPos(11, 1, 3), new BlockPos(10, 1, 5), new BlockPos(16, 1, 14), new BlockPos(8, 2, 20));
    private static final List<BlockPos> BESIDE = List.of(new BlockPos(3, 2, 11), new BlockPos(12, 1, 3), new BlockPos(10, 1, 6), new BlockPos(15, 1, 14), new BlockPos(8, 2, 21));

    @GameTest(template = EMPTY)
    public void a_survival_player_cannot_break_a_protected_spot_but_a_creative_player_can(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        CopyIndex index = CopyIndex.get(level);
        DungeonCopy copy = stoneCopy(h, concat(GUARDED, BESIDE));
        try {
            for (GameType mode : new GameType[]{GameType.SURVIVAL, GameType.ADVENTURE}) {
                ServerPlayer player = MockPlayers.serverPlayer(h, mode);
                for (BlockPos rel : GUARDED) {
                    check(index.isProtected(h.absolutePos(rel)) && ProtectedSpots.isProtected(level, h.absolutePos(rel)), rel + " is not a protected spot");
                    player.gameMode.destroyBlock(h.absolutePos(rel));
                    check(h.getBlockState(rel).is(Blocks.STONE), "a " + mode + " player broke the protected spot " + rel);
                }
            }
            FakePlayer breaker = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "dbl_test_breaker"));
            breaker.setGameMode(GameType.SURVIVAL);
            for (BlockPos rel : GUARDED) {
                breaker.gameMode.destroyBlock(h.absolutePos(rel));
                check(h.getBlockState(rel).is(Blocks.STONE), "a block breaker's fake player broke " + rel);
            }
            ServerPlayer survivor = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
            for (BlockPos rel : BESIDE) {
                check(!index.isProtected(h.absolutePos(rel)), rel + " beside the parts is protected");
                survivor.gameMode.destroyBlock(h.absolutePos(rel));
                check(h.getBlockState(rel).isAir(), "a survival player could not break the plain block " + rel);
            }
            ServerPlayer creative = MockPlayers.serverPlayer(h, GameType.CREATIVE);
            for (BlockPos rel : GUARDED) {
                creative.gameMode.destroyBlock(h.absolutePos(rel));
                check(h.getBlockState(rel).isAir(), "a creative player could not break " + rel);
            }
        } finally {
            index.remove(copy.id());
        }
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void an_explosion_and_a_creature_leave_protected_spots_whole(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        CopyIndex index = CopyIndex.get(level);
        DungeonCopy copy = stoneCopy(h, concat(GUARDED, BESIDE));
        try {
            for (int i = 0; i < GUARDED.size(); i++) {
                BlockPos between = GUARDED.get(i);
                var mid = h.absoluteVec(net.minecraft.world.phys.Vec3.atCenterOf(between).add(BESIDE.get(i).subtract(between).getX() * 0.5,
                        BESIDE.get(i).subtract(between).getY() * 0.5, BESIDE.get(i).subtract(between).getZ() * 0.5));
                level.explode(null, mid.x, mid.y, mid.z, 4.0F, Level.ExplosionInteraction.TNT);
                check(h.getBlockState(between).is(Blocks.STONE), "an explosion broke the protected spot " + between);
                check(h.getBlockState(BESIDE.get(i)).isAir(), "the explosion did not break the plain block " + BESIDE.get(i) + " beside it (the test proves nothing)");
            }
            Pig pig = EntityType.PIG.create(level);
            for (BlockPos rel : GUARDED) {
                BlockState state = h.getBlockState(rel);
                check(MinecraftForge.EVENT_BUS.post(new LivingDestroyBlockEvent(pig, h.absolutePos(rel), state)), "a creature may break the protected spot " + rel);
            }
            check(!MinecraftForge.EVENT_BUS.post(new LivingDestroyBlockEvent(pig, h.absolutePos(new BlockPos(20, 1, 2)), Blocks.STONE.defaultBlockState())),
                    "a creature may not break a plain block");
        } finally {
            index.remove(copy.id());
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 100)
    public void a_piston_cannot_move_a_protected_spot_or_push_a_block_into_one(GameTestHelper h) {
        CopyIndex index = CopyIndex.get(h.getLevel());
        BlockState east = Blocks.PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.EAST);
        // puzzle spots: a stone in front of a piston, and the empty block a stone would be pushed into
        BlockPos pushPiston = new BlockPos(1, 1, 2), pushed = new BlockPos(2, 1, 2);
        BlockPos intoPiston = new BlockPos(1, 1, 6), intoStone = new BlockPos(2, 1, 6), intoSpot = new BlockPos(3, 1, 6);
        BlockPos controlPiston = new BlockPos(1, 1, 10), controlStone = new BlockPos(2, 1, 10);
        h.setBlock(pushPiston, east);
        h.setBlock(pushed, Blocks.STONE);
        h.setBlock(intoPiston, east);
        h.setBlock(intoStone, Blocks.STONE);
        h.setBlock(controlPiston, east);
        h.setBlock(controlStone, Blocks.STONE);
        DungeonCopy copy = index.register(CopySealGameTests.wholeBox(h), false, List.of(), null, List.of(),
                new CopyParts(List.of(), null, null, List.of(), "dbl_test_none", List.of(h.absolutePos(pushed), h.absolutePos(intoSpot))));
        h.startSequence()
                .thenExecute(() -> {
                    h.setBlock(pushPiston.west(), Blocks.REDSTONE_BLOCK);
                    h.setBlock(intoPiston.west(), Blocks.REDSTONE_BLOCK);
                    h.setBlock(controlPiston.west(), Blocks.REDSTONE_BLOCK);
                })
                .thenWaitUntil(() -> check(h.getBlockState(controlStone.east()).is(Blocks.STONE), "the control piston has not pushed yet"))
                .thenIdle(4)
                .thenExecute(() -> {
                    check(h.getBlockState(pushed).is(Blocks.STONE) && h.getBlockState(pushed.east()).isAir(), "a piston moved the protected stone");
                    check(h.getBlockState(intoStone).is(Blocks.STONE) && h.getBlockState(intoSpot).isAir(), "a piston pushed a stone into a protected spot");
                    check(!h.getBlockState(pushPiston).getValue(PistonBaseBlock.EXTENDED) && !h.getBlockState(intoPiston).getValue(PistonBaseBlock.EXTENDED), "a refused piston extended");
                    index.remove(copy.id());
                })
                .thenSucceed();
    }

    @GameTest(template = EMPTY)
    public void protected_spots_far_away_are_answered_without_loading_a_chunk_and_go_with_their_copy(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        CopyIndex index = CopyIndex.get(level);
        BlockPos far = h.absolutePos(new BlockPos(5, 2, 5)).offset(-200_000, 0, 200_000);
        check(!level.hasChunk(far.getX() >> 4, far.getZ() >> 4), "the far chunk was already loaded; the test proves nothing");
        BoundingBox box = new BoundingBox(far.getX() - 20, far.getY() - 5, far.getZ() - 20, far.getX() + 20, far.getY() + 20, far.getZ() + 20);
        DungeonCopy one = index.register(box, false, List.of(), null, List.of(), new CopyParts(List.of(), null, far, List.of(), "", List.of()));
        BoundingBox box2 = box.moved(0, 0, 100);
        DungeonCopy two = index.register(box2, false, List.of(), null, List.of(), new CopyParts(List.of(), null, far.offset(0, 0, 100), List.of(), "", List.of()));
        try {
            check(index.isProtected(far) && ProtectedSpots.isProtected(level, far) && index.legendaryChestAt(far) == one, "the far chest is not protected");
            check(index.isSealed(one.id()), "the far copy is not sealed");
            check(!level.hasChunk(far.getX() >> 4, far.getZ() >> 4), "a lookup loaded the far chunk");
            index.remove(one.id());
            check(!index.isProtected(far), "a removed copy's chest is still protected");
            check(index.isProtected(far.offset(0, 0, 100)), "removing one copy lost the other copy's spot");
        } finally {
            index.remove(one.id());
            index.remove(two.id());
        }
        h.succeed();
    }

    private static List<BlockPos> concat(List<BlockPos> a, List<BlockPos> b) {
        return java.util.stream.Stream.concat(a.stream(), b.stream()).toList();
    }
}
