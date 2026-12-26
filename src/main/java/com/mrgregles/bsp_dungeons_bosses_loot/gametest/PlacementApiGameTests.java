package com.mrgregles.bsp_dungeons_bosses_loot.gametest;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.api.BspDungeons;
import com.mrgregles.bsp_dungeons_bosses_loot.api.DungeonPlacements;
import com.mrgregles.bsp_dungeons_bosses_loot.api.event.DungeonPlacementEvent;
import com.mrgregles.bsp_dungeons_bosses_loot.place.PlacementApi;
import com.mrgregles.bsp_dungeons_bosses_loot.place.Placements;
import com.mrgregles.bsp_dungeons_bosses_loot.place.Site;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.DungeonFile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;

import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.CopySealGameTests.check;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.DungeonStructureGameTests.far;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.PlacementGameTests.FORM;

/**
 * The placement api for the staff panel (DBL-5a2, D542 to D546): {@link BspDungeons#placements()}, its answers and its
 * events ({@link DungeonPlacementEvent}). One test drives the server's own queue through the api from report to removal
 * (far slot 307); one drives a queue of its own to see every event (slot 308); one reads the dungeons, the version and the
 * refusals off the server thread.
 */
@GameTestHolder(BspDungeonsBossesLoot.MODID)
@PrefixGameTestTemplate(false)
@Mod.EventBusSubscriber(modid = BspDungeonsBossesLoot.MODID)
public class PlacementApiGameTests {
    private static final String EMPTY = SetupGameTests.EMPTY;
    private static final String BATCH = "dbl_placement_far";

    private static final List<DungeonPlacementEvent> SEEN = new CopyOnWriteArrayList<>();

    @SubscribeEvent
    public static void onPlacementEvent(DungeonPlacementEvent event) {
        SEEN.add(event);
    }

    /** The events seen for job {@code job}, in order. */
    static List<DungeonPlacementEvent> of(int job) {
        List<DungeonPlacementEvent> out = new ArrayList<>();
        for (DungeonPlacementEvent e : SEEN) if (e.job() == job) out.add(e);
        return out;
    }

    static String kinds(List<DungeonPlacementEvent> events) {
        List<String> out = new ArrayList<>();
        for (DungeonPlacementEvent e : events) out.add(e.getClass().getSimpleName());
        return String.join(",", out);
    }

