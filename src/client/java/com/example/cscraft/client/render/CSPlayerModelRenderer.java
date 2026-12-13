package com.example.cscraft.client.render;

import com.example.cscraft.client.ModShaders;
import com.mojang.blaze3d.systems.RenderSystem;
import de.javagl.jgltf.model.*;
import de.javagl.jgltf.model.io.GltfModelReader;
import de.javagl.jgltf.model.v2.MaterialModelV2;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.gl.VertexBuffer;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.*;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import org.joml.Matrix4f;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.*;

public class CSPlayerModelRenderer {

    private static final Map<String, List<GPUMeshPart>> tParts = new HashMap<>();
    private static final Map<String, List<GPUMeshPart>> ctParts = new HashMap<>();

    private static boolean tLoaded = false;
    private static boolean ctLoaded = false;
    private static boolean tLoading = false;
    private static boolean ctLoading = false;

    private static Identifier defaultWhiteTexture = null;

    public static boolean render(AbstractClientPlayerEntity player, float yaw, float tickDelta, MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light) {
        return false;
    }

    @FunctionalInterface
    private interface PartTransform {
        void apply(MatrixStack matrices);
    }

    private static void renderPart(Map<String, List<GPUMeshPart>> partsMap, String key, MatrixStack matrices, Matrix4f projectionMatrix, ShaderProgram shader, PartTransform transform) {
        List<GPUMeshPart> parts = null;
        for (Map.Entry<String, List<GPUMeshPart>> entry : partsMap.entrySet()) {
            if (entry.getKey().contains(key)) {
                parts = entry.getValue();
                break;
            }
        }
        if (parts == null || parts.isEmpty()) return;

        matrices.push();

        GPUMeshPart first = parts.get(0);
        matrices.translate(first.pivotX, first.pivotY, first.pivotZ);
        transform.apply(matrices);
        matrices.translate(-first.pivotX, -first.pivotY, -first.pivotZ);

        Matrix4f modelViewMatrix = matrices.peek().getPositionMatrix();

        for (GPUMeshPart mesh : parts) {
            Identifier texture = mesh.textureId != null ? mesh.textureId : getDefaultWhiteTexture(MinecraftClient.getInstance());
            RenderSystem.setShaderTexture(0, texture);

            mesh.buffer.bind();
            mesh.buffer.draw(modelViewMatrix, projectionMatrix, shader);
            VertexBuffer.unbind();
        }

        matrices.pop();
    }

    private static void loadModel(String fileName, Map<String, List<GPUMeshPart>> targetMap, Runnable onSuccess, Runnable onFinish, boolean isRunning) {
        if (isRunning) return;

        new Thread(() -> {
            try {
                InputStream is = CSPlayerModelRenderer.class.getResourceAsStream("/assets/cscraft/models/entity/" + fileName);
                if (is == null) {
                    is = CSPlayerModelRenderer.class.getClassLoader().getResourceAsStream("assets/cscraft/models/entity/" + fileName);
                }
                if (is == null) {
                    System.err.println("[CSCraft] Ошибка: файл не найден: /assets/cscraft/models/entity/" + fileName);
                    onFinish.run();
                    return;
                }

                GltfModelReader reader = new GltfModelReader();
                GltfModel gltfModel = reader.readWithoutReferences(is);
                Map<String, List<RawMeshPart>> rawMap = new HashMap<>();
                boolean rotate90 = fileName.contains("counterterrorist");

                for (NodeModel node : gltfModel.getNodeModels()) {
                    String rawName = node.getName();
                    if (rawName == null) continue;
                    String name = rawName.toLowerCase(Locale.ROOT);

                    float[] matrix = new float[16];
                    node.computeGlobalTransform(matrix);

                    for (MeshModel meshModel : node.getMeshModels()) {
                        for (MeshPrimitiveModel primitive : meshModel.getMeshPrimitiveModels()) {
                            RawMeshPart raw = parsePrimitive(primitive, matrix, rotate90);
                            if (raw != null) {
                                rawMap.computeIfAbsent(name, k -> new ArrayList<>()).add(raw);
                            }
                        }
                    }
                }

                MinecraftClient.getInstance().execute(() -> {
                    try {
                        Map<String, List<GPUMeshPart>> finalMap = new HashMap<>();
                        MinecraftClient client = MinecraftClient.getInstance();

                        for (Map.Entry<String, List<RawMeshPart>> entry : rawMap.entrySet()) {
                            List<GPUMeshPart> gpuList = new ArrayList<>();

                            for (RawMeshPart raw : entry.getValue()) {
                                Identifier texId = (raw.imageData != null) ? uploadTexture(client, raw.imageData) : getDefaultWhiteTexture(client);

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

                                gpuList.add(new GPUMeshPart(vertexBuffer, texId, raw.pivotX, raw.pivotY, raw.pivotZ));
                            }
                            finalMap.put(entry.getKey(), gpuList);
                        }

                        synchronized (targetMap) {
                            targetMap.clear();
                            targetMap.putAll(finalMap);
                            onSuccess.run();
                            System.out.println("[CSCraft] Успешно загружена модель: " + fileName + " | Найдено частей: " + targetMap.keySet());
                        }
                    } catch (Exception e) {
                        e.printStackTrace();
                    } finally {
                        onFinish.run();
                    }
                });

            } catch (Exception e) {
                e.printStackTrace();
                onFinish.run();
            }
        }, "CSModel-Loader-" + fileName).start();
    }

