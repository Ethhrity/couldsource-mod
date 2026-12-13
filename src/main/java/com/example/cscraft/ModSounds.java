package com.example.cscraft;

import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;

public class ModSounds {


    public static final SoundEvent DEAGLE_FIRE = registerSound("deagle_fire");
    public static final SoundEvent DEAGLE_RELOAD = registerSound("deagle_reload");
    public static final SoundEvent KNIFE_SLASH = registerSound("knife_slash");
    public static final SoundEvent KNIFE_STAB = registerSound("knife_stab");


    public static final SoundEvent FAST_ZOMBIE_AMBIENT = registerSound("entity.fast_zombie.ambient");
    public static final SoundEvent FAST_ZOMBIE_ALERT = registerSound("entity.fast_zombie.alert");
    public static final SoundEvent FAST_ZOMBIE_ATTACK = registerSound("entity.fast_zombie.attack");
    public static final SoundEvent FAST_ZOMBIE_HURT = registerSound("entity.fast_zombie.hurt");
    public static final SoundEvent FAST_ZOMBIE_DEATH = registerSound("entity.fast_zombie.death");
    public static final SoundEvent FAST_ZOMBIE_SCREAM = registerSound("entity.fast_zombie.scream");
    public static final SoundEvent AMBIENT_WIND = registerSound("ambient.wind");
    public static final SoundEvent AMBIENT_LAMPS = registerSound("ambient.lamps");
    public static final SoundEvent AMBIENT_VOID = registerSound("ambient.void");
    public static final SoundEvent MUSIC_MENU = registerSound("music.menu");
    private static SoundEvent registerSound(String name) {
        Identifier id = new Identifier("cscraft", name);
        return Registry.register(Registries.SOUND_EVENT, id, SoundEvent.of(id));
    }

    public static void register() {
        // onInitialize()

    }
}