package com.example.cscraft.client.horror;

import com.example.cscraft.client.ModShaders;
import com.example.cscraft.client.collision.MapCollision;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gl.VertexBuffer;
import net.minecraft.client.render.*;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public class LiminalInteriorManager {

    public static final double INTERIOR_Y = 200.0;

    private static final Identifier TEX_WALL  = new Identifier("cscraft", "textures/horror/pod_wall.png");
    private static final Identifier TEX_FLOOR = new Identifier("cscraft", "textures/horror/pod_floor.png");
    private static final Identifier TEX_CEIL  = new Identifier("cscraft", "textures/horror/pod_ceil.png");
    private static final Identifier TEX_DOOR  = new Identifier("cscraft", "textures/horror/pod_door.png");

    public static class InteriorDoor {
        public final Box bounds;
        public final boolean isExitToStreet;
        public final boolean isLocked;

        public InteriorDoor(Box bounds, boolean isExitToStreet, boolean isLocked) {
            this.bounds = bounds;
            this.isExitToStreet = isExitToStreet;
            this.isLocked = isLocked;
        }
    }

    public static class InteriorProp {
        public final HorrorModelPool.ModelTemplate template;
        public final double x, y, z;
        public final float yawDegrees;
        public final float scale;

        public InteriorProp(HorrorModelPool.ModelTemplate template, double x, double y, double z,
                            float yawDegrees, float scale) {
            this.template = template;
            this.x = x;
            this.y = y;
            this.z = z;
            this.yawDegrees = yawDegrees;
            this.scale = scale;
        }
    }

    private static VertexBuffer wallVbo;
    private static VertexBuffer floorVbo;
    private static VertexBuffer ceilVbo;
    private static VertexBuffer doorVbo;
    private static boolean hasMesh = false;

    public static Vec3d spawnPoint = new Vec3d(2.0, INTERIOR_Y + 0.1, 2.0);
    public static final List<InteriorDoor> doors = new ArrayList<>();
    public static final List<InteriorProp> props = new ArrayList<>();


    public static int depthLevel = 0;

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

        private void addVert(Vec3d p, float u, float v, float nx, float ny, float nz, int r, int g, int b) {
            verts.add(new float[]{(float) p.x, (float) p.y, (float) p.z, u, v, nx, ny, nz, r, g, b});
        }

        VertexBuffer upload() {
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

    public static void resetDepth() {
        depthLevel = 0;
    }

    public static void generateNewRoom(long seed) {
        disposeBuffers();
        doors.clear();
        props.clear();
        depthLevel++;

        Random rng = new Random(seed ^ (depthLevel * 99991L));
        float weirdness = Math.min(1.5f, (depthLevel - 1) * 0.28f);

        int roomType;
        if (depthLevel == 1) {
            roomType = rng.nextFloat() < 0.75f ? 0 : 1;
        } else {
            roomType = rng.nextInt(3);
        }

        QuadBuilder walls = new QuadBuilder();
        QuadBuilder floors = new QuadBuilder();
        QuadBuilder ceils = new QuadBuilder();
        QuadBuilder doorQuads = new QuadBuilder();

        double y0 = INTERIOR_Y;

        if (roomType == 0) {

            double w = 6.0 + (weirdness > 0.3f ? (rng.nextDouble() - 0.3) * 2.5 * weirdness : 0.0);
            double len = 11.2 + (weirdness > 0.4f ? rng.nextDouble() * 4.0 * weirdness : 0.0);
            double halfFloorH = 1.8;

            int flights = 3 + Math.min(5, (depthLevel - 1) + rng.nextInt(2));
            double extraSkyVoid = (depthLevel >= 3) ? (2.5 + rng.nextDouble() * 5.0 * weirdness) : 0.0;
            double totalH = flights * halfFloorH + 3.2 + extraSkyVoid;

            addFloor(floors, 0, y0, 0, w, len, 3f, 5f);
            addCeiling(ceils, 0, y0 + totalH, 0, w, len, 3f, 5f);
            buildRectRoomShell(walls, 0, y0, 0, w, len, totalH);

            double zLandingA0 = 0.0, zLandingA1 = 3.4;
            double zLandingB0 = len - 3.4, zLandingB1 = len;
            double stairW = Math.min(2.9, w * 0.44);

            boolean firstDoorExits = (depthLevel <= 2) || (rng.nextFloat() < 0.35f);
            placeFramedDoor(doorQuads, walls, ceils, w - 1.9, y0, 0.04, 1.0, 2.0, 0, firstDoorExits, false);
            spawnPoint = new Vec3d(w - 1.4, y0 + 0.1, 1.8);

            float junkChance = Math.min(0.85f, 0.40f + depthLevel * 0.10f);
            if (rng.nextFloat() < junkChance) {
                tryPlaceJunk(0.65 + rng.nextDouble() * 0.8, y0, 0.65 + rng.nextDouble() * 1.2, rng);
            }
            if (rng.nextFloat() < junkChance) {
                tryPlaceJunk(0.75 + rng.nextDouble() * (w - 1.5), y0, len - 0.75 - rng.nextDouble() * 1.5, rng);
            }

            for (int f = 0; f < flights; f++) {
                double yLow = y0 + f * halfFloorH;
                double yHigh = yLow + halfFloorH;
                boolean goingForward = (f % 2 == 0);

                boolean leftSide = (weirdness > 0.6f && rng.nextFloat() < 0.3f) ? rng.nextBoolean() : goingForward;
                double sx0 = leftSide ? 0.0 : (w - stairW);
                double sx1 = sx0 + stairW;

                if (goingForward) {
                    addSlab(floors, walls, ceils, 0, yHigh, zLandingB0, w, zLandingB1, 0.30);
                    buildOpenStairFlight(floors, walls, ceils, sx0, sx1, zLandingA1, zLandingB0, yLow, yHigh, true);

                    float exitChance = Math.max(0.08f, 0.35f - depthLevel * 0.05f);
                    placeFramedDoor(doorQuads, walls, ceils, 0.9, yHigh, len - 0.04, 1.0, 2.0, 2, false, rng.nextFloat() < 0.35f);
                    placeFramedDoor(doorQuads, walls, ceils, w - 1.9, yHigh, len - 0.04, 1.0, 2.0, 2, rng.nextFloat() < exitChance, false);

                    if (rng.nextFloat() < junkChance) {
                        double jx = leftSide ? (w - 0.55) : 0.55;
                        tryPlaceJunk(jx, yHigh, zLandingB0 + 0.55 + rng.nextDouble() * 1.6, rng);
                    }
                    if (rng.nextFloat() < junkChance * 0.7f) {
                        tryPlaceJunk(w * 0.5 + (rng.nextDouble() - 0.5) * 0.8, yHigh, len - 0.55, rng);
                    }
                } else {
                    addSlab(floors, walls, ceils, 0, yHigh, zLandingA0, w, zLandingA1, 0.30);
                    buildOpenStairFlight(floors, walls, ceils, sx0, sx1, zLandingB0, zLandingA1, yLow, yHigh, false);

                    float exitChance = Math.max(0.08f, 0.35f - depthLevel * 0.05f);
                    placeFramedDoor(doorQuads, walls, ceils, 0.9, yHigh, 0.04, 1.0, 2.0, 0, rng.nextFloat() < exitChance, false);
                    placeFramedDoor(doorQuads, walls, ceils, w - 1.9, yHigh, 0.04, 1.0, 2.0, 0, false, rng.nextFloat() < 0.35f);

                    if (rng.nextFloat() < junkChance) {
                        double jx = leftSide ? (w - 0.55) : 0.55;
                        tryPlaceJunk(jx, yHigh, zLandingA1 - 0.55 - rng.nextDouble() * 1.6, rng);
                    }
                    if (rng.nextFloat() < junkChance * 0.7f) {
                        tryPlaceJunk(w * 0.5 + (rng.nextDouble() - 0.5) * 0.8, yHigh, 0.55, rng);
                    }
                }
            }

            if (depthLevel >= 2) {
                int fakeDoors = Math.min(8, depthLevel * 2);
                for (int fd = 0; fd < fakeDoors; fd++) {
                    double fy = y0 + 1.5 + rng.nextDouble() * (totalH - 3.8);
                    double fz = 2.0 + rng.nextDouble() * (len - 4.0);
                    if (rng.nextBoolean()) {
                        placeFakeWallDoor(doorQuads, walls, ceils, 0.04, fy, fz, 1.0, 2.0, 1);
                    } else {
                        placeFakeWallDoor(doorQuads, walls, ceils, w - 0.04, fy, fz, 1.0, 2.0, 3);
                    }
                }
            }

        } else if (roomType == 1) {

            double wStart = 4.0;
            double wEnd = (depthLevel == 1) ? wStart : Math.max(2.1, wStart + (rng.nextDouble() - 0.35) * 5.5 * weirdness);
            double len = 14.0 + (depthLevel - 1) * 5.0 + rng.nextDouble() * 8.0 * weirdness;
            double hStart = 3.3;
            double hEnd = (depthLevel <= 2) ? hStart : Math.max(2.3, hStart + (rng.nextDouble() - 0.3) * 4.5 * weirdness);

            double x0Start = 0.0, x1Start = wStart;
            double x0End = (wStart - wEnd) * 0.5;
            double x1End = x0End + wEnd;

            floors.addQuad(
                    new Vec3d(x0End, y0, len), new Vec3d(x1End, y0, len),
                    new Vec3d(x1Start, y0, 0), new Vec3d(x0Start, y0, 0),
                    0f, 0f, 2f, (float) (len * 0.5), 190, 190, 190, true
            );
            ceils.addQuad(
                    new Vec3d(x0Start, y0 + hStart, 0), new Vec3d(x1Start, y0 + hStart, 0),
                    new Vec3d(x1End, y0 + hEnd, len), new Vec3d(x0End, y0 + hEnd, len),
                    0f, 0f, 2f, (float) (len * 0.5), 140, 140, 140, true
            );

            addWall(walls, x0Start, y0, 0, x1Start, y0 + hStart, 0, 2f, 1.6f, 185, true);
            addWall(walls, x1End, y0, len, x0End, y0 + hEnd, len, 2f, 1.6f, 185, true);
            addWall(walls, x0End, y0, len, x0Start, y0 + hStart, 0, (float) (len * 0.5), 1.6f, 170, true);
            addWall(walls, x1Start, y0, 0, x1End, y0 + hEnd, len, (float) (len * 0.5), 1.6f, 170, true);

            spawnPoint = new Vec3d(wStart * 0.5, y0 + 0.1, 1.6);

            placeFramedDoor(doorQuads, walls, ceils, (wStart - 1.0) * 0.5, y0, 0.04, 1.0, 2.0, 0, depthLevel <= 2, false);
            placeFramedDoor(doorQuads, walls, ceils, x0End + (wEnd - 1.0) * 0.5, y0, len - 0.04, 1.0, 2.0, 2, rng.nextFloat() < 0.25f, false);

            if (Math.abs(wStart - wEnd) < 0.05) {
                for (double dz = 5.0; dz < len - 3.0; dz += 5.5) {
                    if (rng.nextBoolean()) {
                        placeFramedDoor(doorQuads, walls, ceils, 0.04, y0, dz, 1.0, 2.0, 1, false, rng.nextFloat() < 0.35f);
                    } else {
                        placeFramedDoor(doorQuads, walls, ceils, wStart - 0.04, y0, dz, 1.0, 2.0, 3, rng.nextFloat() < 0.2f, false);
                    }
                }
            }

            int junkCount = 2 + rng.nextInt(2 + depthLevel);
            for (int j = 0; j < junkCount; j++) {
                double frac = 0.15 + rng.nextDouble() * 0.75;
                double jz = frac * len;
                double curX0 = x0Start + (x0End - x0Start) * frac;
                double curX1 = x1Start + (x1End - x1Start) * frac;
                double jx = rng.nextBoolean() ? (curX0 + 0.45) : (curX1 - 0.45);
                tryPlaceJunk(jx, y0, jz, rng);
            }

        } else {
            // === ТИП 2: ЛИМИНАЛЬНЫЙ ЗАЛ (БЕЗ СТОЛБОВ) ===
            double sX = 6.4 + rng.nextDouble() * 5.0 * weirdness;
            double sZ = 6.4 + rng.nextDouble() * 5.0 * weirdness;
            double h = 3.4 + (depthLevel >= 2 ? rng.nextDouble() * 4.5 * weirdness : 0.0);

            addFloor(floors, 0, y0, 0, sX, sZ, (float) (sX * 0.5), (float) (sZ * 0.5));
            addCeiling(ceils, 0, y0 + h, 0, sX, sZ, (float) (sX * 0.5), (float) (sZ * 0.5));
            buildRectRoomShell(walls, 0, y0, 0, sX, sZ, h);

            spawnPoint = new Vec3d(1.6, y0 + 0.1, 1.6);

            int doorsPerWall = (depthLevel >= 4) ? 2 : 1;
            int exitWall = rng.nextInt(4);
            for (int d = 0; d < doorsPerWall; d++) {
                double offset = (doorsPerWall == 1) ? 0.5 : (0.28 + d * 0.44);
                double posX = Math.max(0.8, Math.min(sX - 1.8, sX * offset - 0.5));
                double posZ = Math.max(0.8, Math.min(sZ - 1.8, sZ * offset - 0.5));

                placeFramedDoor(doorQuads, walls, ceils, posX, y0, 0.04, 1.0, 2.0, 0, exitWall == 0 && d == 0, false);
                placeFramedDoor(doorQuads, walls, ceils, posX, y0, sZ - 0.04, 1.0, 2.0, 2, exitWall == 1 && d == 0, false);
                placeFramedDoor(doorQuads, walls, ceils, 0.04, y0, posZ, 1.0, 2.0, 1, exitWall == 2 && d == 0, false);
                placeFramedDoor(doorQuads, walls, ceils, sX - 0.04, y0, posZ, 1.0, 2.0, 3, exitWall == 3 && d == 0, false);
            }

            int junkCount = 2 + rng.nextInt(3 + depthLevel);
            for (int j = 0; j < junkCount; j++) {
                double jx = 0.55 + rng.nextDouble() * (sX - 1.1);
                double jz = 0.55 + rng.nextDouble() * (sZ - 1.1);
                tryPlaceJunk(jx, y0, jz, rng);
            }
        }

        wallVbo = walls.upload();
        floorVbo = floors.upload();
        ceilVbo = ceils.upload();
        doorVbo = doorQuads.upload();
        hasMesh = true;

        List<MapCollision.Triangle> combined = new ArrayList<>();
        combined.addAll(walls.tris);
        combined.addAll(floors.tris);
        combined.addAll(ceils.tris);
        combined.addAll(doorQuads.tris);
        MapCollision.setWorldTriangles(combined);
    }

    private static void tryPlaceJunk(double x, double floorY, double z, Random rng) {
        HorrorModelPool.ModelTemplate junkTpl = HorrorModelPool.get("junk");
        if (junkTpl == null) return;

        if (Math.abs(floorY - spawnPoint.y) < 1.0 && Math.hypot(x - spawnPoint.x, z - spawnPoint.z) < 1.45) {
            return;
        }

        for (InteriorDoor door : doors) {
            if (Math.abs(floorY - door.bounds.minY) < 1.0) {
                double dcx = (door.bounds.minX + door.bounds.maxX) * 0.5;
                double dcz = (door.bounds.minZ + door.bounds.maxZ) * 0.5;
                if (Math.hypot(x - dcx, z - dcz) < 1.15) {
                    return;
                }
            }
        }

        for (InteriorProp existing : props) {
            if (Math.abs(floorY - existing.y) < 1.0 && Math.hypot(x - existing.x, z - existing.z) < 0.85) {
                return;
            }
        }

        float scale = 1.15f + rng.nextFloat() * 0.45f;
        double wy = floorY - (junkTpl.localBounds.minY * scale);
        float yaw = rng.nextFloat() * 360.0f;
        props.add(new InteriorProp(junkTpl, x, wy, z, yaw, scale));
    }

    private static void addSlab(QuadBuilder floors, QuadBuilder walls, QuadBuilder ceils,
                                double x0, double yTop, double z0, double x1, double z1, double thickness) {
        double yBot = yTop - thickness;
        double w = x1 - x0;
        double d = z1 - z0;
        addFloor(floors, x0, yTop, z0, w, d, (float) (w * 0.5), (float) (d * 0.5));
        addCeiling(ceils, x0, yBot, z0, w, d, (float) (w * 0.5), (float) (d * 0.5));
        addWall(walls, x0, yBot, z0, x1, yTop, z0, (float) (w * 0.5), 0.25f, 135, true);
        addWall(walls, x1, yBot, z1, x0, yTop, z1, (float) (w * 0.5), 0.25f, 135, true);
    }

    private static void buildOpenStairFlight(QuadBuilder floors, QuadBuilder walls, QuadBuilder ceils,
                                             double x0, double x1, double zStart, double zEnd,
                                             double yStart, double yEnd, boolean forwardZ) {
        int steps = 10;
        double dz = (zEnd - zStart) / steps;
        double dy = (yEnd - yStart) / steps;

        for (int i = 0; i < steps; i++) {
            double sz0 = zStart + i * dz;
            double sz1 = sz0 + dz;
            double syBot = yStart + i * dy;
            double syTop = syBot + dy;

            double minZ = Math.min(sz0, sz1);
            double maxZ = Math.max(sz0, sz1);

            walls.addQuad(
                    new Vec3d(x0, syBot, sz0), new Vec3d(x1, syBot, sz0),
                    new Vec3d(x1, syTop, sz0), new Vec3d(x0, syTop, sz0),
                    0f, 0f, 1.5f, 0.2f, 160, 160, 160, false
            );

            floors.addQuad(
                    new Vec3d(x0, syTop, maxZ), new Vec3d(x1, syTop, maxZ),
                    new Vec3d(x1, syTop, minZ), new Vec3d(x0, syTop, minZ),
                    0f, 0f, 1.5f, 0.25f, 195, 195, 195, false
            );
        }

        double zMin = Math.min(zStart, zEnd);
        double zMax = Math.max(zStart, zEnd);
        double yAtZMin = forwardZ ? yStart : yEnd;
        double yAtZMax = forwardZ ? yEnd : yStart;
        double soffitDrop = 0.30;

        ceils.addQuad(
                new Vec3d(x0, yAtZMin - soffitDrop, zMin), new Vec3d(x1, yAtZMin - soffitDrop, zMin),
                new Vec3d(x1, yAtZMax - soffitDrop, zMax), new Vec3d(x0, yAtZMax - soffitDrop, zMax),
                0f, 0f, 1.5f, 2.0f, 125, 125, 125, false
        );

        double innerX = forwardZ ? x1 : x0;
        walls.addQuad(
                new Vec3d(innerX, yAtZMin - soffitDrop, zMin),
                new Vec3d(innerX, yAtZMax - soffitDrop, zMax),
                new Vec3d(innerX, yAtZMax, zMax),
                new Vec3d(innerX, yAtZMin, zMin),
                0f, 0f, 2.0f, 0.25f, 145, 145, 145, false
        );

        double ext = forwardZ ? 0.15 : -0.15;
        double z0Ext = zStart - ext;
        double z1Ext = zEnd + ext;

        if (forwardZ) {
            floors.tris.add(new MapCollision.Triangle(
                    new Vec3d(x0, yEnd, z1Ext), new Vec3d(x1, yEnd, z1Ext), new Vec3d(x1, yStart, z0Ext)
            ));
            floors.tris.add(new MapCollision.Triangle(
                    new Vec3d(x0, yEnd, z1Ext), new Vec3d(x1, yStart, z0Ext), new Vec3d(x0, yStart, z0Ext)
            ));
        } else {
            floors.tris.add(new MapCollision.Triangle(
                    new Vec3d(x0, yStart, z0Ext), new Vec3d(x1, yStart, z0Ext), new Vec3d(x1, yEnd, z1Ext)
            ));
            floors.tris.add(new MapCollision.Triangle(
                    new Vec3d(x0, yStart, z0Ext), new Vec3d(x1, yEnd, z1Ext), new Vec3d(x0, yEnd, z1Ext)
            ));
        }
    }

    private static void buildRectRoomShell(QuadBuilder walls, double x0, double y0, double z0, double w, double len, double h) {
        double x1 = x0 + w;
        double z1 = z0 + len;
        double y1 = y0 + h;
        float uW = (float) (w * 0.5);
        float uL = (float) (len * 0.5);
        float vH = (float) (h * 0.45);

        addWall(walls, x0, y0, z0, x1, y1, z0, uW, vH, 185, true);
        addWall(walls, x1, y0, z1, x0, y1, z1, uW, vH, 185, true);
        addWall(walls, x0, y0, z1, x0, y1, z0, uL, vH, 175, true);
        addWall(walls, x1, y0, z0, x1, y1, z1, uL, vH, 175, true);

        addBoxSolid(walls, walls, x0, y0, z0, x1, y0 + 0.14, z0 + 0.03, 110, false);
        addBoxSolid(walls, walls, x0, y0, z1 - 0.03, x1, y0 + 0.14, z1, 110, false);
        addBoxSolid(walls, walls, x0, y0, z0, x0 + 0.03, y0 + 0.14, z1, 110, false);
        addBoxSolid(walls, walls, x1 - 0.03, y0, z0, x1, y0 + 0.14, z1, 110, false);
    }

    private static void addFloor(QuadBuilder qb, double x, double y, double z, double w, double d, float uMax, float vMax) {
        qb.addQuad(
                new Vec3d(x, y, z + d), new Vec3d(x + w, y, z + d),
                new Vec3d(x + w, y, z), new Vec3d(x, y, z),
                0f, 0f, uMax, vMax, 190, 190, 190, true
        );
    }

    private static void addCeiling(QuadBuilder qb, double x, double y, double z, double w, double d, float uMax, float vMax) {
        qb.addQuad(
                new Vec3d(x, y, z), new Vec3d(x + w, y, z),
                new Vec3d(x + w, y, z + d), new Vec3d(x, y, z + d),
                0f, 0f, uMax, vMax, 145, 145, 145, true
        );
    }

    private static void addWall(QuadBuilder qb, double x0, double y0, double z0, double x1, double y1, double z1,
                                float uMax, float vMax, int shade, boolean solid) {
        qb.addQuad(
                new Vec3d(x0, y0, z0), new Vec3d(x1, y0, z1),
                new Vec3d(x1, y1, z1), new Vec3d(x0, y1, z0),
                0f, 0f, uMax, vMax, shade, shade, shade, solid
        );
    }

    private static void addBoxSolid(QuadBuilder sideQb, QuadBuilder topQb, double x0, double y0, double z0,
                                    double x1, double y1, double z1, int shade, boolean solid) {
        addWall(sideQb, x0, y0, z0, x1, y1, z0, 1f, 1f, shade, solid);
        addWall(sideQb, x1, y0, z1, x0, y1, z1, 1f, 1f, shade, solid);
        addWall(sideQb, x0, y0, z1, x0, y1, z0, 1f, 1f, shade - 10, solid);
        addWall(sideQb, x1, y0, z0, x1, y1, z1, 1f, 1f, shade - 10, solid);
        topQb.addQuad(
                new Vec3d(x0, y1, z1), new Vec3d(x1, y1, z1),
                new Vec3d(x1, y1, z0), new Vec3d(x0, y1, z0),
                0f, 0f, 1f, 1f, shade + 10, shade + 10, shade + 10, solid
        );
    }

    private static void placeFakeWallDoor(QuadBuilder doorQb, QuadBuilder wallQb, QuadBuilder ceilQb,
                                          double x, double y, double z, double width, double height, int dir) {
        Vec3d p0, p1, p2, p3;
        double f = 0.08;
        double dx = (dir == 1) ? 0.04 : -0.04;
        p0 = new Vec3d(x + dx, y, z);
        p1 = new Vec3d(x + dx, y, z + width);
        p2 = new Vec3d(x + dx, y + height, z + width);
        p3 = new Vec3d(x + dx, y + height, z);

        double xMin = Math.min(x, x + dx * 2.2);
        double xMax = Math.max(x, x + dx * 2.2);
        addBoxSolid(wallQb, ceilQb, xMin, y, z - f, xMax, y + height + f, z, 115, false);
        addBoxSolid(wallQb, ceilQb, xMin, y, z + width, xMax, y + height + f, z + width + f, 115, false);
        addBoxSolid(wallQb, ceilQb, xMin, y + height, z - f, xMax, y + height + f, z + width + f, 115, false);
        doorQb.addQuad(p0, p1, p2, p3, 0f, 0f, 1f, 1f, 175, 175, 175, false);
    }

    private static void placeFramedDoor(QuadBuilder doorQb, QuadBuilder wallQb, QuadBuilder ceilQb,
                                        double x, double y, double z, double width, double height,
                                        int dir, boolean isExit, boolean isLocked) {
        Vec3d p0, p1, p2, p3;
        Box trigger;
        double f = 0.08;

        if (dir == 0 || dir == 2) {
            double dz = (dir == 0) ? 0.04 : -0.04;
            p0 = new Vec3d(x, y, z + dz);
            p1 = new Vec3d(x + width, y, z + dz);
            p2 = new Vec3d(x + width, y + height, z + dz);
            p3 = new Vec3d(x, y + height, z + dz);
            trigger = new Box(x - 0.1, y, z - 0.45, x + width + 0.1, y + height, z + 0.45);

            double zMin = Math.min(z, z + dz * 2.2);
            double zMax = Math.max(z, z + dz * 2.2);
            addBoxSolid(wallQb, ceilQb, x - f, y, zMin, x, y + height + f, zMax, 115, false);
            addBoxSolid(wallQb, ceilQb, x + width, y, zMin, x + width + f, y + height + f, zMax, 115, false);
            addBoxSolid(wallQb, ceilQb, x - f, y + height, zMin, x + width + f, y + height + f, zMax, 115, false);
        } else {
            double dx = (dir == 1) ? 0.04 : -0.04;
            p0 = new Vec3d(x + dx, y, z);
            p1 = new Vec3d(x + dx, y, z + width);
            p2 = new Vec3d(x + dx, y + height, z + width);
            p3 = new Vec3d(x + dx, y + height, z);
            trigger = new Box(x - 0.45, y, z - 0.1, x + 0.45, y + height, z + width + 0.1);

            double xMin = Math.min(x, x + dx * 2.2);
            double xMax = Math.max(x, x + dx * 2.2);
            addBoxSolid(wallQb, ceilQb, xMin, y, z - f, xMax, y + height + f, z, 115, false);
            addBoxSolid(wallQb, ceilQb, xMin, y, z + width, xMax, y + height + f, z + width + f, 115, false);
            addBoxSolid(wallQb, ceilQb, xMin, y + height, z - f, xMax, y + height + f, z + width + f, 115, false);
        }

        doorQb.addQuad(p0, p1, p2, p3, 0f, 0f, 1f, 1f, 200, 200, 200, true);
        doors.add(new InteriorDoor(trigger, isExit, isLocked));
    }

    public static void render(MatrixStack matrices, Vec3d cam, Matrix4f proj) {
        if (!hasMesh) return;

        matrices.push();
        matrices.translate(-cam.x, -cam.y, -cam.z);
        Matrix4f mat = matrices.peek().getPositionMatrix();

        RenderSystem.enableDepthTest();
        RenderSystem.disableCull();
        if (ModShaders.csModelShader != null) {
            RenderSystem.setShader(ModShaders::getActiveModelShader);
        } else {
            RenderSystem.setShader(GameRenderer::getPositionTexColorNormalProgram);
        }

        drawBatch(wallVbo, TEX_WALL, mat, proj);
        drawBatch(floorVbo, TEX_FLOOR, mat, proj);
        drawBatch(ceilVbo, TEX_CEIL, mat, proj);
        drawBatch(doorVbo, TEX_DOOR, mat, proj);
        matrices.pop();

        for (InteriorProp prop : props) {
            matrices.push();
            matrices.translate(prop.x - cam.x, prop.y - cam.y, prop.z - cam.z);
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(prop.yawDegrees));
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

        RenderSystem.enableCull();
    }

    private static void drawBatch(VertexBuffer vbo, Identifier tex, Matrix4f mat, Matrix4f proj) {
        if (vbo == null) return;
        RenderSystem.setShaderTexture(0, tex);
        vbo.bind();
        vbo.draw(mat, proj, RenderSystem.getShader());
        VertexBuffer.unbind();
    }

    public static void disposeBuffers() {
        hasMesh = false;
        props.clear();
        closeSafe(wallVbo);
        closeSafe(floorVbo);
        closeSafe(ceilVbo);
        closeSafe(doorVbo);
    }

    private static void closeSafe(VertexBuffer vbo) {
        if (vbo != null) {
            try { vbo.close(); } catch (Exception ignored) {}
        }
    }
}