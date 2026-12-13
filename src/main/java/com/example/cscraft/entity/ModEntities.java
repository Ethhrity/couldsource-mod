package com.example.cscraft.entity;

import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityTypeBuilder;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;

public class ModEntities {

    public static final EntityType<GrenadeEntity> GRENADE_ENTITY_TYPE = Registry.register(
            Registries.ENTITY_TYPE,
            new Identifier("cscraft", "he_grenade"),
            FabricEntityTypeBuilder.<GrenadeEntity>create(SpawnGroup.MISC, GrenadeEntity::new)
                    .dimensions(EntityDimensions.fixed(0.25f, 0.25f))
                    .trackRangeBlocks(64)
                    .trackedUpdateRate(10)
                    .build()
    );

    public static final EntityType<FastZombieEntity> FAST_ZOMBIE = Registry.register(
            Registries.ENTITY_TYPE,
            new Identifier("cscraft", "fast_zombie"),
            FabricEntityTypeBuilder.create(SpawnGroup.MONSTER, FastZombieEntity::new)
                    .dimensions(EntityDimensions.fixed(0.6f, 1.95f))
                    .trackRangeBlocks(64)
                    .trackedUpdateRate(3)
                    .build()
    );

    public static void init() {
        FabricDefaultAttributeRegistry.register(FAST_ZOMBIE, FastZombieEntity.createFastZombieAttributes());
    }
}