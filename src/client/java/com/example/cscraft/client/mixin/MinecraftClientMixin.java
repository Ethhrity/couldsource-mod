package com.example.cscraft.client.mixin;

import com.example.cscraft.ModItems;
import com.example.cscraft.ModSounds;
import com.example.cscraft.client.gun.*;
import com.example.cscraft.client.knife.KnifeViewModel;
import com.example.cscraft.client.team.TeamManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MinecraftClient.class)
public class MinecraftClientMixin {

    @Inject(method = "doAttack", at = @At("HEAD"), cancellable = true)
    private void onLeftClick(CallbackInfoReturnable<Boolean> cir) {
        MinecraftClient client = (MinecraftClient) (Object) this;
        ClientPlayerEntity player = client.player;

        if (player != null && client.world != null) {
            if (client.crosshairTarget != null && client.crosshairTarget.getType() == HitResult.Type.ENTITY) {
                EntityHitResult hitResult = (EntityHitResult) client.crosshairTarget;
                if (TeamManager.isTeammate(hitResult.getEntity())) {
                    cir.setReturnValue(false);
                    cir.cancel();
                    return;
                }
            }

            if (player.getMainHandStack().isOf(ModItems.CS_KNIFE)) {
                if (KnifeViewModel.triggerLightAttack()) {
                    client.world.playSound(player, player.getX(), player.getY(), player.getZ(),
                            ModSounds.KNIFE_SLASH, SoundCategory.PLAYERS, 0.6f, 1.0f);
                }
                cir.setReturnValue(true);
                cir.cancel();
            } else if (player.getMainHandStack().isOf(ModItems.CS_DEAGLE)) {
                if (DeagleViewModel.canShoot()) {
                    DeagleViewModel.shoot(player);
                    client.world.playSound(player, player.getX(), player.getY(), player.getZ(),
                            ModSounds.DEAGLE_FIRE, SoundCategory.PLAYERS, 0.5f, 1.0f);
                } else if (DeagleViewModel.ammo == 0 && !DeagleViewModel.isReloading) {
                    DeagleViewModel.startReload();
                    client.world.playSound(player, player.getX(), player.getY(), player.getZ(),
                            ModSounds.DEAGLE_RELOAD, SoundCategory.PLAYERS, 0.6f, 1.0f);
                }
                cir.setReturnValue(true);
                cir.cancel();
            } else if (player.getMainHandStack().isOf(ModItems.CS_GLOCK)) {
                if (GlockViewModel.canShoot()) {
                    GlockViewModel.shoot(player);
                    client.world.playSound(player, player.getX(), player.getY(), player.getZ(),
                            ModSounds.DEAGLE_FIRE, SoundCategory.PLAYERS, 0.45f, 1.55f);
                } else if (GlockViewModel.ammo == 0 && !GlockViewModel.isReloading && GlockViewModel.reserveAmmo > 0) {
                    GlockViewModel.startReload();
                    client.world.playSound(player, player.getX(), player.getY(), player.getZ(),
                            ModSounds.DEAGLE_RELOAD, SoundCategory.PLAYERS, 0.6f, 1.0f);
                }
                cir.setReturnValue(true);
                cir.cancel();
            } else if (player.getMainHandStack().isOf(ModItems.CS_USP)) {
                if (UspViewModel.canShoot()) {
                    UspViewModel.shoot(player);
                    float pitch = UspViewModel.hasSilencer ? 1.6f : 1.15f;
                    float vol = UspViewModel.hasSilencer ? 0.35f : 0.55f;
                    client.world.playSound(player, player.getX(), player.getY(), player.getZ(),
                            ModSounds.DEAGLE_FIRE, SoundCategory.PLAYERS, vol, pitch);
                } else if (UspViewModel.ammo == 0 && !UspViewModel.isReloading && UspViewModel.reserveAmmo > 0) {
                    UspViewModel.startReload();
                    client.world.playSound(player, player.getX(), player.getY(), player.getZ(),
                            ModSounds.DEAGLE_RELOAD, SoundCategory.PLAYERS, 0.6f, 1.0f);
                }
                cir.setReturnValue(true);
                cir.cancel();
            } else if (player.getMainHandStack().isOf(ModItems.CS_AWP)) {
                if (AwpViewModel.canShoot()) {
                    AwpViewModel.shoot(player);
                    client.world.playSound(player, player.getX(), player.getY(), player.getZ(),
                            ModSounds.DEAGLE_FIRE, SoundCategory.PLAYERS, 0.7f, 0.75f);
                } else if (AwpViewModel.ammo == 0 && !AwpViewModel.isReloading) {
                    AwpViewModel.startReload();
                    client.world.playSound(player, player.getX(), player.getY(), player.getZ(),
                            ModSounds.DEAGLE_RELOAD, SoundCategory.PLAYERS, 0.6f, 1.0f);
                }
                cir.setReturnValue(true);
                cir.cancel();
            } else if (player.getMainHandStack().isOf(ModItems.CS_AK47)) {
                handleAkShoot(player, client);
                cir.setReturnValue(true);
                cir.cancel();
            } else if (player.getMainHandStack().isOf(ModItems.CS_M4A1)) {
                handleM4Shoot(player, client);
                cir.setReturnValue(true);
                cir.cancel();
            } else if (player.getMainHandStack().isOf(ModItems.CS_MP5)) {
                handleMp5Shoot(player, client);
                cir.setReturnValue(true);
                cir.cancel();
            }
        }
    }

