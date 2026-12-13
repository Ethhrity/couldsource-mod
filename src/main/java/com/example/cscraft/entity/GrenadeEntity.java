package com.example.cscraft.entity;

import com.example.cscraft.ModItems;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.projectile.thrown.ThrownItemEntity;
import net.minecraft.item.Item;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;

import java.util.List;

public class GrenadeEntity extends ThrownItemEntity {

    public enum GrenadeType {
        HE, FLASH, SMOKE
    }

    private static final TrackedData<Integer> GRENADE_TYPE = DataTracker.registerData(GrenadeEntity.class, TrackedDataHandlerRegistry.INTEGER);

    private int fuseTicks = 45;
    private int smokeDurationTicks = 360; // 18 секунд дыма
    private boolean isSmoking = false;

    public float roll = 0;
    public float pitchRot = 0;

    public GrenadeEntity(EntityType<? extends ThrownItemEntity> entityType, World world) {
        super(entityType, world);
    }

    public GrenadeEntity(World world, LivingEntity owner, GrenadeType type) {
        super(com.example.cscraft.entity.ModEntities.GRENADE_ENTITY_TYPE, owner, world);
        this.dataTracker.set(GRENADE_TYPE, type.ordinal());
    }

    @Override
    protected void initDataTracker() {
        super.initDataTracker();
        this.dataTracker.startTracking(GRENADE_TYPE, GrenadeType.HE.ordinal());
    }

    public GrenadeType getGrenadeType() {
        int id = this.dataTracker.get(GRENADE_TYPE);
        return GrenadeType.values()[Math.max(0, Math.min(id, GrenadeType.values().length - 1))];
    }

    @Override
    protected Item getDefaultItem() {
        GrenadeType type = getGrenadeType();
        if (type == GrenadeType.FLASH) return ModItems.CS_FLASHBANG;
        if (type == GrenadeType.SMOKE) return ModItems.CS_SMOKE;
        return ModItems.CS_GRENADE;
    }

    @Override
    public void tick() {
        if (this.getWorld().isClient) {
            handleMapBounce();
        }

        super.tick();

        Vec3d vel = this.getVelocity();
        float speed = (float) vel.length();
        if (speed > 0.04f && !isSmoking) {
            this.pitchRot += speed * 28.0f;
            this.roll += speed * 18.0f;
        }

        if (isSmoking) {
            tickSmoke();
            return;
        }

        fuseTicks--;
        if (fuseTicks <= 0) {
            explode();
        }
    }

    private void tickSmoke() {
        // Плотное облако дыма
        if (this.getWorld().isClient) {
            for (int i = 0; i < 6; i++) {
                double ox = (this.random.nextDouble() - 0.5) * 4.2;
                double oy = this.random.nextDouble() * 2.5;
                double oz = (this.random.nextDouble() - 0.5) * 4.2;
                this.getWorld().addParticle(
                        ParticleTypes.CAMPFIRE_COSY_SMOKE,
                        this.getX() + ox, this.getY() + oy, this.getZ() + oz,
                        (this.random.nextDouble() - 0.5) * 0.02, 0.015, (this.random.nextDouble() - 0.5) * 0.02
                );
            }
        }

        if (!this.getWorld().isClient) {
            // Накладываем слепоту тем, кто внутри смока
            Box smokeBox = new Box(this.getX() - 2.5, this.getY() - 1.0, this.getZ() - 2.5, this.getX() + 2.5, this.getY() + 3.0, this.getZ() + 2.5);
            List<LivingEntity> inSmoke = this.getWorld().getEntitiesByClass(LivingEntity.class, smokeBox, LivingEntity::isAlive);
            for (LivingEntity e : inSmoke) {
                e.addStatusEffect(new StatusEffectInstance(StatusEffects.BLINDNESS, 25, 0, false, false, false));
            }

            smokeDurationTicks--;
            if (smokeDurationTicks <= 0) {
                this.discard();
            }
        }
    }

