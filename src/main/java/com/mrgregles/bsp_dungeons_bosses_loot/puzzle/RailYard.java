package com.mrgregles.bsp_dungeons_bosses_loot.puzzle;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.block.MarkedTileBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.block.PuzzleLeverBlock;
import com.mrgregles.bsp_dungeons_bosses_loot.block.PuzzleLeverBlock.Notch;
import com.mrgregles.bsp_dungeons_bosses_loot.block.PuzzleLeverBlock.Ways;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyIndex;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopySeal;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopySeals;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.DungeonCopy;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.Minecart;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RailBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityMountEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.UUID;

/**
 * The rail yard (carPD on the Carvers' Deep pages; DBL-2f5, D409 to D415): a loaded cart must reach the bay the vault's
 * gate wants. The yard's rails fork at switches (vanilla rails whose shape this rule sets); four two-way Puzzle Levers each
 * throw a rolled set of one to three switches together; a hand on the cart sends it down the rails the switches set, and
 * the cart reaching the gate's bay solves the puzzle ({@link CopySeals#puzzleSolved}).
 *
 * <p><b>The room</b> is what stands at the copy's puzzle spots, read only when every spot is loaded (never loaded for
 * this). Every vanilla rail at a spot is the yard's track, the first the cart's start; a plain rail standing on a floor
 * Marked Tile that is also a spot is a switch. The rule follows the rails from the start by their shapes ({@link Yard}):
 * at a switch the cart comes in from the stem and leaves by one of the other two ways, its first way the more to the
 * cart's left (left, straight on, right); a rail with nothing after it is a bay. The switches are numbered in the spots'
 * order, the bays too (bay 1 the first), and the gate's wall Marked Tiles, in the spots' order, are one per bay. The
 * two-way Puzzle Levers, in the spots' order, are levers 1 to 4. Every other block at a spot (the floor under each plain
 * rail, which keeps it from being dug out) is not read. Rails not at a spot are not track.
 *
 * <p><b>The roll</b> ({@link #roll}, the page's {@code roll}) from the seal's seed: a start for the switches, and for each
 * lever a set of one to three switches (no two levers the same); the gate wants a bay that two or more levers are needed
 * to reach, so the start (every lever at the left) never reaches it. A lever at the right throws its set: each switch
 * stands at its start, flipped once for each lever at the right that throws it.
 *
 * <p><b>A hand</b> on a lever throws it (left and right); when every lever is at rest the switches take their shapes
 * ({@link #show}), each one that changes with an iron clank. A hand on the cart (a survival or adventure player's; the cart
 * takes no rider) sends it: the rule moves it along the rails at {@link #SPEED} blocks a tick, through the switches as
 * they stand, to its bay, where it waits {@link #WAIT_TICKS} and is taken back to the start. The cart reaching the gate's
 * bay solves the puzzle (the route's switch tiles, the gate's tile and the levers gold); another bay lights its gate tile
 * red for a second and tells the sender which bay it reached and which the gate wants. While the cart runs a hand on a
 * lever or the cart hears that it is running; once solved every hand hears that the cart has reached the gate's bay.
 * The cart is held (D461): it is not sent, and the hand hears so, until every chunk the yard's rails touch has its
 * creatures loaded ({@link #landReady}). Fresh land loads its creatures a few ticks after its blocks, and a cart run into
 * a chunk whose creatures are not loaded yet would be lost to the level; the hold only waits for land that is loading
 * anyway, and loads nothing.
 *
 * <p><b>The cart</b> is one vanilla minecart per copy, carrying its copy under this mod's own key ({@link #CART}): made at
 * the start when the room is shown and none is found (only once the start's chunk has its entities loaded), put
 * back at the start when found anywhere else, a second one taken away. It takes no damage (a creative player's blow
 * takes it away, dropping nothing, and the rule makes another), and nothing rides it.
 *
 * <p><b>The return</b> ({@link #reset}) ends a run under way and takes the cart back, and throws every loaded lever to the
 * left (the rest catch up when loaded, {@link #catchUp}); the switches take the new start when the room is next shown
 * whole. A run is kept in memory only: a run cut off (the server stopping, the cart's land unloading) ends unsolved, and
 * the cart goes back to the start when the room is next shown.
 */
@Mod.EventBusSubscriber(modid = BspDungeonsBossesLoot.MODID)
public final class RailYard implements PuzzleRule {

    /** D349: a removed copy's run is dropped (the yard keeps no saved start; its cart goes with the copy's land). */
    @Override
    public void forget(ServerLevel level, int copyId) {
        Map<Integer, Run> m = RUNS.get(level.dimension());
        if (m != null) m.remove(copyId);
    }

    @Override
    public boolean keeps(ServerLevel level, int copyId) {
        Map<Integer, Run> m = RUNS.get(level.dimension());
        return m != null && m.containsKey(copyId);
    }
    /** The puzzle's id in a copy's parts. */
    public static final String ID = "rail_yard";
    public static final RailYard RULE = new RailYard();
    /** The key under which the cart carries its copy's id, in its persistent data. */
    public static final String CART = BspDungeonsBossesLoot.MODID + ":rail_cart";
    /** D410: the cart runs at about five blocks a second. */
    public static final double SPEED = 0.25;
    /** D410: the cart waits two seconds in its bay before it is taken back. */
    public static final int WAIT_TICKS = 40;
    /** How many rolls the page tries for a linkage with a bay that needs two levers. */
    public static final int ROLL_TRIES = 200;
    /** A lever throws one to three switches. */
    public static final int MOST_THROWN = 3;
    /** The longest run of rails followed between two switches, or a switch and a bay. */
    public static final int MOST_STEPS = 256;
    /** At most this many switches are read. */
    public static final int MOST_SWITCHES = 24;
    static final String HELD = "message.bsp_dungeons_bosses_loot.rail.held";
    static final String RUNNING = "message.bsp_dungeons_bosses_loot.rail.running";
    static final String WRONG = "message.bsp_dungeons_bosses_loot.rail.wrong";
    static final String SHORT = "message.bsp_dungeons_bosses_loot.rail.short";
    static final String WAITING = "message.bsp_dungeons_bosses_loot.rail.waiting";
    private static final long SALT = 0x7A11_CA27_D00DL;

