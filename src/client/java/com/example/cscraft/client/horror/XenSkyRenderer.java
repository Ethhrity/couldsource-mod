package com.example.cscraft.client.horror;

import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.fabric.api.client.rendering.v1.DimensionRenderingRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import org.joml.Matrix4f;

public class XenSkyRenderer implements DimensionRenderingRegistry.SkyRenderer {

    private static final Identifier END_PORTAL_TEX = new Identifier("minecraft", "textures/entity/end_portal.png");

    @Override
    public void render(WorldRenderContext ctx) {
        MatrixStack ms = ctx.matrixStack();
        Matrix4f proj = ctx.projectionMatrix();
        if (ms == null || proj == null) return;

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionTexColorProgram);
        RenderSystem.setShaderTexture(0, END_PORTAL_TEX);

        float t = (System.nanoTime() % 100000000000L) * 1e-9f;
        float r = 90.0f;
        Matrix4f m = ms.peek().getPositionMatrix();
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();

        int layers = 4;
        for (int i = 0; i < layers; i++) {
            float k = (i + 1) / (float) layers;
            float shiftU = t * (0.035f + i * 0.02f);
            float shiftV = t * (0.025f - i * 0.015f);
            float tile = 4.0f + i * 1.5f;
            int alpha = (i == 0) ? 255 : (int) (95.0f / k);
            int cr = 180 + ((i * 23) % 75);
            int cg = 135 + ((i * 37) % 105);
            int cb = 220 + ((i * 13) % 35);

            buf.begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_TEXTURE_COLOR);
            addFace(buf, m, -r, -r, -r, r, -r, -r, r, r, -r, -r, r, -r, shiftU, shiftV, tile, cr, cg, cb, alpha);
            addFace(buf, m, r, -r, r, -r, -r, r, -r, r, r, r, r, r, -shiftU, shiftV, tile, cr, cg, cb, alpha);
            addFace(buf, m, -r, -r, r, -r, -r, -r, -r, r, -r, -r, r, r, shiftU, -shiftV, tile, cr, cg, cb, alpha);
            addFace(buf, m, r, -r, -r, r, -r, r, r, r, r, r, r, -r, -shiftU, -shiftV, tile, cr, cg, cb, alpha);
            addFace(buf, m, -r, r, r, r, r, r, r, r, -r, -r, r, -r, shiftU * 0.8f, shiftV * 0.8f, tile, cr, cg, cb, alpha);
            addFace(buf, m, -r, -r, -r, r, -r, -r, r, -r, r, -r, -r, r, -shiftU * 0.8f, -shiftV * 0.8f, tile, cr, cg, cb, alpha);
            tess.draw();
        }

        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
    }

    private void addFace(
            BufferBuilder buf,
            Matrix4f m,
            float x0, float y0, float z0,
            float x1, float y1, float z1,
            float x2, float y2, float z2,
            float x3, float y3, float z3,
            float su, float sv, float tile,
            int r, int g, int b, int a
    ) {
        buf.vertex(m, x0, y0, z0).texture(su, sv).color(r, g, b, a).next();
        buf.vertex(m, x1, y1, z1).texture(tile + su, sv).color(r, g, b, a).next();
        buf.vertex(m, x2, y2, z2).texture(tile + su, tile + sv).color(r, g, b, a).next();
        buf.vertex(m, x3, y3, z3).texture(su, tile + sv).color(r, g, b, a).next();
    }
}