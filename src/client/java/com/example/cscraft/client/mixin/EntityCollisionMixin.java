package com.example.cscraft.client.mixin;

import com.example.cscraft.client.collision.MapCollision;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
public abstract class EntityCollisionMixin {

    @Shadow public abstract Box getBoundingBox();
    @Shadow public abstract Vec3d getPos();
    @Shadow public abstract void setOnGround(boolean onGround);
    @Shadow public abstract boolean isOnGround();

    @Unique private double cscraft_nextStepDistance = 0.0;
    @Unique private static final double MAX_STEP_UP = 0.55; // Максимальная высота подъема на ступень без прыжка

    @Inject(method = "getDimensions", at = @At("RETURN"), cancellable = true)
    private void customDimensions(EntityPose pose, CallbackInfoReturnable<EntityDimensions> cir) {
        if ((Object) this instanceof PlayerEntity && MapCollision.isReady) {
            EntityDimensions original = cir.getReturnValue();
            cir.setReturnValue(EntityDimensions.changing(0.35f, original.height));
        }
    }

    @Inject(method = "adjustMovementForCollisions(Lnet/minecraft/util/math/Vec3d;)Lnet/minecraft/util/math/Vec3d;",
            at = @At("RETURN"),
            cancellable = true)
    private void injectMapCollisions(Vec3d movement, CallbackInfoReturnable<Vec3d> cir) {
        if (!MapCollision.isReady) return;

        Entity self = (Entity) (Object) this;

        if (self instanceof PlayerEntity player && player.getAbilities().flying) {
            return;
        }

        Vec3d move = cir.getReturnValue();
        Box box = this.getBoundingBox();


        Vec3d wallAdjusted = MapCollision.collideWalls(box, move, MAX_STEP_UP);


        if (move.y > 0.05) {
            cir.setReturnValue(wallAdjusted);
            return;
        }


        double targetX = (box.minX + box.maxX) / 2.0 + wallAdjusted.x;
        double currentY = box.minY;
        double targetZ = (box.minZ + box.maxZ) / 2.0 + wallAdjusted.z;

        Double floorY = MapCollision.getFloorHeight(targetX, currentY, targetZ, 0.75, MAX_STEP_UP);

        if (floorY != null) {
            double dy = floorY - currentY;

            if (dy >= -0.75 && dy <= MAX_STEP_UP) {
                cir.setReturnValue(new Vec3d(wallAdjusted.x, dy, wallAdjusted.z));
                this.setOnGround(true);
                return;
            }
        }

        cir.setReturnValue(wallAdjusted);
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void playMapFootsteps(CallbackInfo ci) {
        Entity self = (Entity) (Object) this;
        if (!(self instanceof PlayerEntity player) || !MapCollision.isReady || !player.getWorld().isClient()) {
            return;
        }

        if (player.getAbilities().flying) {
            return;
        }

        Vec3d pos = player.getPos();
        Double floorY = MapCollision.getFloorHeight(pos.x, pos.y, pos.z, 0.3, 0.3);

        if (floorY != null && Math.abs(pos.y - floorY) < 0.25) {
            player.setOnGround(true);

            Vec3d vel = player.getVelocity();
            double horizontalSpeed = Math.sqrt(vel.x * vel.x + vel.z * vel.z);

            if (horizontalSpeed > 0.02) {
                cscraft_nextStepDistance += horizontalSpeed;
                double stepInterval = player.isSprinting() ? 0.9 : 1.25;

                if (cscraft_nextStepDistance >= stepInterval) {
                    player.getWorld().playSound(
                            player.getX(), player.getY(), player.getZ(),
                            SoundEvents.BLOCK_STONE_STEP,
                            SoundCategory.PLAYERS,
                            0.3f,
                            1.0f + (player.getRandom().nextFloat() - 0.5f) * 0.2f,
                            false
                    );
                    cscraft_nextStepDistance = 0.0;
                }
            }
        }
    }
}