    /** The runs under way, by level and copy. Memory only. */
    private static final Map<ResourceKey<Level>, Map<Integer, Run>> RUNS = new HashMap<>();

    private RailYard() {
    }

    public static void register() {
        PuzzleRules.register(ID, RULE);
    }

    // ---- the yard as a graph ---------------------------------------------------------------------------------------

    /** Where a way leads: a switch (its number), a bay ({@code -(bay + 1)}), or nowhere ({@link #LOST}). */
    public static final int LOST = Integer.MIN_VALUE;

    /**
     * The yard as the rule follows it: {@code switches} switches, {@code bays} bays, where the start leads ({@code root})
     * and where each switch's first and second ways lead ({@code child[k][0]}, {@code child[k][1]}), each a switch's number,
     * {@code -(bay + 1)} or {@link #LOST}.
     */
    public record Yard(int switches, int bays, int root, int[][] child) {
        /** The bay the cart reaches with the switches at {@code bits} (bit k for switch k: its second way); -1 for none. */
        public int bay(int bits) {
            int node = root;
            for (int guard = 0; node >= 0 && guard <= switches; guard++) node = child[node][(bits >> node) & 1];
            return node >= 0 || node == LOST ? -1 : -(node + 1);
        }

        /** The switches the cart passes with the switches at {@code bits}, in order. */
        public List<Integer> route(int bits) {
            List<Integer> out = new ArrayList<>();
            int node = root;
            for (int guard = 0; node >= 0 && guard <= switches; guard++) {
                out.add(node);
                node = child[node][(bits >> node) & 1];
            }
            return out;
        }

        /**
         * The page's yard: a full tree of {@code depth} rows of switches, switch i leading to 2i + 1 and 2i + 2, a way past
         * the last switch to bay (way - switches). Depth 3 is carPD's seven switches and eight bays.
         */
        public static Yard tree(int depth) {
            int n = (1 << depth) - 1;
            int[][] child = new int[n][2];
            for (int i = 0; i < n; i++) {
                for (int w = 0; w < 2; w++) {
                    int c = 2 * i + 1 + w;
                    child[i][w] = c < n ? c : -(c - n + 1);
                }
            }
            return new Yard(n, n + 1, n > 0 ? 0 : -1, child);
        }
    }

    /** A roll: the switches' start (bit k: switch k at its second way), each lever's set of switches, and the gate's bay (-1: none). */
    public record Roll(int start, int[] masks, int target) {
        /** The switches with the levers at {@code on} (bit k: lever k at the right). */
        public int switches(int on) {
            int s = start;
            for (int k = 0; k < masks.length; k++) if ((on >> k & 1) != 0) s ^= masks[k];
            return s;
        }

        /** The fewest levers at the right that bring the cart to the gate's bay ({@code on}, bit k for lever k), or -1. */
        public int answer(Yard yard) {
            int best = -1;
            for (int on = 0; on < 1 << masks.length; on++) {
                if (yard.bay(switches(on)) == target && (best < 0 || Integer.bitCount(on) < Integer.bitCount(best))) best = on;
            }
            return best;
        }
    }

    /**
     * The page's roll for the yard {@code yard} and {@code levers} levers, from {@code seed}: up to {@link #ROLL_TRIES}
     * times a start and a set of one to {@link #MOST_THROWN} switches per lever, kept when no two levers' sets are the same
     * and some bay needs two levers (one, with a single lever) at the fewest; the gate then wants one of those bays. A yard
     * with no switch or no lever, or one where no roll is kept, has no bay for the gate (-1): it cannot be solved.
     */
    public static Roll roll(long seed, Yard yard, int levers) {
        int n = Math.min(yard.switches(), MOST_SWITCHES), l = Math.min(levers, 8);
        if (n <= 0 || l <= 0) return new Roll(0, new int[Math.max(l, 0)], -1);
        SplittableRandom rng = new SplittableRandom(mix(seed, SALT, n * 31L + l));
        int need = Math.min(2, l);
        int start = 0;
        int[] masks = new int[l];
        for (int attempt = 0; attempt < ROLL_TRIES; attempt++) {
            start = rng.nextInt(1 << n);
            masks = new int[l];
            for (int k = 0; k < l; k++) {
                int count = 1 + rng.nextInt(MOST_THROWN);
                for (int j = 0; j < count; j++) masks[k] |= 1 << rng.nextInt(n);
            }
            if (Arrays.stream(masks).distinct().count() < l) continue;
            Roll r = new Roll(start, masks, -1);
            int[] fewest = new int[yard.bays()];
            Arrays.fill(fewest, Integer.MAX_VALUE);
            for (int on = 0; on < 1 << l; on++) {
                int b = yard.bay(r.switches(on));
                if (b >= 0 && b < fewest.length) fewest[b] = Math.min(fewest[b], Integer.bitCount(on));
            }
            List<Integer> goals = new ArrayList<>();
            for (int b = 0; b < fewest.length; b++) if (fewest[b] != Integer.MAX_VALUE && fewest[b] >= need) goals.add(b);
            if (goals.isEmpty()) continue;
            return new Roll(start, masks, goals.get(rng.nextInt(goals.size())));
        }
        return new Roll(start, masks, -1);
    }

