package com.mrgregles.bsp_dungeons_bosses_loot.copy;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.block.BossAltarBlockEntity;
import com.mrgregles.bsp_dungeons_bosses_loot.block.MarkedTileBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.piston.PistonStructureResolver;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.living.LivingDestroyBlockEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.level.ExplosionEvent;
import net.minecraftforge.event.level.PistonEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * The protected spots (D211, New Blocks brief rule 5) and the Legendary chest's seal (D34, D208, D217).
 *
 * <p><b>Protected spots:</b> every block of a copy's vault doors and Boss Altar, its Legendary chest and other chests, and
 * every puzzle spot ({@link CopyParts#protectedSpots}) cannot be broken by a player who is not in creative (a block
 * breaker's fake player included), blown up, pushed or pulled by a piston (nor have a block pushed into it), or broken by
 * a creature (withers, the dragon, ravagers). Creative players break them as ever. It holds while the copy is registered.
 *
 * <p><b>No item changes one (D228):</b> a protected spot that holds a block is not changed by any item a player who is
 * not in creative uses (a fake player included). A tool's change (an axe stripping a log, a shovel making a path, a hoe
 * tilling) is refused before it happens, through Forge's tool modification event, so the tool is not worn and nothing
 * drops. Anything else an item changes on the server goes through Forge's placement event (every block an item use sets
 * is captured), which is cancelled block by block: Forge then puts every captured block back and the item as it was. A
 * placement with no placer at such a spot is refused too. Using a block (a lever, a bell, a chest) is not an item's
 * change and goes on as ever.
 *
 * <p><b>Nothing set on a registered tile or into an empty spot (DBL-2d3):</b> the placement guard also refuses, to a
 * player who is not in creative, any block set into an empty protected spot (air, a puzzle spot whose piece is gone) and
 * any block set into the space in front of a registered Marked Tile's glyph (the air over a floor tile, before a wall
 * tile, under a ceiling tile), so no slab, carpet or torch covers a tile and nothing fills a puzzle's empty spot. A
 * piston never pushes a block, nor its head, into such a space either. The tile's block is read only beside a protected
 * spot, only where loaded.
 *
 * <p><b>The Legendary chest's seal:</b> while its copy's seal holds ({@link CopyIndex#isSealed}), a right-click on the
 * chest is cancelled before the chest's own {@code use} runs, so Lootr never opens it or makes anyone's loot; the player
 * is told on the action bar. Unsealed, the click goes on to Lootr untouched, which gives each player their own loot once.
 * Arena copies are never sealed (D217), and a creative player opens a sealed chest as an unsealed one (D223). A refused
 * chest standing on a Boss Altar's step (D208) makes the altar's seal flash. A container carrying the Legendary table
 * that no copy knows (a copy whose chunks are written but which is not registered yet) refuses every hand, a creative
 * player's too (D358).
 *
 * <p>Every check reads the copy index in memory: no block of a protected spot and no chunk is read.
 */
@Mod.EventBusSubscriber(modid = BspDungeonsBossesLoot.MODID)
public final class ProtectedSpots {
    private ProtectedSpots() {
    }

    /** Whether {@code pos} in {@code level} is a protected spot. A client level has none. */
    public static boolean isProtected(net.minecraft.world.level.LevelAccessor level, BlockPos pos) {
        return level instanceof ServerLevel server && CopyIndex.get(server).isProtected(pos);
    }

    /** Whether {@code player} is a creative player, never a block breaker's fake player: they may break a protected spot and open a sealed chest (D223). */
    public static boolean mayBreak(Player player) {
        return player != null && player.isCreative() && !(player instanceof FakePlayer);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onBreak(BlockEvent.BreakEvent event) {
        if (!isProtected(event.getLevel(), event.getPos()) || mayBreak(event.getPlayer())) return;
        event.setCanceled(true);
        if (event.getPlayer() instanceof ServerPlayer player && !(player instanceof FakePlayer)) {
            player.displayClientMessage(Component.translatable("message.bsp_dungeons_bosses_loot.protected.held"), true);
        }
    }

    /**
     * Whether a change at {@code pos}, which held {@code replaced}, is refused to {@code placer}: a protected spot that
     * held a block, and a placer who is not a creative player (none counts as refused).
     */
    public static boolean changeRefused(ServerLevel level, BlockPos pos, BlockState replaced, Entity placer) {
        if (replaced.isAir() || !CopyIndex.get(level).isProtected(pos)) return false;
        return !(placer instanceof Player player && mayBreak(player));
    }

    /**
     * Whether a block set at {@code pos} is refused to {@code placer} (the placement guard):
     * a protected spot, whether it held a block (D228) or is empty, or the space in front of a registered Marked Tile, to
     * a placer who is not a creative player (none counts as refused).
     */
    public static boolean placeRefused(ServerLevel level, BlockPos pos, Entity placer) {
        if (placer instanceof Player player && mayBreak(player)) return false;
        CopyIndex index = CopyIndex.get(level);
        return index.isProtected(pos) || beforeRegisteredTile(level, index, pos);
    }

    /**
     * Whether {@code pos} is the space in front of a Marked Tile standing at a protected spot: a tile beside it whose glyph
     * faces it. Only the protected blocks beside it are read, and only where loaded.
     */
    public static boolean beforeRegisteredTile(ServerLevel level, CopyIndex index, BlockPos pos) {
        for (Direction d : Direction.values()) {
            BlockPos tile = pos.relative(d);
            if (!index.isProtected(tile) || !level.isLoaded(tile)) continue;
            BlockState state = level.getBlockState(tile);
            if (state.getBlock() instanceof MarkedTileBlock && state.getValue(MarkedTileBlock.FACING) == d.getOpposite()) return true;
        }
        return false;
    }

    private static void tellHeld(Entity who) {
        if (who instanceof ServerPlayer player && !(player instanceof FakePlayer)) {
            player.displayClientMessage(Component.translatable("message.bsp_dungeons_bosses_loot.protected.held"), true);
        }
    }

    /** An axe, shovel or hoe (or any tool action) at a protected spot: refused before it changes anything (D228). */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onToolModification(BlockEvent.BlockToolModificationEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        if (!changeRefused(level, event.getPos(), event.getState(), event.getPlayer())) return;
        event.setCanceled(true);
        if (!event.isSimulated()) tellHeld(event.getPlayer());
    }

    /** Whatever else an item set on the server: Forge's placement event, block by block (D228, DBL-2d3). */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        if (CopyIndex.get(level).protectedCount() == 0) return;
        boolean refused = false;
        if (event instanceof BlockEvent.EntityMultiPlaceEvent multi) {
            for (BlockSnapshot snap : multi.getReplacedBlockSnapshots()) {
                if (placeRefused(level, snap.getPos(), event.getEntity())) {
                    refused = true;
                    break;
                }
            }
        } else {
            BlockSnapshot snap = event.getBlockSnapshot();
            refused = placeRefused(level, snap.getPos(), event.getEntity());
        }
        if (!refused) return;
        event.setCanceled(true);
        tellHeld(event.getEntity());
    }

    @SubscribeEvent
    public static void onExplosion(ExplosionEvent.Detonate event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        CopyIndex index = CopyIndex.get(level);
        if (index.protectedCount() == 0) return;
        event.getAffectedBlocks().removeIf(index::isProtected);
    }

    /** A piston never pushes, pulls or breaks a protected spot, and never pushes a block (or its head) into one or in front of a registered tile. */
    @SubscribeEvent
    public static void onPiston(PistonEvent.Pre event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        CopyIndex index = CopyIndex.get(level);
        if (index.protectedCount() == 0) return;
        PistonStructureResolver moves = event.getStructureHelper();
        if (moves == null || !moves.resolve()) return;
        Direction push = moves.getPushDirection();
        for (BlockPos p : moves.getToPush()) {
            if (index.isProtected(p) || index.isProtected(p.relative(push)) || beforeRegisteredTile(level, index, p.relative(push))) {
                event.setCanceled(true);
                return;
            }
        }
        for (BlockPos p : moves.getToDestroy()) {
            if (index.isProtected(p)) {
                event.setCanceled(true);
                return;
            }
        }
        // an extending piston's head enters the block in front of it
        BlockPos head = event.getFaceOffsetPos();
        if (event.getPistonMoveType().isExtend && (index.isProtected(head) || beforeRegisteredTile(level, index, head))) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onCreatureBreaks(LivingDestroyBlockEvent event) {
        if (isProtected(event.getEntity().level(), event.getPos())) event.setCanceled(true);
    }

    /** The Legendary tier's table (D14, D358). */
    public static final String LEGENDARY_TABLE = BspDungeonsBossesLoot.MODID + ":altar/legendary";

    /**
     * Whether the block at {@code pos} is a container (a Lootr chest, or a vanilla one where Lootr is absent) still
     * carrying the Legendary table. Read from the loaded block entity at the clicked block only.
     */
    public static boolean unknownLegendary(ServerLevel level, BlockPos pos) {
        if (!(level.getBlockEntity(pos) instanceof net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity container)) return false;
        return LEGENDARY_TABLE.equals(container.saveWithoutMetadata().getString("LootTable"));
    }

    /** First of all, so no other mod's handler and no block's {@code use} sees the click on a sealed chest. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRightClick(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        CopyIndex index = CopyIndex.get(level);
        DungeonCopy copy = index.legendaryChestAt(event.getPos());
        if (copy == null && unknownLegendary(level, event.getPos())) {
            // a Legendary chest no copy knows (its copy not yet registered, D358): refused to every hand
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.FAIL);
            event.getEntity().displayClientMessage(Component.translatable("message.bsp_dungeons_bosses_loot.seal.holds"), true);
            return;
        }
        if (copy == null || !index.isSealed(copy.id()) || mayBreak(event.getEntity())) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.FAIL);
        event.getEntity().displayClientMessage(Component.translatable("message.bsp_dungeons_bosses_loot.seal.holds"), true);
        // the Boss Altar whose step the chest stands on flashes its seal (D208)
        BossAltarBlockEntity.chestRefused(level, event.getPos());
    }
}
