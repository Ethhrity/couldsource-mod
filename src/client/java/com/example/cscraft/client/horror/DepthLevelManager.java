package com.example.cscraft.client.horror;

import com.example.cscraft.client.ModShaders;
import com.example.cscraft.client.collision.MapCollision;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gl.GlUniform;
import net.minecraft.client.gl.VertexBuffer;
import net.minecraft.client.render.*;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

import java.util.*;

public class DepthLevelManager {

    public static final double DEPTH_Y = 350.0;
    private static final double CELL_SIZE = 4.6;
    private static final double ROOM_H = 3.2;

    private static final Identifier TEX_FLOOR  = new Identifier("cscraft", "textures/horror/depth_floor.png");
    private static final Identifier TEX_WALL   = new Identifier("cscraft", "textures/horror/depth_wall.png");
    private static final Identifier TEX_WINDOW = new Identifier("cscraft", "textures/horror/depth_window.png");
    private static final Identifier TEX_DOOR   = new Identifier("cscraft", "textures/horror/pod_door.png");

    public enum DoorOutcome {
        NEXT_DEPTH,
        BACK_TO_STAIRS,
        FOREST_EXIT,
        LOCKED
    }

    public static class DepthDoor {
        public final Box bounds;
        public final DoorOutcome outcome;

        public DepthDoor(Box bounds, DoorOutcome outcome) {
            this.bounds = bounds;
            this.outcome = outcome;
        }
    }

    public static class DepthComputer {
        public final Box bounds;
        public final long seed;
        public final int gx;
        public final int gz;

        public DepthComputer(Box bounds, long seed, int gx, int gz) {
            this.bounds = bounds;
            this.seed = seed;
            this.gx = gx;
            this.gz = gz;
        }
    }

    public static class DepthProp {
        public final HorrorModelPool.ModelTemplate template;
        public final double x, y, z;
        public final float yawDegrees;
        public final float scale;
        public final Box worldBounds;

        public DepthProp(HorrorModelPool.ModelTemplate template, double x, double y, double z,
                         float yawDegrees, float scale, Box worldBounds) {
            this.template = template;
            this.x = x;
            this.y = y;
            this.z = z;
            this.yawDegrees = yawDegrees;
            this.scale = scale;
            this.worldBounds = worldBounds;
        }
    }

    private static VertexBuffer floorVbo;
    private static VertexBuffer wallAndCeilVbo;
    private static VertexBuffer windowVbo;
    private static VertexBuffer doorVbo;
    private static boolean hasMesh = false;

    public static Vec3d spawnPoint = new Vec3d(2.3, DEPTH_Y + 0.1, 2.3);
    public static final List<DepthDoor> doors = new ArrayList<>();
    public static final List<DepthComputer> computers = new ArrayList<>();
    public static final List<DepthProp> props = new ArrayList<>();
    public static int subDepth = 0;

    // Состояние пароля и выхода в лес для текущего этажа
    public static String forestAccessCode = "0451";
    public static boolean doomCodeRevealed = false;
    public static boolean forestUnlocked = false;
    public static boolean[][] lastOpenGrid = null;
    public static int forestDoorGridX = -1;
    public static int forestDoorGridZ = -1;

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

    public static void reset() {
        subDepth = 0;
        disposeBuffers();
        doors.clear();
        computers.clear();
        props.clear();
        doomCodeRevealed = false;
        forestUnlocked = false;
        forestDoorGridX = -1;
        forestDoorGridZ = -1;
    }

