package com.example.cscraft.client.horror;

import com.example.cscraft.client.ModShaders;
import com.example.cscraft.client.collision.MapCollision;
import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.VertexBuffer;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.*;
import net.minecraft.client.render.block.BlockRenderManager;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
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

public class HorrorWorldManager {

    public static boolean flashlightOn = true;
    public static final double BASE_Y = 64.0;
    public static final double XEN_Y = 650.0;
    public static final Vec3d XEN_SPAWN = new Vec3d(0.0, XEN_Y + 0.2, 8.5);
    public static final Vec3d XEN_CORE_POS = new Vec3d(0.0, XEN_Y + 2.4, 0.0);
    private static final float XEN_CORE_SCALE = 2.5f;
    private static final double XEN_MAX_RADIUS = 22.0;

    public static final int CHUNK_SIZE = 48;
    public static final int VIEW_RADIUS = 2;
    private static final int SNOW_GRID = 48;
    public static final double BUILDING_SAFE_RADIUS = 50.0;
    public static final Vec3d SPAWN_POS = new Vec3d(24.0, BASE_Y + 0.25, 24.0);

    private static final float ROAD_WIDTH = 8.0f;
    private static final float ROAD_START = (CHUNK_SIZE - ROAD_WIDTH) * 0.5f;
    private static final float ROAD_END   = ROAD_START + ROAD_WIDTH;

    private static final Identifier TEX_SNOW = new Identifier("cscraft", "textures/horror/snow.png");
    private static final Identifier TEX_ROAD = new Identifier("cscraft", "textures/horror/asf1.png");

    private static VertexBuffer roadStraightVbo;
    private static VertexBuffer roadCrossVbo;
    private static boolean planesBuilt = false;

    private static final int SNOW_COUNT = 900;
    private static final float[] snowX = new float[SNOW_COUNT];
    private static final float[] snowY = new float[SNOW_COUNT];
    private static final float[] snowZ = new float[SNOW_COUNT];
    private static final float[] snowSpeed = new float[SNOW_COUNT];
    private static final float[] snowPhase = new float[SNOW_COUNT];
    private static boolean snowInitialized = false;

    private static final CoreCommandBlockEntity xenCoreState = new CoreCommandBlockEntity();
    private static final XenSkyRenderer xenSky = new XenSkyRenderer();

    private static class RingNode {
        final BlockState state;
        final float radius;
        final float angle;
        final float speed;
        final float yOffset;
        final float scale;
        final float spin;

        RingNode(BlockState state, float radius, float angle, float speed, float yOffset, float scale, float spin) {
            this.state = state;
            this.radius = radius;
            this.angle = angle;
            this.speed = speed;
            this.yOffset = yOffset;
            this.scale = scale;
            this.spin = spin;
        }
    }

    private static class DistantRemnant {
        final double x, y, z;
        final float yaw;
        final List<int[]> offsets;
        final List<BlockState> states;

