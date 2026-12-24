package com.mrgregles.bsp_dungeons_bosses_loot.mixin;

import com.mrgregles.bsp_dungeons_bosses_loot.copy.RailSpots;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A registered rail spot holds no fluid (D416, D473): the check every flowing fluid makes before it spreads into a block
 * (and when it looks for a way down) answers no there, as it does for a door or a sign, so the fluid treats the spot as a
 * wall. The game offers no event for a fluid's spread, so this injects at the head of the check and redirects nothing.
 */
@Mixin(FlowingFluid.class)
public abstract class FlowingFluidMixin {
    @Inject(method = "canHoldFluid", at = @At("HEAD"), cancellable = true)
    private void bspDungeonsBossesLoot$railSpotHoldsNoFluid(BlockGetter level, BlockPos pos, BlockState state, Fluid fluid, CallbackInfoReturnable<Boolean> cir) {
        if (RailSpots.isRegisteredRail(level, pos, state)) cir.setReturnValue(false);
    }
}
