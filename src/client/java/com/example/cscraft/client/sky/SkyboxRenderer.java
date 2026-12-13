package com.example.cscraft.client.sky;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gl.VertexBuffer;
import net.minecraft.client.render.*;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import org.joml.Matrix4f;

public class SkyboxRenderer {

    private static final Identifier TEX_FT = new Identifier("cscraft", "textures/skybox/desft.png");
    private static final Identifier TEX_BK = new Identifier("cscraft", "textures/skybox/desbk.png");
    private static final Identifier TEX_LF = new Identifier("cscraft", "textures/skybox/deslf.png");
    private static final Identifier TEX_RT = new Identifier("cscraft", "textures/skybox/desrt.png");
    private static final Identifier TEX_UP = new Identifier("cscraft", "textures/skybox/desup.png");
    private static final Identifier TEX_DN = new Identifier("cscraft", "textures/skybox/desdn.png");

    private static final VertexBuffer[] sideBuffers = new VertexBuffer[6];
    private static final Identifier[] sideTextures = { TEX_FT, TEX_RT, TEX_BK, TEX_LF, TEX_UP, TEX_DN };
    private static boolean isInitialized = false;

    private static void buildSkyboxMesh() {
        float s = 64.0f;
        Tessellator tessellator = Tessellator.getInstance();

        // 0: FRONT (Север, -Z в Minecraft) -> desft
        sideBuffers[0] = buildSide(tessellator, new float[][]{
                { s, -s, -s, 0.0f, 1.0f},
                {-s, -s, -s, 1.0f, 1.0f},
                {-s,  s, -s, 1.0f, 0.0f},
                { s,  s, -s, 0.0f, 0.0f}
        });

        // 1: RIGHT (Восток, +X в Minecraft) -> desrt
        sideBuffers[1] = buildSide(tessellator, new float[][]{
                { s, -s,  s, 0.0f, 1.0f},
                { s, -s, -s, 1.0f, 1.0f},
                { s,  s, -s, 1.0f, 0.0f},
                { s,  s,  s, 0.0f, 0.0f}
        });

        // 2: BACK (Юг, +Z в Minecraft) -> desbk
        sideBuffers[2] = buildSide(tessellator, new float[][]{
                {-s, -s,  s, 0.0f, 1.0f},
                { s, -s,  s, 1.0f, 1.0f},
                { s,  s,  s, 1.0f, 0.0f},
                {-s,  s,  s, 0.0f, 0.0f}
        });

        // 3: LEFT (Запад, -X в Minecraft) -> deslf
        sideBuffers[3] = buildSide(tessellator, new float[][]{
                {-s, -s, -s, 0.0f, 1.0f},
                {-s, -s,  s, 1.0f, 1.0f},
                {-s,  s,  s, 1.0f, 0.0f},
                {-s,  s, -s, 0.0f, 0.0f}
        });

        // 4: UP (+Y в Minecraft) -> desup (поворот на 90° для стыковки с облаками)
        sideBuffers[4] = buildSide(tessellator, new float[][]{
                {-s,  s,  s, 0.0f, 0.0f},
                { s,  s,  s, 0.0f, 1.0f},
                { s,  s, -s, 1.0f, 1.0f},
                {-s,  s, -s, 1.0f, 0.0f}
        });

        // 5: DOWN (-Y в Minecraft) -> desdn
        sideBuffers[5] = buildSide(tessellator, new float[][]{
                {-s, -s,  s, 1.0f, 1.0f},
                {-s, -s, -s, 1.0f, 0.0f},
                { s, -s, -s, 0.0f, 0.0f},
                { s, -s,  s, 0.0f, 1.0f}
        });

        isInitialized = true;
    }

    private static VertexBuffer buildSide(Tessellator tessellator, float[][] v) {
        VertexBuffer vbo = new VertexBuffer(VertexBuffer.Usage.STATIC);
        BufferBuilder buffer = tessellator.getBuffer();
        buffer.begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_TEXTURE);

        buffer.vertex(v[0][0], v[0][1], v[0][2]).texture(v[0][3], v[0][4]).next();
        buffer.vertex(v[1][0], v[1][1], v[1][2]).texture(v[1][3], v[1][4]).next();
        buffer.vertex(v[2][0], v[2][1], v[2][2]).texture(v[2][3], v[2][4]).next();

        buffer.vertex(v[0][0], v[0][1], v[0][2]).texture(v[0][3], v[0][4]).next();
        buffer.vertex(v[2][0], v[2][1], v[2][2]).texture(v[2][3], v[2][4]).next();
        buffer.vertex(v[3][0], v[3][1], v[3][2]).texture(v[3][3], v[3][4]).next();

        BufferBuilder.BuiltBuffer built = buffer.end();
        vbo.bind();
        vbo.upload(built);
        VertexBuffer.unbind();
        return vbo;
    }

    public static void renderDirect(MatrixStack matrices, Matrix4f projectionMatrix) {
        if (!isInitialized) {
            buildSkyboxMesh();
        }

        Matrix4f modelViewMatrix = matrices.peek().getPositionMatrix();

        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        RenderSystem.setShader(GameRenderer::getPositionTexProgram);

        for (int i = 0; i < 6; i++) {
            RenderSystem.setShaderTexture(0, sideTextures[i]);
            sideBuffers[i].bind();
            sideBuffers[i].draw(modelViewMatrix, projectionMatrix, RenderSystem.getShader());
            VertexBuffer.unbind();
        }

        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
    }
}