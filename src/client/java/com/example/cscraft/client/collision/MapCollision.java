package com.example.cscraft.client.collision;

import com.example.cscraft.client.MapRenderer;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

import java.util.*;

public class MapCollision {

    public static class Triangle {
        public final Vec3d a, b, c;
        public final Vec3d normal;
        public final Box bounds;
        public final boolean isFloor;

        public Triangle(Vec3d a, Vec3d b, Vec3d c) {
            this.a = a;
            this.b = b;
            this.c = c;

            Vec3d ab = b.subtract(a);
            Vec3d ac = c.subtract(a);
            Vec3d cross = ab.crossProduct(ac);
            double len = cross.length();
            this.normal = len > 1.0E-6 ? cross.multiply(1.0 / len) : new Vec3d(0, 1, 0);

            this.isFloor = this.normal.y > 0.40;

            double minX = Math.min(a.x, Math.min(b.x, c.x));
            double minY = Math.min(a.y, Math.min(b.y, c.y));
            double minZ = Math.min(a.z, Math.min(b.z, c.z));
            double maxX = Math.max(a.x, Math.max(b.x, c.x));
            double maxY = Math.max(a.y, Math.max(b.y, c.y));
            double maxZ = Math.max(a.z, Math.max(b.z, c.z));

            this.bounds = new Box(minX - 0.1, minY - 0.2, minZ - 0.1, maxX + 0.1, maxY + 0.2, maxZ + 0.1);
        }
    }

    public static class Hit {
        public final Vec3d pos;
        public final Vec3d normal;
        public final double distance;

        public Hit(Vec3d pos, Vec3d normal, double distance) {
            this.pos = pos;
            this.normal = normal;
            this.distance = distance;
        }
    }

    // Размер ячейки сетки в блоках для мгновенного поиска
    private static final int CELL_SIZE = 4;
    private static final Map<Long, List<Triangle>> grid = new HashMap<>();
    private static final List<Triangle> allTriangles = new ArrayList<>();
    public static boolean isReady = false;

    private static long getCellKey(int cellX, int cellZ) {
        return (((long) cellX) << 32) | (cellZ & 0xFFFFFFFFL);
    }

    public static void buildCollisionMesh(List<Vec3d> vertices, float scale) {
        double ox = MapRenderer.MAP_X;
        double oy = MapRenderer.MAP_Y;
        double oz = MapRenderer.MAP_Z;

        int triangleCount = vertices.size() / 3;
        List<Triangle> triangles = new ArrayList<>(triangleCount);
        Map<Long, List<Triangle>> newGrid = new HashMap<>();

        for (int i = 0; i + 2 < vertices.size(); i += 3) {
            Vec3d v0 = vertices.get(i);
            Vec3d v1 = vertices.get(i + 1);
            Vec3d v2 = vertices.get(i + 2);

            Vec3d w0 = new Vec3d(v0.x * scale + ox, v0.y * scale + oy, v0.z * scale + oz);
            Vec3d w1 = new Vec3d(v1.x * scale + ox, v1.y * scale + oy, v1.z * scale + oz);
            Vec3d w2 = new Vec3d(v2.x * scale + ox, v2.y * scale + oy, v2.z * scale + oz);

            Triangle tri = new Triangle(w0, w1, w2);
            triangles.add(tri);

            // Раскладываем треугольник по пространственной сетке
            int minCX = (int) Math.floor(tri.bounds.minX / CELL_SIZE);
            int maxCX = (int) Math.floor(tri.bounds.maxX / CELL_SIZE);
            int minCZ = (int) Math.floor(tri.bounds.minZ / CELL_SIZE);
            int maxCZ = (int) Math.floor(tri.bounds.maxZ / CELL_SIZE);

            for (int cx = minCX; cx <= maxCX; cx++) {
                for (int cz = minCZ; cz <= maxCZ; cz++) {
                    long key = getCellKey(cx, cz);
                    newGrid.computeIfAbsent(key, k -> new ArrayList<>()).add(tri);
                }
            }
        }

        synchronized (grid) {
            grid.clear();
            grid.putAll(newGrid);
            allTriangles.clear();
            allTriangles.addAll(triangles);
            isReady = true;
        }
    }

