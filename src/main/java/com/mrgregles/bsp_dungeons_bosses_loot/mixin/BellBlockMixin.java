package com.mrgregles.bsp_dungeons_bosses_loot.mixin;

import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.BellPeal;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The bell peal's bells (D563): at a working puzzle bell ({@link BellPeal#isPuzzleBell}) only a player's hand rings, and
 * it rings through the rule ({@link BellPeal#ring}: its own note, the quiet half second, the report). Every other ring
 * there (redstone, an arrow, a trident, any mod's call) is silenced: no sound, no swing. The game offers no event for a
 * bell's ring, and an arrow's ring names its shooter as a hand's names the player, so this injects at the head of the
 * hand's use and of the ring itself, and redirects nothing. Every other bell is vanilla's.
 */
@Mixin(BellBlock.class)
public abstract class BellBlockMixin {
    @Shadow
    private boolean isProperHit(BlockState state, Direction side, double y) {
        throw new AssertionError();
    }

    @Inject(method = "use", at = @At("HEAD"), cancellable = true)
    private void bspDungeonsBossesLoot$puzzleBellHand(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit,
                                                     CallbackInfoReturnable<InteractionResult> cir) {
        if (!(level instanceof ServerLevel server) || !BellPeal.isPuzzleBell(server, pos)) return;
        Direction side = hit.getDirection();
        if (!isProperHit(state, side, hit.getLocation().y - pos.getY())) {
            cir.setReturnValue(InteractionResult.PASS);
            return;
        }
        BellPeal.ring(server, pos, player, side);
        cir.setReturnValue(InteractionResult.CONSUME);
    }

    @Inject(method = "attemptToRing(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;)Z",
            at = @At("HEAD"), cancellable = true)
    private void bspDungeonsBossesLoot$puzzleBellSilenced(Entity entity, Level level, BlockPos pos, Direction side, CallbackInfoReturnable<Boolean> cir) {
        if (level instanceof ServerLevel server && BellPeal.isPuzzleBell(server, pos)) cir.setReturnValue(false);
    }
}