    private void handleMapBounce() {
        Vec3d vel = this.getVelocity();
        if (vel.lengthSquared() < 0.0005) return;

        Vec3d start = this.getPos();
        Vec3d end = start.add(vel.multiply(1.2));

        try {
            Class<?> mapColClass = Class.forName("com.example.cscraft.client.collision.MapCollision");
            java.lang.reflect.Method rayMethod = mapColClass.getMethod("raycast", Vec3d.class, Vec3d.class);
            Object hitObj = rayMethod.invoke(null, start, end);

            if (hitObj != null) {
                java.lang.reflect.Field normField = hitObj.getClass().getField("normal");
                java.lang.reflect.Field posField = hitObj.getClass().getField("pos");

                Vec3d norm = (Vec3d) normField.get(hitObj);
                Vec3d hitPos = (Vec3d) posField.get(hitObj);

                double dot = vel.dotProduct(norm);
                if (dot < 0) {
                    Vec3d reflected = vel.subtract(norm.multiply(2.0 * dot));
                    Vec3d newVel = reflected.multiply(0.48);

                    if (newVel.length() < 0.05 && norm.y > 0.6) {
                        newVel = Vec3d.ZERO;
                    }

                    this.setVelocity(newVel);
                    this.setPosition(hitPos.add(norm.multiply(0.06)));

                    if (vel.length() > 0.12) {
                        this.getWorld().playSound(
                                this.getX(), this.getY(), this.getZ(),
                                SoundEvents.BLOCK_ANVIL_LAND, SoundCategory.PLAYERS,
                                0.25f, 1.85f, false
                        );
                    }
                }
            }
        } catch (Exception ignored) {}
    }

    @Override
    protected void onBlockHit(BlockHitResult blockHit) {
        super.onBlockHit(blockHit);
        Vec3d vel = this.getVelocity();
        Direction side = blockHit.getSide();

        double vx = vel.x;
        double vy = vel.y;
        double vz = vel.z;

        if (side.getAxis() == Direction.Axis.X) vx = -vx * 0.45;
        else if (side.getAxis() == Direction.Axis.Y) vy = -vy * 0.45;
        else if (side.getAxis() == Direction.Axis.Z) vz = -vz * 0.45;

        this.setVelocity(vx, vy, vz);
    }

    @Override
    protected void onEntityHit(EntityHitResult entityHitResult) {
        super.onEntityHit(entityHitResult);
        this.setVelocity(this.getVelocity().multiply(-0.35));
    }

    private void explode() {
        GrenadeType type = getGrenadeType();

        if (type == GrenadeType.HE) {
            explodeHE();
        } else if (type == GrenadeType.FLASH) {
            explodeFlash();
        } else if (type == GrenadeType.SMOKE) {
            explodeSmoke();
        }
    }

    private void explodeHE() {
        if (!this.getWorld().isClient) {
            Vec3d pos = this.getPos();
            DamageSource damageSource = this.getDamageSources().explosion(this, this.getOwner());

            float radius = 5.5f;
            Box damageBox = new Box(pos.x - radius, pos.y - radius, pos.z - radius, pos.x + radius, pos.y + radius, pos.z + radius);
            List<LivingEntity> targets = this.getWorld().getEntitiesByClass(LivingEntity.class, damageBox, LivingEntity::isAlive);

            for (LivingEntity target : targets) {
                double dist = target.getPos().distanceTo(pos);
                if (dist <= radius) {
                    float factor = 1.0f - (float) (dist / radius);
                    float damage = 85.0f * factor;
                    target.damage(damageSource, damage);
                }
            }

            this.getWorld().createExplosion(this, pos.x, pos.y, pos.z, 2.0f, World.ExplosionSourceType.NONE);
            this.discard();
        } else {
            for (int i = 0; i < 20; i++) {
                this.getWorld().addParticle(
                        ParticleTypes.EXPLOSION_EMITTER,
                        this.getX(), this.getY() + 0.2, this.getZ(),
                        0, 0, 0
                );
            }
        }
    }

