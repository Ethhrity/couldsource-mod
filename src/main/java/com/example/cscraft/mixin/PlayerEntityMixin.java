package com.example.cscraft.mixin;

import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PlayerEntity.class)
public abstract class PlayerEntityMixin extends LivingEntity {

    protected PlayerEntityMixin(EntityType<? extends LivingEntity> entityType, World world) {
        super(entityType, world);
    }


    @Inject(method = "clipAtLedge", at = @At("HEAD"), cancellable = true)
    protected void disableLedgeSnapping(CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(false);
        cir.cancel();
    }


    @Inject(method = "getDimensions", at = @At("HEAD"), cancellable = true)
    private void customCrouchDimensions(EntityPose pose, CallbackInfoReturnable<EntityDimensions> cir) {
        if (pose == EntityPose.CROUCHING) {
            // 0.95f позволяет свободно проходить в любые окна и проёмы высотой ровно в 1 блок
            cir.setReturnValue(EntityDimensions.changing(0.6f, 0.95f));
            cir.cancel();
        }
    }


    @Inject(method = "getActiveEyeHeight", at = @At("HEAD"), cancellable = true)
    private void customEyeHeight(EntityPose pose, EntityDimensions dimensions, CallbackInfoReturnable<Float> cir) {
        if (pose == EntityPose.CROUCHING) {
            // Камера на уровне 0.85 блока от земли (вместо ванильных 1.27)
            cir.setReturnValue(0.85f);
            cir.cancel();
        }
    }
}