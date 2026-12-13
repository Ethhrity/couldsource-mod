package com.example.cscraft.client.horror;

import com.example.cscraft.client.ModShaders;
import com.example.cscraft.client.collision.MapCollision;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gl.VertexBuffer;
import net.minecraft.client.render.*;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

import java.util.*;

public class SnowForestManager {

    public static final double FOREST_Y = 500.0;
    private static final int CHUNK_SIZE = 48;
    private static final int VIEW_RADIUS = 2;
    private static final int SNOW_GRID = 48;
    private static final double CULL_DIST_SQ = 34.0 * 34.0;

    private static final Identifier TEX_SNOW  = new Identifier("cscraft", "textures/horror/snow.png");
    private static final Identifier TEX_ROAD  = new Identifier("cscraft", "textures/horror/asf1.png");
    private static final Identifier TEX_WOOD  = new Identifier("cscraft", "textures/horror/depth_wall.png");
    private static final Identifier TEX_FLOOR = new Identifier("cscraft", "textures/horror/depth_floor.png");
    private static final Identifier TEX_GLASS = new Identifier("cscraft", "textures/horror/depth_window.png");
    private static final Identifier TEX_DOOR  = new Identifier("cscraft", "textures/horror/pod_door.png");

    private static final int SNOW_COUNT = 1000;
    private static final float[] snowX = new float[SNOW_COUNT];
    private static final float[] snowY = new float[SNOW_COUNT];
    private static final float[] snowZ = new float[SNOW_COUNT];
    private static final float[] snowSpeed = new float[SNOW_COUNT];
    private static final float[] snowPhase = new float[SNOW_COUNT];
    private static boolean snowInitialized = false;

    public static class ForestProp {
        public final HorrorModelPool.ModelTemplate template;
        public final double x, y, z;
        public final float yawDegrees;
        public final float pitchDegrees;
        public final float rollDegrees;
        public final float scale;
        public final Box worldBounds;
        public final boolean isTree;
        public final boolean hasCollision;

        public ForestProp(HorrorModelPool.ModelTemplate template, double x, double y, double z,
                          float yawDegrees, float pitchDegrees, float rollDegrees, float scale,
                          Box worldBounds, boolean isTree, boolean hasCollision) {
            this.template = template;
            this.x = x;
            this.y = y;
            this.z = z;
            this.yawDegrees = yawDegrees;
            this.pitchDegrees = pitchDegrees;
            this.rollDegrees = rollDegrees;
            this.scale = scale;
            this.worldBounds = worldBounds;
            this.isTree = isTree;
            this.hasCollision = hasCollision;
        }
    }

    public static class ForestCell {
        public final int gx, gz;
        public final List<ForestProp> props = new ArrayList<>();
        public final List<MapCollision.Triangle> staticTris = new ArrayList<>();
        public Box anomalyBounds;
        public VertexBuffer snowVbo;
        public VertexBuffer roadVbo;
        public VertexBuffer structWoodVbo;
        public VertexBuffer structFloorVbo;
        public VertexBuffer structGlassVbo;
        public VertexBuffer structDoorVbo;
        public VertexBuffer anomalyVbo;

        public ForestCell(int gx, int gz) {
            this.gx = gx;
            this.gz = gz;
        }

        public void dispose() {
            closeSafe(snowVbo);
            closeSafe(roadVbo);
            closeSafe(structWoodVbo);
            closeSafe(structFloorVbo);
            closeSafe(structGlassVbo);
            closeSafe(structDoorVbo);
            closeSafe(anomalyVbo);
            snowVbo = null;
            roadVbo = null;
            structWoodVbo = null;
            structFloorVbo = null;
            structGlassVbo = null;
            structDoorVbo = null;
            anomalyVbo = null;
        }

        private static void closeSafe(VertexBuffer vbo) {
            if (vbo != null) {
                try { vbo.close(); } catch (Exception ignored) {}
            }
        }
    }

    private static class QuadBuilder {
        final List<float[]> verts = new ArrayList<>();
        final List<MapCollision.Triangle> tris = new ArrayList<>();

        void addQuad(Vec3d p0, Vec3d p1, Vec3d p2, Vec3d p3, float u0, float v0, float u1, float v1,
                     int r, int g, int b, boolean solid) {
            Vec3d edge1 = p1.subtract(p0);
            Vec3d edge2 = p2.subtract(p0);
            Vec3d n = edge1.crossProduct(edge2);
            double len = n.length();
            n = len > 1e-6 ? n.multiply(1.0 / len) : new Vec3d(0, 1, 0);
            float nx = (float) n.x, ny = (float) n.y, nz = (float) n.z;

            addVert(p0, u0, v1, nx, ny, nz, r, g, b);
            addVert(p1, u1, v1, nx, ny, nz, r, g, b);
            addVert(p2, u1, v0, nx, ny, nz, r, g, b);

            addVert(p0, u0, v1, nx, ny, nz, r, g, b);
            addVert(p2, u1, v0, nx, ny, nz, r, g, b);
            addVert(p3, u0, v0, nx, ny, nz, r, g, b);

            if (solid) {
                tris.add(new MapCollision.Triangle(p0, p1, p2));
                tris.add(new MapCollision.Triangle(p0, p2, p3));
            }
        }

        void addBox(double x0, double y0, double z0, double x1, double y1, double z1,
                    float uScale, float vScale, int r, int g, int b, boolean solid) {
            double minX = Math.min(x0, x1), maxX = Math.max(x0, x1);
            double minY = Math.min(y0, y1), maxY = Math.max(y0, y1);
            double minZ = Math.min(z0, z1), maxZ = Math.max(z0, z1);

            float dx = (float) (maxX - minX) * uScale;
            float dy = (float) (maxY - minY) * vScale;
            float dz = (float) (maxZ - minZ) * uScale;

            addQuad(new Vec3d(minX, minY, maxZ), new Vec3d(maxX, minY, maxZ), new Vec3d(maxX, maxY, maxZ), new Vec3d(minX, maxY, maxZ), 0, 0, dx, dy, r, g, b, solid);
            addQuad(new Vec3d(maxX, minY, minZ), new Vec3d(minX, minY, minZ), new Vec3d(minX, maxY, minZ), new Vec3d(maxX, maxY, minZ), 0, 0, dx, dy, r, g, b, solid);
            addQuad(new Vec3d(minX, minY, minZ), new Vec3d(minX, minY, maxZ), new Vec3d(minX, maxY, maxZ), new Vec3d(minX, maxY, minZ), 0, 0, dz, dy, (int)(r * 0.9), (int)(g * 0.9), (int)(b * 0.9), solid);
            addQuad(new Vec3d(maxX, minY, maxZ), new Vec3d(maxX, minY, minZ), new Vec3d(maxX, maxY, minZ), new Vec3d(maxX, maxY, maxZ), 0, 0, dz, dy, (int)(r * 0.9), (int)(g * 0.9), (int)(b * 0.9), solid);
            addQuad(new Vec3d(minX, maxY, maxZ), new Vec3d(maxX, maxY, maxZ), new Vec3d(maxX, maxY, minZ), new Vec3d(minX, maxY, minZ), 0, 0, dx, dz, Math.min(255, (int)(r * 1.08)), Math.min(255, (int)(g * 1.08)), Math.min(255, (int)(b * 1.08)), solid);
            addQuad(new Vec3d(minX, minY, minZ), new Vec3d(maxX, minY, minZ), new Vec3d(maxX, minY, maxZ), new Vec3d(minX, minY, maxZ), 0, 0, dx, dz, (int)(r * 0.75), (int)(g * 0.75), (int)(b * 0.75), solid);
        }

        void addRotatedBox(double cx, double y0, double cz, double halfW, double halfD, double height,
                           double yawRad, float uScale, float vScale, int r, int g, int b, boolean solid) {
            double cos = Math.cos(yawRad);
            double sin = Math.sin(yawRad);
            Vec3d[] btm = new Vec3d[4];
            Vec3d[] top = new Vec3d[4];
            double[][] corners = {
                    {-halfW, -halfD}, {halfW, -halfD}, {halfW, halfD}, {-halfW, halfD}
            };
            for (int i = 0; i < 4; i++) {
                double rx = corners[i][0] * cos - corners[i][1] * sin;
                double rz = corners[i][0] * sin + corners[i][1] * cos;
                btm[i] = new Vec3d(cx + rx, y0, cz + rz);
                top[i] = new Vec3d(cx + rx, y0 + height, cz + rz);
            }
            float uw = (float) (halfW * 2.0 * uScale);
            float ud = (float) (halfD * 2.0 * uScale);
            float vh = (float) (height * vScale);

            addQuad(btm[3], btm[2], top[2], top[3], 0, 0, uw, vh, r, g, b, solid);
            addQuad(btm[1], btm[0], top[0], top[1], 0, 0, uw, vh, r, g, b, solid);
            addQuad(btm[0], btm[3], top[3], top[0], 0, 0, ud, vh, (int)(r * 0.9), (int)(g * 0.9), (int)(b * 0.9), solid);
            addQuad(btm[2], btm[1], top[1], top[2], 0, 0, ud, vh, (int)(r * 0.9), (int)(g * 0.9), (int)(b * 0.9), solid);
            addQuad(top[3], top[2], top[1], top[0], 0, 0, uw, ud, Math.min(255, (int)(r * 1.06)), Math.min(255, (int)(g * 1.06)), Math.min(255, (int)(b * 1.06)), solid);
            addQuad(btm[0], btm[1], btm[2], btm[3], 0, 0, uw, ud, (int)(r * 0.75), (int)(g * 0.75), (int)(b * 0.75), solid);
        }

        void addSlopedRoofSlab(Vec3d t0, Vec3d t1, Vec3d t2, Vec3d t3, double thickness,
                               float uMax, float vMax, int r, int g, int b, boolean solid) {
            Vec3d dy = new Vec3d(0, -thickness, 0);
            Vec3d b0 = t0.add(dy);
            Vec3d b1 = t1.add(dy);
            Vec3d b2 = t2.add(dy);
            Vec3d b3 = t3.add(dy);

            addQuad(t0, t1, t2, t3, 0, 0, uMax, vMax, r, g, b, solid);
            addQuad(b3, b2, b1, b0, 0, 0, uMax, vMax, (int)(r * 0.78), (int)(g * 0.78), (int)(b * 0.78), solid);
            addQuad(b0, b1, t1, t0, 0, 0, uMax, 0.35f, (int)(r * 0.88), (int)(g * 0.88), (int)(b * 0.88), solid);
            addQuad(b2, b3, t3, t2, 0, 0, uMax, 0.35f, (int)(r * 0.88), (int)(g * 0.88), (int)(b * 0.88), solid);
            addQuad(b3, b0, t0, t3, 0, 0, vMax, 0.35f, (int)(r * 0.84), (int)(g * 0.84), (int)(b * 0.84), solid);
            addQuad(b1, b2, t2, t1, 0, 0, vMax, 0.35f, (int)(r * 0.84), (int)(g * 0.84), (int)(b * 0.84), solid);
        }

