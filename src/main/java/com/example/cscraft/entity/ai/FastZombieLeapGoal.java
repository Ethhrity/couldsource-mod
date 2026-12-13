package com.example.cscraft.entity.ai;

import com.example.cscraft.ModSounds;
import com.example.cscraft.entity.FastZombieEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.math.Vec3d;

import java.util.EnumSet;

public class FastZombieLeapGoal extends Goal {
    private final FastZombieEntity zombie;
    private LivingEntity target;
    private int cooldown = 0;
    private int leapTicks = 0;

    public FastZombieLeapGoal(FastZombieEntity zombie) {
        this.zombie = zombie;
        this.setControls(EnumSet.of(Control.JUMP, Control.MOVE));
    }

    @Override
    public boolean canStart() {
        if (this.cooldown > 0) {
            this.cooldown--;
            return false;
        }

        this.target = this.zombie.getTarget();
        if (this.target == null || !this.target.isAlive()) {
            return false;
        }

        double distSq = this.zombie.squaredDistanceTo(this.target);
        // Дистанция для прыжка: от 3 до 14 блоков
        if (distSq < 9.0 || distSq > 196.0) {
            return false;
        }

        // Шанс срабатывания, когда цель в радиусе действия
        return this.zombie.getRandom().nextInt(3) == 0;
    }

    @Override
    public boolean shouldContinue() {
        return this.leapTicks > 0;
    }

    @Override
    public void start() {
        this.leapTicks = 20; // 1 секунда активной фазы прыжка
        this.cooldown = 70;  // 3.5 секунды кулдаун до следующего прыжка

        // ВОТ ЗДЕСЬ МЕНЯЕМ ВЫЗОВ ЗВУКА:
        this.zombie.playSound(ModSounds.FAST_ZOMBIE_SCREAM, 3.0f, 1.0f);

        System.out.println("[CSCraft] Fast Zombie прыгает с криком!");

        // Останавливаем обычный поиск пути, чтобы навигация не глушила импульс
        this.zombie.getNavigation().stop();

        // Вектор броска в сторону игрока
        Vec3d diff = this.target.getPos().subtract(this.zombie.getPos());
        Vec3d horizontal = new Vec3d(diff.x, 0.0, diff.z).normalize();

        // Мощный горизонтальный рывок вперед и подброс вверх
        this.zombie.setVelocity(
                horizontal.x * 1.25,
                0.45,
                horizontal.z * 1.25
        );
        this.zombie.velocityDirty = true;
    }

    @Override
    public void tick() {
        if (this.leapTicks > 0) {
            this.leapTicks--;
        }
    }

    @Override
    public void stop() {
        this.leapTicks = 0;
    }
}