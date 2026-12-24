package com.mrgregles.bsp_dungeons_bosses_loot.gametest;

import com.mojang.authlib.GameProfile;
import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.block.BossAltarBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.block.BossAltarBlockEntity;
import com.mrgregles.bsp_dungeons_bosses_loot.block.BossAltarBlockEntity.Shows;
import com.mrgregles.bsp_dungeons_bosses_loot.block.DungeonBlocks;
import com.mrgregles.bsp_dungeons_bosses_loot.compat.Create;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyIndex;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyParts;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopySeal;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopySeals;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.DungeonCopy;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.PuzzleRules;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.TrapBlocks;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.TrapNearby;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.entity.living.LivingDestroyBlockEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.CopySealGameTests.check;

/**
 * The Boss Altar and the Legendary seal (DBL-2d5; D203, D208, D209, D211 to D213, D217, D219, D223): the altar shows its
 * copy's seal (the ember burns while the boss lives, the glyphs count toward a slain boss's return, gold for a solved
 * puzzle), only with a player near and only at an altar its copy registered; the boss's return closes the seal and rolls
 * the puzzle's answer anew; a hand on it hears roughly how long, never an exact time; the Legendary chest on its step
 * refuses everyone but creative players while sealed, gives each player their loot once when open (taken into the
 * inventory, never twice, nothing dropped), and no hopper under it takes anything; sneak-breaking and blasts are
 * refused; the altar is never broken, blown up, moved or drilled, drops nothing, has no recipe, and only a creative
 * player sets one down. Arena altars stand still.
 */