        void addDiagonalBeam(double x0, double y0, double z0, double x1, double y1, double z1,
                             double halfThick, int r, int g, int b, boolean solid) {
            Vec3d a = new Vec3d(x0, y0, z0);
            Vec3d c = new Vec3d(x1, y1, z1);
            Vec3d dir = c.subtract(a);
            if (dir.lengthSquared() < 1e-6) return;
            Vec3d up = Math.abs(dir.normalize().y) > 0.9 ? new Vec3d(1, 0, 0) : new Vec3d(0, 1, 0);
            Vec3d side = dir.crossProduct(up).normalize().multiply(halfThick);
            Vec3d ortho = side.crossProduct(dir).normalize().multiply(halfThick);

            Vec3d a0 = a.subtract(side).subtract(ortho);
            Vec3d a1 = a.add(side).subtract(ortho);
            Vec3d a2 = a.add(side).add(ortho);
            Vec3d a3 = a.subtract(side).add(ortho);

            Vec3d c0 = c.subtract(side).subtract(ortho);
            Vec3d c1 = c.add(side).subtract(ortho);
            Vec3d c2 = c.add(side).add(ortho);
            Vec3d c3 = c.subtract(side).add(ortho);

            addQuad(a0, a1, c1, c0, 0, 0, 0.5f, 3.0f, r, g, b, solid);
            addQuad(a1, a2, c2, c1, 0, 0, 0.5f, 3.0f, (int)(r * 0.9), (int)(g * 0.9), (int)(b * 0.9), solid);
            addQuad(a2, a3, c3, c2, 0, 0, 0.5f, 3.0f, r, g, b, solid);
            addQuad(a3, a0, c0, c3, 0, 0, 0.5f, 3.0f, (int)(r * 0.9), (int)(g * 0.9), (int)(b * 0.9), solid);
        }

        private void addVert(Vec3d p, float u, float v, float nx, float ny, float nz, int r, int g, int b) {
            verts.add(new float[]{(float) p.x, (float) p.y, (float) p.z, u, v, nx, ny, nz, r, g, b});
        }

