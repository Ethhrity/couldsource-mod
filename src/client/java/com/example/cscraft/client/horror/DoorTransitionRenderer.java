package com.example.cscraft.client.horror;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.VertexSorter;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.*;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.RotationAxis;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

public class DoorTransitionRenderer {

    private static final Identifier TEX_DOOR = new Identifier("cscraft", "textures/horror/pod_door.png");

    public static boolean isPlaying = false;
    private static float timerTicks = 0.0f;
    private static final float TOTAL_TICKS = 48.0f;
    private static boolean playedCloseSound = false;
    private static Runnable onTransitionComplete = null;

    public static void reset() {
        isPlaying = false;
        timerTicks = 0.0f;
        playedCloseSound = false;
        onTransitionComplete = null;
    }

    public static void start(Runnable onComplete) {
        reset();
        isPlaying = true;
        onTransitionComplete = onComplete;
        HorrorZombieSpawner.clearZombiesForClientPlayer(48.0);

        MinecraftClient client = MinecraftClient.getInstance();
        if (client != null && client.player != null) {
            client.player.playSound(SoundEvents.BLOCK_WOODEN_DOOR_OPEN, SoundCategory.BLOCKS, 0.95f, 0.65f);
        }
    }

    public static void tick(MinecraftClient client) {
        if (!isPlaying) return;

        timerTicks += 1.0f;

        if (!playedCloseSound && timerTicks >= 36.0f) {
            playedCloseSound = true;
            if (client != null && client.player != null) {
                client.player.playSound(SoundEvents.BLOCK_WOODEN_DOOR_CLOSE, SoundCategory.BLOCKS, 0.75f, 0.6f);
            }
        }

        if (timerTicks >= TOTAL_TICKS) {
            Runnable cb = onTransitionComplete;
            reset();
            if (cb != null) {
                cb.run();
            }
        }
    }

    public static void render(DrawContext context, int screenWidth, int screenHeight, float tickDelta) {
        if (!isPlaying || context == null) return;

        float t = Math.min(1.0f, Math.max(0.0f, (timerTicks + tickDelta) / TOTAL_TICKS));

        context.fill(0, 0, screenWidth, screenHeight, 0xFF000000);
        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, MinecraftClient.IS_SYSTEM_MAC);

        float openProgress = Math.max(0.0f, Math.min(1.0f, (t - 0.08f) / 0.45f));
        float smoothOpen = openProgress * openProgress * (3.0f - 2.0f * openProgress);
        float doorAngle = smoothOpen * 88.0f;

        float flyProgress = Math.max(0.0f, Math.min(1.0f, (t - 0.35f) / 0.55f));
        float smoothFly = flyProgress * flyProgress;
        float cameraZ = -3.1f + (smoothFly * 3.9f);

        Matrix4f oldProj = new Matrix4f(RenderSystem.getProjectionMatrix());
        MatrixStack mvStack = RenderSystem.getModelViewStack();
        mvStack.push();
        mvStack.loadIdentity();
        RenderSystem.applyModelViewMatrix();