    public static void generateNetwork(long seed) {
        disposeBuffers();
        doors.clear();
        computers.clear();
        props.clear();
        subDepth++;

        Random rng = new Random(seed ^ (subDepth * 48271L));
        forestAccessCode = String.format("%04d", 1000 + rng.nextInt(9000));
        doomCodeRevealed = false;
        forestUnlocked = false;
        forestDoorGridX = -1;
        forestDoorGridZ = -1;

        int gridW = 7;
        int gridD = 7;
        boolean[][] open = new boolean[gridW][gridD];

        int startGX = 3;
        int startGZ = 0;
        open[startGX][startGZ] = true;
        open[startGX][1] = true;
        open[startGX][2] = true;

        int walkers = 4 + rng.nextInt(3);
        int[][] dirs = {{0, 1}, {1, 0}, {-1, 0}, {0, -1}};
        for (int w = 0; w < walkers; w++) {
            int cx = (w == 0) ? startGX : (1 + rng.nextInt(gridW - 2));
            int cz = (w == 0) ? 2 : (2 + rng.nextInt(gridD - 3));
            if (!open[cx][cz]) {
                while (cx != startGX) {
                    open[cx][cz] = true;
                    cx += (startGX > cx) ? 1 : -1;
                }
            }
            int dirIdx = (w == 0) ? 0 : rng.nextInt(4);
            int steps = 5 + rng.nextInt(5);
            for (int s = 0; s < steps; s++) {
                open[cx][cz] = true;
                if (rng.nextFloat() < 0.42f) {
                    dirIdx = rng.nextInt(4);
                }
                int nx = cx + dirs[dirIdx][0];
                int nz = cz + dirs[dirIdx][1];
                if (nx >= 0 && nx < gridW && nz >= 1 && nz < gridD) {
                    cx = nx;
                    cz = nz;
                    open[cx][cz] = true;
                }
            }
        }

        List<int[]> deadEnds = collectDeadEnds(open, gridW, gridD, startGX, startGZ);

        int safetyAttempts = 0;
        while (deadEnds.size() < 2 && safetyAttempts < 20) {
            safetyAttempts++;
            int rx = rng.nextInt(gridW);
            int rz = 2 + rng.nextInt(gridD - 2);
            if (open[rx][rz]) continue;
            int adjOpen = 0;
            if (isOpen(open, rx, rz - 1)) adjOpen++;
            if (isOpen(open, rx, rz + 1)) adjOpen++;
            if (isOpen(open, rx - 1, rz)) adjOpen++;
            if (isOpen(open, rx + 1, rz)) adjOpen++;
            if (adjOpen == 1) {
                open[rx][rz] = true;
                deadEnds = collectDeadEnds(open, gridW, gridD, startGX, startGZ);
            }
        }

        lastOpenGrid = open;
        Collections.shuffle(deadEnds, rng);

        QuadBuilder floors = new QuadBuilder();
        QuadBuilder wallCeils = new QuadBuilder();
        QuadBuilder windows = new QuadBuilder();
        QuadBuilder doorQuads = new QuadBuilder();

        double y0 = DEPTH_Y;
        double y1 = y0 + ROOM_H;
        float uvTile = 2.0f;
        float wallV = 1.5f;

        spawnPoint = new Vec3d(startGX * CELL_SIZE + CELL_SIZE * 0.5, y0 + 0.1, startGZ * CELL_SIZE + 1.5);

        Map<Long, DoorOutcome> deadEndOutcomes = new HashMap<>();
        for (int i = 0; i < deadEnds.size(); i++) {
            int[] cell = deadEnds.get(i);
            long key = (((long) cell[0]) << 32) | (cell[1] & 0xFFFFFFFFL);
            if (i == 0) {
                deadEndOutcomes.put(key, DoorOutcome.FOREST_EXIT);
                forestDoorGridX = cell[0];
                forestDoorGridZ = cell[1];
            } else if (i == 1) {
                deadEndOutcomes.put(key, DoorOutcome.BACK_TO_STAIRS);
            } else if (rng.nextFloat() < 0.25f) {
                deadEndOutcomes.put(key, DoorOutcome.LOCKED);
            } else {
                deadEndOutcomes.put(key, DoorOutcome.NEXT_DEPTH);
            }
        }

        List<double[]> wallSlots = new ArrayList<>();

        for (int gx = 0; gx < gridW; gx++) {
            for (int gz = 0; gz < gridD; gz++) {
                if (!open[gx][gz]) continue;

                double x0 = gx * CELL_SIZE;
                double z0 = gz * CELL_SIZE;
                double x1 = x0 + CELL_SIZE;
                double z1 = z0 + CELL_SIZE;

                floors.addQuad(
                        new Vec3d(x0, y0, z1), new Vec3d(x1, y0, z1),
                        new Vec3d(x1, y0, z0), new Vec3d(x0, y0, z0),
                        0f, 0f, uvTile, uvTile, 215, 215, 215, true
                );
                wallCeils.addQuad(
                        new Vec3d(x0, y1, z0), new Vec3d(x1, y1, z0),
                        new Vec3d(x1, y1, z1), new Vec3d(x0, y1, z1),
                        0f, 0f, uvTile, uvTile, 175, 175, 175, true
                );

                long key = (((long) gx) << 32) | (gz & 0xFFFFFFFFL);
                DoorOutcome doorOutcome = deadEndOutcomes.get(key);

                if (!isOpen(open, gx, gz - 1)) {
                    addWall(wallCeils, x0, y0, z0, x1, y1, z0, uvTile, wallV, 200);
                    if (gx == startGX && gz == startGZ) {
                        DoorOutcome entryOut = (deadEnds.size() < 2 || rng.nextFloat() < 0.20f)
                                ? DoorOutcome.BACK_TO_STAIRS
                                : DoorOutcome.LOCKED;
                        placeDoor(doorQuads, wallCeils, x0 + (CELL_SIZE - 1.0) * 0.5, y0, z0 + 0.04, 1.0, 2.0, 0, entryOut);
                    } else if (doorOutcome != null) {
                        placeDoor(doorQuads, wallCeils, x0 + (CELL_SIZE - 1.0) * 0.5, y0, z0 + 0.04, 1.0, 2.0, 0, doorOutcome);
                        doorOutcome = null;
                    } else if (rng.nextFloat() < 0.24f) {
                        placeWindow(windows, wallCeils, x0 + (CELL_SIZE - 1.6) * 0.5, y0 + 0.95, z0 + 0.03, 1.6, 1.35, 0);
                    } else {
                        wallSlots.add(new double[]{(x0 + x1) * 0.5, z0, 0.0});
                    }
                }

                if (!isOpen(open, gx, gz + 1)) {
                    addWall(wallCeils, x1, y0, z1, x0, y1, z1, uvTile, wallV, 200);
                    if (doorOutcome != null) {
                        placeDoor(doorQuads, wallCeils, x0 + (CELL_SIZE - 1.0) * 0.5, y0, z1 - 0.04, 1.0, 2.0, 2, doorOutcome);
                        doorOutcome = null;
                    } else if (rng.nextFloat() < 0.24f) {
                        placeWindow(windows, wallCeils, x0 + (CELL_SIZE - 1.6) * 0.5, y0 + 0.95, z1 - 0.03, 1.6, 1.35, 2);
                    } else {
                        wallSlots.add(new double[]{(x0 + x1) * 0.5, z1, 180.0});
                    }
                }

                if (!isOpen(open, gx - 1, gz)) {
                    addWall(wallCeils, x0, y0, z1, x0, y1, z0, uvTile, wallV, 185);
                    if (doorOutcome != null) {
                        placeDoor(doorQuads, wallCeils, x0 + 0.04, y0, z0 + (CELL_SIZE - 1.0) * 0.5, 1.0, 2.0, 1, doorOutcome);
                        doorOutcome = null;
                    } else if (rng.nextFloat() < 0.24f) {
                        placeWindow(windows, wallCeils, x0 + 0.03, y0 + 0.95, z0 + (CELL_SIZE - 1.6) * 0.5, 1.6, 1.35, 1);
                    } else {
                        wallSlots.add(new double[]{x0, (z0 + z1) * 0.5, 90.0});
                    }
                }

                if (!isOpen(open, gx + 1, gz)) {
                    addWall(wallCeils, x1, y0, z0, x1, y1, z1, uvTile, wallV, 185);
                    if (doorOutcome != null) {
                        placeDoor(doorQuads, wallCeils, x1 - 0.04, y0, z0 + (CELL_SIZE - 1.0) * 0.5, 1.0, 2.0, 3, doorOutcome);
                        doorOutcome = null;
                    } else if (rng.nextFloat() < 0.24f) {
                        placeWindow(windows, wallCeils, x1 - 0.03, y0 + 0.95, z0 + (CELL_SIZE - 1.6) * 0.5, 1.6, 1.35, 3);
                    } else {
                        wallSlots.add(new double[]{x1, (z0 + z1) * 0.5, -90.0});
                    }
                }
            }
        }

        populateFurniture(wallSlots, y0, rng);

        floorVbo = floors.upload();
        wallAndCeilVbo = wallCeils.upload();
        windowVbo = windows.upload();
        doorVbo = doorQuads.upload();
        hasMesh = true;

        List<MapCollision.Triangle> combined = new ArrayList<>();
        combined.addAll(floors.tris);
        combined.addAll(wallCeils.tris);
        combined.addAll(windows.tris);
        combined.addAll(doorQuads.tris);

        for (DepthProp prop : props) {
            List<Vec3d> verts = prop.template.collisionVertices;
            if (verts.isEmpty()) continue;

            double rad = Math.toRadians(prop.yawDegrees);
            double cos = Math.cos(rad);
            double sin = Math.sin(rad);

            for (int i = 0; i + 2 < verts.size(); i += 3) {
                Vec3d a = transformPoint(verts.get(i), prop.x, prop.y, prop.z, cos, sin, prop.scale);
                Vec3d b = transformPoint(verts.get(i + 1), prop.x, prop.y, prop.z, cos, sin, prop.scale);
                Vec3d c = transformPoint(verts.get(i + 2), prop.x, prop.y, prop.z, cos, sin, prop.scale);
                combined.add(new MapCollision.Triangle(a, b, c));
            }
        }

        MapCollision.setWorldTriangles(combined);
    }

