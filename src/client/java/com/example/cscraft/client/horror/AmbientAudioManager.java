package com.example.cscraft.client.horror;

import com.example.cscraft.ModSounds;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.client.sound.SoundManager;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.math.random.Random;

public class AmbientAudioManager {

    private static SoundInstance curInst;
    private static SoundEvent curEvent;

    public static void tick(MinecraftClient client) {
        if (client == null) return;
        SoundManager sm = client.getSoundManager();
        if (sm == null) return;

        SoundEvent target = resolveTarget(client);
        if (target == null) {
            stopCurrent(sm);
            return;
        }

        if (target != curEvent || curInst == null || !sm.isPlaying(curInst)) {
            stopCurrent(sm);
            float vol = (target == ModSounds.MUSIC_MENU) ? 0.55f : 0.45f;
            SoundCategory cat = (target == ModSounds.MUSIC_MENU) ? SoundCategory.AMBIENT : SoundCategory.AMBIENT;
            PositionedSoundInstance inst = new PositionedSoundInstance(
                    target.getId(),
                    cat,
                    vol,
                    1.0f,
                    Random.create(),
                    true,
                    0,
                    SoundInstance.AttenuationType.NONE,
                    0.0,
                    0.0,
                    0.0,
                    true
            );
            curEvent = target;
            curInst = inst;
            sm.play(inst);
        }
    }

    private static SoundEvent resolveTarget(MinecraftClient client) {
        if (client.world == null || client.player == null) {
            if (client.currentScreen != null) {
                return ModSounds.MUSIC_MENU;
            }
            return null;
        }

        if (HorrorWorldManager.isInsideBuilding) {
            return null;
        }

        if (HorrorWorldManager.isInXenLevel) {
            return ModSounds.AMBIENT_VOID;
        }

        if (HorrorWorldManager.isInForestLevel) {
            return ModSounds.AMBIENT_WIND;
        }

        if (HorrorWorldManager.isInDepthLevel) {
            return ModSounds.AMBIENT_LAMPS;
        }

        double y = client.player.getY();
        if (y >= HorrorWorldManager.XEN_Y - 30.0) {
            return ModSounds.AMBIENT_VOID;
        }
        if (y >= SnowForestManager.FOREST_Y - 45.0) {
            return ModSounds.AMBIENT_WIND;
        }
        if (y >= DepthLevelManager.DEPTH_Y - 20.0) {
            return ModSounds.AMBIENT_LAMPS;
        }
        return ModSounds.AMBIENT_WIND;
    }

    private static void stopCurrent(SoundManager sm) {
        if (curInst != null && sm != null) {
            sm.stop(curInst);
        }
        curInst = null;
        curEvent = null;
    }
}