        VertexBuffer upload() {
            if (verts.isEmpty()) return null;
            VertexBuffer vbo = new VertexBuffer(VertexBuffer.Usage.STATIC);
            BufferBuilder buf = Tessellator.getInstance().getBuffer();
            buf.begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_TEXTURE_COLOR_NORMAL);
            for (float[] v : verts) {
                buf.vertex(v[0], v[1], v[2])
                        .texture(v[3], v[4])
                        .color((int) v[8], (int) v[9], (int) v[10], 255)
                        .normal(v[5], v[6], v[7])
                        .next();
            }
            vbo.bind();
            vbo.upload(buf.end());
            VertexBuffer.unbind();
            return vbo;
        }
    }

    private static final Map<Long, ForestCell> activeCells = new HashMap<>();
    private static int lastCenterGX = Integer.MIN_VALUE;
    private static int lastCenterGZ = Integer.MIN_VALUE;
    private static long forestSeed = 9941273L;

    public static Collection<ForestCell> getActiveCells() {
        return activeCells.values();
    }

    public static Vec3d getSpawnPoint() {
        double sz = 24.0;
        double sx = getRoadCenterX(sz);
        return new Vec3d(sx, FOREST_Y + getSnowHeight(sx, sz) + 0.35, sz);
    }

    public static void reset() {
        for (ForestCell cell : activeCells.values()) {
            cell.dispose();
        }
        activeCells.clear();
        lastCenterGX = Integer.MIN_VALUE;
        lastCenterGZ = Integer.MIN_VALUE;
    }

    public static void enterForest(long seed, double px, double pz) {
        reset();
        forestSeed = seed;
        updateChunksAround(px, pz, true);
    }

    public static void tick(double px, double pz) {
        updateChunksAround(px, pz, false);
    }

    public static double getRoadCenterX(double wz) {
        return 24.0
                + Math.sin(wz * 0.022 + 0.4) * 28.0
                + Math.cos(wz * 0.055 - 1.1) * 11.0;
    }

    public static double getSnowHeight(double wx, double wz) {
        double warpX = (valueNoise2D(wx * 0.11 + 5.3, wz * 0.11 - 8.1) - 0.5) * 5.2;
        double warpZ = (valueNoise2D(wx * 0.11 - 13.4, wz * 0.11 + 4.7) - 0.5) * 5.2;
        double sx = wx + warpX;
        double sz = wz + warpZ;

        double r1 = 1.0 - Math.abs(valueNoise2D(sx * 0.075, sz * 0.075) * 2.0 - 1.0);
        r1 = r1 * r1;

        double r2 = 1.0 - Math.abs(valueNoise2D(sx * 0.21 + 21.7, sz * 0.21 - 16.2) * 2.0 - 1.0);
        double detail = valueNoise2D(wx * 0.52 - 3.8, wz * 0.52 + 9.4);

        double drift = r1 * 0.58 + r2 * 0.26 + detail * 0.16;
        double forestHeight = 0.28 + drift * 1.55;

        double roadX = getRoadCenterX(wz);
        double edgeJitter = (valueNoise2D(wx * 0.19, wz * 0.19) - 0.5) * 1.4;
        double distToRoad = Math.abs(wx - roadX) + edgeJitter;
        double roadHalf = 2.7;

        if (distToRoad <= roadHalf) {
            double snowPatch = Math.max(0.0, valueNoise2D(sx * 0.17, sz * 0.17) - 0.45) * 0.35;
            return 0.04 + detail * 0.05 + snowPatch;
        } else {
            double edgeT = MathHelper.clamp((distToRoad - roadHalf) / 3.4, 0.0, 1.0);
            double smoothEdge = edgeT * edgeT * (3.0 - 2.0 * edgeT);
            double bankBonus = Math.sin(edgeT * Math.PI) * 0.28;
            return MathHelper.lerp(smoothEdge, 0.07 + detail * 0.05, forestHeight + bankBonus);
        }
    }

    private static double valueNoise2D(double x, double z) {
        int ix = (int) Math.floor(x);
        int iz = (int) Math.floor(z);
        double fx = x - ix;
        double fz = z - iz;
        double ux = fx * fx * (3.0 - 2.0 * fx);
        double uz = fz * fz * (3.0 - 2.0 * fz);

        double a = hash2D(ix, iz);
        double b = hash2D(ix + 1, iz);
        double c = hash2D(ix, iz + 1);
        double d = hash2D(ix + 1, iz + 1);

        return MathHelper.lerp(uz, MathHelper.lerp(ux, a, b), MathHelper.lerp(ux, c, d));
    }

    private static double hash2D(int x, int z) {
        long h = forestSeed ^ (x * 374761393L) ^ (z * 668265263L);
        h = (h ^ (h >> 13)) * 1274126177L;
        return ((h ^ (h >> 16)) & 0xFFFFL) / 65535.0;
    }

    private static void updateChunksAround(double px, double pz, boolean force) {
        int cgx = (int) Math.floor(px / CHUNK_SIZE);
        int cgz = (int) Math.floor(pz / CHUNK_SIZE);
        if (!force && cgx == lastCenterGX && cgz == lastCenterGZ) return;

        lastCenterGX = cgx;
        lastCenterGZ = cgz;

        Set<Long> neededKeys = new HashSet<>();
        for (int dx = -VIEW_RADIUS; dx <= VIEW_RADIUS; dx++) {
            for (int dz = -VIEW_RADIUS; dz <= VIEW_RADIUS; dz++) {
                int gx = cgx + dx;
                int gz = cgz + dz;
                long key = (((long) gx) << 32) | (gz & 0xFFFFFFFFL);
                neededKeys.add(key);
                if (!activeCells.containsKey(key)) {
                    activeCells.put(key, generateCell(gx, gz));
                }
            }
        }

        activeCells.entrySet().removeIf(entry -> {
            if (!neededKeys.contains(entry.getKey())) {
                entry.getValue().dispose();
                return true;
            }
            return false;
        });

        rebuildCollision();
    }

    private static ForestCell generateCell(int gx, int gz) {
        ForestCell cell = new ForestCell(gx, gz);
        Random rng = new Random(forestSeed ^ (gx * 73856093L) ^ (gz * 19349663L));

        double startX = gx * CHUNK_SIZE;
        double startZ = gz * CHUNK_SIZE;
        Vec3d spawn = getSpawnPoint();

        QuadBuilder structWood = new QuadBuilder();
        QuadBuilder structFloor = new QuadBuilder();
        QuadBuilder structGlass = new QuadBuilder();
        QuadBuilder structDoor = new QuadBuilder();
        List<Box> reservedZones = new ArrayList<>();

        double poleStep = 34.0;
        double firstPoleZ = Math.ceil(startZ / poleStep) * poleStep;
        for (double pz = firstPoleZ; pz < startZ + CHUNK_SIZE; pz += poleStep) {
            if (Math.abs(pz - spawn.z) < 10.0) continue;
            double roadX = getRoadCenterX(pz);
            double px = roadX + 4.45;
            if (px >= startX + 1.5 && px <= startX + CHUNK_SIZE - 1.5) {
                Box poleBox = buildPowerLinePole(structWood, px, pz);
                reservedZones.add(poleBox);
            }
        }

        if (Math.abs(gz) >= 2 && Math.floorMod(gz, 4) == 0) {
            double gateZ = startZ + CHUNK_SIZE * 0.5;
            double gateX = getRoadCenterX(gateZ);
            if (gateX >= startX + 10.0 && gateX <= startX + CHUNK_SIZE - 10.0
                    && Math.hypot(gateX - spawn.x, gateZ - spawn.z) > 22.0) {
                Box gateBox = buildOldRoadGate(cell, structWood, structFloor, gateX, gateZ, rng);
                reservedZones.add(gateBox);
            }
        }

        boolean placedMajorStructure = false;
        if (!(gx == 0 && gz == 0) && rng.nextFloat() < 0.52f) {
            int structType = rng.nextInt(4);
            for (int attempt = 0; attempt < 6; attempt++) {
                double margin = (structType == 0) ? 16.0 : 9.0;
                double sx = startX + margin + rng.nextDouble() * (CHUNK_SIZE - margin * 2.0);
                double sz = startZ + margin + rng.nextDouble() * (CHUNK_SIZE - margin * 2.0);
                double distToRoad = Math.abs(sx - getRoadCenterX(sz));
                double minRoadClearance = (structType == 0) ? 18.5 : 11.0;

                if (distToRoad > minRoadClearance
                        && Math.hypot(sx - spawn.x, sz - spawn.z) > 20.0
                        && !isInsideReserved(reservedZones, sx, sz, 7.0)) {
                    Box structBox = switch (structType) {
                        case 0 -> buildGarageYard(cell, structWood, structFloor, sx, sz, rng);
                        case 1 -> buildBoilerHouse(cell, structWood, structFloor, structGlass, structDoor, sx, sz, rng);
                        case 2 -> buildRuinedHouse(cell, structWood, structFloor, sx, sz, rng);
                        default -> buildForestCabin(cell, structWood, structFloor, structGlass, sx, sz, rng.nextInt(4));
                    };
                    reservedZones.add(structBox);
                    placedMajorStructure = true;
                    break;
                }
            }
        }

        if (!placedMajorStructure && rng.nextFloat() < 0.35f) {
            double bz = startZ + 8.0 + rng.nextDouble() * (CHUNK_SIZE - 16.0);
            double bx = getRoadCenterX(bz) + (rng.nextBoolean() ? 5.0 : -5.0);
            if (bx >= startX + 2.0 && bx <= startX + CHUNK_SIZE - 2.0
                    && Math.hypot(bx - spawn.x, bz - spawn.z) > 10.0
                    && !isInsideReserved(reservedZones, bx, bz, 2.5)) {
                scatterClutter(cell, bx, bz, 2.2, 2 + rng.nextInt(3), rng);
            }
        }

        if (!(gx == 0 && gz == 0) && rng.nextFloat() < 0.22f) {
            for (int attempt = 0; attempt < 6; attempt++) {
                double ax = startX + 8.0 + rng.nextDouble() * (CHUNK_SIZE - 16.0);
                double az = startZ + 8.0 + rng.nextDouble() * (CHUNK_SIZE - 16.0);
                if (Math.abs(ax - getRoadCenterX(az)) > 10.0
                        && Math.hypot(ax - spawn.x, az - spawn.z) > 18.0
                        && !isInsideReserved(reservedZones, ax, az, 5.0)) {
                    buildAnomalyCube(cell, ax, az);
                    reservedZones.add(cell.anomalyBounds);
                    break;
                }
            }
        }

        cell.structWoodVbo = structWood.upload();
        cell.structFloorVbo = structFloor.upload();
        cell.structGlassVbo = structGlass.upload();
        cell.structDoorVbo = structDoor.upload();
        cell.staticTris.addAll(structWood.tris);
        cell.staticTris.addAll(structFloor.tris);
        cell.staticTris.addAll(structGlass.tris);
        cell.staticTris.addAll(structDoor.tris);

        HorrorModelPool.ModelTemplate carTpl = HorrorModelPool.get("car");
        if (carTpl != null) {
            double midZ = startZ + 10.0 + rng.nextDouble() * (CHUNK_SIZE - 20.0);
            double roadX = getRoadCenterX(midZ);
            if (roadX >= startX + 3.0 && roadX <= startX + CHUNK_SIZE - 3.0 && rng.nextFloat() < 0.55f) {
                int side = rng.nextBoolean() ? 1 : -1;
                double cx = roadX + side * (2.6 + rng.nextDouble() * 1.4);
                double cz = midZ;
                if (Math.hypot(cx - spawn.x, cz - spawn.z) > 8.0
                        && !isInsideReserved(reservedZones, cx, cz, 3.5)) {
                    float scale = 2.75f;
                    float yaw = (rng.nextBoolean() ? 0f : 180f) + (rng.nextFloat() - 0.5f) * 34.0f;
                    float pitch = (rng.nextFloat() - 0.5f) * 14.0f;
                    float roll = side * (6.0f + rng.nextFloat() * 8.0f);
                    double snowSurf = FOREST_Y + getSnowHeight(cx, cz);
                    double sinkDepth = 0.52 + rng.nextDouble() * 0.22;
                    double cy = snowSurf - sinkDepth - (carTpl.localBounds.minY * scale);
                    Box bounds = transformBox(carTpl.localBounds, cx, cy, cz, yaw, scale);
                    cell.props.add(new ForestProp(carTpl, cx, cy, cz, yaw, pitch, roll, scale, bounds, false, true));
                }
            }
        }

        HorrorModelPool.ModelTemplate treeTpl = HorrorModelPool.get("tree");
        if (treeTpl != null) {
            int targetTrees = 24 + rng.nextInt(10);
            for (int attempt = 0; attempt < targetTrees * 3 && cell.props.size() < targetTrees + 14; attempt++) {
                double wx = startX + 1.5 + rng.nextDouble() * (CHUNK_SIZE - 3.0);
                double wz = startZ + 1.5 + rng.nextDouble() * (CHUNK_SIZE - 3.0);

                if (Math.hypot(wx - spawn.x, wz - spawn.z) < 6.0) continue;
                if (Math.abs(wx - getRoadCenterX(wz)) < 7.2) continue;
                if (isInsideReserved(reservedZones, wx, wz, 3.0)) continue;

                float scale = 0.85f + rng.nextFloat() * 0.65f;
                float yaw = rng.nextFloat() * 360.0f;
                double groundY = FOREST_Y + getSnowHeight(wx, wz) - 0.42;
                double wy = groundY - (treeTpl.localBounds.minY * scale);

                Box bounds = transformBox(treeTpl.localBounds, wx, wy, wz, yaw, scale);
                double cx = (bounds.minX + bounds.maxX) * 0.5;
                double cz = (bounds.minZ + bounds.maxZ) * 0.5;

                boolean tooClose = false;
                for (ForestProp other : cell.props) {
                    double ocx = (other.worldBounds.minX + other.worldBounds.maxX) * 0.5;
                    double ocz = (other.worldBounds.minZ + other.worldBounds.maxZ) * 0.5;
                    double minSep = other.isTree ? 3.8 : 4.6;
                    if (Math.hypot(cx - ocx, cz - ocz) < minSep) {
                        tooClose = true;
                        break;
                    }
                }
                if (tooClose) continue;

                cell.props.add(new ForestProp(treeTpl, wx, wy, wz, yaw, 0f, 0f, scale, bounds, true, true));
            }
        }

        HorrorModelPool.ModelTemplate rockTpl = HorrorModelPool.get("rock");
        HorrorModelPool.ModelTemplate bushTpl = HorrorModelPool.get("bush");
        for (int i = 0; i < 14; i++) {
            double wx = startX + 1.5 + rng.nextDouble() * (CHUNK_SIZE - 3.0);
            double wz = startZ + 1.5 + rng.nextDouble() * (CHUNK_SIZE - 3.0);

            boolean useRock = rng.nextFloat() < 0.45f;
            HorrorModelPool.ModelTemplate tpl = useRock ? rockTpl : bushTpl;
            if (tpl == null) continue;

            if (Math.hypot(wx - spawn.x, wz - spawn.z) < 4.5) continue;
            if (Math.abs(wx - getRoadCenterX(wz)) < 4.2) continue;
            if (isInsideReserved(reservedZones, wx, wz, 1.8)) continue;

            float scale = useRock ? (0.95f + rng.nextFloat() * 0.85f) : (1.7f + rng.nextFloat() * 0.9f);
            float yaw = rng.nextFloat() * 360.0f;
            double sink = useRock ? 0.25 : 0.28;
            double groundY = FOREST_Y + getSnowHeight(wx, wz) - sink;
            double wy = groundY - (tpl.localBounds.minY * scale);

            Box bounds = transformBox(tpl.localBounds, wx, wy, wz, yaw, scale);
            cell.props.add(new ForestProp(tpl, wx, wy, wz, yaw, 0f, 0f, scale, bounds, false, false));
        }

        buildSnowAndRoadMeshes(cell);
        return cell;
    }

    private static void buildAnomalyCube(ForestCell cell, double ax, double az) {
        double baseY = FOREST_Y + getSnowHeight(ax, az) - 0.20;
        double size = 3.2;
        double half = size * 0.5;
        double x0 = ax - half, x1 = ax + half;
        double y0 = baseY, y1 = baseY + size;
        double z0 = az - half, z1 = az + half;

        List<float[]> colVerts = new ArrayList<>();
        int g = 2;
        double step = size / g;

        for (int i = 0; i < g; i++) {
            for (int j = 0; j < g; j++) {
                boolean pink = ((i + j) & 1) == 0;
                int r = pink ? 255 : 0;
                int gr = pink ? 0 : 0;
                int b = pink ? 255 : 0;

                double u0 = x0 + i * step, u1 = u0 + step;
                double v0 = y0 + j * step, v1 = v0 + step;
                addColQuad(colVerts, new Vec3d(u0, v0, z1), new Vec3d(u1, v0, z1), new Vec3d(u1, v1, z1), new Vec3d(u0, v1, z1), r, gr, b);
                addColQuad(colVerts, new Vec3d(u1, v0, z0), new Vec3d(u0, v0, z0), new Vec3d(u0, v1, z0), new Vec3d(u1, v1, z0), r, gr, b);

                double w0 = z0 + i * step, w1 = w0 + step;
                addColQuad(colVerts, new Vec3d(x0, v0, w0), new Vec3d(x0, v0, w1), new Vec3d(x0, v1, w1), new Vec3d(x0, v1, w0), r, gr, b);
                addColQuad(colVerts, new Vec3d(x1, v0, w1), new Vec3d(x1, v0, w0), new Vec3d(x1, v1, w0), new Vec3d(x1, v1, w1), r, gr, b);

                double q0 = x0 + i * step, q1 = q0 + step;
                double t0 = z0 + j * step, t1 = t0 + step;
                addColQuad(colVerts, new Vec3d(q0, y1, t1), new Vec3d(q1, y1, t1), new Vec3d(q1, y1, t0), new Vec3d(q0, y1, t0), r, gr, b);
            }
        }

        VertexBuffer vbo = new VertexBuffer(VertexBuffer.Usage.STATIC);
        BufferBuilder buf = Tessellator.getInstance().getBuffer();
        buf.begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_COLOR);
        for (float[] v : colVerts) {
            buf.vertex(v[0], v[1], v[2]).color((int) v[3], (int) v[4], (int) v[5], 255).next();
        }
        vbo.bind();
        vbo.upload(buf.end());
        VertexBuffer.unbind();

        cell.anomalyVbo = vbo;
        cell.staticTris.add(new MapCollision.Triangle(new Vec3d(x0, y1, z0), new Vec3d(x0, y1, z1), new Vec3d(x1, y1, z1)));
        cell.staticTris.add(new MapCollision.Triangle(new Vec3d(x0, y1, z0), new Vec3d(x1, y1, z1), new Vec3d(x1, y1, z0)));
        cell.anomalyBounds = new Box(x0, y0, z0, x1, y1, z1);
    }

    private static void addColQuad(List<float[]> out, Vec3d p0, Vec3d p1, Vec3d p2, Vec3d p3, int r, int g, int b) {
        out.add(new float[]{(float) p0.x, (float) p0.y, (float) p0.z, r, g, b});
        out.add(new float[]{(float) p1.x, (float) p1.y, (float) p1.z, r, g, b});
        out.add(new float[]{(float) p2.x, (float) p2.y, (float) p2.z, r, g, b});
        out.add(new float[]{(float) p0.x, (float) p0.y, (float) p0.z, r, g, b});
        out.add(new float[]{(float) p2.x, (float) p2.y, (float) p2.z, r, g, b});
        out.add(new float[]{(float) p3.x, (float) p3.y, (float) p3.z, r, g, b});
    }

    private static Box buildGarageYard(ForestCell cell, QuadBuilder wood, QuadBuilder floor,
                                       double cx, double cz, Random rng) {
        HorrorModelPool.ModelTemplate garageTpl = HorrorModelPool.get("garages");
        double baseY = FOREST_Y + getSnowHeight(cx, cz);

        if (garageTpl != null) {
            float gScale = 1.15f;
            double sizeX = (garageTpl.localBounds.maxX - garageTpl.localBounds.minX) * gScale;
            double sizeZ = (garageTpl.localBounds.maxZ - garageTpl.localBounds.minZ) * gScale;
            double frontW = Math.max(sizeX, sizeZ);
            double depth = Math.min(sizeX, sizeZ);

            boolean longAlongX = sizeX >= sizeZ;
            float yawNorth = longAlongX ? 0f : 90f;
            float yawSouth = longAlongX ? 180f : -90f;

            double step = frontW + 0.05;
            double rowOffset = 5.6 + depth * 0.5;
            double unifiedY = baseY - 0.18;

            for (double dx : new double[]{-step * 0.5, step * 0.5}) {
                placeStaticModel(cell, garageTpl, cx + dx, unifiedY, cz - rowOffset, yawNorth, 0f, 0f, gScale, true);
                placeStaticModel(cell, garageTpl, cx + dx, unifiedY, cz + rowOffset, yawSouth, 0f, 0f, gScale, true);
            }

            HorrorModelPool.ModelTemplate carTpl = HorrorModelPool.get("car");
            if (carTpl != null) {
                float cYaw = (rng.nextBoolean() ? 80f : -100f) + (rng.nextFloat() - 0.5f) * 20.0f;
                double carY = FOREST_Y + getSnowHeight(cx + 0.8, cz + 0.4) - 0.45;
                placeStaticModel(cell, carTpl, cx + 0.8, carY, cz + 0.4, cYaw, 3f, -4f, 2.75f, true);
            }
            scatterClutter(cell, cx - step * 0.7, cz - 2.2, 1.6, 3, rng);
            scatterClutter(cell, cx + step * 0.7, cz + 2.2, 1.6, 3, rng);

            double halfSpanX = frontW + 2.0;
            double halfSpanZ = rowOffset + depth * 0.5 + 1.5;
            return new Box(cx - halfSpanX, baseY - 0.5, cz - halfSpanZ, cx + halfSpanX, baseY + 5.0, cz + halfSpanZ);
        }

        wood.addBox(cx - 10.0, baseY, cz - 10.0, cx + 10.0, baseY + 3.2, cz - 9.3, 0.5f, 0.5f, 118, 120, 124, true);
        return new Box(cx - 11.0, baseY - 0.5, cz - 11.0, cx + 11.0, baseY + 4.0, cz + 11.0);
    }

    private static Box buildRuinedHouse(ForestCell cell, QuadBuilder wood, QuadBuilder floor,
                                        double cx, double cz, Random rng) {
        double groundY = FOREST_Y + getSnowHeight(cx, cz);
        double floorY = groundY + 0.12;
        double halfW = 3.6;
        double halfD = 4.2;
        double wThick = 0.22;

        wood.addBox(cx - halfW - 0.15, floorY - 0.45, cz - halfD - 0.15, cx + halfW + 0.15, floorY - 0.08, cz + halfD + 0.15, 0.5f, 0.5f, 95, 84, 72, true);
        floor.addBox(cx - halfW, floorY - 0.08, cz - halfD, cx + halfW * 0.65, floorY, cz + halfD, 0.6f, 0.6f, 130, 118, 104, true);

        wood.addBox(cx - halfW, floorY, cz - halfD, cx + halfW, floorY + 2.9, cz - halfD + wThick, 0.5f, 0.5f, 122, 108, 94, true);
        wood.addBox(cx - halfW, floorY, cz - halfD, cx - halfW + wThick, floorY + 2.85, cz - 0.5, 0.5f, 0.5f, 118, 104, 90, true);
        wood.addBox(cx - halfW, floorY, cz - 0.5, cx - halfW + wThick, floorY + 1.55, cz + 2.0, 0.5f, 0.5f, 114, 100, 86, true);
        wood.addBox(cx - halfW, floorY, cz + 2.0, cx - halfW + wThick, floorY + 0.95, cz + halfD, 0.5f, 0.5f, 110, 96, 82, true);

        wood.addBox(cx + halfW - wThick, floorY, cz - halfD, cx + halfW, floorY + 2.6, cz - 1.2, 0.5f, 0.5f, 118, 104, 90, true);
        wood.addBox(cx + halfW - wThick, floorY, cz + 1.6, cx + halfW, floorY + 1.9, cz + halfD, 0.5f, 0.5f, 115, 101, 88, true);

        wood.addBox(cx - halfW, floorY, cz + halfD - wThick, cx - 0.9, floorY + 1.15, cz + halfD, 0.5f, 0.5f, 120, 106, 92, true);
        wood.addBox(cx + 0.9, floorY, cz + halfD - wThick, cx + halfW, floorY + 2.25, cz + halfD, 0.5f, 0.5f, 120, 106, 92, true);

        Vec3d rFront = new Vec3d(cx, floorY + 4.1, cz - 0.8);
        Vec3d rBack  = new Vec3d(cx, floorY + 4.1, cz - halfD - 0.4);
        Vec3d eFL = new Vec3d(cx - halfW - 0.4, floorY + 2.85, cz - 0.8);
        Vec3d eBL = new Vec3d(cx - halfW - 0.4, floorY + 2.85, cz - halfD - 0.4);
        Vec3d eFR = new Vec3d(cx + halfW + 0.4, floorY + 2.85, cz - 0.8);
        Vec3d eBR = new Vec3d(cx + halfW + 0.4, floorY + 2.85, cz - halfD - 0.4);
        wood.addSlopedRoofSlab(eFL, rFront, rBack, eBL, 0.18, 3f, 3f, 102, 88, 76, true);
        wood.addSlopedRoofSlab(rFront, eFR, eBR, rBack, 0.18, 3f, 3f, 102, 88, 76, true);

        wood.addRotatedBox(cx - 0.6, floorY + 0.02, cz + 0.8, 0.14, 2.2, 0.16, 0.45, 0.5f, 0.5f, 92, 80, 68, true);
        wood.addRotatedBox(cx + 1.1, floorY + 0.02, cz - 0.2, 0.14, 1.9, 0.16, -0.62, 0.5f, 0.5f, 92, 80, 68, true);

        HorrorModelPool.ModelTemplate sofa = HorrorModelPool.get("sofa01");
        if (sofa != null) {
            float sScale = computeTargetHeightScale(sofa, 1.05);
            placeStaticModel(cell, sofa, cx - 1.2, floorY - 0.05, cz - 2.6, -78f, 0f, 8f, sScale, true);
        }
        HorrorModelPool.ModelTemplate shelf = HorrorModelPool.get("bookshelf01");
        if (shelf != null) {
            float bScale = computeTargetHeightScale(shelf, 2.15);
            placeStaticModel(cell, shelf, cx + 2.5, floorY - 0.04, cz - 3.1, -170f, 6f, 0f, bScale, true);
        }
        scatterClutter(cell, cx + 1.4, cz + 2.1, 1.6, 2, rng);

        return new Box(cx - halfW - 1.0, floorY - 0.5, cz - halfD - 1.0, cx + halfW + 1.0, floorY + 4.3, cz + halfD + 1.0);
    }

    private static Box buildBoilerHouse(ForestCell cell, QuadBuilder wood, QuadBuilder floor,
                                        QuadBuilder glass, QuadBuilder door,
                                        double cx, double cz, Random rng) {
        double groundY = FOREST_Y + getSnowHeight(cx, cz);
        double floorY = groundY + 0.15;
        double wallH = 3.5;
        double roofY = floorY + wallH;
        double halfW = 3.2;
        double halfD = 4.2;
        double wThick = 0.25;

        wood.addBox(cx - halfW - 0.15, floorY - 0.5, cz - halfD - 0.15, cx + halfW + 0.15, floorY, cz + halfD + 0.15, 0.4f, 0.4f, 92, 95, 100, true);
        wood.addBox(cx - halfW - 0.22, roofY, cz - halfD - 0.22, cx + halfW + 0.22, roofY + 0.28, cz + halfD + 0.22, 0.4f, 0.4f, 105, 108, 112, true);

        double chimX = cx + halfW - 0.85;
        double chimZ = cz - halfD + 0.85;
        wood.addBox(chimX - 0.65, floorY, chimZ - 0.65, chimX + 0.65, floorY + 5.5, chimZ + 0.65, 0.4f, 0.4f, 98, 95, 92, true);
        wood.addBox(chimX - 0.48, floorY + 5.5, chimZ - 0.48, chimX + 0.48, floorY + 8.8, chimZ + 0.48, 0.4f, 0.4f, 84, 82, 80, true);

        double doorHalf = 0.60;
        double doorTop = floorY + 2.25;
        wood.addBox(cx - halfW, floorY, cz + halfD - wThick, cx - doorHalf, roofY, cz + halfD, 0.4f, 0.4f, 124, 126, 130, true);
        wood.addBox(cx + doorHalf, floorY, cz + halfD - wThick, cx + halfW, roofY, cz + halfD, 0.4f, 0.4f, 124, 126, 130, true);
        wood.addBox(cx - doorHalf, doorTop, cz + halfD - wThick, cx + doorHalf, roofY, cz + halfD, 0.4f, 0.4f, 124, 126, 130, true);
        door.addBox(cx - doorHalf, floorY, cz + halfD - 0.14, cx + doorHalf, doorTop, cz + halfD - 0.04, 0.8f, 0.45f, 165, 170, 175, true);
        floor.addBox(cx - 1.0, floorY - 0.35, cz + halfD, cx + 1.0, floorY - 0.05, cz + halfD + 0.75, 0.5f, 0.5f, 120, 122, 126, true);
        wood.addBox(cx - 1.1, doorTop + 0.15, cz + halfD, cx + 1.1, doorTop + 0.28, cz + halfD + 0.85, 0.4f, 0.4f, 95, 98, 102, true);

        wood.addBox(cx - halfW, floorY, cz - halfD, cx + halfW, roofY, cz - halfD + wThick, 0.4f, 0.4f, 118, 120, 124, true);

        double sillY = floorY + 1.55;
        double winTopY = floorY + 2.65;
        double winZ0 = cz - 1.2, winZ1 = cz + 1.2;

        wood.addBox(cx - halfW, floorY, cz - halfD, cx - halfW + wThick, roofY, winZ0, 0.4f, 0.4f, 116, 118, 122, true);
        wood.addBox(cx - halfW, floorY, winZ1, cx - halfW + wThick, roofY, cz + halfD, 0.4f, 0.4f, 116, 118, 122, true);
        wood.addBox(cx - halfW, floorY, winZ0, cx - halfW + wThick, sillY, winZ1, 0.4f, 0.4f, 116, 118, 122, true);
        wood.addBox(cx - halfW, winTopY, winZ0, cx - halfW + wThick, roofY, winZ1, 0.4f, 0.4f, 116, 118, 122, true);
        glass.addBox(cx - halfW + 0.06, sillY, winZ0, cx - halfW + 0.16, winTopY, winZ1, 0.6f, 0.6f, 150, 165, 180, true);
        wood.addBox(cx - halfW - 0.03, sillY + 0.25, winZ0 - 0.08, cx - halfW + 0.04, sillY + 0.42, winZ1 + 0.08, 0.5f, 0.5f, 92, 80, 68, true);
        wood.addBox(cx - halfW - 0.03, sillY + 0.68, winZ0 - 0.08, cx - halfW + 0.04, sillY + 0.85, winZ1 + 0.08, 0.5f, 0.5f, 92, 80, 68, true);

        wood.addBox(cx + halfW - wThick, floorY, cz - halfD, cx + halfW, roofY, winZ0, 0.4f, 0.4f, 116, 118, 122, true);
        wood.addBox(cx + halfW - wThick, floorY, winZ1, cx + halfW, roofY, cz + halfD, 0.4f, 0.4f, 116, 118, 122, true);
        wood.addBox(cx + halfW - wThick, floorY, winZ0, cx + halfW, sillY, winZ1, 0.4f, 0.4f, 116, 118, 122, true);
        wood.addBox(cx + halfW - wThick, winTopY, winZ0, cx + halfW, roofY, winZ1, 0.4f, 0.4f, 116, 118, 122, true);
        glass.addBox(cx + halfW - 0.16, sillY, winZ0, cx + halfW - 0.06, winTopY, winZ1, 0.6f, 0.6f, 150, 165, 180, true);
        wood.addBox(cx + halfW - 0.04, sillY + 0.25, winZ0 - 0.08, cx + halfW + 0.03, sillY + 0.42, winZ1 + 0.08, 0.5f, 0.5f, 92, 80, 68, true);
        wood.addBox(cx + halfW - 0.04, sillY + 0.68, winZ0 - 0.08, cx + halfW + 0.03, sillY + 0.85, winZ1 + 0.08, 0.5f, 0.5f, 92, 80, 68, true);

        scatterClutter(cell, cx - halfW - 1.3, cz - 0.8, 2.5, 4, rng);

        return new Box(cx - halfW - 2.2, floorY - 0.5, cz - halfD - 1.0, cx + halfW + 1.0, floorY + 9.0, cz + halfD + 1.5);
    }

    private static Box buildPowerLinePole(QuadBuilder wood, double px, double pz) {
        double groundY = FOREST_Y + getSnowHeight(px, pz) - 0.30;
        double topY = groundY + 7.4;

        wood.addBox(px - 0.13, groundY, pz - 0.13, px + 0.13, topY, pz + 0.13, 0.5f, 0.5f, 58, 54, 50, true);
        wood.addDiagonalBeam(px + 1.25, groundY, pz, px + 0.06, groundY + 4.3, pz, 0.09, 54, 50, 46, true);
        wood.addBox(px - 1.15, topY - 0.35, pz - 0.08, px + 1.15, topY - 0.20, pz + 0.08, 0.5f, 0.5f, 64, 60, 56, false);
        wood.addBox(px - 0.85, topY - 0.92, pz - 0.08, px + 0.85, topY - 0.77, pz + 0.08, 0.5f, 0.5f, 64, 60, 56, false);

        return new Box(px - 1.4, groundY, pz - 1.2, px + 1.5, topY, pz + 1.2);
    }

    private static Box buildOldRoadGate(ForestCell cell, QuadBuilder wood, QuadBuilder floor,
                                        double gx, double gz, Random rng) {
        double baseY = FOREST_Y + getSnowHeight(gx, gz);
        double dxRoad = getRoadCenterX(gz + 2.0) - getRoadCenterX(gz - 2.0);
        double dzRoad = 4.0;
        double roadYaw = Math.atan2(dxRoad, dzRoad);

        double lineX = Math.cos(roadYaw);
        double lineZ = -Math.sin(roadYaw);
        double fwdX = Math.sin(roadYaw);
        double fwdZ = Math.cos(roadYaw);
        double boxYaw = Math.atan2(lineZ, lineX);

        double gateHalf = 2.95;

        for (int side : new int[]{-1, 1}) {
            double px = gx + lineX * (side * gateHalf);
            double pz = gz + lineZ * (side * gateHalf);
            double py = FOREST_Y + getSnowHeight(px, pz) - 0.25;

            wood.addRotatedBox(px, py, pz, 0.42, 0.42, 2.85, boxYaw, 0.4f, 0.4f, 118, 116, 114, true);
            wood.addRotatedBox(px, py + 2.85, pz, 0.52, 0.52, 0.20, boxYaw, 0.4f, 0.4f, 95, 95, 98, true);

            for (int seg = 0; seg < 3; seg++) {
                double distFromCol = 0.42 + 1.35 + seg * 2.68;
                double fx = px + lineX * (side * distFromCol);
                double fz = pz + lineZ * (side * distFromCol);
                double fy = FOREST_Y + getSnowHeight(fx, fz) - 0.22;
                double fenceH = 1.85 - (seg == 2 ? 0.30 : 0.0);
                wood.addRotatedBox(fx, fy, fz, 1.36, 0.09, fenceH, boxYaw, 0.5f, 0.5f, 104, 92, 78, true);
            }
        }

        double leftColX = gx - lineX * gateHalf;
        double leftColZ = gz - lineZ * gateHalf;
        double leftOpenAng = 0.65;
        double lDirX = lineX * Math.cos(leftOpenAng) + fwdX * Math.sin(leftOpenAng);
        double lDirZ = lineZ * Math.cos(leftOpenAng) + fwdZ * Math.sin(leftOpenAng);
        double leftLeafCx = leftColX + lDirX * 1.42;
        double leftLeafCz = leftColZ + lDirZ * 1.42;
        double leftY = FOREST_Y + getSnowHeight(leftLeafCx, leftLeafCz);
        wood.addRotatedBox(leftLeafCx, leftY + 0.05, leftLeafCz, 1.42, 0.06, 2.15, Math.atan2(lDirZ, lDirX), 0.5f, 0.5f, 88, 92, 96, true);

        double rightColX = gx + lineX * gateHalf;
        double rightColZ = gz + lineZ * gateHalf;
        double rightOpenAng = 0.85;
        double rDirX = -lineX * Math.cos(rightOpenAng) - fwdX * Math.sin(rightOpenAng);
        double rDirZ = -lineZ * Math.cos(rightOpenAng) - fwdZ * Math.sin(rightOpenAng);
        double rightLeafCx = rightColX + rDirX * 1.42;
        double rightLeafCz = rightColZ + rDirZ * 1.42;
        double rightY = FOREST_Y + getSnowHeight(rightLeafCx, rightLeafCz);
        wood.addRotatedBox(rightLeafCx, rightY + 0.05, rightLeafCz, 1.42, 0.06, 2.15, Math.atan2(rDirZ, rDirX), 0.5f, 0.5f, 88, 92, 96, true);

        scatterClutter(cell, leftColX - lineX * 1.4 + fwdX * 1.3, leftColZ - lineZ * 1.4 + fwdZ * 1.3, 1.4, 2, rng);

        return new Box(gx - 12.5, baseY - 0.5, gz - 4.5, gx + 12.5, baseY + 3.5, gz + 4.5);
    }

    private static void scatterClutter(ForestCell cell, double cx, double cz, double radius, int count, Random rng) {
        HorrorModelPool.ModelTemplate barrelTpl = HorrorModelPool.get("barrel");
        HorrorModelPool.ModelTemplate junkTpl = HorrorModelPool.get("junk");
        for (int i = 0; i < count; i++) {
            boolean useBarrel = (i % 2 == 0) || junkTpl == null;
            HorrorModelPool.ModelTemplate tpl = useBarrel ? barrelTpl : junkTpl;
            if (tpl == null) continue;

            double ang = rng.nextDouble() * Math.PI * 2.0;
            double dist = 0.4 + rng.nextDouble() * radius;
            double wx = cx + Math.cos(ang) * dist;
            double wz = cz + Math.sin(ang) * dist;
            float scale = useBarrel ? 1.75f : 1.55f;
            float yaw = rng.nextFloat() * 360.0f;
            double groundY = FOREST_Y + getSnowHeight(wx, wz) - 0.08;
            placeStaticModel(cell, tpl, wx, groundY, wz, yaw, 0f, 0f, scale, true);
        }
    }

    private static void placeStaticModel(ForestCell cell, HorrorModelPool.ModelTemplate tpl,
                                         double wx, double groundY, double wz,
                                         float yaw, float pitch, float roll, float scale, boolean solid) {
        if (tpl == null) return;
        double wy = groundY - (tpl.localBounds.minY * scale);
        Box bounds = transformBox(tpl.localBounds, wx, wy, wz, yaw, scale);
        cell.props.add(new ForestProp(tpl, wx, wy, wz, yaw, pitch, roll, scale, bounds, false, solid));
    }

    private static boolean isInsideReserved(List<Box> zones, double wx, double wz, double pad) {
        for (Box b : zones) {
            if (wx >= b.minX - pad && wx <= b.maxX + pad && wz >= b.minZ - pad && wz <= b.maxZ + pad) {
                return true;
            }
        }
        return false;
    }

    private static void placeInteriorProp(ForestCell cell, HorrorModelPool.ModelTemplate tpl,
                                          double targetHeight, float yaw, double floorY,
                                          Double alignMinX, Double alignMaxX, Double centerX,
                                          Double alignMinZ, Double alignMaxZ, Double centerZ) {
        if (tpl == null) return;
        float scale = computeTargetHeightScale(tpl, targetHeight);
        double wy = floorY - (tpl.localBounds.minY * scale);
        Box rot = transformBox(tpl.localBounds, 0, wy, 0, yaw, scale);

        double wx;
        if (alignMinX != null) {
            wx = alignMinX - rot.minX;
        } else if (alignMaxX != null) {
            wx = alignMaxX - rot.maxX;
        } else {
            wx = (centerX != null ? centerX : 0.0) - (rot.minX + rot.maxX) * 0.5;
        }

        double wz;
        if (alignMinZ != null) {
            wz = alignMinZ - rot.minZ;
        } else if (alignMaxZ != null) {
            wz = alignMaxZ - rot.maxZ;
        } else {
            wz = (centerZ != null ? centerZ : 0.0) - (rot.minZ + rot.maxZ) * 0.5;
        }

        Box finalBox = transformBox(tpl.localBounds, wx, wy, wz, yaw, scale);
        cell.props.add(new ForestProp(tpl, wx, wy, wz, yaw, 0f, 0f, scale, finalBox, false, true));
    }

    private static Box buildForestCabin(ForestCell cell, QuadBuilder wood, QuadBuilder floor, QuadBuilder glass,
                                        double cx, double cz, int rotStep) {
        double groundSnow = getSnowHeight(cx, cz);
        double floorY = FOREST_Y + groundSnow + 0.14;
        double wallH = 2.95;
        double roofY = floorY + wallH;

        double halfW = 3.0;
        double halfD = 3.6;
        double wThick = 0.20;

        wood.addBox(cx - halfW - 0.1, floorY - 0.45, cz - halfD - 0.1, cx + halfW + 0.1, floorY - 0.12, cz + halfD + 0.1, 0.5f, 0.5f, 110, 95, 80, true);
        floor.addBox(cx - halfW, floorY - 0.12, cz - halfD, cx + halfW, floorY, cz + halfD, 0.6f, 0.6f, 165, 145, 125, true);
        wood.addBox(cx - halfW, roofY - 0.16, cz - halfD, cx + halfW, roofY, cz + halfD, 0.5f, 0.5f, 130, 112, 95, true);

        double over = 0.55;
        double ridgeH = 1.35;
        Vec3d rFront = new Vec3d(cx, roofY + ridgeH, cz + halfD + over);
        Vec3d rBack  = new Vec3d(cx, roofY + ridgeH, cz - halfD - over);
        Vec3d eFL = new Vec3d(cx - halfW - over, roofY - 0.05, cz + halfD + over);
        Vec3d eBL = new Vec3d(cx - halfW - over, roofY - 0.05, cz - halfD - over);
        Vec3d eFR = new Vec3d(cx + halfW + over, roofY - 0.05, cz + halfD + over);
        Vec3d eBR = new Vec3d(cx + halfW + over, roofY - 0.05, cz - halfD - over);

        wood.addSlopedRoofSlab(eFL, rFront, rBack, eBL, 0.18, 4f, 5f, 115, 98, 82, true);
        wood.addSlopedRoofSlab(rFront, eFR, eBR, rBack, 0.18, 4f, 5f, 115, 98, 82, true);
        wood.addQuad(new Vec3d(cx - halfW, roofY, cz + halfD), new Vec3d(cx + halfW, roofY, cz + halfD),
                new Vec3d(cx, roofY + ridgeH, cz + halfD), new Vec3d(cx, roofY + ridgeH, cz + halfD), 0, 0, 3f, 1.5f, 138, 118, 100, true);
        wood.addQuad(new Vec3d(cx + halfW, roofY, cz - halfD), new Vec3d(cx - halfW, roofY, cz - halfD),
                new Vec3d(cx, roofY + ridgeH, cz - halfD), new Vec3d(cx, roofY + ridgeH, cz - halfD), 0, 0, 3f, 1.5f, 138, 118, 100, true);

        double sillY = floorY + 0.95;
        double winTopY = floorY + 2.15;
        double doorHalf = 0.65;
        double doorTopY = floorY + 2.25;

        wood.addBox(cx - halfW, floorY, cz + halfD - wThick, cx - doorHalf, roofY, cz + halfD, 0.5f, 0.5f, 148, 128, 108, true);
        wood.addBox(cx + doorHalf, floorY, cz + halfD - wThick, cx + halfW, roofY, cz + halfD, 0.5f, 0.5f, 148, 128, 108, true);
        wood.addBox(cx - doorHalf, doorTopY, cz + halfD - wThick, cx + doorHalf, roofY, cz + halfD, 0.5f, 0.5f, 148, 128, 108, true);
        wood.addBox(cx - 1.1, floorY - 0.35, cz + halfD, cx + 1.1, floorY - 0.14, cz + halfD + 0.85, 0.5f, 0.5f, 135, 115, 95, true);

        wood.addBox(cx - halfW, floorY, cz - halfD, cx + halfW, roofY, cz - halfD + wThick, 0.5f, 0.5f, 145, 125, 105, true);

        double winZ0 = cz - 0.95, winZ1 = cz + 0.95;
        wood.addBox(cx - halfW, floorY, cz - halfD, cx - halfW + wThick, roofY, winZ0, 0.5f, 0.5f, 140, 120, 102, true);
        wood.addBox(cx - halfW, floorY, winZ1, cx - halfW + wThick, roofY, cz + halfD, 0.5f, 0.5f, 140, 120, 102, true);
        wood.addBox(cx - halfW, floorY, winZ0, cx - halfW + wThick, sillY, winZ1, 0.5f, 0.5f, 140, 120, 102, true);
        wood.addBox(cx - halfW, winTopY, winZ0, cx - halfW + wThick, roofY, winZ1, 0.5f, 0.5f, 140, 120, 102, true);
        glass.addBox(cx - halfW + 0.06, sillY, winZ0, cx - halfW + 0.14, winTopY, winZ1, 0.7f, 0.7f, 210, 225, 240, true);

        wood.addBox(cx + halfW - wThick, floorY, cz - halfD, cx + halfW, roofY, winZ0, 0.5f, 0.5f, 140, 120, 102, true);
        wood.addBox(cx + halfW - wThick, floorY, winZ1, cx + halfW, roofY, cz + halfD, 0.5f, 0.5f, 140, 120, 102, true);
        wood.addBox(cx + halfW - wThick, floorY, winZ0, cx + halfW, sillY, winZ1, 0.5f, 0.5f, 140, 120, 102, true);
        wood.addBox(cx + halfW - wThick, winTopY, winZ0, cx + halfW, roofY, winZ1, 0.5f, 0.5f, 140, 120, 102, true);
        glass.addBox(cx + halfW - 0.14, sillY, winZ0, cx + halfW - 0.06, winTopY, winZ1, 0.7f, 0.7f, 210, 225, 240, true);

        double innerMaxX = cx + halfW - wThick - 0.14;
        double innerMinZ = cz - halfD + wThick + 0.14;

        placeInteriorProp(cell, HorrorModelPool.get("sofa01"), 1.08, -90.0f, floorY,
                null, null, cx + (rotStep % 2 == 0 ? -0.25 : 0.25),
                innerMinZ, null, null);

        placeInteriorProp(cell, HorrorModelPool.get("table01"), 0.84, -90.0f, floorY,
                null, innerMaxX, null,
                null, null, cz + 0.15);

        return new Box(cx - halfW - over, floorY - 0.5, cz - halfD - over, cx + halfW + over, roofY + ridgeH, cz + halfD + 1.2);
    }

    private static float computeTargetHeightScale(HorrorModelPool.ModelTemplate tpl, double targetMeters) {
        double rawH = tpl.localBounds.maxY - tpl.localBounds.minY;
        if (rawH < 1e-4) return 1.2f;
        return (float) (targetMeters / rawH);
    }

    private static void buildSnowAndRoadMeshes(ForestCell cell) {
        double startX = cell.gx * CHUNK_SIZE;
        double startZ = cell.gz * CHUNK_SIZE;
        double step = (double) CHUNK_SIZE / SNOW_GRID;

        double[][] hGrid = new double[SNOW_GRID + 1][SNOW_GRID + 1];
        for (int ix = 0; ix <= SNOW_GRID; ix++) {
            for (int iz = 0; iz <= SNOW_GRID; iz++) {
                hGrid[ix][iz] = getSnowHeight(startX + ix * step, startZ + iz * step);
            }
        }

        VertexBuffer snowVbo = new VertexBuffer(VertexBuffer.Usage.STATIC);
        BufferBuilder buf = Tessellator.getInstance().getBuffer();
        buf.begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_TEXTURE_COLOR_NORMAL);

        float uvScale = 12.0f / CHUNK_SIZE;

        for (int ix = 0; ix < SNOW_GRID; ix++) {
            for (int iz = 0; iz < SNOW_GRID; iz++) {
                double lx0 = ix * step;
                double lz0 = iz * step;
                double lx1 = (ix + 1) * step;
                double lz1 = (iz + 1) * step;

                double wx0 = startX + lx0, wz0 = startZ + lz0;
                double wx1 = startX + lx1, wz1 = startZ + lz1;

                double h00 = hGrid[ix][iz];
                double h01 = hGrid[ix][iz + 1];
                double h11 = hGrid[ix + 1][iz + 1];
                double h10 = hGrid[ix + 1][iz];

                Vec3d n00 = computeSnowNormal(wx0, wz0);
                Vec3d n01 = computeSnowNormal(wx0, wz1);
                Vec3d n11 = computeSnowNormal(wx1, wz1);
                Vec3d n10 = computeSnowNormal(wx1, wz0);

                int c00 = computeSnowShade(h00);
                int c01 = computeSnowShade(h01);
                int c11 = computeSnowShade(h11);
                int c10 = computeSnowShade(h10);

                float u0 = (float) (lx0 * uvScale);
                float v0 = (float) (lz0 * uvScale);
                float u1 = (float) (lx1 * uvScale);
                float v1 = (float) (lz1 * uvScale);

                emitSnowVert(buf, lx0, h00, lz0, u0, v0, n00, c00);
                emitSnowVert(buf, lx0, h01, lz1, u0, v1, n01, c01);
                emitSnowVert(buf, lx1, h11, lz1, u1, v1, n11, c11);

                emitSnowVert(buf, lx0, h00, lz0, u0, v0, n00, c00);
                emitSnowVert(buf, lx1, h11, lz1, u1, v1, n11, c11);
                emitSnowVert(buf, lx1, h10, lz0, u1, v0, n10, c10);

                Vec3d w00 = new Vec3d(wx0, FOREST_Y + h00, wz0);
                Vec3d w01 = new Vec3d(wx0, FOREST_Y + h01, wz1);
                Vec3d w11 = new Vec3d(wx1, FOREST_Y + h11, wz1);
                Vec3d w10 = new Vec3d(wx1, FOREST_Y + h10, wz0);

                cell.staticTris.add(new MapCollision.Triangle(w00, w01, w11));
                cell.staticTris.add(new MapCollision.Triangle(w00, w11, w10));
            }
        }

        snowVbo.bind();
        snowVbo.upload(buf.end());
        VertexBuffer.unbind();
        cell.snowVbo = snowVbo;

        int segs = 24;
        double segLen = (double) CHUNK_SIZE / segs;
        double roadHalf = 2.2;
        boolean hasRoadInChunk = false;
        for (int s = 0; s <= segs; s++) {
            double rx = getRoadCenterX(startZ + s * segLen);
            if (rx >= startX - 4.0 && rx <= startX + CHUNK_SIZE + 4.0) {
                hasRoadInChunk = true;
                break;
            }
        }

        if (hasRoadInChunk) {
            VertexBuffer roadVbo = new VertexBuffer(VertexBuffer.Usage.STATIC);
            BufferBuilder rBuf = Tessellator.getInstance().getBuffer();
            rBuf.begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_TEXTURE_COLOR_NORMAL);

            for (int s = 0; s < segs; s++) {
                double wz0 = startZ + s * segLen;
                double wz1 = startZ + (s + 1) * segLen;
                double rx0 = getRoadCenterX(wz0);
                double rx1 = getRoadCenterX(wz1);

                double lx0L = rx0 - roadHalf - startX;
                double lx0R = rx0 + roadHalf - startX;
                double lx1L = rx1 - roadHalf - startX;
                double lx1R = rx1 + roadHalf - startX;
                double lz0 = s * segLen;
                double lz1 = (s + 1) * segLen;

                double y0L = getSnowHeight(rx0 - roadHalf, wz0) - 0.015;
                double y0R = getSnowHeight(rx0 + roadHalf, wz0) - 0.015;
                double y1L = getSnowHeight(rx1 - roadHalf, wz1) - 0.015;
                double y1R = getSnowHeight(rx1 + roadHalf, wz1) - 0.015;

                float v0 = (float) (s * 0.5);
                float v1 = (float) ((s + 1) * 0.5);

                rBuf.vertex((float) lx0L, (float) y0L, (float) lz0).texture(0f, v0).color(195, 200, 210, 255).normal(0, 1, 0).next();
                rBuf.vertex((float) lx1L, (float) y1L, (float) lz1).texture(0f, v1).color(195, 200, 210, 255).normal(0, 1, 0).next();
                rBuf.vertex((float) lx1R, (float) y1R, (float) lz1).texture(1f, v1).color(195, 200, 210, 255).normal(0, 1, 0).next();

                rBuf.vertex((float) lx0L, (float) y0L, (float) lz0).texture(0f, v0).color(195, 200, 210, 255).normal(0, 1, 0).next();
                rBuf.vertex((float) lx1R, (float) y1R, (float) lz1).texture(1f, v1).color(195, 200, 210, 255).normal(0, 1, 0).next();
                rBuf.vertex((float) lx0R, (float) y0R, (float) lz0).texture(1f, v0).color(195, 200, 210, 255).normal(0, 1, 0).next();
            }

            roadVbo.bind();
            roadVbo.upload(rBuf.end());
            VertexBuffer.unbind();
            cell.roadVbo = roadVbo;
        }
    }

    private static Vec3d computeSnowNormal(double wx, double wz) {
        double eps = 0.35;
        double hL = getSnowHeight(wx - eps, wz);
        double hR = getSnowHeight(wx + eps, wz);
        double hD = getSnowHeight(wx, wz - eps);
        double hU = getSnowHeight(wx, wz + eps);
        return new Vec3d(hL - hR, 2.0 * eps, hD - hU).normalize();
    }

    private static int computeSnowShade(double h) {
        return (int) MathHelper.clamp(180.0 + h * 50.0, 175.0, 255.0);
    }

    private static void emitSnowVert(BufferBuilder buf, double x, double y, double z,
                                     float u, float v, Vec3d n, int shade) {
        int r = (int) (shade * 0.92f);
        int g = (int) (shade * 0.96f);
        int b = shade;
        buf.vertex((float) x, (float) y, (float) z)
                .texture(u, v)
                .color(r, g, b, 255)
                .normal((float) n.x, (float) n.y, (float) n.z)
                .next();
    }

    private static void rebuildCollision() {
        List<MapCollision.Triangle> allTris = new ArrayList<>();
        for (ForestCell cell : activeCells.values()) {
            allTris.addAll(cell.staticTris);

            for (ForestProp prop : cell.props) {
                if (!prop.hasCollision) continue;

                if (prop.isTree) {
                    addTreeTrunkCollision(allTris, prop);
                    continue;
                }

                List<Vec3d> verts = prop.template.collisionVertices;
                if (verts.isEmpty()) continue;

                double rad = Math.toRadians(prop.yawDegrees);
                double cos = Math.cos(rad);
                double sin = Math.sin(rad);

                for (int i = 0; i + 2 < verts.size(); i += 3) {
                    Vec3d a = transformPoint(verts.get(i), prop.x, prop.y, prop.z, cos, sin, prop.scale);
                    Vec3d b = transformPoint(verts.get(i + 1), prop.x, prop.y, prop.z, cos, sin, prop.scale);
                    Vec3d c = transformPoint(verts.get(i + 2), prop.x, prop.y, prop.z, cos, sin, prop.scale);
                    allTris.add(new MapCollision.Triangle(a, b, c));
                }
            }
        }
        MapCollision.setWorldTriangles(allTris);
    }

    private static void addTreeTrunkCollision(List<MapCollision.Triangle> out, ForestProp tree) {
        double cx = (tree.worldBounds.minX + tree.worldBounds.maxX) * 0.5;
        double cz = (tree.worldBounds.minZ + tree.worldBounds.maxZ) * 0.5;
        double r = 0.36 * tree.scale;
        double y0 = tree.worldBounds.minY;
        double y1 = Math.min(tree.worldBounds.maxY, y0 + 5.5);

        Vec3d p00 = new Vec3d(cx - r, y0, cz - r);
        Vec3d p10 = new Vec3d(cx + r, y0, cz - r);
        Vec3d p11 = new Vec3d(cx + r, y0, cz + r);
        Vec3d p01 = new Vec3d(cx - r, y0, cz + r);

        Vec3d q00 = new Vec3d(cx - r, y1, cz - r);
        Vec3d q10 = new Vec3d(cx + r, y1, cz - r);
        Vec3d q11 = new Vec3d(cx + r, y1, cz + r);
        Vec3d q01 = new Vec3d(cx - r, y1, cz + r);

        out.add(new MapCollision.Triangle(p01, p11, q11));
        out.add(new MapCollision.Triangle(p01, q11, q01));
        out.add(new MapCollision.Triangle(p10, p00, q00));
        out.add(new MapCollision.Triangle(p10, q00, q10));
        out.add(new MapCollision.Triangle(p00, p01, q01));
        out.add(new MapCollision.Triangle(p00, q01, q00));
        out.add(new MapCollision.Triangle(p11, p10, q10));
        out.add(new MapCollision.Triangle(p11, q10, q11));
    }

    private static Vec3d transformPoint(Vec3d v, double ox, double oy, double oz, double cos, double sin, float scale) {
        double sx = v.x * scale;
        double sy = v.y * scale;
        double sz = v.z * scale;
        double rx = sx * cos + sz * sin;
        double rz = -sx * sin + sz * cos;
        return new Vec3d(rx + ox, sy + oy, rz + oz);
    }

    private static Box transformBox(Box b, double ox, double oy, double oz, float yawDeg, float scale) {
        double rad = Math.toRadians(yawDeg);
        double cos = Math.cos(rad), sin = Math.sin(rad);
        Vec3d[] corners = {
                new Vec3d(b.minX, b.minY, b.minZ), new Vec3d(b.maxX, b.minY, b.minZ),
                new Vec3d(b.minX, b.maxY, b.minZ), new Vec3d(b.maxX, b.maxY, b.minZ),
                new Vec3d(b.minX, b.minY, b.maxZ), new Vec3d(b.maxX, b.minY, b.maxZ),
                new Vec3d(b.minX, b.maxY, b.maxZ), new Vec3d(b.maxX, b.maxY, b.maxZ)
        };
        double minX = Double.MAX_VALUE, minY = Double.MAX_VALUE, minZ = Double.MAX_VALUE;
        double maxX = -Double.MAX_VALUE, maxY = -Double.MAX_VALUE, maxZ = -Double.MAX_VALUE;
        for (Vec3d c : corners) {
            Vec3d w = transformPoint(c, ox, oy, oz, cos, sin, scale);
            minX = Math.min(minX, w.x); maxX = Math.max(maxX, w.x);
            minY = Math.min(minY, w.y); maxY = Math.max(maxY, w.y);
            minZ = Math.min(minZ, w.z); maxZ = Math.max(maxZ, w.z);
        }
        return new Box(minX, minY, minZ, maxX, maxY, maxZ);
    }

    private static void bindModelShader(boolean flashlightOn) {
        if (ModShaders.csModelShader != null) {
            RenderSystem.setShader(ModShaders::getActiveModelShader);

            var uDepth = ModShaders.csModelShader.getUniform("IsDepthLevel");
            if (uDepth != null) uDepth.set(0.0f);

            var uFlash = ModShaders.csModelShader.getUniform("FlashlightOn");
            if (uFlash != null) uFlash.set(flashlightOn ? 1.0f : 0.0f);

            var uFog = ModShaders.csModelShader.getUniform("FogEnd");
            if (uFog != null) uFog.set(24.0f);

            var uAmb = ModShaders.csModelShader.getUniform("AmbientLevel");
            if (uAmb != null) uAmb.set(0.024f);
        } else {
            RenderSystem.setShader(GameRenderer::getPositionTexColorNormalProgram);
        }
    }

    public static void render(MatrixStack matrices, Vec3d cam, Matrix4f proj, boolean flashlightOn) {
        bindModelShader(flashlightOn);
        RenderSystem.enableDepthTest();
        RenderSystem.disableCull();

        for (ForestCell cell : activeCells.values()) {
            double cellX = cell.gx * CHUNK_SIZE;
            double cellZ = cell.gz * CHUNK_SIZE;

            matrices.push();
            matrices.translate(cellX - cam.x, FOREST_Y - cam.y, cellZ - cam.z);
            Matrix4f cellMat = matrices.peek().getPositionMatrix();

            if (cell.snowVbo != null) {
                RenderSystem.setShaderTexture(0, TEX_SNOW);
                cell.snowVbo.bind();
                cell.snowVbo.draw(cellMat, proj, RenderSystem.getShader());
                VertexBuffer.unbind();
            }

            if (cell.roadVbo != null) {
                RenderSystem.setShaderTexture(0, TEX_ROAD);
                cell.roadVbo.bind();
                cell.roadVbo.draw(cellMat, proj, RenderSystem.getShader());
                VertexBuffer.unbind();
            }
            matrices.pop();

            if (cell.structWoodVbo != null || cell.structFloorVbo != null
                    || cell.structGlassVbo != null || cell.structDoorVbo != null) {
                matrices.push();
                matrices.translate(-cam.x, -cam.y, -cam.z);
                Matrix4f worldMat = matrices.peek().getPositionMatrix();

                drawVbo(cell.structWoodVbo, TEX_WOOD, worldMat, proj);
                drawVbo(cell.structFloorVbo, TEX_FLOOR, worldMat, proj);
                drawVbo(cell.structGlassVbo, TEX_GLASS, worldMat, proj);
                drawVbo(cell.structDoorVbo, TEX_DOOR, worldMat, proj);
                matrices.pop();
            }

            if (cell.anomalyVbo != null) {
                matrices.push();
                matrices.translate(-cam.x, -cam.y, -cam.z);
                Matrix4f worldMat = matrices.peek().getPositionMatrix();
                RenderSystem.setShader(GameRenderer::getPositionColorProgram);
                cell.anomalyVbo.bind();
                cell.anomalyVbo.draw(worldMat, proj, RenderSystem.getShader());
                VertexBuffer.unbind();
                bindModelShader(flashlightOn);
                matrices.pop();
            }

            for (ForestProp prop : cell.props) {
                double dx = prop.x - cam.x;
                double dz = prop.z - cam.z;
                if (dx * dx + dz * dz > CULL_DIST_SQ) continue;

                matrices.push();
                matrices.translate(dx, prop.y - cam.y, dz);
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(prop.yawDegrees));
                if (prop.pitchDegrees != 0f) {
                    matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(prop.pitchDegrees));
                }
                if (prop.rollDegrees != 0f) {
                    matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(prop.rollDegrees));
                }
                matrices.scale(prop.scale, prop.scale, prop.scale);
                Matrix4f propMat = matrices.peek().getPositionMatrix();

                for (HorrorModelPool.MeshBatch batch : prop.template.meshes) {
                    if (batch.textureId == null) continue;
                    RenderSystem.setShaderTexture(0, batch.textureId);
                    batch.vbo.bind();
                    batch.vbo.draw(propMat, proj, RenderSystem.getShader());
                    VertexBuffer.unbind();
                }
                matrices.pop();
            }
        }

        renderSnowfall(matrices, cam);
        RenderSystem.enableCull();
    }

    private static void drawVbo(VertexBuffer vbo, Identifier tex, Matrix4f mat, Matrix4f proj) {
        if (vbo == null) return;
        RenderSystem.setShaderTexture(0, tex);
        vbo.bind();
        vbo.draw(mat, proj, RenderSystem.getShader());
        VertexBuffer.unbind();
    }

    private static void renderSnowfall(MatrixStack matrices, Vec3d cam) {
        if (!snowInitialized) {
            Random rng = new Random(774411L);
            for (int i = 0; i < SNOW_COUNT; i++) {
                snowX[i] = (rng.nextFloat() - 0.5f) * 38.0f;
                snowY[i] = rng.nextFloat() * 18.0f;
                snowZ[i] = (rng.nextFloat() - 0.5f) * 38.0f;
                snowSpeed[i] = 1.2f + rng.nextFloat() * 2.2f;
                snowPhase[i] = rng.nextFloat() * 6.283f;
            }
            snowInitialized = true;
        }

        double timeSec = System.nanoTime() * 1e-9;
        float radius = 19.0f;
        float span = radius * 2.0f;
        float heightSpan = 16.0f;

        float gust = 1.0f + 0.65f * (float) Math.sin(timeSec * 0.43) + 0.35f * (float) Math.cos(timeSec * 1.17);
        float globalDriftX = (float) (timeSec * 1.35 + Math.sin(timeSec * 0.55) * 2.2);
        float globalDriftZ = (float) (timeSec * 0.85 + Math.cos(timeSec * 0.47) * 1.9);

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(false);
        RenderSystem.setShaderTexture(0, TEX_SNOW);

        Matrix4f mat = matrices.peek().getPositionMatrix();
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_TEXTURE_COLOR_NORMAL);

        for (int i = 0; i < SNOW_COUNT; i++) {
            float p = snowPhase[i];
            float fall = (float) (timeSec * snowSpeed[i]);

            float swirlX = (float) (Math.sin(timeSec * 1.9 + p + snowY[i] * 0.4) * 0.85 * gust);
            float swirlZ = (float) (Math.cos(timeSec * 1.6 + p * 1.3 + snowX[i] * 0.3) * 0.85 * gust);

            float rx = wrapCoord((float) (snowX[i] + globalDriftX * (0.7f + 0.3f * Math.sin(p)) + swirlX - cam.x), span);
            float ry = wrapCoord((float) (snowY[i] - fall - cam.y), heightSpan);
            float rz = wrapCoord((float) (snowZ[i] + globalDriftZ * (0.7f + 0.3f * Math.cos(p)) + swirlZ - cam.z), span);

            float distSq = rx * rx + ry * ry + rz * rz;
            if (distSq > radius * radius || distSq < 0.35f) continue;

            float fade = 1.0f - (float) Math.sqrt(distSq) / radius;
            int alpha = (int) ((155 + 45 * Math.sin(p * 2.0f)) * fade);
            if (alpha <= 5) continue;

            float s = 0.016f + (snowSpeed[i] / 3.3f) * 0.026f;
            float slant = 0.012f * gust;

            buf.vertex(mat, rx - s, ry - s, rz).texture(0.1f, 0.1f).color(228, 236, 250, alpha).normal(0, 1, 0).next();
            buf.vertex(mat, rx + s, ry - s, rz).texture(0.3f, 0.1f).color(228, 236, 250, alpha).normal(0, 1, 0).next();
            buf.vertex(mat, rx + s + slant, ry + s, rz + slant).texture(0.3f, 0.3f).color(228, 236, 250, alpha).normal(0, 1, 0).next();

            buf.vertex(mat, rx - s, ry - s, rz).texture(0.1f, 0.1f).color(228, 236, 250, alpha).normal(0, 1, 0).next();
            buf.vertex(mat, rx + s + slant, ry + s, rz + slant).texture(0.3f, 0.3f).color(228, 236, 250, alpha).normal(0, 1, 0).next();
            buf.vertex(mat, rx - s + slant, ry + s, rz + slant).texture(0.1f, 0.3f).color(228, 236, 250, alpha).normal(0, 1, 0).next();

            buf.vertex(mat, rx, ry - s, rz - s).texture(0.1f, 0.1f).color(228, 236, 250, alpha).normal(0, 1, 0).next();
            buf.vertex(mat, rx, ry - s, rz + s).texture(0.3f, 0.1f).color(228, 236, 250, alpha).normal(0, 1, 0).next();
            buf.vertex(mat, rx + slant, ry + s, rz + s + slant).texture(0.3f, 0.3f).color(228, 236, 250, alpha).normal(0, 1, 0).next();

            buf.vertex(mat, rx, ry - s, rz - s).texture(0.1f, 0.1f).color(228, 236, 250, alpha).normal(0, 1, 0).next();
            buf.vertex(mat, rx + slant, ry + s, rz + s + slant).texture(0.3f, 0.3f).color(228, 236, 250, alpha).normal(0, 1, 0).next();
            buf.vertex(mat, rx + slant, ry + s, rz - s + slant).texture(0.1f, 0.3f).color(228, 236, 250, alpha).normal(0, 1, 0).next();
        }

        tess.draw();
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
    }

    private static float wrapCoord(float val, float span) {
        float half = span * 0.5f;
        float mod = (val + half) % span;
        if (mod < 0) mod += span;
        return mod - half;
    }
}