    private static void populateFurniture(List<double[]> wallSlots, double floorY, Random rng) {
        Collections.shuffle(wallSlots, rng);

        for (double[] slot : wallSlots) {
            if (rng.nextFloat() > 0.65f) continue;

            double wx = slot[0];
            double wz = slot[1];
            float yaw = (float) slot[2];
            double rad = Math.toRadians(yaw);
            double nx = Math.sin(rad);
            double nz = Math.cos(rad);

            int preset = (computers.isEmpty() || rng.nextFloat() < 0.45f) ? 2 : rng.nextInt(4);
            if (preset == 0) {
                HorrorModelPool.ModelTemplate shelf = HorrorModelPool.get("bookshelf01");
                if (shelf != null) {
                    float scale = computePropScale(shelf, 2.35);
                    float shelfYaw = yaw - 90.0f;
                    double depthOffset = getHalfDepthAlongNormal(shelf, shelfYaw, scale) + 0.08;
                    tryPlaceDepthProp(shelf, wx + nx * depthOffset, floorY, wz + nz * depthOffset, shelfYaw, scale);
                }
            } else if (preset == 1) {
                HorrorModelPool.ModelTemplate sofa = HorrorModelPool.get("sofa01");
                if (sofa != null) {
                    float scale = computePropScale(sofa, 1.15);
                    float sofaYaw = yaw - 90.0f;
                    double depthOffset = getHalfDepthAlongNormal(sofa, sofaYaw, scale) + 0.10;
                    tryPlaceDepthProp(sofa, wx + nx * depthOffset, floorY, wz + nz * depthOffset, sofaYaw, scale);
                }
            } else if (preset == 2) {
                HorrorModelPool.ModelTemplate table = HorrorModelPool.get("table01");
                if (table != null) {
                    float tableScale = computePropScale(table, 0.90);
                    double tableHalfD = getHalfDepthAlongNormal(table, yaw, tableScale);
                    double tx = wx + nx * (tableHalfD + 0.10);
                    double tz = wz + nz * (tableHalfD + 0.10);

                    if (tryPlaceDepthProp(table, tx, floorY, tz, yaw, tableScale)) {
                        double tableTopY = floorY + (table.localBounds.maxY - table.localBounds.minY) * tableScale;

                        HorrorModelPool.ModelTemplate pc = HorrorModelPool.get("computer01");
                        if (pc != null) {
                            float pcScale = computePropScale(pc, 0.78);
                            float pcYaw = yaw + (rng.nextFloat() - 0.5f) * 24.0f;
                            Box pcBounds = placePropUnchecked(pc, tx, tableTopY - 0.01, tz, pcYaw, pcScale);
                            int gx = (int) Math.floor(tx / CELL_SIZE);
                            int gz = (int) Math.floor(tz / CELL_SIZE);
                            computers.add(new DepthComputer(pcBounds.expand(0.12), rng.nextLong(), gx, gz));
                        }

                        HorrorModelPool.ModelTemplate chair = HorrorModelPool.get("chair01");
                        if (chair != null) {
                            float chairScale = computePropScale(chair, 1.45);
                            double chairDist = tableHalfD + 0.75;
                            float chairYaw = yaw + 180.0f + (rng.nextFloat() - 0.5f) * 45.0f;
                            tryPlaceDepthProp(chair, tx + nx * chairDist, floorY, tz + nz * chairDist, chairYaw, chairScale);
                        }
                    }
                }
            } else {
                HorrorModelPool.ModelTemplate chair = HorrorModelPool.get("chair01");
                if (chair != null) {
                    float chairScale = computePropScale(chair, 1.45);
                    double depthOffset = getHalfDepthAlongNormal(chair, yaw, chairScale) + 0.30;
                    float chairYaw = yaw + (rng.nextFloat() - 0.5f) * 40.0f;
                    tryPlaceDepthProp(chair, wx + nx * depthOffset, floorY, wz + nz * depthOffset, chairYaw, chairScale);
                }
            }
        }
    }

