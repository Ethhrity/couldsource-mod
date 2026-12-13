package com.example.cscraft;

import com.example.cscraft.entity.GrenadeEntity;
import com.example.cscraft.entity.ModEntities;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.scoreboard.ScoreboardCriterion;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class CSCraft implements ModInitializer {
    public static final String MOD_ID = "cscraft";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public static final Identifier GRENADE_BOUNCE_PACKET = new Identifier(MOD_ID, "grenade_bounce");
    public static final Identifier WEAPON_DAMAGE_PACKET = new Identifier(MOD_ID, "weapon_damage");

    @Override
    public void onInitialize() {
        ModItems.register();
        ModSounds.register();
        ModEntities.init();

        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            Scoreboard scoreboard = server.getScoreboard();

            if (scoreboard.getNullableObjective("kills") == null) {
                scoreboard.addObjective(
                        "kills",
                        ScoreboardCriterion.PLAYER_KILL_COUNT,
                        Text.literal("Kills"),
                        ScoreboardCriterion.RenderType.INTEGER
                );
            }

            if (scoreboard.getNullableObjective("deaths") == null) {
                scoreboard.addObjective(
                        "deaths",
                        ScoreboardCriterion.DEATH_COUNT,
                        Text.literal("Deaths"),
                        ScoreboardCriterion.RenderType.INTEGER
                );
            }
        });

        ServerPlayNetworking.registerGlobalReceiver(
                GRENADE_BOUNCE_PACKET, (server, player, handler, buf, responseSender) -> {
                    int entityId = buf.readInt();
                    double x = buf.readDouble();
                    double y = buf.readDouble();
                    double z = buf.readDouble();
                    double vx = buf.readDouble();
                    double vy = buf.readDouble();
                    double vz = buf.readDouble();

                    server.execute(() -> {
                        if (player.getWorld() != null) {
                            Entity entity = player.getWorld().getEntityById(entityId);
                            if (entity instanceof GrenadeEntity grenade) {
                                grenade.setPos(x, y, z);
                                grenade.setVelocity(vx, vy, vz);
                                grenade.velocityDirty = true;
                            }
                        }
                    });
                }
        );

        ServerPlayNetworking.registerGlobalReceiver(
                WEAPON_DAMAGE_PACKET, (server, player, handler, buf, responseSender) -> {
                    int targetId = buf.readInt();
                    float damage = buf.readFloat();

                    server.execute(() -> {
                        if (player.getServerWorld() != null) {
                            Entity target = player.getServerWorld().getEntityById(targetId);
                            if (target instanceof LivingEntity livingTarget && livingTarget.isAlive()) {
                                livingTarget.damage(player.getDamageSources().playerAttack(player), damage);
                            }
                        }
                    });
                }
        );

        LOGGER.info("[CSCraft] Finished!");
    }

    public static Identifier id(String path) {
        return new Identifier(MOD_ID, path);
    }
}