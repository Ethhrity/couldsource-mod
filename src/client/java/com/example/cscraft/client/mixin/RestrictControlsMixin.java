package com.example.cscraft.client.mixin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.hud.DebugHud;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.network.ClientPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MinecraftClient.class)
public class RestrictControlsMixin {

    @Inject(method = "setScreen", at = @At("HEAD"), cancellable = true)
    private void cscraft$blockDisallowedScreens(Screen screen, CallbackInfo ci) {
        if (screen instanceof ChatScreen || screen instanceof HandledScreen<?>) {
            ci.cancel();
        }
    }

    @Inject(method = "handleInputEvents", at = @At("HEAD"))
    private void cscraft$clearBlockedKeys(CallbackInfo ci) {
        MinecraftClient mc = (MinecraftClient) (Object) this;
        if (mc.options != null) {
            mc.options.debugEnabled = false;
            while (mc.options.inventoryKey.wasPressed()) {
            }
            while (mc.options.chatKey.wasPressed()) {
            }
            while (mc.options.commandKey.wasPressed()) {
            }
            while (mc.options.dropKey.wasPressed()) {
            }
        }
    }
}

@Mixin(DebugHud.class)
class DebugHudMixin {

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void cscraft$hideDebugHud(CallbackInfo ci) {
        ci.cancel();
    }
}

@Mixin(ClientPlayerEntity.class)
class ClientPlayerDropMixin {

    @Inject(method = "dropSelectedItem", at = @At("HEAD"), cancellable = true)
    private void cscraft$blockDropItem(boolean entireStack, CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(false);
    }
}