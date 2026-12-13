package com.example.cscraft.client.horror;

import com.example.cscraft.client.ModShaders;
import com.example.cscraft.client.collision.MapCollision;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.VertexBuffer;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.*;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

import java.util.*;

public class FinalForestCutsceneManager {

    public static final double FINAL_Y = 900.0;
    public static final Identifier TEX_YOU = new Identifier("cscraft", "textures/horror/you.png");
    public static final Identifier TEX_BONUS = new Identifier("cscraft", "textures/gui/novella/bonus.png");

    private static final Identifier TEX_GRASS = new Identifier("minecraft", "textures/block/grass_block_top.png");
    private static final Identifier TEX_LOG = new Identifier("minecraft", "textures/block/oak_log.png");
    private static final Identifier TEX_LEAVES = new Identifier("minecraft", "textures/block/oak_leaves.png");
    private static final Identifier TEX_PLANKS = new Identifier("minecraft", "textures/block/oak_planks.png");
    private static final Identifier TEX_SPRUCE = new Identifier("minecraft", "textures/block/spruce_planks.png");
    private static final Identifier TEX_DARK = new Identifier("minecraft", "textures/block/blackstone.png");
    private static final Identifier TEX_SCREEN = new Identifier("minecraft", "textures/block/cyan_terracotta.png");

    public static final Vec3d HOUSE_ORIGIN = new Vec3d(0.0, FINAL_Y, -18.0);
    public static final Vec3d PC_POS = new Vec3d(2.5, FINAL_Y + 5.15, -21.0);
    public static final Vec3d STAIR_BOTTOM = new Vec3d(-3.2, FINAL_Y + 0.75, -14.5);
    public static final Vec3d STAIR_TOP = new Vec3d(-3.2, FINAL_Y + 4.1, -20.5);

    public static boolean active = false;
    public static boolean cutsceneStarted = false;
    public static int cutsceneTicks = 0;
    private static boolean bonusOpened = false;

    private static boolean built = false;
    private static final Map<Identifier, VertexBuffer> meshByTex = new LinkedHashMap<>();
    private static final List<MapCollision.Triangle> tris = new ArrayList<>();

    public static void enter(MinecraftClient client) {
        active = true;
        cutsceneStarted = false;
        cutsceneTicks = 0;
        bonusOpened = false;
        HorrorWorldManager.hoveredDoor = null;
        stopAudio(client);
        buildMeshes();
        MapCollision.setWorldTriangles(tris);

        if (client == null) return;

        double tx = 0.0;
        double ty = FINAL_Y + 0.55;
        double tz = 10.0;
        float tyaw = 180.0f;
        float tpitch = 0.0f;

        if (client.player != null) {
            client.player.setPosition(tx, ty, tz);
            client.player.setYaw(tyaw);
            client.player.setPitch(tpitch);
            client.player.setVelocity(0.0, 0.0, 0.0);
            client.player.fallDistance = 0.0f;
        }

        var server = client.getServer();
        if (server != null && client.player != null) {
            var uuid = client.player.getUuid();
            server.execute(() -> {
                var sp = server.getPlayerManager().getPlayer(uuid);
                if (sp != null) {
                    sp.fallDistance = 0.0f;
                    sp.setVelocity(0.0, 0.0, 0.0);
                    sp.teleport(sp.getServerWorld(), tx, ty, tz, tyaw, tpitch);
                }
            });
        }
    }

    public static void reset() {
        active = false;
        cutsceneStarted = false;
        cutsceneTicks = 0;
        bonusOpened = false;
        HorrorWorldManager.hoveredDoor = null;
    }

    private static void stopAudio(MinecraftClient client) {
        if (client == null) return;
        var sm = client.getSoundManager();
        sm.stopSounds(null, SoundCategory.MUSIC);
        sm.stopSounds(null, SoundCategory.RECORDS);
        sm.stopSounds(null, SoundCategory.AMBIENT);
        sm.stopAll();
    }