    private void explodeFlash() {
        Vec3d flashPos = this.getEyePos();

        if (!this.getWorld().isClient) {
            this.getWorld().playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.ENTITY_GENERIC_EXPLODE, SoundCategory.PLAYERS, 2.5f, 1.8f);

            double maxDist = 28.0;
            Box box = new Box(flashPos.x - maxDist, flashPos.y - maxDist, flashPos.z - maxDist, flashPos.x + maxDist, flashPos.y + maxDist, flashPos.z + maxDist);
            List<ServerPlayerEntity> players = this.getWorld().getEntitiesByClass(ServerPlayerEntity.class, box, ServerPlayerEntity::isAlive);

            for (ServerPlayerEntity p : players) {
                Vec3d pEye = p.getEyePos();
                double dist = pEye.distanceTo(flashPos);

                // Трассировка преграды
                BlockHitResult hit = this.getWorld().raycast(new RaycastContext(
                        pEye, flashPos,
                        RaycastContext.ShapeType.VISUAL,
                        RaycastContext.FluidHandling.NONE,
                        p
                ));

                if (hit.getType() == HitResult.Type.MISS) {
                    Vec3d look = p.getRotationVec(1.0f).normalize();
                    Vec3d toFlash = flashPos.subtract(pEye).normalize();
                    double dot = look.dotProduct(toFlash);

                    float flashFactor = 0.35f;
                    if (dot > 0.4) {
                        flashFactor = (float) Math.min(1.0, (dot - 0.2) * 1.4);
                    }

                    int durationTicks = (int) ((1.0 - (dist / maxDist) * 0.4) * flashFactor * 100);
                    if (durationTicks > 10) {
                        p.addStatusEffect(new StatusEffectInstance(StatusEffects.BLINDNESS, durationTicks, 0, false, false, false));
                        p.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, durationTicks / 2, 0, false, false, false));
                    }
                }
            }

            // Отправляем статус взрыва флешки клиентам
            this.getWorld().sendEntityStatus(this, (byte) 61);
            this.discard();
        }
    }

    @Override
    public void handleStatus(byte status) {
        if (status == 61) {
            // Срабатывает только на клиенте
            this.getWorld().addParticle(ParticleTypes.FLASH, this.getX(), this.getY() + 0.3, this.getZ(), 0, 0, 0);
            try {
                Class<?> hudClass = Class.forName("com.example.cscraft.client.CSHudOverlay");
                java.lang.reflect.Method triggerMethod = hudClass.getMethod("triggerFlash");
                triggerMethod.invoke(null);
            } catch (Exception ignored) {}
        } else {
            super.handleStatus(status);
        }
    }

    private void explodeSmoke() {
        this.isSmoking = true;
        this.setVelocity(0, 0, 0);
        this.getWorld().playSound(this.getX(), this.getY(), this.getZ(), SoundEvents.BLOCK_FIRE_EXTINGUISH, SoundCategory.PLAYERS, 2.0f, 0.7f, false);
    }

    @Override
    public void writeCustomDataToNbt(NbtCompound nbt) {
        super.writeCustomDataToNbt(nbt);
        nbt.putInt("CSGrenadeType", this.dataTracker.get(GRENADE_TYPE));
        nbt.putBoolean("IsSmoking", this.isSmoking);
        nbt.putInt("SmokeDuration", this.smokeDurationTicks);
    }

    @Override
    public void readCustomDataFromNbt(NbtCompound nbt) {
        super.readCustomDataFromNbt(nbt);
        if (nbt.contains("CSGrenadeType")) {
            this.dataTracker.set(GRENADE_TYPE, nbt.getInt("CSGrenadeType"));
        }
        this.isSmoking = nbt.getBoolean("IsSmoking");
        this.smokeDurationTicks = nbt.getInt("SmokeDuration");
    }
}