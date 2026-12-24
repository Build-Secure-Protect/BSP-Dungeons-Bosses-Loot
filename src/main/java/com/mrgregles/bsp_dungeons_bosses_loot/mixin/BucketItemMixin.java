package com.mrgregles.bsp_dungeons_bosses_loot.mixin;

import com.mrgregles.bsp_dungeons_bosses_loot.copy.RailSpots;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import javax.annotation.Nullable;

/**
 * A bucket's pour into a registered rail spot is refused (D416, D475), whoever pours but a creative player: a player's
 * use, a block breaker's fake player and a dispenser all empty a bucket through this one method (Forge's form of it,
 * which the older form calls), and a pour aimed beside a block that takes no fluid calls it again for the block in
 * front, so each spot it tries is checked. Forge's bucket event is a player's only and fires before the target is known,
 * so this injects at the head of the pour and redirects nothing.
 */
@Mixin(BucketItem.class)
public abstract class BucketItemMixin {
    @Inject(method = "emptyContents(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/BlockHitResult;Lnet/minecraft/world/item/ItemStack;)Z",
            at = @At("HEAD"), cancellable = true, remap = false)
    private void bspDungeonsBossesLoot$refusePourIntoRailSpot(@Nullable Player player, Level level, BlockPos pos, @Nullable BlockHitResult hit, @Nullable ItemStack container,
                                                              CallbackInfoReturnable<Boolean> cir) {
        if (!RailSpots.pourRefused(level, pos, player)) return;
        RailSpots.refused(level, pos, player);
        cir.setReturnValue(false);
    }
}
