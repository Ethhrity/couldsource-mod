package com.example.cscraft.client.knife;

import com.example.cscraft.ModItems;
import com.example.cscraft.ModSounds;
import com.example.cscraft.client.ModShaders;
import com.example.cscraft.client.gun.GunHelper;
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
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.List;

public class KnifeViewModel {

    private static final List<GPUMesh> gpuMeshes = new ArrayList<>();
    private static boolean isLoaded = false;
    private static boolean isLoading = false;

    public static float MODEL_SCALE = 0.14f;
    public static float OFFSET_X = 0.780f;
    public static float OFFSET_Y = -1.060f;
    public static float OFFSET_Z = -0.230f;

    public static float PITCH_UP_DOWN   = 0.0f;
    public static float YAW_LEFT_RIGHT  = 0.0f;
    public static float ROLL_TILT       = -15.0f;

    private static float slashAnim = 0.0f;
    private static float stabAnim = 0.0f;
    private static int slashType = 0;

    public static int attackCooldown = 0;

    public static boolean triggerLightAttack() {
        if (attackCooldown > 0) return false;
        attackCooldown = 8;

        slashAnim = 1.0f;
        slashType = 1 - slashType;

        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player != null) {
            performKnifeAttack(client.player, 35.0f, 2.5);
        }
        return true;
    }

    public static boolean triggerHeavyAttack() {
        if (attackCooldown > 0) return false;
        attackCooldown = 20;

        stabAnim = 1.0f;

        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player != null) {
            performKnifeAttack(client.player, 65.0f, 2.2);
        }
        return true;
    }

    private static void performKnifeAttack(ClientPlayerEntity player, float baseDamage, double reach) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world == null) return;

        Vec3d eyePos = player.getCameraPosVec(1.0f);
        Vec3d lookVec = player.getRotationVec(1.0f);
        Vec3d endPos = eyePos.add(lookVec.multiply(reach));

        Box scanBox = player.getBoundingBox().stretch(lookVec.multiply(reach)).expand(1.0);
        EntityHitResult hit = ProjectileUtil.raycast(
                player, eyePos, endPos, scanBox,
                entity -> !entity.isSpectator() && entity.isAlive() && entity.canHit() && !TeamManager.isTeammate(entity),
                reach * reach
        );

        if (hit != null && hit.getEntity() instanceof LivingEntity target) {

            Vec3d playerLook = player.getRotationVec(1.0f).normalize();
            Vec3d targetLook = target.getRotationVec(1.0f).normalize();
            double dot = playerLook.dotProduct(targetLook);

            float finalDamage = baseDamage;
            if (dot > 0.6) {
                finalDamage = (baseDamage > 50.0f) ? 150.0f : 85.0f;
            }

            GunHelper.dealDamage(target, finalDamage);


            Vec3d hitPos = hit.getPos();
            for (int i = 0; i < 8; i++) {
                client.world.addParticle(
                        ParticleTypes.CRIT,
                        hitPos.x, hitPos.y, hitPos.z,
                        (Math.random() - 0.5) * 0.2, 0.1, (Math.random() - 0.5) * 0.2
                );
            }
        }
    }

    public static void update() {
        if (attackCooldown > 0) {
            attackCooldown--;
        }

        if (slashAnim > 0.0f) slashAnim = Math.max(0.0f, slashAnim - 0.16f);
        if (stabAnim > 0.0f) stabAnim = Math.max(0.0f, stabAnim - 0.09f);
    }

    public static void loadModel() {
        if (isLoaded || isLoading) return;
        isLoading = true;

        new Thread(() -> {
            try {
                InputStream is = KnifeViewModel.class.getResourceAsStream("/assets/cscraft/models/v_knife.glb");
                if (is == null) {
                    System.err.println("[CSCraft] Ошибка: /assets/cscraft/models/v_knife.glb не найден!");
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
                            Identifier texId = null;
                            if (raw.imageData != null) {
                                texId = uploadTexture(client, raw.imageData);
                            }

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
                System.err.println("[CSCraft] Ошибка парсинга v_knife.glb:");
                e.printStackTrace();
                isLoading = false;
            }
        }, "Knife-GLB-Loader").start();
    }

    public static void renderKnifeView(MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light, float tickDelta) {
        if (!isLoaded) {
            loadModel();
            return;
        }

        MinecraftClient client = MinecraftClient.getInstance();
        AbstractClientPlayerEntity player = client.player;
        if (player == null || player.getMainHandStack().getItem() != ModItems.CS_KNIFE) return;

        matrices.push();

        // 1. Покачивание ножа при ходьбе (View Bobbing)
        double velX = player.getX() - player.prevX;
        double velZ = player.getZ() - player.prevZ;
        float moving = (float) Math.sqrt(velX * velX + velZ * velZ);

        float bobTime = (player.age + tickDelta) * 0.25f;
        float bobX = (float) Math.sin(bobTime) * (moving > 0.01f ? 0.012f : 0.002f);
        float bobY = (float) Math.abs(Math.cos(bobTime)) * (moving > 0.01f ? 0.016f : 0.003f);

        matrices.translate(OFFSET_X + bobX, OFFSET_Y + bobY, OFFSET_Z);

        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(PITCH_UP_DOWN));
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(YAW_LEFT_RIGHT));
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(ROLL_TILT));
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180.0f));

        if (slashAnim > 0.0f) {
            float p = (float) Math.sin(slashAnim * Math.PI);
            float sign = slashType == 0 ? 1.0f : -1.0f;

            matrices.translate(sign * p * 0.025f, -p * 0.035f, p * 0.05f);

            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-p * 12.0f));
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(sign * p * 8.0f));
        }

        if (stabAnim > 0.0f) {
            float p = (float) Math.sin(stabAnim * Math.PI);
            matrices.translate(0.0, 0.0, p * 0.18f);
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(p * 10.0f));
        }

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
                int index = 0;
                if (compType == 5123) index = Short.toUnsignedInt(indexBytes.getShort(byteOffset + i * 2));
                else if (compType == 5125) index = indexBytes.getInt(byteOffset + i * 4);
                else if (compType == 5121) index = Byte.toUnsignedInt(indexBytes.get(byteOffset + i));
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
            return client.getTextureManager().registerDynamicTexture("cscraft_knife_tex", dynamicTexture);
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