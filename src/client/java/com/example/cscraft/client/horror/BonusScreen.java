package com.example.cscraft.client.horror;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;

public class BonusScreen extends Screen {

    private static final Identifier TEX_BONUS = new Identifier("cscraft", "textures/gui/novella/bonus.png");
    private static final long DURATION_NS = 5_000_000_000L;

    private long startNs = 0L;
    private boolean entered = false;
    private boolean crashed = false;

    public BonusScreen() {
        super(Text.literal("BONUS"));
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        if (!entered) {
            entered = true;
            startNs = System.nanoTime();
        }

        long elapsedNs = System.nanoTime() - startNs;
        float prog = MathHelper.clamp(elapsedNs / (float) DURATION_NS, 0.0f, 1.0f);

        ctx.fill(0, 0, this.width, this.height, 0xFF000000);
        ctx.drawTexture(TEX_BONUS, 0, 0, 0, 0, this.width, this.height, this.width, this.height);

        if (prog > 0.85f) {
            int a = (int) (MathHelper.clamp((prog - 0.85f) / 0.15f, 0.0f, 1.0f) * 255.0f);
            ctx.fill(0, 0, this.width, this.height, (a << 24));
        }

        super.render(ctx, mouseX, mouseY, delta);

        if (!crashed && elapsedNs >= DURATION_NS) {
            crashed = true;
            FinalForestCutsceneManager.reset();
            Runtime.getRuntime().halt(1);
        }
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }
}