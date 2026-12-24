package com.mrgregles.bsp_dungeons_bosses_loot.trap;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * The Pendulum Blade (Trap Blocks brief, section 4; the crescent axe look, D110): a ceiling block whose iron arm and
 * steel crescent swing across the corridor, from wall to wall.
 * <ul>
 *   <li>{@link #AXIS} is the bearing's axis: the way the corridor runs. The blade swings in the upright plane across it.
 *   A player who sets one down gives it the axis they face along, so it swings across their way.</li>
 *   <li>The swing keeps time from the world's clock: {@link #angle} = {@link #AMPLITUDE} · sin(2π · (gameTime + offset)
 *   / {@link #PERIOD_TICKS}), with the offset taken from the block's place ({@link #offset}). The server and every
 *   client work out where the blade is from the game time alone, with no packet.</li>
 *   <li>A living thing the blade touches, players and mobs alike (D119), takes {@link #DAMAGE} through the mod's own
 *   damage type {@link #DAMAGE_TYPE} ("was cut by a Pendulum Blade"), which armour reduces and nothing bypasses, and a
 *   light knockback along the swing. It is hit once per pass: {@link PendulumBladeBlockEntity} keeps who it hit in which
 *   pass, in memory.</li>
 *   <li>Players in creative or spectator mode are left alone, as by the other traps (D134, D137).</li>
 * </ul>
 * Only an armed blade swings and hits; an unarmed one hangs still. The hit check runs only with a player within
 * {@link #PLAYER_NEAR} blocks, and is a box search of the loaded entities, which loads nothing.
 *
 * <p>The blade's shape here is the shape tools/gen_trap_assets.py draws (the arm and the crescent models), so the hits
 * follow what players see.
 */
public class PendulumBladeBlock extends TrapBlock implements EntityBlock {
    /** The bearing's axis, along the corridor: X or Z. */
    public static final EnumProperty<Direction.Axis> AXIS = BlockStateProperties.HORIZONTAL_AXIS;

    /** A full swing, there and back: 3 s (D114). */
    public static final int PERIOD_TICKS = 60;
    /** One pass: from one side to the other. */
    public static final int PASS_TICKS = PERIOD_TICKS / 2;
    /** The arc either side of hanging straight: 0.75 rad, 43 degrees (D114). */
    public static final double AMPLITUDE = 0.75;
    /** 8 damage (4 hearts) a pass, before armour (D114). */
    public static final float DAMAGE = 8.0F;
    /** A light knockback along the swing: a little less than a plain hit's 0.4. */
    public static final double KNOCKBACK = 0.3;
    /** The hit check runs only with a player this near (D114). */
    public static final double PLAYER_NEAR = 8.0;

    /** The mod's own damage type: tools/gen_trap_assets.py writes it, tools/gen_lang.py its death messages. */
    public static final ResourceKey<DamageType> DAMAGE_TYPE = ResourceKey.create(Registries.DAMAGE_TYPE, new ResourceLocation(BspDungeonsBossesLoot.MODID, "pendulum_blade"));

    // ---- the blade's shape, in blocks (tools/gen_trap_assets.py: PEND_*) ------------------------------------------
    /** The pivot: the middle of the bearing, this far up the block. */
    public static final double PIVOT_Y = 5.0 / 16;
    /** From the pivot to the middle of the hub at the arm's foot: the arm reaches about 3 blocks below the ceiling (D114). */
    public static final double ARM = 3.0;
    /** The crescent: its horns this far either side of the arm, level with the hub plus {@link #HORN}. */
    public static final double CRESCENT_HALF_WIDTH = 14.0 / 16;
    public static final double HORN = 1.0 / 16;
    /** How far the honed outer edge and the inner curve dip below the horns at the middle. */
    public static final double OUTER_DIP = 12.0 / 16, INNER_DIP = 5.0 / 16;
    /** The steel's thickness and a little more: an entity this close to a point of the blade is touched by it. */
    public static final double REACH = 0.1;

    /** Points along the arm and over the crescent, in the swing's own frame: u across the swing, v up from the pivot. */
    private static final double[][] BLADE_POINTS = bladePoints();

    /** The stone cap and lip, and the bearing between its cheek plates (the model's parts, a little simplified). */
    private static final VoxelShape SHAPE_Z = Shapes.or(Block.box(0, 10, 0, 16, 16, 16), Block.box(1, 8, 1, 15, 10, 15), Block.box(5, 1.5, 2.5, 11, 8, 13.5));
    private static final VoxelShape SHAPE_X = Shapes.or(Block.box(0, 10, 0, 16, 16, 16), Block.box(1, 8, 1, 15, 10, 15), Block.box(2.5, 1.5, 5, 13.5, 8, 11));

    public PendulumBladeBlock(BlockBehaviour.Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(AXIS, Direction.Axis.Z));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(AXIS);
    }

    /** The bearing runs the way the player faces, so the blade swings across their way. */
    @Override
    protected BlockState placementState(BlockPlaceContext context) {
        return defaultBlockState().setValue(AXIS, context.getHorizontalDirection().getAxis());
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(AXIS) == Direction.Axis.Z ? SHAPE_Z : SHAPE_X;
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rotation) {
        if (rotation == Rotation.CLOCKWISE_90 || rotation == Rotation.COUNTERCLOCKWISE_90) {
            return state.setValue(AXIS, state.getValue(AXIS) == Direction.Axis.X ? Direction.Axis.Z : Direction.Axis.X);
        }
        return state;
    }

    // ---- the swing ----------------------------------------------------------------------------------------------

    /** Where in its swing the blade at {@code pos} starts, 0 to {@link #PERIOD_TICKS} - 1: spread by its place, so blades in a row swing out of step. */
    public static int offset(BlockPos pos) {
        return (int) Math.floorMod(Mth.getSeed(pos), (long) PERIOD_TICKS);
    }

    /** The blade's angle at {@code time} (game ticks, with any part tick): positive swings it toward +{@link #across}. */
    public static double angle(double time, BlockPos pos) {
        return AMPLITUDE * Math.sin(2 * Math.PI * (time + offset(pos)) / PERIOD_TICKS);
    }

    /**
     * Which pass the blade at {@code pos} is in at {@code gameTime}: the passes run from one side's turn to the other's,
     * so the middle of each pass is where the blade hangs straight.
     */
    public static long pass(long gameTime, BlockPos pos) {
        return Math.floorDiv(gameTime + offset(pos) - PERIOD_TICKS / 4, (long) PASS_TICKS);
    }

    /** Which way the blade moves along {@link #across} at {@code gameTime}: 1 or -1 (at a turn, back toward the middle). */
    public static int heading(long gameTime, BlockPos pos) {
        double phase = 2 * Math.PI * (gameTime + offset(pos)) / PERIOD_TICKS;
        double c = Math.cos(phase);
        if (Math.abs(c) > 1.0E-9) return c > 0 ? 1 : -1;
        return Math.sin(phase) > 0 ? -1 : 1;
    }

    /** The level direction the blade swings along: across the bearing's axis. */
    public static Vec3 across(Direction.Axis axis) {
        return axis == Direction.Axis.Z ? new Vec3(1, 0, 0) : new Vec3(0, 0, 1);
    }

    public static Vec3 pivot(BlockPos pos) {
        return new Vec3(pos.getX() + 0.5, pos.getY() + PIVOT_Y, pos.getZ() + 0.5);
    }

    // ---- the blade's place and what it touches -------------------------------------------------------------------

    private static double[][] bladePoints() {
        List<double[]> out = new ArrayList<>();
        // the arm, from just under the bearing to the hub
        for (double v = -0.25; v >= -ARM - 1.0E-9; v -= 0.25) out.add(new double[]{0, v});
        // the hub
        for (double u : new double[]{-0.125, 0.125}) out.add(new double[]{u, -ARM});
        // the crescent: its honed outer edge, its inner curve and the steel between, every two sixteenths across
        for (int k = -13; k <= 13; k += 2) {
            double u = k / 16.0;
            double s = 1 - (u / CRESCENT_HALF_WIDTH) * (u / CRESCENT_HALF_WIDTH);
            double outer = -ARM + HORN - OUTER_DIP * s, inner = -ARM + HORN - INNER_DIP * s;
            out.add(new double[]{u, outer});
            out.add(new double[]{u, (outer + inner) / 2});
            out.add(new double[]{u, inner});
        }
        return out.toArray(new double[0][]);
    }

    /** The points of the blade in the level, for a blade at {@code pos} with its bearing along {@code axis}, swung to {@code angle}. */
    public static List<Vec3> bladeAt(BlockPos pos, Direction.Axis axis, double angle) {
        Vec3 pivot = pivot(pos), across = across(axis);
        double cos = Math.cos(angle), sin = Math.sin(angle);
        List<Vec3> out = new ArrayList<>(BLADE_POINTS.length);
        for (double[] p : BLADE_POINTS) {
            double a = p[0] * cos - p[1] * sin, up = p[0] * sin + p[1] * cos;
            out.add(pivot.add(across.scale(a)).add(0, up, 0));
        }
        return out;
    }

    /** The box round {@code points}, widened by {@link #REACH}: the area the entity search looks in. */
    public static AABB bounds(List<Vec3> points) {
        double x0 = Double.MAX_VALUE, y0 = Double.MAX_VALUE, z0 = Double.MAX_VALUE, x1 = -Double.MAX_VALUE, y1 = -Double.MAX_VALUE, z1 = -Double.MAX_VALUE;
        for (Vec3 p : points) {
            x0 = Math.min(x0, p.x); y0 = Math.min(y0, p.y); z0 = Math.min(z0, p.z);
            x1 = Math.max(x1, p.x); y1 = Math.max(y1, p.y); z1 = Math.max(z1, p.z);
        }
        return new AABB(x0, y0, z0, x1, y1, z1).inflate(REACH);
    }

    /** Whether the blade, as {@code points}, touches {@code box}. */
    public static boolean touches(List<Vec3> points, AABB box) {
        AABB reach = box.inflate(REACH);
        for (Vec3 p : points) if (reach.contains(p)) return true;
        return false;
    }

    /** Whether the blade cuts {@code entity}: a living thing, not a player in creative or spectator mode. */
    public static boolean cuts(LivingEntity entity) {
        if (!entity.isAlive()) return false;
        return !(entity instanceof Player player && (player.isCreative() || player.isSpectator()));
    }

    /**
     * The living things the blade at {@code pos} touches when swung to {@code angle}. A box search of the entities the level
     * already holds (and the GameTests' own players, {@link TrapNearby#testPlayersTouching}): it reads no block and loads no
     * chunk.
     */
    public static List<LivingEntity> touching(Level level, BlockPos pos, Direction.Axis axis, double angle) {
        List<Vec3> points = bladeAt(pos, axis, angle);
        AABB area = bounds(points);
        List<LivingEntity> out = new ArrayList<>(level.getEntitiesOfClass(LivingEntity.class, area, e -> cuts(e) && touches(points, e.getBoundingBox())));
        for (Player player : TrapNearby.testPlayersTouching(level, Vec3.atCenterOf(pos), area)) {
            if (!out.contains(player) && cuts(player) && touches(points, player.getBoundingBox())) out.add(player);
        }
        return out;
    }

    /** The blade's own damage source: no attacker and no place, so nothing but armour and the like stands in its way. */
    public static DamageSource damageSource(Level level) {
        return new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(DAMAGE_TYPE));
    }

    /**
     * One cut: {@link #DAMAGE} through the blade's damage type, then the knockback along the blade's way. Returns whether
     * it took (vanilla's hurt cooldown or an invulnerable mob can refuse it).
     */
    public static boolean cut(Level level, LivingEntity entity, Direction.Axis axis, int heading) {
        if (!entity.hurt(damageSource(level), DAMAGE)) return false;
        Vec3 push = across(axis).scale(heading);
        // knockback pushes away from the point it is given
        entity.knockback(KNOCKBACK, -push.x, -push.z);
        return true;
    }

    // ---- the block entity ------------------------------------------------------------------------------------------

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new PendulumBladeBlockEntity(pos, state);
    }

    @Override
    @Nullable
    @SuppressWarnings("unchecked")
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (type != TrapBlocks.PENDULUM_BLADE_BLOCK_ENTITY.get()) return null;
        return level.isClientSide
                ? (BlockEntityTicker<T>) (BlockEntityTicker<PendulumBladeBlockEntity>) (l, pos, s, blade) -> blade.clientTick(l, pos, s)
                : (BlockEntityTicker<T>) (BlockEntityTicker<PendulumBladeBlockEntity>) (l, pos, s, blade) -> blade.serverTick(l, pos, s);
    }
}
