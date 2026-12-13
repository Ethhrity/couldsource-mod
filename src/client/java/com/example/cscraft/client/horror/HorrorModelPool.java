package com.example.cscraft.client.horror;

import de.javagl.jgltf.model.*;
import de.javagl.jgltf.model.io.GltfModelReader;
import de.javagl.jgltf.model.v2.MaterialModelV2;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.VertexBuffer;
import net.minecraft.client.render.*;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.*;

public class HorrorModelPool {

    public static class MeshBatch {
        public final VertexBuffer vbo;
        public final Identifier textureId;
        public MeshBatch(VertexBuffer vbo, Identifier textureId) {
            this.vbo = vbo;
            this.textureId = textureId;
        }
    }

    public static class ModelTemplate {
        public final String name;
        public final List<MeshBatch> meshes;
        public final List<Vec3d> collisionVertices;
        public final List<Box> localDoorTriggers;
        public final Box localBounds;

        public ModelTemplate(String name, List<MeshBatch> meshes, List<Vec3d> collisionVertices,
                             List<Box> localDoorTriggers, Box localBounds) {
            this.name = name;
            this.meshes = meshes;
            this.collisionVertices = collisionVertices;
            this.localDoorTriggers = localDoorTriggers;
            this.localBounds = localBounds;
        }
    }

    private static final Map<String, ModelTemplate> TEMPLATES = new HashMap<>();
    public static volatile boolean isReady = false;

    private static final String[] MODELS_WITH_COLLISION = {
            "house1", "house2", "garages", "kiosk", "car", "barrel", "junk", "tree",
            "bookshelf01", "chair01", "computer01", "sofa01", "table01"
    };
    private static final String[] MODELS_NO_COLLISION = {
            "bush", "fern", "rock"
    };

