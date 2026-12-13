package com.example.cscraft.client.gun;

import com.example.cscraft.ModItems;
import com.example.cscraft.client.ModShaders;
import com.example.cscraft.client.collision.MapCollision;
import com.example.cscraft.client.decal.BulletHoleManager;
import com.example.cscraft.client.team.TeamManager;
import com.mojang.blaze3d.systems.RenderSystem;
import de.javagl.jgltf.model.*;
import de.javagl.jgltf.model.io.GltfModelReader;
import de.javagl.jgltf.model.v2.MaterialModelV2;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.VertexBuffer;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.*;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import org.joml.Matrix4f;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.List;

public class GlockViewModel {

    public static int ammo = 20;
    public static int reserveAmmo = 120;
    public static final int maxClip = 20;

    public static boolean isReloading = false;
    public static int reloadTimer = 0;
    public static final int reloadDuration = 44; // ~2.2 сек

    public static int fireCooldown = 0;
    public static float recoilKick = 0.0f;
    public static float inaccuracy = 0.0f;

    public static boolean isBurstMode = false;
    public static int burstShotsRemaining = 0;
    public static int burstDelay = 0;
    public static int switchCooldown = 0;

    public static float MODEL_SCALE = 0.14f;
    public static float OFFSET_X = 1.120f;
    public static float OFFSET_Y = -1.050f;
    public static float OFFSET_Z = -0.350f;

    public static float PITCH_UP_DOWN   = 0.0f;
    public static float YAW_LEFT_RIGHT  = 0.0f;
    public static float ROLL_TILT       = -15.0f;

    private static final List<GPUMesh> gpuMeshes = new ArrayList<>();
    private static boolean isLoaded = false;
    private static boolean isLoading = false;

    public static boolean canShoot() {
        return fireCooldown <= 0 && ammo > 0 && !isReloading && burstShotsRemaining == 0;
    }

    public static void shoot(ClientPlayerEntity player) {
        if (!canShoot()) return;

        if (isBurstMode) {
            burstShotsRemaining = Math.min(3, ammo);
            burstDelay = 0;
            fireCooldown = 12;
        } else {
            fireSingleShot(player);
            fireCooldown = 3;
        }
    }

    private static void fireSingleShot(ClientPlayerEntity player) {
        if (ammo <= 0) return;

        ammo--;
        recoilKick = 0.055f;
        inaccuracy = Math.min(0.7f, inaccuracy + 0.09f);

        player.setPitch(player.getPitch() - 0.75f);
        performBulletRaycast(player);
    }

    public static boolean toggleFireMode() {
        if (switchCooldown > 0 || isReloading) return false;
        isBurstMode = !isBurstMode;
        switchCooldown = 8;
        return true;
    }

