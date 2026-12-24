package com.mrgregles.bsp_dungeons_bosses_loot.gametest;

import com.mojang.authlib.GameProfile;
import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.block.DungeonBlocks;
import com.mrgregles.bsp_dungeons_bosses_loot.block.VaultDoorBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.block.VaultDoorBlockEntity;
import com.mrgregles.bsp_dungeons_bosses_loot.block.VaultDoorBlockEntity.Phase;
import com.mrgregles.bsp_dungeons_bosses_loot.compat.Create;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyIndex;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyParts;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopySeals;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.DungeonCopy;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.RoomShells;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.SealingRooms;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.TrapBlocks;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.TrapNearby;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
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
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.vehicle.Minecart;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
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

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.CopySealGameTests.check;

/**
 * The Sealed Vault Door (DBL-2d4; D202, D206, D207, D211 to D213, D217, D219): it opens and shuts on its copy's seal
 * (taking 3 s to open, the doorway free once open), only with a player near and only at a door its copy registered; it
 * never shuts on anyone (pushed out to the corridor, else into the vault, else it waits); a hand from inside opens it
 * for 5 s even sealed, a hand from the corridor is refused; an arena copy's door stands open; nothing can be set in an
 * open doorway and no water flows in; it is never broken, blown up, moved or drilled, drops nothing, has no recipe, and
 * only a creative player sets one down; the vault's walls take a minute a block to mine and no blast breaks them.
 */
