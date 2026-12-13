package com.example.cscraft.entity.ai;

import net.minecraft.entity.ai.pathing.LandPathNodeMaker;
import net.minecraft.entity.ai.pathing.PathNodeType;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.BlockView;

public class CSPathNodeMaker extends LandPathNodeMaker {

    @Override
    public PathNodeType getDefaultNodeType(BlockView world, int x, int y, int z) {
        PathNodeType type = super.getDefaultNodeType(world, x, y, z);

        // Если ванильный генератор видит воздух/пустоту или считает блок опасным для падения,
        // принудительно делаем его проходимым (WALKABLE), так как под сущностью есть полигон карты
        if (type == PathNodeType.OPEN || type == PathNodeType.DANGER_OTHER) {
            return PathNodeType.WALKABLE;
        }

        return type;
    }

    @Override
    public PathNodeType getNodeType(BlockView world, int x, int y, int z, MobEntity mob) {
        PathNodeType type = super.getNodeType(world, x, y, z, mob);

        if (type == PathNodeType.OPEN || type == PathNodeType.DANGER_OTHER) {
            return PathNodeType.WALKABLE;
        }

        return type;
    }
}