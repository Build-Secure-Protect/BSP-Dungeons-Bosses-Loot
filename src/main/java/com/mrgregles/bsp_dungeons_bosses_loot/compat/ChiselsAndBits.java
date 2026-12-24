package com.mrgregles.bsp_dungeons_bosses_loot.compat;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyIndex;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.ProtectedSpots;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.fml.ModList;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

/**
 * Chisels & Bits, optional, reached only through its public {@code api} package and only by reflection, looked up once
 * (this mod is never compiled against it). Everything that names its classes stays in the nested {@link Api} class,
 * which is never touched when the mod is not loaded.
 *
 * <p>(D221) A permission check registered with Chisels & Bits' {@code IPermissionHandler} refuses any chiselling or bit
 * placing whose area holds a protected spot of a copy ({@link CopyIndex#anyProtectedIn}), unless the player is creative
 * (never a fake player), as breaking is ({@link ProtectedSpots#mayBreak}). Memory only: no block and no chunk is read.
 * Chests are never chiselled anyway (Chisels & Bits refuses any block with a block entity).
 *
 * <p>(D228) Its pattern items (impose, carve, merge, place, removal) never ask that check. On the server they work as any
 * item does, so the placement guard of {@link ProtectedSpots} puts a protected block back; but a removal pattern gives the
 * player the removed bits before that guard runs, and an imposing one takes bits first. So a pattern used by a player who
 * is not creative (a fake player, such as Create's deployer, included) is stopped before it acts when the block clicked
 * or any block next to it (a pattern reaches no further) is a protected spot: the item use is denied, the block's own use
 * goes on. Its items are known by the api's {@code IPatternItem} interface. Memory only.
 *
 * <p>A missing Chisels & Bits, or one whose api this build does not know, costs the check and logs one line; it never
 * stops the game. If the area cannot be read, the check refuses only a player who stands inside a copy. Registered once,
 * at common setup.
 */
public final class ChiselsAndBits {
    public static final String MODID = "chiselsandbits";

    private static volatile boolean active;
    /** Chisels & Bits' {@code IPatternItem}, once found; null while the pattern guard is off. */
    private static volatile Class<?> patternType;
    private static boolean warned;
    private static boolean absentForTests;

    private ChiselsAndBits() {
    }

    /** Registers the permission check, once. Common setup, main thread. */
    public static void init() {
        if (!isPresent()) {
            BspDungeonsBossesLoot.LOGGER.info("BSP-Dungeons-Bosses-Loot: Chisels & Bits not loaded, no chiselling check");
            return;
        }
        if (active) return;
        if (register(Api::register)) {
            BspDungeonsBossesLoot.LOGGER.info("BSP-Dungeons-Bosses-Loot: Chisels & Bits found, a dungeon's protected spots cannot be chiselled");
        }
        if (patternType == null && registerPatterns(Api::patternType)) {
            MinecraftForge.EVENT_BUS.addListener(EventPriority.HIGH, ChiselsAndBits::onRightClick);
        }
    }

    /** Looks up the pattern items' interface; true when found. Any failure is caught and logged once: patterns are then left to the placement guard alone. */
    static boolean registerPatterns(PatternLookup lookup) {
        try {
            Class<?> found = lookup.find();
            if (found == null) return false;
            patternType = found;
            return true;
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            warnOnce("Chisels & Bits' pattern items are not the ones this build knows, so only the placement guard stops them at a dungeon's protected spots", e);
            return false;
        }
    }

    /** Whether the pattern guard is on. */
    public static boolean patternGuardActive() {
        return patternType != null;
    }

    /** Whether {@code stack} is one of Chisels & Bits' pattern items. */
    public static boolean isPattern(ItemStack stack) {
        Class<?> type = patternType;
        return type != null && !stack.isEmpty() && type.isInstance(stack.getItem());
    }

    /**
     * Whether {@code player} may not use the pattern {@code stack} on the block at {@code clicked}: a protected spot at it
     * or next to it, and a player who may not break one.
     */
    public static boolean patternRefused(Player player, ServerLevel level, ItemStack stack, BlockPos clicked) {
        if (!isPattern(stack) || ProtectedSpots.mayBreak(player)) return false;
        return CopyIndex.get(level).anyProtectedIn(clicked.offset(-1, -1, -1), clicked.offset(1, 1, 1));
    }

