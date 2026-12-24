package com.mrgregles.bsp_dungeons_bosses_loot.structure;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

/** Registers the dungeon structure type ({@code bsp_dungeons_bosses_loot:dungeon}) and its copy piece ({@code bsp_dungeons_bosses_loot:dungeon_copy}). */
public final class DungeonStructures {
    public static final DeferredRegister<StructureType<?>> TYPES = DeferredRegister.create(Registries.STRUCTURE_TYPE, BspDungeonsBossesLoot.MODID);
    public static final DeferredRegister<StructurePieceType> PIECES = DeferredRegister.create(Registries.STRUCTURE_PIECE, BspDungeonsBossesLoot.MODID);

    public static final RegistryObject<StructureType<DungeonStructure>> DUNGEON = TYPES.register("dungeon", () -> () -> DungeonStructure.CODEC);
    public static final RegistryObject<StructurePieceType> COPY_PIECE = PIECES.register("dungeon_copy", () -> CopyPiece::new);

    private DungeonStructures() {
    }

    public static void register(IEventBus modBus) {
        TYPES.register(modBus);
        PIECES.register(modBus);
    }
}