    /**
     * D542, D544, D545: through the api, a report names the form, its turn, its box and no refusal, and an id that starts
     * exactly that site once; the job is listed, runs on the server's own queue and is told as queued, writing and done, the
     * done naming the copy listed as placed with its actor and time. Removal through the api is told as queued and removed.
     * An unknown form, a report started twice, and a copy not placed this way are refused.
     */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 2400)
    public void the_api_reports_starts_and_removes_a_placement_on_the_servers_queue_and_tells_each_step(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        MinecraftServer server = level.getServer();
        DungeonPlacements api = BspDungeons.placements();
        DungeonFile f = PlacementGameTests.file(level);
        BlockPos mid = far(h, 307, 0);
        int half = PlacementGameTests.half(f);
        PlacementGameTests.holdLand(level, mid, half);
        int[] job = {-1, -1, -1}; // placement, its copy, removal
        h.startSequence()
                .thenWaitUntil(() -> {
                    check(PlacementGameTests.landReady(level, mid, half), "the land is not loaded yet");
                    check(Placements.get(server).queue().isEmpty(), "the server's queue still holds a job");
                })
                .thenExecute(() -> {
                    PlacementGameTests.dry(level, mid, half);
                    DungeonPlacements.SiteReport bad = api.report(level, "carvers_deep", "9q", mid.getX(), mid.getZ());
                    check(bad.refused() && bad.id().isEmpty() && bad.lines().size() == 1 && bad.lines().get(0).code().equals("UNKNOWN"), "an unknown form was not refused: " + bad);
                    DungeonPlacements.SiteReport r = api.report(level, "carvers_deep", "1s", mid.getX(), mid.getZ());
                    check(!r.refused() && !r.id().isEmpty() && r.box() != null && r.form().equals("1s"), "the report is " + r);
                    for (DungeonPlacements.Line l : r.lines()) check(!l.refuses(), "a refusing line in a site not refused: " + l);
                    int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, mid.getX(), mid.getZ());
                    check(r.surface() == top && r.turn() >= 0 && r.turn() < 4, "the report's surface " + r.surface() + " (the ground's " + top + ") or turn " + r.turn());
                    DungeonPlacements.Result st = api.start(level, r.id(), "dbl-test");
                    check(st.ok() && st.job() >= 0, "the start was refused: " + st);
                    DungeonPlacements.Result again = api.start(level, r.id(), "dbl-test");
                    check(!again.ok() && again.message().startsWith("No site report"), "a report was started twice, or refused for another reason: " + again);
                    List<DungeonPlacements.Job> jobs = api.jobs(server);
                    check(jobs.size() == 1 && jobs.get(0).number() == st.job() && jobs.get(0).position() == 0 && jobs.get(0).actor().equals("dbl-test")
                            && jobs.get(0).box().equals(r.box()), "the jobs listed are " + jobs);
                    check(!api.remove(level, 987_654, "dbl-test").ok(), "a copy that does not exist was taken for removal");
                    job[0] = st.job();
                })
                .thenWaitUntil(() -> {
                    boolean done = false;
                    for (DungeonPlacements.Placed p : api.placed(server)) if (p.number() == job[0]) done = true;
                    check(done, "the placement is not done yet");
                })
                .thenExecute(() -> {
                    DungeonPlacements.Placed p = null;
                    for (DungeonPlacements.Placed x : api.placed(server)) if (x.number() == job[0]) p = x;
                    check(p.copyId() >= 0 && p.actor().equals("dbl-test") && p.placedAt() > 0 && p.form().equals("carvers_deep_1s"), "the placed copy is listed as " + p);
                    List<DungeonPlacementEvent> events = of(job[0]);
                    check(kinds(events).equals("Queued,Writing,Done"), "the placement was told as " + kinds(events));
                    DungeonPlacementEvent.Done done = (DungeonPlacementEvent.Done) events.get(2);
                    check(done.copyId() == p.copyId() && done.actor().equals("dbl-test") && !done.removal() && done.form().equals("carvers_deep_1s"), "the done event names " + done.copyId());
                    DungeonPlacements.Result rm = api.remove(level, p.copyId(), "dbl-test");
                    check(rm.ok(), "the removal was refused: " + rm);
                    check(!api.remove(level, p.copyId(), "dbl-test").ok(), "a removal was queued twice");
                    job[1] = p.copyId();
                    job[2] = rm.job();
                })
                .thenWaitUntil(() -> {
                    for (DungeonPlacements.Placed x : api.placed(server)) check(x.number() != job[0], "the copy is not removed yet");
                })
                .thenExecute(() -> {
                    List<DungeonPlacementEvent> events = of(job[2]);
                    check(kinds(events).equals("Queued,Removed"), "the removal was told as " + kinds(events));
                    check(((DungeonPlacementEvent.Removed) events.get(1)).copyId() == job[1] && events.get(1).removal(), "the removed event names another copy");
                    PlacementGameTests.releaseLand(level, mid, half);
                })
                .thenSucceed();
    }

    /**
     * D543, D544, D541: every event of a job, on a queue of the test's own: a waiting job cancelled (told, naming who); a job
     * that has started cannot be cancelled; writing, a pause for a player (told once, naming them, and listed while it
     * lasts), done; a removal refused for a player inside (told with the game's sentence), then removed.
     */
    @GameTest(template = EMPTY, batch = BATCH, timeoutTicks = 1200)
    public void every_event_of_a_job_is_posted_once_and_only_a_waiting_job_can_be_cancelled(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        MinecraftServer server = level.getServer();
        DungeonFile f = PlacementGameTests.file(level);
        long seed = PlacementGameTests.seedFor(f, r -> true);
        BlockPos mid = far(h, 308, 0);
        int half = PlacementGameTests.half(f);
        PlacementGameTests.holdLand(level, mid, half);
        h.startSequence()
                .thenWaitUntil(() -> check(PlacementGameTests.landReady(level, mid, half), "the land is not loaded yet"))
                .thenExecute(() -> {
                    PlacementGameTests.dry(level, mid, half);
                    Site site = Site.survey(level, FORM, seed, mid.getX(), mid.getZ(), List.of(), List.of());
                    check(!site.refused(), "the site is refused: " + site.notes);
                    List<ServerPlayer> who = new ArrayList<>();
                    ServerPlayer player = MockPlayers.serverPlayer(h, GameType.SURVIVAL);
                    player.setPos(site.box.getCenter().getX() + 0.5, site.surface, site.box.getCenter().getZ() + 0.5);
                    Placements q = Placements.detached();
                    q.setPlayersForTests(l -> who);
                    Placements.Job a = q.enqueue(level, site, "dbl-test", null);
                    Placements.Job b = q.enqueue(level, FORM, seed, mid.getX(), mid.getZ() + 160, site.surface, "dbl-test", null);
                    check(PlacementApi.jobsOf(q).size() == 2 && PlacementApi.jobsOf(q).get(1).position() == 1, "the jobs listed are " + PlacementApi.jobsOf(q));
                    DungeonPlacements.Result c = PlacementApi.cancel(server, q, b.number, "staff-x");
                    check(c.ok() && q.queue().size() == 1, "the waiting job was not cancelled: " + c);
                    check(kinds(of(b.number)).equals("Queued,Cancelled") && ((DungeonPlacementEvent.Cancelled) of(b.number).get(1)).by().equals("staff-x"),
                            "the cancelled job was told as " + kinds(of(b.number)));
                    check(!PlacementApi.cancel(server, q, 424_242, "staff-x").ok(), "a job that does not exist was cancelled");
                    while (a.phase() == Placements.Phase.WAIT) PlacementGameTests.step(q, server);
                    DungeonPlacements.Result late = PlacementApi.cancel(server, q, a.number, "staff-x");
                    check(!late.ok() && q.queue().size() == 1, "a started job was cancelled: " + late);
                    while (a.phase() != Placements.Phase.WRITE) PlacementGameTests.step(q, server);
                    PlacementGameTests.step(q, server);
                    who.add(player);
                    for (int k = 0; k < 3; k++) PlacementGameTests.step(q, server);
                    DungeonPlacements.Job listed = PlacementApi.jobsOf(q).get(0);
                    String name = player.getGameProfile().getName();
                    check(name.equals(listed.pausedFor()) && listed.phase().equals("WRITE") && listed.parts() > 0, "the paused job is listed as " + listed);
                    who.clear();
                    PlacementGameTests.runAll(q, server);
                    List<DungeonPlacementEvent> events = of(a.number);
                    check(kinds(events).equals("Queued,Writing,Paused,Done"), "the placement was told as " + kinds(events));
                    check(((DungeonPlacementEvent.Paused) events.get(2)).player().equals(name), "the pause names another player");
                    Placements.Placed placed = q.placed().get(0);
                    who.add(player);
                    Placements.Job r1 = q.enqueueRemoval(placed, "dbl-test", null);
                    PlacementGameTests.runAll(q, server);
                    List<DungeonPlacementEvent> refused = of(r1.number);
                    check(kinds(refused).equals("Queued,Refused") && ((DungeonPlacementEvent.Refused) refused.get(1)).message().contains(name),
                            "the refused removal was told as " + kinds(refused) + " " + (refused.size() > 1 && refused.get(1) instanceof DungeonPlacementEvent.Refused x ? x.message() : ""));
                    who.clear();
                    Placements.Job r2 = q.enqueueRemoval(placed, "dbl-test", null);
                    PlacementGameTests.runAll(q, server);
                    check(kinds(of(r2.number)).equals("Queued,Removed"), "the removal was told as " + kinds(of(r2.number)));
                    PlacementGameTests.releaseLand(level, mid, half);
                })
                .thenSucceed();
    }

    /**
     * D21, D545: the api's version is 2 (read as a caller should, by reflection); it lists the Carvers' Deep and its nine
     * forms, three of each size; and from any thread but the server's every action is refused and every list is empty.
     */
    @GameTest(template = EMPTY)
    public void the_api_lists_the_dungeons_is_version_3_and_refuses_other_threads(GameTestHelper h) throws Exception {
        ServerLevel level = h.getLevel();
        MinecraftServer server = level.getServer();
        int version = Class.forName("com.mrgregles.bsp_dungeons_bosses_loot.api.BspDungeons").getField("VERSION").getInt(null);
        check(version == 3, "the api's version is " + version);
        DungeonPlacements api = BspDungeons.placements();
        check(api == BspDungeons.placements(), "the api is not one instance");
        List<DungeonPlacements.Dungeon> dungeons = api.dungeons(level);
        DungeonPlacements.Dungeon carvers = null;
        for (DungeonPlacements.Dungeon d : dungeons) if (d.id().equals("carvers_deep")) carvers = d;
        check(carvers != null && carvers.forms().size() == 9, "the dungeons listed are " + dungeons);
        int[] sizes = new int[3];
        for (DungeonPlacements.Form form : carvers.forms()) {
            int k = "sml".indexOf(form.size());
            check(k >= 0 && form.structure().endsWith("carvers_deep_" + form.name()), "the form is listed as " + form);
            sizes[k]++;
        }
        check(sizes[0] == 3 && sizes[1] == 3 && sizes[2] == 3, "the sizes are " + java.util.Arrays.toString(sizes));
        AtomicReference<String> wrong = new AtomicReference<>();
        Thread other = new Thread(() -> {
            try {
                if (!api.dungeons(level).isEmpty()) wrong.set("dungeons listed");
                if (!api.jobs(server).isEmpty() || !api.placed(server).isEmpty()) wrong.set("jobs or copies listed");
                DungeonPlacements.SiteReport r = api.report(level, "carvers_deep", "1s", 0, 0);
                if (!r.refused() || !r.lines().get(0).code().equals("THREAD")) wrong.set("a report made: " + r);
                if (api.start(level, "x", "t").ok() || api.remove(level, 1, "t").ok() || api.cancel(server, 1, "t").ok()) wrong.set("an action done");
            } catch (RuntimeException e) {
                wrong.set("threw " + e);
            }
        });
        other.start();
        other.join(10_000);
        check(wrong.get() == null, "from another thread the api " + wrong.get());
        h.succeed();
    }
}
