package com.mrgregles.bsp_dungeons_bosses_loot.gametest;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.block.MarkedTileBlock.Stone;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyIndex;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopySeal;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopySeals;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.DungeonCopy;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Dev-run-only commands, registered only when {@link TestBlocks#ENABLED} (the property every dev run sets, never a
 * shipped game). Until the bosses exist, {@code /dbl_dev seal slay|return|solve} stands in for a copy's boss dying, its
 * return and its puzzle solved, for the copy the caller stands in ({@code slay <minutes>} also gives the return time the
 * Boss Altar counts toward); {@code /dbl_dev seal} says the seal's state, the copy's puzzle and, for a copy a dungeon
 * structure made, its turn (D504) and the palette it is written in (D449). {@code /dbl_dev puzzle <id> [stone]} builds a
 * puzzle test room in front of the caller, registered as a copy with that puzzle, and {@code /dbl_dev puzzle clear} takes
 * it away ({@link PuzzleTestRooms}, DBL-2d9); {@code /dbl_dev puzzle} lists the rooms. Operators only (level 2). The
 * texts are plain English: no player ever sees them.
 */
@Mod.EventBusSubscriber(modid = BspDungeonsBossesLoot.MODID)
public final class DevCommands {
    private DevCommands() {
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        register(event.getDispatcher(), TestBlocks.ENABLED);
    }

    /** Registers {@code /dbl_dev} on {@code dispatcher} when {@code enabled} (a dev run); outside a dev run nothing at all. */
    static void register(CommandDispatcher<CommandSourceStack> dispatcher, boolean enabled) {
        if (!enabled) return;
        LiteralArgumentBuilder<CommandSourceStack> seal = Commands.literal("seal").executes(c -> run(c, "show", -1));
        for (String what : new String[]{"slay", "return", "solve"}) seal.then(Commands.literal(what).executes(c -> run(c, what, -1)));
        seal.then(Commands.literal("slay").then(Commands.argument("minutes", IntegerArgumentType.integer(0, 24 * 60))
                .executes(c -> run(c, "slay", IntegerArgumentType.getInteger(c, "minutes")))));
        LiteralArgumentBuilder<CommandSourceStack> puzzle = Commands.literal("puzzle").executes(DevCommands::listRooms);
        puzzle.then(Commands.literal("clear").executes(DevCommands::clearRoom));
        for (String id : PuzzleTestRooms.ids()) {
            LiteralArgumentBuilder<CommandSourceStack> room = Commands.literal(id).executes(c -> buildRoom(c, id, null));
            for (Stone stone : Stone.values()) room.then(Commands.literal(PuzzleTestRooms.name(stone)).executes(c -> buildRoom(c, id, stone)));
            puzzle.then(room);
        }
        dispatcher.register(Commands.literal("dbl_dev").requires(s -> s.hasPermission(2)).then(seal).then(puzzle));
    }

    private static int listRooms(CommandContext<CommandSourceStack> c) {
        StringBuilder stones = new StringBuilder();
        for (Stone stone : Stone.values()) stones.append(stones.isEmpty() ? "" : ", ").append(PuzzleTestRooms.name(stone));
        String text = "Puzzle test rooms: " + String.join(", ", PuzzleTestRooms.ids()) + ". /dbl_dev puzzle <id> [" + stones
                + "] builds one in front of you; /dbl_dev puzzle clear takes away the one you stand in or are nearest to.";
        c.getSource().sendSuccess(() -> Component.literal(text), false);
        return 1;
    }

    private static int buildRoom(CommandContext<CommandSourceStack> c, String id, @Nullable Stone stone) {
        CommandSourceStack source = c.getSource();
        Direction facing = Direction.fromYRot(source.getRotation().y);
        return report(source, PuzzleTestRooms.build(source.getLevel(), BlockPos.containing(source.getPosition()), facing, id, stone));
    }

    private static int clearRoom(CommandContext<CommandSourceStack> c) {
        CommandSourceStack source = c.getSource();
        return report(source, PuzzleTestRooms.clear(source.getLevel(), BlockPos.containing(source.getPosition())));
    }

    private static int report(CommandSourceStack source, PuzzleTestRooms.Result result) {
        if (!result.ok()) {
            source.sendFailure(Component.literal(result.message()));
            return 0;
        }
        source.sendSuccess(() -> Component.literal(result.message()), true);
        return 1;
    }

    /**
     * D504: ", turned a quarter clockwise" (", not turned", ", turned half round", ", turned a quarter anticlockwise") for a
     * copy a dungeon structure made, read from its start while its middle chunk is loaded, else ", turn unknown"; nothing
     * for a copy with no key (a dev room).
     */
    static String turn(ServerLevel level, CopyIndex index, DungeonCopy copy) {
        Integer t = com.mrgregles.bsp_dungeons_bosses_loot.structure.DungeonStructure.turnOf(level, index.keyOf(copy.id()));
        if (t == null) return "";
        return switch (t) {
            case 0 -> ", not turned";
            case 1 -> ", turned a quarter clockwise";
            case 2 -> ", turned half round";
            case 3 -> ", turned a quarter anticlockwise";
            default -> ", turn unknown";
        };
    }

    /** D449: ", palette B" for a copy a dungeon structure made, from its key; nothing for a copy with no key (a dev room). */
    static String palette(ServerLevel level, CopyIndex index, DungeonCopy copy) {
        String letter = com.mrgregles.bsp_dungeons_bosses_loot.structure.DungeonStructure.paletteOf(level, index.keyOf(copy.id()));
        return letter == null ? "" : ", palette " + letter;
    }

    private static int run(CommandContext<CommandSourceStack> c, String what, int minutes) {
        CommandSourceStack source = c.getSource();
        ServerLevel level = source.getLevel();
        Vec3 at = source.getPosition();
        CopyIndex index = CopyIndex.get(level);
        List<DungeonCopy> copies = index.copiesAt(BlockPos.containing(at));
        if (copies.isEmpty()) {
            source.sendFailure(Component.literal("Not inside a registered dungeon copy."));
            return 0;
        }
        DungeonCopy copy = copies.get(0);
        switch (what) {
            case "slay" -> {
                if (minutes < 0) CopySeals.bossSlain(level, copy.id());
                else CopySeals.bossSlain(level, copy.id(), minutes * 1200L);
            }
            case "return" -> CopySeals.bossReturned(level, copy.id());
            case "solve" -> CopySeals.puzzleSolved(level, copy.id());
            default -> {
            }
        }
        CopySeal s = index.seal(copy.id());
        String text = "Copy " + copy.id() + (copy.arena() ? " (arena)" : "") + ": " + (index.isSealed(copy.id()) ? "sealed" : "open")
                + (s == null ? "" : ", boss " + (s.bossAlive() ? "alive" : "slain") + ", puzzle " + (copy.parts().puzzle().isEmpty() ? "" : copy.parts().puzzle() + " ") + (s.puzzleSolved() ? "solved" : "unsolved") + ", seed " + s.seed()
                + (s.returnAt() == CopySeal.NO_TIME ? "" : ", back in " + Math.max(0L, s.returnAt() - level.getGameTime()) / 20L + " s"))
                + (index.guardSpots(copy.id()).isEmpty() ? "" : ", guard spots " + index.guardSpots(copy.id()).size() + " (" + index.waitingGuardSpots(copy.id()).size()
                + " waiting), guards living " + index.livingGuardCount(copy.id()))
                + turn(level, index, copy) + palette(level, index, copy);
        source.sendSuccess(() -> Component.literal(text), false);
        return 1;
    }
}
