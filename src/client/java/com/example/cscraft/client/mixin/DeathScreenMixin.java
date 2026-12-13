package com.example.cscraft.client.mixin;

import com.example.cscraft.client.horror.HorrorTitleScreen;
import net.minecraft.client.gui.screen.DeathScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

@Mixin(DeathScreen.class)
public abstract class DeathScreenMixin extends Screen {

    @Shadow
    private List<ButtonWidget> buttons;

    protected DeathScreenMixin(Text title) {
        super(title);
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void cscraft$simplifyHardcoreDeathScreen(CallbackInfo ci) {
        if (this.client == null || this.client.world == null || !this.client.world.getLevelProperties().isHardcore()) {
            return;
        }

        this.clearChildren();
        this.buttons.clear();

        int btnW = 200;
        int btnH = 20;
        int x = (this.width - btnW) / 2;
        int y = this.height / 4 + 96;

        ButtonWidget titleBtn = ButtonWidget.builder(Text.translatable("deathScreen.titleScreen"), button -> {
            if (this.client != null) {
                if (this.client.world != null) {
                    this.client.world.disconnect();
                }
                this.client.disconnect(new HorrorTitleScreen());
            }
        }).dimensions(x, y, btnW, btnH).build();

        this.addDrawableChild(titleBtn);
        this.buttons.add(titleBtn);
    }
}