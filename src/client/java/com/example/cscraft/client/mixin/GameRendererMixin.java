package com.example.cscraft.client.mixin;

import com.example.cscraft.ModItems;
import com.example.cscraft.client.gun.AwpViewModel;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GameRenderer.class)
public class GameRendererMixin {

    @Inject(method = "getFov(Lnet/minecraft/client/render/Camera;FZ)D", at = @At("RETURN"), cancellable = true)
    private void modifyAwpFov(Camera camera, float tickDelta, boolean changingFov, CallbackInfoReturnable<Double> cir) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player != null && client.player.getMainHandStack().isOf(ModItems.CS_AWP)) {
            if (AwpViewModel.isScoped) {
                if (AwpViewModel.scopeLevel == 1) {
                    cir.setReturnValue(40.0);
                } else if (AwpViewModel.scopeLevel == 2) {
                    cir.setReturnValue(15.0);
                }
            }
        }
    }
}