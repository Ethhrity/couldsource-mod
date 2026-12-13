package com.example.cscraft.client;

import com.example.cscraft.client.collision.MapCollision;
import com.mojang.blaze3d.systems.RenderSystem;
import de.javagl.jgltf.model.*;
import de.javagl.jgltf.model.io.GltfModelReader;
import de.javagl.jgltf.model.v2.MaterialModelV2;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.VertexBuffer;
import net.minecraft.client.render.*;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.*;

public class MapRenderer {

    // Текущий активный масштаб (меняется динамически под загруженную карту)
    public static float SCALE = 0.034f;

    // Координаты размещения карты в мире
    public static double MAP_X = 0.0;
    public static double MAP_Y = 64.0;
    public static double MAP_Z = 0.0;

    private static final List<GPUMesh> gpuMeshes = new ArrayList<>();
    private static final List<Identifier> loadedTextures = new ArrayList<>();

    private static volatile boolean isLoaded = false;
    private static volatile boolean isLoading = false;
    public static String currentMapName = "dust2";

    // Раздельный масштаб для даста и остальных карт
    public static float getMapScale(String mapName) {
        if ("dust2".equalsIgnoreCase(mapName)) {
            return 0.034f;
        }
        return 2.675f;
    }

    public static void init() {
        WorldRenderEvents.LAST.register(MapRenderer::render);
    }

    public static void loadMap(String mapName) {
        if (isLoading) {
            System.out.println("[CSCraft] Карта уже загружается, запрос пропущен: " + mapName);
            return;
        }
        isLoading = true;
        new Thread(() -> loadGlbAsync(mapName), "GLB-Map-Loader").start();
    }

    private static void loadGlbAsync(String mapName) {
        try {
            float targetScale = getMapScale(mapName);
            System.out.println("[CSCraft] Начало загрузки карты: " + mapName + " (Масштаб: " + targetScale + ")");

            InputStream is = MapRenderer.class.getResourceAsStream("/assets/cscraft/models/" + mapName + ".glb");
            if (is == null) {
                is = MapRenderer.class.getClassLoader().getResourceAsStream("assets/cscraft/models/" + mapName + ".glb");
            }

            if (is == null) {
                System.err.println("[CSCraft] Ошибка: файл assets/cscraft/models/" + mapName + ".glb не найден!");
                isLoading = false;
                return;
            }

            GltfModelReader reader = new GltfModelReader();
            GltfModel gltfModel = reader.readWithoutReferences(is);

            List<Vec3d> allVertices = new ArrayList<>();
            // Группировка геометрии по текстурам (Mesh Batching)
            Map<ByteBuffer, List<VertexData>> textureBatches = new LinkedHashMap<>();

            for (MeshModel meshModel : gltfModel.getMeshModels()) {
                for (MeshPrimitiveModel primitive : meshModel.getMeshPrimitiveModels()) {
                    RawMesh raw = parsePrimitive(primitive);
                    if (raw != null) {
                        textureBatches.computeIfAbsent(raw.imageData, k -> new ArrayList<>()).addAll(raw.vertices);
                        for (VertexData v : raw.vertices) {
                            allVertices.add(new Vec3d(v.x, v.y, v.z));
                        }
                    }
                }
            }

            System.out.println("[CSCraft] Геометрия спарсена. Исходных примитивов сжато в " + textureBatches.size() + " батчей.");

            // Фоновое декодирование уникальных текстур
            List<BatchPrepared> preparedBatches = new ArrayList<>();
            for (Map.Entry<ByteBuffer, List<VertexData>> entry : textureBatches.entrySet()) {
                ByteBuffer imgData = entry.getKey();
                NativeImage decodedImg = null;

                if (imgData != null) {
                    try {
                        byte[] bytes = new byte[imgData.remaining()];
                        imgData.duplicate().get(bytes);
                        decodedImg = NativeImage.read(new ByteArrayInputStream(bytes));
                    } catch (Exception ignored) {}
                }
                preparedBatches.add(new BatchPrepared(decodedImg, entry.getValue()));
            }

            // Фоновый просчет физики с актуальным масштабом
            try {
                MapCollision.buildCollisionMesh(allVertices, targetScale);
            } catch (Exception e) {
                System.err.println("[CSCraft] Ошибка сборки коллизий: " + e.getMessage());
            }

            // Заливка батчей в GPU
            MinecraftClient.getInstance().execute(() -> {
                try {
                    MinecraftClient client = MinecraftClient.getInstance();

                    for (Identifier oldTex : loadedTextures) {
                        client.getTextureManager().destroyTexture(oldTex);
                    }
                    loadedTextures.clear();

                    List<GPUMesh> newMeshes = new ArrayList<>();
                    int batchIndex = 0;

                    for (BatchPrepared batch : preparedBatches) {
                        Identifier texId = null;

                        if (batch.image != null) {
                            NativeImageBackedTexture dynamicTexture = new NativeImageBackedTexture(batch.image);
                            texId = client.getTextureManager().registerDynamicTexture("map_batch_" + (batchIndex++) + "_" + System.currentTimeMillis(), dynamicTexture);
                            loadedTextures.add(texId);
                        }

                        VertexBuffer vertexBuffer = new VertexBuffer(VertexBuffer.Usage.STATIC);
                        Tessellator tessellator = Tessellator.getInstance();
                        BufferBuilder buffer = tessellator.getBuffer();
                        buffer.begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_TEXTURE_COLOR_NORMAL);

                        for (VertexData v : batch.vertices) {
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

                        newMeshes.add(new GPUMesh(vertexBuffer, texId));
                    }

                    // Атомарное обновление ссылки
                    List<GPUMesh> oldToDispose = new ArrayList<>();
                    synchronized (gpuMeshes) {
                        currentMapName = mapName;
                        SCALE = targetScale;
                        oldToDispose.addAll(gpuMeshes);
                        gpuMeshes.clear();
                        gpuMeshes.addAll(newMeshes);
                        isLoaded = true;
                    }

                    for (GPUMesh old : oldToDispose) {
                        try {
                            old.buffer.close();
                        } catch (Exception ignored) {}
                    }

                    isLoading = false;
                    System.out.println("[CSCraft] Карта " + mapName + " загружена! Активных VBO: " + newMeshes.size());

                } catch (Exception e) {
                    e.printStackTrace();
                    isLoading = false;
                }
            });

        } catch (Exception e) {
            System.err.println("[CSCraft] Ошибка загрузки карты: " + e.getMessage());
            e.printStackTrace();
            isLoading = false;
        }
    }

