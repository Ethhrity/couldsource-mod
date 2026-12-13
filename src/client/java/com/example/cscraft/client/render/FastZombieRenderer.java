package com.example.cscraft.client.render;

import com.example.cscraft.client.ModShaders;
import com.example.cscraft.entity.FastZombieEntity;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.gl.VertexBuffer;
import net.minecraft.client.render.*;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

public class FastZombieRenderer extends EntityRenderer<FastZombieEntity> {

    private static final Identifier TEXTURE = new Identifier("cscraft", "textures/horror/fast_zombie.png");

    private static VertexBuffer pelvisVbo;
    private static VertexBuffer chestVbo;
    private static VertexBuffer headVbo;
    private static VertexBuffer leftUpperArmVbo;
    private static VertexBuffer leftForearmVbo;
    private static VertexBuffer rightUpperArmVbo;
    private static VertexBuffer rightForearmVbo;
    private static VertexBuffer leftThighVbo;
    private static VertexBuffer leftShinVbo;
    private static VertexBuffer rightThighVbo;
    private static VertexBuffer rightShinVbo;
    private static boolean meshesBuilt = false;

    public FastZombieRenderer(EntityRendererFactory.Context ctx) {
        super(ctx);
    }

    @Override
    public Identifier getTexture(FastZombieEntity entity) {
        return TEXTURE;
    }

    private static void ensureMeshesBuilt() {
        if (meshesBuilt) return;

        // 1. Узкий костлявый таз (10-гранный овал, uv (16, 22), 8x6x4)
        pelvisVbo = buildOrganicLimb(
                new float[]{0.0f, 0.19f, 0.38f},
                new float[]{0.145f, 0.125f, 0.135f},
                new float[]{0.085f, 0.075f, 0.080f},
                new float[]{0.0f, -0.01f, 0.0f},
                10, 16, 22, 8, 6, 4, false
        );

        // 2. Сгорбленная грудная клетка (узкая в талии, шире в костлявых плечах, uv (16, 16), 8x6x4)
        chestVbo = buildOrganicLimb(
                new float[]{0.0f, 0.22f, 0.44f},
                new float[]{0.135f, 0.175f, 0.195f},
                new float[]{0.080f, 0.105f, 0.095f},
                new float[]{0.0f, 0.025f, 0.055f},
                10, 16, 16, 8, 6, 4, false
        );

        // 3. Скруглённый вытянутый череп с узкой челюстью (12-гранный профиль по 5 ярусам, uv (0, 0), 8x8x8)
        headVbo = buildOrganicLimb(
                new float[]{0.0f, 0.11f, 0.26f, 0.39f, 0.46f},
                new float[]{0.115f, 0.155f, 0.175f, 0.160f, 0.105f},
                new float[]{0.135f, 0.175f, 0.190f, 0.175f, 0.115f},
                new float[]{0.025f, 0.015f, 0.0f, -0.01f, -0.015f},
                12, 0, 0, 8, 8, 8, false
        );

        // 4. Тонкие длинные костлявые руки (8-гранный цилиндр, uv (40, 16), 4x12x4 -> 6+6)
        // Плечо: от сустава 0.058м сужается до 0.044м у локтя
        leftUpperArmVbo = buildOrganicLimb(
                new float[]{0.03f, -0.18f, -0.40f},
                new float[]{0.058f, 0.046f, 0.044f},
                new float[]{0.058f, 0.046f, 0.044f},
                new float[]{0.0f, 0.0f, 0.008f},
                8, 40, 16, 4, 6, 4, true
        );
        // Предплечье + длинная когтистая кисть (с 0.044м у локтя до 0.030м у запястья и заострение пальцев)
        leftForearmVbo = buildOrganicLimb(
                new float[]{0.0f, -0.22f, -0.36f, -0.46f},
                new float[]{0.044f, 0.034f, 0.030f, 0.018f},
                new float[]{0.044f, 0.034f, 0.038f, 0.026f},
                new float[]{0.0f, 0.0f, 0.005f, 0.015f},
                8, 40, 22, 4, 6, 4, true
        );

        rightUpperArmVbo = buildOrganicLimb(
                new float[]{0.03f, -0.18f, -0.40f},
                new float[]{0.058f, 0.046f, 0.044f},
                new float[]{0.058f, 0.046f, 0.044f},
                new float[]{0.0f, 0.0f, 0.008f},
                8, 40, 16, 4, 6, 4, false
        );
        rightForearmVbo = buildOrganicLimb(
                new float[]{0.0f, -0.22f, -0.36f, -0.46f},
                new float[]{0.044f, 0.034f, 0.030f, 0.018f},
                new float[]{0.044f, 0.034f, 0.038f, 0.026f},
                new float[]{0.0f, 0.0f, 0.005f, 0.015f},
                8, 40, 22, 4, 6, 4, false
        );

        // 5. Тонкие сухие ноги (8-гранный цилиндр, uv (0, 16), 4x12x4 -> 6+6)
        // Бедро: 0.078м вверху -> 0.056м у колена
        leftThighVbo = buildOrganicLimb(
                new float[]{0.0f, -0.20f, -0.41f},
                new float[]{0.078f, 0.064f, 0.056f},
                new float[]{0.082f, 0.066f, 0.058f},
                new float[]{0.0f, 0.0f, 0.006f},
                8, 0, 16, 4, 6, 4, true
        );
        // Голень: коленная чашечка 0.058м -> тонкая лодыжка 0.040м -> узкая стопа
        leftShinVbo = buildOrganicLimb(
                new float[]{0.0f, -0.18f, -0.37f, -0.42f},
                new float[]{0.058f, 0.048f, 0.040f, 0.044f},
                new float[]{0.060f, 0.050f, 0.042f, 0.068f},
                new float[]{0.0f, -0.005f, -0.008f, 0.022f},
                8, 0, 22, 4, 6, 4, true
        );

        rightThighVbo = buildOrganicLimb(
                new float[]{0.0f, -0.20f, -0.41f},
                new float[]{0.078f, 0.064f, 0.056f},
                new float[]{0.082f, 0.066f, 0.058f},
                new float[]{0.0f, 0.0f, 0.006f},
                8, 0, 16, 4, 6, 4, false
        );
        rightShinVbo = buildOrganicLimb(
                new float[]{0.0f, -0.18f, -0.37f, -0.42f},
                new float[]{0.058f, 0.048f, 0.040f, 0.044f},
                new float[]{0.060f, 0.050f, 0.042f, 0.068f},
                new float[]{0.0f, -0.005f, -0.008f, 0.022f},
                8, 0, 22, 4, 6, 4, false
        );

        meshesBuilt = true;
    }