        float aspect = (float) screenWidth / Math.max(1, screenHeight);
        Matrix4f persp = new Matrix4f().perspective((float) Math.toRadians(60.0), aspect, 0.05f, 30.0f);
        RenderSystem.setProjectionMatrix(persp, VertexSorter.BY_Z);

        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);

        MatrixStack matrices = new MatrixStack();
        matrices.push();
        matrices.translate(0.0f, -1.0f, cameraZ);

        RenderSystem.setShader(GameRenderer::getPositionTexColorProgram);
        RenderSystem.setShaderTexture(0, TEX_DOOR);

        drawTexturedDoorFrame(matrices);

        matrices.translate(-0.5f, 0.0f, 0.02f);
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(doorAngle));

        Matrix4f mat = matrices.peek().getPositionMatrix();
        float thick = 0.07f;

        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_TEXTURE_COLOR);

        addTexQuad(buf, mat, 0f, 0f, 0f, 1f, 0f, 0f, 1f, 2f, 0f, 0f, 2f, 0f, 0f, 1f, 1f, 0f, 235);
        addTexQuad(buf, mat, 1f, 0f, thick, 0f, 0f, thick, 0f, 2f, thick, 1f, 2f, thick, 0f, 1f, 1f, 0f, 165);
        addTexQuad(buf, mat, 0f, 0f, thick, 0f, 0f, 0f, 0f, 2f, 0f, 0f, 2f, thick, 0.02f, 1f, 0.08f, 0f, 110);
        addTexQuad(buf, mat, 1f, 0f, 0f, 1f, 0f, thick, 1f, 2f, thick, 1f, 2f, 0f, 0.92f, 1f, 0.98f, 0f, 140);
        addTexQuad(buf, mat, 0f, 2f, 0f, 1f, 2f, 0f, 1f, 2f, thick, 0f, 2f, thick, 0.05f, 0.02f, 0.95f, 0.08f, 140);

        tess.draw();

        matrices.pop();

        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        RenderSystem.setProjectionMatrix(oldProj, VertexSorter.BY_Z);
        mvStack.pop();
        RenderSystem.applyModelViewMatrix();
    }

    private static void drawTexturedDoorFrame(MatrixStack matrices) {
        Matrix4f mat = matrices.peek().getPositionMatrix();

        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_TEXTURE_COLOR);

        float t = 0.08f;
        float d = 0.22f;
        float z0 = -0.04f;
        float z1 = z0 + d;

        addTexQuad(buf, mat, -0.5f - t, 0f, z0, -0.5f, 0f, z0, -0.5f, 2f + t, z0, -0.5f - t, 2f + t, z0, 0.02f, 1f, 0.06f, 0f, 120);
        addTexQuad(buf, mat, 0.5f, 0f, z0, 0.5f + t, 0f, z0, 0.5f + t, 2f + t, z0, 0.5f, 2f + t, z0, 0.02f, 1f, 0.06f, 0f, 120);
        addTexQuad(buf, mat, -0.5f - t, 2f, z0, 0.5f + t, 2f, z0, 0.5f + t, 2f + t, z0, -0.5f - t, 2f + t, z0, 0.02f, 0.06f, 0.98f, 0.02f, 120);

        addTexQuad(buf, mat, -0.5f, 0f, z1, -0.5f, 0f, z0, -0.5f, 2f, z0, -0.5f, 2f, z1, 0.02f, 1f, 0.06f, 0f, 85);
        addTexQuad(buf, mat, 0.5f, 0f, z0, 0.5f, 0f, z1, 0.5f, 2f, z1, 0.5f, 2f, z0, 0.02f, 1f, 0.06f, 0f, 85);
        addTexQuad(buf, mat, -0.5f, 2f, z0, 0.5f, 2f, z0, 0.5f, 2f, z1, -0.5f, 2f, z1, 0.02f, 0.06f, 0.98f, 0.02f, 85);

        tess.draw();
    }

    private static void addTexQuad(BufferBuilder buf, Matrix4f mat,
                                   float x0, float y0, float z0,
                                   float x1, float y1, float z1,
                                   float x2, float y2, float z2,
                                   float x3, float y3, float z3,
                                   float u0, float v0, float u1, float v1, int c) {
        buf.vertex(mat, x0, y0, z0).texture(u0, v0).color(c, c, c, 255).next();
        buf.vertex(mat, x1, y1, z1).texture(u1, v0).color(c, c, c, 255).next();
        buf.vertex(mat, x2, y2, z2).texture(u1, v1).color(c, c, c, 255).next();

        buf.vertex(mat, x0, y0, z0).texture(u0, v0).color(c, c, c, 255).next();
        buf.vertex(mat, x2, y2, z2).texture(u1, v1).color(c, c, c, 255).next();
        buf.vertex(mat, x3, y3, z3).texture(u0, v1).color(c, c, c, 255).next();
    }
}