    static void onRightClick(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        if (!patternRefused(event.getEntity(), level, event.getItemStack(), event.getPos())) return;
        event.setUseItem(Event.Result.DENY);
        if (event.getEntity() instanceof ServerPlayer player && !(player instanceof FakePlayer)) {
            player.displayClientMessage(Component.translatable("message.bsp_dungeons_bosses_loot.protected.held"), true);
        }
    }

    /** How the pattern items' interface is found. */
    public interface PatternLookup {
        Class<?> find() throws ReflectiveOperationException;
    }

    public static boolean isPresent() {
        return !absentForTests && ModList.get().isLoaded(MODID);
    }

    /** Whether the permission check is registered with Chisels & Bits. */
    public static boolean isActive() {
        return active;
    }

    /** Runs {@code registrar}; true when it registered. Any failure is caught and logged once; the game goes on without the check. */
    static boolean register(Create.Registrar registrar) {
        try {
            registrar.register();
            active = true;
            return true;
        } catch (ReflectiveOperationException | LinkageError e) {
            warnOnce("Chisels & Bits' api is not the one this build knows, so a dungeon's protected spots can be chiselled", e);
        } catch (RuntimeException e) {
            warnOnce("Chisels & Bits refused the chiselling check, so a dungeon's protected spots can be chiselled", e);
        }
        return false;
    }

    /**
     * The check's answer for {@code player} changing the blocks from {@code from} to {@code to} in {@code level}: false
     * when the box holds a protected spot and the player may not break one. Any level that is not a server level (the
     * client's own guess) is allowed: the server decides.
     */
    public static boolean allowed(Player player, Object level, BlockPos from, BlockPos to) {
        if (!(level instanceof ServerLevel server) || from == null || to == null) return true;
        if (ProtectedSpots.mayBreak(player)) return true;
        return !CopyIndex.get(server).anyProtectedIn(from, to);
    }

    /** When the area could not be read: refuse only a player who may not break protected spots and stands inside a copy. */
    public static boolean allowedUnread(Player player) {
        if (player == null || ProtectedSpots.mayBreak(player)) return true;
        if (!(player.level() instanceof ServerLevel server)) return true;
        return CopyIndex.get(server).copiesAt(player.blockPosition()).isEmpty();
    }

    /** The checker's whole answer: the area read through {@code area}, or the fallback when that fails. */
    static boolean answer(Player player, AreaReader area) {
        Object level;
        BlockPos from, to;
        try {
            level = area.level();
            from = area.from();
            to = area.to();
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            warnOnce("Chisels & Bits' area could not be read, so chiselling is refused only inside a copy", e);
            return allowedUnread(player);
        }
        try {
            return allowed(player, level, from, to);
        } catch (RuntimeException e) {
            warnOnce("the chiselling check failed, so it refused the chisel only inside a copy", e);
            return allowedUnread(player);
        }
    }

    private static void warnOnce(String what, Throwable e) {
        if (warned) return;
        warned = true;
        BspDungeonsBossesLoot.LOGGER.error("BSP-Dungeons-Bosses-Loot: {} ({})", what, e.toString());
    }

    /** An area Chisels & Bits asks about: its level and its two corner blocks. */
    interface AreaReader {
        Object level() throws ReflectiveOperationException;

        BlockPos from() throws ReflectiveOperationException;

        BlockPos to() throws ReflectiveOperationException;
    }

    /** GameTests: behave as if Chisels & Bits were not loaded (the registered check stays registered). */
    public static void setAbsentForTests(boolean absent) {
        absentForTests = absent;
    }

    /** GameTests: run {@code registrar} as the registration would (it must not register anything real). */
    public static boolean registerForTests(Create.Registrar registrar) {
        boolean was = active;
        boolean ok = register(registrar);
        active = was;
        return ok;
    }

    /** GameTests: the checker's answer for an area read through {@code area}. */
    public static boolean answerForTests(Player player, Object level, BlockPos from, BlockPos to, RuntimeException fails) {
        return answer(player, new AreaReader() {
            @Override
            public Object level() {
                if (fails != null) throw fails;
                return level;
            }

            @Override
            public BlockPos from() {
                return from;
            }

            @Override
            public BlockPos to() {
                return to;
            }
        });
    }