    private static void buildMeshes() {
        if (built) return;
        built = true;
        tris.clear();

        Map<Identifier, List<float[]>> rawVerts = new LinkedHashMap<>();
        rawVerts.put(TEX_GRASS, new ArrayList<>());
        rawVerts.put(TEX_LOG, new ArrayList<>());
        rawVerts.put(TEX_LEAVES, new ArrayList<>());
        rawVerts.put(TEX_PLANKS, new ArrayList<>());
        rawVerts.put(TEX_SPRUCE, new ArrayList<>());
        rawVerts.put(TEX_DARK, new ArrayList<>());
        rawVerts.put(TEX_SCREEN, new ArrayList<>());

        Random rng = new Random(9001904L);

        for (int gx = -24; gx <= 24; gx++) {
            for (int gz = -24; gz <= 24; gz++) {
                double wx = gx * 2.0;
                double wz = gz * 2.0;
                addBox(rawVerts.get(TEX_GRASS), wx, FINAL_Y - 0.5, wz, 2.0, 1.0, 2.0, 58, 96, 52);

                boolean clearPath = (Math.abs(wx) < 4.0 && wz > -24 && wz < 14)
                        || (Math.hypot(wx - HOUSE_ORIGIN.x, wz - HOUSE_ORIGIN.z) < 10.5);
                if (!clearPath && rng.nextFloat() < 0.14f) {
                    int trunkH = 3;
                    for (int t = 1; t <= trunkH; t++) {
                        addBox(rawVerts.get(TEX_LOG), wx, FINAL_Y + (t - 0.5) * 1.2, wz, 1.0, 1.2, 1.0, 110, 92, 74);
                    }
                    double crownY = FINAL_Y + trunkH * 1.2 + 1.2;
                    addBox(rawVerts.get(TEX_LEAVES), wx, crownY, wz, 3.0, 2.4, 3.0, 44, 82, 42);
                }
            }
        }

        double hx = HOUSE_ORIGIN.x;
        double hy = FINAL_Y;
        double hz = HOUSE_ORIGIN.z;
        int halfW = 6;
        double floor1Bottom = hy + 0.06;
        double floor1H = 0.36;
        double floor1Top = floor1Bottom + floor1H;
        double wallH = 3.6;
        double floor2Bottom = floor1Top + wallH;
        double floor2H = 0.4;
        double floor2Top = floor2Bottom + floor2H;

        for (int x = -halfW; x <= halfW; x++) {
            for (int z = -halfW; z <= halfW; z++) {
                boolean border = Math.abs(x) == halfW || Math.abs(z) == halfW;
                if (border) {
                    addBox(rawVerts.get(TEX_DARK), hx + x, hy - 0.08, hz + z, 1.0, 0.22, 1.0, 95, 95, 105);
                }
                addBox(rawVerts.get(TEX_PLANKS), hx + x, floor1Bottom + floor1H * 0.5, hz + z, 1.0, floor1H, 1.0, 235, 215, 175);

                boolean stairHole = (x >= -5 && x <= -2 && z >= -3 && z <= 3);
                if (!stairHole) {
                    addBox(rawVerts.get(TEX_PLANKS), hx + x, floor2Bottom + floor2H * 0.5, hz + z, 1.0, floor2H, 1.0, 215, 195, 160);
                }
            }
        }

        for (int x = -halfW; x <= halfW; x++) {
            addBox(rawVerts.get(TEX_SPRUCE), hx + x, floor1Top + wallH * 0.5, hz - halfW, 1.0, wallH, 1.0, 130, 105, 85);
            addBox(rawVerts.get(TEX_SPRUCE), hx + x, floor2Top + wallH * 0.5, hz - halfW, 1.0, wallH, 1.0, 120, 96, 78);

            addBox(rawVerts.get(TEX_SPRUCE), hx + x, floor2Top + wallH * 0.5, hz + halfW, 1.0, wallH, 1.0, 120, 96, 78);
            if (Math.abs(x) > 1) {
                addBox(rawVerts.get(TEX_SPRUCE), hx + x, floor1Top + wallH * 0.5, hz + halfW, 1.0, wallH, 1.0, 130, 105, 85);
            } else {
                double lintelH = 1.2;
                addBox(rawVerts.get(TEX_SPRUCE), hx + x, floor1Top + wallH - lintelH * 0.5, hz + halfW, 1.0, lintelH, 1.0, 130, 105, 85);
            }
        }

        for (int z = -halfW + 1; z <= halfW - 1; z++) {
            addBox(rawVerts.get(TEX_SPRUCE), hx - halfW, floor1Top + wallH * 0.5, hz + z, 1.0, wallH, 1.0, 130, 105, 85);
            addBox(rawVerts.get(TEX_SPRUCE), hx - halfW, floor2Top + wallH * 0.5, hz + z, 1.0, wallH, 1.0, 120, 96, 78);

            addBox(rawVerts.get(TEX_SPRUCE), hx + halfW, floor1Top + wallH * 0.5, hz + z, 1.0, wallH, 1.0, 130, 105, 85);
            addBox(rawVerts.get(TEX_SPRUCE), hx + halfW, floor2Top + wallH * 0.5, hz + z, 1.0, wallH, 1.0, 120, 96, 78);
        }

        int steps = 12;
        for (int i = 0; i < steps; i++) {
            double frac = i / (double) (steps - 1);
            double sy = floor1Top + 0.25 + frac * (wallH - 0.15);
            double sz = hz + 3.5 - frac * 6.0;
            addBox(rawVerts.get(TEX_PLANKS), hx - 3.2, sy, sz, 2.2, 0.45, 0.85, 245, 225, 185);
        }

        double deskY = floor2Top + 0.4;
        addBox(rawVerts.get(TEX_PLANKS), PC_POS.x, deskY, PC_POS.z, 1.8, 0.8, 1.0, 235, 215, 175);
        double monBaseY = deskY + 0.4;
        addBox(rawVerts.get(TEX_DARK), PC_POS.x, monBaseY + 0.04, PC_POS.z, 0.36, 0.08, 0.28, 175, 175, 185);
        addBox(rawVerts.get(TEX_DARK), PC_POS.x, monBaseY + 0.22, PC_POS.z, 0.12, 0.30, 0.10, 175, 175, 185);
        addBox(rawVerts.get(TEX_DARK), PC_POS.x, monBaseY + 0.62, PC_POS.z, 0.96, 0.62, 0.12, 190, 190, 200);
        addBox(rawVerts.get(TEX_SCREEN), PC_POS.x, monBaseY + 0.62, PC_POS.z + 0.065, 0.84, 0.52, 0.02, 210, 240, 235);

        for (var entry : rawVerts.entrySet()) {
            List<float[]> list = entry.getValue();
            if (list.isEmpty()) continue;
            VertexBuffer vbo = new VertexBuffer(VertexBuffer.Usage.STATIC);
            BufferBuilder buf = Tessellator.getInstance().getBuffer();
            buf.begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_TEXTURE_COLOR_NORMAL);
            for (float[] v : list) {
                buf.vertex(v[0], v[1], v[2])
                        .texture(v[3], v[4])
                        .color((int) v[5], (int) v[6], (int) v[7], 255)
                        .normal(v[8], v[9], v[10])
                        .next();
            }
            vbo.bind();
            vbo.upload(buf.end());
            VertexBuffer.unbind();
            meshByTex.put(entry.getKey(), vbo);
        }
    }

    private static void addBox(List<float[]> out, double cx, double cy, double cz,
                               double sx, double sy, double sz, int r, int g, int b) {
        double x0 = cx - sx * 0.5, x1 = cx + sx * 0.5;
        double y0 = cy - sy * 0.5, y1 = cy + sy * 0.5;
        double z0 = cz - sz * 0.5, z1 = cz + sz * 0.5;

        Vec3d p000 = new Vec3d(x0, y0, z0), p001 = new Vec3d(x0, y0, z1);
        Vec3d p010 = new Vec3d(x0, y1, z0), p011 = new Vec3d(x0, y1, z1);
        Vec3d p100 = new Vec3d(x1, y0, z0), p101 = new Vec3d(x1, y0, z1);
        Vec3d p110 = new Vec3d(x1, y1, z0), p111 = new Vec3d(x1, y1, z1);

        addQuad(out, p011, p111, p110, p010, 0, 1, 0, r, g, b);
        addQuad(out, p000, p100, p101, p001, 0, -1, 0, r, g, b);
        addQuad(out, p001, p101, p111, p011, 0, 0, 1, r, g, b);
        addQuad(out, p100, p000, p010, p110, 0, 0, -1, r, g, b);
        addQuad(out, p101, p100, p110, p111, 1, 0, 0, r, g, b);
        addQuad(out, p000, p001, p011, p010, -1, 0, 0, r, g, b);

        tris.add(new MapCollision.Triangle(p010, p011, p111));
        tris.add(new MapCollision.Triangle(p010, p111, p110));
        tris.add(new MapCollision.Triangle(p001, p011, p111));
        tris.add(new MapCollision.Triangle(p001, p111, p101));
        tris.add(new MapCollision.Triangle(p100, p110, p111));
        tris.add(new MapCollision.Triangle(p100, p111, p101));
        tris.add(new MapCollision.Triangle(p000, p010, p011));
        tris.add(new MapCollision.Triangle(p000, p011, p001));
    }

    private static void addQuad(List<float[]> out, Vec3d a, Vec3d b, Vec3d c, Vec3d d,
                                float nx, float ny, float nz, int r, int g, int bCol) {
        out.add(new float[]{(float) a.x, (float) a.y, (float) a.z, 0f, 0f, r, g, bCol, nx, ny, nz});
        out.add(new float[]{(float) b.x, (float) b.y, (float) b.z, 1f, 0f, r, g, bCol, nx, ny, nz});
        out.add(new float[]{(float) c.x, (float) c.y, (float) c.z, 1f, 1f, r, g, bCol, nx, ny, nz});

        out.add(new float[]{(float) a.x, (float) a.y, (float) a.z, 0f, 0f, r, g, bCol, nx, ny, nz});
        out.add(new float[]{(float) c.x, (float) c.y, (float) c.z, 1f, 1f, r, g, bCol, nx, ny, nz});
        out.add(new float[]{(float) d.x, (float) d.y, (float) d.z, 0f, 1f, r, g, bCol, nx, ny, nz});
    }

    public static void tick(MinecraftClient client, boolean interactPressed) {
        if (!active || client.player == null) return;
        ClientPlayerEntity player = client.player;

        if (!cutsceneStarted) {
            Box pcBox = new Box(PC_POS.x - 0.9, PC_POS.y - 0.8, PC_POS.z - 0.9, PC_POS.x + 0.9, PC_POS.y + 0.9, PC_POS.z + 0.9);
            Vec3d eye = player.getCameraPosVec(1.0f);
            Vec3d end = eye.add(player.getRotationVec(1.0f).multiply(4.2));
            boolean aimed = pcBox.raycast(eye, end).isPresent() || player.getPos().squaredDistanceTo(PC_POS) <= 9.0;
            HorrorWorldManager.hoveredDoor = aimed ? new HorrorWorldManager.DoorTrigger(pcBox, true, Vec3d.ZERO, 0f) : null;

            if (aimed && interactPressed) {
                HorrorWorldManager.hoveredDoor = null;
                cutsceneStarted = true;
                cutsceneTicks = 0;
                player.playSound(SoundEvents.BLOCK_WOOD_BREAK, SoundCategory.BLOCKS, 1.2f, 0.72f);
                player.sendMessage(Text.literal("§7..."), true);
            }
            return;
        }

        HorrorWorldManager.hoveredDoor = null;
        cutsceneTicks++;

        player.setVelocity(0.0, Math.min(0.0, player.getVelocity().y), 0.0);
        double lookX = STAIR_BOTTOM.x - player.getX();
        double lookZ = STAIR_BOTTOM.z - player.getZ();
        float targetYaw = (float) Math.toDegrees(Math.atan2(-lookX, lookZ)) + 24.0f;
        float curYaw = player.getYaw();
        float deltaYaw = MathHelper.wrapDegrees(targetYaw - curYaw);
        float turnFactor = MathHelper.clamp(cutsceneTicks / 12.0f, 0.15f, 1.0f);
        player.setYaw(curYaw + deltaYaw * turnFactor);
        player.setPitch(9.0f + (float) Math.sin(cutsceneTicks * 0.8) * 1.2f);

        if (cutsceneTicks == 18) {
            player.playSound(SoundEvents.BLOCK_WOOD_STEP, SoundCategory.BLOCKS, 1.0f, 0.65f);
        } else if (cutsceneTicks == 34) {
            player.playSound(SoundEvents.BLOCK_WOOD_STEP, SoundCategory.BLOCKS, 1.1f, 0.6f);
        }

        if (!bonusOpened && cutsceneTicks >= 100) {
            bonusOpened = true;
            stopAudio(client);
            client.setScreen(new BonusScreen());
        }
    }

    public static void render(MatrixStack matrices, Vec3d cam, Matrix4f proj, boolean flashlightOn, float tickDelta) {
        if (!active) return;

        if (ModShaders.csModelShader != null) {
            RenderSystem.setShader(ModShaders::getActiveModelShader);
            var uFlash = ModShaders.csModelShader.getUniform("FlashlightOn");
            if (uFlash != null) uFlash.set(flashlightOn ? 1.0f : 0.0f);
            var uFog = ModShaders.csModelShader.getUniform("FogEnd");
            if (uFog != null) uFog.set(28.0f);
            var uAmb = ModShaders.csModelShader.getUniform("AmbientLevel");
            if (uAmb != null) uAmb.set(0.022f);
        } else {
            RenderSystem.setShader(GameRenderer::getPositionTexColorNormalProgram);
        }

        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.disableCull();

        matrices.push();
        matrices.translate(-cam.x, -cam.y, -cam.z);
        Matrix4f worldMat = matrices.peek().getPositionMatrix();

        for (var entry : meshByTex.entrySet()) {
            RenderSystem.setShaderTexture(0, entry.getKey());
            entry.getValue().bind();
            entry.getValue().draw(worldMat, proj, RenderSystem.getShader());
            VertexBuffer.unbind();
        }
        matrices.pop();

        if (cutsceneStarted && cutsceneTicks >= 25) {
            float prog = MathHelper.clamp((cutsceneTicks - 25 + tickDelta) / 85.0f, 0.0f, 1.0f);
            double mx = MathHelper.lerp(prog, STAIR_BOTTOM.x, STAIR_TOP.x);
            double my = MathHelper.lerp(prog, STAIR_BOTTOM.y, STAIR_TOP.y);
            double mz = MathHelper.lerp(prog, STAIR_BOTTOM.z, STAIR_TOP.z);
            float jitterX = (float) Math.sin((cutsceneTicks + tickDelta) * 1.9) * 0.05f;

            renderYouSprite(matrices, cam, mx + jitterX, my, mz, 1.5f, 2.9f);
        }

        RenderSystem.enableCull();
    }

    private static void renderYouSprite(MatrixStack matrices, Vec3d cam,
                                        double x, double y, double z, float width, float height) {
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionTexColorNormalProgram);
        RenderSystem.setShaderTexture(0, TEX_YOU);

        matrices.push();
        matrices.translate(x - cam.x, y - cam.y, z - cam.z);
        double toCamYaw = Math.atan2(cam.x - x, cam.z - z);
        matrices.multiply(RotationAxis.POSITIVE_Y.rotation((float) toCamYaw));

        Matrix4f mat = matrices.peek().getPositionMatrix();
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_TEXTURE_COLOR_NORMAL);

        float hw = width * 0.5f;
        buf.vertex(mat, -hw, 0.0f, 0.0f).texture(0f, 1f).color(255, 255, 255, 255).normal(0, 0, 1).next();
        buf.vertex(mat, hw, 0.0f, 0.0f).texture(1f, 1f).color(255, 255, 255, 255).normal(0, 0, 1).next();
        buf.vertex(mat, hw, height, 0.0f).texture(1f, 0f).color(255, 255, 255, 255).normal(0, 0, 1).next();

        buf.vertex(mat, -hw, 0.0f, 0.0f).texture(0f, 1f).color(255, 255, 255, 255).normal(0, 0, 1).next();
        buf.vertex(mat, hw, height, 0.0f).texture(1f, 0f).color(255, 255, 255, 255).normal(0, 0, 1).next();
        buf.vertex(mat, -hw, height, 0.0f).texture(0f, 0f).color(255, 255, 255, 255).normal(0, 0, 1).next();

        tess.draw();
        matrices.pop();
        RenderSystem.disableBlend();
    }
}