    private static Identifier getDefaultWhiteTexture(MinecraftClient client) {
        if (defaultWhiteTexture == null) {
            NativeImage img = new NativeImage(2, 2, false);
            img.setColor(0, 0, 0xFFFFFFFF);
            img.setColor(1, 0, 0xFFFFFFFF);
            img.setColor(0, 1, 0xFFFFFFFF);
            img.setColor(1, 1, 0xFFFFFFFF);
            NativeImageBackedTexture tex = new NativeImageBackedTexture(img);
            defaultWhiteTexture = client.getTextureManager().registerDynamicTexture("cscraft_player_white", tex);
        }
        return defaultWhiteTexture;
    }

    private static RawMeshPart parsePrimitive(MeshPrimitiveModel primitive, float[] transform, boolean rotate90) {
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

        float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE, minZ = Float.MAX_VALUE;
        float maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE, maxZ = -Float.MAX_VALUE;

        if (indicesAccessor != null) {
            ByteBuffer indexBytes = indicesAccessor.getBufferViewModel().getBufferViewData();
            indexBytes.order(ByteOrder.LITTLE_ENDIAN);
            int byteOffset = indicesAccessor.getByteOffset();
            int compType = indicesAccessor.getComponentType();
            int count = indicesAccessor.getCount();

            for (int i = 0; i < count; i++) {
                int index = readIndex(indexBytes, compType, byteOffset, i);
                VertexData v = extractVertex(index, posBuf, texBuf, normBuf, transform, rotate90);
                vertices.add(v);

                minX = Math.min(minX, v.x); maxX = Math.max(maxX, v.x);
                minY = Math.min(minY, v.y); maxY = Math.max(maxY, v.y);
                minZ = Math.min(minZ, v.z); maxZ = Math.max(maxZ, v.z);
            }
        } else {
            for (int i = 0; i < vertexCount; i++) {
                VertexData v = extractVertex(i, posBuf, texBuf, normBuf, transform, rotate90);
                vertices.add(v);

                minX = Math.min(minX, v.x); maxX = Math.max(maxX, v.x);
                minY = Math.min(minY, v.y); maxY = Math.max(maxY, v.y);
                minZ = Math.min(minZ, v.z); maxZ = Math.max(maxZ, v.z);
            }
        }

        float px = (minX + maxX) / 2.0f;
        float py = maxY;
        float pz = (minZ + maxZ) / 2.0f;

        ByteBuffer rawImageData = null;
        MaterialModel material = primitive.getMaterialModel();
        if (material instanceof MaterialModelV2 matV2) {
            TextureModel textureModel = matV2.getBaseColorTexture();
            if (textureModel != null && textureModel.getImageModel() != null) {
                rawImageData = textureModel.getImageModel().getImageData();
            }
        }

        return new RawMeshPart(vertices, rawImageData, px, py, pz);
    }

    private static int readIndex(ByteBuffer bytes, int compType, int byteOffset, int index) {
        if (compType == 5123) return Short.toUnsignedInt(bytes.getShort(byteOffset + index * 2));
        if (compType == 5125) return bytes.getInt(byteOffset + index * 4);
        return Byte.toUnsignedInt(bytes.get(byteOffset + index));
    }

    private static VertexData extractVertex(int index, FloatBuffer pos, FloatBuffer tex, FloatBuffer norm, float[] m, boolean rotate90) {
        float lx = pos.get(index * 3);
        float ly = pos.get(index * 3 + 1);
        float lz = pos.get(index * 3 + 2);

        float x = m[0] * lx + m[4] * ly + m[8] * lz + m[12];
        float y = m[1] * lx + m[5] * ly + m[9] * lz + m[13];
        float z = m[2] * lx + m[6] * ly + m[10] * lz + m[14];

        if (rotate90) {
            float oldX = x;
            x = -z;
            z = oldX;
        }

        float u = 0, v = 0;
        if (tex != null) {
            u = tex.get(index * 2);
            v = tex.get(index * 2 + 1);
        }

        float nx = 0, ny = 1.0f, nz = 0;
        if (norm != null) {
            float lnx = norm.get(index * 3);
            float lny = norm.get(index * 3 + 1);
            float lnz = norm.get(index * 3 + 2);

            nx = m[0] * lnx + m[4] * lny + m[8] * lnz;
            ny = m[1] * lnx + m[5] * lny + m[9] * lnz;
            nz = m[2] * lnx + m[6] * lny + m[10] * lnz;

            if (rotate90) {
                float oldNx = nx;
                nx = -nz;
                nz = oldNx;
            }
        }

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
            return client.getTextureManager().registerDynamicTexture("cscraft_player_tex_" + System.nanoTime(), dynamicTexture);
        } catch (Exception e) {
            return null;
        }
    }

    private static class RawMeshPart {
        final List<VertexData> vertices;
        final ByteBuffer imageData;
        final float pivotX, pivotY, pivotZ;
        RawMeshPart(List<VertexData> vertices, ByteBuffer imageData, float px, float py, float pz) {
            this.vertices = vertices;
            this.imageData = imageData;
            this.pivotX = px;
            this.pivotY = py;
            this.pivotZ = pz;
        }
    }

    private static class GPUMeshPart {
        final VertexBuffer buffer;
        final Identifier textureId;
        final float pivotX, pivotY, pivotZ;
        GPUMeshPart(VertexBuffer buffer, Identifier textureId, float px, float py, float pz) {
            this.buffer = buffer;
            this.textureId = textureId;
            this.pivotX = px;
            this.pivotY = py;
            this.pivotZ = pz;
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