package com.mrgregles.bsp_dungeons_bosses_loot.block;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.List;

/**
 * The dungeons' own blocks that are not traps (New Blocks brief, D40, D201): the Totem Shard, the Marked Tile, the
 * Sealed Vault Door, the Boss Altar, the Turning Plinth, the Puzzle Lever, the Puzzle Piece and the Libation Basin. Their models, blockstates, loot tables and tags
 * come from tools/gen_new_block_assets.py, their textures from tools/gen_new_block_textures.py and their names from
 * tools/gen_lang.py. None has a recipe and none is in a creative tab (as the traps); creative pick-block gives an item.
 */
public final class DungeonBlocks {
    public static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, BspDungeonsBossesLoot.MODID);
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, BspDungeonsBossesLoot.MODID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, BspDungeonsBossesLoot.MODID);

    /** The Totem Shard's light by shape (D219): cluster 7, spike 10, great shard 13 (both halves). */
    public static final int CLUSTER_LIGHT = 7, SPIKE_LIGHT = 10, GREAT_LIGHT = 13;

    /** The Totem Shard's three shapes (D214): a small cluster, a spike a block long, and the great shard two blocks long. */
    public static final RegistryObject<TotemShardBlock> TOTEM_SHARD_CLUSTER = BLOCKS.register("totem_shard_cluster",
            () -> new TotemShardBlock(7, 4, 3, shard(CLUSTER_LIGHT)));
    public static final RegistryObject<TotemShardBlock> TOTEM_SHARD_SPIKE = BLOCKS.register("totem_shard_spike",
            () -> new TotemShardBlock(15, 3, 2, shard(SPIKE_LIGHT)));
    public static final RegistryObject<GreatTotemShardBlock> GREAT_TOTEM_SHARD = BLOCKS.register("great_totem_shard",
            () -> new GreatTotemShardBlock(1, shard(GREAT_LIGHT)));

    public static final RegistryObject<Item> TOTEM_SHARD_CLUSTER_ITEM = ITEMS.register("totem_shard_cluster", () -> new BlockItem(TOTEM_SHARD_CLUSTER.get(), new Item.Properties()));
    public static final RegistryObject<Item> TOTEM_SHARD_SPIKE_ITEM = ITEMS.register("totem_shard_spike", () -> new BlockItem(TOTEM_SHARD_SPIKE.get(), new Item.Properties()));
    public static final RegistryObject<Item> GREAT_TOTEM_SHARD_ITEM = ITEMS.register("great_totem_shard", () -> new BlockItem(GREAT_TOTEM_SHARD.get(), new Item.Properties()));

    /**
     * The Marked Tile in its four stones (D212): temple stone, blackstone (the Kiln), basalt and bone (the Ossuary), end
     * stone (the Sanctum). Each is its own block and item, so creative pick-block gives the right stone.
     */
    public static final RegistryObject<MarkedTileBlock> MARKED_TILE = BLOCKS.register("marked_tile",
            () -> new MarkedTileBlock(MarkedTileBlock.Stone.TEMPLE, tile(MapColor.STONE, SoundType.STONE)));
    public static final RegistryObject<MarkedTileBlock> BLACKSTONE_MARKED_TILE = BLOCKS.register("blackstone_marked_tile",
            () -> new MarkedTileBlock(MarkedTileBlock.Stone.BLACKSTONE, tile(MapColor.COLOR_BLACK, SoundType.STONE)));
    public static final RegistryObject<MarkedTileBlock> BASALT_MARKED_TILE = BLOCKS.register("basalt_marked_tile",
            () -> new MarkedTileBlock(MarkedTileBlock.Stone.BASALT, tile(MapColor.COLOR_BLACK, SoundType.BASALT)));
    public static final RegistryObject<MarkedTileBlock> END_STONE_MARKED_TILE = BLOCKS.register("end_stone_marked_tile",
            () -> new MarkedTileBlock(MarkedTileBlock.Stone.END_STONE, tile(MapColor.SAND, SoundType.STONE)));

    public static final RegistryObject<Item> MARKED_TILE_ITEM = ITEMS.register("marked_tile", () -> new BlockItem(MARKED_TILE.get(), new Item.Properties()));
    public static final RegistryObject<Item> BLACKSTONE_MARKED_TILE_ITEM = ITEMS.register("blackstone_marked_tile", () -> new BlockItem(BLACKSTONE_MARKED_TILE.get(), new Item.Properties()));
    public static final RegistryObject<Item> BASALT_MARKED_TILE_ITEM = ITEMS.register("basalt_marked_tile", () -> new BlockItem(BASALT_MARKED_TILE.get(), new Item.Properties()));
    public static final RegistryObject<Item> END_STONE_MARKED_TILE_ITEM = ITEMS.register("end_stone_marked_tile", () -> new BlockItem(END_STONE_MARKED_TILE.get(), new Item.Properties()));

    /**
     * The Sealed Vault Door in the four stones (D212), each its own block and item: nine blocks fill a 3 by 3 doorway,
     * the middle one holding the block entity that runs the door.
     */
    public static final RegistryObject<VaultDoorBlock> SEALED_VAULT_DOOR = BLOCKS.register("sealed_vault_door",
            () -> new VaultDoorBlock(MarkedTileBlock.Stone.TEMPLE, door(MapColor.STONE, SoundType.STONE)));
    public static final RegistryObject<VaultDoorBlock> BLACKSTONE_SEALED_VAULT_DOOR = BLOCKS.register("blackstone_sealed_vault_door",
            () -> new VaultDoorBlock(MarkedTileBlock.Stone.BLACKSTONE, door(MapColor.COLOR_BLACK, SoundType.STONE)));
    public static final RegistryObject<VaultDoorBlock> BASALT_SEALED_VAULT_DOOR = BLOCKS.register("basalt_sealed_vault_door",
            () -> new VaultDoorBlock(MarkedTileBlock.Stone.BASALT, door(MapColor.COLOR_BLACK, SoundType.BASALT)));
    public static final RegistryObject<VaultDoorBlock> END_STONE_SEALED_VAULT_DOOR = BLOCKS.register("end_stone_sealed_vault_door",
            () -> new VaultDoorBlock(MarkedTileBlock.Stone.END_STONE, door(MapColor.SAND, SoundType.STONE)));

    public static final RegistryObject<Item> SEALED_VAULT_DOOR_ITEM = ITEMS.register("sealed_vault_door", () -> new BlockItem(SEALED_VAULT_DOOR.get(), new Item.Properties()));
    public static final RegistryObject<Item> BLACKSTONE_SEALED_VAULT_DOOR_ITEM = ITEMS.register("blackstone_sealed_vault_door", () -> new BlockItem(BLACKSTONE_SEALED_VAULT_DOOR.get(), new Item.Properties()));
    public static final RegistryObject<Item> BASALT_SEALED_VAULT_DOOR_ITEM = ITEMS.register("basalt_sealed_vault_door", () -> new BlockItem(BASALT_SEALED_VAULT_DOOR.get(), new Item.Properties()));
    public static final RegistryObject<Item> END_STONE_SEALED_VAULT_DOOR_ITEM = ITEMS.register("end_stone_sealed_vault_door", () -> new BlockItem(END_STONE_SEALED_VAULT_DOOR.get(), new Item.Properties()));

    public static final RegistryObject<BlockEntityType<VaultDoorBlockEntity>> VAULT_DOOR_BLOCK_ENTITY = BLOCK_ENTITIES.register("sealed_vault_door",
            () -> BlockEntityType.Builder.of(VaultDoorBlockEntity::new, SEALED_VAULT_DOOR.get(), BLACKSTONE_SEALED_VAULT_DOOR.get(),
                    BASALT_SEALED_VAULT_DOOR.get(), END_STONE_SEALED_VAULT_DOOR.get()).build(null));

    /**
     * The Boss Altar in the four stones (D212), each its own block and item: six blocks, three wide and two deep, the
     * front middle holding the block entity that shows the copy's seal; the Legendary chest stands on its step (D208).
     */
    public static final RegistryObject<BossAltarBlock> BOSS_ALTAR = BLOCKS.register("boss_altar",
            () -> new BossAltarBlock(MarkedTileBlock.Stone.TEMPLE, altar(MapColor.STONE, SoundType.STONE)));
    public static final RegistryObject<BossAltarBlock> BLACKSTONE_BOSS_ALTAR = BLOCKS.register("blackstone_boss_altar",
            () -> new BossAltarBlock(MarkedTileBlock.Stone.BLACKSTONE, altar(MapColor.COLOR_BLACK, SoundType.STONE)));
    public static final RegistryObject<BossAltarBlock> BASALT_BOSS_ALTAR = BLOCKS.register("basalt_boss_altar",
            () -> new BossAltarBlock(MarkedTileBlock.Stone.BASALT, altar(MapColor.COLOR_BLACK, SoundType.BASALT)));
    public static final RegistryObject<BossAltarBlock> END_STONE_BOSS_ALTAR = BLOCKS.register("end_stone_boss_altar",
            () -> new BossAltarBlock(MarkedTileBlock.Stone.END_STONE, altar(MapColor.SAND, SoundType.STONE)));

    public static final RegistryObject<Item> BOSS_ALTAR_ITEM = ITEMS.register("boss_altar", () -> new BlockItem(BOSS_ALTAR.get(), new Item.Properties()));
    public static final RegistryObject<Item> BLACKSTONE_BOSS_ALTAR_ITEM = ITEMS.register("blackstone_boss_altar", () -> new BlockItem(BLACKSTONE_BOSS_ALTAR.get(), new Item.Properties()));
    public static final RegistryObject<Item> BASALT_BOSS_ALTAR_ITEM = ITEMS.register("basalt_boss_altar", () -> new BlockItem(BASALT_BOSS_ALTAR.get(), new Item.Properties()));
    public static final RegistryObject<Item> END_STONE_BOSS_ALTAR_ITEM = ITEMS.register("end_stone_boss_altar", () -> new BlockItem(END_STONE_BOSS_ALTAR.get(), new Item.Properties()));

    public static final RegistryObject<BlockEntityType<BossAltarBlockEntity>> BOSS_ALTAR_BLOCK_ENTITY = BLOCK_ENTITIES.register("boss_altar",
            () -> BlockEntityType.Builder.of(BossAltarBlockEntity::new, BOSS_ALTAR.get(), BLACKSTONE_BOSS_ALTAR.get(),
                    BASALT_BOSS_ALTAR.get(), END_STONE_BOSS_ALTAR.get()).build(null));

    /**
     * The Turning Plinth in the four stones (D212, D285), each its own block and item: one block, its top (a mirror, a
     * keeper statue, a socket or the shard's socket) turning in eight steps on its block entity's renderer.
     */
    public static final RegistryObject<TurningPlinthBlock> TURNING_PLINTH = BLOCKS.register("turning_plinth",
            () -> new TurningPlinthBlock(MarkedTileBlock.Stone.TEMPLE, plinth(MapColor.STONE, SoundType.STONE)));
    public static final RegistryObject<TurningPlinthBlock> BLACKSTONE_TURNING_PLINTH = BLOCKS.register("blackstone_turning_plinth",
            () -> new TurningPlinthBlock(MarkedTileBlock.Stone.BLACKSTONE, plinth(MapColor.COLOR_BLACK, SoundType.STONE)));
    public static final RegistryObject<TurningPlinthBlock> BASALT_TURNING_PLINTH = BLOCKS.register("basalt_turning_plinth",
            () -> new TurningPlinthBlock(MarkedTileBlock.Stone.BASALT, plinth(MapColor.COLOR_BLACK, SoundType.BASALT)));
    public static final RegistryObject<TurningPlinthBlock> END_STONE_TURNING_PLINTH = BLOCKS.register("end_stone_turning_plinth",
            () -> new TurningPlinthBlock(MarkedTileBlock.Stone.END_STONE, plinth(MapColor.SAND, SoundType.STONE)));

    public static final RegistryObject<Item> TURNING_PLINTH_ITEM = ITEMS.register("turning_plinth", () -> new BlockItem(TURNING_PLINTH.get(), new Item.Properties()));
    public static final RegistryObject<Item> BLACKSTONE_TURNING_PLINTH_ITEM = ITEMS.register("blackstone_turning_plinth", () -> new BlockItem(BLACKSTONE_TURNING_PLINTH.get(), new Item.Properties()));
    public static final RegistryObject<Item> BASALT_TURNING_PLINTH_ITEM = ITEMS.register("basalt_turning_plinth", () -> new BlockItem(BASALT_TURNING_PLINTH.get(), new Item.Properties()));
    public static final RegistryObject<Item> END_STONE_TURNING_PLINTH_ITEM = ITEMS.register("end_stone_turning_plinth", () -> new BlockItem(END_STONE_TURNING_PLINTH.get(), new Item.Properties()));

    public static final RegistryObject<BlockEntityType<TurningPlinthBlockEntity>> TURNING_PLINTH_BLOCK_ENTITY = BLOCK_ENTITIES.register("turning_plinth",
            () -> BlockEntityType.Builder.of(TurningPlinthBlockEntity::new, TURNING_PLINTH.get(), BLACKSTONE_TURNING_PLINTH.get(),
                    BASALT_TURNING_PLINTH.get(), END_STONE_TURNING_PLINTH.get()).build(null));

    /**
     * The Puzzle Lever in the four stones (D212, D285), each its own block and item: one block on a floor, a wall or a
     * ceiling, its handle swung through each throw on its block entity's renderer.
     */
    public static final RegistryObject<PuzzleLeverBlock> PUZZLE_LEVER = BLOCKS.register("puzzle_lever",
            () -> new PuzzleLeverBlock(MarkedTileBlock.Stone.TEMPLE, lever(MapColor.STONE, SoundType.STONE)));
    public static final RegistryObject<PuzzleLeverBlock> BLACKSTONE_PUZZLE_LEVER = BLOCKS.register("blackstone_puzzle_lever",
            () -> new PuzzleLeverBlock(MarkedTileBlock.Stone.BLACKSTONE, lever(MapColor.COLOR_BLACK, SoundType.STONE)));
    public static final RegistryObject<PuzzleLeverBlock> BASALT_PUZZLE_LEVER = BLOCKS.register("basalt_puzzle_lever",
            () -> new PuzzleLeverBlock(MarkedTileBlock.Stone.BASALT, lever(MapColor.COLOR_BLACK, SoundType.BASALT)));
    public static final RegistryObject<PuzzleLeverBlock> END_STONE_PUZZLE_LEVER = BLOCKS.register("end_stone_puzzle_lever",
            () -> new PuzzleLeverBlock(MarkedTileBlock.Stone.END_STONE, lever(MapColor.SAND, SoundType.STONE)));

    public static final RegistryObject<Item> PUZZLE_LEVER_ITEM = ITEMS.register("puzzle_lever", () -> new BlockItem(PUZZLE_LEVER.get(), new Item.Properties()));
    public static final RegistryObject<Item> BLACKSTONE_PUZZLE_LEVER_ITEM = ITEMS.register("blackstone_puzzle_lever", () -> new BlockItem(BLACKSTONE_PUZZLE_LEVER.get(), new Item.Properties()));
    public static final RegistryObject<Item> BASALT_PUZZLE_LEVER_ITEM = ITEMS.register("basalt_puzzle_lever", () -> new BlockItem(BASALT_PUZZLE_LEVER.get(), new Item.Properties()));
    public static final RegistryObject<Item> END_STONE_PUZZLE_LEVER_ITEM = ITEMS.register("end_stone_puzzle_lever", () -> new BlockItem(END_STONE_PUZZLE_LEVER.get(), new Item.Properties()));

    public static final RegistryObject<BlockEntityType<PuzzleLeverBlockEntity>> PUZZLE_LEVER_BLOCK_ENTITY = BLOCK_ENTITIES.register("puzzle_lever",
            () -> BlockEntityType.Builder.of(PuzzleLeverBlockEntity::new, PUZZLE_LEVER.get(), BLACKSTONE_PUZZLE_LEVER.get(),
                    BASALT_PUZZLE_LEVER.get(), END_STONE_PUZZLE_LEVER.get()).build(null));

    /**
     * The Puzzle Piece in the four stones (D212, D285), each its own block and item: one small carved piece (a shard, a
     * weight, a cut stone, a cast piece or a mould plate) moved by hand from spot to spot of its puzzle, drawn whole by its
     * block entity's renderer.
     */
    public static final RegistryObject<PuzzlePieceBlock> PUZZLE_PIECE = BLOCKS.register("puzzle_piece",
            () -> new PuzzlePieceBlock(MarkedTileBlock.Stone.TEMPLE, piece(MapColor.STONE, SoundType.STONE)));
    public static final RegistryObject<PuzzlePieceBlock> BLACKSTONE_PUZZLE_PIECE = BLOCKS.register("blackstone_puzzle_piece",
            () -> new PuzzlePieceBlock(MarkedTileBlock.Stone.BLACKSTONE, piece(MapColor.COLOR_BLACK, SoundType.STONE)));
    public static final RegistryObject<PuzzlePieceBlock> BASALT_PUZZLE_PIECE = BLOCKS.register("basalt_puzzle_piece",
            () -> new PuzzlePieceBlock(MarkedTileBlock.Stone.BASALT, piece(MapColor.COLOR_BLACK, SoundType.BASALT)));
    public static final RegistryObject<PuzzlePieceBlock> END_STONE_PUZZLE_PIECE = BLOCKS.register("end_stone_puzzle_piece",
            () -> new PuzzlePieceBlock(MarkedTileBlock.Stone.END_STONE, piece(MapColor.SAND, SoundType.STONE)));

    public static final RegistryObject<Item> PUZZLE_PIECE_ITEM = ITEMS.register("puzzle_piece", () -> new BlockItem(PUZZLE_PIECE.get(), new Item.Properties()));
    public static final RegistryObject<Item> BLACKSTONE_PUZZLE_PIECE_ITEM = ITEMS.register("blackstone_puzzle_piece", () -> new BlockItem(BLACKSTONE_PUZZLE_PIECE.get(), new Item.Properties()));
    public static final RegistryObject<Item> BASALT_PUZZLE_PIECE_ITEM = ITEMS.register("basalt_puzzle_piece", () -> new BlockItem(BASALT_PUZZLE_PIECE.get(), new Item.Properties()));
    public static final RegistryObject<Item> END_STONE_PUZZLE_PIECE_ITEM = ITEMS.register("end_stone_puzzle_piece", () -> new BlockItem(END_STONE_PUZZLE_PIECE.get(), new Item.Properties()));

    public static final RegistryObject<BlockEntityType<PuzzlePieceBlockEntity>> PUZZLE_PIECE_BLOCK_ENTITY = BLOCK_ENTITIES.register("puzzle_piece",
            () -> BlockEntityType.Builder.of(PuzzlePieceBlockEntity::new, PUZZLE_PIECE.get(), BLACKSTONE_PUZZLE_PIECE.get(),
                    BASALT_PUZZLE_PIECE.get(), END_STONE_PUZZLE_PIECE.get()).build(null));

    /**
     * The Libation Basin in the four stones (D212, D285), each its own block and item: one carved font whose size and
     * water its puzzle sets, its water drawn rising and falling by its block entity's renderer.
     */
    public static final RegistryObject<LibationBasinBlock> LIBATION_BASIN = BLOCKS.register("libation_basin",
            () -> new LibationBasinBlock(MarkedTileBlock.Stone.TEMPLE, basin(MapColor.STONE, SoundType.STONE)));
    public static final RegistryObject<LibationBasinBlock> BLACKSTONE_LIBATION_BASIN = BLOCKS.register("blackstone_libation_basin",
            () -> new LibationBasinBlock(MarkedTileBlock.Stone.BLACKSTONE, basin(MapColor.COLOR_BLACK, SoundType.STONE)));
    public static final RegistryObject<LibationBasinBlock> BASALT_LIBATION_BASIN = BLOCKS.register("basalt_libation_basin",
            () -> new LibationBasinBlock(MarkedTileBlock.Stone.BASALT, basin(MapColor.COLOR_BLACK, SoundType.BASALT)));
    public static final RegistryObject<LibationBasinBlock> END_STONE_LIBATION_BASIN = BLOCKS.register("end_stone_libation_basin",
            () -> new LibationBasinBlock(MarkedTileBlock.Stone.END_STONE, basin(MapColor.SAND, SoundType.STONE)));

    public static final RegistryObject<Item> LIBATION_BASIN_ITEM = ITEMS.register("libation_basin", () -> new BlockItem(LIBATION_BASIN.get(), new Item.Properties()));
    public static final RegistryObject<Item> BLACKSTONE_LIBATION_BASIN_ITEM = ITEMS.register("blackstone_libation_basin", () -> new BlockItem(BLACKSTONE_LIBATION_BASIN.get(), new Item.Properties()));
    public static final RegistryObject<Item> BASALT_LIBATION_BASIN_ITEM = ITEMS.register("basalt_libation_basin", () -> new BlockItem(BASALT_LIBATION_BASIN.get(), new Item.Properties()));
    public static final RegistryObject<Item> END_STONE_LIBATION_BASIN_ITEM = ITEMS.register("end_stone_libation_basin", () -> new BlockItem(END_STONE_LIBATION_BASIN.get(), new Item.Properties()));

    public static final RegistryObject<BlockEntityType<LibationBasinBlockEntity>> LIBATION_BASIN_BLOCK_ENTITY = BLOCK_ENTITIES.register("libation_basin",
            () -> BlockEntityType.Builder.of(LibationBasinBlockEntity::new, LIBATION_BASIN.get(), BLACKSTONE_LIBATION_BASIN.get(),
                    BASALT_LIBATION_BASIN.get(), END_STONE_LIBATION_BASIN.get()).build(null));

    /** Create's own list of blocks its drills and saws never break (written by tools/gen_trap_assets.py, write_shared_tags). */
    public static final TagKey<Block> CREATE_NON_BREAKABLE = BlockTags.create(new ResourceLocation("create", "non_breakable"));

    private DungeonBlocks() {
    }

    /**
     * Never broken by a survival player (hardness -1) nor by any blast (the highest resistance, as bedrock), never moved
     * by a piston; its light by the cut's state (D219: 0 dim, 4 lit, half or wrong, 7 solved).
     */
    private static BlockBehaviour.Properties tile(MapColor colour, SoundType sound) {
        return BlockBehaviour.Properties.of().mapColor(colour).instrument(NoteBlockInstrument.BASEDRUM).sound(sound)
                .strength(-1.0F, 3600000.0F).lightLevel(state -> state.getValue(MarkedTileBlock.LIGHT).light).pushReaction(PushReaction.BLOCK);
    }

    /**
     * As the Marked Tile (never broken by a survival player, by any blast or by a piston), drawn through (no occlusion:
     * light passes a shut door, as vanilla's doors), and solid to fluids and falling blocks even while open (its blocks
     * stay in the open doorway with no shape, so no water flows into one). No mob spawns on it.
     */
    private static BlockBehaviour.Properties door(MapColor colour, SoundType sound) {
        return BlockBehaviour.Properties.of().mapColor(colour).instrument(NoteBlockInstrument.BASEDRUM).sound(sound)
                .strength(-1.0F, 3600000.0F).noOcclusion().forceSolidOn().pushReaction(PushReaction.BLOCK)
                .isValidSpawn((state, level, pos, type) -> false).isRedstoneConductor((state, level, pos) -> false)
                .isSuffocating((state, level, pos) -> false).isViewBlocking((state, level, pos) -> false);
    }

    /**
     * As the vault door (never broken by a survival player, by any blast or by a piston), drawn through (the altar is no
     * full block: its slab stands on trestles), the ember's light on the master while it burns. No mob spawns on it.
     */
    private static BlockBehaviour.Properties altar(MapColor colour, SoundType sound) {
        return BlockBehaviour.Properties.of().mapColor(colour).instrument(NoteBlockInstrument.BASEDRUM).sound(sound)
                .strength(-1.0F, 3600000.0F).noOcclusion().forceSolidOn().pushReaction(PushReaction.BLOCK)
                .lightLevel(state -> state.getValue(BossAltarBlock.LIT) ? BossAltarBlock.EMBER_LIGHT : 0)
                .isValidSpawn((state, level, pos, type) -> false).isRedstoneConductor((state, level, pos) -> false)
                .isSuffocating((state, level, pos) -> false).isViewBlocking((state, level, pos) -> false);
    }

    /**
     * As the altar (never broken by a survival player, by any blast or by a piston), drawn through (a drum on a foot, not
     * a full block), its light by the step glyph's state or the shard's (D282). No mob spawns on it.
     */
    private static BlockBehaviour.Properties plinth(MapColor colour, SoundType sound) {
        return BlockBehaviour.Properties.of().mapColor(colour).instrument(NoteBlockInstrument.BASEDRUM).sound(sound)
                .strength(-1.0F, 3600000.0F).noOcclusion().forceSolidOn().pushReaction(PushReaction.BLOCK)
                .lightLevel(TurningPlinthBlock::lightOf)
                .isValidSpawn((state, level, pos, type) -> false).isRedstoneConductor((state, level, pos) -> false)
                .isSuffocating((state, level, pos) -> false).isViewBlocking((state, level, pos) -> false);
    }

    /**
     * As the plinth (never broken by a survival player, by any blast or by a piston), drawn through (a plate and a handle),
     * solid to fluids and falling blocks so water never washes it away, its light by the pip's state (D282). No mob
     * spawns on it; it conducts no redstone and gives none (D276).
     */
    private static BlockBehaviour.Properties lever(MapColor colour, SoundType sound) {
        return BlockBehaviour.Properties.of().mapColor(colour).instrument(NoteBlockInstrument.BASEDRUM).sound(sound)
                .strength(-1.0F, 3600000.0F).noOcclusion().forceSolidOn().pushReaction(PushReaction.BLOCK)
                .lightLevel(PuzzleLeverBlock::lightOf)
                .isValidSpawn((state, level, pos, type) -> false).isRedstoneConductor((state, level, pos) -> false)
                .isSuffocating((state, level, pos) -> false).isViewBlocking((state, level, pos) -> false);
    }

    /**
     * As the lever (never broken by a survival player, by any blast or by a piston), drawn through (a small carved piece),
     * solid to fluids and falling blocks so water never flows into it, light 4 while lifted (D282). No mob spawns on it.
     */
    private static BlockBehaviour.Properties piece(MapColor colour, SoundType sound) {
        return BlockBehaviour.Properties.of().mapColor(colour).instrument(NoteBlockInstrument.BASEDRUM).sound(sound)
                .strength(-1.0F, 3600000.0F).noOcclusion().forceSolidOn().pushReaction(PushReaction.BLOCK)
                .lightLevel(PuzzlePieceBlock::lightOf)
                .isValidSpawn((state, level, pos, type) -> false).isRedstoneConductor((state, level, pos) -> false)
                .isSuffocating((state, level, pos) -> false).isViewBlocking((state, level, pos) -> false);
    }

    /**
     * As the piece (never broken by a survival player, by any blast or by a piston), drawn through (a font with a bowl),
     * solid to fluids and falling blocks so no water flows into it, its light by its gems' state while it holds water
     * (D282). No mob spawns on it.
     */
    private static BlockBehaviour.Properties basin(MapColor colour, SoundType sound) {
        return BlockBehaviour.Properties.of().mapColor(colour).instrument(NoteBlockInstrument.BASEDRUM).sound(sound)
                .strength(-1.0F, 3600000.0F).noOcclusion().forceSolidOn().pushReaction(PushReaction.BLOCK)
                .lightLevel(LibationBasinBlock::lightOf)
                .isValidSpawn((state, level, pos, type) -> false).isRedstoneConductor((state, level, pos) -> false)
                .isSuffocating((state, level, pos) -> false).isViewBlocking((state, level, pos) -> false);
    }

    /** The four Libation Basin blocks. */
    public static List<LibationBasinBlock> libationBasins() {
        return List.of(LIBATION_BASIN.get(), BLACKSTONE_LIBATION_BASIN.get(), BASALT_LIBATION_BASIN.get(), END_STONE_LIBATION_BASIN.get());
    }

    /** The four Puzzle Piece blocks. */
    public static List<PuzzlePieceBlock> puzzlePieces() {
        return List.of(PUZZLE_PIECE.get(), BLACKSTONE_PUZZLE_PIECE.get(), BASALT_PUZZLE_PIECE.get(), END_STONE_PUZZLE_PIECE.get());
    }

    /** The four Puzzle Lever blocks. */
    public static List<PuzzleLeverBlock> puzzleLevers() {
        return List.of(PUZZLE_LEVER.get(), BLACKSTONE_PUZZLE_LEVER.get(), BASALT_PUZZLE_LEVER.get(), END_STONE_PUZZLE_LEVER.get());
    }

    /** The four Turning Plinth blocks. */
    public static List<TurningPlinthBlock> turningPlinths() {
        return List.of(TURNING_PLINTH.get(), BLACKSTONE_TURNING_PLINTH.get(), BASALT_TURNING_PLINTH.get(), END_STONE_TURNING_PLINTH.get());
    }

    /** The four Boss Altar blocks. */
    public static List<BossAltarBlock> bossAltars() {
        return List.of(BOSS_ALTAR.get(), BLACKSTONE_BOSS_ALTAR.get(), BASALT_BOSS_ALTAR.get(), END_STONE_BOSS_ALTAR.get());
    }

    /** The four Sealed Vault Door blocks. */
    public static List<VaultDoorBlock> vaultDoors() {
        return List.of(SEALED_VAULT_DOOR.get(), BLACKSTONE_SEALED_VAULT_DOOR.get(), BASALT_SEALED_VAULT_DOOR.get(), END_STONE_SEALED_VAULT_DOOR.get());
    }

    /** The four Marked Tile blocks. */
    public static List<MarkedTileBlock> markedTiles() {
        return List.of(MARKED_TILE.get(), BLACKSTONE_MARKED_TILE.get(), BASALT_MARKED_TILE.get(), END_STONE_MARKED_TILE.get());
    }

    /** As an amethyst cluster (hardness and resistance 1.5, its sound, broken to nothing by pistons), but needing a pickaxe. */
    private static BlockBehaviour.Properties shard(int light) {
        return BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_PURPLE).forceSolidOn().noOcclusion().sound(SoundType.AMETHYST_CLUSTER)
                .strength(1.5F).requiresCorrectToolForDrops().lightLevel(state -> light).pushReaction(PushReaction.DESTROY);
    }

    /** The three Totem Shard blocks. */
    public static List<TotemShardBlock> totemShards() {
        return List.of(TOTEM_SHARD_CLUSTER.get(), TOTEM_SHARD_SPIKE.get(), GREAT_TOTEM_SHARD.get());
    }

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
    }
}