    public static void loadAllAsync(Runnable onComplete) {
        new Thread(() -> {
            Map<String, RawTemplate> rawMap = new HashMap<>();
            for (String name : MODELS_WITH_COLLISION) {
                RawTemplate rt = loadRaw(name, true);
                if (rt != null) rawMap.put(name, rt);
            }
            for (String name : MODELS_NO_COLLISION) {
                RawTemplate rt = loadRaw(name, false);
                if (rt != null) rawMap.put(name, rt);
            }

            MinecraftClient.getInstance().execute(() -> {
                MinecraftClient client = MinecraftClient.getInstance();
                for (Map.Entry<String, RawTemplate> entry : rawMap.entrySet()) {
                    RawTemplate rt = entry.getValue();
                    List<MeshBatch> batches = new ArrayList<>();
                    int idx = 0;
                    for (Map.Entry<ByteBuffer, List<VertexData>> bEntry : rt.batches.entrySet()) {
                        Identifier texId = uploadTexture(client, bEntry.getKey(), entry.getKey() + "_" + (idx++));
                        VertexBuffer vbo = new VertexBuffer(VertexBuffer.Usage.STATIC);
                        BufferBuilder buf = Tessellator.getInstance().getBuffer();
                        buf.begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_TEXTURE_COLOR_NORMAL);
                        for (VertexData v : bEntry.getValue()) {
                            buf.vertex(v.x, v.y, v.z)
                                    .texture(v.u, v.v)
                                    .color(255, 255, 255, 255)
                                    .normal(v.nx, v.ny, v.nz)
                                    .next();
                        }
                        vbo.bind();
                        vbo.upload(buf.end());
                        VertexBuffer.unbind();
                        batches.add(new MeshBatch(vbo, texId));
                    }
                    TEMPLATES.put(entry.getKey(), new ModelTemplate(
                            entry.getKey(), batches, rt.collisionVerts, rt.doorBoxes, rt.bounds
                    ));
                }
                isReady = true;
                System.out.println("Loaded Models: " + TEMPLATES.size());
                if (onComplete != null) onComplete.run();
            });
        }, "Horror-GLB-Loader").start();
    }

    public static ModelTemplate get(String name) {
        return TEMPLATES.get(name);
    }

    private static RawTemplate loadRaw(String name, boolean buildCollision) {
        try {
            InputStream is = HorrorModelPool.class.getResourceAsStream("/assets/cscraft/models/horror/" + name + ".glb");
            if (is == null) return null;

            GltfModel gltf = new GltfModelReader().readWithoutReferences(is);
            Map<ByteBuffer, List<VertexData>> batches = new LinkedHashMap<>();
            List<Vec3d> colVerts = new ArrayList<>();
            List<Box> doorBoxes = new ArrayList<>();

            float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE, minZ = Float.MAX_VALUE;
            float maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE, maxZ = -Float.MAX_VALUE;

            for (NodeModel node : gltf.getNodeModels()) {
                String nodeName = node.getName() != null ? node.getName() : "";
                boolean isDoorTrigger = nodeName.toUpperCase(Locale.ROOT).startsWith("DOOR");

                float[] mat = new float[16];
                node.computeGlobalTransform(mat);

                float dMinX = Float.MAX_VALUE, dMinY = Float.MAX_VALUE, dMinZ = Float.MAX_VALUE;
                float dMaxX = -Float.MAX_VALUE, dMaxY = -Float.MAX_VALUE, dMaxZ = -Float.MAX_VALUE;
                boolean hasDoorVerts = false;

                for (MeshModel mesh : node.getMeshModels()) {
                    for (MeshPrimitiveModel prim : mesh.getMeshPrimitiveModels()) {
                        List<VertexData> verts = parsePrimitiveVertices(prim, mat);
                        if (verts.isEmpty()) continue;

                        if (isDoorTrigger) {
                            for (VertexData v : verts) {
                                dMinX = Math.min(dMinX, v.x); dMaxX = Math.max(dMaxX, v.x);
                                dMinY = Math.min(dMinY, v.y); dMaxY = Math.max(dMaxY, v.y);
                                dMinZ = Math.min(dMinZ, v.z); dMaxZ = Math.max(dMaxZ, v.z);
                                hasDoorVerts = true;
                            }
                        } else {
                            ByteBuffer imgData = null;
                            if (prim.getMaterialModel() instanceof MaterialModelV2 m2 && m2.getBaseColorTexture() != null
                                    && m2.getBaseColorTexture().getImageModel() != null) {
                                imgData = m2.getBaseColorTexture().getImageModel().getImageData();
                            }
                            batches.computeIfAbsent(imgData, k -> new ArrayList<>()).addAll(verts);

                            for (VertexData v : verts) {
                                minX = Math.min(minX, v.x); maxX = Math.max(maxX, v.x);
                                minY = Math.min(minY, v.y); maxY = Math.max(maxY, v.y);
                                minZ = Math.min(minZ, v.z); maxZ = Math.max(maxZ, v.z);
                                if (buildCollision) {
                                    colVerts.add(new Vec3d(v.x, v.y, v.z));
                                }
                            }
                        }
                    }
                }

                if (isDoorTrigger && hasDoorVerts) {
                    doorBoxes.add(new Box(dMinX, dMinY, dMinZ, dMaxX, dMaxY, dMaxZ));
                }
            }

            Box totalBounds = (minX <= maxX) ? new Box(minX, minY, minZ, maxX, maxY, maxZ) : new Box(-1, 0, -1, 1, 2, 1);
            return new RawTemplate(batches, colVerts, doorBoxes, totalBounds);
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }

    private static List<VertexData> parsePrimitiveVertices(MeshPrimitiveModel prim, float[] m) {
        AccessorModel posAcc = prim.getAttributes().get("POSITION");
        if (posAcc == null) return Collections.emptyList();

        AccessorModel texAcc = prim.getAttributes().get("TEXCOORD_0");
        AccessorModel normAcc = prim.getAttributes().get("NORMAL");
        AccessorModel idxAcc = prim.getIndices();

        FloatBuffer posBuf = getFloatBuf(posAcc);
        FloatBuffer texBuf = texAcc != null ? getFloatBuf(texAcc) : null;
        FloatBuffer normBuf = normAcc != null ? getFloatBuf(normAcc) : null;

        List<VertexData> out = new ArrayList<>();
        if (idxAcc != null) {
            ByteBuffer idxBytes = idxAcc.getBufferViewModel().getBufferViewData();
            idxBytes.order(ByteOrder.LITTLE_ENDIAN);
            int offset = idxAcc.getByteOffset();
            int type = idxAcc.getComponentType();
            int count = idxAcc.getCount();
            for (int i = 0; i < count; i++) {
                int idx = (type == 5123) ? Short.toUnsignedInt(idxBytes.getShort(offset + i * 2))
                        : (type == 5125) ? idxBytes.getInt(offset + i * 4)
                        : Byte.toUnsignedInt(idxBytes.get(offset + i));
                out.add(transformVertex(idx, posBuf, texBuf, normBuf, m));
            }
        } else {
            for (int i = 0; i < posAcc.getCount(); i++) {
                out.add(transformVertex(i, posBuf, texBuf, normBuf, m));
            }
        }
        return out;
    }

    private static VertexData transformVertex(int i, FloatBuffer pos, FloatBuffer tex, FloatBuffer norm, float[] m) {
        float lx = pos.get(i * 3), ly = pos.get(i * 3 + 1), lz = pos.get(i * 3 + 2);
        float x = m[0] * lx + m[4] * ly + m[8] * lz + m[12];
        float y = m[1] * lx + m[5] * ly + m[9] * lz + m[13];
        float z = m[2] * lx + m[6] * ly + m[10] * lz + m[14];

        float u = tex != null ? tex.get(i * 2) : 0f;
        float v = tex != null ? tex.get(i * 2 + 1) : 0f;

        float nx = 0f, ny = 1f, nz = 0f;
        if (norm != null) {
            float lnx = norm.get(i * 3), lny = norm.get(i * 3 + 1), lnz = norm.get(i * 3 + 2);
            nx = m[0] * lnx + m[4] * lny + m[8] * lnz;
            ny = m[1] * lnx + m[5] * lny + m[9] * lnz;
            nz = m[2] * lnx + m[6] * lny + m[10] * lnz;
        }
        return new VertexData(x, y, z, u, v, nx, ny, nz);
    }

    private static FloatBuffer getFloatBuf(AccessorModel acc) {
        ByteBuffer b = acc.getBufferViewModel().getBufferViewData().duplicate().order(ByteOrder.LITTLE_ENDIAN);
        b.position(acc.getByteOffset());
        return b.asFloatBuffer();
    }

    private static Identifier uploadTexture(MinecraftClient client, ByteBuffer buf, String tag) {
        if (buf == null) return null;
        try {
            byte[] bytes = new byte[buf.remaining()];
            buf.duplicate().get(bytes);
            NativeImage img = NativeImage.read(new ByteArrayInputStream(bytes));
            NativeImageBackedTexture tex = new NativeImageBackedTexture(img);
            tex.setFilter(false, false);
            return client.getTextureManager().registerDynamicTexture("cscraft_horror_" + tag + "_" + System.nanoTime(), tex);
        } catch (Exception e) {
            return null;
        }
    }

    private static class RawTemplate {
        final Map<ByteBuffer, List<VertexData>> batches;
        final List<Vec3d> collisionVerts;
        final List<Box> doorBoxes;
        final Box bounds;
        RawTemplate(Map<ByteBuffer, List<VertexData>> b, List<Vec3d> c, List<Box> d, Box bounds) {
            this.batches = b; this.collisionVerts = c; this.doorBoxes = d; this.bounds = bounds;
        }
    }

    private static class VertexData {
        final float x, y, z, u, v, nx, ny, nz;
        VertexData(float x, float y, float z, float u, float v, float nx, float ny, float nz) {
            this.x = x; this.y = y; this.z = z; this.u = u; this.v = v; this.nx = nx; this.ny = ny; this.nz = nz;
        }
    }
}