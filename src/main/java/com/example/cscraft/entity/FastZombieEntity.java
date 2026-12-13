package com.example.cscraft.entity;

import com.example.cscraft.ModSounds;
import com.example.cscraft.entity.ai.CSMobNavigation;
import com.example.cscraft.entity.ai.CSWanderGoal;
import com.example.cscraft.entity.ai.FastZombieLeapGoal;
import net.minecraft.block.BlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.*;
import net.minecraft.entity.ai.pathing.EntityNavigation;
import net.minecraft.entity.ai.pathing.PathNodeType;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

public class FastZombieEntity extends HostileEntity {

    public FastZombieEntity(EntityType<? extends HostileEntity> entityType, World world) {
        super(entityType, world);
        this.setPathfindingPenalty(PathNodeType.OPEN, 0.0f);
        this.setPathfindingPenalty(PathNodeType.DANGER_OTHER, 0.0f);
    }

    @Override
    public void tickMovement() {
        super.tickMovement();
        if (this.getTarget() != null) {
            this.bodyYaw = this.headYaw;
        }
    }

    @Override
    public void setTarget(LivingEntity target) {
        if (this.getTarget() == null && target != null && !this.getWorld().isClient) {
            this.playSound(ModSounds.FAST_ZOMBIE_ALERT, 1.4f, 1.0f);
        }
        super.setTarget(target);
    }

    @Override
    protected EntityNavigation createNavigation(World world) {
        return new CSMobNavigation(this, world);
    }

    public static DefaultAttributeContainer.Builder createFastZombieAttributes() {
        return HostileEntity.createHostileAttributes()
                .add(EntityAttributes.GENERIC_MAX_HEALTH, 45.0)
                .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.38)
                .add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 7.0)
                .add(EntityAttributes.GENERIC_FOLLOW_RANGE, 35.0);
    }

    @Override
    protected void initGoals() {
        this.goalSelector.add(1, new SwimGoal(this));
        this.goalSelector.add(2, new FastZombieLeapGoal(this));
        this.goalSelector.add(3, new MeleeAttackGoal(this, 1.2, false));
        this.goalSelector.add(7, new CSWanderGoal(this, 0.8));
        this.goalSelector.add(8, new LookAtEntityGoal(this, PlayerEntity.class, 12.0f));
        this.goalSelector.add(8, new LookAroundGoal(this));

        this.targetSelector.add(1, new RevengeGoal(this));
        this.targetSelector.add(2, new ActiveTargetGoal<>(this, PlayerEntity.class, true));
    }

    @Override
    public boolean tryAttack(Entity target) {
        boolean success = super.tryAttack(target);
        if (success) {
            this.swingHand(Hand.MAIN_HAND);
            this.playSound(ModSounds.FAST_ZOMBIE_ATTACK, 1.3f, 1.0f);
        }
        return success;
    }

    @Override
    public int getMinAmbientSoundDelay() {
        return 70; // Рычит каждые ~3.5 секунды, а не раз в 5 минут
    }

    @Override
    protected float getSoundVolume() {
        return 1.2f; // Повышенная громкость стонов, криков и смерти
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        this.playSound(SoundEvents.BLOCK_STONE_STEP, 0.35f, 1.2f);
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return ModSounds.FAST_ZOMBIE_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return ModSounds.FAST_ZOMBIE_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return ModSounds.FAST_ZOMBIE_DEATH;
    }
}