    private static float computePropScale(HorrorModelPool.ModelTemplate tpl, double targetHeightMeters) {
        double rawH = tpl.localBounds.maxY - tpl.localBounds.minY;
        if (rawH < 1e-4) return 1.5f;
        return (float) (targetHeightMeters / rawH);
    }

    private static double getHalfDepthAlongNormal(HorrorModelPool.ModelTemplate tpl, float yawDeg, float scale) {
        Box rot = transformBox(tpl.localBounds, 0, 0, 0, yawDeg, scale);
        double rad = Math.toRadians(yawDeg);
        double nx = Math.abs(Math.sin(rad));
        double nz = Math.abs(Math.cos(rad));
        double halfX = (rot.maxX - rot.minX) * 0.5;
        double halfZ = (rot.maxZ - rot.minZ) * 0.5;
        return halfX * nx + halfZ * nz;
    }

    private static boolean tryPlaceDepthProp(HorrorModelPool.ModelTemplate tpl, double wx, double floorY, double wz,
                                             float yawDeg, float scale) {
        if (tpl == null) return false;
        double wy = floorY - (tpl.localBounds.minY * scale);
        Box candidate = transformBox(tpl.localBounds, wx, wy, wz, yawDeg, scale);

        double cx = (candidate.minX + candidate.maxX) * 0.5;
        double cz = (candidate.minZ + candidate.maxZ) * 0.5;
        if (Math.hypot(cx - spawnPoint.x, cz - spawnPoint.z) < 1.5) {
            return false;
        }

        for (DepthDoor door : doors) {
            if (candidate.intersects(door.bounds.expand(0.65, 0.2, 0.65))) {
                return false;
            }
        }

        for (DepthProp existing : props) {
            if (candidate.intersects(existing.worldBounds.expand(0.12))) {
                return false;
            }
        }

        props.add(new DepthProp(tpl, wx, wy, wz, yawDeg, scale, candidate));
        return true;
    }

