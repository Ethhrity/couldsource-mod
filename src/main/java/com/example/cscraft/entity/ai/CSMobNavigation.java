package com.example.cscraft.entity.ai;

import net.minecraft.entity.ai.pathing.MobNavigation;
import net.minecraft.entity.ai.pathing.PathNodeNavigator;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.world.World;

public class CSMobNavigation extends MobNavigation {

    public CSMobNavigation(MobEntity mob, World world) {
        super(mob, world);
    }

    @Override
    protected PathNodeNavigator createPathNodeNavigator(int range) {
        this.nodeMaker = new CSPathNodeMaker();
        // Разрешаем входить в "открытые" пространства
        this.nodeMaker.setCanEnterOpenDoors(true);
        this.nodeMaker.setCanOpenDoors(false);
        this.nodeMaker.setCanSwim(true);
        return new PathNodeNavigator(this.nodeMaker, range);
    }
}