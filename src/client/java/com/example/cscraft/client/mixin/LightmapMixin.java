package com.example.cscraft.client.mixin;

import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LightmapTextureManager.class)
public class LightmapMixin {

    @Shadow @Final private NativeImage image;
    @Shadow @Final private NativeImageBackedTexture texture;

    @Inject(method = "update", at = @At("TAIL"))
    private void makeEverythingFullbright(float delta, CallbackInfo ci) {
        // 1. Заливаем массив пикселей чистым белым цветом (ABGR 0xFFFFFFFF)
        for (int b = 0; b < 16; ++b) {
            for (int s = 0; s < 16; ++s) {
                this.image.setColor(b, s, 0xFFFFFFFF);
            }
        }
        // 2. Принудительно выгружаем обновлённую текстуру в видеопамять
        this.texture.upload();
    }
}