    /** A well-mixed non-negative value from three numbers (as the other rules'). */
    private static long mix(long a, long b, long c) {
        long h = a ^ (b * 0x9E3779B97F4A7C15L) ^ (c * 0xBF58476D1CE4E5B9L);
        h ^= h >>> 33;
        h *= 0xFF51AFD7ED558CCDL;
        h ^= h >>> 33;
        h *= 0xC4CEB9FE1A85EC53L;
        h ^= h >>> 33;
        return h & Long.MAX_VALUE;
    }

    // ---- a hand ------------------------------------------------------------------------------------------------------

    @Override
    public void acted(PuzzleAct act) {
        ServerLevel level = act.level();
        Room room = Room.read(level, act.copy());
        if (room == null) return;
        Player player = act.player();
        if (act.solved()) {
            say(player, Component.translatable(HELD));
            return;
        }
        BlockState state = level.getBlockState(act.spot());
        boolean lever = state.getBlock() instanceof PuzzleLeverBlock && state.getValue(PuzzleLeverBlock.WAYS) == Ways.TWO;
        boolean cart = act.spot().equals(room.start);
        if (!lever && !cart) return;
        if (run(level, act.copy().id()) != null) {
            say(player, Component.translatable(RUNNING));
            return;
        }
        if (lever) {
            if (PuzzleLeverBlock.throwOnce(level, act.spot()) != null) show(level, act.copy());
            return;
        }
        send(level, act.copy(), room, player, act.seed());
    }

    private static void say(Player player, Component line) {
        player.displayClientMessage(line, true);
    }

    @Override
    public void look(ServerLevel level, DungeonCopy copy, BlockPos spot) {
        show(level, copy);
    }

    // ---- the return and the catch-up ---------------------------------------------------------------------------------

    @Override
    public void reset(ServerLevel level, DungeonCopy copy, long seed) {
        if (copy.arena()) return; // the pieces stand still in an arena copy (D286)
        Run run = runs(level).remove(copy.id());
        if (run != null) {
            Entity e = level.getEntity(run.cart);
            if (e instanceof Minecart cart) home(cart, run.home);
        }
        for (BlockPos p : copy.parts().puzzleSpots()) {
            if (!level.isLoaded(p)) continue;
            BlockState s = level.getBlockState(p);
            if (s.getBlock() instanceof PuzzleLeverBlock && s.getValue(PuzzleLeverBlock.WAYS) == Ways.TWO) {
                PuzzleLeverBlock.setNotch(level, p, Notch.LEFT, seed);
                PuzzleLeverBlock.setLight(level, p, PuzzleLeverBlock.Light.LIT);
            }
        }
        show(level, copy);
    }

    @Override
    public void catchUp(ServerLevel level, DungeonCopy copy, BlockPos spot, long seed) {
        BlockState s = level.getBlockState(spot);
        if (s.getBlock() instanceof PuzzleLeverBlock && s.getValue(PuzzleLeverBlock.WAYS) == Ways.TWO) PuzzleLeverBlock.setNotch(level, spot, Notch.LEFT, seed);
        show(level, copy);
    }

    // ---- what the copy shows -----------------------------------------------------------------------------------------

    /** The switches as the levers stand at rest, for the roll {@code roll}: each lever at the right throws its set. */
    public static int switches(ServerLevel level, Room room, Roll roll) {
        int on = 0;
        for (int k = 0; k < room.levers.size() && k < roll.masks().length; k++) {
            if (level.getBlockState(room.levers.get(k)).getValue(PuzzleLeverBlock.NOTCH) == Notch.RIGHT) on |= 1 << k;
        }
        return roll.switches(on);
    }

    /**
     * With the whole room loaded: when every lever is at rest, sets each switch's shape (an iron clank where one changes)
     * and lights the switch tiles on the cart's route teal (or the route it is running); lights the levers teal and the
     * gate's bay pale (gold once solved); and, with no run under way, keeps one cart at the start.
     */
    public void show(ServerLevel level, DungeonCopy copy) {
        if (copy.arena()) return;
        Room room = Room.read(level, copy);
        CopySeal seal = CopyIndex.get(level).seal(copy.id());
        if (room == null || seal == null) return;
        boolean solved = seal.puzzleSolved();
        Roll roll = roll(seal.seed(), room.yard, room.levers.size());
        boolean moving = false;
        for (BlockPos p : room.levers) moving |= PuzzleLeverBlock.isMoving(level, p);
        Run run = run(level, copy.id());
        if (!moving) {
            int bits = run != null ? run.bits : switches(level, room, roll);
            setSwitches(level, room, bits);
            Set<Integer> route = new HashSet<>(room.yard.route(bits));
            for (int k = 0; k < room.switchTiles.size(); k++) {
                MarkedTileBlock.Light l = !route.contains(k) ? MarkedTileBlock.Light.DIM : solved ? MarkedTileBlock.Light.SOLVED : MarkedTileBlock.Light.LIT;
                MarkedTileBlock.setLight(level, room.switchTiles.get(k), l);
            }
        }
        PuzzleLeverBlock.Light levers = solved ? PuzzleLeverBlock.Light.SOLVED : PuzzleLeverBlock.Light.LIT;
        for (BlockPos p : room.levers) PuzzleLeverBlock.setLight(level, p, levers);
        for (int k = 0; k < room.gate.size(); k++) {
            BlockPos g = room.gate.get(k);
            if (k == roll.target()) {
                MarkedTileBlock.setLight(level, g, solved ? MarkedTileBlock.Light.SOLVED : MarkedTileBlock.Light.HALF);
            } else if (level.getBlockState(g).getValue(MarkedTileBlock.LIGHT) != MarkedTileBlock.Light.WRONG) {
                MarkedTileBlock.setLight(level, g, MarkedTileBlock.Light.DIM); // a wrong bay's second of red runs out by itself
            }
        }
        if (run == null) cart(level, copy, room);
    }

