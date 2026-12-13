package com.example.cscraft.client.mixin;

import com.mojang.authlib.GameProfile;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPlayerEntity.class)
public abstract class ClientPlayerEntityMixin extends AbstractClientPlayerEntity {

    @Unique
    private int bhopStreak = 0;
    @Unique
    private boolean wasOnGround = false;

    public ClientPlayerEntityMixin(ClientWorld world, GameProfile profile) {
        super(world, profile);
    }

    @Inject(method = "tickMovement", at = @At("HEAD"))
    private void handleBunnyhop(CallbackInfo ci) {
        ClientPlayerEntity player = (ClientPlayerEntity) (Object) this;

        boolean jumping = player.input.jumping;
        boolean movingForward = player.input.pressingForward;

        if (player.isOnGround()) {
            if (!wasOnGround) {
                if (jumping && movingForward) {
                    bhopStreak++;
                    int streak = Math.min(bhopStreak, 8);

                    Vec3d vel = player.getVelocity();
                    double currentHorizSpeed = Math.sqrt(vel.x * vel.x + vel.z * vel.z);

                    float yawRad = (float) Math.toRadians(player.getYaw());
                    double dirX = -Math.sin(yawRad);
                    double dirZ = Math.cos(yawRad);

                    double boost = 0.045 * streak;
                    double targetSpeed = Math.max(currentHorizSpeed * 1.08, 0.32) + boost;
                    targetSpeed = Math.min(targetSpeed, 0.85);

                    player.setVelocity(dirX * targetSpeed, vel.y, dirZ * targetSpeed);
                } else if (!jumping) {
                    bhopStreak = 0;
                }
            }
        } else {
            if (bhopStreak > 0) {
                Vec3d vel = player.getVelocity();
                player.setVelocity(vel.x * 1.002, vel.y, vel.z * 1.002);
            }
        }

        wasOnGround = player.isOnGround();
    }
}