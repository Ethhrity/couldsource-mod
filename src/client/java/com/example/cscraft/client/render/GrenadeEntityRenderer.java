package com.example.cscraft.client.render;

import com.example.cscraft.client.ModShaders;
import com.example.cscraft.entity.GrenadeEntity;
import com.mojang.blaze3d.systems.RenderSystem;
import de.javagl.jgltf.model.*;
import de.javagl.jgltf.model.io.GltfModelReader;
import de.javagl.jgltf.model.v2.MaterialModelV2;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.VertexBuffer;
import net.minecraft.client.render.*;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.RotationAxis;
import org.joml.Matrix4f;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.*;

public class GrenadeEntityRenderer extends EntityRenderer<GrenadeEntity> {

    public static float MODEL_SCALE = 0.028f;

    private static final Map<GrenadeEntity.GrenadeType, List<GPUMesh>> models = new EnumMap<>(GrenadeEntity.GrenadeType.class);
    private static final Set<GrenadeEntity.GrenadeType> loaded = new HashSet<>();

    public GrenadeEntityRenderer(EntityRendererFactory.Context ctx) {
        super(ctx);
        loadAll();
    }

    private static void loadAll() {
        loadModel(GrenadeEntity.GrenadeType.HE, "w_grenade.glb");
        loadModel(GrenadeEntity.GrenadeType.FLASH, "w_flashbang.glb");
        loadModel(GrenadeEntity.GrenadeType.SMOKE, "w_smoke.glb");
    }

    @Override
    public Identifier getTexture(GrenadeEntity entity) {
        return null;
    }

    @Override
    public void render(GrenadeEntity entity, float yaw, float tickDelta, MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light) {
        GrenadeEntity.GrenadeType type = entity.getGrenadeType();
        List<GPUMesh> meshes = models.get(type);
        if (meshes == null || meshes.isEmpty()) return;

        matrices.push();
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(entity.getYaw() + tickDelta));
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(entity.pitchRot));
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(entity.roll));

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

        synchronized (meshes) {
            for (GPUMesh mesh : meshes) {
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

        super.render(entity, yaw, tickDelta, matrices, vertexConsumers, light);
    }

    private static void loadModel(GrenadeEntity.GrenadeType type, String filename) {
        if (loaded.contains(type)) return;

        new Thread(() -> {
            try {
                InputStream is = GrenadeEntityRenderer.class.getResourceAsStream("/assets/cscraft/models/" + filename);
                if (is == null) return;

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
                            Identifier texId = (raw.imageData != null) ? uploadTexture(client, raw.imageData, filename) : null;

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

                        models.put(type, finalMeshes);
                        loaded.add(type);
                    } catch (Exception e) {
                        e.printStackTrace();
                    }
                });
            } catch (Exception e) {
                e.printStackTrace();
            }
        }, "Grenade-WorldModel-" + filename).start();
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

    private static Identifier uploadTexture(MinecraftClient client, ByteBuffer buffer, String filename) {
        try {
            byte[] bytes = new byte[buffer.remaining()];
            buffer.duplicate().get(bytes);
            NativeImage image = NativeImage.read(new ByteArrayInputStream(bytes));
            NativeImageBackedTexture dynamicTexture = new NativeImageBackedTexture(image);
            return client.getTextureManager().registerDynamicTexture("cscraft_w_" + filename + "_" + System.nanoTime(), dynamicTexture);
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