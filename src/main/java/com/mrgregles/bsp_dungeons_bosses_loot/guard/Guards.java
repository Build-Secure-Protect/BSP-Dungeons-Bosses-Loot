package com.mrgregles.bsp_dungeons_bosses_loot.guard;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyIndex;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.DungeonCopy;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.TrapNearby;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.living.LivingConversionEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A dungeon copy's guards (DBL-3e; D35, D36, D75, D338, D398 to D404). Each guard spot the copy's file records waits
 * until a living player in survival or adventure mode stands inside the copy's bounds within {@link #REACH} blocks of
 * it, walls or not, with the spot's land loaded; then it spawns one or two mobs of its dungeon's kinds
 * ({@link GuardKinds}) where the spot is, once for whoever came (D400). Checked every {@link #CHECK_TICKS} from the
 * level's player list; a spot that cannot spawn now (peaceful, its space taken) waits and is tried again at the next
 * check. Never in an arena copy, and never from a spawner: only this code spawns a guard.
 *
 * <p>A guard is a vanilla mob that never despawns and never picks up items (D403); it has no armour, and what it holds
 * never drops, so it drops only what its kind drops (D402). It carries its copy and spot under {@link #TAG} in its own
 * entity data; when it leaves the world for good (killed, or taken out) its spot no longer counts it as living, and at
 * the boss's return only the spots with no living guard wait again ({@code CopyIndex.bossReturned}, D401). A guard that
 * changes into another mob (a husk drowned into a zombie) passes its place on. Guards have no part in the seal (D404).
 *
 * <p><b>No chunk is loaded:</b> the check walks the players and the copy index in memory, and a spot counts only when its
 * chunk and its entities are already loaded.
 */
@Mod.EventBusSubscriber(modid = BspDungeonsBossesLoot.MODID)
public final class Guards {
    /** How near a player must stand to a spot to wake it: 16 blocks (D399). */
    public static final int REACH = 16;
    /** How often the spots are looked at: every second. */
    public static final int CHECK_TICKS = 20;
    /** Where a guard keeps its copy and spot, in its own entity data. */
    public static final String TAG = BspDungeonsBossesLoot.MODID + ":guard";

    /** A guard's copy and spot, as its entity data keeps them. */
    public record Mark(ResourceKey<Level> dimension, int copy, int spot) {
    }

    /** Kinds that would not spawn as guards (not mobs), logged once each. */
    private static final Set<EntityType<?>> REFUSED = ConcurrentHashMap.newKeySet();

    private Guards() {
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.getServer().getTickCount() % CHECK_TICKS != 0) return;
        for (ServerLevel level : event.getServer().getAllLevels()) {
            try {
                wake(level);
            } catch (RuntimeException e) {
                BspDungeonsBossesLoot.LOGGER.error("BSP-Dungeons-Bosses-Loot: the guards of {} could not be woken", level.dimension().location(), e);
            }
        }
    }

    /** Wakes every waiting guard spot of the level that a player stands near. Server thread; loads nothing. Returns how many spots spawned. */
    public static int wake(ServerLevel level) {
        CopyIndex index = CopyIndex.get(level);
        if (!index.hasWaitingGuards()) return 0;
        int[] woken = {0};
        for (ServerPlayer player : level.players()) woken[0] += wakeFor(level, index, player, null);
        TrapNearby.forEachTestPlayer(level, (player, box) -> woken[0] += wakeFor(level, index, player, box));
        return woken[0];
    }

    /** Whether {@code player} wakes guards: alive, and in survival or adventure mode (D399). */
    public static boolean wakes(Player player) {
        return player.isAlive() && !player.isSpectator() && !player.isCreative();
    }

    /** Wakes the waiting spots near {@code player} of the copies it stands in; a test's player only those inside its {@code box}. */
    private static int wakeFor(ServerLevel level, CopyIndex index, Player player, @Nullable AABB box) {
        if (!wakes(player)) return 0;
        int woken = 0;
        for (DungeonCopy copy : index.copiesAt(player.blockPosition())) {
            if (copy.arena()) continue;
            List<BlockPos> spots = index.guardSpots(copy.id());
            for (int i : index.waitingGuardSpots(copy.id())) {
                BlockPos spot = spots.get(i);
                Vec3 middle = Vec3.atCenterOf(spot);
                if (box != null && !box.contains(middle)) continue;
                if (player.distanceToSqr(middle) > (double) REACH * REACH || !loaded(level, spot)) continue;
                if (!spawn(level, index, copy, i).isEmpty()) woken++;
            }
        }
        return woken;
    }

    /** Whether the spot's chunk and its entities are loaded: asks, never loads. */
    static boolean loaded(ServerLevel level, BlockPos pos) {
        return level.isLoaded(pos) && level.areEntitiesLoaded(ChunkPos.asLong(pos));
    }

    /**
     * Spawns the guards of the copy's spot {@code spot}: one or two (even odds), each of a kind drawn from the copy's list,
     * and records them; the spot then waits no more until the boss returns. Spawns nothing, and the spot keeps waiting,
     * when the difficulty is peaceful, no kind reads, or a chosen kind's space at the spot is taken. Server thread.
     */
    public static List<Mob> spawn(ServerLevel level, CopyIndex index, DungeonCopy copy, int spot) {
        List<BlockPos> spots = index.guardSpots(copy.id());
        if (copy.arena() || spot < 0 || spot >= spots.size() || level.getDifficulty() == Difficulty.PEACEFUL) return List.of();
        List<EntityType<?>> kinds = GuardKinds.of(level, index.keyOf(copy.id()));
        if (kinds.isEmpty()) return List.of();
        BlockPos at = spots.get(spot);
        RandomSource random = level.getRandom();
        int count = 1 + random.nextInt(2);
        List<EntityType<?>> chosen = new ArrayList<>(count);
        for (int n = 0; n < count; n++) chosen.add(kinds.get(random.nextInt(kinds.size())));
        for (EntityType<?> type : chosen) if (!roomFor(level, type, at)) return List.of();
        List<Mob> out = new ArrayList<>(count);
        for (EntityType<?> type : chosen) {
            Mob mob = spawnOne(level, type, at, copy.id(), spot);
            if (mob != null) out.add(mob);
        }
        if (!out.isEmpty()) index.guardsSpawned(copy.id(), spot, out.stream().map(Entity::getUUID).toList());
        return out;
    }

    /** Whether a {@code type} standing at {@code at} would touch no block and no solid creature. */
    static boolean roomFor(ServerLevel level, EntityType<?> type, BlockPos at) {
        return level.noCollision(type.getAABB(at.getX() + 0.5, at.getY(), at.getZ() + 0.5));
    }

    /**
     * Makes one guard of {@code type} standing at {@code at}, set up as its kind is when it spawns (never a baby or a
     * jockey), with no armour, nothing it holds ever dropping, never despawning and never picking up items, marked with
     * its copy and spot, and adds it to the level. Null when the kind is no mob or the level refused it.
     */
    @Nullable
    public static Mob spawnOne(ServerLevel level, EntityType<?> type, BlockPos at, int copyId, int spot) {
        Entity entity = type.create(level);
        if (!(entity instanceof Mob mob)) {
            if (entity != null) entity.discard();
            if (REFUSED.add(type)) BspDungeonsBossesLoot.LOGGER.warn("BSP-Dungeons-Bosses-Loot: {} is not a mob and cannot be a guard", BuiltInRegistries.ENTITY_TYPE.getKey(type));
            return null;
        }
        mob.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, level.getRandom().nextFloat() * 360f, 0f);
        mob.setYHeadRot(mob.getYRot());
        mob.setYBodyRot(mob.getYRot());
        SpawnGroupData data = mob instanceof Zombie ? new Zombie.ZombieGroupData(false, false) : null;
        ForgeEventFactory.onFinalizeSpawn(mob, level, level.getCurrentDifficultyAt(at), MobSpawnType.EVENT, data, null);
        // a spider's rare skeleton rider is made with it, never added to the level: let it go
        for (Entity rider : List.copyOf(mob.getPassengers())) {
            rider.stopRiding();
            rider.discard();
        }
        Entity vehicle = mob.getVehicle();
        if (vehicle != null) {
            mob.stopRiding();
            vehicle.discard();
        }
        settle(mob);
        mark(mob, new Mark(level.dimension(), copyId, spot));
        return level.addFreshEntity(mob) ? mob : null;
    }

    /** No armour, nothing it holds ever dropping, never despawning, never picking up items (D402, D403). */
    public static void settle(Mob mob) {
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            if (slot.getType() == EquipmentSlot.Type.ARMOR) mob.setItemSlot(slot, ItemStack.EMPTY);
            mob.setDropChance(slot, 0f);
        }
        mob.setPersistenceRequired();
        mob.setCanPickUpLoot(false);
    }

    static void mark(Entity entity, Mark mark) {
        CompoundTag t = new CompoundTag();
        t.putString("dimension", mark.dimension().location().toString());
        t.putInt("copy", mark.copy());
        t.putInt("spot", mark.spot());
        entity.getPersistentData().put(TAG, t);
    }

    /** The copy and spot {@code entity} guards, or null for any other creature. */
    @Nullable
    public static Mark markOf(Entity entity) {
        CompoundTag data = entity.getPersistentData();
        if (!data.contains(TAG, Tag.TAG_COMPOUND)) return null;
        CompoundTag t = data.getCompound(TAG);
        ResourceLocation dim = ResourceLocation.tryParse(t.getString("dimension"));
        if (dim == null || !t.contains("copy", Tag.TAG_INT) || !t.contains("spot", Tag.TAG_INT)) return null;
        return new Mark(ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION, dim), t.getInt("copy"), t.getInt("spot"));
    }

    /**
     * D540: a guard whose copy is no longer in its dimension's copy index (the copy was removed while the guard's chunk was
     * not loaded) is taken away as it joins the world, loaded from disk or added, so no guard of a gone copy stays as an
     * ordinary mob. Reads only the index.
     */
    @SubscribeEvent
    public static void onJoin(net.minecraftforge.event.entity.EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        Mark mark = markOf(event.getEntity());
        if (mark == null) return;
        ServerLevel home = level.getServer().getLevel(mark.dimension());
        if (home != null && CopyIndex.get(home).byId(mark.copy()) == null) event.setCanceled(true);
    }

    /** A guard leaves the world for good (killed or taken out; not unloaded, not changing dimension): its spot counts it no more. */
    @SubscribeEvent
    public static void onLeave(EntityLeaveLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        Entity entity = event.getEntity();
        Entity.RemovalReason reason = entity.getRemovalReason();
        if (reason == null || !reason.shouldDestroy()) return;
        Mark mark = markOf(entity);
        if (mark == null) return;
        ServerLevel home = level.getServer().getLevel(mark.dimension());
        if (home != null) CopyIndex.get(home).guardGone(mark.copy(), mark.spot(), entity.getUUID());
    }

    /** A guard changes into another creature (a husk drowned into a zombie): the new one is the spot's guard, settled as one. */
    @SubscribeEvent
    public static void onConvert(LivingConversionEvent.Post event) {
        LivingEntity from = event.getEntity();
        Mark mark = markOf(from);
        if (mark == null || from.level().isClientSide()) return;
        LivingEntity to = event.getOutcome();
        mark(to, mark);
        if (to instanceof Mob mob) settle(mob);
        MinecraftServer server = from.getServer();
        ServerLevel home = server == null ? null : server.getLevel(mark.dimension());
        if (home != null) CopyIndex.get(home).guardConverted(mark.copy(), mark.spot(), from.getUUID(), to.getUUID());
    }
}