        DistantRemnant(double x, double y, double z, float yaw, List<int[]> offsets, List<BlockState> states) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.yaw = yaw;
            this.offsets = offsets;
            this.states = states;
        }
    }

    private static final List<RingNode> xenRing = new ArrayList<>();
    private static final List<DistantRemnant> xenRemnants = new ArrayList<>();
    private static boolean xenSceneBuilt = false;

    public static class PlacedProp {
        public final HorrorModelPool.ModelTemplate template;
        public final double x, y, z;
        public final float yawDegrees;
        public final float scale;
        public final Box worldBounds;
        public final boolean blocksPlacement;

        public PlacedProp(HorrorModelPool.ModelTemplate template, double x, double y, double z,
                          float yawDegrees, float scale, Box worldBounds, boolean blocksPlacement) {
            this.template = template;
            this.x = x;
            this.y = y;
            this.z = z;
            this.yawDegrees = yawDegrees;
            this.scale = scale;
            this.worldBounds = worldBounds;
            this.blocksPlacement = blocksPlacement;
        }
    }

    public static class DoorTrigger {
        public final Box worldBounds;
        public final boolean leadsInside;
        public final Vec3d exitLandingPos;
        public final float exitYaw;

        public DoorTrigger(Box worldBounds, boolean leadsInside, Vec3d exitLandingPos, float exitYaw) {
            this.worldBounds = worldBounds;
            this.leadsInside = leadsInside;
            this.exitLandingPos = exitLandingPos;
            this.exitYaw = exitYaw;
        }
    }

    public static class CityCell {
        public final int gx, gz;
        public final boolean isCrossroad;
        public final boolean roadAlongZ;
        public final List<PlacedProp> props = new ArrayList<>();
        public final List<DoorTrigger> doors = new ArrayList<>();
        public final List<MapCollision.Triangle> snowTris = new ArrayList<>();
        public VertexBuffer snowVbo;

        public CityCell(int gx, int gz, boolean isCrossroad, boolean roadAlongZ) {
            this.gx = gx;
            this.gz = gz;
            this.isCrossroad = isCrossroad;
            this.roadAlongZ = roadAlongZ;
        }

        public void dispose() {
            if (snowVbo != null) {
                try { snowVbo.close(); } catch (Exception ignored) {}
                snowVbo = null;
            }
        }
    }

    private static final Map<Long, CityCell> activeCells = new HashMap<>();
    private static int lastCenterGX = Integer.MIN_VALUE;
    private static int lastCenterGZ = Integer.MIN_VALUE;
    private static long worldSeed = 1337666L;

    public static boolean isInsideBuilding = false;
    public static boolean isInDepthLevel = false;
    public static boolean isInForestLevel = false;
    public static boolean isInXenLevel = false;
    public static DoorTrigger hoveredDoor = null;
    public static float fadeAlpha = 0.0f;
    private static boolean wasUseKeyDown = false;
    private static int transitionGraceTicks = 0;
    private static Vec3d lastStreetPos = SPAWN_POS;
    private static Vec3d streetSpawnAnchor = null;

    public static void init() {
        HorrorModelPool.loadAllAsync(() -> {
            MinecraftClient client = MinecraftClient.getInstance();
            if (client.player != null) {
                updateChunksAround(client.player.getX(), client.player.getZ(), true);
            }
        });
    }

    private static void ensureXenScene() {
        if (xenSceneBuilt) return;
        xenSceneBuilt = true;
        xenRing.clear();
        xenRemnants.clear();

        BlockState[] pool = {
                Blocks.OBSIDIAN.getDefaultState(),
                Blocks.BEDROCK.getDefaultState(),
                Blocks.STONE_BRICKS.getDefaultState(),
                Blocks.CRACKED_STONE_BRICKS.getDefaultState(),
                Blocks.REDSTONE_LAMP.getDefaultState(),
                Blocks.REPEATER.getDefaultState(),
                Blocks.COMPARATOR.getDefaultState(),
                Blocks.OBSERVER.getDefaultState(),
                Blocks.STRUCTURE_BLOCK.getDefaultState(),
                Blocks.COMMAND_BLOCK.getDefaultState(),
                Blocks.COBBLESTONE.getDefaultState(),
                Blocks.OAK_PLANKS.getDefaultState(),
                Blocks.IRON_BARS.getDefaultState()
        };

        Random rng = new Random(6501904L);
        int count = 54;
        for (int i = 0; i < count; i++) {
            float rad = 4.6f + rng.nextFloat() * 4.4f;
            float ang = (float) ((i * Math.PI * 2.0) / count + (rng.nextFloat() - 0.5f) * 0.14f);
            float spd = (0.28f + rng.nextFloat() * 0.25f) * (rng.nextBoolean() ? 1.0f : -1.0f);
            float yOff = (rng.nextFloat() - 0.5f) * 0.55f;
            float sc = 0.24f + rng.nextFloat() * 0.22f;
            float spin = 20.0f + rng.nextFloat() * 65.0f;
            BlockState st = pool[rng.nextInt(pool.length)];
            xenRing.add(new RingNode(st, rad, ang, spd, yOff, sc, spin));
        }

        int remCount = 7;
        for (int i = 0; i < remCount; i++) {
            double ang = (i * Math.PI * 2.0) / remCount + 0.35;
            double dist = 36.0 + rng.nextDouble() * 22.0;
            double rx = Math.cos(ang) * dist;
            double rz = Math.sin(ang) * dist;
            double ry = XEN_Y - 3.0 + rng.nextDouble() * 14.0;
            float yaw = rng.nextFloat() * 360.0f;

            List<int[]> offs = new ArrayList<>();
            List<BlockState> sts = new ArrayList<>();
            int kind = i % 4;
            if (kind == 0) {
                for (int x = -2; x <= 2; x++) {
                    for (int z = -2; z <= 2; z++) {
                        if (Math.abs(x) == 2 || Math.abs(z) == 2 || rng.nextFloat() < 0.65f) {
                            offs.add(new int[]{x, 0, z});
                            sts.add(rng.nextFloat() < 0.25f ? Blocks.BEDROCK.getDefaultState() : Blocks.STONE_BRICKS.getDefaultState());
                        }
                    }
                }
                offs.add(new int[]{1, 1, 0});
                sts.add(Blocks.OAK_DOOR.getDefaultState());
            } else if (kind == 1) {
                for (int y = 0; y <= 4; y++) {
                    offs.add(new int[]{0, y, 0});
                    sts.add(Blocks.OBSIDIAN.getDefaultState());
                }
                offs.add(new int[]{1, 4, 0});
                sts.add(Blocks.OBSIDIAN.getDefaultState());
                offs.add(new int[]{0, 5, 0});
                sts.add(Blocks.TORCH.getDefaultState());
            } else if (kind == 2) {
                for (int x = -3; x <= 2; x++) {
                    offs.add(new int[]{x, 0, 0});
                    sts.add(rng.nextFloat() < 0.3f ? Blocks.CRACKED_STONE_BRICKS.getDefaultState() : Blocks.COBBLESTONE.getDefaultState());
                    if (rng.nextFloat() < 0.5f) {
                        offs.add(new int[]{x, 1, 0});
                        sts.add(Blocks.IRON_BARS.getDefaultState());
                    }
                }
            } else {
                for (int x = -1; x <= 1; x++) {
                    for (int z = -1; z <= 1; z++) {
                        offs.add(new int[]{x, 0, z});
                        sts.add(Blocks.OAK_PLANKS.getDefaultState());
                    }
                }
                offs.add(new int[]{-1, 1, -1});
                sts.add(Blocks.OAK_FENCE.getDefaultState());
                offs.add(new int[]{1, 1, -1});
                sts.add(Blocks.OAK_FENCE.getDefaultState());
                offs.add(new int[]{0, 1, 0});
                sts.add(Blocks.REDSTONE_LAMP.getDefaultState());
            }
            xenRemnants.add(new DistantRemnant(rx, ry, rz, yaw, offs, sts));
        }
    }

    public static void enterXenLevel(MinecraftClient client) {
        ensureXenScene();
        isInsideBuilding = false;
        isInDepthLevel = false;
        isInForestLevel = false;
        isInXenLevel = true;
        hoveredDoor = null;

        double half = XEN_MAX_RADIUS + 4.0;
        Vec3d p00 = new Vec3d(-half, XEN_Y, -half);
        Vec3d p01 = new Vec3d(-half, XEN_Y, half);
        Vec3d p11 = new Vec3d(half, XEN_Y, half);
        Vec3d p10 = new Vec3d(half, XEN_Y, -half);
        MapCollision.setWorldTriangles(List.of(
                new MapCollision.Triangle(p00, p01, p11),
                new MapCollision.Triangle(p00, p11, p10)
        ));

        float lookYaw = (float) Math.toDegrees(Math.atan2(-XEN_SPAWN.x, -XEN_SPAWN.z));
        double dy = XEN_CORE_POS.y - (XEN_SPAWN.y + 1.62);
        double horiz = Math.hypot(XEN_CORE_POS.x - XEN_SPAWN.x, XEN_CORE_POS.z - XEN_SPAWN.z);
        float lookPitch = (float) -Math.toDegrees(Math.atan2(dy, horiz));

        teleportPlayer(client, XEN_SPAWN.x, XEN_SPAWN.y, XEN_SPAWN.z, lookYaw);
        if (client.player != null) {
            client.player.setPitch(lookPitch);
        }
    }

    public static double getSnowHeight(double wx, double wz) {
        double localX = wx - Math.floor(wx / CHUNK_SIZE) * CHUNK_SIZE;
        double localZ = wz - Math.floor(wz / CHUNK_SIZE) * CHUNK_SIZE;
        int gx = (int) Math.floor(wx / CHUNK_SIZE);
        int gz = (int) Math.floor(wz / CHUNK_SIZE);

        boolean roadX = (Math.floorMod(gz, 3) == 0);
        boolean roadZ = (Math.floorMod(gx, 3) == 0);

        double warpX = (valueNoise2D(wx * 0.14 + 3.1, wz * 0.14 - 7.4) - 0.5) * 4.2;
        double warpZ = (valueNoise2D(wx * 0.14 - 11.7, wz * 0.14 + 5.9) - 0.5) * 4.2;
        double sx = wx + warpX;
        double sz = wz + warpZ;

        double r1 = 1.0 - Math.abs(valueNoise2D(sx * 0.09, sz * 0.09) * 2.0 - 1.0);
        r1 = r1 * r1;

        double r2 = 1.0 - Math.abs(valueNoise2D(sx * 0.24 + 19.3, sz * 0.24 - 14.8) * 2.0 - 1.0);
        double detail = valueNoise2D(wx * 0.58 - 4.2, wz * 0.58 + 8.6);

        double rawDrift = r1 * 0.55 + r2 * 0.28 + detail * 0.17;

        double halfChunk = CHUNK_SIZE * 0.5;
        double distToRoad = 999.0;
        if (roadZ) {
            double roadEdgeJitter = (valueNoise2D(wx * 0.18, wz * 0.18) - 0.5) * 1.65;
            distToRoad = Math.min(distToRoad, Math.abs(localX - halfChunk) + roadEdgeJitter);
        }
        if (roadX) {
            double roadEdgeJitter = (valueNoise2D(wx * 0.18 + 31.0, wz * 0.18 - 12.0) - 0.5) * 1.65;
            distToRoad = Math.min(distToRoad, Math.abs(localZ - halfChunk) + roadEdgeJitter);
        }

        if (distToRoad > 500.0) {
            return 0.22 + rawDrift * 1.25;
        }

        double roadHalf = ROAD_WIDTH * 0.5;
        if (distToRoad <= roadHalf) {
            double tongue = Math.max(0.0, valueNoise2D(sx * 0.16, sz * 0.16) - 0.52) * 2.1;
            double rut = Math.abs(Math.sin((distToRoad / roadHalf) * Math.PI * 2.0 + detail * 1.4)) * 0.03;
            return 0.015 + detail * 0.045 + rut + tongue * 0.26;
        }

        double edgeT = Math.min(1.0, (distToRoad - roadHalf) / 3.8);
        double jaggedEdge = MathHelper.clamp(edgeT + (detail - 0.5) * 0.35, 0.0, 1.0);
        double smoothEdge = jaggedEdge * jaggedEdge * (3.0 - 2.0 * jaggedEdge);

        double bankMask = valueNoise2D(wx * 0.11 + 41.0, wz * 0.11 - 23.0);
        double bankBonus = Math.sin(edgeT * Math.PI) * (0.08 + bankMask * 0.42);

        double yardHeight = 0.20 + rawDrift * 1.25 + bankBonus;
        return MathHelper.lerp(smoothEdge, 0.04 + detail * 0.05, yardHeight);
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
        long h = worldSeed ^ (x * 374761393L) ^ (z * 668265263L);
        h = (h ^ (h >> 13)) * 1274126177L;
        return ((h ^ (h >> 16)) & 0xFFFFL) / 65535.0;
    }

    private static float getModelScale(String name) {
        return switch (name) {
            case "house1" -> 1.5f;
            case "garages" -> 1.5f;
            case "car" -> 2.8f;
            case "barrel" -> 1.75f;
            case "bush" -> 2.4f;
            case "junk" -> 1.6f;
            case "fern" -> 1.4f;
            case "rock" -> 1.25f;
            default -> 1.0f;
        };
    }

    private static boolean isTooCloseToSpawn(double wx, double wz) {
        if (streetSpawnAnchor == null) return false;
        return Math.hypot(wx - streetSpawnAnchor.x, wz - streetSpawnAnchor.z) < BUILDING_SAFE_RADIUS;
    }

    private static boolean isTooCloseToSpawn(Box box) {
        if (streetSpawnAnchor == null) return false;
        double cx = (box.minX + box.maxX) * 0.5;
        double cz = (box.minZ + box.maxZ) * 0.5;
        return isTooCloseToSpawn(cx, cz);
    }

    private static void teleportPlayer(MinecraftClient client, double x, double y, double z, Float yaw) {
        transitionGraceTicks = 8;
        if (client.player != null) {
            client.player.setPosition(x, y, z);
            client.player.setVelocity(0, 0, 0);
            client.player.fallDistance = 0.0f;
            if (yaw != null) {
                client.player.setYaw(yaw);
            }
        }
        MinecraftServer server = client.getServer();
        if (server != null && client.player != null) {
            UUID uuid = client.player.getUuid();
            server.execute(() -> {
                ServerPlayerEntity sp = server.getPlayerManager().getPlayer(uuid);
                if (sp != null) {
                    sp.fallDistance = 0.0f;
                    sp.setVelocity(0, 0, 0);
                    float targetYaw = (yaw != null) ? yaw : sp.getYaw();
                    sp.teleport(sp.getServerWorld(), x, y, z, targetYaw, sp.getPitch());
                }
            });
        }
    }

    public static void forceResetToStreet() {
        isInsideBuilding = false;
        isInDepthLevel = false;
        isInForestLevel = false;
        isInXenLevel = false;
        hoveredDoor = null;
        DoorTransitionRenderer.isPlaying = false;
        LiminalInteriorManager.resetDepth();
        LiminalInteriorManager.disposeBuffers();
        DepthLevelManager.reset();
        SnowForestManager.reset();
        FinalForestCutsceneManager.reset();
        rebuildCombinedCollision();
        streetSpawnAnchor = null;
        lastCenterGX = Integer.MIN_VALUE;
        lastCenterGZ = Integer.MIN_VALUE;
    }

    public static void tick(MinecraftClient client) {
        if (!HorrorModelPool.isReady || client.player == null || client.world == null) return;
        ensureStreetSpawnIfNeeded(client);
        ClientPlayerEntity player = client.player;

        if (transitionGraceTicks > 0) {
            transitionGraceTicks--;
        }

        if (player.isDead() || player.getHealth() <= 0.0f) {
            if (isInsideBuilding || isInDepthLevel || isInForestLevel || isInXenLevel || FinalForestCutsceneManager.active || DoorTransitionRenderer.isPlaying) {
                forceResetToStreet();
            }
            return;
        }

        if (!isInsideBuilding && !isInDepthLevel && !isInForestLevel && !isInXenLevel && !FinalForestCutsceneManager.active && !DoorTransitionRenderer.isPlaying && player.getY() > 150.0) {
            if (player.getY() >= XEN_Y - 30.0) {
                enterXenLevel(client);
                return;
            } else if (player.getY() >= SnowForestManager.FOREST_Y - 45.0) {
                isInForestLevel = true;
                Vec3d sp = SnowForestManager.getSpawnPoint();
                SnowForestManager.enterForest(System.nanoTime(), sp.x, sp.z);
                teleportPlayer(client, sp.x, sp.y, sp.z, null);
            } else if (player.getY() >= DepthLevelManager.DEPTH_Y - 20.0) {
                isInDepthLevel = true;
                DepthLevelManager.reset();
                DepthLevelManager.generateNetwork(System.nanoTime());
                teleportPlayer(client, DepthLevelManager.spawnPoint.x, DepthLevelManager.spawnPoint.y, DepthLevelManager.spawnPoint.z, null);
            } else {
                isInsideBuilding = true;
                LiminalInteriorManager.resetDepth();
                LiminalInteriorManager.generateNewRoom(System.nanoTime());
                teleportPlayer(client, LiminalInteriorManager.spawnPoint.x, LiminalInteriorManager.spawnPoint.y, LiminalInteriorManager.spawnPoint.z, null);
            }
            return;
        }

        if ((isInsideBuilding || isInDepthLevel || isInForestLevel || isInXenLevel) && !FinalForestCutsceneManager.active && player.getY() < 150.0 && !DoorTransitionRenderer.isPlaying && transitionGraceTicks == 0) {
            forceResetToStreet();
        }

        while (com.example.cscraft.client.CSCraftClient.flashlightKey.wasPressed()) {
            flashlightOn = !flashlightOn;
            player.playSound(SoundEvents.UI_BUTTON_CLICK.value(), SoundCategory.PLAYERS, 0.45f, flashlightOn ? 1.45f : 1.15f);
        }
        while (client.options.swapHandsKey.wasPressed()) {
        }
        if (!player.getOffHandStack().isEmpty()) {
            player.getInventory().offHand.set(0, ItemStack.EMPTY);
        }

        if (DoorTransitionRenderer.isPlaying) {
            DoorTransitionRenderer.tick(client);
            hoveredDoor = null;
            return;
        }

        boolean eDown = client.currentScreen == null && com.example.cscraft.client.CSCraftClient.interactKey.isPressed();

        if (FinalForestCutsceneManager.active) {
            FinalForestCutsceneManager.tick(client, eDown && !wasUseKeyDown);
            wasUseKeyDown = eDown;
            return;
        }

        if (isInXenLevel) {
            tickInXenLevel(client, player, eDown);
        } else if (isInForestLevel) {
            tickInForestLevel(client, player, eDown);
        } else if (isInDepthLevel) {
            tickInsideDepthLevel(client, player, eDown);
        } else if (isInsideBuilding) {
            tickInsideInterior(client, player, eDown);
        } else {
            tickOnStreet(client, player, eDown);
        }

        wasUseKeyDown = eDown;
    }

    private static void tickInForestLevel(MinecraftClient client, ClientPlayerEntity player, boolean eDown) {
        SnowForestManager.tick(player.getX(), player.getZ());

        Vec3d eye = player.getCameraPosVec(1.0f);
        Vec3d end = eye.add(player.getRotationVec(1.0f).multiply(3.5));

        Box hitCube = null;
        double bestDist = 3.5;

        for (SnowForestManager.ForestCell cell : SnowForestManager.getActiveCells()) {
            if (cell.anomalyBounds == null) continue;
            Optional<Vec3d> hit = cell.anomalyBounds.raycast(eye, end);
            if (hit.isPresent()) {
                double d = hit.get().distanceTo(eye);
                if (d < bestDist) {
                    bestDist = d;
                    hitCube = cell.anomalyBounds;
                }
            }
        }

        hoveredDoor = (hitCube != null) ? new DoorTrigger(hitCube, true, Vec3d.ZERO, 0f) : null;

        if (hitCube != null && eDown && !wasUseKeyDown) {
            DoorTransitionRenderer.start(() -> enterXenLevel(client));
        }
    }

    private static void tickInXenLevel(MinecraftClient client, ClientPlayerEntity player, boolean eDown) {
        if (transitionGraceTicks == 0) {
            double dist = Math.hypot(player.getX(), player.getZ());
            if (dist > XEN_MAX_RADIUS) {
                double ang = Math.atan2(player.getZ(), player.getX());
                double nx = -Math.cos(ang) * 9.0;
                double nz = -Math.sin(ang) * 9.0;
                float faceYaw = (float) Math.toDegrees(Math.atan2(-nx, -nz));
                teleportPlayer(client, nx, XEN_Y + 0.2, nz, faceYaw);
                return;
            }
        }

        double rad = 1.9 * XEN_CORE_SCALE * 0.5;
        Box coreBox = new Box(
                XEN_CORE_POS.x - rad, XEN_CORE_POS.y - rad, XEN_CORE_POS.z - rad,
                XEN_CORE_POS.x + rad, XEN_CORE_POS.y + rad, XEN_CORE_POS.z + rad
        );
        Vec3d eye = player.getCameraPosVec(1.0f);
        Vec3d end = eye.add(player.getRotationVec(1.0f).multiply(7.5));
        boolean aimed = coreBox.raycast(eye, end).isPresent() || player.getPos().squaredDistanceTo(XEN_CORE_POS) <= 22.0;

        hoveredDoor = aimed ? new DoorTrigger(coreBox, true, Vec3d.ZERO, 0f) : null;
        if (aimed && eDown && !wasUseKeyDown) {
            player.playSound(SoundEvents.UI_BUTTON_CLICK.value(), SoundCategory.BLOCKS, 0.6f, 1.2f);
            client.setScreen(new ConsoleLogScreen());
        }
    }

    private static void renderXenObjects(MinecraftClient client, MatrixStack matrices, Vec3d cam, float tickDelta) {
        ensureXenScene();
        BlockRenderManager brm = client.getBlockRenderManager();
        VertexConsumerProvider.Immediate vcp = client.getBufferBuilders().getEntityVertexConsumers();

        CoreCommandBlockRenderer.renderAt(
                brm,
                xenCoreState,
                XEN_CORE_POS,
                cam,
                tickDelta,
                matrices,
                vcp
        );

        float t = ((System.nanoTime() % 100000000000L) * 1e-9f) + tickDelta * 0.05f;

        matrices.push();
        matrices.translate(XEN_CORE_POS.x - cam.x, XEN_CORE_POS.y - cam.y, XEN_CORE_POS.z - cam.z);
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(22.0f));
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(10.0f));

        for (RingNode node : xenRing) {
            float a = node.angle + t * node.speed;
            float nx = (float) Math.cos(a) * node.radius;
            float nz = (float) Math.sin(a) * node.radius;
            float ny = node.yOffset + (float) Math.sin(a * 2.0f) * 0.14f;

            matrices.push();
            matrices.translate(nx, ny, nz);
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(t * node.spin));
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(t * node.spin * 0.7f));
            matrices.scale(node.scale, node.scale, node.scale);
            matrices.translate(-0.5f, -0.5f, -0.5f);
            brm.renderBlockAsEntity(node.state, matrices, vcp, LightmapTextureManager.MAX_LIGHT_COORDINATE, OverlayTexture.DEFAULT_UV);
            matrices.pop();
        }
        matrices.pop();

        for (DistantRemnant rem : xenRemnants) {
            matrices.push();
            matrices.translate(rem.x - cam.x, rem.y - cam.y, rem.z - cam.z);
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(rem.yaw));
            for (int i = 0; i < rem.offsets.size(); i++) {
                int[] o = rem.offsets.get(i);
                BlockState st = rem.states.get(i);
                matrices.push();
                matrices.translate(o[0], o[1], o[2]);
                brm.renderBlockAsEntity(st, matrices, vcp, LightmapTextureManager.MAX_LIGHT_COORDINATE, OverlayTexture.DEFAULT_UV);
                matrices.pop();
            }
            matrices.pop();
        }

        vcp.draw();
    }

    private static void tickInsideDepthLevel(MinecraftClient client, ClientPlayerEntity player, boolean eDown) {
        Vec3d eye = player.getCameraPosVec(1.0f);
        Vec3d end = eye.add(player.getRotationVec(1.0f).multiply(2.8));

        DepthLevelManager.DepthComputer foundPc = null;
        double bestPcDist = 2.8;
        for (DepthLevelManager.DepthComputer pc : DepthLevelManager.computers) {
            Optional<Vec3d> hit = pc.bounds.raycast(eye, end);
            if (hit.isPresent()) {
                double d = hit.get().distanceTo(eye);
                if (d < bestPcDist) {
                    bestPcDist = d;
                    foundPc = pc;
                }
            }
        }

        if (foundPc != null) {
            hoveredDoor = new DoorTrigger(foundPc.bounds, true, Vec3d.ZERO, 0f);
            if (eDown && !wasUseKeyDown) {
                player.playSound(SoundEvents.UI_BUTTON_CLICK.value(), SoundCategory.BLOCKS, 0.6f, 1.35f);
                client.setScreen(new ComputerDesktopScreen(foundPc));
            }
            return;
        }

        DepthLevelManager.DepthDoor found = null;
        double bestDist = 2.6;

        for (DepthLevelManager.DepthDoor door : DepthLevelManager.doors) {
            Optional<Vec3d> hit = door.bounds.raycast(eye, end);
            if (hit.isPresent()) {
                double d = hit.get().distanceTo(eye);
                if (d < bestDist) {
                    bestDist = d;
                    found = door;
                }
            }
        }

        boolean canOpen = found != null
                && found.outcome != DepthLevelManager.DoorOutcome.LOCKED
                && (found.outcome != DepthLevelManager.DoorOutcome.FOREST_EXIT || DepthLevelManager.forestUnlocked);

        hoveredDoor = (found != null)
                ? new DoorTrigger(found.bounds, canOpen, Vec3d.ZERO, 0f)
                : null;

        if (eDown && !wasUseKeyDown && found != null) {
            if (found.outcome == DepthLevelManager.DoorOutcome.LOCKED) {
                player.playSound(SoundEvents.BLOCK_IRON_DOOR_CLOSE, SoundCategory.BLOCKS, 0.7f, 0.65f);
                player.sendMessage(Text.literal("§cIt looks like the lock is broken. I can't open it."), true);
                return;
            }

            if (found.outcome == DepthLevelManager.DoorOutcome.FOREST_EXIT && !DepthLevelManager.forestUnlocked) {
                player.playSound(SoundEvents.BLOCK_IRON_DOOR_CLOSE, SoundCategory.BLOCKS, 0.7f, 0.55f);
                player.sendMessage(Text.literal("§eElectronic lock engaged. Override via office terminal."), true);
                return;
            }

            final DepthLevelManager.DoorOutcome outcome = found.outcome;
            DoorTransitionRenderer.start(() -> {
                if (outcome == DepthLevelManager.DoorOutcome.BACK_TO_STAIRS) {
                    isInDepthLevel = false;
                    isInsideBuilding = true;
                    DepthLevelManager.reset();
                    if (LiminalInteriorManager.depthLevel < 2) {
                        LiminalInteriorManager.depthLevel = 2;
                    }
                    LiminalInteriorManager.generateNewRoom(System.nanoTime());
                    teleportPlayer(client, LiminalInteriorManager.spawnPoint.x, LiminalInteriorManager.spawnPoint.y, LiminalInteriorManager.spawnPoint.z, null);
                } else if (outcome == DepthLevelManager.DoorOutcome.FOREST_EXIT) {
                    isInDepthLevel = false;
                    isInForestLevel = true;
                    DepthLevelManager.reset();
                    Vec3d sp = SnowForestManager.getSpawnPoint();
                    SnowForestManager.enterForest(System.nanoTime(), sp.x, sp.z);
                    teleportPlayer(client, sp.x, sp.y, sp.z, null);
                } else {
                    DepthLevelManager.generateNetwork(System.nanoTime());
                    teleportPlayer(client, DepthLevelManager.spawnPoint.x, DepthLevelManager.spawnPoint.y, DepthLevelManager.spawnPoint.z, null);
                }
            });
        }
    }

    private static void tickInsideInterior(MinecraftClient client, ClientPlayerEntity player, boolean eDown) {
        Vec3d eye = player.getCameraPosVec(1.0f);
        Vec3d end = eye.add(player.getRotationVec(1.0f).multiply(2.6));

        LiminalInteriorManager.InteriorDoor found = null;
        double bestDist = 2.6;

        for (LiminalInteriorManager.InteriorDoor door : LiminalInteriorManager.doors) {
            Optional<Vec3d> hit = door.bounds.raycast(eye, end);
            if (hit.isPresent()) {
                double d = hit.get().distanceTo(eye);
                if (d < bestDist) {
                    bestDist = d;
                    found = door;
                }
            }
        }

        hoveredDoor = (found != null) ? new DoorTrigger(found.bounds, !found.isLocked, Vec3d.ZERO, 0f) : null;

        if (eDown && !wasUseKeyDown && found != null) {
            if (found.isLocked) {
                player.playSound(SoundEvents.BLOCK_IRON_DOOR_CLOSE, SoundCategory.BLOCKS, 0.7f, 0.65f);
                player.sendMessage(Text.literal("§cIt looks like the lock is broken. I can't open it."), true);
                return;
            }

            final boolean exitToStreet = found.isExitToStreet;
            final boolean dropToDepth = (LiminalInteriorManager.depthLevel >= 2)
                    && (new Random().nextFloat() < Math.min(0.85f, 0.40f + (LiminalInteriorManager.depthLevel - 2) * 0.18f));

            DoorTransitionRenderer.start(() -> {
                if (dropToDepth) {
                    isInsideBuilding = false;
                    isInDepthLevel = true;
                    LiminalInteriorManager.disposeBuffers();
                    DepthLevelManager.reset();
                    DepthLevelManager.generateNetwork(System.nanoTime());
                    teleportPlayer(client, DepthLevelManager.spawnPoint.x, DepthLevelManager.spawnPoint.y, DepthLevelManager.spawnPoint.z, null);
                } else if (exitToStreet) {
                    exitToRandomStreetDoor(client);
                } else {
                    LiminalInteriorManager.generateNewRoom(System.nanoTime());
                    teleportPlayer(client, LiminalInteriorManager.spawnPoint.x, LiminalInteriorManager.spawnPoint.y, LiminalInteriorManager.spawnPoint.z, null);
                }
            });
        }
    }

    private static void tickOnStreet(MinecraftClient client, ClientPlayerEntity player, boolean eDown) {
        if (streetSpawnAnchor == null) {
            streetSpawnAnchor = new Vec3d(player.getX(), player.getY(), player.getZ());
            activeCells.clear();
            lastCenterGX = Integer.MIN_VALUE;
            lastCenterGZ = Integer.MIN_VALUE;
            updateChunksAround(player.getX(), player.getZ(), true);
        } else {
            updateChunksAround(player.getX(), player.getZ(), false);
        }

        if (player.getY() < 150.0 && LiminalInteriorManager.depthLevel != 0) {
            LiminalInteriorManager.resetDepth();
        }

        Vec3d eye = player.getCameraPosVec(1.0f);
        Vec3d end = eye.add(player.getRotationVec(1.0f).multiply(2.6));
        DoorTrigger found = null;
        double bestDist = 2.6;

        for (CityCell cell : activeCells.values()) {
            for (DoorTrigger door : cell.doors) {
                Optional<Vec3d> hit = door.worldBounds.raycast(eye, end);
                if (hit.isPresent()) {
                    double d = hit.get().distanceTo(eye);
                    if (d < bestDist) {
                        bestDist = d;
                        found = door;
                    }
                }
            }
        }
        hoveredDoor = found;

        if (eDown && !wasUseKeyDown && hoveredDoor != null) {
            if (!hoveredDoor.leadsInside) {
                player.playSound(SoundEvents.BLOCK_IRON_DOOR_CLOSE, SoundCategory.BLOCKS, 0.7f, 0.65f);
                player.sendMessage(Text.literal("§cIt looks like the lock is broken. I can't open it."), true);
                return;
            }

            lastStreetPos = player.getPos();
            DoorTransitionRenderer.start(() -> {
                isInsideBuilding = true;
                isInDepthLevel = false;
                isInForestLevel = false;
                isInXenLevel = false;
                LiminalInteriorManager.resetDepth();
                LiminalInteriorManager.generateNewRoom(System.nanoTime());
                teleportPlayer(client, LiminalInteriorManager.spawnPoint.x, LiminalInteriorManager.spawnPoint.y, LiminalInteriorManager.spawnPoint.z, null);
            });
        }
    }

    private static void exitToRandomStreetDoor(MinecraftClient client) {
        isInsideBuilding = false;
        isInDepthLevel = false;
        isInForestLevel = false;
        isInXenLevel = false;
        LiminalInteriorManager.resetDepth();
        LiminalInteriorManager.disposeBuffers();
        DepthLevelManager.reset();
        SnowForestManager.reset();

        List<DoorTrigger> allStreetDoors = new ArrayList<>();
        for (CityCell cell : activeCells.values()) {
            allStreetDoors.addAll(cell.doors);
        }

        if (!allStreetDoors.isEmpty()) {
            DoorTrigger randomExit = allStreetDoors.get(new Random().nextInt(allStreetDoors.size()));
            teleportPlayer(client, randomExit.exitLandingPos.x, randomExit.exitLandingPos.y, randomExit.exitLandingPos.z, randomExit.exitYaw);
        } else {
            teleportPlayer(client, lastStreetPos.x, lastStreetPos.y, lastStreetPos.z, null);
        }

        rebuildCombinedCollision();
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
        rebuildCombinedCollision();
    }

    private static CityCell generateCell(int gx, int gz) {
        boolean roadX = (Math.floorMod(gz, 3) == 0);
        boolean roadZ = (Math.floorMod(gx, 3) == 0);
        boolean isCross = roadX && roadZ;
        boolean alongZ = !roadX;

        CityCell cell = new CityCell(gx, gz, isCross, alongZ);
        Random rng = new Random(worldSeed ^ (gx * 73856093L) ^ (gz * 19349663L));

        double centerX = gx * CHUNK_SIZE + CHUNK_SIZE * 0.5;
        double centerZ = gz * CHUNK_SIZE + CHUNK_SIZE * 0.5;

        if (isCross) {
            int[] corners = {-1, 1};
            for (int sx : corners) {
                for (int sz : corners) {
                    double cornerBaseX = centerX + sx * (ROAD_WIDTH * 0.5 + 3.0);
                    double cornerBaseZ = centerZ + sz * (ROAD_WIDTH * 0.5 + 3.0);

                    if (rng.nextFloat() < 0.65f) {
                        double tx = cornerBaseX + sx * (2.0 + rng.nextDouble() * 8.0);
                        double tz = cornerBaseZ + sz * (2.0 + rng.nextDouble() * 8.0);
                        tryPlaceProp(cell, HorrorModelPool.get("tree"), tx, BASE_Y + getSnowHeight(tx, tz) - 0.08, tz, rng.nextFloat() * 360f, rng, true);
                    }
                    for (int i = 0; i < 3; i++) {
                        String nature = rng.nextBoolean() ? "bush" : "rock";
                        double nx = cornerBaseX + sx * (rng.nextDouble() * 12.0);
                        double nz = cornerBaseZ + sz * (rng.nextDouble() * 12.0);
                        tryPlaceProp(cell, HorrorModelPool.get(nature), nx, BASE_Y + getSnowHeight(nx, nz) - 0.12, nz, rng.nextFloat() * 360f, rng, false);
                    }
                    if (rng.nextFloat() < 0.35f) {
                        String urban = rng.nextBoolean() ? "barrel" : "junk";
                        double ux = cornerBaseX + sx * 1.5;
                        double uz = cornerBaseZ + sz * 1.5;
                        tryPlaceProp(cell, HorrorModelPool.get(urban), ux, BASE_Y + getSnowHeight(ux, uz) - 0.06, uz, rng.nextFloat() * 360f, rng, true);
                    }
                }
            }
            buildSnowTerrainMesh(cell);
            return cell;
        }

        if (roadX || roadZ) {
            String[] buildings = {"house1", "house2", "garages", "kiosk"};
            for (int side : new int[]{-1, 1}) {
                String pick = buildings[rng.nextInt(buildings.length)];
                HorrorModelPool.ModelTemplate tpl = HorrorModelPool.get(pick);
                if (tpl != null) {
                    float yaw = alongZ ? (side == -1 ? 90f : -90f) : (side == -1 ? 0f : 180f);
                    double[] pos = alignFrontEdgeToRoad(tpl, centerX, centerZ, side, alongZ, yaw, 5.8);
                    float scale = getModelScale(tpl.name);
                    double houseGround = BASE_Y + Math.min(0.35, getSnowHeight(pos[0], pos[1]));
                    double wy = houseGround - (tpl.localBounds.minY * scale);
                    Box candidateBox = transformBox(tpl.localBounds, pos[0], wy, pos[1], yaw, scale);

                    if (!isTooCloseToSpawn(candidateBox)) {
                        if (!tryPlaceProp(cell, tpl, pos[0], houseGround, pos[1], yaw, rng, true)) {
                            HorrorModelPool.ModelTemplate fallback = HorrorModelPool.get("kiosk");
                            if (fallback != null) {
                                float fbScale = getModelScale(fallback.name);
                                double[] fbPos = alignFrontEdgeToRoad(fallback, centerX, centerZ, side, alongZ, yaw, 5.8);
                                double fbGround = BASE_Y + Math.min(0.35, getSnowHeight(fbPos[0], fbPos[1]));
                                double fbWy = fbGround - (fallback.localBounds.minY * fbScale);
                                Box fbBox = transformBox(fallback.localBounds, fbPos[0], fbWy, fbPos[1], yaw, fbScale);
                                if (!isTooCloseToSpawn(fbBox)) {
                                    tryPlaceProp(cell, fallback, fbPos[0], fbGround, fbPos[1], yaw, rng, true);
                                }
                            }
                        }
                    }
                }

                if (rng.nextFloat() < 0.45f) {
                    HorrorModelPool.ModelTemplate car = HorrorModelPool.get("car");
                    if (car != null) {
                        float carYaw = alongZ ? 0f : 90f;
                        double[] cPos = alignFrontEdgeToRoad(car, centerX, centerZ, side, alongZ, carYaw, 4.3);
                        double cx = alongZ ? cPos[0] : (centerX + (rng.nextBoolean() ? 11.0 : -11.0));
                        double cz = alongZ ? (centerZ + (rng.nextBoolean() ? 11.0 : -11.0)) : cPos[1];
                        tryPlaceProp(cell, car, cx, BASE_Y + getSnowHeight(cx, cz) - 0.08, cz, carYaw, rng, true);
                    }
                }

                int urbanCount = 2 + rng.nextInt(3);
                for (int u = 0; u < urbanCount; u++) {
                    String propName = rng.nextFloat() < 0.55f ? "barrel" : "junk";
                    double along = (rng.nextDouble() - 0.5) * (CHUNK_SIZE - 4.0);
                    double depth = side * (5.2 + rng.nextDouble() * 16.0);
                    double ux = alongZ ? (centerX + depth) : (centerX + along);
                    double uz = alongZ ? (centerZ + along) : (centerZ + depth);
                    tryPlaceProp(cell, HorrorModelPool.get(propName), ux, BASE_Y + getSnowHeight(ux, uz) - 0.08, uz, rng.nextFloat() * 360f, rng, true);
                }

                HorrorModelPool.ModelTemplate tree = HorrorModelPool.get("tree");
                int treesPlaced = 0;
                for (int attempt = 0; attempt < 8 && treesPlaced < 2; attempt++) {
                    double randAlong = (rng.nextDouble() - 0.5) * (CHUNK_SIZE - 5.0);
                    double randDepth = side * (6.5 + rng.nextDouble() * 15.5);
                    double tx = alongZ ? (centerX + randDepth) : (centerX + randAlong);
                    double tz = alongZ ? (centerZ + randAlong) : (centerZ + randDepth);
                    if (tryPlaceProp(cell, tree, tx, BASE_Y + getSnowHeight(tx, tz) - 0.08, tz, rng.nextFloat() * 360f, rng, true)) {
                        treesPlaced++;
                    }
                }

                String[] foliage = {"bush", "fern", "rock"};
                for (int f = 0; f < 6; f++) {
                    String fName = foliage[rng.nextInt(foliage.length)];
                    double randAlong = (rng.nextDouble() - 0.5) * (CHUNK_SIZE - 3.0);
                    double randDepth = side * (5.2 + rng.nextDouble() * 17.5);
                    double fx = alongZ ? (centerX + randDepth) : (centerX + randAlong);
                    double fz = alongZ ? (centerZ + randAlong) : (centerZ + randDepth);
                    tryPlaceProp(cell, HorrorModelPool.get(fName), fx, BASE_Y + getSnowHeight(fx, fz) - 0.14, fz, rng.nextFloat() * 360f, rng, false);
                }
            }
        }

        buildSnowTerrainMesh(cell);
        return cell;
    }

    private static void buildSnowTerrainMesh(CityCell cell) {
        double startX = cell.gx * CHUNK_SIZE;
        double startZ = cell.gz * CHUNK_SIZE;
        double step = (double) CHUNK_SIZE / SNOW_GRID;

        double[][] hGrid = new double[SNOW_GRID + 1][SNOW_GRID + 1];
        for (int ix = 0; ix <= SNOW_GRID; ix++) {
            for (int iz = 0; iz <= SNOW_GRID; iz++) {
                double wx = startX + ix * step;
                double wz = startZ + iz * step;
                double h = getSnowHeight(wx, wz);

                for (DoorTrigger door : cell.doors) {
                    double dcx = (door.worldBounds.minX + door.worldBounds.maxX) * 0.5;
                    double dcz = (door.worldBounds.minZ + door.worldBounds.maxZ) * 0.5;
                    double dist = Math.hypot(wx - dcx, wz - dcz);
                    if (dist < 2.6) {
                        double t = Math.max(0.0, (dist - 1.0) / 1.6);
                        double smooth = t * t * (3.0 - 2.0 * t);
                        double doorFloorH = Math.max(0.05, door.worldBounds.minY - BASE_Y);
                        h = MathHelper.lerp(smooth, doorFloorH, h);
                    }
                }
                hGrid[ix][iz] = h;
            }
        }

        VertexBuffer vbo = new VertexBuffer(VertexBuffer.Usage.STATIC);
        BufferBuilder buf = Tessellator.getInstance().getBuffer();
        buf.begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_TEXTURE_COLOR_NORMAL);

        float uvScale = 12.0f / CHUNK_SIZE;

        for (int ix = 0; ix < SNOW_GRID; ix++) {
            for (int iz = 0; iz < SNOW_GRID; iz++) {
                double lx0 = ix * step;
                double lz0 = iz * step;
                double lx1 = (ix + 1) * step;
                double lz1 = (iz + 1) * step;

                double h00 = hGrid[ix][iz];
                double h01 = hGrid[ix][iz + 1];
                double h11 = hGrid[ix + 1][iz + 1];
                double h10 = hGrid[ix + 1][iz];

                Vec3d n00 = computeSnowNormal(startX + lx0, startZ + lz0);
                Vec3d n01 = computeSnowNormal(startX + lx0, startZ + lz1);
                Vec3d n11 = computeSnowNormal(startX + lx1, startZ + lz1);
                Vec3d n10 = computeSnowNormal(startX + lx1, startZ + lz0);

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

                Vec3d w00 = new Vec3d(startX + lx0, BASE_Y + h00, startZ + lz0);
                Vec3d w01 = new Vec3d(startX + lx0, BASE_Y + h01, startZ + lz1);
                Vec3d w11 = new Vec3d(startX + lx1, BASE_Y + h11, startZ + lz1);
                Vec3d w10 = new Vec3d(startX + lx1, BASE_Y + h10, startZ + lz0);
                cell.snowTris.add(new MapCollision.Triangle(w00, w01, w11));
                cell.snowTris.add(new MapCollision.Triangle(w00, w11, w10));
            }
        }

        vbo.bind();
        vbo.upload(buf.end());
        VertexBuffer.unbind();
        cell.snowVbo = vbo;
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
        return (int) MathHelper.clamp(185.0 + h * 55.0, 180.0, 255.0);
    }

    private static void emitSnowVert(BufferBuilder buf, double x, double y, double z,
                                     float u, float v, Vec3d n, int shade) {
        int r = (int) (shade * 0.94f);
        int g = (int) (shade * 0.97f);
        int b = shade;
        buf.vertex((float) x, (float) y, (float) z)
                .texture(u, v)
                .color(r, g, b, 255)
                .normal((float) n.x, (float) n.y, (float) n.z)
                .next();
    }

    private static double[] alignFrontEdgeToRoad(HorrorModelPool.ModelTemplate tpl, double centerX, double centerZ,
                                                 int side, boolean alongZ, float yaw, double distFromRoadCenter) {
        float scale = getModelScale(tpl.name);
        Box rot = transformBox(tpl.localBounds, 0, 0, 0, yaw, scale);

        if (alongZ) {
            double modelCenterX = (rot.minX + rot.maxX) * 0.5;
            double halfDepthX = (rot.maxX - rot.minX) * 0.5;
            double targetCenterX = centerX + side * (distFromRoadCenter + halfDepthX);
            double targetCenterZ = centerZ - (rot.minZ + rot.maxZ) * 0.5;
            return new double[]{targetCenterX - modelCenterX, targetCenterZ};
        } else {
            double modelCenterZ = (rot.minZ + rot.maxZ) * 0.5;
            double halfDepthZ = (rot.maxZ - rot.minZ) * 0.5;
            double targetCenterZ = centerZ + side * (distFromRoadCenter + halfDepthZ);
            double targetCenterX = centerX - (rot.minX + rot.maxX) * 0.5;
            return new double[]{targetCenterX, targetCenterZ - modelCenterZ};
        }
    }

    private static boolean tryPlaceProp(CityCell currentCell, HorrorModelPool.ModelTemplate tpl,
                                        double wx, double groundY, double wz, float yawDeg, Random rng,
                                        boolean isSolidObject) {
        if (tpl == null) return false;

        float scale = getModelScale(tpl.name);
        double wy = groundY - (tpl.localBounds.minY * scale);
        Box candidateBox = transformBox(tpl.localBounds, wx, wy, wz, yawDeg, scale);

        Box checkBox = new Box(
                candidateBox.minX + 0.25, BASE_Y, candidateBox.minZ + 0.25,
                candidateBox.maxX - 0.25, BASE_Y + 50.0, candidateBox.maxZ - 0.25
        );

        for (PlacedProp existing : currentCell.props) {
            if (!isSolidObject && !existing.blocksPlacement) continue;
            if (boxesOverlapXZ(checkBox, existing.worldBounds)) {
                return false;
            }
        }
        for (CityCell neighbor : activeCells.values()) {
            if (Math.abs(neighbor.gx - currentCell.gx) <= 1 && Math.abs(neighbor.gz - currentCell.gz) <= 1) {
                for (PlacedProp existing : neighbor.props) {
                    if (!isSolidObject && !existing.blocksPlacement) continue;
                    if (boxesOverlapXZ(checkBox, existing.worldBounds)) {
                        return false;
                    }
                }
            }
        }

        currentCell.props.add(new PlacedProp(tpl, wx, wy, wz, yawDeg, scale, candidateBox, isSolidObject));

        double roadCenterX = currentCell.gx * CHUNK_SIZE + CHUNK_SIZE * 0.5;
        double roadCenterZ = currentCell.gz * CHUNK_SIZE + CHUNK_SIZE * 0.5;

        for (Box localDoor : tpl.localDoorTriggers) {
            Box worldDoor = transformBox(localDoor, wx, wy, wz, yawDeg, scale);
            boolean canEnter = rng.nextFloat() < 0.75f;

            double doorCenterX = (worldDoor.minX + worldDoor.maxX) * 0.5;
            double doorCenterZ = (worldDoor.minZ + worldDoor.maxZ) * 0.5;
            Vec3d toRoad = new Vec3d(roadCenterX - doorCenterX, 0, roadCenterZ - doorCenterZ);
            if (toRoad.lengthSquared() > 0.001) {
                toRoad = toRoad.normalize();
            } else {
                toRoad = new Vec3d(0, 0, 1);
            }
            double lx = doorCenterX + toRoad.x * 1.4;
            double lz = doorCenterZ + toRoad.z * 1.4;
            double ly = BASE_Y + getSnowHeight(lx, lz) + 0.12;
            Vec3d landing = new Vec3d(lx, ly, lz);
            float outYaw = (float) Math.toDegrees(Math.atan2(-toRoad.x, toRoad.z));

            currentCell.doors.add(new DoorTrigger(worldDoor, canEnter, landing, outYaw));
        }
        return true;
    }

    private static boolean boxesOverlapXZ(Box a, Box b) {
        return a.minX < b.maxX && a.maxX > b.minX && a.minZ < b.maxZ && a.maxZ > b.minZ;
    }

    private static void rebuildCombinedCollision() {
        List<MapCollision.Triangle> allTris = new ArrayList<>();

        for (CityCell cell : activeCells.values()) {
            allTris.addAll(cell.snowTris);

            for (PlacedProp prop : cell.props) {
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

    private static void ensurePlanesBuilt() {
        if (planesBuilt) return;
        float s = CHUNK_SIZE;
        roadStraightVbo = buildQuadVbo(ROAD_START, 0.038f, 0, ROAD_WIDTH, s, 2f, 12f);
        roadCrossVbo = buildQuadVbo(0, 0.042f, ROAD_START, s, ROAD_WIDTH, 12f, 2f);
        planesBuilt = true;
    }

    private static VertexBuffer buildQuadVbo(float x, float y, float z, float w, float d, float uMax, float vMax) {
        VertexBuffer vbo = new VertexBuffer(VertexBuffer.Usage.STATIC);
        BufferBuilder buf = Tessellator.getInstance().getBuffer();
        buf.begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_TEXTURE_COLOR_NORMAL);

        buf.vertex(x, y, z).texture(0, 0).color(220, 225, 235, 255).normal(0, 1, 0).next();
        buf.vertex(x, y, z + d).texture(0, vMax).color(220, 225, 235, 255).normal(0, 1, 0).next();
        buf.vertex(x + w, y, z + d).texture(uMax, vMax).color(220, 225, 235, 255).normal(0, 1, 0).next();

        buf.vertex(x, y, z).texture(0, 0).color(220, 225, 235, 255).normal(0, 1, 0).next();
        buf.vertex(x + w, y, z + d).texture(uMax, vMax).color(220, 225, 235, 255).normal(0, 1, 0).next();
        buf.vertex(x + w, y, z).texture(uMax, 0).color(220, 225, 235, 255).normal(0, 1, 0).next();

        vbo.bind();
        vbo.upload(buf.end());
        VertexBuffer.unbind();
        return vbo;
    }

    public static void render(WorldRenderContext context) {
        if (!HorrorModelPool.isReady) return;

        MatrixStack matrices = context.matrixStack();
        Vec3d cam = context.camera().getPos();
        Matrix4f proj = RenderSystem.getProjectionMatrix();

        if (FinalForestCutsceneManager.active) {
            FinalForestCutsceneManager.render(matrices, cam, proj, flashlightOn, context.tickDelta());
            return;
        }

        if (isInXenLevel) {
            xenSky.render(context);
            MinecraftClient client = MinecraftClient.getInstance();
            matrices.push();
            matrices.translate(XEN_CORE_POS.x, XEN_CORE_POS.y, XEN_CORE_POS.z);
            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(22.0f));
            matrices.scale(XEN_CORE_SCALE, XEN_CORE_SCALE, XEN_CORE_SCALE);
            matrices.translate(-XEN_CORE_POS.x, -XEN_CORE_POS.y, -XEN_CORE_POS.z);
            CoreCommandBlockRenderer.renderAt(
                    client.getBlockRenderManager(),
                    xenCoreState,
                    XEN_CORE_POS,
                    cam,
                    context.tickDelta(),
                    matrices,
                    client.getBufferBuilders().getEntityVertexConsumers()
            );
            matrices.pop();
            renderXenObjects(client, matrices, cam, context.tickDelta());
            return;
        }

        if (isInForestLevel) {
            SnowForestManager.render(matrices, cam, proj, flashlightOn);
            return;
        }

        if (isInDepthLevel) {
            if (ModShaders.csModelShader != null) {
                var uDepth = ModShaders.csModelShader.getUniform("IsDepthLevel");
                if (uDepth != null) uDepth.set(1.0f);
            }
            DepthLevelManager.render(matrices, cam, proj, flashlightOn);
            return;
        }

        if (ModShaders.csModelShader != null) {
            RenderSystem.setShader(ModShaders::getActiveModelShader);

            var uDepth = ModShaders.csModelShader.getUniform("IsDepthLevel");
            if (uDepth != null) uDepth.set(0.0f);

            var uFlash = ModShaders.csModelShader.getUniform("FlashlightOn");
            if (uFlash != null) uFlash.set(flashlightOn ? 1.0f : 0.0f);

            var uFog = ModShaders.csModelShader.getUniform("FogEnd");
            if (uFog != null) uFog.set(isInsideBuilding ? 19.0f : 32.0f);

            var uAmb = ModShaders.csModelShader.getUniform("AmbientLevel");
            if (uAmb != null) uAmb.set(isInsideBuilding ? 0.015f : 0.032f);
        } else {
            RenderSystem.setShader(GameRenderer::getPositionTexColorNormalProgram);
        }

        if (isInsideBuilding) {
            LiminalInteriorManager.render(matrices, cam, proj);
            return;
        }

        ensurePlanesBuilt();

        RenderSystem.enableDepthTest();
        RenderSystem.disableCull();

        for (CityCell cell : activeCells.values()) {
            double cellX = cell.gx * CHUNK_SIZE;
            double cellZ = cell.gz * CHUNK_SIZE;

            matrices.push();
            matrices.translate(cellX - cam.x, BASE_Y - cam.y, cellZ - cam.z);
            Matrix4f cellMat = matrices.peek().getPositionMatrix();

            if (cell.snowVbo != null) {
                RenderSystem.setShaderTexture(0, TEX_SNOW);
                cell.snowVbo.bind();
                cell.snowVbo.draw(cellMat, proj, RenderSystem.getShader());
                VertexBuffer.unbind();
            }

            RenderSystem.setShaderTexture(0, TEX_ROAD);
            if (cell.isCrossroad) {
                roadStraightVbo.bind();
                roadStraightVbo.draw(cellMat, proj, RenderSystem.getShader());
                VertexBuffer.unbind();

                roadCrossVbo.bind();
                roadCrossVbo.draw(cellMat, proj, RenderSystem.getShader());
                VertexBuffer.unbind();
            } else if (cell.roadAlongZ) {
                roadStraightVbo.bind();
                roadStraightVbo.draw(cellMat, proj, RenderSystem.getShader());
                VertexBuffer.unbind();
            } else {
                roadCrossVbo.bind();
                roadCrossVbo.draw(cellMat, proj, RenderSystem.getShader());
                VertexBuffer.unbind();
            }
            matrices.pop();

            for (PlacedProp prop : cell.props) {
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
        }

        renderSnowfall(matrices, cam, proj);

        RenderSystem.enableCull();
    }

    private static void renderSnowfall(MatrixStack matrices, Vec3d cam, Matrix4f proj) {
        if (!snowInitialized) {
            Random rng = new Random(202611L);
            for (int i = 0; i < SNOW_COUNT; i++) {
                snowX[i] = (rng.nextFloat() - 0.5f) * 38.0f;
                snowY[i] = rng.nextFloat() * 18.0f;
                snowZ[i] = (rng.nextFloat() - 0.5f) * 38.0f;
                snowSpeed[i] = 1.1f + rng.nextFloat() * 2.2f;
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
    public static void startNewStreetRun(MinecraftClient client) {
        if (client == null) return;
        forceResetToStreet();
        streetSpawnAnchor = SPAWN_POS;
        lastStreetPos = SPAWN_POS;
        activeCells.clear();
        lastCenterGX = Integer.MIN_VALUE;
        lastCenterGZ = Integer.MIN_VALUE;
        updateChunksAround(SPAWN_POS.x, SPAWN_POS.z, true);
        teleportPlayer(client, SPAWN_POS.x, SPAWN_POS.y, SPAWN_POS.z, 0.0f);
    }

    public static void ensureStreetSpawnIfNeeded(MinecraftClient client) {
        if (client == null || client.player == null || client.world == null) return;
        if (streetSpawnAnchor == null && !isInsideBuilding && !isInDepthLevel && !isInForestLevel && !isInXenLevel) {
            startNewStreetRun(client);
        }
    }
}