    @Override
    public void render(FastZombieEntity entity, float yaw, float tickDelta, MatrixStack matrices,
                       VertexConsumerProvider vertexConsumers, int light) {
        ensureMeshesBuilt();

        if (vertexConsumers instanceof VertexConsumerProvider.Immediate immediate) {
            immediate.draw();
        }

        matrices.push();

        float targetYaw;
        if (entity.getTarget() != null) {
            double dx = entity.getTarget().getX() - entity.getX();
            double dz = entity.getTarget().getZ() - entity.getZ();
            targetYaw = (float) (MathHelper.atan2(dz, dx) * (180.0 / Math.PI)) - 90.0f;
        } else {
            targetYaw = MathHelper.lerpAngleDegrees(tickDelta, entity.prevHeadYaw, entity.headYaw);
        }
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-targetYaw));

        float limbPos = entity.limbAnimator.getPos(tickDelta);
        float limbSpeed = Math.min(1.0f, entity.limbAnimator.getSpeed(tickDelta));
        float swingProgress = entity.getHandSwingProgress(tickDelta);
        float headPitch = MathHelper.lerp(tickDelta, entity.prevPitch, entity.getPitch());
        float age = entity.age + tickDelta;

        float runBob = Math.abs(MathHelper.sin(limbPos * 0.6662f)) * 0.07f * limbSpeed;
        float swayRoll = MathHelper.cos(limbPos * 0.6662f) * 5.0f * limbSpeed;
        matrices.translate(0.0f, runBob, 0.0f);
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(swayRoll));

        RenderSystem.enableDepthTest();
        RenderSystem.disableCull();

        ShaderProgram shader = ModShaders.getActiveModelShader();
        RenderSystem.setShader(() -> shader);
        RenderSystem.setShaderTexture(0, TEXTURE);
        Matrix4f proj = RenderSystem.getProjectionMatrix();

        // Высота таза (бедро 0.41 + голень 0.42 = 0.83м — чуть выше и поджарее)
        float hipY = 0.83f;

        // === 1. ТАЗ ===
        matrices.push();
        matrices.translate(0.0f, hipY, 0.0f);
        drawVbo(pelvisVbo, matrices, proj, shader);

        // === 2. ГРУДНАЯ КЛЕТКА ===
        matrices.push();
        matrices.translate(0.0f, 0.36f, 0.0f);
        float hunchPitch = 18.0f + limbSpeed * 20.0f + MathHelper.sin(age * 0.12f) * 2.5f;
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(hunchPitch));
        drawVbo(chestVbo, matrices, proj, shader);

        // === 3. ГОЛОВА ===
        matrices.push();
        matrices.translate(0.0f, 0.42f, 0.05f);
        float headTiltZ = 13.0f + MathHelper.sin(age * 0.17f) * 4.5f;
        float headYawTwitch = MathHelper.cos(age * 0.13f) * 7.0f;
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(headPitch - hunchPitch * 0.55f));
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(headYawTwitch));
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(headTiltZ));
        drawVbo(headVbo, matrices, proj, shader);
        matrices.pop();

        // === 4. ЛЕВАЯ РУКА ===
        float armSwing = MathHelper.cos(limbPos * 0.6662f + (float) Math.PI) * 56.0f * limbSpeed;
        float attackSwing = (swingProgress > 0.0f)
                ? MathHelper.sin(MathHelper.sqrt(swingProgress) * (float) Math.PI) * 90.0f
                : 0.0f;

        matrices.push();
        matrices.translate(0.22f, 0.39f, 0.02f);
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-32.0f + armSwing - attackSwing));
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(-7.0f));
        drawVbo(leftUpperArmVbo, matrices, proj, shader);

        matrices.translate(0.0f, -0.39f, 0.008f);
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-36.0f - Math.abs(armSwing) * 0.35f - attackSwing * 0.3f));
        drawVbo(leftForearmVbo, matrices, proj, shader);
        matrices.pop();

        // === 5. ПРАВАЯ РУКА ===
        matrices.push();
        matrices.translate(-0.22f, 0.39f, 0.02f);
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-38.0f - armSwing - attackSwing * 1.1f));
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(8.0f));
        drawVbo(rightUpperArmVbo, matrices, proj, shader);

        matrices.translate(0.0f, -0.39f, 0.008f);
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-42.0f - Math.abs(armSwing) * 0.35f - attackSwing * 0.25f));
        drawVbo(rightForearmVbo, matrices, proj, shader);
        matrices.pop();

        matrices.pop(); // конец грудной клетки
        matrices.pop(); // конец таза

        // === 6. ЛЕВАЯ НОГА ===
        float leftThighPitch = MathHelper.cos(limbPos * 0.6662f) * 60.0f * limbSpeed;
        float leftKneeBend = Math.max(0.0f, MathHelper.sin(limbPos * 0.6662f)) * 66.0f * limbSpeed;

        matrices.push();
        matrices.translate(0.088f, hipY, 0.0f);
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(leftThighPitch));
        drawVbo(leftThighVbo, matrices, proj, shader);

        matrices.translate(0.0f, -0.40f, 0.006f);
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(leftKneeBend));
        drawVbo(leftShinVbo, matrices, proj, shader);
        matrices.pop();

        // === 7. ПРАВАЯ НОГА ===
        float rightThighPitch = MathHelper.cos(limbPos * 0.6662f + (float) Math.PI) * 60.0f * limbSpeed;
        float rightKneeBend = Math.max(0.0f, MathHelper.sin(limbPos * 0.6662f + (float) Math.PI)) * 66.0f * limbSpeed;

        matrices.push();
        matrices.translate(-0.088f, hipY, 0.0f);
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(rightThighPitch));
        drawVbo(rightThighVbo, matrices, proj, shader);

        matrices.translate(0.0f, -0.40f, 0.006f);
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(rightKneeBend));
        drawVbo(rightShinVbo, matrices, proj, shader);
        matrices.pop();

        RenderSystem.enableCull();
        matrices.pop();

        super.render(entity, yaw, tickDelta, matrices, vertexConsumers, light);
    }

    private static void drawVbo(VertexBuffer vbo, MatrixStack matrices, Matrix4f proj, ShaderProgram shader) {
        if (vbo == null) return;
        vbo.bind();
        vbo.draw(matrices.peek().getPositionMatrix(), proj, shader);
        VertexBuffer.unbind();
    }

    /**
     * Строит гладкую многогранную органическую часть тела по нескольким вертикальным ярусам (rings)
     * с плавным наложением стандартной Minecraft 2:1 (64x32) UV-развёртки вокруг всей окружности.
     */
    private static VertexBuffer buildOrganicLimb(
            float[] yLevels, float[] rxLevels, float[] rzLevels, float[] zOffsetLevels,
            int sides, int texU, int texV, int w, int h, int d, boolean mirrorU) {

        List<float[]> verts = new ArrayList<>();
        int rings = yLevels.length;

        float invW = 1.0f / 64.0f;
        float invH = 1.0f / 32.0f;

        // Горизонтальный диапазон UV боковых поверхностей развёртки: от texU до texU + 2*d + 2*w
        float uStart = texU * invW;
        float uSpan = (2.0f * d + 2.0f * w) * invW;

        // Вертикальный диапазон UV: от texV + d (верх) до texV + d + h (низ)
        float vTop = (texV + d) * invH;
        float vBot = (texV + d + h) * invH;

        float yFirst = yLevels[0];
        float yLast = yLevels[rings - 1];
        float yTotal = Math.abs(yLast - yFirst);
        if (yTotal < 1e-5f) yTotal = 1.0f;

        // Предвычисляем точки колец и гладкие радиальные нормали
        Vec3d[][] ringPts = new Vec3d[rings][sides + 1];
        Vec3d[][] ringNorms = new Vec3d[rings][sides + 1];
        float[] ringV = new float[rings];

        for (int r = 0; r < rings; r++) {
            float t = Math.abs(yLevels[r] - yFirst) / yTotal;
            // Если ярусы идут сверху вниз (yLast < yFirst), t=0 это верх (vTop), t=1 это низ (vBot)
            // Если ярусы идут снизу вверх (yLast > yFirst), t=0 это низ (vBot), t=1 это верх (vTop)
            ringV[r] = (yLast < yFirst)
                    ? MathHelper.lerp(t, vTop, vBot)
                    : MathHelper.lerp(t, vBot, vTop);

            for (int s = 0; s <= sides; s++) {
                // Угол: 0 = правый бок (-X), PI/2 = лицо (+Z), PI = левый бок (+X), 3PI/2 = спина (-Z)
                double angle = (2.0 * Math.PI * s) / sides;
                float cos = (float) Math.cos(angle);
                float sin = (float) Math.sin(angle);

                float px = -cos * rxLevels[r];
                float pz = sin * rzLevels[r] + zOffsetLevels[r];
                ringPts[r][s] = new Vec3d(px, yLevels[r], pz);

                Vec3d n = new Vec3d(-cos / Math.max(0.01f, rxLevels[r]), 0.0, sin / Math.max(0.01f, rzLevels[r])).normalize();
                ringNorms[r][s] = n;
            }
        }

        // Боковые сегменты между соседними ярусами
        for (int r = 0; r < rings - 1; r++) {
            for (int s = 0; s < sides; s++) {
                float u0 = uStart + ((float) s / sides) * uSpan;
                float u1 = uStart + ((float) (s + 1) / sides) * uSpan;
                if (mirrorU) {
                    u0 = uStart + (1.0f - (float) s / sides) * uSpan;
                    u1 = uStart + (1.0f - (float) (s + 1) / sides) * uSpan;
                }

                Vec3d p00 = ringPts[r][s];
                Vec3d p10 = ringPts[r][s + 1];
                Vec3d p11 = ringPts[r + 1][s + 1];
                Vec3d p01 = ringPts[r + 1][s];

                Vec3d n00 = ringNorms[r][s];
                Vec3d n10 = ringNorms[r][s + 1];
                Vec3d n11 = ringNorms[r + 1][s + 1];
                Vec3d n01 = ringNorms[r + 1][s];

                float v0 = ringV[r];
                float v1 = ringV[r + 1];

                // Лёгкое затенение спины и боков для объёма
                int shade = 225;

                addVert(verts, p00, u0, v0, n00, shade);
                addVert(verts, p10, u1, v0, n10, shade);
                addVert(verts, p11, u1, v1, n11, shade);

                addVert(verts, p00, u0, v0, n00, shade);
                addVert(verts, p11, u1, v1, n11, shade);
                addVert(verts, p01, u0, v1, n01, shade);
            }
        }

        // Крышки (Caps) сверху и снизу
        buildCap(verts, ringPts[0], yLevels[0], zOffsetLevels[0], rxLevels[0], rzLevels[0],
                (texU + d) * invW, texV * invH, (texU + d + w) * invW, (texV + d) * invH,
                yLast > yFirst ? -1.0f : 1.0f, 210);

        int lastIdx = rings - 1;
        buildCap(verts, ringPts[lastIdx], yLevels[lastIdx], zOffsetLevels[lastIdx], rxLevels[lastIdx], rzLevels[lastIdx],
                (texU + d + w) * invW, texV * invH, (texU + d + 2 * w) * invW, (texV + d) * invH,
                yLast > yFirst ? 1.0f : -1.0f, 175);

        VertexBuffer vbo = new VertexBuffer(VertexBuffer.Usage.STATIC);
        BufferBuilder buf = Tessellator.getInstance().getBuffer();
        buf.begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_TEXTURE_COLOR_NORMAL);
        for (float[] v : verts) {
            buf.vertex(v[0], v[1], v[2])
                    .texture(v[3], v[4])
                    .color((int) v[8], (int) v[8], (int) v[8], 255)
                    .normal(v[5], v[6], v[7])
                    .next();
        }
        vbo.bind();
        vbo.upload(buf.end());
        VertexBuffer.unbind();
        return vbo;
    }

    private static void buildCap(List<float[]> verts, Vec3d[] ring, float y, float zOff, float rx, float rz,
                                 float uMin, float vMin, float uMax, float vMax, float ny, int shade) {
        Vec3d center = new Vec3d(0.0, y, zOff);
        Vec3d norm = new Vec3d(0.0, ny, 0.0);
        float uCenter = (uMin + uMax) * 0.5f;
        float vCenter = (vMin + vMax) * 0.5f;

        int sides = ring.length - 1;
        for (int s = 0; s < sides; s++) {
            Vec3d p0 = ring[s];
            Vec3d p1 = ring[s + 1];

            float u0 = uCenter + (float) (p0.x / Math.max(0.01f, rx)) * (uMax - uMin) * 0.5f;
            float v0 = vCenter + (float) ((p0.z - zOff) / Math.max(0.01f, rz)) * (vMax - vMin) * 0.5f;

            float u1 = uCenter + (float) (p1.x / Math.max(0.01f, rx)) * (uMax - uMin) * 0.5f;
            float v1 = vCenter + (float) ((p1.z - zOff) / Math.max(0.01f, rz)) * (vMax - vMin) * 0.5f;

            addVert(verts, center, uCenter, vCenter, norm, shade);
            addVert(verts, p0, u0, v0, norm, shade);
            addVert(verts, p1, u1, v1, norm, shade);
        }
    }

    private static void addVert(List<float[]> verts, Vec3d p, float u, float v, Vec3d n, int shade) {
        verts.add(new float[]{
                (float) p.x, (float) p.y, (float) p.z,
                u, v,
                (float) n.x, (float) n.y, (float) n.z,
                shade
        });
    }
}