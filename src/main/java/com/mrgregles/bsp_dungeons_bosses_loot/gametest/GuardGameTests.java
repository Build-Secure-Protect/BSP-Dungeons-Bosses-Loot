package com.mrgregles.bsp_dungeons_bosses_loot.gametest;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyIndex;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyParts;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopySeals;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.DungeonCopy;
import com.mrgregles.bsp_dungeons_bosses_loot.guard.GuardKinds;
import com.mrgregles.bsp_dungeons_bosses_loot.guard.Guards;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.TrapNearby;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.CopySealGameTests.check;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.CopySealGameTests.wholeBox;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.DungeonStructureGameTests.Copy;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.DungeonStructureGameTests.far;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.DungeonStructureGameTests.fillLand;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.DungeonStructureGameTests.hold;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.DungeonStructureGameTests.release;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.LandFluidSealGameTests.set;

/**
 * A dungeon copy's guards (DBL-3e; D35, D36, D75, D338, D398 to D404): each guard spot wakes once, the first time a
 * survival or adventure player stands inside the copy within 16 blocks of it with its land loaded, and spawns one or two
 * of its dungeon's kinds there; a spot that cannot spawn waits; never in an arena copy, never from a spawner; a guard
 * never despawns, picks up nothing and drops only its kind's loot, once; at the boss's return only the spots whose guards
 * are all gone wait again; guards have no part in the seal; nothing loads a chunk.
 *
 * <p>The tests in the test box register keyed copies with guard spots on a stone floor and freeze the guards they spawn
 * (no AI), so none walks into a neighbouring test. The two in far land stand as in {@link DungeonStructureGameTests}
 * (slots 20 and 21 of its strips), in its batch.
 */
