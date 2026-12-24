package com.mrgregles.bsp_dungeons_bosses_loot.copy;

import com.mrgregles.bsp_dungeons_bosses_loot.trap.TrapBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import javax.annotation.Nullable;

/**
 * One trap the dungeon generator placed in a copy: where it stands, which block it is, which way it faces, which look
 * it was given and the block state it was written in. The copy keeps the list so its traps can be put back when its boss
 * returns (D116), only where the spot is empty or still the dungeon's own block (D128), and so a trap put back drops
 * nothing (D125).
 *
 * @param look  the look's name inside the block (empty when the block has one look)
 * @param state the state the copy wrote there (a door's top, a statue's half), or null when the spot did not say
 *              (copies saved before spots kept it, and copies the GameTests and dev rooms register): then
 *              {@link #restoreState} makes one from the block and the facing
 */
public record TrapSpot(BlockPos pos, ResourceLocation block, Direction facing, String look, @Nullable BlockState state) {
    public TrapSpot {
        pos = pos.immutable();
        look = look == null ? "" : look;
        if (state != null && !block.equals(BuiltInRegistries.BLOCK.getKey(state.getBlock()))) state = null; // never another block's state
    }

    public TrapSpot(BlockPos pos, ResourceLocation block, Direction facing, String look) {
        this(pos, block, facing, look, null);
    }

    /**
     * The state a trap put back at this spot is written in (D116): the state the copy wrote, else the block's own with
     * this facing (a horizontal facing, or the axis it lies along), armed, and marked restored so it drops nothing (D125).
     * Null when the block is not known in this game.
     */
    @Nullable
    public BlockState restoreState() {
        BlockState s = state;
        if (s == null) {
            Block b = BuiltInRegistries.BLOCK.getOptional(block).orElse(null);
            if (b == null) return null;
            s = b.defaultBlockState();
            if (s.hasProperty(BlockStateProperties.HORIZONTAL_FACING) && facing.getAxis().isHorizontal()) s = s.setValue(BlockStateProperties.HORIZONTAL_FACING, facing);
            if (s.hasProperty(BlockStateProperties.HORIZONTAL_AXIS) && facing.getAxis().isHorizontal()) s = s.setValue(BlockStateProperties.HORIZONTAL_AXIS, facing.getAxis());
        }
        if (s.getBlock() instanceof TrapBlock) s = s.setValue(TrapBlock.ARMED, true).setValue(TrapBlock.RESTORED, true);
        return s;
    }

    CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putLong("pos", pos.asLong());
        tag.putString("block", block.toString());
        tag.putString("facing", facing.getSerializedName());
        if (!look.isEmpty()) tag.putString("look", look);
        if (state != null) tag.put("state", NbtUtils.writeBlockState(state));
        return tag;
    }

    /** The spot a saved tag holds, or null when the tag is not one (the copy then loads without it). A state that does not read is left out. */
    @Nullable
    static TrapSpot load(CompoundTag tag) {
        ResourceLocation block = ResourceLocation.tryParse(tag.getString("block"));
        Direction facing = Direction.byName(tag.getString("facing"));
        if (!tag.contains("pos") || block == null || facing == null) return null;
        BlockState state = null;
        if (tag.contains("state", Tag.TAG_COMPOUND)) {
            BlockState read = NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), tag.getCompound("state"));
            if (!read.isAir()) state = read;
        }
        return new TrapSpot(BlockPos.of(tag.getLong("pos")), block, facing, tag.getString("look"), state);
    }
}
