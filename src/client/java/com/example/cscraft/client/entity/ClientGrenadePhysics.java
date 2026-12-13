package com.example.cscraft.client.entity;

import com.example.cscraft.CSCraft;
import com.example.cscraft.client.collision.MapCollision;
import com.example.cscraft.entity.GrenadeEntity;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.Vec3d;

public class ClientGrenadePhysics {

    public static void tickClientPhysics(GrenadeEntity grenade) {
        if (grenade.getWorld() == null || !grenade.getWorld().isClient()) return;

        Vec3d vel = grenade.getVelocity();
        if (vel.lengthSquared() < 0.0001) return;

        Vec3d start = grenade.getPos();
        Vec3d end = start.add(vel);

        MapCollision.Hit hit = MapCollision.raycast(start, end);
        if (hit != null && hit.distance <= vel.length() + 0.08) {
            Vec3d norm = hit.normal;
            double dot = vel.dotProduct(norm);

            if (dot < 0) {
                Vec3d reflected = vel.subtract(norm.multiply(2.0 * dot));
                Vec3d newVel = reflected.multiply(0.46);

                if (newVel.length() < 0.06 && norm.y > 0.55) {
                    newVel = Vec3d.ZERO;
                }

                Vec3d newPos = hit.pos.add(norm.multiply(0.06));

                grenade.setPos(newPos.x, newPos.y, newPos.z);
                grenade.setVelocity(newVel);

                // Отправляем новые координаты серверу
                PacketByteBuf buf = PacketByteBufs.create();
                buf.writeInt(grenade.getId());
                buf.writeDouble(newPos.x);
                buf.writeDouble(newPos.y);
                buf.writeDouble(newPos.z);
                buf.writeDouble(newVel.x);
                buf.writeDouble(newVel.y);
                buf.writeDouble(newVel.z);
                ClientPlayNetworking.send(CSCraft.GRENADE_BOUNCE_PACKET, buf);

                if (vel.length() > 0.12) {
                    grenade.getWorld().playSound(
                            newPos.x, newPos.y, newPos.z,
                            SoundEvents.BLOCK_ANVIL_LAND, SoundCategory.PLAYERS,
                            0.3f, 1.85f, false
                    );
                }
            }
        }
    }
}