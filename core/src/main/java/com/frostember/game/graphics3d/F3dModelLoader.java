package com.frostember.game.graphics3d;

import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.VertexAttribute;
import com.badlogic.gdx.graphics.g3d.model.data.*;
import com.badlogic.gdx.math.Quaternion;
import com.badlogic.gdx.math.Vector3;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Loads binary articulated .f3d (F3D1) 3D models into libGDX ModelData
 * without Regex overhead and tracks PBR diffuse/specular/emissive texture paths separately
 * so Assets3DRegistry retains full LRU ownership of GPU Texture memory.
 */
public final class F3dModelLoader {
    public static final class MatTexSpec {
        public final String matId;
        public final String diffusePath;
        public final String specularPath;
        public final String emissivePath;

        public MatTexSpec(String matId, String diffusePath, String specularPath, String emissivePath) {
            this.matId = matId;
            this.diffusePath = diffusePath;
            this.specularPath = specularPath;
            this.emissivePath = emissivePath;
        }
    }

    public static final class ParsedModel {
        public final ModelData data;
        public final List<MatTexSpec> texSpecs;

        public ParsedModel(ModelData data, List<MatTexSpec> texSpecs) {
            this.data = data;
            this.texSpecs = texSpecs;
        }
    }

    private F3dModelLoader() {}

    public static ParsedModel loadData(FileHandle fh) {
        return parseBytes(fh.name(), fh.readBytes());
    }

    public static ParsedModel parseBytes(String name, byte[] bytes) {
        ByteBuffer bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
        byte[] magic = new byte[4];
        bb.get(magic);
        if (magic[0] != 'F' || magic[1] != '3' || magic[2] != 'D' || magic[3] != '1') {
            throw new IllegalArgumentException("Invalid F3D magic in " + name);
        }

        ModelData md = new ModelData();
        md.id = name;
        md.version[0] = 0;
        md.version[1] = 1;

        List<MatTexSpec> specs = new ArrayList<>();
        int matCount = bb.getInt();
        String[] matIds = new String[matCount];
        for (int i = 0; i < matCount; i++) {
            String id = readStr(bb);
            String diff = readStr(bb);
            String spec = readStr(bb);
            String emis = readStr(bb);
            float kdR = bb.getFloat(), kdG = bb.getFloat(), kdB = bb.getFloat(), kdA = bb.getFloat();
            float ksR = bb.getFloat(), ksG = bb.getFloat(), ksB = bb.getFloat(), ksA = bb.getFloat();
            float keR = bb.getFloat(), keG = bb.getFloat(), keB = bb.getFloat(), keA = bb.getFloat();
            float shininess = bb.getFloat();

            ModelMaterial mm = new ModelMaterial();
            mm.id = id;
            mm.type = ModelMaterial.MaterialType.Phong;
            mm.diffuse = new Color(kdR, kdG, kdB, kdA);
            mm.specular = new Color(ksR, ksG, ksB, ksA);
            mm.emissive = new Color(keR, keG, keB, keA);
            mm.shininess = shininess;
            mm.opacity = 1.0f;
            md.materials.add(mm);
            matIds[i] = id;
            specs.add(new MatTexSpec(id, diff, spec, emis));
        }

        int meshCount = bb.getInt();
        String[] meshPartIds = new String[meshCount];
        int[] meshMatIdx = new int[meshCount];
        for (int i = 0; i < meshCount; i++) {
            String id = readStr(bb);
            int matIdx = bb.getInt();
            int vertCount = bb.getInt();
            float[] verts = new float[vertCount * 12];
            for (int v = 0; v < verts.length; v++) {
                verts[v] = bb.getFloat();
            }
            int idxCount = bb.getInt();
            short[] indices = new short[idxCount];
            for (int k = 0; k < idxCount; k++) {
                indices[k] = bb.getShort();
            }

            ModelMesh mesh = new ModelMesh();
            mesh.id = id;
            mesh.attributes = new VertexAttribute[] {
                VertexAttribute.Position(),
                VertexAttribute.Normal(),
                VertexAttribute.TexCoords(0),
                VertexAttribute.ColorUnpacked()
            };
            mesh.vertices = verts;
            ModelMeshPart part = new ModelMeshPart();
            part.id = id;
            part.primitiveType = GL20.GL_TRIANGLES;
            part.indices = indices;
            mesh.parts = new ModelMeshPart[] { part };
            md.meshes.add(mesh);

            meshPartIds[i] = id;
            meshMatIdx[i] = matIdx;
        }

        int nodeCount = bb.getInt();
        ModelNode[] rawNodes = new ModelNode[nodeCount];
        int[] parents = new int[nodeCount];
        @SuppressWarnings("unchecked")
        List<ModelNode>[] childrenLists = new List[nodeCount];
        for (int i = 0; i < nodeCount; i++) {
            childrenLists[i] = new ArrayList<>();
            ModelNode mn = new ModelNode();
            mn.id = readStr(bb);
            parents[i] = bb.getInt();
            mn.translation = new Vector3(bb.getFloat(), bb.getFloat(), bb.getFloat());
            mn.rotation = new Quaternion(bb.getFloat(), bb.getFloat(), bb.getFloat(), bb.getFloat());
            mn.scale = new Vector3(bb.getFloat(), bb.getFloat(), bb.getFloat());
            int meshIdx = bb.getInt();
            if (meshIdx >= 0 && meshIdx < meshCount) {
                ModelNodePart np = new ModelNodePart();
                np.meshPartId = meshPartIds[meshIdx];
                int mIdx = meshMatIdx[meshIdx];
                np.materialId = (mIdx >= 0 && mIdx < matCount) ? matIds[mIdx] : (matCount > 0 ? matIds[0] : "default");
                mn.parts = new ModelNodePart[] { np };
            }
            rawNodes[i] = mn;
        }

        for (int i = 0; i < nodeCount; i++) {
            int p = parents[i];
            if (p >= 0 && p < nodeCount) {
                childrenLists[p].add(rawNodes[i]);
            } else {
                md.nodes.add(rawNodes[i]);
            }
        }
        for (int i = 0; i < nodeCount; i++) {
            if (!childrenLists[i].isEmpty()) {
                rawNodes[i].children = childrenLists[i].toArray(new ModelNode[0]);
            }
        }

        return new ParsedModel(md, specs);
    }

    private static String readStr(ByteBuffer bb) {
        int len = bb.getShort() & 0xFFFF;
        if (len == 0) return "";
        byte[] b = new byte[len];
        bb.get(b);
        return new String(b, StandardCharsets.UTF_8);
    }
}
