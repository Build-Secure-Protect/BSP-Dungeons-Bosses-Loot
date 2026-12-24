package com.mrgregles.bsp_dungeons_bosses_loot.gametest;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.trap.TrapBlock;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import javax.annotation.Nullable;

/**
 * Blocks that exist only in the dev runs, for the GameTests: never in a shipped jar. build.gradle sets the
 * {@value #PROPERTY} property on every dev run and adds {@code src/gametest/resources} (their blockstate, models and loot
 * table, from tools/gen_trap_assets.py) to the mod's resources there. The jar holds neither.
 *
 * <p>{@link #TEST_TRAP} is a bare trap block with no behaviour of its own: the shared trap base and nothing more, drawn
 * with a vanilla texture, so the base's rules are tested before any of the seven traps exists.
 */
public final class TestBlocks {
    public static final String PROPERTY = "bsp_dungeons_bosses_loot.test_blocks";
    public static final boolean ENABLED = Boolean.getBoolean(PROPERTY);

    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, BspDungeonsBossesLoot.MODID);
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, BspDungeonsBossesLoot.MODID);

    @Nullable
    public static final RegistryObject<TrapBlock> TEST_TRAP = ENABLED ? BLOCKS.register("test_trap", () -> new TrapBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(3.0F, 6.0F).sound(SoundType.STONE).requiresCorrectToolForDrops())) : null;
    @Nullable
    public static final RegistryObject<Item> TEST_TRAP_ITEM = ENABLED ? ITEMS.register("test_trap", () -> new BlockItem(TEST_TRAP.get(), new Item.Properties())) : null;

    private TestBlocks() {
    }

    public static void register(IEventBus modBus) {
        if (!ENABLED) return;
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        BspDungeonsBossesLoot.LOGGER.info("BSP-Dungeons-Bosses-Loot: dev run, the GameTests' test blocks are registered");
    }
}
