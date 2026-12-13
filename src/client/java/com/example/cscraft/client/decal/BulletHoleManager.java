package com.example.cscraft.client.decal;

import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.render.*;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

public class BulletHoleManager {

    private static final Identifier BULLET_HOLE_TEX = new Identifier("cscraft", "textures/decals/bullet_hole.png");
    private static final int MAX_HOLES = 150;
    private static final List<BulletHole> holes = new ArrayList<>();

    public static void init() {
        // Рендерим в LAST, чтобы декали рисовались ПОВЕРХ карты Dust 2
        WorldRenderEvents.LAST.register(BulletHoleManager::render);
    }

    public static void addHole(Vec3d pos, Vec3d normal) {
        synchronized (holes) {
            if (holes.size() >= MAX_HOLES) {
                holes.remove(0);
            }
            // Выдвигаем декаль вперед по нормали
            Vec3d offsetPos = pos.add(normal.multiply(0.012));
            holes.add(new BulletHole(offsetPos, normal, 20 * 35));
        }
    }

    public static void update() {
        synchronized (holes) {
            Iterator<BulletHole> it = holes.iterator();
            while (it.hasNext()) {
                BulletHole hole = it.next();
                hole.lifeTicks--;
                if (hole.lifeTicks <= 0) {
                    it.remove();
                }
            }
        }
    }

    public static void render(WorldRenderContext context) {
        if (holes.isEmpty()) return;

        MatrixStack matrices = context.matrixStack();
        Vec3d camPos = context.camera().getPos();

        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();

        // Polygon Offset приподнимает декаль над поверхностью полигона в depth-буфере
        RenderSystem.polygonOffset(-1.0f, -10.0f);
        RenderSystem.enablePolygonOffset();

        RenderSystem.setShader(GameRenderer::getPositionTexColorProgram);
        RenderSystem.setShaderTexture(0, BULLET_HOLE_TEX);

        Tessellator tessellator = Tessellator.getInstance();
        BufferBuilder buffer = tessellator.getBuffer();

        float size = 0.055f;

        synchronized (holes) {
            for (BulletHole hole : holes) {
                matrices.push();
                matrices.translate(hole.pos.x - camPos.x, hole.pos.y - camPos.y, hole.pos.z - camPos.z);

                Vector3f norm = new Vector3f((float) hole.normal.x, (float) hole.normal.y, (float) hole.normal.z);
                if (norm.lengthSquared() > 1.0e-5f) {
                    norm.normalize();
                    Quaternionf rot = new Quaternionf().rotationTo(new Vector3f(0, 0, 1), norm);
                    matrices.multiply(rot);
                }

                Matrix4f mat = matrices.peek().getPositionMatrix();

                float alpha = hole.lifeTicks < 40 ? (hole.lifeTicks / 40.0f) : 1.0f;
                int a = (int) (alpha * 255);

                buffer.begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_TEXTURE_COLOR);
                buffer.vertex(mat, -size, -size, 0.0f).texture(0.0f, 1.0f).color(255, 255, 255, a).next();
                buffer.vertex(mat,  size, -size, 0.0f).texture(1.0f, 1.0f).color(255, 255, 255, a).next();
                buffer.vertex(mat,  size,  size, 0.0f).texture(1.0f, 0.0f).color(255, 255, 255, a).next();

                buffer.vertex(mat, -size, -size, 0.0f).texture(0.0f, 1.0f).color(255, 255, 255, a).next();
                buffer.vertex(mat,  size,  size, 0.0f).texture(1.0f, 0.0f).color(255, 255, 255, a).next();
                buffer.vertex(mat, -size,  size, 0.0f).texture(0.0f, 0.0f).color(255, 255, 255, a).next();

                tessellator.draw();
                matrices.pop();
            }
        }

        RenderSystem.disablePolygonOffset();
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
    }

    private static class BulletHole {
        final Vec3d pos;
        final Vec3d normal;
        int lifeTicks;

        BulletHole(Vec3d pos, Vec3d normal, int lifeTicks) {
            this.pos = pos;
            this.normal = normal;
            this.lifeTicks = lifeTicks;
        }
    }
}