    public static void render(WorldRenderContext context) {
        if (!isLoaded) {
            if (!isLoading) {
                loadMap(currentMapName);
            }
            return;
        }

        MatrixStack matrices = context.matrixStack();
        Vec3d cameraPos = context.camera().getPos();

        matrices.push();
        matrices.translate(MAP_X - cameraPos.x, MAP_Y - cameraPos.y, MAP_Z - cameraPos.z);
        matrices.scale(SCALE, SCALE, SCALE);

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
                if (mesh.textureId == null) {
                    continue;
                }

                RenderSystem.setShaderTexture(0, mesh.textureId);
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
                if (compType == 5123) {
                    index = Short.toUnsignedInt(indexBytes.getShort(byteOffset + i * 2));
                } else if (compType == 5125) {
                    index = indexBytes.getInt(byteOffset + i * 4);
                } else if (compType == 5121) {
                    index = Byte.toUnsignedInt(indexBytes.get(byteOffset + i));
                }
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

        float u = 0, v = 0;
        if (tex != null) {
            u = tex.get(index * 2);
            v = tex.get(index * 2 + 1);
        }

        float nx = 0, ny = 1.0f, nz = 0;
        if (norm != null) {
            nx = norm.get(index * 3);
            ny = norm.get(index * 3 + 1);
            nz = norm.get(index * 3 + 2);
        }

        return new VertexData(x, y, z, u, v, nx, ny, nz);
    }

    private static FloatBuffer getFloatBuffer(AccessorModel accessor) {
        ByteBuffer buf = accessor.getBufferViewModel().getBufferViewData().duplicate();
        buf.order(ByteOrder.LITTLE_ENDIAN);
        buf.position(accessor.getByteOffset());
        return buf.asFloatBuffer();
    }

    private static class BatchPrepared {
        final NativeImage image;
        final List<VertexData> vertices;

        BatchPrepared(NativeImage image, List<VertexData> vertices) {
            this.image = image;
            this.vertices = vertices;
        }
    }

    private static class RawMesh {
        final List<VertexData> vertices;
        final ByteBuffer imageData;

        RawMesh(List<VertexData> vertices, ByteBuffer imageData) {
            this.vertices = vertices;
            this.imageData = imageData;
        }
    }

    private static class GPUMesh {
        final VertexBuffer buffer;
        final Identifier textureId;

        GPUMesh(VertexBuffer buffer, Identifier textureId) {
            this.buffer = buffer;
            this.textureId = textureId;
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