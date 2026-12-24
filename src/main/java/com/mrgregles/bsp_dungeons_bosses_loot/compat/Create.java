package com.mrgregles.bsp_dungeons_bosses_loot.compat;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyIndex;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.fml.ModList;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

/**
 * Create, optional, reached only through its public {@code api} package and only by reflection, looked up once (this mod
 * is never compiled against Create). Everything that names Create's classes stays in the nested {@link Api} class, which
 * is never touched when Create is not loaded.
 *
 * <p><b>Contraptions</b> (D220): a movement check registered with Create's {@code BlockMovementChecks} says "not allowed"
 * at every protected spot of a copy ({@link CopyIndex#isProtected}), so no piston, bearing, gantry, pulley or cart
 * contraption ever picks one up: Create then refuses to assemble the whole contraption. Everywhere else the check passes,
 * so Create and other mods' checks decide as before. Memory only: no block and no chunk is read.
 *
 * <p>Create's drills and saws are kept out of copies by the block tag {@code bsp_dungeons_bosses_loot:barred_in_copies}
 * ({@code copy/BarredInCopies}), which needs nothing from this class.
 *
 * <p>A missing Create, or one whose api this build does not know, costs the check and logs one line; it never stops the
 * game. Registered once, at common setup.
 */
public final class Create {
    public static final String MODID = "create";

    private static volatile boolean active;
    private static boolean warned;
    private static boolean absentForTests;

    private Create() {
    }

    /** Registers the movement check, once. Common setup, main thread. */
    public static void init() {
        if (!isPresent()) {
            BspDungeonsBossesLoot.LOGGER.info("BSP-Dungeons-Bosses-Loot: Create not loaded, no contraption check");
            return;
        }
        if (active) return;
        if (register(Api::register)) {
            BspDungeonsBossesLoot.LOGGER.info("BSP-Dungeons-Bosses-Loot: Create found, contraptions never pick up a dungeon's protected spots");
        }
    }

    public static boolean isPresent() {
        return !absentForTests && ModList.get().isLoaded(MODID);
    }

    /** Whether the movement check is registered with Create. */
    public static boolean isActive() {
        return active;
    }

    /**
     * Runs {@code registrar}; true when it registered. Any failure (an api this build does not know, a throw inside
     * Create) is caught and logged once, and the game goes on without the check.
     */
    static boolean register(Registrar registrar) {
        try {
            registrar.register();
            active = true;
            return true;
        } catch (ReflectiveOperationException | LinkageError e) {
            warnOnce("Create's api is not the one this build knows, so contraptions may pick up a dungeon's protected spots", e);
        } catch (RuntimeException e) {
            warnOnce("Create refused the contraption check, so contraptions may pick up a dungeon's protected spots", e);
        }
        return false;
    }

    /**
     * The check's answer: false (Create's FAIL) at a protected spot, null (PASS, let the next check decide) anywhere
     * else, in any level that is not a server level (Create's schematic and contraption worlds) and on any failure here.
     */
    public static Boolean movementAllowed(Object level, BlockPos pos) {
        try {
            if (level instanceof ServerLevel server && pos != null && CopyIndex.get(server).isProtected(pos)) return Boolean.FALSE;
        } catch (RuntimeException e) {
            warnOnce("the contraption check failed, so it let Create decide", e);
        }
        return null;
    }

    private static void warnOnce(String what, Throwable e) {
        if (warned) return;
        warned = true;
        BspDungeonsBossesLoot.LOGGER.error("BSP-Dungeons-Bosses-Loot: {} ({})", what, e.toString());
    }

    /** One registration with another mod's api (shared with {@link ChiselsAndBits}). */
    @FunctionalInterface
    public interface Registrar {
        void register() throws ReflectiveOperationException;
    }

    /** GameTests: behave as if Create were not loaded (null-safe; the registered check stays registered). */
    public static void setAbsentForTests(boolean absent) {
        absentForTests = absent;
    }

    /** GameTests: run {@code registrar} as the registration would (it must not register anything real). */
    public static boolean registerForTests(Registrar registrar) {
        boolean was = active;
        boolean ok = register(registrar);
        active = was;
        return ok;
    }

    /** GameTests: back to the real mod, with nothing remembered but the registration itself. */
    public static void resetForTests() {
        absentForTests = false;
        warned = false;
    }

    /** GameTests: Create's own answer, through its api ({@code BlockMovementChecks.isMovementAllowed}). */
    public static boolean createSaysMovementAllowed(ServerLevel level, BlockPos pos) throws ReflectiveOperationException {
        return Api.isMovementAllowed(level, pos);
    }

    /** Create's api, by reflection. Touched only when Create is loaded. */
    private static final class Api {
        private static final String CHECKS = "com.simibubi.create.api.contraption.BlockMovementChecks";

        static void register() throws ReflectiveOperationException {
            Class<?> checks = Class.forName(CHECKS);
            Class<?> check = Class.forName(CHECKS + "$MovementAllowedCheck");
            @SuppressWarnings({"unchecked", "rawtypes"})
            Class<Enum> result = (Class<Enum>) Class.forName(CHECKS + "$CheckResult");
            @SuppressWarnings("unchecked")
            Object fail = Enum.valueOf(result, "FAIL");
            @SuppressWarnings("unchecked")
            Object pass = Enum.valueOf(result, "PASS");
            Method asked = check.getMethod("isMovementAllowed", net.minecraft.world.level.block.state.BlockState.class,
                    net.minecraft.world.level.Level.class, BlockPos.class);
            Method registerCheck = checks.getMethod("registerMovementAllowedCheck", check);
            InvocationHandler handler = (proxy, method, args) -> {
                if (method.equals(asked)) {
                    return movementAllowed(args[1], (BlockPos) args[2]) == Boolean.FALSE ? fail : pass;
                }
                return switch (method.getName()) {
                    case "equals" -> proxy == args[0];
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "toString" -> "bsp_dungeons_bosses_loot:protected_spots";
                    default -> throw new UnsupportedOperationException(method.getName());
                };
            };
            Object proxy = Proxy.newProxyInstance(check.getClassLoader(), new Class<?>[]{check}, handler);
            invoke(registerCheck, null, proxy);
        }

        static boolean isMovementAllowed(ServerLevel level, BlockPos pos) throws ReflectiveOperationException {
            Method m = Class.forName(CHECKS).getMethod("isMovementAllowed", net.minecraft.world.level.block.state.BlockState.class,
                    net.minecraft.world.level.Level.class, BlockPos.class);
            return (Boolean) invoke(m, null, level.getBlockState(pos), level, pos);
        }

        /** Calls {@code m}, passing on a throw from inside Create as itself rather than wrapped. */
        private static Object invoke(Method m, Object on, Object... args) throws ReflectiveOperationException {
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
