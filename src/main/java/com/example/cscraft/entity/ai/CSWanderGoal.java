package com.example.cscraft.entity.ai;

import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.entity.mob.PathAwareEntity;

import java.util.EnumSet;

public class CSWanderGoal extends Goal {
    private final PathAwareEntity mob;
    private double targetX, targetY, targetZ;
    private final double speed;
    private int executionTimeout;

    public CSWanderGoal(PathAwareEntity mob, double speed) {
        this.mob = mob;
        this.speed = speed;
        this.setControls(EnumSet.of(Control.MOVE));
    }

    @Override
    public boolean canStart() {
        if (this.mob.getTarget() != null || this.mob.getNavigation().isFollowingPath()) {
            return false;
        }
        if (this.mob.getRandom().nextInt(30) != 0) {
            return false;
        }

        // Выбираем случайную точку вокруг моба без проверки твёрдых блоков под картой
        double angle = this.mob.getRandom().nextDouble() * Math.PI * 2.0;
        double dist = 6.0 + this.mob.getRandom().nextDouble() * 7.0;

        this.targetX = this.mob.getX() + Math.cos(angle) * dist;
        this.targetY = this.mob.getY();
        this.targetZ = this.mob.getZ() + Math.sin(angle) * dist;

        return true;
    }

    @Override
    public boolean shouldContinue() {
        return !this.mob.getNavigation().isIdle() && this.executionTimeout > 0;
    }

    @Override
    public void start() {
        this.mob.getNavigation().startMovingTo(this.targetX, this.targetY, this.targetZ, this.speed);
        this.executionTimeout = 120; // 6 секунд на перемещение
    }

    @Override
    public void tick() {
        this.executionTimeout--;
    }

    @Override
    public void stop() {
        this.mob.getNavigation().stop();
    }
}