    /** GameTests: run {@code lookup} as the pattern lookup would; the real pattern guard is kept as it was. */
    public static boolean registerPatternsForTests(PatternLookup lookup) {
        Class<?> was = patternType;
        boolean ok = registerPatterns(lookup);
        patternType = was;
        return ok;
    }

    /** GameTests: back to the real mod, with nothing remembered but the registration itself. */
    public static void resetForTests() {
        absentForTests = false;
        warned = false;
    }

    /**
     * GameTests: Chisels & Bits' own answer, through its api: {@code IPermissionHandler.canManipulate} for the area
     * from {@code from} to {@code to} made by its {@code IMutatorFactory}.
     */
    public static boolean chiselsAndBitsSaysAllowed(Player player, ServerLevel level, BlockPos from, BlockPos to) throws ReflectiveOperationException {
        return Api.canManipulate(player, level, from, to);
    }

    /** Chisels & Bits' api, by reflection. Touched only when the mod is loaded. */
    private static final class Api {
        private static final String API = "mod.chiselsandbits.api.";
        private static Method getWorld, getStart, getEnd;

        static void register() throws ReflectiveOperationException {
            Class<?> handlerType = Class.forName(API + "permissions.IPermissionHandler");
            Class<?> checkerType = Class.forName(API + "permissions.IPermissionChecker");
            Class<?> worldObject = Class.forName(API + "util.IWorldObject");
            Class<?> areaType = Class.forName(API + "multistate.accessor.world.IWorldAreaAccessor");
            getWorld = worldObject.getMethod("getWorld");
            getStart = worldObject.getMethod("getInWorldStartBlockPoint");
            getEnd = worldObject.getMethod("getInWorldEndBlockPoint");
            Method asked = checkerType.getMethod("isAllowed", Player.class, areaType);
            Object handler = handlerType.getMethod("getInstance").invoke(null);
            Method registerChecker = handlerType.getMethod("registerChecker", checkerType);
            InvocationHandler checker = (proxy, method, args) -> {
                if (method.equals(asked)) {
                    Object area = args[1];
                    return answer((Player) args[0], new AreaReader() {
                        @Override
                        public Object level() throws ReflectiveOperationException {
                            return call(getWorld, area);
                        }

                        @Override
                        public BlockPos from() throws ReflectiveOperationException {
                            return (BlockPos) call(getStart, area);
                        }

                        @Override
                        public BlockPos to() throws ReflectiveOperationException {
                            return (BlockPos) call(getEnd, area);
                        }
                    });
                }
                return switch (method.getName()) {
                    case "equals" -> proxy == args[0];
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "toString" -> "bsp_dungeons_bosses_loot:protected_spots";
                    default -> throw new UnsupportedOperationException(method.getName());
                };
            };
            Object proxy = Proxy.newProxyInstance(checkerType.getClassLoader(), new Class<?>[]{checkerType}, checker);
            // the registration handle is kept by Chisels & Bits; closing it would remove the check, which never happens
            call(registerChecker, handler, proxy);
        }

        static Class<?> patternType() throws ClassNotFoundException {
            return Class.forName(API + "item.pattern.IPatternItem");
        }

        static boolean canManipulate(Player player, ServerLevel level, BlockPos from, BlockPos to) throws ReflectiveOperationException {
            Class<?> factoryType = Class.forName(API + "multistate.mutator.IMutatorFactory");
            Object factory = factoryType.getMethod("getInstance").invoke(null);
            Object area = call(factoryType.getMethod("covering", net.minecraft.world.level.LevelAccessor.class, BlockPos.class, BlockPos.class), factory, level, from, to);
            Class<?> handlerType = Class.forName(API + "permissions.IPermissionHandler");
            Class<?> areaType = Class.forName(API + "multistate.accessor.world.IWorldAreaAccessor");
            Object handler = handlerType.getMethod("getInstance").invoke(null);
            return (Boolean) call(handlerType.getMethod("canManipulate", Player.class, areaType), handler, player, area);
        }

        private static Object call(Method m, Object on, Object... args) throws ReflectiveOperationException {
            try {
                return m.invoke(on, args);
            } catch (InvocationTargetException e) {
                Throwable cause = e.getCause();
                if (cause instanceof RuntimeException r) throw r;
                if (cause instanceof Error err) throw err;
                throw e;
            }
        }
    }
}
