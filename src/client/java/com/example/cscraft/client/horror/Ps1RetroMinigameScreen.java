package com.example.cscraft.client.horror;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.glfw.GLFW;

public class Ps1RetroMinigameScreen extends Screen {

    private static final int TOTAL_SLIDES = 14;
    private static final Identifier[] SLIDES = new Identifier[TOTAL_SLIDES];

    static {
        for (int i = 0; i < TOTAL_SLIDES; i++) {
            SLIDES[i] = new Identifier("cscraft", "textures/gui/novella/" + (i + 1) + ".png");
        }
    }

    private final Runnable onCompleted;

    private int index = 0;
    private int animTicks = 0;
    private boolean exiting = false;
    private int exitTicks = 0;

    public Ps1RetroMinigameScreen(Runnable onCompleted) {
        super(Text.literal("NOVELLA_SEQUENCE"));
        this.onCompleted = onCompleted;
    }

    @Override
    public void tick() {
        super.tick();
        if (animTicks > 0) {
            animTicks--;
        }
        if (exiting) {
            exitTicks++;
            if (exitTicks >= 14) {
                if (this.client != null) {
                    this.client.setScreen(null);
                }
                if (onCompleted != null) {
                    onCompleted.run();
                }
            }
        }
    }

    private void advance() {
        if (exiting || animTicks > 0) return;

        if (index < TOTAL_SLIDES - 1) {
            int next = index + 1;
            playSlideSound(next);
            index = next;
            animTicks = 4;
        } else {
            exiting = true;
            exitTicks = 0;
        }
    }

    private void playSlideSound(int targetIdx) {
        if (targetIdx == 2 || targetIdx == 5 || targetIdx == 8) {
            playSound(SoundEvents.BLOCK_WOODEN_DOOR_OPEN, 0.85f);
        } else if (targetIdx == 12) {
            playSound(SoundEvents.ENTITY_PLAYER_SMALL_FALL, 0.85f);
        } else {
            playSound(SoundEvents.BLOCK_WOOD_STEP, 0.78f);
        }
    }

    private void playSound(net.minecraft.sound.SoundEvent ev, float pitchVal) {
        if (this.client != null) {
            this.client.getSoundManager().play(
                    net.minecraft.client.sound.PositionedSoundInstance.master(ev, pitchVal, 0.85f)
            );
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            advance();
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_W
                || keyCode == GLFW.GLFW_KEY_UP
                || keyCode == GLFW.GLFW_KEY_E
                || keyCode == GLFW.GLFW_KEY_SPACE
                || keyCode == GLFW.GLFW_KEY_ENTER
                || keyCode == GLFW.GLFW_KEY_KP_ENTER
                || keyCode == GLFW.GLFW_KEY_RIGHT) {
            advance();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        ctx.fill(0, 0, this.width, this.height, 0xFF000000);

        Identifier tex = SLIDES[MathHelper.clamp(index, 0, TOTAL_SLIDES - 1)];
        ctx.drawTexture(tex, 0, 0, this.width, this.height, 0, 0, this.width, this.height, this.width, this.height);

        if (!exiting) {
            String hint = "[W / LMB]";
            int hw = this.textRenderer.getWidth(hint);
            int hx = (this.width - hw) / 2;
            int hy = this.height - 18;
            ctx.fill(hx - 6, hy - 3, hx + hw + 6, hy + 11, 0x99000000);
            ctx.drawText(this.textRenderer, hint, hx, hy, 0xFFD0D0D0, false);
        }

        if (animTicks > 0) {
            float t = (animTicks - delta) / 4.0f;
            int a = (int) (MathHelper.clamp(t, 0.0f, 1.0f) * 160.0f);
            ctx.fill(0, 0, this.width, this.height, (a << 24));
        }

        if (exiting) {
            float t = (exitTicks + delta) / 14.0f;
            int a = (int) (MathHelper.clamp(t, 0.0f, 1.0f) * 255.0f);
            ctx.fill(0, 0, this.width, this.height, (a << 24));
        }

        super.render(ctx, mouseX, mouseY, delta);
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