package com.mrgregles.bsp_dungeons_bosses_loot.place;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyIndex;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.DungeonCopy;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.FormPick;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.NaturalGeneration;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The staff commands for placing and removing dungeon copies (DBL-5a1), permission level 2 (D537):
 * <ul>
 *   <li>{@code /dbl place <dungeon> [<form>] [here | at <x> <z>]}: the site report ({@link Site}) for the dungeon's form
 *   (without one, the size is rolled first, a third each, then the design, D535), its middle where the caller stands or
 *   at the column given; when nothing refuses it, a clickable {@code [Place]} (D532);</li>
 *   <li>{@code /dbl place confirm}: queues that site's placement ({@link Placements}), within {@link #CONFIRM_TICKS};</li>
 *   <li>{@code /dbl remove [<copy>]}: for a copy {@code /dbl place} made (the one the caller stands in, or by number), what
 *   removal does and a clickable {@code [Remove]} (D536); any other copy, or one with a player inside (D539), is refused;</li>
 *   <li>{@code /dbl remove confirm}: queues the removal;</li>
 *   <li>{@code /dbl cancel <job>}: drops a job still waiting, before it has saved or written anything (D543, D546);</li>
 *   <li>{@code /dbl placed}: the copies placed by command, and the jobs waiting.</li>
 * </ul>
 * A report for land that is not loaded loads nothing itself: it holds the land with a ticket for a minute and asks for
 * the command again (D9).
 */
@Mod.EventBusSubscriber(modid = BspDungeonsBossesLoot.MODID)
public final class PlaceCommands {
    /** D532: how long a report waits for its confirm: 60 seconds. */
    public static final long CONFIRM_TICKS = 60L * 20L;
    private static final TicketType<ChunkPos> LOOK = TicketType.create(BspDungeonsBossesLoot.MODID + "_placement_look", Comparator.comparingLong(ChunkPos::toLong),
            (int) CONFIRM_TICKS);

    /** A report waiting for its confirm: a site to place or a placed copy to remove, where, and when it was given. */
    public record Pending(@Nullable Site site, @Nullable Placements.Placed removal, ResourceKey<Level> dimension, long at) {
        /** Whether the confirm comes in time ({@link #CONFIRM_TICKS}). */
        public boolean fresh(long now) {
            return now - at <= CONFIRM_TICKS;
        }
    }

    private static final Map<String, Pending> PENDING = new HashMap<>();

    private PlaceCommands() {
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        register(event.getDispatcher());
    }