    private static void performBulletRaycast(ClientPlayerEntity player) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world == null) return;

        double maxDistance = 90.0;
        Vec3d eyePos = player.getCameraPosVec(1.0f);
        Vec3d lookVec = player.getRotationVec(1.0f);

        double vel = player.getVelocity().horizontalLength();
        float movePenalty = (float) Math.min(0.35, vel * 1.3);
        if (!player.isOnGround()) {
            movePenalty += 0.45f;
        }

        float burstPenalty = isBurstMode ? 0.035f : 0.0f;
        float totalSpread = (inaccuracy * 0.038f) + (movePenalty * 0.045f) + burstPenalty;

        if (totalSpread > 0.001f) {
            Vec3d up = new Vec3d(0, 1, 0);
            Vec3d right = lookVec.crossProduct(up);
            if (right.lengthSquared() < 1.0E-5) {
                right = new Vec3d(1, 0, 0);
            } else {
                right = right.normalize();
            }
            Vec3d trueUp = right.crossProduct(lookVec).normalize();

            double spreadAngle = Math.random() * Math.PI * 2.0;
            double spreadRadius = Math.random() * totalSpread;

            double offsetX = Math.cos(spreadAngle) * spreadRadius;
            double offsetY = Math.sin(spreadAngle) * spreadRadius;

            lookVec = lookVec.add(right.multiply(offsetX)).add(trueUp.multiply(offsetY)).normalize();
        }

        Vec3d endPos = eyePos.add(lookVec.multiply(maxDistance));

        BlockHitResult blockHit = client.world.raycast(new RaycastContext(
                eyePos, endPos, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, player
        ));
        double blockDist = (blockHit.getType() != HitResult.Type.MISS) ? blockHit.getPos().distanceTo(eyePos) : maxDistance;

        MapCollision.Hit mapHit = MapCollision.raycast(eyePos, endPos);
        double mapDist = (mapHit != null) ? mapHit.distance : maxDistance;

        Vec3d actualHitPos = null;
        Vec3d actualNormal = null;
        double finalHitDist = maxDistance;

        if (mapHit != null && mapDist <= blockDist) {
            actualHitPos = mapHit.pos;
            actualNormal = mapHit.normal;
            finalHitDist = mapDist;
        } else if (blockHit.getType() != HitResult.Type.MISS) {
            actualHitPos = blockHit.getPos();
            actualNormal = Vec3d.of(blockHit.getSide().getVector());
            finalHitDist = blockDist;
        }

        if (actualHitPos != null) {
            BulletHoleManager.addHole(actualHitPos, actualNormal);

            for (int i = 0; i < 4; i++) {
                double speedX = actualNormal.x * 0.12 + (Math.random() - 0.5) * 0.06;
                double speedY = actualNormal.y * 0.12 + (Math.random() - 0.5) * 0.06;
                double speedZ = actualNormal.z * 0.12 + (Math.random() - 0.5) * 0.06;

                client.world.addParticle(
                        ParticleTypes.SMOKE,
                        actualHitPos.x, actualHitPos.y, actualHitPos.z,
                        speedX, speedY, speedZ
                );
            }
        }

        Box scanBox = player.getBoundingBox().stretch(lookVec.multiply(finalHitDist)).expand(1.0, 1.0, 1.0);
        EntityHitResult entityHit = ProjectileUtil.raycast(
                player, eyePos, endPos, scanBox,
                entity -> !entity.isSpectator() && entity.isAlive() && entity.canHit() && !TeamManager.isTeammate(entity),
                finalHitDist * finalHitDist
        );

        if (entityHit != null && entityHit.getEntity() instanceof LivingEntity target) {
            GunHelper.dealDamage(target, 22.0f);

            Vec3d hitPos = entityHit.getPos();
            for (int i = 0; i < 4; i++) {
                client.world.addParticle(
                        ParticleTypes.CRIT,
                        hitPos.x, hitPos.y, hitPos.z,
                        (Math.random() - 0.5) * 0.2, 0.1, (Math.random() - 0.5) * 0.2
                );
            }
        }
    }

    public static void startReload() {
        if (isReloading || ammo == maxClip || reserveAmmo <= 0 || burstShotsRemaining > 0) return;
        isReloading = true;
        reloadTimer = reloadDuration;
    }

    public static void update() {
        if (fireCooldown > 0) fireCooldown--;
        if (switchCooldown > 0) switchCooldown--;

        if (recoilKick > 0) recoilKick = Math.max(0, recoilKick - 0.015f);
        if (inaccuracy > 0) inaccuracy = Math.max(0, inaccuracy - 0.045f);

        if (burstShotsRemaining > 0) {
            burstDelay++;
            if (burstDelay >= 2) {
                burstDelay = 0;
                burstShotsRemaining--;
                MinecraftClient client = MinecraftClient.getInstance();
                if (client.player != null) {
                    fireSingleShot(client.player);
                    if (client.world != null) {
                        client.world.playSound(client.player, client.player.getX(), client.player.getY(), client.player.getZ(),
                                com.example.cscraft.ModSounds.DEAGLE_FIRE, net.minecraft.sound.SoundCategory.PLAYERS, 0.45f, 1.55f);
                    }
                }
            }
        }

        if (isReloading) {
            reloadTimer--;
            if (reloadTimer <= 0) {
                int needed = maxClip - ammo;
                int toTake = Math.min(needed, reserveAmmo);
                ammo += toTake;
                reserveAmmo -= toTake;
                isReloading = false;
            }
        }
    }

    public static void loadModel() {
        if (isLoaded || isLoading) return;
        isLoading = true;

        new Thread(() -> {
            try {
                InputStream is = GlockViewModel.class.getResourceAsStream("/assets/cscraft/models/v_glock.glb");
                if (is == null) {
                    System.err.println("[CSCraft] Ошибка: /assets/cscraft/models/v_glock.glb не найден!");
                    isLoading = false;
                    return;
                }

                GltfModelReader reader = new GltfModelReader();
                GltfModel gltfModel = reader.readWithoutReferences(is);
                List<RawMesh> rawMeshes = new ArrayList<>();

                for (MeshModel meshModel : gltfModel.getMeshModels()) {
                    for (MeshPrimitiveModel primitive : meshModel.getMeshPrimitiveModels()) {
                        RawMesh raw = parsePrimitive(primitive);
                        if (raw != null) rawMeshes.add(raw);
                    }
                }

                MinecraftClient.getInstance().execute(() -> {
                    try {
                        List<GPUMesh> finalMeshes = new ArrayList<>();
                        MinecraftClient client = MinecraftClient.getInstance();

                        for (RawMesh raw : rawMeshes) {
                            Identifier texId = (raw.imageData != null) ? uploadTexture(client, raw.imageData) : null;

                            VertexBuffer vertexBuffer = new VertexBuffer(VertexBuffer.Usage.STATIC);
                            Tessellator tessellator = Tessellator.getInstance();
                            BufferBuilder buffer = tessellator.getBuffer();
                            buffer.begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_TEXTURE_COLOR_NORMAL);

                            for (VertexData v : raw.vertices) {
                                buffer.vertex(v.x, v.y, v.z)
                                        .texture(v.u, v.v)
                                        .color(255, 255, 255, 255)
                                        .normal(v.nx, v.ny, v.nz)
                                        .next();
                            }

                            BufferBuilder.BuiltBuffer builtBuffer = buffer.end();
                            vertexBuffer.bind();
                            vertexBuffer.upload(builtBuffer);
                            VertexBuffer.unbind();

                            finalMeshes.add(new GPUMesh(vertexBuffer, texId));
                        }

                        synchronized (gpuMeshes) {
                            gpuMeshes.clear();
                            gpuMeshes.addAll(finalMeshes);
                            isLoaded = true;
                        }
                    } catch (Exception e) {
                        e.printStackTrace();
                    }
                });
            } catch (Exception e) {
                e.printStackTrace();
                isLoading = false;
            }
        }, "Glock-GLB-Loader").start();
    }

    public static void renderGlockView(MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light, float tickDelta) {
        if (!isLoaded) {
            loadModel();
            return;
        }

        MinecraftClient client = MinecraftClient.getInstance();
        AbstractClientPlayerEntity player = client.player;
        if (player == null || !player.getMainHandStack().isOf(ModItems.CS_GLOCK)) return;

        matrices.push();

        double velX = player.getX() - player.prevX;
        double velZ = player.getZ() - player.prevZ;
        float moving = (float) Math.sqrt(velX * velX + velZ * velZ);

        float bobTime = (player.age + tickDelta) * 0.25f;
        float bobX = (float) Math.sin(bobTime) * (moving > 0.01f ? 0.012f : 0.002f);
        float bobY = (float) Math.abs(Math.cos(bobTime)) * (moving > 0.01f ? 0.016f : 0.003f);

        float kickZ = recoilKick * 0.40f;
        float kickY = recoilKick * 0.10f;

        float reloadDropY = 0.0f;
        float reloadPitch = 0.0f;
        float reloadRoll  = 0.0f;

        if (isReloading && reloadDuration > 0) {
            float progress = 1.0f - ((float) reloadTimer / (float) reloadDuration);
            float animCurve = (float) Math.sin(progress * Math.PI);

            reloadDropY = -animCurve * 0.38f;
            reloadPitch = animCurve * 10.0f;
            reloadRoll  = animCurve * -26.0f;
        }

        matrices.translate(OFFSET_X + bobX, OFFSET_Y + bobY + kickY + reloadDropY, OFFSET_Z + kickZ);

        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(PITCH_UP_DOWN - (recoilKick * 20.0f) + reloadPitch));
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(YAW_LEFT_RIGHT));
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(ROLL_TILT + reloadRoll));
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180.0f));

        matrices.scale(MODEL_SCALE, MODEL_SCALE, MODEL_SCALE);

        Matrix4f modelViewMatrix = matrices.peek().getPositionMatrix();
        Matrix4f projectionMatrix = RenderSystem.getProjectionMatrix();

        RenderSystem.enableDepthTest();
        RenderSystem.disableCull();

        if (ModShaders.csModelShader != null) {
            RenderSystem.setShader(ModShaders::getActiveModelShader);
        } else {
            RenderSystem.setShader(GameRenderer::getPositionTexProgram);
        }

        synchronized (gpuMeshes) {
            for (GPUMesh mesh : gpuMeshes) {
                if (mesh.textureId != null) {
                    RenderSystem.setShaderTexture(0, mesh.textureId);
                }
                mesh.buffer.bind();
                mesh.buffer.draw(modelViewMatrix, projectionMatrix, RenderSystem.getShader());
                VertexBuffer.unbind();
            }
        }

        RenderSystem.enableCull();
        matrices.pop();
    }

    private static RawMesh parsePrimitive(MeshPrimitiveModel primitive) {
        AccessorModel posAccessor = primitive.getAttributes().get("POSITION");
        if (posAccessor == null) return null;

        AccessorModel texAccessor = primitive.getAttributes().get("TEXCOORD_0");
        AccessorModel normAccessor = primitive.getAttributes().get("NORMAL");
        AccessorModel indicesAccessor = primitive.getIndices();

        FloatBuffer posBuf = getFloatBuffer(posAccessor);
        FloatBuffer texBuf = texAccessor != null ? getFloatBuffer(texAccessor) : null;
        FloatBuffer normBuf = normAccessor != null ? getFloatBuffer(normAccessor) : null;

        int vertexCount = posAccessor.getCount();
        List<VertexData> vertices = new ArrayList<>();

        if (indicesAccessor != null) {
            ByteBuffer indexBytes = indicesAccessor.getBufferViewModel().getBufferViewData();
            indexBytes.order(ByteOrder.LITTLE_ENDIAN);
            int byteOffset = indicesAccessor.getByteOffset();
            int compType = indicesAccessor.getComponentType();
            int count = indicesAccessor.getCount();

            for (int i = 0; i < count; i++) {
                int index = (compType == 5123) ? Short.toUnsignedInt(indexBytes.getShort(byteOffset + i * 2)) :
                        (compType == 5125) ? indexBytes.getInt(byteOffset + i * 4) : Byte.toUnsignedInt(indexBytes.get(byteOffset + i));
                vertices.add(extractVertex(index, posBuf, texBuf, normBuf));
            }
        } else {
            for (int i = 0; i < vertexCount; i++) {
                vertices.add(extractVertex(i, posBuf, texBuf, normBuf));
            }
        }

        ByteBuffer rawImageData = null;
        MaterialModel material = primitive.getMaterialModel();
        if (material instanceof MaterialModelV2 matV2) {
            TextureModel textureModel = matV2.getBaseColorTexture();
            if (textureModel != null && textureModel.getImageModel() != null) {
                rawImageData = textureModel.getImageModel().getImageData();
            }
        }

        return new RawMesh(vertices, rawImageData);
    }

    private static VertexData extractVertex(int index, FloatBuffer pos, FloatBuffer tex, FloatBuffer norm) {
        float x = pos.get(index * 3);
        float y = pos.get(index * 3 + 1);
        float z = pos.get(index * 3 + 2);

        float u = (tex != null) ? tex.get(index * 2) : 0;
        float v = (tex != null) ? tex.get(index * 2 + 1) : 0;

        float nx = (norm != null) ? norm.get(index * 3) : 0;
        float ny = (norm != null) ? norm.get(index * 3 + 1) : 1.0f;
        float nz = (norm != null) ? norm.get(index * 3 + 2) : 0;

        return new VertexData(x, y, z, u, v, nx, ny, nz);
    }

    private static FloatBuffer getFloatBuffer(AccessorModel accessor) {
        ByteBuffer buf = accessor.getBufferViewModel().getBufferViewData().duplicate();
        buf.order(ByteOrder.LITTLE_ENDIAN);
        buf.position(accessor.getByteOffset());
        return buf.asFloatBuffer();
    }

    private static Identifier uploadTexture(MinecraftClient client, ByteBuffer buffer) {
        try {
            byte[] bytes = new byte[buffer.remaining()];
            buffer.duplicate().get(bytes);
            NativeImage image = NativeImage.read(new ByteArrayInputStream(bytes));
            NativeImageBackedTexture dynamicTexture = new NativeImageBackedTexture(image);
            return client.getTextureManager().registerDynamicTexture("cscraft_v_glock_tex_" + System.nanoTime(), dynamicTexture);
        } catch (Exception e) {
            return null;
        }
    }

    private static class RawMesh {
        final List<VertexData> vertices;
        final ByteBuffer imageData;
        RawMesh(List<VertexData> vertices, ByteBuffer imageData) {
            this.vertices = vertices; this.imageData = imageData;
        }
    }

    private static class GPUMesh {
        final VertexBuffer buffer;
        final Identifier textureId;
        GPUMesh(VertexBuffer buffer, Identifier textureId) {
            this.buffer = buffer; this.textureId = textureId;
        }
    }

    private static class VertexData {
        final float x, y, z, u, v, nx, ny, nz;
        VertexData(float x, float y, float z, float u, float v, float nx, float ny, float nz) {
            this.x = x; this.y = y; this.z = z;
            this.u = u; this.v = v;
            this.nx = nx; this.ny = ny; this.nz = nz;
        }
    }
}