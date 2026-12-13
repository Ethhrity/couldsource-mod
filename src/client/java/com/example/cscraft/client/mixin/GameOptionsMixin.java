package com.example.cscraft.client.mixin;

import net.minecraft.client.option.GameOptions;
import net.minecraft.client.option.Perspective;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameOptions.class)
public class GameOptionsMixin {

    @Inject(method = "setPerspective", at = @At("HEAD"), cancellable = true)
    private void cscraft$lockFirstPerson(Perspective perspective, CallbackInfo ci) {
        if (perspective != Perspective.FIRST_PERSON) {
            ((GameOptions) (Object) this).setPerspective(Perspective.FIRST_PERSON);
            ci.cancel();
        }
    }
}