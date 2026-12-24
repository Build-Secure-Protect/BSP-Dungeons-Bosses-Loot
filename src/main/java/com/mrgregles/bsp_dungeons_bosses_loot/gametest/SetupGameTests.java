package com.mrgregles.bsp_dungeons_bosses_loot.gametest;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.api.BspDungeons;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Proves the GameTest wiring: the mod is loaded in the test server with its required mods (BSP-Core and GeckoLib, as dev
 * runs load them), its api answers, a mock player can be made, and the test worlds stand at midnight with the clock
 * stopped. Every server-side rule added later gets its own test class next to this one.
 */
@GameTestHolder(BspDungeonsBossesLoot.MODID)
@PrefixGameTestTemplate(false)
public class SetupGameTests {
    /** The empty 24 x 10 x 24 template every test fills itself (tools/gen_gametest_structures.py). */
    public static final String EMPTY = "empty";

    @GameTest(template = EMPTY)
    public void mod_is_loaded_with_its_required_mods_and_a_mock_player_can_be_made(GameTestHelper h) {
        for (String id : new String[]{BspDungeonsBossesLoot.MODID, "bsp_core", "geckolib"}) {
            if (!ModList.get().isLoaded(id)) {
                h.fail(id + " is not loaded in the dev run");
                return;
            }
        }
        if (BspDungeons.VERSION < 1) {
            h.fail("the api's version is " + BspDungeons.VERSION);
            return;
        }
        ServerPlayer player = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
        if (player.getGameProfile().getName().isEmpty() || !player.gameMode.isSurvival()) {
            h.fail("the mock player was not made as asked");
            return;
        }
        h.succeed();
    }

    @GameTest(template = EMPTY)
    public void the_test_worlds_stand_at_midnight_with_the_clock_stopped(GameTestHelper h) {
        long time = h.getLevel().getDayTime() % 24000L;
        if (h.getLevel().getGameRules().getBoolean(GameRules.RULE_DAYLIGHT)) {
            h.fail("the daylight cycle is running");
            return;
        }
        if (time != TestNight.MIDNIGHT) {
            h.fail("the time of day is " + time + ", not " + TestNight.MIDNIGHT);
            return;
        }
        h.succeed();
    }
}