    @Inject(method = "handleInputEvents", at = @At("HEAD"))
    private void onHandleInput(CallbackInfo ci) {
        MinecraftClient client = (MinecraftClient) (Object) this;
        ClientPlayerEntity player = client.player;

        if (player != null && client.options.attackKey.isPressed()) {
            if (player.getMainHandStack().isOf(ModItems.CS_AK47)) {
                handleAkShoot(player, client);
            } else if (player.getMainHandStack().isOf(ModItems.CS_M4A1)) {
                handleM4Shoot(player, client);
            } else if (player.getMainHandStack().isOf(ModItems.CS_MP5)) {
                handleMp5Shoot(player, client);
            }
        }
    }

    private void handleAkShoot(ClientPlayerEntity player, MinecraftClient client) {
        if (client.world == null) return;
        if (Ak47ViewModel.canShoot()) {
            Ak47ViewModel.shoot(player);
            client.world.playSound(player, player.getX(), player.getY(), player.getZ(),
                    ModSounds.DEAGLE_FIRE, SoundCategory.PLAYERS, 0.6f, 1.25f);
        } else if (Ak47ViewModel.ammo == 0 && !Ak47ViewModel.isReloading && Ak47ViewModel.reserveAmmo > 0) {
            Ak47ViewModel.startReload();
            client.world.playSound(player, player.getX(), player.getY(), player.getZ(),
                    ModSounds.DEAGLE_RELOAD, SoundCategory.PLAYERS, 0.6f, 1.0f);
        }
    }

    private void handleM4Shoot(ClientPlayerEntity player, MinecraftClient client) {
        if (client.world == null) return;
        if (M4a1ViewModel.canShoot()) {
            M4a1ViewModel.shoot(player);
            client.world.playSound(player, player.getX(), player.getY(), player.getZ(),
                    ModSounds.DEAGLE_FIRE, SoundCategory.PLAYERS, 0.55f, 1.35f);
        } else if (M4a1ViewModel.ammo == 0 && !M4a1ViewModel.isReloading && M4a1ViewModel.reserveAmmo > 0) {
            M4a1ViewModel.startReload();
            client.world.playSound(player, player.getX(), player.getY(), player.getZ(),
                    ModSounds.DEAGLE_RELOAD, SoundCategory.PLAYERS, 0.6f, 1.0f);
        }
    }

    private void handleMp5Shoot(ClientPlayerEntity player, MinecraftClient client) {
        if (client.world == null) return;
        if (Mp5ViewModel.canShoot()) {
            Mp5ViewModel.shoot(player);
            client.world.playSound(player, player.getX(), player.getY(), player.getZ(),
                    ModSounds.DEAGLE_FIRE, SoundCategory.PLAYERS, 0.5f, 1.45f);
        } else if (Mp5ViewModel.ammo == 0 && !Mp5ViewModel.isReloading && Mp5ViewModel.reserveAmmo > 0) {
            Mp5ViewModel.startReload();
            client.world.playSound(player, player.getX(), player.getY(), player.getZ(),
                    ModSounds.DEAGLE_RELOAD, SoundCategory.PLAYERS, 0.6f, 1.0f);
        }
    }

    @Inject(method = "doItemUse", at = @At("HEAD"), cancellable = true)
    private void onRightClick(CallbackInfo ci) {
        MinecraftClient client = (MinecraftClient) (Object) this;
        ClientPlayerEntity player = client.player;

        if (player != null && client.world != null) {
            if (client.crosshairTarget != null && client.crosshairTarget.getType() == HitResult.Type.ENTITY) {
                EntityHitResult hitResult = (EntityHitResult) client.crosshairTarget;
                if (TeamManager.isTeammate(hitResult.getEntity())) {
                    ci.cancel();
                    return;
                }
            }

            if (player.getMainHandStack().isOf(ModItems.CS_KNIFE)) {
                if (KnifeViewModel.triggerHeavyAttack()) {
                    client.world.playSound(player, player.getX(), player.getY(), player.getZ(),
                            ModSounds.KNIFE_STAB, SoundCategory.PLAYERS, 0.7f, 1.0f);
                }
                ci.cancel();
            } else if (player.getMainHandStack().isOf(ModItems.CS_AWP)) {
                if (AwpViewModel.scopeCooldown <= 0) {
                    AwpViewModel.toggleScope();
                    client.world.playSound(player, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.UI_BUTTON_CLICK.value(), SoundCategory.PLAYERS, 0.6f, 1.2f);
                }
                ci.cancel();
            } else if (player.getMainHandStack().isOf(ModItems.CS_GLOCK)) {
                if (GlockViewModel.toggleFireMode()) {
                    client.world.playSound(player, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.UI_BUTTON_CLICK.value(), SoundCategory.PLAYERS, 0.6f, 1.4f);
                }
                ci.cancel();
            } else if (player.getMainHandStack().isOf(ModItems.CS_USP)) {
                if (UspViewModel.toggleSilencer()) {
                    client.world.playSound(player, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.UI_BUTTON_CLICK.value(), SoundCategory.PLAYERS, 0.6f, 0.9f);
                }
                ci.cancel();
            }
        }
    }
}