    /** Sets each switch of the room to its way in {@code bits}; an iron clank at each one that changes. */
    private static void setSwitches(ServerLevel level, Room room, int bits) {
        for (int k = 0; k < room.switches.size(); k++) {
            BlockPos p = room.switches.get(k);
            BlockState s = level.getBlockState(p);
            if (!(s.getBlock() instanceof RailBlock)) continue;
            RailShape want = room.shapes[k][(bits >> k) & 1];
            if (want == null || s.getValue(RailBlock.SHAPE) == want) continue;
            // the same block in a new shape: no placing logic runs and no neighbour is told (D373's shapes kept)
            level.setBlock(p, s.setValue(RailBlock.SHAPE, want), Block.UPDATE_CLIENTS);
            level.playSound(null, p, SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.BLOCKS, 0.8F, 0.6F);
            level.playSound(null, p, SoundEvents.CHAIN_PLACE, SoundSource.BLOCKS, 0.6F, 0.7F);
        }
    }

    // ---- the cart ----------------------------------------------------------------------------------------------------

    /** Whether {@code e} is a rail yard's cart. */
    public static boolean isCart(Entity e) {
        return e instanceof Minecart && e.getPersistentData().contains(CART);
    }

    /** The copy the cart {@code e} belongs to, or -1. */
    public static int copyOf(Entity e) {
        return isCart(e) ? e.getPersistentData().getInt(CART) : -1;
    }

    /** Where the cart stands at rest on the rail at {@code rail}. */
    public static Vec3 seat(ServerLevel level, BlockPos rail) {
        BlockState s = level.getBlockState(rail);
        boolean up = s.getBlock() instanceof BaseRailBlock b && s.getValue(b.getShapeProperty()).isAscending();
        return new Vec3(rail.getX() + 0.5, rail.getY() + 0.0625 + (up ? 0.5 : 0), rail.getZ() + 0.5);
    }

    private static void home(Minecart cart, Vec3 home) {
        cart.ejectPassengers();
        cart.setDeltaMovement(Vec3.ZERO);
        cart.moveTo(home.x, home.y, home.z, cart.getYRot(), cart.getXRot());
    }

    /**
     * The copy's cart, at the start: the one found in the room's area (the nearest to the start; any other taken away),
     * put back at the start if it stands elsewhere; made there when none is found and the start's chunk has its entities
     * loaded (else null: it may yet load). Nothing is loaded for this.
     */
    @Nullable
    static Minecart cart(ServerLevel level, DungeonCopy copy, Room room) {
        Vec3 home = seat(level, room.start);
        List<Minecart> found = level.getEntitiesOfClass(Minecart.class, room.area, e -> copyOf(e) == copy.id() && e.isAlive());
        found.sort(Comparator.comparingDouble(e -> e.position().distanceToSqr(home)));
        for (int i = 1; i < found.size(); i++) found.get(i).discard();
        if (!found.isEmpty()) {
            Minecart cart = found.get(0);
            if (cart.position().distanceToSqr(home) > 0.01 || cart.isVehicle()) home(cart, home);
            return cart;
        }
        // the start's chunk keeps the cart: made only once its creatures are loaded, so a saved cart is never doubled there
        // (one saved elsewhere in the yard and loaded later is the spare the next look takes away)
        if (!level.areEntitiesLoaded(ChunkPos.asLong(room.start))) return null;
        Minecart cart = new Minecart(level, home.x, home.y, home.z);
        cart.getPersistentData().putInt(CART, copy.id());
        cart.setInvulnerable(true);
        level.addFreshEntity(cart);
        return cart;
    }

    /** Takes away every rail yard's cart in {@code area} (a test room cleared). */
    public static int removeCarts(ServerLevel level, AABB area) {
        List<Minecart> found = level.getEntitiesOfClass(Minecart.class, area, RailYard::isCart);
        for (Minecart m : found) m.discard();
        return found.size();
    }

    /** No one rides a rail yard's cart: a player's mount is the hand that sends it, and a creature's is refused. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onMount(EntityMountEvent event) {
        if (event.isMounting() && isCart(event.getEntityBeingMounted())) event.setCanceled(true);
    }

    /**
     * A hand on a rail yard's cart: never a ride. A survival or adventure player's main hand is reported at the yard's
     * start, which sends the cart ({@link #acted}); any other hand is taken with nothing done.
     */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onInteract(PlayerInteractEvent.EntityInteract event) {
        Entity target = event.getTarget();
        if (!isCart(target)) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        if (!(event.getLevel() instanceof ServerLevel level) || event.getHand() != InteractionHand.MAIN_HAND) return;
        Player player = event.getEntity();
        if (!MarkedTileBlock.counts(player)) return;
        DungeonCopy copy = CopyIndex.get(level).byId(copyOf(target));
        if (copy == null || copy.arena() || !ID.equals(copy.parts().puzzle())) return;
        Room room = Room.read(level, copy);
        if (room != null) PuzzleRules.report(level, player, room.start);
    }

