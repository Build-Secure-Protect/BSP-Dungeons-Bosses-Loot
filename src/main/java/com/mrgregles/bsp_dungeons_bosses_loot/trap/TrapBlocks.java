package com.mrgregles.bsp_dungeons_bosses_loot.trap;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * The trap blocks, their items and block entities. The seven traps (D65) are added here by their own build tasks; their models,
 * blockstates, loot tables and tags come from tools/gen_trap_assets.py and their names from tools/gen_lang.py.
 */
public final class TrapBlocks {
    public static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, BspDungeonsBossesLoot.MODID);
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, BspDungeonsBossesLoot.MODID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, BspDungeonsBossesLoot.MODID);
    public static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, BspDungeonsBossesLoot.MODID);

    /** Crumbling Tiles (D109): a crust over a short drop. No occlusion: the hollow under the crust is seen from below. */
    public static final RegistryObject<CrumblingTilesBlock> CRUMBLING_TILES = BLOCKS.register("crumbling_tiles", () -> new CrumblingTilesBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.DEEPSLATE).strength(1.5F, 6.0F).sound(SoundType.DEEPSLATE_TILES)
                    .requiresCorrectToolForDrops().noOcclusion().forceSolidOn()));
    /** What a broken tile drops as a falling block: never an item, never a placed block. */
    public static final RegistryObject<TileRubbleBlock> CRUMBLING_TILES_RUBBLE = BLOCKS.register("crumbling_tiles_rubble", () -> new TileRubbleBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.DEEPSLATE).strength(0.3F).sound(SoundType.DEEPSLATE_TILES).noLootTable().noOcclusion()));
    /** Flame Vents (D113): a stone block with a well, coals and an iron grate; a little light from the coals. */
    public static final RegistryObject<FlameVentBlock> FLAME_VENTS = BLOCKS.register("flame_vents", () -> new FlameVentBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(3.0F, 6.0F).sound(SoundType.STONE)
                    .requiresCorrectToolForDrops().noOcclusion().lightLevel(state -> 3)));
    /** The Watcher Statue (D108): a stone owl on its perch, two blocks high; the red pupil gives a little light. */
    public static final RegistryObject<WatcherStatueBlock> WATCHER_STATUE = BLOCKS.register("watcher_statue", () -> new WatcherStatueBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.SAND).strength(3.0F, 6.0F).sound(SoundType.STONE)
                    .requiresCorrectToolForDrops().noOcclusion().lightLevel(state -> WatcherStatueBlock.isLower(state) ? 0 : 2)));
    /** The Pendulum Blade (D110): a carved ceiling block with a bronze bearing; the arm and crescent are drawn by its renderer. */
    public static final RegistryObject<PendulumBladeBlock> PENDULUM_BLADE = BLOCKS.register("pendulum_blade", () -> new PendulumBladeBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(3.0F, 6.0F).sound(SoundType.STONE)
                    .requiresCorrectToolForDrops().noOcclusion()));
    /** The Recall Rune (D107): a dark flagstone with a bronze ring and eight glyphs round a sunken disc; the glyphs give a little light. */
    public static final RegistryObject<RecallRuneBlock> RECALL_RUNE = BLOCKS.register("recall_rune", () -> new RecallRuneBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.DEEPSLATE).strength(3.0F, 6.0F).sound(SoundType.DEEPSLATE_TILES)
                    .requiresCorrectToolForDrops().noOcclusion().lightLevel(state -> 3)));
    /** The Memory Stone (D107): a rough standing stone with a carved spiral and a teal crystal, which gives a little light. */
    public static final RegistryObject<MemoryStoneBlock> MEMORY_STONE = BLOCKS.register("memory_stone", () -> new MemoryStoneBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(3.0F, 6.0F).sound(SoundType.STONE)
                    .requiresCorrectToolForDrops().noOcclusion().lightLevel(state -> 2)));
    /** A Sealing Room's door (D112): polished dark stone that cannot be broken while shut. Hardness -1: SealingDoorBlock mines an open one as stone. */
    public static final RegistryObject<SealingDoorBlock> SEALING_DOOR = BLOCKS.register("sealing_door", () -> new SealingDoorBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).strength(-1.0F, SealingDoorBlock.SHUT_RESISTANCE).sound(SoundType.POLISHED_DEEPSLATE)
                    .requiresCorrectToolForDrops().noOcclusion()));
    /** A Sealing Room's plate (D112): a floor block with a mosaic tile. */
    public static final RegistryObject<SealingPlateBlock> SEALING_PLATE = BLOCKS.register("sealing_plate", () -> new SealingPlateBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(3.0F, 6.0F).sound(SoundType.STONE).requiresCorrectToolForDrops()));
    /** A Sealing Room's sand spout (D112): a ceiling block whose tiles open to pour. */
    public static final RegistryObject<SandSpoutBlock> SAND_SPOUT = BLOCKS.register("sand_spout", () -> new SandSpoutBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(3.0F, 6.0F).sound(SoundType.STONE).requiresCorrectToolForDrops().noOcclusion()));
    /** A Sealing Room's hidden lever (D112): a dull shard in a wall socket, which lights when pulled. */
    public static final RegistryObject<SealingLeverBlock> SEALING_LEVER = BLOCKS.register("sealing_lever", () -> new SealingLeverBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(3.0F, 6.0F).sound(SoundType.STONE).requiresCorrectToolForDrops()
                    .lightLevel(state -> state.getValue(SealingLeverBlock.LIT) ? 7 : 0)));
    /** The Mirror Shade (D111): a silvered oval in a carved stone frame, two blocks high; the keystone's violet gem gives a little light. */
    public static final RegistryObject<MirrorShadeBlock> MIRROR_SHADE = BLOCKS.register("mirror_shade", () -> new MirrorShadeBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(3.0F, 6.0F).sound(SoundType.STONE)
                    .requiresCorrectToolForDrops().noOcclusion().lightLevel(state -> MirrorShadeBlock.isLower(state) ? 0 : 2)));
    /** What a Sealing Room fills with: never an item, never a block outside its room's rules. */
    public static final RegistryObject<TrapSandBlock> TRAP_SAND = BLOCKS.register("trap_sand", () -> new TrapSandBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.SAND).strength(0.5F).sound(SoundType.SAND).noLootTable()));

    public static final RegistryObject<Item> CRUMBLING_TILES_ITEM = ITEMS.register("crumbling_tiles", () -> new BlockItem(CRUMBLING_TILES.get(), new Item.Properties()));
    public static final RegistryObject<Item> FLAME_VENTS_ITEM = ITEMS.register("flame_vents", () -> new BlockItem(FLAME_VENTS.get(), new Item.Properties()));
    public static final RegistryObject<Item> WATCHER_STATUE_ITEM = ITEMS.register("watcher_statue", () -> new BlockItem(WATCHER_STATUE.get(), new Item.Properties()));
    public static final RegistryObject<Item> PENDULUM_BLADE_ITEM = ITEMS.register("pendulum_blade", () -> new BlockItem(PENDULUM_BLADE.get(), new Item.Properties()));
    public static final RegistryObject<Item> RECALL_RUNE_ITEM = ITEMS.register("recall_rune", () -> new BlockItem(RECALL_RUNE.get(), new Item.Properties()));
    public static final RegistryObject<Item> MEMORY_STONE_ITEM = ITEMS.register("memory_stone", () -> new BlockItem(MEMORY_STONE.get(), new Item.Properties()));
    public static final RegistryObject<Item> SEALING_DOOR_ITEM = ITEMS.register("sealing_door", () -> new BlockItem(SEALING_DOOR.get(), new Item.Properties()));
    public static final RegistryObject<Item> SEALING_PLATE_ITEM = ITEMS.register("sealing_plate", () -> new BlockItem(SEALING_PLATE.get(), new Item.Properties()));
    public static final RegistryObject<Item> SAND_SPOUT_ITEM = ITEMS.register("sand_spout", () -> new BlockItem(SAND_SPOUT.get(), new Item.Properties()));
    public static final RegistryObject<Item> MIRROR_SHADE_ITEM = ITEMS.register("mirror_shade", () -> new BlockItem(MIRROR_SHADE.get(), new Item.Properties()));
    public static final RegistryObject<Item> SEALING_LEVER_ITEM = ITEMS.register("sealing_lever", () -> new BlockItem(SEALING_LEVER.get(), new Item.Properties()));

    @SuppressWarnings("DataFlowIssue") // a block entity type built with no data fixer, as every mod's is
    public static final RegistryObject<BlockEntityType<FlameVentBlockEntity>> FLAME_VENTS_BLOCK_ENTITY = BLOCK_ENTITIES.register("flame_vents",
            () -> BlockEntityType.Builder.of(FlameVentBlockEntity::new, FLAME_VENTS.get()).build(null));
    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<WatcherStatueBlockEntity>> WATCHER_STATUE_BLOCK_ENTITY = BLOCK_ENTITIES.register("watcher_statue",
            () -> BlockEntityType.Builder.of(WatcherStatueBlockEntity::new, WATCHER_STATUE.get()).build(null));
    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<PendulumBladeBlockEntity>> PENDULUM_BLADE_BLOCK_ENTITY = BLOCK_ENTITIES.register("pendulum_blade",
            () -> BlockEntityType.Builder.of(PendulumBladeBlockEntity::new, PENDULUM_BLADE.get()).build(null));
    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<RecallRuneBlockEntity>> RECALL_RUNE_BLOCK_ENTITY = BLOCK_ENTITIES.register("recall_rune",
            () -> BlockEntityType.Builder.of(RecallRuneBlockEntity::new, RECALL_RUNE.get()).build(null));
    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<MemoryStoneBlockEntity>> MEMORY_STONE_BLOCK_ENTITY = BLOCK_ENTITIES.register("memory_stone",
            () -> BlockEntityType.Builder.of(MemoryStoneBlockEntity::new, MEMORY_STONE.get()).build(null));
    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<SealingDoorBlockEntity>> SEALING_DOOR_BLOCK_ENTITY = BLOCK_ENTITIES.register("sealing_door",
            () -> BlockEntityType.Builder.of(SealingDoorBlockEntity::new, SEALING_DOOR.get()).build(null));
    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<SandSpoutBlockEntity>> SAND_SPOUT_BLOCK_ENTITY = BLOCK_ENTITIES.register("sand_spout",
            () -> BlockEntityType.Builder.of(SandSpoutBlockEntity::new, SAND_SPOUT.get()).build(null));

    @SuppressWarnings("DataFlowIssue")
    public static final RegistryObject<BlockEntityType<MirrorShadeBlockEntity>> MIRROR_SHADE_BLOCK_ENTITY = BLOCK_ENTITIES.register("mirror_shade",
            () -> BlockEntityType.Builder.of(MirrorShadeBlockEntity::new, MIRROR_SHADE.get()).build(null));

    /**
     * A Mirror Shade's shade (D120): player-sized, never saved ({@code noSave}: no save, catch or copy writes one), never
     * summoned by a command, no spawn egg.
     */
    public static final RegistryObject<EntityType<Shade>> SHADE = ENTITIES.register("shade", () -> EntityType.Builder.<Shade>of(Shade::new, MobCategory.MISC)
            .sized(0.6F, 1.8F).clientTrackingRange(8).noSave().noSummon().build(BspDungeonsBossesLoot.MODID + ":shade"));

    /** Every trap block (tools/gen_trap_assets.py writes it). */
    public static final TagKey<Block> TAG = BlockTags.create(new ResourceLocation(BspDungeonsBossesLoot.MODID, "trap_blocks"));
    /** Create's own list of blocks its contraptions never pick up. */
    public static final TagKey<Block> CREATE_NON_MOVABLE = BlockTags.create(new ResourceLocation("create", "non_movable"));

    private TrapBlocks() {
    }

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
        ENTITIES.register(modBus);
        modBus.addListener(TrapBlocks::attributes);
    }

    private static void attributes(EntityAttributeCreationEvent event) {
        event.put(SHADE.get(), Shade.createAttributes().build());
    }
}