@GameTestHolder(BspDungeonsBossesLoot.MODID)
@PrefixGameTestTemplate(false)
public class BossAltarGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;
    /** The altar's front middle block (relative), facing north: the front row z 8, the back row z 9, x 9 to 11; the step (the chest) at z 7. */
    private static final BlockPos MASTER = new BlockPos(10, 2, 8);
    private static final BlockPos CHEST = new BlockPos(10, 2, 7);
    /** A second altar no copy registered: decoration. */
    private static final BlockPos LOOSE = new BlockPos(18, 2, 16);

    /** A built altar with the Legendary chest on its step, and its copy, with the test's box watched as if a player were near. */
    static final class Altar {
        final GameTestHelper h;
        final ServerLevel level;
        final CopyIndex index;
        final AABB box;
        final DungeonCopy copy;
        final List<Player> players = new ArrayList<>();
        final String puzzle;
        final List<Long> resets = new ArrayList<>();
        boolean watched;

        Altar(GameTestHelper h, boolean arena, boolean watch, boolean chest) {
            this.h = h;
            this.level = h.getLevel();
            this.index = CopyIndex.get(level);
            this.box = CrumblingTilesGameTests.box(h);
            clearLeftovers();
            for (int x = 0; x < 24; x++) for (int z = 0; z < 24; z++) h.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
            build(h, DungeonBlocks.BOSS_ALTAR.get(), MASTER, Direction.NORTH);
            build(h, DungeonBlocks.END_STONE_BOSS_ALTAR.get(), LOOSE, Direction.NORTH);
            if (chest) LegendaryChestGameTests.lootrChest(h, CHEST);
            this.puzzle = "dbl_test_altar_" + UUID.randomUUID();
            PuzzleRules.register(puzzle, new com.mrgregles.bsp_dungeons_bosses_loot.puzzle.PuzzleRule() {
                @Override
                public void acted(com.mrgregles.bsp_dungeons_bosses_loot.puzzle.PuzzleAct act) {
                }

                @Override
                public void reset(ServerLevel l, DungeonCopy c, long seed) {
                    resets.add(seed);
                }
            });
            CopyParts parts = new CopyParts(List.of(), BossAltarBlock.box(h.absolutePos(MASTER), Direction.NORTH), h.absolutePos(CHEST), List.of(),
                    puzzle, List.of(h.absolutePos(new BlockPos(4, 1, 4))));
            this.copy = index.register(CopySealGameTests.wholeBox(h), arena, List.of(), null, List.of(), parts);
            if (watch) watch();
        }

        void watch() {
            TrapNearby.watchForTests(box);
            watched = true;
        }

        BlockPos abs(BlockPos rel) {
            return h.absolutePos(rel);
        }

        BossAltarBlockEntity altar(BlockPos master) {
            return (BossAltarBlockEntity) level.getBlockEntity(abs(master));
        }

        BossAltarBlockEntity altar() {
            return altar(MASTER);
        }

        boolean lit(BlockPos master) {
            return level.getBlockState(abs(master)).getValue(BossAltarBlock.LIT);
        }

        /** Whether all six blocks of the altar at {@code master} stand. */
        boolean whole(BlockPos master) {
            for (BlockPos p : BossAltarBlock.blocks(abs(master), Direction.NORTH)) {
                if (!(level.getBlockState(p).getBlock() instanceof BossAltarBlock)) return false;
            }
            return true;
        }

        <P extends Player> P add(P p, Vec3 relFeet) {
            Vec3 at = Vec3.atLowerCornerOf(abs(BlockPos.ZERO)).add(relFeet);
            p.moveTo(at.x, at.y, at.z, 0, 0);
            players.add(p);
            TrapNearby.addPlayerForTests(p, box);
            return p;
        }

        /** A hand on the block at {@code rel} from {@code player}, on its front face. */
        InteractionResult hand(Player p, BlockPos rel) {
            BlockPos a = abs(rel);
            BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(a), Direction.NORTH, a, false);
            return level.getBlockState(a).use(level, p, InteractionHand.MAIN_HAND, hit);
        }

        /**
         * Removes every creature, cart and item in the test's box: the test world keeps its entities between runs, and their
         * chunks' entities can load after the test's space was cleared.
         */
        void clearLeftovers() {
            for (Entity e : level.getEntitiesOfClass(Entity.class, box, e -> !(e instanceof Player))) e.discard();
        }

        void finish() {
            clearLeftovers();
            if (watched) TrapNearby.unwatchForTests(box);
            for (Player p : players) TrapNearby.removePlayerForTests(p);
            PuzzleRules.unregister(puzzle);
            index.remove(copy.id());
        }
    }

    /** Sets the six blocks of an altar, the master first, as a structure would. */
    static void build(GameTestHelper h, BossAltarBlock block, BlockPos master, Direction facing) {
        BlockPos abs = h.absolutePos(master);
        for (int p : new int[]{BossAltarBlock.MASTER, 4, 0, 2, 3, 5}) {
            h.getLevel().setBlock(BossAltarBlock.at(abs, facing, p), block.defaultBlockState().setValue(BossAltarBlock.FACING, facing)
                    .setValue(BossAltarBlock.PART, p).setValue(BossAltarBlock.LIT, false), Block.UPDATE_ALL);
        }
    }

    /** A server player whose action-bar lines are kept (as MockPlayers, with the line caught). */
    static final class Listening extends ServerPlayer {
        final List<Component> said = new ArrayList<>();

        Listening(GameTestHelper h, GameType mode) {
            super(h.getLevel().getServer(), h.getLevel(), new GameProfile(UUID.randomUUID(), "dbl_altar_" + Long.toString(System.nanoTime() % 1_000_000_000L, 36)));
            Connection connection = new Connection(PacketFlow.SERVERBOUND);
            new EmbeddedChannel(connection);
            this.connection = new ServerGamePacketListenerImpl(h.getLevel().getServer(), connection, this);
            setGameMode(mode);
        }

        @Override
        public void displayClientMessage(Component message, boolean actionBar) {
            said.add(message);
        }

        String lastKey() {
            if (said.isEmpty()) return "";
            return said.get(said.size() - 1).getContents() instanceof TranslatableContents t ? t.getKey() : said.get(said.size() - 1).getString();
        }
    }

    private static final String WORDS = "message.bsp_dungeons_bosses_loot.altar.";

    // ---- the seal shown --------------------------------------------------------------------------------------------

    @GameTest(template = EMPTY, timeoutTicks = 900)
    public void the_altar_shows_its_copys_seal_and_the_return_closes_it_and_rolls_the_answer(GameTestHelper h) {
        Altar a = new Altar(h, false, true, true);
        long[] t = new long[2];
        h.startSequence()
                .thenWaitUntil(() -> check(a.altar().shows() == Shows.AWAKE, "the registered altar does not show its boss awake: " + a.altar().shows()))
                .thenExecute(() -> {
                    check(a.lit(MASTER), "the ember does not burn while the boss lives");
                    check(a.altar().chestOnStep(), "the altar does not know the Legendary chest stands on its step");
                    check(a.level.getBlockState(a.abs(MASTER)).getLightEmission() == 10, "the ember gives light " + a.level.getBlockState(a.abs(MASTER)).getLightEmission());
                    check(a.altar(LOOSE).shows() == Shows.STILL && !a.lit(LOOSE), "the altar no copy registered shows something");
                    check(!a.level.getBlockState(a.abs(MASTER.west())).getValue(BossAltarBlock.LIT), "a block beside the master is lit");
                    t[0] = a.level.getGameTime();
                    check(CopySeals.bossSlain(a.level, a.copy.id(), 2400L), "slaying the boss changed nothing");
                    check(!CopySeals.bossSlain(a.level, a.copy.id(), 99999L), "a second slaying changed the seal");
                })
                .thenWaitUntil(() -> check(a.altar().shows() == Shows.SLAIN, "the altar did not show the boss slain"))
                .thenExecute(() -> {
                    long took = a.level.getGameTime() - t[0];
                    check(took <= 10 + 2, "the altar took " + took + " ticks to see the slaying, more than its 0.5 s look");
                    check(!a.lit(MASTER), "the ember still burns with the boss slain");
                    CopySeal seal = a.index.seal(a.copy.id());
                    check(seal.slainAt() == t[0] && seal.returnAt() == t[0] + 2400L, "the seal's times are " + seal.slainAt() + ", " + seal.returnAt() + " not " + t[0]);
                    check(a.altar().glyphs() == 0, "glyphs lit at once: " + a.altar().glyphs());
                    check(!a.altar().getUpdateTag().getAllKeys().stream().anyMatch(k -> k.contains("slain") || k.contains("return")), "the clients are told the boss's times: " + a.altar().getUpdateTag());
                    check(a.altar().changedAt() >= t[0], "the change was not stamped for the renderer");
                    check(a.altar(LOOSE).shows() == Shows.STILL && !a.lit(LOOSE), "the loose altar followed the copy's seal");
                    t[1] = a.index.seal(a.copy.id()).seed();
                    CopySeals.bossReturned(a.level, a.copy.id());
                    t[0] = a.level.getGameTime();
                })
                .thenWaitUntil(() -> check(a.altar().shows() == Shows.AWAKE, "the altar did not show the boss's return"))
                .thenExecute(() -> {
                    check(a.lit(MASTER), "the ember did not catch at the return");
                    long seed = a.index.seal(a.copy.id()).seed();
                    check(seed != t[1], "the return did not roll a new answer");
                    check(a.resets.equals(List.of(seed)), "the puzzle's rule was reset with " + a.resets + ", not the new seed " + seed);
                    check(a.index.isSealed(a.copy.id()), "the return did not close the seal");
                    check(a.altar().glyphs() == 0 && a.index.seal(a.copy.id()).returnAt() == CopySeal.NO_TIME, "the return kept the count or the times");
                    check(CopySeals.puzzleSolved(a.level, a.copy.id()), "solving changed nothing");
                })
                .thenWaitUntil(() -> check(a.altar().shows() == Shows.SOLVED, "the altar did not show the puzzle solved"))
                .thenExecute(() -> {
                    check(a.lit(MASTER), "the ember went out though the boss lives");
                    CopySeals.bossSlain(a.level, a.copy.id());
                })
                .thenWaitUntil(() -> check(a.altar().shows() == Shows.SLAIN, "the altar did not show the boss slain after the puzzle"))
                .thenExecute(() -> {
                    check(a.altar().glyphs() == 0 && a.index.seal(a.copy.id()).returnAt() == CopySeal.NO_TIME, "a slaying with no return time shows a count");
                    CopySeals.bossReturned(a.level, a.copy.id());
                })
                .thenWaitUntil(() -> check(a.altar().shows() == Shows.AWAKE && a.lit(MASTER), "the altar did not show the second return"))
                .thenExecute(() -> {
                    check(a.resets.size() == 2, "the second return did not reset the puzzle: " + a.resets);
                    check(a.altar(LOOSE).shows() == Shows.STILL && !a.lit(LOOSE), "the loose altar showed something");
                    // a boss due back in 160 ticks: the glyphs light one by one, all eight once it is due
                    CopySeals.bossSlain(a.level, a.copy.id(), 160L);
                })
                .thenWaitUntil(() -> check(a.altar().glyphs() >= 3 && a.altar().glyphs() <= 5, "the glyphs did not count halfway: " + a.altar().glyphs()))
                .thenWaitUntil(() -> check(a.altar().glyphs() == 8, "not all eight glyphs lit once the boss was due: " + a.altar().glyphs()))
                .thenExecute(() -> {
                    check(a.altar().shows() == Shows.SLAIN, "the altar shows " + a.altar().shows() + " with the boss due but not back");
                    a.finish();
                })
                .thenSucceed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 300)
    public void the_altar_does_nothing_with_no_player_near(GameTestHelper h) {
        Altar a = new Altar(h, false, false, true);
        CopySeals.bossSlain(a.level, a.copy.id(), 2400L);
        h.startSequence()
                .thenIdle(40)
                .thenExecute(() -> {
                    check(a.altar().shows() == Shows.STILL && !a.lit(MASTER), "the altar acted with no player within 32 blocks");
                    a.watch();
                })
                .thenWaitUntil(() -> check(a.altar().shows() == Shows.SLAIN, "the watched altar did not catch up"))
                .thenExecute(() -> check(a.altar().changedAt() == Long.MIN_VALUE / 2, "the first look after loading was drawn as a change"))
                .thenExecute(a::finish)
                .thenSucceed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 300)
    public void an_arena_copys_altar_stands_still_and_its_chest_is_open(GameTestHelper h) {
        Altar a = new Altar(h, true, true, true);
        h.startSequence()
                .thenIdle(25)
                .thenExecute(() -> {
                    check(a.altar().shows() == Shows.STILL && !a.lit(MASTER), "the arena altar shows " + a.altar().shows());
                    Listening p = a.add(new Listening(h, GameType.ADVENTURE), new Vec3(10.5, 2, 5.5));
                    check(a.hand(p, MASTER) == InteractionResult.PASS && p.said.isEmpty(), "the arena altar answered a hand");
                    LegendaryChestGameTests.use(h, p, CHEST);
                    check(LegendaryChestGameTests.itemsShown(p) > 0, "the arena copy's chest on the altar's step did not open");
                    p.closeContainer();
                    a.finish();
                })
                .thenSucceed();
    }

    // ---- the glyphs and the hand's words (D209) ----------------------------------------------------------------------

    @GameTest(template = EMPTY, timeoutTicks = 200)
    public void the_glyphs_count_toward_the_return_and_a_hand_hears_roughly_how_long(GameTestHelper h) {
        // D219's numbers, pinned: eight glyphs, the seal opening in 2 s and closing in 1.5 s, a look every 0.5 s within 32 blocks
        check(BossAltarBlockEntity.GLYPHS == 8, "glyphs " + BossAltarBlockEntity.GLYPHS);
        check(BossAltarBlockEntity.OPEN_TICKS == 40 && BossAltarBlockEntity.CLOSE_TICKS == 30, "seal times " + BossAltarBlockEntity.OPEN_TICKS + ", " + BossAltarBlockEntity.CLOSE_TICKS);
        check(BossAltarBlockEntity.CHECK_TICKS == 10 && BossAltarBlockEntity.NEAR == 32, "look " + BossAltarBlockEntity.CHECK_TICKS + " near " + BossAltarBlockEntity.NEAR);
        // the count: one more glyph for each eighth of the wait
        long s = 1000, r = 9000;
        long[][] counts = {{1000, 0}, {1999, 0}, {2000, 1}, {5000, 4}, {8999, 7}, {9000, 8}, {20000, 8}, {500, 0}};
        for (long[] c : counts) check(BossAltarBlockEntity.litGlyphs(s, r, c[0]) == c[1], "at " + c[0] + " " + BossAltarBlockEntity.litGlyphs(s, r, c[0]) + " glyphs, not " + c[1]);
        check(BossAltarBlockEntity.litGlyphs(s, CopySeal.NO_TIME, 5000) == 0 && BossAltarBlockEntity.litGlyphs(CopySeal.NO_TIME, CopySeal.NO_TIME, 5000) == 0, "glyphs lit with no return time");
        // the words: within minutes up to 10 minutes left (12,000 ticks), within the hour up to 72,000, then within hours
        long seed = 7;
        CopySeal awake = CopySeal.fresh(seed), solved = awake.solved();
        check(BossAltarBlockEntity.words(awake, 0).equals(WORDS + "awake"), "awake: " + BossAltarBlockEntity.words(awake, 0));
        check(BossAltarBlockEntity.words(solved, 0).equals(WORDS + "solved"), "solved: " + BossAltarBlockEntity.words(solved, 0));
        check(BossAltarBlockEntity.words(awake.slain(100, CopySeal.NO_TIME), 200).equals(WORDS + "sleeps"), "no return time");
        CopySeal slain = awake.slain(100, 100 + 100_000);
        long back = 100_100;
        long[][] left = {{0, 0}, {12_000, 0}, {12_001, 1}, {72_000, 1}, {72_001, 2}, {-500, 0}};
        String[] said = {"minutes", "hour", "hours"};
        for (long[] l : left) {
            String w = BossAltarBlockEntity.words(slain, back - l[0]);
            check(w.equals(WORDS + said[(int) l[1]]), l[0] + " ticks left: " + w);
        }
        // a hand on the real altar: a survival and a creative player hear the words; a fake player, a spectator and the loose altar nothing
        Altar a = new Altar(h, false, true, true);
        Listening survivor = a.add(new Listening(h, GameType.SURVIVAL), new Vec3(10.5, 2, 5.5));
        Listening staff = a.add(new Listening(h, GameType.CREATIVE), new Vec3(10.5, 2, 5.5));
        Listening ghost = a.add(new Listening(h, GameType.SPECTATOR), new Vec3(10.5, 2, 5.5));
        check(a.hand(survivor, MASTER.east()) == InteractionResult.SUCCESS && survivor.lastKey().equals(WORDS + "awake"), "a hand on a side block heard " + survivor.lastKey());
        CopySeals.bossSlain(a.level, a.copy.id(), 30L * 60L * 20L);
        check(a.hand(survivor, new BlockPos(11, 2, 9)) == InteractionResult.SUCCESS && survivor.lastKey().equals(WORDS + "hour"), "30 minutes left heard " + survivor.lastKey());
        check(a.hand(staff, new BlockPos(9, 2, 9)) == InteractionResult.SUCCESS && staff.lastKey().equals(WORDS + "hour"), "a creative player heard " + staff.lastKey());
        check(a.hand(ghost, MASTER) == InteractionResult.PASS && ghost.said.isEmpty(), "a spectator heard something");
        FakePlayer fake = FakePlayerFactory.get(a.level, new GameProfile(UUID.randomUUID(), "dbl_test_altar_hand"));
        check(a.hand(fake, MASTER) != InteractionResult.SUCCESS, "a fake player's hand was answered");
        int heard = survivor.said.size();
        check(a.hand(survivor, LOOSE) == InteractionResult.PASS && survivor.said.size() == heard, "the loose altar answered a hand");
        a.finish();
        h.succeed();
    }

    // ---- the Legendary chest on the step: loot once ------------------------------------------------------------------

    /** Moves everything in the open chest screen into the player's inventory, as shift-clicks do, and closes it. Returns how many items moved. */
    private static int takeAllIntoInventory(ServerPlayer player) {
        int n = 0;
        for (int i = 0; i < player.containerMenu.slots.size(); i++) {
            Slot slot = player.containerMenu.slots.get(i);
            if (slot.container instanceof Inventory) continue;
            int was = slot.getItem().getCount();
            for (int k = 0; k < 4 && !slot.getItem().isEmpty(); k++) player.containerMenu.quickMoveStack(player, i);
            n += was - slot.getItem().getCount();
        }
        player.closeContainer();
        return n;
    }

    private static int inventoryCount(Player player) {
        int n = 0;
        for (ItemStack s : player.getInventory().items) n += s.getCount();
        return n;
    }

    /** New items lying in the box (younger than the test), but the stone and cobblestone a blast knocks out of the floor. */
    private static List<ItemEntity> newDrops(Altar a) {
        long age = a.h.getTick() + 1;
        return a.level.getEntitiesOfClass(ItemEntity.class, a.box, e -> e.getAge() <= age && !e.getItem().is(Items.COBBLESTONE) && !e.getItem().is(Items.STONE));
    }

    @GameTest(template = EMPTY, timeoutTicks = 300)
    public void the_legendary_chest_on_the_step_is_sealed_and_gives_each_player_their_loot_once(GameTestHelper h) {
        Altar a = new Altar(h, false, true, true);
        ServerLevel level = a.level;
        h.startSequence()
                .thenWaitUntil(() -> check(a.altar().shows() == Shows.AWAKE, "the altar did not wake"))
                .thenExecute(() -> {
                    ServerPlayer first = a.add(PendulumBladeGameTests.vulnerablePlayer(h), new Vec3(10.5, 2, 4.5));
                    ServerPlayer second = a.add(MockPlayers.serverPlayer(h, GameType.ADVENTURE), new Vec3(11.5, 2, 4.5));
                    ServerPlayer sneaking = a.add(MockPlayers.serverPlayer(h, GameType.SURVIVAL), new Vec3(9.5, 2, 4.5));
                    ServerPlayer staff = a.add(MockPlayers.serverPlayer(h, GameType.CREATIVE), new Vec3(9.5, 2, 5.5));
                    sneaking.setShiftKeyDown(true);
                    // sealed: refused three times each, and the refusal flashes the altar's seal
                    for (int i = 0; i < 3; i++) {
                        for (ServerPlayer p : List.of(first, second, sneaking)) {
                            LegendaryChestGameTests.use(h, p, CHEST);
                            check(LegendaryChestGameTests.itemsShown(p) == -1, "the sealed chest on the step opened for " + p.gameMode.getGameModeForPlayer());
                        }
                    }
                    check(a.altar().refusedAt() == level.getGameTime(), "the refusal did not flash the altar's seal: " + a.altar().refusedAt());
                    // a hand on the altar gives nothing
                    a.hand(first, MASTER);
                    check(first.getInventory().isEmpty(), "a hand on the altar gave items");
                    // sneak-breaking the sealed chest and any block of the altar is refused
                    for (ServerPlayer p : List.of(first, sneaking)) {
                        p.gameMode.destroyBlock(a.abs(CHEST));
                        check(h.getBlockState(CHEST).getBlock() == ForgeRegistries.BLOCKS.getValue(LegendaryChestGameTests.LOOTR_CHEST), "a survival player broke the sealed chest");
                        for (BlockPos p2 : BossAltarBlock.blocks(a.abs(MASTER), Direction.NORTH)) p.gameMode.destroyBlock(p2);
                        check(a.whole(MASTER), "a survival player broke the altar");
                    }
                    // a creative player opens the sealed chest (D223), and the seal still holds after
                    LegendaryChestGameTests.use(h, staff, CHEST);
                    check(LegendaryChestGameTests.itemsShown(staff) > 0, "a creative player could not open the sealed chest");
                    staff.closeContainer();
                    check(a.index.isSealed(a.copy.id()), "a creative player's open broke the seal");

                    CopySeals.bossSlain(level, a.copy.id(), 2400L);
                    // open: the first player's loot goes into their inventory, exactly what was shown
                    LegendaryChestGameTests.use(h, first, CHEST);
                    int shown = LegendaryChestGameTests.itemsShown(first);
                    check(shown > 0, "the unsealed chest gave the first player nothing: the sealed clicks took their loot");
                    int moved = takeAllIntoInventory(first);
                    check(moved == shown && inventoryCount(first) == shown, "shown " + shown + ", moved " + moved + ", in the inventory " + inventoryCount(first));
                    // never again, however asked: a second open, a sneak-break, a blast beside it
                    for (int i = 0; i < 3; i++) {
                        LegendaryChestGameTests.use(h, first, CHEST);
                        check(LegendaryChestGameTests.itemsShown(first) == 0, "a later open gave the first player loot again: " + LegendaryChestGameTests.itemsShown(first));
                        first.closeContainer();
                    }
                    sneaking.gameMode.destroyBlock(a.abs(CHEST));
                    BlockPos beside = a.abs(CHEST.west(2));
                    level.explode(null, beside.getX() + 0.5, beside.getY() + 0.5, beside.getZ() + 0.5, 2.0F, Level.ExplosionInteraction.TNT);
                    check(h.getBlockState(CHEST).getBlock() == ForgeRegistries.BLOCKS.getValue(LegendaryChestGameTests.LOOTR_CHEST), "the open chest was broken");
                    check(a.whole(MASTER), "a blast broke the altar");
                    check(newDrops(a).isEmpty(), "something dropped: " + newDrops(a));
                    check(inventoryCount(first) == shown, "the first player's items changed: " + inventoryCount(first));
                    LegendaryChestGameTests.use(h, first, CHEST);
                    check(LegendaryChestGameTests.itemsShown(first) == 0, "after the blast the first player found loot again");
                    first.closeContainer();
                    // the second player gets their own once
                    LegendaryChestGameTests.use(h, second, CHEST);
                    int theirs = LegendaryChestGameTests.itemsShown(second);
                    check(theirs > 0, "the second player got no loot of their own");
                    check(takeAllIntoInventory(second) == theirs && inventoryCount(second) == theirs, "the second player's items did not all arrive");
                    LegendaryChestGameTests.use(h, second, CHEST);
                    check(LegendaryChestGameTests.itemsShown(second) == 0, "the second player got their loot twice");
                    second.closeContainer();
                    // the return seals it again
                    CopySeals.bossReturned(level, a.copy.id());
                    LegendaryChestGameTests.use(h, second, CHEST);
                    check(LegendaryChestGameTests.itemsShown(second) == -1, "the chest opened after the boss's return");
                    check(inventoryCount(first) == shown && inventoryCount(second) == theirs, "items changed after the return");
                    a.finish();
                })
                .thenSucceed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 400)
    public void a_hopper_under_the_sealed_chest_gets_nothing_and_the_loot_stays_for_the_player(GameTestHelper h) {
        Altar a = new Altar(h, false, true, true);
        BlockPos hopper = CHEST.below(), control = new BlockPos(18, 2, 4);
        h.setBlock(hopper, Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.DOWN));
        // the control: a plain chest of no copy with sticks in it, a hopper under it
        h.setBlock(control, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.SOUTH));
        ((ChestBlockEntity) a.level.getBlockEntity(a.abs(control))).setItem(0, new ItemStack(Items.STICK, 3));
        h.setBlock(control.below(), Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.DOWN));
        h.startSequence()
                .thenIdle(100)
                .thenExecute(() -> {
                    check(count((HopperBlockEntity) a.level.getBlockEntity(a.abs(control.below()))) == 3, "the control hopper took nothing: hoppers do not run here");
                    check(count((HopperBlockEntity) a.level.getBlockEntity(a.abs(hopper))) == 0, "a hopper under the sealed chest took items");
                    CopySeals.bossSlain(a.level, a.copy.id());
                })
                .thenIdle(60)
                .thenExecute(() -> {
                    check(count((HopperBlockEntity) a.level.getBlockEntity(a.abs(hopper))) == 0, "a hopper under the open chest took items");
                    ServerPlayer p = a.add(MockPlayers.serverPlayer(h, GameType.SURVIVAL), new Vec3(10.5, 2, 4.5));
                    LegendaryChestGameTests.use(h, p, CHEST);
                    check(LegendaryChestGameTests.itemsShown(p) > 0, "the hopper's time under the chest took the player's loot");
                    p.closeContainer();
                    a.finish();
                })
                .thenSucceed();
    }

    private static int count(Container c) {
        int n = 0;
        for (int i = 0; i < c.getContainerSize(); i++) n += c.getItem(i).getCount();
        return n;
    }

    // ---- never broken, moved or an item (D213) -----------------------------------------------------------------------

    @GameTest(template = EMPTY, timeoutTicks = 200)
    public void the_altar_drops_nothing_and_no_survival_player_blast_creature_piston_or_create_breaks_or_moves_it(GameTestHelper h) throws ReflectiveOperationException {
        Altar a = new Altar(h, false, false, false);
        ServerLevel level = a.level;
        BlockPos origin = a.abs(BlockPos.ZERO);
        ItemStack[] tools = {ItemStack.EMPTY, new ItemStack(Items.NETHERITE_PICKAXE), TrapBaseGameTests.tool(Items.NETHERITE_PICKAXE, Enchantments.SILK_TOUCH, 1),
                TrapBaseGameTests.tool(Items.DIAMOND_PICKAXE, Enchantments.BLOCK_FORTUNE, 3), TrapBaseGameTests.tool(Items.NETHERITE_AXE, Enchantments.SILK_TOUCH, 1)};
        Method breakable = Class.forName("com.simibubi.create.content.kinetics.base.BlockBreakingKineticBlockEntity").getMethod("isBreakable", BlockState.class, float.class);
        check(DungeonBlocks.bossAltars().size() == 4, "not four altars");
        for (BossAltarBlock block : DungeonBlocks.bossAltars()) {
            check(block.getExplosionResistance() >= 3600000.0F, block + " resists blasts as " + block.getExplosionResistance());
            check(!(Boolean) breakable.invoke(null, block.defaultBlockState(), 1.5F), "Create's drills may break " + block);
            for (BlockState s : block.getStateDefinition().getPossibleStates()) {
                check(s.getDestroySpeed(level, origin) == -1.0F, s + " has hardness " + s.getDestroySpeed(level, origin));
                check(s.getPistonPushReaction() == PushReaction.BLOCK, s + " does not block pistons");
                check(s.is(TrapBlocks.CREATE_NON_MOVABLE) && s.is(DungeonBlocks.CREATE_NON_BREAKABLE), s + " is not in Create's two tags");
                check(!s.is(BlockTags.MINEABLE_WITH_PICKAXE) && !s.is(BlockTags.MINEABLE_WITH_AXE) && !s.is(BlockTags.MINEABLE_WITH_SHOVEL) && !s.is(BlockTags.MINEABLE_WITH_HOE)
                        && !s.is(TrapBlocks.TAG), s + " is in a mineable tag or the trap tag");
                check(!s.canBeReplaced(Fluids.WATER) && !s.canBeReplaced(Fluids.LAVA), s + " may be washed away");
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
        // the registered altar and the loose one: a survival player's best pickaxe makes no headway on any block
        ServerPlayer miner = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        miner.setItemInHand(InteractionHand.MAIN_HAND, TrapBaseGameTests.tool(Items.NETHERITE_PICKAXE, Enchantments.BLOCK_EFFICIENCY, 5));
        miner.setOnGround(true);
        miner.addEffect(new MobEffectInstance(MobEffects.DIG_SPEED, 6000, 1));
        ServerPlayer sneaking = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        sneaking.setShiftKeyDown(true);
        for (BlockPos master : List.of(MASTER, LOOSE)) {
            for (BlockPos p : BossAltarBlock.blocks(a.abs(master), Direction.NORTH)) {
                float progress = level.getBlockState(p).getDestroyProgress(miner, level, p);
                check(progress == 0.0F, "a survival player's pickaxe makes progress " + progress + " on " + p);
                // a break the server is asked for straight (no mining): refused at the registered altar, a protected spot
                if (master == MASTER) sneaking.gameMode.destroyBlock(p);
                Pig pig = h.spawnWithNoFreeWill(EntityType.PIG, new Vec3(4.5, 2, 18.5));
                check(!level.getBlockState(p).canEntityDestroy(level, p, pig), "a creature may destroy the altar at " + p);
                pig.discard();
            }
            check(a.whole(master), "a sneaking survival player broke the altar at " + master);
        }
        Pig pig = h.spawnWithNoFreeWill(EntityType.PIG, new Vec3(4.5, 2, 18.5));
        check(MinecraftForge.EVENT_BUS.post(new LivingDestroyBlockEvent(pig, a.abs(MASTER), level.getBlockState(a.abs(MASTER)))), "a creature's break of the registered altar was not cancelled");
        pig.discard();
        // a blast on each altar (kept small, so it stays in the test's box): both stand whole, a stone as near goes
        BlockPos stone = new BlockPos(4, 2, 12);
        h.setBlock(stone, Blocks.STONE);
        for (BlockPos master : List.of(MASTER, LOOSE)) {
            BlockPos at = a.abs(master.above());
            level.explode(null, at.getX() + 0.5, at.getY() + 0.5, at.getZ() + 0.5, 2.0F, Level.ExplosionInteraction.TNT);
            check(a.whole(master), "a blast broke the altar at " + master);
        }
        BlockPos near = a.abs(stone.above());
        level.explode(null, near.getX() + 0.5, near.getY() + 0.5, near.getZ() + 0.5, 2.0F, Level.ExplosionInteraction.TNT);
        h.assertBlockNotPresent(Blocks.STONE, stone);
        // a piston against the loose altar's side does not move it; a control piston pushes stone
        BlockState piston = Blocks.PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.WEST);
        BlockPos pushes = new BlockPos(20, 2, 16), control = new BlockPos(21, 2, 20);
        h.setBlock(pushes, piston);
        h.setBlock(control, piston);
        h.setBlock(control.west(), Blocks.STONE);
        h.setBlock(pushes.above(), Blocks.REDSTONE_BLOCK);
        h.setBlock(control.above(), Blocks.REDSTONE_BLOCK);
        // Create: no contraption takes an altar block, a stone is the control
        BlockPos createStone = new BlockPos(2, 2, 20);
        h.setBlock(createStone, Blocks.STONE);
        check(!Create.createSaysMovementAllowed(level, a.abs(LOOSE)), "Create may move the altar");
        check(Create.createSaysMovementAllowed(level, a.abs(createStone)), "the control: Create may not move stone");
        h.succeedWhen(() -> {
            h.assertBlockPresent(Blocks.STONE, control.west(2));
            check(a.whole(LOOSE), "the piston moved the loose altar");
            check(!h.getBlockState(pushes).getValue(PistonBaseBlock.EXTENDED), "the piston against the altar extended");
            for (BossAltarBlock block : DungeonBlocks.bossAltars()) {
                Item item = block.asItem();
                check(level.getEntitiesOfClass(ItemEntity.class, a.box, e -> e.getItem().is(item)).isEmpty(), "an altar's item lies in the test box");
            }
            a.finish();
        });
    }

    @GameTest(template = EMPTY, timeoutTicks = 100)
    public void only_a_creative_player_sets_an_altar_down_and_staff_breaking_any_block_take_the_whole_altar(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        for (int x = 0; x < 24; x++) for (int z = 0; z < 24; z++) h.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
        BlockPos floor = new BlockPos(6, 1, 6), blockedFloor = new BlockPos(14, 1, 6);
        h.setBlock(new BlockPos(15, 2, 7), Blocks.STONE); // in the way of an altar set on blockedFloor by a player looking south
        ServerPlayer survivor = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        ItemStack altars = new ItemStack(DungeonBlocks.BOSS_ALTAR_ITEM.get(), 2);
        place(h, survivor, altars, floor, 0);
        check(altars.getCount() == 2 && h.getBlockState(floor.above()).isAir(), "a survival player set an altar down");
        FakePlayer fake = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "dbl_test_altar_setter"));
        fake.setGameMode(GameType.SURVIVAL);
        place(h, fake, altars, floor, 0);
        check(altars.getCount() == 2 && h.getBlockState(floor.above()).isAir(), "a fake player set an altar down");
        ServerPlayer staff = MockPlayers.serverPlayer(h, GameType.CREATIVE);
        place(h, staff, new ItemStack(DungeonBlocks.BASALT_BOSS_ALTAR_ITEM.get()), blockedFloor, 0);
        check(h.getBlockState(blockedFloor.above()).isAir(), "an altar was set down with a block in its way");
        // a creative player looking south (yaw 0) sets six blocks, the front toward them (north), the back row south
        place(h, staff, new ItemStack(DungeonBlocks.BASALT_BOSS_ALTAR_ITEM.get()), floor, 0);
        BlockPos master = h.absolutePos(floor.above());
        BlockState m = level.getBlockState(master);
        check(m.is(DungeonBlocks.BASALT_BOSS_ALTAR.get()) && m.getValue(BossAltarBlock.FACING) == Direction.NORTH && m.getValue(BossAltarBlock.PART) == BossAltarBlock.MASTER,
                "the creative player's altar has no master where it should: " + m);
        for (int p = 0; p < 6; p++) {
            BlockPos at = BossAltarBlock.at(master, Direction.NORTH, p);
            BlockState s = level.getBlockState(at);
            check(s.is(DungeonBlocks.BASALT_BOSS_ALTAR.get()) && s.getValue(BossAltarBlock.PART) == p && s.getValue(BossAltarBlock.FACING) == Direction.NORTH,
                    "block " + p + " of the set altar is " + s);
            check((p == BossAltarBlock.MASTER) == (level.getBlockEntity(at) instanceof BossAltarBlockEntity), "block " + p + " has the wrong block entity");
            check(BossAltarBlock.master(at, s).equals(master), "block " + p + " finds its master at " + BossAltarBlock.master(at, s));
        }
        check(BossAltarBlock.at(master, Direction.NORTH, 5).equals(master.south().east()), "the back row is not behind the front");
        check(BossAltarBlock.step(master, Direction.NORTH).equals(master.north()), "the step is not in front");
        // a creative player breaks a back corner: the whole altar goes, nothing drops
        check(staff.gameMode.destroyBlock(BossAltarBlock.at(master, Direction.NORTH, 3)), "a creative player could not break the altar");
        for (int p = 0; p < 6; p++) check(level.getBlockState(BossAltarBlock.at(master, Direction.NORTH, p)).isAir(), "block " + p + " stayed after a corner was broken");
        // an altar with its master taken by a command goes whole too, facing every way
        for (Direction d : Direction.Plane.HORIZONTAL) {
            build(h, DungeonBlocks.END_STONE_BOSS_ALTAR.get(), new BlockPos(12, 2 + 2 * d.get2DDataValue(), 16), d);
            BlockPos mm = h.absolutePos(new BlockPos(12, 2 + 2 * d.get2DDataValue(), 16));
            for (BlockPos p : BossAltarBlock.blocks(mm, d)) check(level.getBlockState(p).getBlock() instanceof BossAltarBlock, "an altar facing " + d + " was not built at " + p);
            level.setBlock(mm, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            for (BlockPos p : BossAltarBlock.blocks(mm, d)) check(level.getBlockState(p).isAir(), "a block stayed at " + p + " after the master facing " + d + " went");
        }
        check(level.getEntitiesOfClass(ItemEntity.class, CrumblingTilesGameTests.box(h), e -> e.getAge() <= h.getTick() + 1).isEmpty(), "something dropped");
        h.succeed();
    }

    /** {@code player}, looking along {@code yaw}, uses {@code stack} on the top of the block at {@code rel}. */
    private static InteractionResult place(GameTestHelper h, ServerPlayer player, ItemStack stack, BlockPos rel, float yaw) {
        BlockPos abs = h.absolutePos(rel);
        player.moveTo(abs.getX() + 0.5, abs.getY() + 1, abs.getZ() - 2.5, yaw, 0);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        Vec3 hit = Vec3.atCenterOf(abs).add(0, 0.5, 0);
        return player.gameMode.useItemOn(player, h.getLevel(), stack, InteractionHand.MAIN_HAND, new BlockHitResult(hit, Direction.UP, abs, false));
    }

    // ---- the seal's times are saved ----------------------------------------------------------------------------------

    @GameTest(template = EMPTY)
    public void the_seals_times_are_saved_and_a_seal_saved_without_them_loads_with_none(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        CopyIndex index = CopyIndex.get(level);
        DungeonCopy copy = index.register(CopySealGameTests.wholeBox(h), false, List.of(), null, List.of(),
                new CopyParts(List.of(), BossAltarBlock.box(h.absolutePos(MASTER), Direction.NORTH), h.absolutePos(CHEST), List.of(), "", List.of()));
        try {
            long now = level.getGameTime();
            check(CopySeals.bossSlain(level, copy.id(), 6000L), "slaying changed nothing");
            CopySeal seal = index.seal(copy.id());
            check(seal.slainAt() == now && seal.returnAt() == now + 6000L && !seal.bossAlive(), "the seal is " + seal);
            CompoundTag saved = index.save(new CompoundTag());
            CopySeal back = CopyIndex.load(saved.copy()).seal(copy.id());
            check(seal.equals(back), "the seal came back as " + back + ", not " + seal);
            // a seal saved before it kept times
            CompoundTag old = saved.copy();
            ListTag seals = old.getList("seals", 10);
            for (int i = 0; i < seals.size(); i++) {
                seals.getCompound(i).remove("slain_at");
                seals.getCompound(i).remove("return_at");
            }
            CopySeal oldBack = CopyIndex.load(old).seal(copy.id());
            check(oldBack != null && !oldBack.bossAlive() && oldBack.slainAt() == CopySeal.NO_TIME && oldBack.returnAt() == CopySeal.NO_TIME && oldBack.seed() == seal.seed(),
                    "an old seal loads as " + oldBack);
            // solving keeps the times; the return clears them; a living boss never carries times
            CopySeals.puzzleSolved(level, copy.id());
            check(index.seal(copy.id()).returnAt() == now + 6000L, "solving lost the return time");
            CopySeals.bossReturned(level, copy.id());
            check(index.seal(copy.id()).slainAt() == CopySeal.NO_TIME && index.seal(copy.id()).returnAt() == CopySeal.NO_TIME, "the return kept the times");
            check(new CopySeal(true, false, 3L, 50L, 90L).slainAt() == CopySeal.NO_TIME, "a living boss's seal kept a slain time");
            check(new CopySeal(false, false, 3L, 50L, 40L).returnAt() == CopySeal.NO_TIME, "a return before the slaying was kept");
            check(CopySeals.bossSlain(level, copy.id(), -5L) && index.seal(copy.id()).returnAt() == index.seal(copy.id()).slainAt(), "a negative wait was not read as none");
        } finally {
            index.remove(copy.id());
        }
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void a_boss_altar_has_no_recipe(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        int checked = 0;
        for (Recipe<?> recipe : level.getRecipeManager().getRecipes()) {
            checked++;
            ItemStack out = recipe.getResultItem(level.registryAccess());
            for (BossAltarBlock b : DungeonBlocks.bossAltars()) check(!out.is(b.asItem()), recipe.getId() + " makes " + out);
        }
        check(checked > 100, "only " + checked + " recipes were found: the recipe list was not read");
        h.succeed();
    }
}