    // ---- a run -------------------------------------------------------------------------------------------------------

    /** A cart under way: its copy, roll, cart, sender, the switches it runs, its path, how far it has come, its bay. */
    static final class Run {
        final int copyId;
        final long seed;
        final UUID cart;
        final Player sender;
        final int bits;
        final List<Vec3> points;
        final Vec3 home;
        final int bay;
        double along;
        int waited = -1;

        Run(int copyId, long seed, UUID cart, Player sender, int bits, List<Vec3> points, int bay) {
            this.copyId = copyId;
            this.seed = seed;
            this.cart = cart;
            this.sender = sender;
            this.bits = bits;
            this.points = points;
            this.home = points.get(0);
            this.bay = bay;
        }

        double length() {
            double l = 0;
            for (int i = 1; i < points.size(); i++) l += points.get(i).distanceTo(points.get(i - 1));
            return l;
        }

        /** The point {@code d} along the path, and the way it goes there. */
        Vec3[] at(double d) {
            for (int i = 1; i < points.size(); i++) {
                Vec3 a = points.get(i - 1), b = points.get(i);
                double seg = b.distanceTo(a);
                if (d <= seg || i == points.size() - 1) {
                    double t = seg <= 0 ? 1 : Math.min(1, d / seg);
                    return new Vec3[]{a.add(b.subtract(a).scale(t)), seg <= 0 ? Vec3.ZERO : b.subtract(a).normalize()};
                }
                d -= seg;
            }
            return new Vec3[]{points.get(points.size() - 1), Vec3.ZERO};
        }
    }

    private static Map<Integer, Run> runs(ServerLevel level) {
        return RUNS.computeIfAbsent(level.dimension(), k -> new HashMap<>());
    }

    /** The run under way in copy {@code copyId}, or null. */
    @Nullable
    static Run run(ServerLevel level, int copyId) {
        Map<Integer, Run> m = RUNS.get(level.dimension());
        return m == null ? null : m.get(copyId);
    }

    /** Whether the cart of copy {@code copyId} is under way (for the tests). */
    public static boolean running(ServerLevel level, int copyId) {
        return run(level, copyId) != null;
    }

    /** The cart's path from the start with the switches at {@code bits}: the start and every rail it passes, its bay's last. */
    public static List<Vec3> path(ServerLevel level, Room room, int bits) {
        List<BlockPos> rails = new ArrayList<>();
        rails.add(room.start);
        rails.addAll(room.rootPath);
        int node = room.yard.root();
        for (int guard = 0; node >= 0 && guard <= room.yard.switches(); guard++) {
            int way = (bits >> node) & 1;
            rails.addAll(room.paths[node][way]);
            node = room.yard.child()[node][way];
        }
        List<Vec3> out = new ArrayList<>();
        for (BlockPos p : rails) out.add(seat(level, p));
        return out;
    }

    /**
     * Whether every chunk the yard's rails touch ({@link Room#railChunks}) has its creatures loaded (D461), as the land
     * stands: nothing is loaded for this.
     */
    public static boolean landReady(ServerLevel level, Room room) {
        for (long chunk : room.railChunks()) if (!level.areEntitiesLoaded(chunk)) return false;
        return true;
    }

    /**
     * Sends the cart from the start down the switches as the levers stand (no lever moving), as the roll {@code seed};
     * held, with the sender told so, while the yard's land has not loaded its creatures ({@link #landReady}).
     */
    private void send(ServerLevel level, DungeonCopy copy, Room room, Player sender, long seed) {
        for (BlockPos p : room.levers) if (PuzzleLeverBlock.isMoving(level, p)) return;
        if (!landReady(level, room)) {
            say(sender, Component.translatable(WAITING));
            return;
        }
        Roll roll = roll(seed, room.yard, room.levers.size());
        int bits = switches(level, room, roll);
        setSwitches(level, room, bits);
        Minecart cart = cart(level, copy, room);
        if (cart == null) return;
        Run run = new Run(copy.id(), seed, cart.getUUID(), sender, bits, path(level, room, bits), room.yard.bay(bits));
        runs(level).put(copy.id(), run);
        level.playSound(null, room.start, SoundEvents.PISTON_EXTEND, SoundSource.BLOCKS, 0.4F, 0.6F);
        show(level, copy);
    }

