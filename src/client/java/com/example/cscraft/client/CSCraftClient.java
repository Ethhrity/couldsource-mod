package com.example.cscraft.client;

import com.example.cscraft.ModItems;
import com.example.cscraft.ModSounds;
import com.example.cscraft.client.decal.BulletHoleManager;
import com.example.cscraft.client.entity.ClientGrenadePhysics;
import com.example.cscraft.client.gun.*;
import com.example.cscraft.client.horror.AmbientAudioManager;
import com.example.cscraft.client.horror.HorrorWorldManager;
import com.example.cscraft.client.horror.HorrorZombieSpawner;
import com.example.cscraft.client.horror.StarterLoadout;
import com.example.cscraft.client.knife.KnifeViewModel;
import com.example.cscraft.client.render.FastZombieRenderer;
import com.example.cscraft.client.render.GrenadeEntityRenderer;
import com.example.cscraft.entity.GrenadeEntity;
import com.example.cscraft.entity.ModEntities;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.Entity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import org.lwjgl.glfw.GLFW;

public class CSCraftClient implements ClientModInitializer {

    public static KeyBinding reloadKey;
    public static KeyBinding interactKey;
    public static KeyBinding flashlightKey;

    @Override
    public void onInitializeClient() {
        reloadKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.cscraft.reload",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_R,
                "category.cscraft"
        ));

        interactKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.cscraft.interact",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_G,
                "category.cscraft"
        ));

        flashlightKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.cscraft.flashlight",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_F,
                "category.cscraft"
        ));

        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc != null && mc.options != null) {
            mc.options.swapHandsKey.setBoundKey(InputUtil.UNKNOWN_KEY);
            KeyBinding.updateKeysByCode();
        }

        ModShaders.register();

        WorldRenderEvents.LAST.register(HorrorWorldManager::render);
        HudRenderCallback.EVENT.register(new CSHudOverlay());

        EntityRendererRegistry.register(ModEntities.GRENADE_ENTITY_TYPE, GrenadeEntityRenderer::new);
        EntityRendererRegistry.register(ModEntities.FAST_ZOMBIE, FastZombieRenderer::new);

        KnifeViewModel.loadModel();
        DeagleViewModel.loadModel();
        GrenadeViewModel.loadModel();
        AwpViewModel.loadModel();
        Ak47ViewModel.loadModel();
        M4a1ViewModel.loadModel();
        GlockViewModel.loadModel();
        UspViewModel.loadModel();
        Mp5ViewModel.loadModel();

        HorrorWorldManager.init();
        BulletHoleManager.init();

        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            client.execute(() -> {
                if (client.player != null) {
                    double sy = HorrorWorldManager.BASE_Y + HorrorWorldManager.getSnowHeight(16.0, 16.0) + 0.25;
                    client.player.setPosition(16.0, sy, 16.0);
                    client.player.setVelocity(0, 0, 0);
                }
            });
        });

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            BulletHoleManager.update();
            HorrorWorldManager.tick(client);
            AmbientAudioManager.tick(client);
            KnifeViewModel.update();
            DeagleViewModel.update();
            AwpViewModel.update();
            Ak47ViewModel.update();
            M4a1ViewModel.update();
            GlockViewModel.update();
            UspViewModel.update();
            Mp5ViewModel.update();

            if (client.world != null) {
                for (Entity entity : client.world.getEntities()) {
                    if (entity instanceof GrenadeEntity grenade) {
                        ClientGrenadePhysics.tickClientPhysics(grenade);
                    }
                }
            }

            while (reloadKey.wasPressed()) {
                if (client.player != null) {
                    if (client.player.getMainHandStack().isOf(ModItems.CS_DEAGLE)) {
                        if (!DeagleViewModel.isReloading && DeagleViewModel.ammo < 7 && DeagleViewModel.reserveAmmo > 0) {
                            DeagleViewModel.startReload();
                            client.player.playSound(ModSounds.DEAGLE_RELOAD, SoundCategory.PLAYERS, 0.6f, 1.0f);
                        }
                    } else if (client.player.getMainHandStack().isOf(ModItems.CS_AWP)) {
                        if (!AwpViewModel.isReloading && AwpViewModel.ammo < 10 && AwpViewModel.reserveAmmo > 0) {
                            AwpViewModel.startReload();
                            client.player.playSound(ModSounds.DEAGLE_RELOAD, SoundCategory.PLAYERS, 0.6f, 1.0f);
                        }
                    } else if (client.player.getMainHandStack().isOf(ModItems.CS_AK47)) {
                        if (!Ak47ViewModel.isReloading && Ak47ViewModel.ammo < 30 && Ak47ViewModel.reserveAmmo > 0) {
                            Ak47ViewModel.startReload();
                            client.player.playSound(ModSounds.DEAGLE_RELOAD, SoundCategory.PLAYERS, 0.6f, 1.0f);
                        }
                    } else if (client.player.getMainHandStack().isOf(ModItems.CS_M4A1)) {
                        if (!M4a1ViewModel.isReloading && M4a1ViewModel.ammo < 30 && M4a1ViewModel.reserveAmmo > 0) {
                            M4a1ViewModel.startReload();
                            client.player.playSound(ModSounds.DEAGLE_RELOAD, SoundCategory.PLAYERS, 0.6f, 1.0f);
                        }
                    } else if (client.player.getMainHandStack().isOf(ModItems.CS_GLOCK)) {
                        if (!GlockViewModel.isReloading && GlockViewModel.ammo < 20 && GlockViewModel.reserveAmmo > 0) {
                            GlockViewModel.startReload();
                            client.player.playSound(ModSounds.DEAGLE_RELOAD, SoundCategory.PLAYERS, 0.6f, 1.0f);
                        }
                    } else if (client.player.getMainHandStack().isOf(ModItems.CS_USP)) {
                        if (!UspViewModel.isReloading && UspViewModel.ammo < 12 && UspViewModel.reserveAmmo > 0) {
                            UspViewModel.startReload();
                            client.player.playSound(ModSounds.DEAGLE_RELOAD, SoundCategory.PLAYERS, 0.6f, 1.0f);
                        }
                    } else if (client.player.getMainHandStack().isOf(ModItems.CS_MP5)) {
                        if (!Mp5ViewModel.isReloading && Mp5ViewModel.ammo < 30 && Mp5ViewModel.reserveAmmo > 0) {
                            Mp5ViewModel.startReload();
                            client.player.playSound(ModSounds.DEAGLE_RELOAD, SoundCategory.PLAYERS, 0.6f, 1.0f);
                        }
                    }
                }
            }
        });

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
                if (player.age % 20 == 0) {
                    StarterLoadout.ensureLoadout(player);
                }
            }
        });

        ClientLifecycleEvents.CLIENT_STARTED.register(client -> {
            if (client.options != null) {
                client.options.swapHandsKey.setBoundKey(InputUtil.UNKNOWN_KEY);
                KeyBinding.updateKeysByCode();
                client.options.write();
            }
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.getServer() == null) return;
            for (ServerPlayerEntity player : client.getServer().getPlayerManager().getPlayerList()) {
                HorrorZombieSpawner.tickPlayer(player);
            }
        });
    }
}