package com.example.cscraft.client.gun;

import com.example.cscraft.CSCraft;
import io.netty.buffer.Unpooled;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.LivingEntity;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.util.Hand;

public class GunHelper {

    public static void dealDamage(LivingEntity target, float damage) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || target == null) return;

        client.player.swingHand(Hand.MAIN_HAND);

        // Всегда отправляем пакет на сервер (сервер авторитетно списывает HP)
        PacketByteBuf buf = new PacketByteBuf(Unpooled.buffer());
        buf.writeInt(target.getId());
        buf.writeFloat(damage);
        ClientPlayNetworking.send(CSCraft.WEAPON_DAMAGE_PACKET, buf);
    }
}