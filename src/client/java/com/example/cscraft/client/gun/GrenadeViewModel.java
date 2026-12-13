package com.example.cscraft.client.gun;

import com.example.cscraft.ModItems;
import com.example.cscraft.client.ModShaders;
import com.mojang.blaze3d.systems.RenderSystem;
import de.javagl.jgltf.model.*;
import de.javagl.jgltf.model.io.GltfModelReader;
import de.javagl.jgltf.model.v2.MaterialModelV2;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.VertexBuffer;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.*;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.Item;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.RotationAxis;
import org.joml.Matrix4f;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.*;

public class GrenadeViewModel {

    private static final Map<Item, List<GPUMesh>> viewModelMap = new HashMap<>();
    private static final Set<Item> loadedItems = new HashSet<>();

    public static float MODEL_SCALE = 0.14f;
    public static float OFFSET_X = 0.980f;
    public static float OFFSET_Y = -0.840f;
    public static float OFFSET_Z = -0.230f;

    public static float PITCH_UP_DOWN   = 0.0f;
    public static float YAW_LEFT_RIGHT  = 0.0f;
    public static float ROLL_TILT       = -15.0f;

    public static void loadModel() {
        loadModelForItem(ModItems.CS_GRENADE, "v_grenade.glb");
        loadModelForItem(ModItems.CS_FLASHBANG, "v_flashbang.glb");
        loadModelForItem(ModItems.CS_SMOKE, "v_smoke.glb");
    }

    private static void loadModelForItem(Item item, String glbName) {
        if (loadedItems.contains(item)) return;

        new Thread(() -> {
            try {
                InputStream is = GrenadeViewModel.class.getResourceAsStream("/assets/cscraft/models/" + glbName);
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
                            Identifier texId = (raw.imageData != null) ? uploadTexture(client, raw.imageData, glbName) : null;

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

                        viewModelMap.put(item, finalMeshes);
                        loadedItems.add(item);
                    } catch (Exception e) {
                        e.printStackTrace();
                    }
                });
            } catch (Exception e) {
                e.printStackTrace();
            }
        }, "Grenade-VM-" + glbName).start();
    }

    public static void renderGrenadeView(MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light, float tickDelta) {
        MinecraftClient client = MinecraftClient.getInstance();
        AbstractClientPlayerEntity player = client.player;
        if (player == null) return;

        Item heldItem = player.getMainHandStack().getItem();
        List<GPUMesh> meshes = viewModelMap.get(heldItem);
        if (meshes == null || meshes.isEmpty()) {
            loadModel();
            return;
        }

        matrices.push();

        double velX = player.getX() - player.prevX;
        double velZ = player.getZ() - player.prevZ;
        float moving = (float) Math.sqrt(velX * velX + velZ * velZ);

        float bobTime = (player.age + tickDelta) * 0.25f;
        float bobX = (float) Math.sin(bobTime) * (moving > 0.01f ? 0.010f : 0.002f);
        float bobY = (float) Math.abs(Math.cos(bobTime)) * (moving > 0.01f ? 0.014f : 0.003f);

        matrices.translate(OFFSET_X + bobX, OFFSET_Y + bobY, OFFSET_Z);
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(PITCH_UP_DOWN));
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(YAW_LEFT_RIGHT));
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(ROLL_TILT));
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
            return client.getTextureManager().registerDynamicTexture("cscraft_vm_" + filename + "_" + System.nanoTime(), dynamicTexture);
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