    static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        LiteralArgumentBuilder<CommandSourceStack> place = Commands.literal("place");
        place.then(Commands.literal("confirm").executes(PlaceCommands::confirmPlace));
        RequiredArgumentBuilder<CommandSourceStack, String> dungeon = Commands.argument("dungeon", StringArgumentType.word())
                .suggests((c, b) -> SharedSuggestionProvider.suggest(NaturalGeneration.DUNGEONS.keySet(), b))
                .executes(c -> place(c, false, false));
        dungeon.then(Commands.literal("here").executes(c -> place(c, false, false)));
        dungeon.then(Commands.literal("at").then(Commands.argument("x", IntegerArgumentType.integer()).then(Commands.argument("z", IntegerArgumentType.integer())
                .executes(c -> place(c, false, true)))));
        RequiredArgumentBuilder<CommandSourceStack, String> form = Commands.argument("form", StringArgumentType.word())
                .suggests((c, b) -> SharedSuggestionProvider.suggest(formNames(c.getSource().getLevel(), StringArgumentType.getString(c, "dungeon")).keySet(), b))
                .executes(c -> place(c, true, false));
        form.then(Commands.literal("here").executes(c -> place(c, true, false)));
        form.then(Commands.literal("at").then(Commands.argument("x", IntegerArgumentType.integer()).then(Commands.argument("z", IntegerArgumentType.integer())
                .executes(c -> place(c, true, true)))));
        dungeon.then(form);
        place.then(dungeon);
        LiteralArgumentBuilder<CommandSourceStack> remove = Commands.literal("remove").executes(c -> remove(c, null));
        remove.then(Commands.literal("confirm").executes(PlaceCommands::confirmRemove));
        remove.then(Commands.argument("copy", IntegerArgumentType.integer(0)).executes(c -> remove(c, IntegerArgumentType.getInteger(c, "copy"))));
        LiteralArgumentBuilder<CommandSourceStack> cancel = Commands.literal("cancel").then(Commands.argument("job", IntegerArgumentType.integer(0))
                .executes(c -> {
                    var r = PlacementApi.INSTANCE.cancel(c.getSource().getServer(), IntegerArgumentType.getInteger(c, "job"), c.getSource().getTextName());
                    if (!r.ok()) return fail(c.getSource(), Component.literal(r.message()));
                    c.getSource().sendSuccess(() -> Component.literal(r.message()), true);
                    return 1;
                }));
        dispatcher.register(Commands.literal("dbl").requires(s -> s.hasPermission(2)).then(place).then(remove).then(cancel)
                .then(Commands.literal("placed").executes(PlaceCommands::list)));
    }

    /** The dungeon's forms by name ({@code 1s}, {@code 2m}, ...): the structure of each. */
    public static Map<String, ResourceLocation> formNames(ServerLevel level, String dungeon) {
        Map<String, ResourceLocation> out = new java.util.TreeMap<>();
        for (Map.Entry<ResourceLocation, ResourceLocation> e : FormPick.forms(level.registryAccess().registryOrThrow(Registries.STRUCTURE), dungeon).entrySet()) {
            String path = e.getValue().getPath();
            out.put(path.substring(path.lastIndexOf('/') + 1), e.getKey());
        }
        return out;
    }

    /** D535: with no form named, the size first (a third each among the sizes the dungeon has), then one of that size's designs. */
    public static ResourceLocation rollForm(Map<String, ResourceLocation> forms, RandomSource random) {
        Map<Character, List<String>> bySize = new java.util.TreeMap<>();
        for (String name : forms.keySet()) bySize.computeIfAbsent(name.charAt(name.length() - 1), k -> new ArrayList<>()).add(name);
        List<Character> sizes = new ArrayList<>();
        for (char s : FormPick.SIZES) if (bySize.containsKey(s)) sizes.add(s);
        for (char s : bySize.keySet()) if (!sizes.contains(s)) sizes.add(s);
        List<String> designs = bySize.get(sizes.get(random.nextInt(sizes.size())));
        return forms.get(designs.get(random.nextInt(designs.size())));
    }

    private static String who(CommandSourceStack source) {
        return source.getEntity() instanceof ServerPlayer p ? p.getUUID().toString() : "name:" + source.getTextName();
    }

    @Nullable
    private static UUID whoId(CommandSourceStack source) {
        return source.getEntity() instanceof ServerPlayer p ? p.getUUID() : null;
    }

    private static int fail(CommandSourceStack source, Component text) {
        source.sendFailure(text);
        return 0;
    }

    // ---- placing -----------------------------------------------------------------------------------------------------

    /** The form to place: the one named, or one rolled (D535); else why not (an unknown dungeon or form). */
    public record Choice(@Nullable ResourceLocation form, @Nullable Component error) {
    }

    public static Choice choose(ServerLevel level, String dungeon, @Nullable String name, RandomSource random) {
        Map<String, ResourceLocation> forms = formNames(level, dungeon);
        if (forms.isEmpty()) return new Choice(null, Site.msg("unknown_dungeon", dungeon, String.join(", ", NaturalGeneration.DUNGEONS.keySet())));
        if (name == null) return new Choice(rollForm(forms, random), null);
        ResourceLocation form = forms.get(name);
        return form == null ? new Choice(null, Site.msg("unknown_form", dungeon, name, String.join(", ", forms.keySet()))) : new Choice(form, null);
    }

    /** A site report whose land is not loaded holds the land round its middle loaded for a minute (D9: a ticket, nothing loaded here). */
    public static void look(ServerLevel level, Site site) {
        int half = Math.max(site.file.sizeX, site.file.sizeZ) / 2 + 2;
        ChunkPos middle = new ChunkPos(new BlockPos(site.x, 0, site.z));
        level.getChunkSource().addRegionTicket(LOOK, middle, (half >> 4) + 2, middle);
    }

    /** Why the copy placed as {@code p} cannot be removed now (a removal of it waits, or a player stands inside, D539), or null. */
    @Nullable
    public static Component removalRefusal(ServerLevel level, Placements q, Placements.Placed p) {
        if (q.removalQueued(p.number())) return Site.msg("removal_queued", p.copyId());
        String inside = Placements.playerInside(level.players(), p.ring());
        return inside == null ? null : Site.msg("remove_refused_player", p.copyId(), inside);
    }

    /** Why the copy {@code copyId} of {@code level} is not one placed this way: a copy of new land or Region Guard's, or none. */
    public static Component notPlaced(ServerLevel level, int copyId) {
        return CopyIndex.get(level).byId(copyId) != null ? Site.msg("not_placed", copyId) : Site.msg("no_copy", copyId);
    }

    private static int place(CommandContext<CommandSourceStack> c, boolean named, boolean at) {
        CommandSourceStack source = c.getSource();
        ServerLevel level = source.getLevel();
        String dungeon = StringArgumentType.getString(c, "dungeon");
        Choice choice = choose(level, dungeon, named ? StringArgumentType.getString(c, "form") : null, level.getRandom());
        if (choice.form() == null) return fail(source, choice.error());
        ResourceLocation form = choice.form();
        BlockPos here = BlockPos.containing(source.getPosition());
        int x = at ? IntegerArgumentType.getInteger(c, "x") : here.getX();
        int z = at ? IntegerArgumentType.getInteger(c, "z") : here.getZ();
        long seed = level.getRandom().nextLong();
        Site site = Site.survey(level, form, seed, x, z, level.players(), Placements.get(level.getServer()).busy());
        if (site.has(Site.Kind.NOT_LOADED)) {
            look(level, site);
            return fail(source, Site.msg("look", x, z));
        }
        for (Component line : report(site, dungeon)) source.sendSuccess(() -> line, false);
        if (site.refused()) return 0;
        PENDING.put(who(source), new Pending(site, null, level.dimension(), level.getGameTime()));
        MutableComponent button = Site.msg("button").withStyle(s -> s.withColor(ChatFormatting.GREEN)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/dbl place confirm"))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Site.msg("button_hover"))));
        source.sendSuccess(() -> Site.msg("confirm", button, CONFIRM_TICKS / 20), false);
        return 1;
    }

    /** The site report's lines: the copy and where it stands, then each refusal and warning (or that there is none). */
    public static List<Component> report(Site site, String dungeon) {
        List<Component> out = new ArrayList<>();
        String path = site.file.id.getPath();
        String formName = path.substring(path.lastIndexOf('/') + 1);
        BoundingBox b = site.box;
        if (b != null) {
            out.add(Site.msg("report", dungeon, formName, Site.msg("turn." + site.turn()), site.x, site.surface, site.z,
                    b.minX() + " " + b.minY() + " " + b.minZ(), b.maxX() + " " + b.maxY() + " " + b.maxZ(), b.getXSpan(), b.getYSpan(), b.getZSpan()));
        }
        for (Site.Note n : site.notes) {
            out.add(n.kind().refuses ? Site.msg("refuses", n.text()).withStyle(ChatFormatting.RED) : Site.msg("warns", n.text()).withStyle(ChatFormatting.YELLOW));
        }
        if (site.notes.isEmpty()) out.add(Site.msg("clear"));
        return out;
    }

    private static int confirmPlace(CommandContext<CommandSourceStack> c) {
        CommandSourceStack source = c.getSource();
        Pending p = PENDING.get(who(source));
        if (p == null || p.site() == null) return fail(source, Site.msg("nothing_to_confirm"));
        PENDING.remove(who(source));
        ServerLevel level = source.getServer().getLevel(p.dimension());
        if (level == null) return fail(source, Site.msg("no_level", p.dimension().location().toString()));
        if (!p.fresh(level.getGameTime())) return fail(source, Site.msg("expired", CONFIRM_TICKS / 20));
        Placements q = Placements.get(level.getServer());
        BoundingBox ring = p.site().ring;
        for (BoundingBox b : q.busy()) if (ring != null && b.intersects(ring)) return fail(source, Site.msg("busy"));
        int ahead = q.queue().size();
        Placements.Job job = q.enqueue(level, p.site(), source.getTextName(), whoId(source));
        source.sendSuccess(() -> Site.msg("queued", job.number, ahead), true);
        return 1;
    }

    // ---- removing ----------------------------------------------------------------------------------------------------

    private static int remove(CommandContext<CommandSourceStack> c, @Nullable Integer copyId) {
        CommandSourceStack source = c.getSource();
        ServerLevel level = source.getLevel();
        Placements q = Placements.get(level.getServer());
        CopyIndex index = CopyIndex.get(level);
        Placements.Placed p;
        if (copyId == null) {
            BlockPos here = BlockPos.containing(source.getPosition());
            p = q.placedAt(level, here);
            if (p == null) {
                List<DungeonCopy> in = index.copiesAt(here);
                return fail(source, in.isEmpty() ? Site.msg("stand_in") : Site.msg("not_placed", in.get(0).id()));
            }
        } else {
            p = q.placedCopy(level, copyId);
            if (p == null) return fail(source, notPlaced(level, copyId));
        }
        Component refusal = removalRefusal(level, q, p);
        if (refusal != null) return fail(source, refusal);
        PENDING.put(who(source), new Pending(null, p, level.dimension(), level.getGameTime()));
        source.sendSuccess(() -> Site.msg("remove_report", p.copyId(), p.form().getPath(), p.x(), p.surface(), p.z()), false);
        source.sendSuccess(() -> Site.msg("remove_warning").withStyle(ChatFormatting.YELLOW), false);
        MutableComponent button = Site.msg("remove_button").withStyle(s -> s.withColor(ChatFormatting.RED)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/dbl remove confirm"))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Site.msg("remove_hover"))));
        source.sendSuccess(() -> Site.msg("remove_confirm", button, CONFIRM_TICKS / 20), false);
        return 1;
    }

    private static int confirmRemove(CommandContext<CommandSourceStack> c) {
        CommandSourceStack source = c.getSource();
        Pending p = PENDING.get(who(source));
        if (p == null || p.removal() == null) return fail(source, Site.msg("nothing_to_confirm"));
        PENDING.remove(who(source));
        ServerLevel level = source.getServer().getLevel(p.dimension());
        if (level == null) return fail(source, Site.msg("no_level", p.dimension().location().toString()));
        if (!p.fresh(level.getGameTime())) return fail(source, Site.msg("expired", CONFIRM_TICKS / 20));
        Placements q = Placements.get(level.getServer());
        Placements.Placed still = null;
        for (Placements.Placed x : q.placed()) if (x.number() == p.removal().number()) still = x;
        if (still == null) return fail(source, Site.msg("no_copy", p.removal().copyId()));
        if (q.removalQueued(still.number())) return fail(source, Site.msg("removal_queued", still.copyId()));
        int ahead = q.queue().size();
        Placements.Job job = q.enqueueRemoval(still, source.getTextName(), whoId(source));
        source.sendSuccess(() -> Site.msg("removal_queued_ok", job.number, ahead), true);
        return 1;
    }

    private static int list(CommandContext<CommandSourceStack> c) {
        CommandSourceStack source = c.getSource();
        Placements q = Placements.get(source.getServer());
        if (q.placed().isEmpty() && q.queue().isEmpty()) {
            source.sendSuccess(() -> Site.msg("list_empty"), false);
            return 1;
        }
        for (Placements.Placed p : q.placed()) {
            source.sendSuccess(() -> Site.msg("list_placed", p.number(), p.copyId(), p.form().getPath(), p.x(), p.surface(), p.z(), p.by()), false);
        }
        for (Placements.Job j : q.queue()) {
            int parts = Placements.parts(j.ring).size();
            source.sendSuccess(() -> Site.msg("list_job", j.number, Site.msg(j.removal ? "job_remove" : "job_place"), j.form.getPath(), j.phase().name().toLowerCase(java.util.Locale.ROOT),
                    j.next() + 1, parts), false);
        }
        return 1;
    }
}
