package com.mrgregles.bsp_dungeons_bosses_loot.place;

import com.mrgregles.bsp_dungeons_bosses_loot.api.DungeonPlacements;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.NaturalGeneration;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/**
 * The placement api ({@link DungeonPlacements}, D542 to D546): the commands' own steps, as calls. Reports given are kept
 * in memory for {@link PlaceCommands#CONFIRM_TICKS} each and started once at most; a restart forgets them.
 */
public final class PlacementApi implements DungeonPlacements {
    public static final PlacementApi INSTANCE = new PlacementApi();

    private record Kept(Site site, ResourceKey<Level> dimension, long at) {
    }

    private final Map<String, Kept> reports = new HashMap<>();
    private long next = 1;

    private PlacementApi() {
    }

    private static boolean onThread(MinecraftServer server) {
        return server.isSameThread();
    }

    private static Result refused(Component why) {
        return new Result(false, why.getString(), -1);
    }

    static Box box(BoundingBox b) {
        return new Box(b.minX(), b.minY(), b.minZ(), b.maxX(), b.maxY(), b.maxZ());
    }

    static String formName(ResourceLocation file) {
        String path = file.getPath();
        return path.substring(path.lastIndexOf('/') + 1);
    }

    @Override
    public List<Dungeon> dungeons(ServerLevel level) {
        if (!onThread(level.getServer())) return List.of();
        List<Dungeon> out = new ArrayList<>();
        for (String d : new TreeSet<>(NaturalGeneration.DUNGEONS.keySet())) {
            List<Form> forms = new ArrayList<>();
            for (Map.Entry<String, ResourceLocation> e : PlaceCommands.formNames(level, d).entrySet()) {
                forms.add(new Form(e.getKey(), e.getValue().toString(), e.getKey().charAt(e.getKey().length() - 1)));
            }
            out.add(new Dungeon(d, List.copyOf(forms)));
        }
        return List.copyOf(out);
    }

    @Override
    public SiteReport report(ServerLevel level, String dungeon, @Nullable String form, int x, int z) {
        if (!onThread(level.getServer())) {
            return new SiteReport("", true, dungeon, form == null ? "" : form, 0, x, 0, z, null, List.of(new Line("THREAD", true, Site.msg("thread").getString())));
        }
        PlaceCommands.Choice choice = PlaceCommands.choose(level, dungeon, form, level.getRandom());
        if (choice.form() == null) {
            return new SiteReport("", true, dungeon, form == null ? "" : form, 0, x, 0, z, null, List.of(new Line("UNKNOWN", true, choice.error().getString())));
        }
        Site site = Site.survey(level, choice.form(), level.getRandom().nextLong(), x, z, level.players(), Placements.get(level.getServer()).busy());
        if (site.has(Site.Kind.NOT_LOADED)) PlaceCommands.look(level, site);
        List<Line> lines = new ArrayList<>();
        for (Site.Note n : site.notes) if (n.kind().refuses) lines.add(new Line(n.kind().name(), true, n.text().getString()));
        for (Site.Note n : site.notes) if (!n.kind().refuses) lines.add(new Line(n.kind().name(), false, n.text().getString()));
        String id = "";
        if (!site.refused()) {
            forgetOld(level.getServer());
            id = Long.toHexString(level.getRandom().nextLong() & 0xFFFFFFFFFFFFL) + "-" + next++;
            reports.put(id, new Kept(site, level.dimension(), level.getServer().overworld().getGameTime()));
        }
        return new SiteReport(id, site.refused(), dungeon, formName(site.file.id), site.turn(), x, site.surface, z, site.box == null ? null : box(site.box), List.copyOf(lines));
    }

    private void forgetOld(MinecraftServer server) {
        long now = server.overworld().getGameTime();
        for (Iterator<Kept> it = reports.values().iterator(); it.hasNext(); ) if (now - it.next().at() > PlaceCommands.CONFIRM_TICKS) it.remove();
    }

    @Override
    public Result start(ServerLevel level, String reportId, String actor) {
        MinecraftServer server = level.getServer();
        if (!onThread(server)) return refused(Site.msg("thread"));
        Kept k = reports.remove(reportId);
        if (k == null) return refused(Site.msg("no_report", reportId));
        if (server.overworld().getGameTime() - k.at() > PlaceCommands.CONFIRM_TICKS) return refused(Site.msg("expired", PlaceCommands.CONFIRM_TICKS / 20));
        ServerLevel at = server.getLevel(k.dimension());
        if (at == null) return refused(Site.msg("no_level", k.dimension().location().toString()));
        Placements q = Placements.get(server);
        BoundingBox ring = k.site().ring;
        for (BoundingBox b : q.busy()) if (ring != null && b.intersects(ring)) return refused(Site.msg("busy"));
        int ahead = q.queue().size();
        Placements.Job job = q.enqueue(at, k.site(), actor, null);
        return new Result(true, Site.msg("queued", job.number, ahead).getString(), job.number);
    }

    @Override
    public List<Job> jobs(MinecraftServer server) {
        if (!onThread(server)) return List.of();
        return jobsOf(Placements.get(server));
    }

    /** The jobs of {@code q} as the api shows them (the GameTests read a queue of their own). */
    public static List<Job> jobsOf(Placements q) {
        List<Job> out = new ArrayList<>();
        int position = 0;
        for (Placements.Job j : q.queue()) {
            int parts = switch (j.phase()) {
                case SAVE, WRITE, RESTORE -> Placements.parts(j.ring).size();
                default -> 0;
            };
            out.add(new Job(j.number, j.removal, j.dimension.location().toString(), j.form.getPath(), box(j.box), j.by, j.phase().name(), j.next(), parts,
                    q.pausedFor(j.number), position++));
        }
        return List.copyOf(out);
    }

    @Override
    public List<Placed> placed(MinecraftServer server) {
        if (!onThread(server)) return List.of();
        List<Placed> out = new ArrayList<>();
        for (Placements.Placed p : Placements.get(server).placed()) {
            out.add(new Placed(p.number(), p.dimension().location().toString(), p.copyId(), p.form().getPath(), p.turn(), p.x(), p.surface(), p.z(), box(p.box()), p.by(), p.at()));
        }
        return List.copyOf(out);
    }

    @Override
    public Result remove(ServerLevel level, int copyId, String actor) {
        MinecraftServer server = level.getServer();
        if (!onThread(server)) return refused(Site.msg("thread"));
        Placements q = Placements.get(server);
        Placements.Placed p = q.placedCopy(level, copyId);
        if (p == null) return refused(PlaceCommands.notPlaced(level, copyId));
        Component refusal = PlaceCommands.removalRefusal(level, q, p);
        if (refusal != null) return refused(refusal);
        int ahead = q.queue().size();
        Placements.Job job = q.enqueueRemoval(p, actor, null);
        return new Result(true, Site.msg("removal_queued_ok", job.number, ahead).getString(), job.number);
    }

    @Override
    public Result cancel(MinecraftServer server, int job, String actor) {
        if (!onThread(server)) return refused(Site.msg("thread"));
        return cancel(server, Placements.get(server), job, actor);
    }

    /** As {@link #cancel(MinecraftServer, int, String)}, on {@code q} (the GameTests' own queue). */
    public static Result cancel(MinecraftServer server, Placements q, int job, String actor) {
        Placements.Job j = q.job(job);
        if (j == null) return refused(Site.msg("no_job", job));
        // the queue itself refuses a job that has started (D543)
        if (!q.cancel(server, job, actor)) return refused(Site.msg("cancel_started", job));
        return new Result(true, Site.msg("cancelled", job).getString(), job);
    }
}
