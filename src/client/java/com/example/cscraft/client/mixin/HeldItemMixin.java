package com.example.cscraft.client.mixin;

import com.example.cscraft.ModItems;
import com.example.cscraft.client.gun.*;
import com.example.cscraft.client.knife.KnifeViewModel;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Hand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HeldItemRenderer.class)
public class HeldItemMixin {

    @Inject(method = "renderFirstPersonItem", at = @At("HEAD"), cancellable = true)
    private void hideVanillaKnife(
            AbstractClientPlayerEntity player,
            float tickDelta,
            float pitch,
            Hand hand,
            float swingProgress,
            ItemStack item,
            float equipProgress,
            MatrixStack matrices,
            VertexConsumerProvider vertexConsumers,
            int light,
            CallbackInfo ci
    ) {
        if (item.isOf(ModItems.CS_KNIFE)) {
            ci.cancel();
            if (hand == Hand.MAIN_HAND) {
                KnifeViewModel.renderKnifeView(matrices, vertexConsumers, light, tickDelta);
            }
        } else if (item.isOf(ModItems.CS_DEAGLE)) {
            ci.cancel();
            if (hand == Hand.MAIN_HAND) {
                DeagleViewModel.renderDeagleView(matrices, vertexConsumers, light, tickDelta);
            }
        } else if (item.isOf(ModItems.CS_AWP)) {
            ci.cancel();
            if (hand == Hand.MAIN_HAND) {
                AwpViewModel.renderAwpView(matrices, vertexConsumers, light, tickDelta);
            }
        } else if (item.isOf(ModItems.CS_GRENADE) || item.isOf(ModItems.CS_FLASHBANG) || item.isOf(ModItems.CS_SMOKE)) {
            ci.cancel();
            if (hand == Hand.MAIN_HAND) {
                GrenadeViewModel.renderGrenadeView(matrices, vertexConsumers, light, tickDelta);
            }
        } else if (item.isOf(ModItems.CS_AK47)) {
            ci.cancel();
            if (hand == Hand.MAIN_HAND) {
                Ak47ViewModel.renderAk47View(matrices, vertexConsumers, light, tickDelta);
            }
        } else if (item.isOf(ModItems.CS_M4A1)) {
            ci.cancel();
            if (hand == Hand.MAIN_HAND) {
                M4a1ViewModel.renderM4a1View(matrices, vertexConsumers, light, tickDelta);
            }
        } else if (item.isOf(ModItems.CS_GLOCK)) {
            ci.cancel();
            if (hand == Hand.MAIN_HAND) {
                GlockViewModel.renderGlockView(matrices, vertexConsumers, light, tickDelta);
            }
        } else if (item.isOf(ModItems.CS_USP)) {
            ci.cancel();
            if (hand == Hand.MAIN_HAND) {
                UspViewModel.renderUspView(matrices, vertexConsumers, light, tickDelta);
            }
        } else if (item.isOf(ModItems.CS_MP5)) {
            ci.cancel();
            if (hand == Hand.MAIN_HAND) {
                Mp5ViewModel.renderMp5View(matrices, vertexConsumers, light, tickDelta);
            }
        } else {
            ci.cancel();
        }
    }
}