    @SubscribeEvent
    public static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)) return;
        Map<Integer, Run> m = RUNS.get(level.dimension());
        if (m == null || m.isEmpty()) return;
        for (Run run : List.copyOf(m.values())) {
            try {
                step(level, run);
            } catch (RuntimeException e) {
                m.remove(run.copyId);
                BspDungeonsBossesLoot.LOGGER.error("BSP-Dungeons-Bosses-Loot: the rail yard's run in copy {} failed", run.copyId, e);
            }
        }
    }

    /** One tick of a run: the cart moves on along its path, arrives, waits in its bay, and is taken back. */
    private static void step(ServerLevel level, Run run) {
        DungeonCopy copy = CopyIndex.get(level).byId(run.copyId);
        Entity e = level.getEntity(run.cart);
        if (copy == null || !(e instanceof Minecart cart) || !e.isAlive()) {
            runs(level).remove(run.copyId); // the copy or the cart is gone, or the cart's land unloaded: the run ends unsolved
            return;
        }
        if (run.waited < 0) {
            run.along = Math.min(run.along + SPEED, run.length());
            Vec3[] at = run.at(run.along);
            if (!level.isLoaded(BlockPos.containing(at[0]))) {
                runs(level).remove(run.copyId);
                return;
            }
            boolean there = run.along >= run.length();
            cart.ejectPassengers();
            cart.setDeltaMovement(there ? Vec3.ZERO : at[1].scale(SPEED));
            cart.setPos(at[0].x, at[0].y, at[0].z); // not a teleport: the clients glide it along
            if (there) {
                run.waited = 0;
                arrive(level, copy, run);
            }
            return;
        }
        cart.setDeltaMovement(Vec3.ZERO);
        if (++run.waited < WAIT_TICKS) return;
        runs(level).remove(run.copyId);
        if (level.isLoaded(BlockPos.containing(run.home))) home(cart, run.home);
        RULE.show(level, copy);
    }

    /**
     * The cart has come to the end of its path: in the gate's bay, the puzzle is solved (when the roll it was sent in is
     * still the seal's and the puzzle unsolved); in another bay its gate tile lights red for a second and the sender hears
     * which bay it reached; short of every bay, the sender hears so.
     */
    private static void arrive(ServerLevel level, DungeonCopy copy, Run run) {
        Room room = Room.read(level, copy);
        CopySeal seal = CopyIndex.get(level).seal(copy.id());
        if (room == null || seal == null || seal.seed() != run.seed || seal.puzzleSolved()) return;
        Roll roll = roll(seal.seed(), room.yard, room.levers.size());
        if (run.bay >= 0 && run.bay == roll.target()) {
            CopySeals.puzzleSolved(level, copy.id()); // as PuzzleAct.solve(): the hand was the send
            BlockPos at = run.bay < room.gate.size() ? room.gate.get(run.bay) : room.bays.get(run.bay);
            level.playSound(null, at, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 1.2F, 1.2F);
            level.playSound(null, at, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.BLOCKS, 1.0F, 1.2F);
            RULE.show(level, copy);
            return;
        }
        boolean here = run.sender.isAlive() && !run.sender.isRemoved() && run.sender.level() == level;
        if (run.bay < 0) {
            if (here) say(run.sender, Component.translatable(SHORT));
            return;
        }
        if (run.bay < room.gate.size()) MarkedTileBlock.setLight(level, room.gate.get(run.bay), MarkedTileBlock.Light.WRONG);
        if (here) say(run.sender, Component.translatable(WRONG, run.bay + 1, roll.target() + 1));
    }

    // ---- the room ----------------------------------------------------------------------------------------------------

    /**
     * The room as the rule reads it: the start, the switches and their tiles (in the spots' order), the shape of each
     * switch's two ways, the bays (in the spots' order), the two-way levers and the gate (in the spots' order), the yard,
     * the rails from the start to where it leads ({@code rootPath}) and from each switch's ways ({@code paths}), and the
     * area the cart is looked for in.
     */
    public record Room(BlockPos start, List<BlockPos> switches, List<BlockPos> switchTiles, RailShape[][] shapes, List<BlockPos> bays,
                List<BlockPos> levers, List<BlockPos> gate, Yard yard, List<BlockPos> rootPath, List<BlockPos>[][] paths, AABB area) {

        /** The chunks the yard's rails touch: the start's, and those of every rail followed from it (as {@code ChunkPos.toLong}). */
        public Set<Long> railChunks() {
            Set<Long> out = new LinkedHashSet<>();
            out.add(ChunkPos.asLong(start));
            for (BlockPos p : rootPath) out.add(ChunkPos.asLong(p));
            for (List<BlockPos>[] ways : paths) for (List<BlockPos> way : ways) for (BlockPos p : way) out.add(ChunkPos.asLong(p));
            return out;
        }

        /** The copy's room, or null while any of its spots is not loaded, or with no rail at any spot. Nothing is loaded for this. */
        @Nullable
        public static Room read(ServerLevel level, DungeonCopy copy) {
            Map<BlockPos, Integer> rails = new LinkedHashMap<>();
            Set<BlockPos> floorTiles = new HashSet<>();
            List<BlockPos> levers = new ArrayList<>(), gate = new ArrayList<>();
            int i = 0;
            double x0 = Double.MAX_VALUE, y0 = Double.MAX_VALUE, z0 = Double.MAX_VALUE, x1 = -Double.MAX_VALUE, y1 = -Double.MAX_VALUE, z1 = -Double.MAX_VALUE;
            for (BlockPos p : copy.parts().puzzleSpots()) {
                if (!level.isLoaded(p)) return null;
                BlockState s = level.getBlockState(p);
                if (s.getBlock() instanceof BaseRailBlock) rails.putIfAbsent(p, i);
                else if (s.getBlock() instanceof MarkedTileBlock) {
                    Direction f = s.getValue(MarkedTileBlock.FACING);
                    if (f == Direction.UP) floorTiles.add(p);
                    else if (f.getAxis().isHorizontal()) gate.add(p);
                } else if (s.getBlock() instanceof PuzzleLeverBlock && s.getValue(PuzzleLeverBlock.WAYS) == Ways.TWO) levers.add(p);
                x0 = Math.min(x0, p.getX());
                y0 = Math.min(y0, p.getY());
                z0 = Math.min(z0, p.getZ());
                x1 = Math.max(x1, p.getX() + 1);
                y1 = Math.max(y1, p.getY() + 1);
                z1 = Math.max(z1, p.getZ() + 1);
                i++;
            }
            if (rails.isEmpty()) return null;
            BlockPos start = rails.keySet().iterator().next();
            Set<BlockPos> switchSpots = new HashSet<>();
            for (BlockPos p : rails.keySet()) {
                if (!p.equals(start) && level.getBlockState(p).getBlock() instanceof RailBlock && floorTiles.contains(p.below())) switchSpots.add(p);
            }
            Tracer t = new Tracer(level, rails, switchSpots, start);
            return t.build(floorTiles, levers, gate, new AABB(x0, y0, z0, x1, y1, z1).inflate(2));
        }
    }

    /** Follows the yard's rails from the start by their shapes. */
    private static final class Tracer {
        final ServerLevel level;
        final Map<BlockPos, Integer> rails;
        final Set<BlockPos> switchSpots;
        final BlockPos start;

        Tracer(ServerLevel level, Map<BlockPos, Integer> rails, Set<BlockPos> switchSpots, BlockPos start) {
            this.level = level;
            this.rails = rails;
            this.switchSpots = switchSpots;
            this.start = start;
        }

        /** Where a trace ended: a switch (its stem), a bay, or nowhere; and the rails it passed, its end's last. */
        record End(BlockPos pos, @Nullable Direction stem, boolean bay, List<BlockPos> path) {
        }

        RailShape shape(BlockPos p) {
            BlockState s = level.getBlockState(p);
            return s.getValue(((BaseRailBlock) s.getBlock()).getShapeProperty());
        }

        /** The rail at {@code p} leaves toward {@code d}: null if it does not, 1 if it rises that way, else 0. */
        @Nullable
        static Integer exit(RailShape s, Direction d) {
            Direction a, b;
            boolean rises = s.isAscending();
            switch (s) {
                case NORTH_SOUTH -> { a = Direction.NORTH; b = Direction.SOUTH; }
                case EAST_WEST -> { a = Direction.EAST; b = Direction.WEST; }
                case ASCENDING_EAST -> { a = Direction.EAST; b = Direction.WEST; }
                case ASCENDING_WEST -> { a = Direction.WEST; b = Direction.EAST; }
                case ASCENDING_NORTH -> { a = Direction.NORTH; b = Direction.SOUTH; }
                case ASCENDING_SOUTH -> { a = Direction.SOUTH; b = Direction.NORTH; }
                case SOUTH_EAST -> { a = Direction.SOUTH; b = Direction.EAST; }
                case SOUTH_WEST -> { a = Direction.SOUTH; b = Direction.WEST; }
                case NORTH_WEST -> { a = Direction.NORTH; b = Direction.WEST; }
                default -> { a = Direction.NORTH; b = Direction.EAST; }
            }
            // a rising rail climbs toward its first way (a) and leaves level by the other
            if (d == a) return rises ? 1 : 0;
            if (d == b) return 0;
            return null;
        }

        /** Whether the plain rail at {@code c} leaves toward {@code s} to the rail at {@code target}. */
        boolean leads(BlockPos c, Direction s, BlockPos target) {
            Integer dy = exit(shape(c), s);
            if (dy == null) return false;
            if (dy == 1) return target.equals(c.relative(s).above());
            return target.equals(c.relative(s)) || target.equals(c.relative(s).below());
        }

        /** The rail of the yard that the rail at {@code cur}, leaving toward {@code d} (rising {@code dy}), runs onto; else null. */
        @Nullable
        BlockPos next(BlockPos cur, Direction d, int dy) {
            BlockPos base = cur.relative(d).above(dy);
            for (BlockPos c : dy == 0 ? List.of(base, base.below()) : List.of(base)) {
                if (!rails.containsKey(c) || c.equals(start)) continue;
                if (switchSpots.contains(c)) {
                    if (c.equals(base) && dy == 0) return c;
                    continue;
                }
                if (leads(c, d.getOpposite(), cur)) return c;
            }
            return null;
        }

        /** Follows the rails from {@code from} leaving toward {@code d} (rising {@code dy}) to the next switch or a bay. */
        End trace(BlockPos from, Direction d, int dy) {
            List<BlockPos> path = new ArrayList<>();
            Set<BlockPos> seen = new HashSet<>();
            BlockPos cur = from;
            for (int step = 0; step < MOST_STEPS; step++) {
                BlockPos nx = next(cur, d, dy);
                if (nx == null) return path.isEmpty() ? new End(cur, null, false, path) : new End(cur, null, true, path);
                if (!seen.add(nx)) return new End(nx, null, false, path);
                path.add(nx);
                if (switchSpots.contains(nx)) return new End(nx, d.getOpposite(), false, path);
                RailShape s = shape(nx);
                Direction back = d.getOpposite(), out = null;
                int outDy = 0;
                for (Direction h : Direction.Plane.HORIZONTAL) {
                    Integer e = exit(s, h);
                    if (e != null && h != back) {
                        out = h;
                        outDy = e;
                    }
                }
                if (out == null) return new End(nx, null, true, path);
                cur = nx;
                d = out;
                dy = outDy;
            }
            return new End(cur, null, false, path);
        }

        /** The two ways out of a switch entered from {@code stem}: the more to the cart's left first (left, straight on, right). */
        List<Direction> ways(BlockPos sw, Direction stem) {
            Direction travel = stem.getOpposite();
            List<Direction> out = new ArrayList<>();
            for (Direction d : List.of(travel.getCounterClockWise(), travel, travel.getClockWise())) {
                if (next(sw, d, 0) != null) out.add(d);
            }
            return out;
        }

        static RailShape shapeOf(Direction a, Direction b) {
            Set<Direction> s = Set.of(a, b);
            if (s.equals(Set.of(Direction.NORTH, Direction.SOUTH))) return RailShape.NORTH_SOUTH;
            if (s.equals(Set.of(Direction.EAST, Direction.WEST))) return RailShape.EAST_WEST;
            if (s.equals(Set.of(Direction.SOUTH, Direction.EAST))) return RailShape.SOUTH_EAST;
            if (s.equals(Set.of(Direction.SOUTH, Direction.WEST))) return RailShape.SOUTH_WEST;
            if (s.equals(Set.of(Direction.NORTH, Direction.WEST))) return RailShape.NORTH_WEST;
            return RailShape.NORTH_EAST;
        }

        @SuppressWarnings("unchecked")
        Room build(Set<BlockPos> floorTiles, List<BlockPos> levers, List<BlockPos> gate, AABB area) {
            // the start leaves by the first of its shape's ways that runs onto the yard
            End root = null;
            RailShape s0 = shape(start);
            for (Direction h : Direction.Plane.HORIZONTAL) {
                Integer e = exit(s0, h);
                if (e == null) continue;
                End t = trace(start, h, e);
                if (!t.path().isEmpty()) {
                    root = t;
                    break;
                }
            }
            Map<BlockPos, Direction> stems = new LinkedHashMap<>();
            Map<BlockPos, End[]> ways = new HashMap<>();
            Map<BlockPos, Direction[]> wayDirs = new HashMap<>();
            Set<BlockPos> bayEnds = new HashSet<>();
            Deque<BlockPos> todo = new ArrayDeque<>();
            if (root != null) {
                if (root.bay()) bayEnds.add(root.pos());
                if (root.stem() != null) {
                    stems.put(root.pos(), root.stem());
                    todo.add(root.pos());
                }
            }
            int rounds = 0;
            while (!todo.isEmpty() && stems.size() <= MOST_SWITCHES && rounds++ < 4 * MOST_SWITCHES) {
                BlockPos sw = todo.poll();
                List<Direction> out = ways(sw, stems.get(sw));
                End[] ends = new End[2];
                Direction[] dirs = new Direction[2];
                for (int w = 0; w < 2 && !out.isEmpty(); w++) {
                    if (w == 1 && out.size() == 1) {
                        // a switch with one way out: both its ways go there
                        ends[1] = ends[0];
                        dirs[1] = dirs[0];
                        break;
                    }
                    Direction d = out.get(w);
                    dirs[w] = d;
                    End e = trace(sw, d, 0);
                    if (e.stem() != null && stems.containsKey(e.pos())) e = new End(e.pos(), null, false, e.path()); // two ways into one switch
                    else if (e.stem() != null) {
                        stems.put(e.pos(), e.stem());
                        todo.add(e.pos());
                    }
                    if (e.bay()) bayEnds.add(e.pos());
                    ends[w] = e;
                }
                ways.put(sw, ends);
                wayDirs.put(sw, dirs);
            }
            Comparator<BlockPos> order = Comparator.comparingInt(rails::get);
            List<BlockPos> switches = new ArrayList<>(stems.keySet());
            switches.sort(order);
            List<BlockPos> bays = new ArrayList<>(bayEnds);
            bays.sort(order);
            Map<BlockPos, Integer> switchNo = new HashMap<>(), bayNo = new HashMap<>();
            for (int k = 0; k < switches.size(); k++) switchNo.put(switches.get(k), k);
            for (int b = 0; b < bays.size(); b++) bayNo.put(bays.get(b), b);
            int n = switches.size();
            int[][] child = new int[n][2];
            RailShape[][] shapes = new RailShape[n][2];
            List<BlockPos>[][] paths = new List[n][2];
            List<BlockPos> tiles = new ArrayList<>();
            for (int k = 0; k < n; k++) {
                BlockPos sw = switches.get(k);
                tiles.add(sw.below());
                End[] ends = ways.getOrDefault(sw, new End[2]);
                Direction[] dirs = wayDirs.getOrDefault(sw, new Direction[2]);
                for (int w = 0; w < 2; w++) {
                    End e = ends[w];
                    child[k][w] = node(e, switchNo, bayNo);
                    paths[k][w] = e == null ? List.of() : List.copyOf(e.path());
                    shapes[k][w] = dirs[w] == null ? null : shapeOf(stems.get(sw), dirs[w]);
                }
            }
            int rootNode = node(root, switchNo, bayNo);
            Yard yard = new Yard(n, bays.size(), rootNode, child);
            return new Room(start, List.copyOf(switches), List.copyOf(tiles), shapes, List.copyOf(bays), List.copyOf(levers), List.copyOf(gate), yard,
                    root == null ? List.of() : List.copyOf(root.path()), paths, area);
        }

        static int node(@Nullable End e, Map<BlockPos, Integer> switchNo, Map<BlockPos, Integer> bayNo) {
            if (e == null) return LOST;
            if (e.stem() != null && switchNo.containsKey(e.pos())) return switchNo.get(e.pos());
            if (e.bay() && bayNo.containsKey(e.pos())) return -(bayNo.get(e.pos()) + 1);
            return LOST;
        }
    }
}