    /**
     * Быстрый поиск пола строго в радиусе координат игрока через сетку
     */
    public static Double getFloorHeight(double px, double py, double pz, double checkRangeDown, double checkRangeUp) {
        if (!isReady) return null;

        Double highestFloor = null;
        Box checkBox = new Box(px - 0.35, py - checkRangeDown, pz - 0.35, px + 0.35, py + checkRangeUp, pz + 0.35);

        int minCX = (int) Math.floor(checkBox.minX / CELL_SIZE);
        int maxCX = (int) Math.floor(checkBox.maxX / CELL_SIZE);
        int minCZ = (int) Math.floor(checkBox.minZ / CELL_SIZE);
        int maxCZ = (int) Math.floor(checkBox.maxZ / CELL_SIZE);

        Set<Triangle> checked = new HashSet<>();

        synchronized (grid) {
            for (int cx = minCX; cx <= maxCX; cx++) {
                for (int cz = minCZ; cz <= maxCZ; cz++) {
                    List<Triangle> cell = grid.get(getCellKey(cx, cz));
                    if (cell == null) continue;

                    for (Triangle tri : cell) {
                        if (!tri.isFloor || !checked.add(tri) || !tri.bounds.intersects(checkBox)) continue;

                        Double y = intersectRayY(px, pz, tri);
                        if (y != null && y <= py + checkRangeUp && y >= py - checkRangeDown) {
                            if (highestFloor == null || y > highestFloor) {
                                highestFloor = y;
                            }
                        }
                    }
                }
            }
        }
        return highestFloor;
    }

    private static Double intersectRayY(double px, double pz, Triangle tri) {
        Vec3d v0 = tri.c.subtract(tri.a);
        Vec3d v1 = tri.b.subtract(tri.a);
        Vec3d v2 = new Vec3d(px - tri.a.x, 0, pz - tri.a.z);

        double dot00 = v0.x * v0.x + v0.z * v0.z;
        double dot01 = v0.x * v1.x + v0.z * v1.z;
        double dot02 = v0.x * v2.x + v0.z * v2.z;
        double dot11 = v1.x * v1.x + v1.z * v1.z;
        double dot12 = v1.x * v2.x + v1.z * v2.z;

        double denom = (dot00 * dot11 - dot01 * dot01);
        if (Math.abs(denom) < 1.0E-6) return null;

        double u = (dot11 * dot02 - dot01 * dot12) / denom;
        double v = (dot00 * dot12 - dot01 * dot02) / denom;

        double margin = 0.12;
        if (u >= -margin && v >= -margin && (u + v <= 1.0 + margin)) {
            if (Math.abs(tri.normal.y) > 1.0E-4) {
                return tri.a.y - (tri.normal.x * (px - tri.a.x) + tri.normal.z * (pz - tri.a.z)) / tri.normal.y;
            }
        }
        return null;
    }

    public static Vec3d collideWalls(Box box, Vec3d move, double stepHeight) {
        if (!isReady || (move.x == 0 && move.z == 0)) return move;

        Box queryBox = box.stretch(move).expand(0.1);
        int minCX = (int) Math.floor(queryBox.minX / CELL_SIZE);
        int maxCX = (int) Math.floor(queryBox.maxX / CELL_SIZE);
        int minCZ = (int) Math.floor(queryBox.minZ / CELL_SIZE);
        int maxCZ = (int) Math.floor(queryBox.maxZ / CELL_SIZE);

        List<Triangle> walls = new ArrayList<>();
        Set<Triangle> checked = new HashSet<>();

        synchronized (grid) {
            for (int cx = minCX; cx <= maxCX; cx++) {
                for (int cz = minCZ; cz <= maxCZ; cz++) {
                    List<Triangle> cell = grid.get(getCellKey(cx, cz));
                    if (cell == null) continue;

                    for (Triangle tri : cell) {
                        if (!tri.isFloor && checked.add(tri) && tri.bounds.intersects(queryBox)) {
                            double maxTriY = Math.max(tri.a.y, Math.max(tri.b.y, tri.c.y));
                            if (maxTriY <= box.minY + stepHeight) {
                                continue;
                            }
                            walls.add(tri);
                        }
                    }
                }
            }
        }

        if (walls.isEmpty()) return move;

        double dx = move.x;
        double dz = move.z;

        for (Triangle wall : walls) {
            Vec3d n = wall.normal;
            double dot = dx * n.x + dz * n.z;
            if (dot < 0) {
                dx -= n.x * dot;
                dz -= n.z * dot;
            }
        }

        return new Vec3d(dx, move.y, dz);
    }