@GameTestHolder(BspDungeonsBossesLoot.MODID)
@PrefixGameTestTemplate(false)
public class VaultDoorGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;
    /** The door's middle block (relative): the doorway is x 5 to 7, y 2 to 4, in a wall at z 12; the vault lies north. */
    private static final BlockPos MASTER = new BlockPos(6, 3, 12);
    /** A second door no copy registered: decoration. */
    private static final BlockPos LOOSE = new BlockPos(17, 3, 12);
    /** The vault's inner space (relative): its shell is the wall the door stands in, and round it. */
    private static final BlockPos VAULT_MIN = new BlockPos(3, 2, 5), VAULT_MAX = new BlockPos(9, 5, 11);

    /** A built door and its copy, with the test's box watched as if a player were near. */
    static final class Door {
        final GameTestHelper h;
        final ServerLevel level;
        final CopyIndex index;
        final AABB box;
        final DungeonCopy copy;
        final List<ServerPlayer> players = new ArrayList<>();
        boolean watched;

        Door(GameTestHelper h, boolean arena, boolean watch, boolean vault, boolean open) {
            this.h = h;
            this.level = h.getLevel();
            this.index = CopyIndex.get(level);
            this.box = CrumblingTilesGameTests.box(h);
            for (int x = 0; x < 24; x++) for (int z = 0; z < 24; z++) h.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
            // the wall the door stands in, and the stone over the doorway
            for (int x = 2; x <= 10; x++) {
                for (int y = 2; y <= 6; y++) {
                    if (x >= 5 && x <= 7 && y <= 4) continue;
                    h.setBlock(new BlockPos(x, y, 12), Blocks.STONE);
                }
            }
            build(h, DungeonBlocks.SEALED_VAULT_DOOR.get(), MASTER, Direction.NORTH, open);
            build(h, DungeonBlocks.BLACKSTONE_SEALED_VAULT_DOOR.get(), LOOSE, Direction.NORTH, open);
            List<BoundingBox> vaults = vault ? List.of(TrapBaseGameTests.absoluteBox(h, VAULT_MIN, VAULT_MAX)) : List.of();
            CopyParts parts = new CopyParts(List.of(VaultDoorBlock.doorway(h.absolutePos(MASTER), Direction.NORTH)), null, null, List.of(), "", List.of(), vaults);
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

        VaultDoorBlockEntity entity(BlockPos master) {
            return (VaultDoorBlockEntity) level.getBlockEntity(abs(master));
        }

        VaultDoorBlockEntity door() {
            return entity(MASTER);
        }

        /** Whether all nine blocks of the door at {@code master} are its own and open (or shut). */
        boolean all(BlockPos master, boolean open) {
            for (BlockPos p : VaultDoorBlock.blocks(abs(master), Direction.NORTH)) {
                BlockState s = level.getBlockState(p);
                if (!(s.getBlock() instanceof VaultDoorBlock) || s.getValue(VaultDoorBlock.OPEN) != open) return false;
            }
            return true;
        }

        ServerPlayer player(GameType mode, Vec3 relFeet) {
            ServerPlayer p = mode == GameType.SURVIVAL ? PendulumBladeGameTests.vulnerablePlayer(h) : MockPlayers.serverPlayer(h, mode);
            Vec3 at = Vec3.atLowerCornerOf(abs(BlockPos.ZERO)).add(relFeet);
            p.moveTo(at.x, at.y, at.z, 0, 0);
            players.add(p);
            TrapNearby.addPlayerForTests(p, box);
            return p;
        }

        /** A hand on the block at {@code rel} from {@code player}, on its corridor face. */
        InteractionResult hand(net.minecraft.world.entity.player.Player p, BlockPos rel) {
            BlockPos a = abs(rel);
            BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(a), Direction.SOUTH, a, false);
            return level.getBlockState(a).use(level, p, InteractionHand.MAIN_HAND, hit);
        }

        /** The shut slab's faces along z, in world coordinates: north (vault side) and south (corridor side). */
        double slabNorth() {
            return abs(MASTER).getZ() + 5 / 16.0;
        }

        double slabSouth() {
            return abs(MASTER).getZ() + 11 / 16.0;
        }

        /**
         * Removes every creature, cart and item in the test's box: the test world keeps its entities between runs, and
         * their chunks' entities can load after the test's space was cleared, so a pig left by an earlier run could
         * stand in the doorway or the corridor.
         */
        void clearLeftovers() {
            for (Entity e : level.getEntitiesOfClass(Entity.class, box, e -> !(e instanceof net.minecraft.world.entity.player.Player))) e.discard();
        }

        void finish() {
            clearLeftovers();
            if (watched) TrapNearby.unwatchForTests(box);
            for (ServerPlayer p : players) TrapNearby.removePlayerForTests(p);
            index.remove(copy.id());
        }
    }

    /** Sets the nine blocks of a door, the master first, as a structure would. */
    static void build(GameTestHelper h, VaultDoorBlock block, BlockPos master, Direction facing, boolean open) {
        BlockPos abs = h.absolutePos(master);
        for (int p : new int[]{VaultDoorBlock.MASTER, 1, 7, 3, 5, 0, 2, 6, 8}) {
            BlockPos at = VaultDoorBlock.at(abs, facing, p);
            h.getLevel().setBlock(at, block.defaultBlockState().setValue(VaultDoorBlock.FACING, facing).setValue(VaultDoorBlock.PART, p)
                    .setValue(VaultDoorBlock.OPEN, open), Block.UPDATE_ALL);
        }
    }

    // ---- the seal --------------------------------------------------------------------------------------------------

    @GameTest(template = EMPTY, timeoutTicks = 900)
    public void the_door_opens_and_shuts_on_its_copys_seal_and_a_door_no_copy_registered_stands_shut(GameTestHelper h) {
        // built open (as after a reload while open) with the seal holding: the door finds its way and shuts
        Door d = new Door(h, false, true, false, true);
        long[] t = new long[1];
        h.startSequence()
                .thenWaitUntil(() -> check(d.all(MASTER, false) && d.all(LOOSE, false), "the doors built open did not shut while sealed"))
                .thenIdle(30)
                .thenExecute(() -> {
                    check(d.all(MASTER, false) && d.door().phase() != Phase.OPENING, "a sealed door began to open");
                    check(CopySeals.bossSlain(d.level, d.copy.id()), "slaying the boss changed nothing");
                    t[0] = d.level.getGameTime();
                })
                .thenWaitUntil(() -> check(d.all(MASTER, true), "the door did not open once the boss was slain"))
                .thenExecute(() -> {
                    long took = d.level.getGameTime() - t[0];
                    check(took >= VaultDoorBlockEntity.OPEN_TICKS && took <= VaultDoorBlockEntity.OPEN_TICKS + VaultDoorBlockEntity.CHECK_TICKS + 2,
                            "the door took " + took + " ticks to open, not " + VaultDoorBlockEntity.OPEN_TICKS + " after its next look");
                    check(d.door().colour() == VaultDoorBlockEntity.TEAL, "a slain boss's door shows colour " + d.door().colour());
                    check(d.all(LOOSE, false), "the door no copy registered opened");
                    BlockPos mid = d.abs(MASTER.below());
                    check(d.level.getBlockState(mid).getCollisionShape(d.level, mid).isEmpty(), "the open doorway is not free to walk through");
                    CopySeals.bossReturned(d.level, d.copy.id());
                    t[0] = d.level.getGameTime();
                })
                .thenWaitUntil(() -> check(d.all(MASTER, false), "the door did not shut at the boss's return"))
                .thenExecute(() -> {
                    long took = d.level.getGameTime() - t[0];
                    check(took <= VaultDoorBlockEntity.CHECK_TICKS + 2, "the door took " + took + " ticks to start shutting");
                    check(CopySeals.puzzleSolved(d.level, d.copy.id()), "solving the puzzle changed nothing");
                })
                .thenWaitUntil(() -> check(d.all(MASTER, true), "the door did not open once the puzzle was solved"))
                .thenExecute(() -> {
                    check(d.door().colour() == VaultDoorBlockEntity.GOLD, "a solved puzzle's door shows colour " + d.door().colour());
                    CopySeals.bossReturned(d.level, d.copy.id());
                })
                .thenWaitUntil(() -> check(d.all(MASTER, false), "the door did not shut at the second return"))
                .thenExecute(() -> {
                    check(d.all(LOOSE, false), "the door no copy registered moved");
                    d.finish();
                })
                .thenSucceed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 300)
    public void the_door_does_nothing_with_no_player_near(GameTestHelper h) {
        Door d = new Door(h, false, false, false, false);
        CopySeals.bossSlain(d.level, d.copy.id());
        h.startSequence()
                .thenIdle(80)
                .thenExecute(() -> {
                    check(d.all(MASTER, false) && d.door().phase() == Phase.SHUT, "the door opened with no player within 32 blocks");
                    d.watch();
                })
                .thenWaitUntil(() -> check(d.all(MASTER, true), "the door did not open once a player was near"))
                .thenExecute(d::finish)
                .thenSucceed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 300)
    public void an_arena_copys_door_stands_open_and_never_refuses_a_hand(GameTestHelper h) {
        Door d = new Door(h, true, true, false, false);
        ServerPlayer outside = d.player(GameType.SURVIVAL, new Vec3(6.5, 2, 15.5));
        h.startSequence()
                .thenWaitUntil(() -> check(d.all(MASTER, true), "an arena copy's door did not open"))
                .thenExecute(() -> {
                    check(d.door().colour() == VaultDoorBlockEntity.TEAL, "an arena door shows colour " + d.door().colour());
                    long before = d.door().refusedAt();
                    d.hand(outside, MASTER);
                    check(d.door().refusedAt() == before, "an arena door refused a hand");
                    d.finish();
                })
                .thenSucceed();
    }

    // ---- never shut on anyone --------------------------------------------------------------------------------------

    @GameTest(template = EMPTY, timeoutTicks = 900)
    public void whoever_stands_in_the_doorway_is_pushed_out_and_the_door_waits_for_anyone_walled_in(GameTestHelper h) {
        Door d = new Door(h, false, true, false, false);
        CopySeals.bossSlain(d.level, d.copy.id());
        List<Entity> things = new ArrayList<>();
        h.startSequence()
                .thenWaitUntil(() -> check(d.all(MASTER, true), "the door did not open"))
                .thenExecute(() -> {
                    d.clearLeftovers();
                    // a player in the middle; a pig on the left with the corridor walled behind it; a cart on the right;
                    // an item in the doorway, which never holds the door
                    things.add(d.player(GameType.SURVIVAL, new Vec3(6.5, 2, 12.5)));
                    h.setBlock(new BlockPos(5, 2, 13), Blocks.STONE);
                    h.setBlock(new BlockPos(5, 3, 13), Blocks.STONE);
                    things.add(h.spawnWithNoFreeWill(EntityType.PIG, new Vec3(5.5, 2, 12.5)));
                    Minecart cart = new Minecart(d.level, 0, 0, 0);
                    Vec3 at = Vec3.atLowerCornerOf(d.abs(BlockPos.ZERO)).add(7.5, 2, 12.5);
                    cart.moveTo(at.x, at.y, at.z, 0, 0);
                    d.level.addFreshEntity(cart);
                    things.add(cart);
                    ItemEntity item = new ItemEntity(d.level, at.x, at.y + 1.2, at.z, new ItemStack(Items.STICK));
                    item.setDeltaMovement(Vec3.ZERO);
                    item.setNoGravity(true);
                    d.level.addFreshEntity(item);
                    CopySeals.bossReturned(d.level, d.copy.id());
                })
                .thenWaitUntil(() -> check(d.all(MASTER, false), "the door did not shut on a doorway it could clear"))
                .thenExecute(() -> {
                    Entity player = things.get(0), pig = things.get(1), cart = things.get(2);
                    check(player.getBoundingBox().minZ >= d.slabSouth() - 1.0E-6, "the player was not pushed out to the corridor: " + player.getBoundingBox());
                    check(pig.getBoundingBox().maxZ <= d.slabNorth() + 1.0E-6, "the pig walled from the corridor was not pushed into the vault: " + pig.getBoundingBox()
);
                    check(cart.getBoundingBox().minZ >= d.slabSouth() - 1.0E-6, "the cart was not pushed out: " + cart.getBoundingBox());
                    for (Entity e : things) check(d.level.noCollision(e), e + " was pushed into a block");
                    // now a pig walled in on both sides: the door opens again, and at the return it waits
                    h.setBlock(new BlockPos(5, 2, 13), Blocks.AIR);
                    h.setBlock(new BlockPos(5, 3, 13), Blocks.AIR);
                    for (int z : new int[]{11, 13}) for (int y : new int[]{2, 3}) h.setBlock(new BlockPos(7, y, z), Blocks.STONE);
                    cart.discard();
                    CopySeals.bossSlain(d.level, d.copy.id());
                })
                .thenWaitUntil(() -> check(d.all(MASTER, true), "the door did not open again"))
                .thenExecute(() -> {
                    Pig held = h.spawnWithNoFreeWill(EntityType.PIG, new Vec3(7.5, 2, 12.5));
                    things.add(held);
                    CopySeals.bossReturned(d.level, d.copy.id());
                })
                .thenIdle(40)
                .thenExecute(() -> {
                    check(d.all(MASTER, true) && d.door().phase() == Phase.OPEN, "the door shut on a pig with nowhere to go");
                    check(d.level.noCollision(things.get(3)), "the walled-in pig stands in a block");
                    h.setBlock(new BlockPos(7, 2, 13), Blocks.AIR);
                    h.setBlock(new BlockPos(7, 3, 13), Blocks.AIR);
                })
                .thenWaitUntil(() -> check(d.all(MASTER, false), "the door did not shut once the corridor was cleared"))
                .thenExecute(() -> {
                    check(things.get(3).getBoundingBox().minZ >= d.slabSouth() - 1.0E-6, "the pig was not pushed out once it could be");
                    d.finish();
                })
                .thenSucceed();
    }

    // ---- hands -----------------------------------------------------------------------------------------------------

    @GameTest(template = EMPTY, timeoutTicks = 900)
    public void a_hand_from_inside_opens_the_sealed_door_for_five_seconds_and_a_hand_from_the_corridor_is_refused(GameTestHelper h) {
        // D219's numbers: opening 3 s (the seal half of it), shutting 2 s, open from inside for 5 s, the doorway looked at every 0.5 s
        check(VaultDoorBlockEntity.OPEN_TICKS == 60 && VaultDoorBlockEntity.SEAL_TICKS == 30 && VaultDoorBlockEntity.SHUT_TICKS == 40
                && VaultDoorBlockEntity.HOLD_TICKS == 100 && VaultDoorBlockEntity.CHECK_TICKS == 10, "the door's times are not D219's");
        Door d = new Door(h, false, true, false, false);
        ServerPlayer inside = d.player(GameType.SURVIVAL, new Vec3(6.5, 2, 10.6));
        ServerPlayer outside = d.player(GameType.SURVIVAL, new Vec3(6.5, 2, 14.5));
        ServerPlayer adventure = d.player(GameType.ADVENTURE, new Vec3(5.5, 2, 10.6));
        ServerPlayer creative = d.player(GameType.CREATIVE, new Vec3(7.5, 2, 14.5));
        FakePlayer fake = FakePlayerFactory.get(d.level, new GameProfile(UUID.randomUUID(), "dbl_test_vault_hand"));
        fake.setGameMode(GameType.SURVIVAL);
        Vec3 fakeAt = Vec3.atLowerCornerOf(d.abs(BlockPos.ZERO)).add(6.5, 2, 10.6);
        fake.moveTo(fakeAt.x, fakeAt.y, fakeAt.z, 0, 0);
        long[] t = new long[1];
        h.startSequence()
                .thenIdle(12)
                .thenExecute(() -> {
                    check(d.door().inside(inside) && !d.door().inside(outside), "the test's players stand on the wrong sides");
                    // the corridor: refused, the door stays shut
                    InteractionResult r = d.hand(outside, new BlockPos(5, 2, 12));
                    check(r.consumesAction() && d.door().refusedAt() == d.level.getGameTime(), "a hand from the corridor was not refused: " + r);
                    // a fake player inside (a deployer left in the vault) is never a hand
                    d.hand(fake, MASTER);
                    // the loose door, no copy's: a hand from inside does nothing
                    check(d.hand(inside, LOOSE) == InteractionResult.PASS, "the loose door answered a hand");
                })
                .thenIdle(20)
                .thenExecute(() -> {
                    check(d.all(MASTER, false) && d.door().phase() == Phase.SHUT, "the sealed door opened to the corridor's hand or a fake player's");
                    check(d.all(LOOSE, false), "the loose door opened");
                    check(d.hand(inside, new BlockPos(7, 4, 12)).consumesAction(), "a hand from inside did nothing");
                    t[0] = d.level.getGameTime();
                    check(d.door().phase() == Phase.OPENING, "a hand from inside did not start the door at once");
                })
                .thenWaitUntil(() -> check(d.all(MASTER, true), "the door did not open to a hand from inside"))
                .thenExecute(() -> {
                    long took = d.level.getGameTime() - t[0];
                    check(took >= VaultDoorBlockEntity.OPEN_TICKS && took <= VaultDoorBlockEntity.OPEN_TICKS + 2, "the door took " + took + " ticks to open from inside");
                    check(d.door().colour() == VaultDoorBlockEntity.VIOLET, "a door held open while sealed shows colour " + d.door().colour());
                })
                .thenIdle(VaultDoorBlockEntity.HOLD_TICKS - 12)
                .thenExecute(() -> check(d.all(MASTER, true), "the door shut before its 5 s were up"))
                .thenWaitUntil(() -> check(d.all(MASTER, false), "the door did not shut again after 5 s"))
                .thenExecute(() -> {
                    long took = d.level.getGameTime() - t[0];
                    int due = VaultDoorBlockEntity.OPEN_TICKS + VaultDoorBlockEntity.HOLD_TICKS;
                    check(took >= due && took <= due + VaultDoorBlockEntity.CHECK_TICKS + 2, "the door shut " + took + " ticks after the hand, not " + due);
                    // an adventure player inside counts too
                    check(d.hand(adventure, MASTER).consumesAction() && d.door().phase() == Phase.OPENING, "an adventure player's hand from inside did nothing");
                })
                .thenWaitUntil(() -> check(d.all(MASTER, true), "the door did not open to the adventure player"))
                .thenWaitUntil(() -> check(d.all(MASTER, false), "the door did not shut after the adventure player's 5 s"))
                .thenExecute(() -> check(d.hand(creative, MASTER).consumesAction() && d.door().phase() == Phase.OPENING,
                        "a creative player's hand from the corridor did not open the door (as D223)"))
                .thenWaitUntil(() -> check(d.all(MASTER, true), "the door did not open to the creative player"))
                .thenExecute(d::finish)
                .thenSucceed();
    }

    // ---- never broken, moved, drilled or set by anyone but staff ------------------------------------------------------

    @GameTest(template = EMPTY, timeoutTicks = 200)
    public void the_door_drops_nothing_and_no_survival_player_blast_creature_piston_or_create_breaks_or_moves_it(GameTestHelper h) throws ReflectiveOperationException {
        Door d = new Door(h, false, false, false, false);
        ServerLevel level = d.level;
        BlockPos origin = d.abs(BlockPos.ZERO);
        ItemStack[] tools = {ItemStack.EMPTY, new ItemStack(Items.NETHERITE_PICKAXE), TrapBaseGameTests.tool(Items.NETHERITE_PICKAXE, Enchantments.SILK_TOUCH, 1),
                TrapBaseGameTests.tool(Items.DIAMOND_PICKAXE, Enchantments.BLOCK_FORTUNE, 3), TrapBaseGameTests.tool(Items.NETHERITE_AXE, Enchantments.SILK_TOUCH, 1)};
        Method breakable = Class.forName("com.simibubi.create.content.kinetics.base.BlockBreakingKineticBlockEntity").getMethod("isBreakable", BlockState.class, float.class);
        for (VaultDoorBlock block : DungeonBlocks.vaultDoors()) {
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
        // the registered door and the loose one: a survival player's best pickaxe makes no headway on any block
        ServerPlayer miner = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        miner.setItemInHand(InteractionHand.MAIN_HAND, TrapBaseGameTests.tool(Items.NETHERITE_PICKAXE, Enchantments.BLOCK_EFFICIENCY, 5));
        miner.setOnGround(true);
        miner.addEffect(new MobEffectInstance(MobEffects.DIG_SPEED, 6000, 1));
        for (BlockPos master : List.of(MASTER, LOOSE)) {
            for (BlockPos p : VaultDoorBlock.blocks(d.abs(master), Direction.NORTH)) {
                float progress = level.getBlockState(p).getDestroyProgress(miner, level, p);
                check(progress == 0.0F, "a survival player's pickaxe makes progress " + progress + " on " + p);
                Pig pig = h.spawnWithNoFreeWill(EntityType.PIG, new Vec3(12.5, 2, 18.5));
                check(!level.getBlockState(p).canEntityDestroy(level, p, pig), "a creature may destroy the door at " + p);
                pig.discard();
            }
        }
        Pig pig = h.spawnWithNoFreeWill(EntityType.PIG, new Vec3(12.5, 2, 18.5));
        check(MinecraftForge.EVENT_BUS.post(new LivingDestroyBlockEvent(pig, d.abs(MASTER), level.getBlockState(d.abs(MASTER)))), "a creature's break of the registered door was not cancelled");
        pig.discard();
        // a blast in front of each door (kept small, so it stays in the test's box): both stand whole, a stone as near goes
        BlockPos stone = new BlockPos(14, 2, 14);
        h.setBlock(stone, Blocks.STONE);
        for (BlockPos master : List.of(MASTER, LOOSE)) {
            BlockPos at = d.abs(master.below().south());
            level.explode(null, at.getX() + 0.5, at.getY() + 0.5, at.getZ() + 0.5, 2.0F, Level.ExplosionInteraction.TNT);
            check(d.all(master, false), "a blast broke the door at " + master);
        }
        BlockPos near = d.abs(stone.north());
        level.explode(null, near.getX() + 0.5, near.getY() + 0.5, near.getZ() + 0.5, 2.0F, Level.ExplosionInteraction.TNT);
        h.assertBlockNotPresent(Blocks.STONE, stone);
        // a piston against the loose door's middle does not move it; a control piston pushes stone
        BlockState piston = Blocks.PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.NORTH);
        BlockPos pushes = new BlockPos(17, 2, 13), control = new BlockPos(21, 2, 14);
        h.setBlock(pushes, piston);
        h.setBlock(control, piston);
        h.setBlock(control.north(), Blocks.STONE);
        h.setBlock(pushes.east(), Blocks.REDSTONE_BLOCK);
        h.setBlock(control.east(), Blocks.REDSTONE_BLOCK);
        // Create: no contraption takes a door block, a stone is the control
        BlockPos createStone = new BlockPos(20, 2, 20);
        h.setBlock(createStone, Blocks.STONE);
        check(!Create.createSaysMovementAllowed(level, d.abs(LOOSE)), "Create may move the door");
        check(Create.createSaysMovementAllowed(level, d.abs(createStone)), "the control: Create may not move stone");
        check((Boolean) breakable.invoke(null, Blocks.STONE.defaultBlockState(), 1.5F), "the control: Create's drills may not break stone");
        h.succeedWhen(() -> {
            h.assertBlockPresent(Blocks.STONE, control.north(2));
            check(d.all(LOOSE, false), "the piston moved the loose door");
            check(!h.getBlockState(pushes).getValue(PistonBaseBlock.EXTENDED), "the piston against the door extended");
            AABB box = d.box;
            for (VaultDoorBlock block : DungeonBlocks.vaultDoors()) {
                Item item = block.asItem();
                check(level.getEntitiesOfClass(ItemEntity.class, box, e -> e.getItem().is(item)).isEmpty(), "a door's item lies in the test box");
            }
            d.finish();
        });
    }

    @GameTest(template = EMPTY, timeoutTicks = 100)
    public void only_a_creative_player_sets_a_door_down_and_staff_breaking_any_block_take_the_whole_door(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        for (int x = 0; x < 24; x++) for (int z = 0; z < 24; z++) h.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
        BlockPos floor = new BlockPos(6, 1, 6), blockedFloor = new BlockPos(14, 1, 6);
        h.setBlock(new BlockPos(15, 4, 6), Blocks.STONE); // in the way of a door set on blockedFloor
        ServerPlayer survivor = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        ItemStack doors = new ItemStack(DungeonBlocks.SEALED_VAULT_DOOR_ITEM.get(), 2);
        place(h, survivor, doors, floor, Direction.UP, 0);
        check(doors.getCount() == 2 && h.getBlockState(floor.above()).isAir(), "a survival player set a vault door down");
        FakePlayer fake = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "dbl_test_vault_setter"));
        fake.setGameMode(GameType.SURVIVAL);
        place(h, fake, doors, floor, Direction.UP, 0);
        check(doors.getCount() == 2 && h.getBlockState(floor.above()).isAir(), "a fake player set a vault door down");
        ServerPlayer staff = MockPlayers.serverPlayer(h, GameType.CREATIVE);
        place(h, staff, new ItemStack(DungeonBlocks.BASALT_SEALED_VAULT_DOOR_ITEM.get()), blockedFloor, Direction.UP, 0);
        check(h.getBlockState(blockedFloor.above()).isAir(), "a door was set down with a block in its way");
        // a creative player looking east sets the nine blocks, the vault to the east
        place(h, staff, new ItemStack(DungeonBlocks.BASALT_SEALED_VAULT_DOOR_ITEM.get()), floor, Direction.UP, -90);
        BlockPos master = h.absolutePos(floor.above(2));
        BlockState m = level.getBlockState(master);
        check(m.is(DungeonBlocks.BASALT_SEALED_VAULT_DOOR.get()) && m.getValue(VaultDoorBlock.FACING) == Direction.EAST && m.getValue(VaultDoorBlock.PART) == VaultDoorBlock.MASTER,
                "the creative player's door has no master where it should: " + m);
        for (int p = 0; p < 9; p++) {
            BlockState s = level.getBlockState(VaultDoorBlock.at(master, Direction.EAST, p));
            check(s.is(DungeonBlocks.BASALT_SEALED_VAULT_DOOR.get()) && s.getValue(VaultDoorBlock.PART) == p && s.getValue(VaultDoorBlock.FACING) == Direction.EAST && !s.getValue(VaultDoorBlock.OPEN),
                    "block " + p + " of the set door is " + s);
            check((p == VaultDoorBlock.MASTER) == (level.getBlockEntity(VaultDoorBlock.at(master, Direction.EAST, p)) instanceof VaultDoorBlockEntity), "block " + p + " has the wrong block entity");
        }
        // a creative player breaks a corner: the whole door goes, nothing drops
        check(staff.gameMode.destroyBlock(VaultDoorBlock.at(master, Direction.EAST, 8)), "a creative player could not break the door");
        for (int p = 0; p < 9; p++) check(level.getBlockState(VaultDoorBlock.at(master, Direction.EAST, p)).isAir(), "block " + p + " stayed after a corner was broken");
        // a door with its master taken by a command goes whole too
        build(h, DungeonBlocks.SEALED_VAULT_DOOR.get(), new BlockPos(18, 3, 16), Direction.SOUTH, false);
        level.setBlock(h.absolutePos(new BlockPos(18, 3, 16)), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        for (BlockPos p : VaultDoorBlock.blocks(h.absolutePos(new BlockPos(18, 3, 16)), Direction.SOUTH)) check(level.getBlockState(p).isAir(), "a block stayed at " + p + " after the master went");
        // only what dropped during this test: the test world keeps its land, and an item an earlier run left there may load in later
        check(level.getEntitiesOfClass(ItemEntity.class, CrumblingTilesGameTests.box(h), e -> e.getAge() <= h.getTick() + 1).isEmpty(), "something dropped");
        h.succeed();
    }

    /** {@code player}, looking along {@code yaw}, uses {@code stack} on face {@code face} of the block at {@code rel}. */
    private static InteractionResult place(GameTestHelper h, ServerPlayer player, ItemStack stack, BlockPos rel, Direction face, float yaw) {
        BlockPos abs = h.absolutePos(rel);
        player.moveTo(abs.getX() + 0.5, abs.getY() + 1, abs.getZ() + 0.5, yaw, 0);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        Vec3 hit = Vec3.atCenterOf(abs).add(face.getStepX() * 0.5, face.getStepY() * 0.5, face.getStepZ() * 0.5);
        return player.gameMode.useItemOn(player, h.getLevel(), stack, InteractionHand.MAIN_HAND, new BlockHitResult(hit, face, abs, false));
    }

    @GameTest(template = EMPTY, timeoutTicks = 300)
    public void nothing_can_be_set_in_the_open_doorway_and_no_water_flows_in(GameTestHelper h) {
        Door d = new Door(h, false, true, false, false);
        CopySeals.bossSlain(d.level, d.copy.id());
        h.startSequence()
                .thenWaitUntil(() -> check(d.all(MASTER, true), "the door did not open"))
                .thenExecute(() -> {
                    ServerPlayer survivor = d.player(GameType.SURVIVAL, new Vec3(6.5, 2, 15.5));
                    ServerPlayer staff = d.player(GameType.CREATIVE, new Vec3(6.5, 2, 15.5));
                    for (ServerPlayer p : List.of(survivor, staff)) {
                        ItemStack stone = new ItemStack(Items.STONE, 2);
                        place(h, p, stone, new BlockPos(6, 1, 12), Direction.UP, 180);
                        check(d.all(MASTER, true), p.gameMode.getGameModeForPlayer() + " player set a block in the open doorway");
                    }
                    // water poured beside the doorway stays out of it
                    h.setBlock(new BlockPos(5, 2, 13), Blocks.WATER);
                    BlockPos mid = d.abs(MASTER.below());
                    check(d.level.getBlockState(mid).isPathfindable(d.level, mid, net.minecraft.world.level.pathfinder.PathComputationType.LAND),
                            "mobs cannot walk through the open doorway");
                })
                .thenIdle(30)
                .thenExecute(() -> {
                    check(d.all(MASTER, true), "water washed a door block away");
                    for (BlockPos p : VaultDoorBlock.blocks(d.abs(MASTER), Direction.NORTH)) {
                        check(d.level.getFluidState(p).isEmpty(), "water flowed into the doorway at " + p);
                    }
                    d.finish();
                })
                .thenSucceed();
    }

    // ---- the vault's walls -----------------------------------------------------------------------------------------

    @GameTest(template = EMPTY, timeoutTicks = 100)
    public void the_vaults_walls_take_a_minute_a_block_to_mine_and_no_blast_or_piston_breaks_them(GameTestHelper h) {
        int version = CopyIndex.get(h.getLevel()).roomsVersion();
        Door d = new Door(h, false, false, true, false);
        ServerLevel level = d.level;
        check(CopyIndex.get(level).roomsVersion() != version, "registering a copy with a vault did not tell the clients");
        // the vault's shell: walls of stone round the inner space (the door's wall at z 12 is its south wall)
        for (int x = 2; x <= 10; x++) {
            for (int y = 1; y <= 6; y++) {
                h.setBlock(new BlockPos(x, y, 4), Blocks.STONE);
                if (y == 1 || y == 6) for (int z = 5; z <= 11; z++) h.setBlock(new BlockPos(x, y, z), Blocks.STONE);
            }
        }
        for (int z = 4; z <= 12; z++) for (int y = 1; y <= 6; y++) {
            h.setBlock(new BlockPos(2, y, z), Blocks.STONE);
            h.setBlock(new BlockPos(10, y, z), Blocks.STONE);
        }
        ServerPlayer miner = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        miner.setItemInHand(InteractionHand.MAIN_HAND, TrapBaseGameTests.tool(Items.NETHERITE_PICKAXE, Enchantments.BLOCK_EFFICIENCY, 5));
        miner.setOnGround(true);
        miner.addEffect(new MobEffectInstance(MobEffects.DIG_SPEED, 6000, 1));
        BlockPos[] shell = {new BlockPos(4, 3, 12), new BlockPos(8, 5, 12), new BlockPos(6, 3, 4), new BlockPos(2, 3, 8), new BlockPos(10, 2, 6),
                new BlockPos(6, 1, 8), new BlockPos(6, 6, 8), new BlockPos(2, 1, 4)};
        for (BlockPos p : shell) {
            BlockPos a = d.abs(p);
            float progress = level.getBlockState(a).getDestroyProgress(miner, level, a);
            check(progress > 0 && progress <= 1.0F / SealingRooms.SHELL_BREAK_TICKS + 1.0E-7F, "the vault wall " + p + " mines at " + progress + " a tick");
        }
        BlockPos past = new BlockPos(12, 3, 8);
        h.setBlock(past, Blocks.STONE);
        check(h.getBlockState(past).getDestroyProgress(miner, level, d.abs(past)) >= 1.0F, "a block past the vault's walls mines slowly");
        // a blast in the vault leaves its walls; the client is sent the vault's shell
        Vec3 mid = Vec3.atCenterOf(d.abs(new BlockPos(6, 3, 8)));
        level.explode(null, mid.x, mid.y, mid.z, 3.0F, Level.ExplosionInteraction.TNT);
        for (BlockPos p : shell) h.assertBlockPresent(Blocks.STONE, p);
        BoundingBox own = TrapBaseGameTests.absoluteBox(h, VAULT_MIN.offset(-1, -1, -1), VAULT_MAX.offset(1, 1, 1));
        check(RoomShells.shellsOf(level).contains(own), "the vault's shell is not among those sent to clients");
        check(RoomShells.inShell(level, d.abs(new BlockPos(6, 3, 12))) && !RoomShells.inShell(level, d.abs(past)), "the shell's bounds are wrong");
        // a piston in the vault against its north wall does nothing; a control outside pushes stone
        BlockState piston = Blocks.PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.NORTH);
        BlockPos inner = new BlockPos(4, 2, 5), control = new BlockPos(16, 2, 8);
        h.setBlock(inner, piston);
        h.setBlock(control, piston);
        h.setBlock(control.north(), Blocks.STONE);
        h.setBlock(inner.south(), Blocks.REDSTONE_BLOCK);
        h.setBlock(control.south(), Blocks.REDSTONE_BLOCK);
        h.succeedWhen(() -> {
            h.assertBlockPresent(Blocks.STONE, control.north(2));
            h.assertBlockPresent(Blocks.STONE, inner.north());
            check(!h.getBlockState(inner).getValue(PistonBaseBlock.EXTENDED), "the piston in the vault moved its wall");
            d.finish();
        });
    }

    @GameTest(template = EMPTY)
    public void vaults_are_saved_with_their_copy_and_a_vault_that_does_not_fit_is_refused(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        CopyIndex index = CopyIndex.get(level);
        BoundingBox bounds = CopySealGameTests.wholeBox(h);
        BoundingBox vault = TrapBaseGameTests.absoluteBox(h, VAULT_MIN, VAULT_MAX);
        DungeonCopy copy = index.register(bounds, false, List.of(), null, List.of(), new CopyParts(List.of(), null, null, List.of(), "", List.of(), List.of(vault)));
        try {
            check(copy.parts().vaults().equals(List.of(vault)), "the vault was not kept: " + copy.parts().vaults());
            CompoundTag saved = savedAndLoaded(index, copy);
            // a vault whose walls reach past the bounds, one too wide, and too many are refused
            BoundingBox edge = TrapBaseGameTests.absoluteBox(h, new BlockPos(0, 2, 2), new BlockPos(4, 4, 4));
            BoundingBox wide = new BoundingBox(bounds.minX() + 1, bounds.minY() + 1, bounds.minZ() + 1, bounds.minX() + 1 + CopyParts.MAX_VAULT_SPAN, bounds.minY() + 2, bounds.minZ() + 2);
            List<BoundingBox> many = new ArrayList<>();
            for (int i = 0; i <= CopyParts.MAX_VAULTS; i++) many.add(vault);
            for (List<BoundingBox> bad : List.of(List.of(edge), List.of(wide), many)) {
                boolean refused = false;
                try {
                    index.register(bounds, false, List.of(), null, List.of(), new CopyParts(List.of(), null, null, List.of(), "", List.of(), bad));
                } catch (IllegalArgumentException e) {
                    refused = true;
                }
                check(refused, "a vault that does not fit was taken: " + bad.get(0));
            }
            // a saved vault that reaches past the bounds is dropped on load
            CompoundTag edited = saved.copy();
            CompoundTag one = edited.getList("copies", 10).getCompound(findCopy(edited, copy.id()));
            one.getCompound("parts").put("vaults", new net.minecraft.nbt.ListTag());
            net.minecraft.nbt.ListTag vaults = one.getCompound("parts").getList("vaults", 11);
            vaults.add(new net.minecraft.nbt.IntArrayTag(new int[]{edge.minX(), edge.minY(), edge.minZ(), edge.maxX(), edge.maxY(), edge.maxZ()}));
            vaults.add(new net.minecraft.nbt.IntArrayTag(new int[]{vault.minX(), vault.minY(), vault.minZ(), vault.maxX(), vault.maxY(), vault.maxZ()}));
            DungeonCopy back = CopyIndex.load(edited).byId(copy.id());
            check(back != null && back.parts().vaults().equals(List.of(vault)), "a saved vault outside the bounds was kept: " + (back == null ? null : back.parts().vaults()));
            // parts saved before vaults existed load with none
            check(new CopyParts(List.of(), null, null, List.of(), "", List.of()).vaults().isEmpty(), "the old form has vaults");
        } finally {
            index.remove(copy.id());
        }
        h.succeed();
    }

    /**
     * Saves the index, loads it and saves it again: the copy comes back with its vaults, and its own saved entry is the
     * same in both saves (D459). Only its entry is compared: the level's index saves some lists in the order of hash
     * maps, which differs once copies have been removed ({@link SavedCopyEntryGameTests}). Returns the first save.
     */
    static CompoundTag savedAndLoaded(CopyIndex index, DungeonCopy copy) {
        CompoundTag saved = index.save(new CompoundTag());
        CopyIndex loaded = CopyIndex.load(saved.copy());
        check(loaded.byId(copy.id()) != null && loaded.byId(copy.id()).parts().vaults().equals(copy.parts().vaults()), "the vault did not survive a save and load");
        String diff = SavedCopyEntryGameTests.differences(saved, loaded.save(new CompoundTag()), copy.id());
        check(diff.isEmpty(), "copy " + copy.id() + " saves differently after a load: " + diff);
        return saved;
    }

    private static int findCopy(CompoundTag saved, int id) {
        net.minecraft.nbt.ListTag list = saved.getList("copies", 10);
        for (int i = 0; i < list.size(); i++) if (list.getCompound(i).getInt("id") == id) return i;
        throw new net.minecraft.gametest.framework.GameTestAssertException("copy " + id + " is not in the saved index: " + saved);
    }

    @GameTest(template = EMPTY)
    public void a_vault_door_has_no_recipe(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        int checked = 0;
        for (Recipe<?> recipe : level.getRecipeManager().getRecipes()) {
            checked++;
            ItemStack out = recipe.getResultItem(level.registryAccess());
            for (VaultDoorBlock b : DungeonBlocks.vaultDoors()) check(!out.is(b.asItem()), recipe.getId() + " makes " + out);
        }
        check(checked > 100, "only " + checked + " recipes were found: the recipe list was not read");
        h.succeed();
    }
}
