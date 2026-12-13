package com.example.cscraft.client.horror;

import com.example.cscraft.entity.FastZombieEntity;
import com.example.cscraft.entity.ModEntities;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Box;

import java.util.List;
import java.util.Random;
import java.util.UUID;

public class HorrorZombieSpawner {

    private static final Random RNG = new Random(19042026L);
    private static final int MAX_ZOMBIES = 1;
    private static final int SPAWN_INTERVAL_TICKS = 120;
    private static final float SPAWN_CHANCE = 0.65f;

    public static void resetSession() {
    }

    public static void clearZombiesNear(ServerPlayerEntity player, double radius) {
        if (player == null || !(player.getWorld() instanceof ServerWorld world)) return;
        Box box = player.getBoundingBox().expand(radius);
        List<FastZombieEntity> zombies = world.getEntitiesByType(ModEntities.FAST_ZOMBIE, box, Entity::isAlive);
        for (FastZombieEntity zombie : zombies) {
            zombie.discard();
        }
    }

    public static void clearZombiesForClientPlayer(double radius) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.player == null) return;
        MinecraftServer server = client.getServer();
        if (server == null) return;
        UUID uuid = client.player.getUuid();
        server.execute(() -> {
            ServerPlayerEntity sp = server.getPlayerManager().getPlayer(uuid);
            if (sp != null) {
                clearZombiesNear(sp, radius);
            }
        });
    }

    public static boolean isTransitionActive() {
        return DoorTransitionRenderer.isPlaying || FinalForestCutsceneManager.active;
    }

    public static void tickPlayer(ServerPlayerEntity player) {
        if (player == null || !(player.getWorld() instanceof ServerWorld world)) return;

        if (isTransitionActive()) {
            clearZombiesNear(player, 48.0);
            return;
        }

        if (player.age % SPAWN_INTERVAL_TICKS != 0) return;
        if (RNG.nextFloat() > SPAWN_CHANCE) return;

        double playerY = player.getY();

        if (HorrorWorldManager.isInForestLevel || Math.abs(playerY - SnowForestManager.FOREST_Y) < 90.0) {
            spawnInForest(world, player);
        } else if (!HorrorWorldManager.isInsideBuilding
                && !HorrorWorldManager.isInDepthLevel
                && !HorrorWorldManager.isInXenLevel
                && playerY < 150.0) {
            spawnOnStreet(world, player);
        }
    }

    private static void spawnOnStreet(ServerWorld world, ServerPlayerEntity player) {
        Box searchBox = player.getBoundingBox().expand(36.0, 14.0, 36.0);
        int activeZombies = world.getEntitiesByType(ModEntities.FAST_ZOMBIE, searchBox, Entity::isAlive).size();
        if (activeZombies >= MAX_ZOMBIES) return;

        double angle = RNG.nextDouble() * Math.PI * 2.0;
        double distance = 15.0 + RNG.nextDouble() * 14.0;
        double spawnX = player.getX() + Math.cos(angle) * distance;
        double spawnZ = player.getZ() + Math.sin(angle) * distance;
        double spawnY = HorrorWorldManager.BASE_Y + HorrorWorldManager.getSnowHeight(spawnX, spawnZ) + 0.15;

        spawnDirect(world, spawnX, spawnY, spawnZ);
    }

    private static void spawnInForest(ServerWorld world, ServerPlayerEntity player) {
        Box searchBox = player.getBoundingBox().expand(36.0, 24.0, 36.0);
        int activeZombies = world.getEntitiesByType(ModEntities.FAST_ZOMBIE, searchBox, Entity::isAlive).size();
        if (activeZombies >= MAX_ZOMBIES) return;

        double angle = RNG.nextDouble() * Math.PI * 2.0;
        double distance = 12.0 + RNG.nextDouble() * 12.0;
        double spawnX = player.getX() + Math.cos(angle) * distance;
        double spawnZ = player.getZ() + Math.sin(angle) * distance;
        double spawnY = SnowForestManager.FOREST_Y + SnowForestManager.getSnowHeight(spawnX, spawnZ) + 0.25;

        spawnDirect(world, spawnX, spawnY, spawnZ);
    }

    private static void spawnDirect(ServerWorld world, double x, double y, double z) {
        Entity created = ModEntities.FAST_ZOMBIE.create(world);
        if (created == null) return;

        created.refreshPositionAndAngles(x, y, z, RNG.nextFloat() * 360.0f, 0.0f);
        if (created instanceof MobEntity mob) {
            mob.setPersistent();
        }
        world.spawnEntity(created);
    }
}