    public static Hit raycast(Vec3d start, Vec3d end) {
        if (!isReady || allTriangles.isEmpty()) return null;

        Vec3d dir = end.subtract(start);
        double maxDist = dir.length();
        if (maxDist < 0.0001) return null;
        Vec3d rayDir = dir.normalize();

        Hit closestHit = null;
        double minT = maxDist;

        // Поиск луча
        Box rayBox = new Box(start, end).expand(0.2);
        int minCX = (int) Math.floor(rayBox.minX / CELL_SIZE);
        int maxCX = (int) Math.floor(rayBox.maxX / CELL_SIZE);
        int minCZ = (int) Math.floor(rayBox.minZ / CELL_SIZE);
        int maxCZ = (int) Math.floor(rayBox.maxZ / CELL_SIZE);

        Set<Triangle> checked = new HashSet<>();

        synchronized (grid) {
            for (int cx = minCX; cx <= maxCX; cx++) {
                for (int cz = minCZ; cz <= maxCZ; cz++) {
                    List<Triangle> cell = grid.get(getCellKey(cx, cz));
                    if (cell == null) continue;

                    for (Triangle tri : cell) {
                        if (!checked.add(tri)) continue;

                        double t = intersectRayTriangleDoubleSided(start, rayDir, tri);
                        if (t > 0.001 && t < minT) {
                            minT = t;
                            Vec3d hitPos = start.add(rayDir.multiply(t));

                            Vec3d norm = tri.normal;
                            if (norm.dotProduct(rayDir) > 0) {
                                norm = norm.multiply(-1.0);
                            }

                            closestHit = new Hit(hitPos, norm, t);
                        }
                    }
                }
            }
        }
        return closestHit;
    }

    private static double intersectRayTriangleDoubleSided(Vec3d orig, Vec3d dir, Triangle tri) {
        final double EPSILON = 1e-7;
        Vec3d edge1 = tri.b.subtract(tri.a);
        Vec3d edge2 = tri.c.subtract(tri.a);

        Vec3d pvec = dir.crossProduct(edge2);
        double det = edge1.dotProduct(pvec);

        if (Math.abs(det) < EPSILON) return -1;
        double invDet = 1.0 / det;

        Vec3d tvec = orig.subtract(tri.a);
        double u = tvec.dotProduct(pvec) * invDet;
        if (u < 0.0 || u > 1.0) return -1;

        Vec3d qvec = tvec.crossProduct(edge1);
        double v = dir.dotProduct(qvec) * invDet;
        if (v < 0.0 || u + v > 1.0) return -1;

        double t = edge2.dotProduct(qvec) * invDet;
        return t > EPSILON ? t : -1;
    }
    public static void setWorldTriangles(List<Triangle> triangles) {
        Map<Long, List<Triangle>> newGrid = new HashMap<>();
        for (Triangle tri : triangles) {
            int minCX = (int) Math.floor(tri.bounds.minX / CELL_SIZE);
            int maxCX = (int) Math.floor(tri.bounds.maxX / CELL_SIZE);
            int minCZ = (int) Math.floor(tri.bounds.minZ / CELL_SIZE);
            int maxCZ = (int) Math.floor(tri.bounds.maxZ / CELL_SIZE);

            for (int cx = minCX; cx <= maxCX; cx++) {
                for (int cz = minCZ; cz <= maxCZ; cz++) {
                    newGrid.computeIfAbsent(getCellKey(cx, cz), k -> new ArrayList<>()).add(tri);
                }
            }
        }

        synchronized (grid) {
            grid.clear();
            grid.putAll(newGrid);
            allTriangles.clear();
            allTriangles.addAll(triangles);
            isReady = true;
        }
    }
}