    private static Box placePropUnchecked(HorrorModelPool.ModelTemplate tpl, double wx, double floorY, double wz,
                                          float yawDeg, float scale) {
        double wy = floorY - (tpl.localBounds.minY * scale);
        Box candidate = transformBox(tpl.localBounds, wx, wy, wz, yawDeg, scale);
        props.add(new DepthProp(tpl, wx, wy, wz, yawDeg, scale, candidate));
        return candidate;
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

    private static List<int[]> collectDeadEnds(boolean[][] open, int gridW, int gridD, int startGX, int startGZ) {
        List<int[]> deadEnds = new ArrayList<>();
        for (int gx = 0; gx < gridW; gx++) {
            for (int gz = 0; gz < gridD; gz++) {
                if (!open[gx][gz]) continue;
                if (gx == startGX && gz == startGZ) continue;
                int neighbors = 0;
                if (isOpen(open, gx, gz - 1)) neighbors++;
                if (isOpen(open, gx, gz + 1)) neighbors++;
                if (isOpen(open, gx - 1, gz)) neighbors++;
                if (isOpen(open, gx + 1, gz)) neighbors++;
                if (neighbors == 1) {
                    deadEnds.add(new int[]{gx, gz});
                }
            }
        }
        return deadEnds;
    }

    private static boolean isOpen(boolean[][] grid, int gx, int gz) {
        if (gx < 0 || gx >= grid.length || gz < 0 || gz >= grid[0].length) return false;
        return grid[gx][gz];
    }

    private static void addWall(QuadBuilder qb, double x0, double y0, double z0, double x1, double y1, double z1,
                                float uMax, float vMax, int shade) {
        qb.addQuad(
                new Vec3d(x0, y0, z0), new Vec3d(x1, y0, z1),
                new Vec3d(x1, y1, z1), new Vec3d(x0, y1, z0),
                0f, 0f, uMax, vMax, shade, shade, shade, true
        );
    }

    private static void addBoxSolid(QuadBuilder qb, double x0, double y0, double z0,
                                    double x1, double y1, double z1, int shade, boolean solid) {
        qb.addQuad(
                new Vec3d(x0, y0, z0), new Vec3d(x1, y0, z0),
                new Vec3d(x1, y1, z0), new Vec3d(x0, y1, z0),
                0f, 0f, 1f, 1f, shade, shade, shade, solid
        );
        qb.addQuad(
                new Vec3d(x1, y0, z1), new Vec3d(x0, y0, z1),
                new Vec3d(x0, y1, z1), new Vec3d(x1, y1, z1),
                0f, 0f, 1f, 1f, shade, shade, shade, solid
        );
        qb.addQuad(
                new Vec3d(x0, y0, z1), new Vec3d(x0, y0, z0),
                new Vec3d(x0, y1, z0), new Vec3d(x0, y1, z1),
                0f, 0f, 1f, 1f, shade - 10, shade - 10, shade - 10, solid
        );
        qb.addQuad(
                new Vec3d(x1, y0, z0), new Vec3d(x1, y0, z1),
                new Vec3d(x1, y1, z1), new Vec3d(x1, y1, z0),
                0f, 0f, 1f, 1f, shade - 10, shade - 10, shade - 10, solid
        );
        qb.addQuad(
                new Vec3d(x0, y1, z1), new Vec3d(x1, y1, z1),
                new Vec3d(x1, y1, z0), new Vec3d(x0, y1, z0),
                0f, 0f, 1f, 1f, shade + 10, shade + 10, shade + 10, solid
        );
    }

    private static void placeWindow(QuadBuilder winQb, QuadBuilder wallQb,
                                    double x, double y, double z, double width, double height, int dir) {
        double f = 0.06;
        if (dir == 0 || dir == 2) {
            double dz = (dir == 0) ? 0.03 : -0.03;
            Vec3d p0 = new Vec3d(x, y, z + dz);
            Vec3d p1 = new Vec3d(x + width, y, z + dz);
            Vec3d p2 = new Vec3d(x + width, y + height, z + dz);
            Vec3d p3 = new Vec3d(x, y + height, z + dz);
            winQb.addQuad(p0, p1, p2, p3, 0f, 0f, 1f, 1f, 235, 235, 235, false);

            double zMin = Math.min(z, z + dz * 2.0);
            double zMax = Math.max(z, z + dz * 2.0);
            addBoxSolid(wallQb, x - f, y - f, zMin, x + width + f, y, zMax, 130, false);
            addBoxSolid(wallQb, x - f, y + height, zMin, x + width + f, y + height + f, zMax, 130, false);
            addBoxSolid(wallQb, x - f, y, zMin, x, y + height, zMax, 130, false);
            addBoxSolid(wallQb, x + width, y, zMin, x + width + f, y + height, zMax, 130, false);
        } else {
            double dx = (dir == 1) ? 0.03 : -0.03;
            Vec3d p0 = new Vec3d(x + dx, y, z);
            Vec3d p1 = new Vec3d(x + dx, y, z + width);
            Vec3d p2 = new Vec3d(x + dx, y + height, z + width);
            Vec3d p3 = new Vec3d(x + dx, y + height, z);
            winQb.addQuad(p0, p1, p2, p3, 0f, 0f, 1f, 1f, 235, 235, 235, false);

            double xMin = Math.min(x, x + dx * 2.0);
            double xMax = Math.max(x, x + dx * 2.0);
            addBoxSolid(wallQb, xMin, y - f, z - f, xMax, y, z + width + f, 130, false);
            addBoxSolid(wallQb, xMin, y + height, z - f, xMax, y + height + f, z + width + f, 130, false);
            addBoxSolid(wallQb, xMin, y, z - f, xMax, y + height, z, 130, false);
            addBoxSolid(wallQb, xMin, y, z + width, xMax, y + height, z + width + f, 130, false);
        }
    }

    private static void placeDoor(QuadBuilder doorQb, QuadBuilder wallQb,
                                  double x, double y, double z, double width, double height,
                                  int dir, DoorOutcome outcome) {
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
            addBoxSolid(wallQb, x - f, y, zMin, x, y + height + f, zMax, 125, false);
            addBoxSolid(wallQb, x + width, y, zMin, x + width + f, y + height + f, zMax, 125, false);
            addBoxSolid(wallQb, x - f, y + height, zMin, x + width + f, y + height + f, zMax, 125, false);
        } else {
            double dx = (dir == 1) ? 0.04 : -0.04;
            p0 = new Vec3d(x + dx, y, z);
            p1 = new Vec3d(x + dx, y, z + width);
            p2 = new Vec3d(x + dx, y + height, z + width);
            p3 = new Vec3d(x + dx, y + height, z);
            trigger = new Box(x - 0.45, y, z - 0.1, x + 0.45, y + height, z + width + 0.1);

            double xMin = Math.min(x, x + dx * 2.2);
            double xMax = Math.max(x, x + dx * 2.2);
            addBoxSolid(wallQb, xMin, y, z - f, xMax, y + height + f, z, 125, false);
            addBoxSolid(wallQb, xMin, y, z + width, xMax, y + height + f, z + width + f, 125, false);
            addBoxSolid(wallQb, xMin, y + height, z - f, xMax, y + height + f, z + width + f, 125, false);
        }

        doorQb.addQuad(p0, p1, p2, p3, 0f, 0f, 1f, 1f, 205, 205, 205, true);
        doors.add(new DepthDoor(trigger, outcome));
    }