@GameTestHolder(BspDungeonsBossesLoot.MODID)
@PrefixGameTestTemplate(false)
@Mod.EventBusSubscriber(modid = BspDungeonsBossesLoot.MODID)
public class GuardGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;
    private static final Set<EntityType<?>> OVERWORLD = Set.of(EntityType.HUSK, EntityType.STRAY);
    private static final Set<EntityType<?>> CARVERS = Set.of(EntityType.HUSK, EntityType.CAVE_SPIDER);

    // ---- watching chunks load and unload (nothing of the guards may load one) -----------------------------------------

    private static final Set<Long> WATCHED = ConcurrentHashMap.newKeySet();
    private static final Set<Long> LOADED = ConcurrentHashMap.newKeySet();
    private static final Set<Long> UNLOADED = ConcurrentHashMap.newKeySet();

    @SubscribeEvent
    public static void onChunkLoad(ChunkEvent.Load event) {
        if (event.getLevel() instanceof ServerLevel && event.getChunk() instanceof LevelChunk c && WATCHED.contains(c.getPos().toLong()) && LOADED.add(c.getPos().toLong())) {
            BspDungeonsBossesLoot.LOGGER.info("DBL-3e test: the watched chunk {} loaded", c.getPos(), new Throwable("loaded here"));
        }
    }

    @SubscribeEvent
    public static void onChunkUnload(ChunkEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel && event.getChunk() instanceof LevelChunk c && WATCHED.contains(c.getPos().toLong())) UNLOADED.add(c.getPos().toLong());
    }

    // ---- helpers -------------------------------------------------------------------------------------------------------

    /** A key no structure is registered under and that names no dungeon file: the copy's guards are its dimension's kinds. */
    static String key(GameTestHelper h, String name) {
        BlockPos o = h.absolutePos(BlockPos.ZERO);
        return "test|dbl_guards_" + name + "|" + o.getX() + "," + o.getY() + "," + o.getZ() + "|" + Long.toHexString(System.nanoTime());
    }

    /** Registers a copy over the whole test box with guard spots at {@code rel}, on a stone floor (y 0). */
    static DungeonCopy register(GameTestHelper h, String name, boolean arena, BlockPos... rel) {
        BoundingBox box = wholeBox(h);
        for (int x = 0; x <= 23; x++) for (int z = 0; z <= 23; z++) set(h.getLevel(), h.absolutePos(new BlockPos(x, 0, z)), Blocks.STONE.defaultBlockState());
        List<BlockPos> spots = new ArrayList<>();
        for (BlockPos r : rel) spots.add(h.absolutePos(r));
        return CopyIndex.get(h.getLevel()).register(key(h, name), box, arena, List.of(), null, List.of(), CopyParts.NONE, spots);
    }

    static ServerPlayer player(GameTestHelper h, GameType mode, BlockPos rel) {
        ServerPlayer p = MockPlayers.serverPlayer(h, mode);
        BlockPos abs = h.absolutePos(rel);
        p.moveTo(abs.getX() + 0.5, abs.getY(), abs.getZ() + 0.5, 0, 0);
        return p;
    }

    /** One check of the guards with {@code player} standing where it is (counted only for spots inside the test box). */
    static int wakeWith(GameTestHelper h, ServerPlayer player) {
        TrapNearby.addPlayerForTests(player, AABB.of(wholeBox(h)));
        try {
            return Guards.wake(h.getLevel());
        } finally {
            TrapNearby.removePlayerForTests(player);
        }
    }

    /** The living guards of the copy's spot, as creatures of the level (frozen, so none walks out of the test box). */
    static List<Mob> guards(ServerLevel level, DungeonCopy copy, int spot) {
        List<Mob> out = new ArrayList<>();
        for (UUID id : CopyIndex.get(level).livingGuards(copy.id(), spot)) {
            Entity e = level.getEntity(id);
            if (!(e instanceof Mob m)) throw new GameTestAssertException("spot " + spot + "'s living guard " + id + " is not in the level: " + e);
            m.setNoAi(true);
            out.add(m);
        }
        return out;
    }

    /** Checks a fresh guard: one of {@code kinds}, standing on its spot, marked, settled as D402 and D403 say, not from a spawner. */
    static void checkGuard(ServerLevel level, Mob m, DungeonCopy copy, int spot, Set<EntityType<?>> kinds) {
        BlockPos at = CopyIndex.get(level).guardSpots(copy.id()).get(spot);
        check(kinds.contains(m.getType()), "spot " + spot + " spawned a " + BuiltInRegistries.ENTITY_TYPE.getKey(m.getType()) + ", not one of " + kinds);
        check(m.blockPosition().equals(at), "spot " + spot + "'s guard stands at " + m.blockPosition() + ", not " + at);
        Guards.Mark mark = Guards.markOf(m);
        check(mark != null && mark.copy() == copy.id() && mark.spot() == spot && mark.dimension() == level.dimension(), "spot " + spot + "'s guard is marked " + mark);
        check(m.isPersistenceRequired(), "a guard may despawn");
        check(!m.canPickUpLoot(), "a guard picks up items");
        // never from a spawner (a cave spider's own setup records no spawn type at all)
        check(m.getSpawnType() != MobSpawnType.SPAWNER, "a guard spawned from a spawner");
        check(!m.isBaby() && !m.isPassenger() && !m.isVehicle(), "a guard is a baby or a jockey");
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            if (slot.getType() == EquipmentSlot.Type.ARMOR) check(m.getItemBySlot(slot).isEmpty(), "a guard wears " + m.getItemBySlot(slot));
        }
        CompoundTag saved = m.saveWithoutId(new CompoundTag());
        for (String list : List.of("HandDropChances", "ArmorDropChances")) {
            ListTag chances = saved.getList(list, Tag.TAG_FLOAT);
            for (int i = 0; i < chances.size(); i++) check(chances.getFloat(i) == 0f, "a guard's " + list + " are " + chances);
        }
    }

    /** The guards of {@code copy} in {@code area} (never a neighbouring test's). */
    static int guardsIn(ServerLevel level, AABB area, DungeonCopy copy) {
        return level.getEntitiesOfClass(Mob.class, area, m -> ours(m, copy)).size();
    }

    static boolean ours(Entity e, DungeonCopy copy) {
        Guards.Mark mark = Guards.markOf(e);
        return mark != null && mark.copy() == copy.id() && mark.dimension() == e.level().dimension();
    }

    static void discardGuards(ServerLevel level, AABB area, DungeonCopy copy) {
        for (Mob m : level.getEntitiesOfClass(Mob.class, area, m -> ours(m, copy))) m.discard();
    }

    static void tidy(GameTestHelper h, DungeonCopy copy) {
        discardGuards(h.getLevel(), AABB.of(wholeBox(h)).inflate(8), copy);
        for (Entity e : h.getLevel().getEntities((Entity) null, AABB.of(wholeBox(h)), e -> e instanceof ItemEntity || e instanceof ExperienceOrb)) e.discard();
        TrapReturnGameTests.tidy(h, copy);
    }

    // ---- the tests -----------------------------------------------------------------------------------------------------

    @GameTest(template = EMPTY)
    public void a_guard_spot_wakes_once_for_the_first_survival_or_adventure_player_within_16_blocks_inside_the_copy(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        check(level.getDifficulty() != Difficulty.PEACEFUL, "the test world is peaceful (the test proves nothing)");
        DungeonCopy copy = register(h, "wake", false, new BlockPos(2, 1, 2), new BlockPos(21, 1, 21));
        CopyIndex index = CopyIndex.get(level);
        try {
            check(index.waitingGuardSpots(copy.id()).equals(List.of(0, 1)), "a new copy's spots waiting: " + index.waitingGuardSpots(copy.id()));
            // creative and spectator players never wake one, beside it or not
            for (GameType mode : List.of(GameType.CREATIVE, GameType.SPECTATOR)) {
                wakeWith(h, player(h, mode, new BlockPos(2, 1, 4)));
                check(index.waitingGuardSpots(copy.id()).size() == 2, "a " + mode.getName() + " player woke a spot");
            }
            // outside the copy's bounds, within 16 blocks: nothing
            wakeWith(h, player(h, GameType.SURVIVAL, new BlockPos(-2, 1, 2)));
            check(index.waitingGuardSpots(copy.id()).size() == 2, "a player outside the copy woke a spot");
            // inside, 17 blocks from the first spot and 19 from the second: nothing
            wakeWith(h, player(h, GameType.SURVIVAL, new BlockPos(2, 1, 19)));
            check(index.waitingGuardSpots(copy.id()).size() == 2 && guardsIn(level, AABB.of(wholeBox(h)).inflate(8), copy) == 0, "a player more than 16 blocks away woke a spot");
            // 14.5 blocks from the first: it wakes, the second does not
            ServerPlayer first = player(h, GameType.SURVIVAL, new BlockPos(2, 1, 17));
            wakeWith(h, first);
            check(index.waitingGuardSpots(copy.id()).equals(List.of(1)), "after the first player came near the first spot, waiting: " + index.waitingGuardSpots(copy.id()));
            List<Mob> g0 = guards(level, copy, 0);
            check(g0.size() == 1 || g0.size() == 2, "the first spot spawned " + g0.size() + " guards");
            for (Mob m : g0) checkGuard(level, m, copy, 0, OVERWORLD);
            // once, whoever comes: the same player again, a new player beside it, a later check
            wakeWith(h, first);
            wakeWith(h, player(h, GameType.SURVIVAL, new BlockPos(2, 1, 3)));
            check(guards(level, copy, 0).size() == g0.size() && guardsIn(level, AABB.of(wholeBox(h)).inflate(8), copy) == g0.size(), "the first spot spawned again for a later player");
            // an adventure player wakes the second
            wakeWith(h, player(h, GameType.ADVENTURE, new BlockPos(20, 1, 12)));
            check(index.waitingGuardSpots(copy.id()).isEmpty(), "an adventure player did not wake the second spot");
            List<Mob> g1 = guards(level, copy, 1);
            for (Mob m : g1) checkGuard(level, m, copy, 1, OVERWORLD);
            check(guardsIn(level, AABB.of(wholeBox(h)).inflate(8), copy) == g0.size() + g1.size(), "more creatures are marked as guards than the spots spawned");
            // never from a spawner: none stands in the copy
            for (BlockPos p : BlockPos.betweenClosed(copy.box().minX(), copy.box().minY(), copy.box().minZ(), copy.box().maxX(), copy.box().maxY(), copy.box().maxZ())) {
                check(!level.getBlockState(p).is(Blocks.SPAWNER), "a spawner stands at " + p);
            }
        } finally {
            tidy(h, copy);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void a_spot_spawns_one_or_two_guards_at_even_odds_each_of_its_kinds(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        // 40 spots within 16 blocks of the box's middle
        List<BlockPos> rel = new ArrayList<>();
        for (int x = 1; x <= 22; x += 3) for (int z = 2; z <= 20; z += 4) rel.add(new BlockPos(x, 1, z));
        DungeonCopy copy = register(h, "odds", false, rel.toArray(new BlockPos[0]));
        CopyIndex index = CopyIndex.get(level);
        try {
            check(rel.size() == 40, "the test has " + rel.size() + " spots");
            wakeWith(h, player(h, GameType.SURVIVAL, new BlockPos(12, 1, 12)));
            check(index.waitingGuardSpots(copy.id()).isEmpty(), "spots still wait: " + index.waitingGuardSpots(copy.id()));
            int twos = 0;
            Set<EntityType<?>> seen = new HashSet<>();
            for (int s = 0; s < rel.size(); s++) {
                List<Mob> g = guards(level, copy, s);
                check(g.size() == 1 || g.size() == 2, "spot " + s + " spawned " + g.size() + " guards");
                if (g.size() == 2) twos++;
                for (Mob m : g) {
                    checkGuard(level, m, copy, s, OVERWORLD);
                    seen.add(m.getType());
                }
            }
            // even odds: 40 spots give 20 twos on average; 8 to 32 holds but for about one run in ten thousand
            check(twos >= 8 && twos <= 32, twos + " of 40 spots spawned two guards");
            check(seen.equals(OVERWORLD), "the 40 spots spawned only " + seen);
        } finally {
            tidy(h, copy);
        }
        h.succeed();
    }

    /** In a batch of its own: the other guard tests' own checks would wake its spot too. */
    @GameTest(template = EMPTY, timeoutTicks = 100, batch = "dbl_guard_tick")
    public void the_server_looks_at_the_spots_every_second_with_no_call_of_the_tests_own(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        DungeonCopy copy = register(h, "tick", false, new BlockPos(4, 1, 4));
        CopyIndex index = CopyIndex.get(level);
        ServerPlayer p = player(h, GameType.SURVIVAL, new BlockPos(4, 1, 8));
        TrapNearby.addPlayerForTests(p, AABB.of(wholeBox(h)));
        h.startSequence()
                .thenWaitUntil(() -> {
                    if (index.guardSpotWaiting(copy.id(), 0)) throw new GameTestAssertException("the spot has not woken by itself yet");
                })
                .thenExecute(() -> {
                    try {
                        check(!guards(level, copy, 0).isEmpty(), "the spot woke with no guard");
                        check(h.getTick() <= Guards.CHECK_TICKS + 2, "the spot woke only after " + h.getTick() + " ticks");
                    } finally {
                        TrapNearby.removePlayerForTests(p);
                        tidy(h, copy);
                    }
                })
                .thenSucceed();
    }

    @GameTest(template = EMPTY)
    public void a_spot_that_cannot_spawn_now_waits_and_spawns_once_it_can(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        Difficulty was = level.getDifficulty();
        check(was != Difficulty.PEACEFUL, "the test world is peaceful (the test proves nothing)");
        DungeonCopy copy = register(h, "blocked", false, new BlockPos(2, 1, 2), new BlockPos(12, 1, 2));
        CopyIndex index = CopyIndex.get(level);
        ServerPlayer p = player(h, GameType.SURVIVAL, new BlockPos(7, 1, 6));
        BlockPos head = h.absolutePos(new BlockPos(2, 2, 2));
        try {
            set(level, head, Blocks.STONE.defaultBlockState());
            // peaceful: neither spawns, both wait (set and put back within this tick, before any mob of the level ticks)
            level.getServer().setDifficulty(Difficulty.PEACEFUL, true);
            try {
                wakeWith(h, p);
            } finally {
                level.getServer().setDifficulty(was, true);
            }
            check(index.waitingGuardSpots(copy.id()).equals(List.of(0, 1)) && guardsIn(level, AABB.of(wholeBox(h)).inflate(8), copy) == 0, "a spot spawned in peaceful");
            // a block in the first spot's head room: it waits, the second spawns
            wakeWith(h, p);
            check(index.waitingGuardSpots(copy.id()).equals(List.of(0)), "with the first spot's head walled in, waiting: " + index.waitingGuardSpots(copy.id()));
            check(guards(level, copy, 0).isEmpty() && !guards(level, copy, 1).isEmpty(), "the walled-in spot spawned, or the free one did not");
            wakeWith(h, p);
            check(index.guardSpotWaiting(copy.id(), 0), "the walled-in spot stopped waiting");
            // the block taken away: it spawns at the next check
            set(level, head, Blocks.AIR.defaultBlockState());
            wakeWith(h, p);
            check(index.waitingGuardSpots(copy.id()).isEmpty(), "the freed spot did not spawn");
            for (Mob m : guards(level, copy, 0)) checkGuard(level, m, copy, 0, OVERWORLD);
        } finally {
            if (level.getDifficulty() != was) level.getServer().setDifficulty(was, true);
            tidy(h, copy);
        }
        h.succeed();
    }

    /**
     * The experience the orbs in {@code area} hold, leaving out those in {@code older}: each orb's value times its count,
     * since vanilla merges orbs of one value into one orb that keeps how many it is (DBL-T2, D597).
     */
    static int experience(ServerLevel level, AABB area, Set<UUID> older) {
        int sum = 0;
        for (ExperienceOrb o : level.getEntitiesOfClass(ExperienceOrb.class, area, e -> !older.contains(e.getUUID()))) sum += o.getValue() * orbs(o);
        return sum;
    }

    /** How many orbs the orb {@code o} is (1 unless others merged into it), read from its saved tag. */
    static int orbs(ExperienceOrb o) {
        CompoundTag t = o.saveWithoutId(new CompoundTag());
        check(t.contains("Count", Tag.TAG_INT), "an experience orb saves no count: " + t);
        return Math.max(1, t.getInt("Count"));
    }

    @GameTest(template = EMPTY)
    public void merged_experience_orbs_are_counted_whole(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        AABB area = new AABB(h.absolutePos(new BlockPos(3, 2, 3))).inflate(1);
        Set<UUID> older = new HashSet<>();
        for (Entity e : level.getEntities((Entity) null, area, e -> e instanceof ExperienceOrb)) older.add(e.getUUID());
        Vec3 at = Vec3.atCenterOf(h.absolutePos(new BlockPos(3, 2, 3)));
        ExperienceOrb one = new ExperienceOrb(level, at.x, at.y, at.z, 3), merged = new ExperienceOrb(level, at.x, at.y, at.z, 3);
        // two orbs of 3 merged into one, as vanilla's merge leaves it: one orb of value 3, count 2
        CompoundTag t = merged.saveWithoutId(new CompoundTag());
        t.putInt("Count", 2);
        merged.load(t);
        try {
            one.setNoGravity(true);
            merged.setNoGravity(true);
            level.addFreshEntity(one);
            level.addFreshEntity(merged);
            check(merged.getValue() == 3 && orbs(merged) == 2 && orbs(one) == 1, "the orbs read value " + merged.getValue() + ", counts " + orbs(merged) + " and " + orbs(one));
            check(experience(level, area, older) == 9, "the orbs hold " + experience(level, area, older) + " experience, not 9");
        } finally {
            one.discard();
            merged.discard();
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 200)
    public void a_guard_drops_its_kinds_loot_and_experience_once_never_what_it_holds_and_its_spot_spawns_no_more(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        DungeonCopy copy = register(h, "drops", false, new BlockPos(5, 1, 5));
        CopyIndex index = CopyIndex.get(level);
        BlockPos spot = h.absolutePos(new BlockPos(5, 1, 5));
        // the stray's drops land beside it; nothing a neighbouring test drops reaches 3 blocks round the spot, and what lies there before the kill is never counted
        AABB area = new AABB(spot).inflate(3);
        Set<UUID> older = new HashSet<>();
        for (Entity e : level.getEntities((Entity) null, area, e -> e instanceof ItemEntity || e instanceof ExperienceOrb)) older.add(e.getUUID());
        ServerPlayer killer = player(h, GameType.SURVIVAL, new BlockPos(5, 1, 8));
        // a stray, as a spot spawns it: it holds a bow (its kind's), which must never drop
        Mob stray = Guards.spawnOne(level, EntityType.STRAY, spot, copy.id(), 0);
        check(stray != null, "no stray spawned");
        index.guardsSpawned(copy.id(), 0, List.of(stray.getUUID()));
        stray.setNoAi(true);
        checkGuard(level, stray, copy, 0, Set.of(EntityType.STRAY));
        check(stray.getMainHandItem().is(Items.BOW), "the stray holds " + stray.getMainHandItem() + ", not its bow (the test proves nothing)");
        // a kind that may come armoured: settled, it wears nothing, and keeps what it holds without dropping it
        Zombie armoured = EntityType.ZOMBIE.create(level);
        armoured.setItemSlot(EquipmentSlot.HEAD, new net.minecraft.world.item.ItemStack(Items.IRON_HELMET));
        armoured.setItemSlot(EquipmentSlot.FEET, new net.minecraft.world.item.ItemStack(Items.IRON_BOOTS));
        armoured.setItemSlot(EquipmentSlot.MAINHAND, new net.minecraft.world.item.ItemStack(Items.IRON_SWORD));
        armoured.setDropChance(EquipmentSlot.MAINHAND, 2f);
        armoured.setCanPickUpLoot(true);
        Guards.settle(armoured);
        check(!armoured.canPickUpLoot() && armoured.isPersistenceRequired(), "a settled guard picks up items or may despawn");
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            if (slot.getType() == EquipmentSlot.Type.ARMOR) check(armoured.getItemBySlot(slot).isEmpty(), "a settled guard wears " + armoured.getItemBySlot(slot));
        }
        check(armoured.getMainHandItem().is(Items.IRON_SWORD), "a settled guard lost what it holds");
        ListTag hand = armoured.saveWithoutId(new CompoundTag()).getList("HandDropChances", Tag.TAG_FLOAT);
        check(hand.getFloat(0) == 0f && hand.getFloat(1) == 0f, "a settled guard's hand drop chances are " + hand);
        armoured.discard();
        stray.hurt(level.damageSources().playerAttack(killer), 1000f);
        int[] first = new int[2];
        h.startSequence()
                .thenExecuteAfter(25, () -> {
                    try {
                        check(stray.isRemoved(), "the dead stray is still in the level");
                        check(index.livingGuards(copy.id(), 0).isEmpty(), "the dead stray still counts as living");
                        check(!index.guardSpotWaiting(copy.id(), 0), "the spot waits again before the boss's return");
                        List<ItemEntity> items = level.getEntitiesOfClass(ItemEntity.class, area, e -> !older.contains(e.getUUID()));
                        for (ItemEntity e : items) {
                            check(e.getItem().is(Items.ARROW) || e.getItem().is(Items.BONE) || e.getItem().is(Items.TIPPED_ARROW), "the stray dropped " + e.getItem());
                        }
                        first[0] = items.stream().mapToInt(e -> e.getItem().getCount()).sum();
                        first[1] = experience(level, area, older);
                        check(first[1] > 0, "a stray killed by a player gave no experience");
                        // a player near, check after check: the spent spot spawns nothing more
                        wakeWith(h, killer);
                    } catch (RuntimeException e) {
                        tidy(h, copy);
                        throw e;
                    }
                })
                .thenExecuteAfter(2, () -> wakeWith(h, killer))
                .thenExecuteAfter(25, () -> {
                    try {
                        check(guardsIn(level, area, copy) == 0, "the spent spot spawned again");
                        int items = level.getEntitiesOfClass(ItemEntity.class, area, e -> !older.contains(e.getUUID())).stream().mapToInt(e -> e.getItem().getCount()).sum();
                        int xp = experience(level, area, older);
                        check(items == first[0] && xp == first[1], "drops came again: items " + first[0] + " then " + items + ", experience " + first[1] + " then " + xp);
                    } finally {
                        tidy(h, copy);
                    }
                })
                .thenSucceed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 200)
    public void at_the_return_only_spots_whose_guards_are_all_gone_wait_again_and_guards_never_move_the_seal(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        DungeonCopy copy = register(h, "return", false, new BlockPos(3, 1, 3), new BlockPos(11, 1, 3), new BlockPos(19, 1, 3));
        CopyIndex index = CopyIndex.get(level);
        AABB area = AABB.of(wholeBox(h)).inflate(8);
        ServerPlayer p = player(h, GameType.SURVIVAL, new BlockPos(11, 1, 8));
        wakeWith(h, p);
        check(index.waitingGuardSpots(copy.id()).isEmpty(), "not every spot woke: " + index.waitingGuardSpots(copy.id()));
        List<Mob> g0 = guards(level, copy, 0), g1 = guards(level, copy, 1), g2 = guards(level, copy, 2);
        Set<UUID> kept = Set.copyOf(index.livingGuards(copy.id(), 2));
        check(index.isSealed(copy.id()), "the copy is not sealed");
        g0.forEach(Entity::kill);        // killed
        g1.forEach(Entity::discard);     // taken out of the world
        h.startSequence()
                .thenExecuteAfter(25, () -> {
                    try {
                        check(index.livingGuards(copy.id(), 0).isEmpty() && index.livingGuards(copy.id(), 1).isEmpty(), "killed or taken-out guards still count as living");
                        check(index.livingGuards(copy.id(), 2).equals(kept), "the third spot's living guards changed: " + index.livingGuards(copy.id(), 2));
                        check(index.waitingGuardSpots(copy.id()).isEmpty(), "a spot waits again before the return");
                        // D404: guards keep nothing shut and open nothing
                        check(index.isSealed(copy.id()), "killing guards moved the seal");
                        CopySeals.bossSlain(level, copy.id());
                        check(!index.isSealed(copy.id()), "a living guard kept the slain boss's seal shut");
                        // the return: the first two spots wait, the third (its guards alive) does not; nothing spawns at once
                        int before = guardsIn(level, area, copy);
                        CopySeals.bossReturned(level, copy.id());
                        check(index.waitingGuardSpots(copy.id()).equals(List.of(0, 1)), "after the return, waiting: " + index.waitingGuardSpots(copy.id()));
                        check(guardsIn(level, area, copy) == before, "the return itself spawned guards");
                        // the next check with a player near: the two spawn again, the third is not doubled
                        wakeWith(h, p);
                        check(index.waitingGuardSpots(copy.id()).isEmpty(), "the waiting spots did not spawn");
                        for (int s : List.of(0, 1)) for (Mob m : guards(level, copy, s)) checkGuard(level, m, copy, s, OVERWORLD);
                        check(index.livingGuards(copy.id(), 2).equals(kept) && guards(level, copy, 2).size() == kept.size(), "the third spot was doubled");
                        // a second return with every guard alive: nothing waits
                        CopySeals.bossReturned(level, copy.id());
                        check(index.waitingGuardSpots(copy.id()).isEmpty(), "a return with every guard alive made spots wait: " + index.waitingGuardSpots(copy.id()));
                    } finally {
                        tidy(h, copy);
                    }
                })
                .thenSucceed();
    }

    @GameTest(template = EMPTY)
    public void an_arena_copys_guard_spots_never_spawn_even_after_the_return(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        DungeonCopy copy = register(h, "arena", true, new BlockPos(2, 1, 2), new BlockPos(6, 1, 2));
        CopyIndex index = CopyIndex.get(level);
        try {
            check(copy.arena() && index.guardSpots(copy.id()).size() == 2, "the arena copy's spots were not kept");
            check(index.waitingGuardSpots(copy.id()).isEmpty(), "an arena copy's spots wait");
            ServerPlayer p = player(h, GameType.SURVIVAL, new BlockPos(4, 1, 4));
            wakeWith(h, p);
            check(Guards.spawn(level, index, copy, 0).isEmpty(), "an arena copy's spot spawned when asked straight");
            CopySeals.bossReturned(level, copy.id());
            check(index.waitingGuardSpots(copy.id()).isEmpty(), "an arena copy's spots wait after the return");
            wakeWith(h, p);
            check(guardsIn(level, AABB.of(wholeBox(h)).inflate(8), copy) == 0, "an arena copy spawned guards");
        } finally {
            tidy(h, copy);
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 100)
    public void a_guard_that_changes_into_another_creature_keeps_its_spot(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        DungeonCopy copy = register(h, "convert", false, new BlockPos(5, 1, 5));
        CopyIndex index = CopyIndex.get(level);
        Mob husk = Guards.spawnOne(level, EntityType.HUSK, h.absolutePos(new BlockPos(5, 1, 5)), copy.id(), 0);
        check(husk != null, "no husk spawned");
        index.guardsSpawned(copy.id(), 0, List.of(husk.getUUID()));
        husk.setNoAi(true);
        // as a husk drowning becomes a zombie
        Zombie zombie = husk.convertTo(EntityType.ZOMBIE, true);
        check(zombie != null, "the husk did not convert");
        ForgeEventFactory.onLivingConvert(husk, zombie);
        zombie.setNoAi(true);
        try {
            check(husk.isRemoved(), "the converted husk is still in the level");
            check(index.livingGuards(copy.id(), 0).equals(Set.of(zombie.getUUID())), "the spot's living guards are " + index.livingGuards(copy.id(), 0) + ", not the zombie");
            Guards.Mark mark = Guards.markOf(zombie);
            check(mark != null && mark.copy() == copy.id() && mark.spot() == 0, "the zombie is marked " + mark);
            check(zombie.isPersistenceRequired() && !zombie.canPickUpLoot(), "the zombie is not settled as a guard");
            CopySeals.bossReturned(level, copy.id());
            check(!index.guardSpotWaiting(copy.id(), 0), "the spot waits again though its guard lives on as a zombie");
        } catch (RuntimeException e) {
            tidy(h, copy);
            throw e;
        }
        zombie.discard();
        h.startSequence().thenExecuteAfter(1, () -> {
            try {
                check(index.livingGuards(copy.id(), 0).isEmpty(), "the taken-out zombie still counts as living");
                CopySeals.bossReturned(level, copy.id());
                check(index.guardSpotWaiting(copy.id(), 0), "the spot does not wait once its zombie is gone");
            } finally {
                tidy(h, copy);
            }
        }).thenSucceed();
    }

    @GameTest(template = EMPTY)
    public void the_guard_spots_waiting_and_their_living_guards_are_saved_and_read_back(GameTestHelper h) {
        CopyIndex index = new CopyIndex();
        BoundingBox box = new BoundingBox(9000, 0, 9000, 9030, 20, 9030);
        List<BlockPos> spots = List.of(new BlockPos(9001, 1, 9001), new BlockPos(9010, 1, 9001), new BlockPos(9020, 1, 9001));
        DungeonCopy copy = index.register("test|save|9000|1", box, false, List.of(), null, List.of(), CopyParts.NONE, spots);
        DungeonCopy arena = index.register("test|save|9500|2", new BoundingBox(9500, 0, 9500, 9510, 10, 9510), true, List.of(), null, List.of(), CopyParts.NONE,
                List.of(new BlockPos(9501, 1, 9501)));
        UUID a = UUID.randomUUID(), b = UUID.randomUUID(), c = UUID.randomUUID(), d = UUID.randomUUID();
        index.guardsSpawned(copy.id(), 1, List.of(a, b));
        index.guardsSpawned(copy.id(), 2, List.of(c));
        index.guardGone(copy.id(), 1, a);
        index.guardConverted(copy.id(), 2, c, d);
        CompoundTag saved = index.save(new CompoundTag());
        CopyIndex back = CopyIndex.load(saved);
        DungeonCopy again = back.byKey("test|save|9000|1");
        check(again != null, "the copy did not read back");
        check(back.guardSpots(again.id()).equals(spots), "the spots read back as " + back.guardSpots(again.id()));
        check(back.waitingGuardSpots(again.id()).equals(List.of(0)), "waiting read back as " + back.waitingGuardSpots(again.id()));
        check(back.livingGuards(again.id(), 1).equals(Set.of(b)) && back.livingGuards(again.id(), 2).equals(Set.of(d)) && back.livingGuards(again.id(), 0).isEmpty(),
                "living guards read back as " + back.livingGuards(again.id(), 0) + " " + back.livingGuards(again.id(), 1) + " " + back.livingGuards(again.id(), 2));
        DungeonCopy arenaBack = back.byKey("test|save|9500|2");
        check(arenaBack != null && back.waitingGuardSpots(arenaBack.id()).isEmpty() && back.guardSpots(arenaBack.id()).size() == 1, "the arena copy's spots read back wrong");
        // every spot spent: nothing waits after reading back (not taken for an old save)
        index.guardsSpawned(copy.id(), 0, List.of(UUID.randomUUID()));
        CopyIndex spent = CopyIndex.load(index.save(new CompoundTag()));
        check(spent.waitingGuardSpots(spent.byKey("test|save|9000|1").id()).isEmpty(), "a copy with every spot spent read back with spots waiting");
        // a copy saved before guards spawned (no waiting list): every spot waits; an arena copy's none
        for (Tag t : saved.getList("keys", Tag.TAG_COMPOUND)) {
            ((CompoundTag) t).remove("guards_waiting");
            ((CompoundTag) t).remove("guards_alive");
        }
        CopyIndex old = CopyIndex.load(saved);
        check(old.waitingGuardSpots(old.byKey("test|save|9000|1").id()).equals(List.of(0, 1, 2)), "an older save's spots do not all wait");
        check(old.waitingGuardSpots(old.byKey("test|save|9500|2").id()).isEmpty(), "an older save's arena copy has spots waiting");
        // a removed copy forgets its spots' state
        index.remove(copy.id());
        check(index.waitingGuardSpots(copy.id()).isEmpty() && index.livingGuardCount(copy.id()) == 0, "a removed copy kept its guards' state");
        check(arena.arena(), "the arena copy is not one");
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void each_dungeon_has_its_guard_kinds_and_a_dungeon_with_none_its_dimensions(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        // the test copy's structure (registered: its file's folder) and a key naming a Carvers' Deep file (not registered)
        String placed = level.dimension().location() + "|" + DungeonStructureGameTests.STRUCTURE + "|0,0,0|1";
        String named = level.dimension().location() + "|bsp_dungeons_bosses_loot:carvers_deep/elsewhere|0,0,0|1";
        for (String key : List.of(placed, named)) check(Set.copyOf(GuardKinds.of(level, key)).equals(CARVERS) && GuardKinds.of(level, key).size() == 2, key + " gives " + GuardKinds.of(level, key));
        // no list of its own: its dimension's
        check(Set.copyOf(GuardKinds.of(level, null)).equals(OVERWORLD), "a keyless overworld copy gives " + GuardKinds.of(level, null));
        check(Set.copyOf(GuardKinds.of(level, key(h, "kinds"))).equals(OVERWORLD), "an unknown dungeon gives " + GuardKinds.of(level, key(h, "kinds")));
        ServerLevel nether = level.getServer().getLevel(Level.NETHER), end = level.getServer().getLevel(Level.END);
        check(nether != null && end != null, "the test server has no nether or end");
        check(Set.copyOf(GuardKinds.of(nether, null)).equals(Set.of(EntityType.WITHER_SKELETON, EntityType.PIGLIN_BRUTE)), "the nether gives " + GuardKinds.of(nether, null));
        check(Set.copyOf(GuardKinds.of(end, null)).equals(Set.of(EntityType.ENDERMITE, EntityType.SHULKER)), "the end gives " + GuardKinds.of(end, null));
        h.succeed();
    }

    // ---- far land: the test copy, and land not loaded ----------------------------------------------------------------------

    @GameTest(template = EMPTY, timeoutTicks = 400, batch = "dbl_copy_far")
    public void a_placed_copys_guard_spots_wake_as_a_player_walks_them_with_the_carvers_deeps_kinds(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        Copy c = new Copy(h, 2001L, far(h, 20, 0), 0);
        c.placeAll();
        CopyIndex index = CopyIndex.get(level);
        h.startSequence()
                .thenExecuteAfter(2, () -> {
                    DungeonCopy copy = c.registered();
                    check(index.guardSpots(copy.id()).size() == 8 && index.waitingGuardSpots(copy.id()).size() == 8, "the copy registered " + index.guardSpots(copy.id()).size() + " guard spots, "
                            + index.waitingGuardSpots(copy.id()).size() + " waiting");
                })
                .thenWaitUntil(() -> {
                    for (BlockPos s : index.guardSpots(c.registered().id())) {
                        if (!level.areEntitiesLoaded(ChunkPos.asLong(s))) throw new GameTestAssertException("the copy's land's creatures are not loaded yet");
                    }
                })
                .thenExecute(() -> {
                    try {
                        DungeonCopy copy = c.registered();
                        List<BlockPos> spots = index.guardSpots(copy.id());
                        Set<Integer> woken = new HashSet<>();
                        int total = 0;
                        for (int i = 0; i < spots.size(); i++) {
                            ServerPlayer p = c.player(GameType.SURVIVAL, spots.get(i));
                            TrapNearby.addPlayerForTests(p, AABB.of(c.box).inflate(1));
                            try {
                                Guards.wake(level);
                            } finally {
                                TrapNearby.removePlayerForTests(p);
                            }
                            for (int s = 0; s < spots.size(); s++) {
                                boolean near = p.distanceToSqr(Vec3.atCenterOf(spots.get(s))) <= 16 * 16;
                                boolean waiting = index.guardSpotWaiting(copy.id(), s);
                                check(near ? !waiting : (waiting != woken.contains(s)), "with a player at spot " + i + ", spot " + s + (near ? " within 16 blocks still waits" : " farther off woke"));
                                if (near && woken.add(s)) {
                                    List<Mob> g = new ArrayList<>();
                                    for (UUID id : index.livingGuards(copy.id(), s)) g.add((Mob) level.getEntity(id));
                                    check(g.size() == 1 || g.size() == 2, "spot " + s + " spawned " + g.size() + " guards");
                                    for (Mob m : g) checkGuard(level, m, copy, s, CARVERS);
                                    total += g.size();
                                }
                            }
                        }
                        check(woken.size() == 8 && index.waitingGuardSpots(copy.id()).isEmpty(), "spots still waiting after the walk: " + index.waitingGuardSpots(copy.id()));
                        check(guardsIn(level, AABB.of(c.box).inflate(2), copy) == total && total >= 8 && total <= 16, "the copy holds " + guardsIn(level, AABB.of(c.box).inflate(2), copy) + " guards for " + total + " spawned");
                        for (BlockPos p : BlockPos.betweenClosed(c.box.minX(), c.box.minY(), c.box.minZ(), c.box.maxX(), c.box.maxY(), c.box.maxZ())) {
                            check(!level.getBlockState(p).is(Blocks.SPAWNER), "a spawner stands in the copy at " + p);
                        }
                        // the return with every guard alive: no spot waits, none spawns
                        CopySeals.bossReturned(level, copy.id());
                        check(index.waitingGuardSpots(copy.id()).isEmpty() && guardsIn(level, AABB.of(c.box).inflate(2), copy) == total, "the return with every guard alive changed the guards");
                    } finally {
                        c.finish();
                    }
                })
                .thenSucceed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 1600, batch = "dbl_copy_far")
    public void a_spot_in_land_not_loaded_loads_nothing_and_a_guard_in_unloaded_land_still_lives_at_the_return(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos spot = far(h, 21, 0);
        ChunkPos chunk = new ChunkPos(spot);
        check(!level.hasChunk(chunk.x, chunk.z), "the far chunk is loaded before the test");
        BoundingBox box = new BoundingBox(spot.getX() - 6, spot.getY() - 4, spot.getZ() - 6, spot.getX() + 6, spot.getY() + 6, spot.getZ() + 6);
        CopyIndex index = CopyIndex.get(level);
        DungeonCopy copy = index.register(key(h, "far"), box, false, List.of(), null, List.of(), CopyParts.NONE, List.of(spot));
        ServerPlayer p = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        p.moveTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 3.5, 0, 0);
        AABB counts = AABB.of(box).inflate(1);
        WATCHED.add(chunk.toLong());
        LOADED.remove(chunk.toLong());
        UNLOADED.remove(chunk.toLong());
        UUID[] guard = new UUID[1];
        Runnable wake = () -> {
            TrapNearby.addPlayerForTests(p, counts);
            try {
                Guards.wake(level);
            } finally {
                TrapNearby.removePlayerForTests(p);
            }
        };
        Runnable tidy = () -> {
            discardGuards(level, AABB.of(box).inflate(4), copy);
            if (level.hasChunk(chunk.x, chunk.z)) DungeonStructureGameTests.clear(level, box, false);
            index.remove(copy.id());
            release(level, chunk, 0);
            WATCHED.remove(chunk.toLong());
        };
        // a player near a spot whose land is not loaded: nothing is loaded, nothing spawns, the spot waits
        wake.run();
        check(!LOADED.contains(chunk.toLong()) && !level.hasChunk(chunk.x, chunk.z), "the check loaded the spot's chunk");
        check(index.guardSpotWaiting(copy.id(), 0), "a spot in land not loaded stopped waiting");
        // the land held (loaded, not ticking) and laid as ground; once its creatures are loaded the spot spawns
        hold(level, chunk, 0);
        DungeonStructureGameTests.clear(level, box, false);
        fillLand(level, box, spot.getY());
        h.startSequence()
                .thenWaitUntil(() -> {
                    if (!level.areEntitiesLoaded(chunk.toLong())) throw new GameTestAssertException("the far chunk's creatures are not loaded yet");
                })
                .thenExecute(() -> {
                    try {
                        wake.run();
                        check(!index.guardSpotWaiting(copy.id(), 0), "the loaded spot did not spawn");
                        List<UUID> living = List.copyOf(index.livingGuards(copy.id(), 0));
                        guard[0] = living.get(0);
                        // every guard but one taken out, so one stands in the land when it unloads
                        for (UUID id : living.subList(1, living.size())) level.getEntity(id).discard();
                        check(index.livingGuards(copy.id(), 0).equals(Set.of(guard[0])), "the taken-out guard still lives");
                        release(level, chunk, 0);
                    } catch (RuntimeException e) {
                        tidy.run();
                        throw e;
                    }
                })
                .thenWaitUntil(() -> {
                    if (!UNLOADED.contains(chunk.toLong())) throw new GameTestAssertException("the far chunk has not unloaded yet");
                })
                .thenExecute(() -> {
                    try {
                        check(!level.hasChunk(chunk.x, chunk.z), "the far chunk is still loaded");
                        check(index.livingGuards(copy.id(), 0).equals(Set.of(guard[0])), "the guard unloaded with its land counts as gone");
                        LOADED.remove(chunk.toLong());
                        CopySeals.bossReturned(level, copy.id());
                        wake.run();
                        check(!index.guardSpotWaiting(copy.id(), 0), "the return made the spot of a guard in unloaded land wait");
                        check(!LOADED.contains(chunk.toLong()) && !level.hasChunk(chunk.x, chunk.z), "the return or the check loaded the guard's chunk");
                        hold(level, chunk, 0); // the land again: the guard comes back from the world's save
                    } catch (RuntimeException e) {
                        tidy.run();
                        throw e;
                    }
                })
                .thenWaitUntil(() -> {
                    if (level.getEntity(guard[0]) == null) throw new GameTestAssertException("the guard is not back from the world's save yet");
                })
                .thenExecute(() -> {
                    try {
                        Entity back = level.getEntity(guard[0]);
                        Guards.Mark mark = Guards.markOf(back);
                        check(mark != null && mark.copy() == copy.id() && mark.spot() == 0 && ((Mob) back).isPersistenceRequired(), "the guard came back from the save as " + mark);
                        back.discard();
                        check(index.livingGuards(copy.id(), 0).isEmpty(), "the guard taken out after reloading still lives");
                        CopySeals.bossReturned(level, copy.id());
                        check(index.guardSpotWaiting(copy.id(), 0), "the spot does not wait once its guard is gone");
                    } finally {
                        tidy.run();
                    }
                })
                .thenSucceed();
    }
}