    public static void render(MatrixStack matrices, Vec3d cam, Matrix4f proj, boolean flashlightOn) {
        if (!hasMesh) return;

        matrices.push();
        matrices.translate(-cam.x, -cam.y, -cam.z);
        Matrix4f mat = matrices.peek().getPositionMatrix();

        RenderSystem.enableDepthTest();
        RenderSystem.disableCull();

        if (ModShaders.depthModelShader != null) {
            RenderSystem.setShader(() -> ModShaders.depthModelShader);
            GlUniform uFlash = ModShaders.depthModelShader.getUniform("FlashlightOn");
            if (uFlash != null) uFlash.set(flashlightOn ? 1.0f : 0.0f);

            GlUniform uFog = ModShaders.depthModelShader.getUniform("FogEnd");
            if (uFog != null) uFog.set(36.0f);
        } else {
            RenderSystem.setShader(GameRenderer::getPositionTexColorNormalProgram);
        }

        drawBatch(floorVbo, TEX_FLOOR, mat, proj);
        drawBatch(wallAndCeilVbo, TEX_WALL, mat, proj);
        drawBatch(windowVbo, TEX_WINDOW, mat, proj);
        drawBatch(doorVbo, TEX_DOOR, mat, proj);
        matrices.pop();

        for (DepthProp prop : props) {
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
        computers.clear();
        closeSafe(floorVbo);
        closeSafe(wallAndCeilVbo);
        closeSafe(windowVbo);
        closeSafe(doorVbo);
    }

    private static void closeSafe(VertexBuffer vbo) {
        if (vbo != null) {
            try { vbo.close(); } catch (Exception ignored) {}
        }
    }
}
