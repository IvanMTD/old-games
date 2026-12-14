package ru.morgan.oldgames.desktop.gl;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Path;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.lwjgl.assimp.AIAnimation;
import org.lwjgl.assimp.AIBone;
import org.lwjgl.assimp.AIFace;
import org.lwjgl.assimp.AIMaterial;
import org.lwjgl.assimp.AIMatrix4x4;
import org.lwjgl.assimp.AIMesh;
import org.lwjgl.assimp.AINode;
import org.lwjgl.assimp.AINodeAnim;
import org.lwjgl.assimp.AIQuatKey;
import org.lwjgl.assimp.AIScene;
import org.lwjgl.assimp.AIString;
import org.lwjgl.assimp.AITexel;
import org.lwjgl.assimp.AITexture;
import org.lwjgl.assimp.AIVector3D;
import org.lwjgl.assimp.AIVectorKey;
import org.lwjgl.assimp.AIVertexWeight;
import org.lwjgl.assimp.Assimp;
import org.lwjgl.PointerBuffer;

/**
 * CPU-часть скелетной модели: Assimp читает glTF/FBX/GLB, а сюда копируются
 * вершины с весами костей, иерархия узлов и клипы. OpenGL-ресурсы создаёт
 * {@link SkinnedModel}; этот класс можно проверять без графического контекста.
 *
 * <p>Скиннинг считается на CPU в {@link #evaluate}: для каждой кости
 * {@code globalInverse * nodeGlobal * offset}. Готовые матрицы уходят в
 * вершинный шейдер одним массивом {@code uBones}.</p>
 */
final class SkinnedModelData {

    /** До 48 матриц: 48 × mat4 оставляет запас под остальные vertex-uniforms. */
    static final int MAX_BONES = 48;

    private static final int MAX_WEIGHTS = 4;
    private static final double DEFAULT_TICKS_PER_SECOND = 25d;
    /** Максимальное разведение бёдер бокового шаффла, радианы. */
    private static final float SHUFFLE_MAX_SPREAD = 0.60f;
    /** Подъём колена в шаге: нога переступает, а не просто разводится. */
    private static final float SHUFFLE_KNEE_BEND = 0.42f;
    private static final int SHUFFLE_KEYS = 24;
    private static final int ANCHOR_SCALE = 10000;

    private final List<MeshData> meshes;
    private final List<BoneData> bones;
    private final List<NodeData> nodes;
    private final Map<String, Clip> clips;
    private final Map<String, Integer> nodeByName;
    private final Matrix4f rootInverse;
    private final float minY;
    private final float maxY;
    private final float centerX;
    private final float centerZ;

    private final Matrix4f[] local;
    private final Matrix4f[] global;
    private final Matrix4f[] boneMatrices;
    private final float[] queryScratch;
    private final Map<String, SurfaceAnchor> surfaceAnchors = new HashMap<>();

    private SkinnedModelData(List<MeshData> meshes, List<BoneData> bones,
                             List<NodeData> nodes, Map<String, Clip> clips,
                             Map<String, Integer> nodeByName,
                             Matrix4f rootInverse, float minY, float maxY,
                             float centerX, float centerZ) {
        this.meshes = List.copyOf(meshes);
        this.bones = List.copyOf(bones);
        this.nodes = List.copyOf(nodes);
        this.clips = Map.copyOf(clips);
        this.nodeByName = Map.copyOf(nodeByName);
        this.rootInverse = new Matrix4f(rootInverse);
        this.minY = minY;
        this.maxY = maxY;
        this.centerX = centerX;
        this.centerZ = centerZ;
        this.local = new Matrix4f[nodes.size()];
        this.global = new Matrix4f[nodes.size()];
        for (int i = 0; i < nodes.size(); i++) {
            local[i] = new Matrix4f();
            global[i] = new Matrix4f();
        }
        this.boneMatrices = new Matrix4f[bones.size()];
        for (int i = 0; i < bones.size(); i++) {
            boneMatrices[i] = new Matrix4f();
        }
        this.queryScratch = new float[bones.size() * 16];
    }

    static SkinnedModelData load(Path path) throws IOException {
        String source = path.toAbsolutePath().toString();
        int flags = Assimp.aiProcess_Triangulate
                | Assimp.aiProcess_FlipUVs
                | Assimp.aiProcess_GenSmoothNormals
                | Assimp.aiProcess_LimitBoneWeights;
        AIScene scene = Assimp.aiImportFile(source, flags);
        if (scene == null) {
            throw new IOException("Assimp не открыл модель " + path + ": "
                    + Assimp.aiGetErrorString());
        }
        try {
            return copy(scene, path);
        } finally {
            Assimp.aiReleaseImport(scene);
        }
    }

    private static SkinnedModelData copy(AIScene scene, Path path) throws IOException {
        List<NodeData> nodes = new ArrayList<>();
        Map<String, Integer> nodeByName = new HashMap<>();
        addNode(scene.mRootNode(), -1, nodes, nodeByName);
        if (nodes.isEmpty()) {
            throw new IOException("В модели нет узлов: " + path);
        }

        List<MeshData> meshes = new ArrayList<>();
        List<BoneData> bones = new ArrayList<>();
        Map<String, Integer> boneByName = new HashMap<>();
        float minX = Float.POSITIVE_INFINITY;
        float minY = Float.POSITIVE_INFINITY;
        float minZ = Float.POSITIVE_INFINITY;
        float maxX = Float.NEGATIVE_INFINITY;
        float maxY = Float.NEGATIVE_INFINITY;
        float maxZ = Float.NEGATIVE_INFINITY;

        PointerBuffer meshPointers = scene.mMeshes();
        for (int meshIndex = 0; meshIndex < scene.mNumMeshes(); meshIndex++) {
            AIMesh mesh = AIMesh.create(meshPointers.get(meshIndex));
            if (mesh.mNumBones() == 0 || mesh.mNumVertices() == 0) {
                // Аксессуары (оружие, щиты) не привязаны к скелету.
                continue;
            }
            // Щит висит на кисти и не задаёт рост или центр гнома: в rest-позе
            // он торчит вбок, и его bbox сдвинул бы всю модель относительно
            // линии удара. Поэтому в нормировку идут только части тела.
            boolean boundsContributor = !isShieldMaterial(scene,
                    mesh.mMaterialIndex());
            int vertexCount = mesh.mNumVertices();
            AIVector3D.Buffer positions = mesh.mVertices();
            AIVector3D.Buffer normals = mesh.mNormals();
            AIVector3D.Buffer uvs = mesh.mTextureCoords(0);

            float[] vertices = new float[vertexCount * 8];
            float[] weights = new float[vertexCount * MAX_WEIGHTS];
            int[] boneIds = new int[vertexCount * MAX_WEIGHTS];
            int[] filled = new int[vertexCount];

            PointerBuffer bonePointers = mesh.mBones();
            for (int boneIndex = 0; boneIndex < mesh.mNumBones(); boneIndex++) {
                AIBone bone = AIBone.create(bonePointers.get(boneIndex));
                String name = bone.mName().dataString();
                int globalBone = boneByName.computeIfAbsent(name, ignored -> {
                    Integer node = nodeByName.get(name);
                    bones.add(new BoneData(node == null ? -1 : node,
                            matrix(bone.mOffsetMatrix())));
                    return bones.size() - 1;
                });
                AIVertexWeight.Buffer boneWeights = bone.mWeights();
                for (int weightIndex = 0; weightIndex < bone.mNumWeights(); weightIndex++) {
                    AIVertexWeight weight = boneWeights.get(weightIndex);
                    int vertex = weight.mVertexId();
                    if (vertex < 0 || vertex >= vertexCount
                            || filled[vertex] >= MAX_WEIGHTS) {
                        continue;
                    }
                    int slot = filled[vertex]++;
                    int offset = vertex * MAX_WEIGHTS + slot;
                    boneIds[offset] = globalBone;
                    weights[offset] = weight.mWeight();
                }
            }
            if (bones.size() > MAX_BONES) {
                throw new IOException("Слишком много костей: " + bones.size()
                        + " (максимум " + MAX_BONES + ") в " + path);
            }

            for (int vertex = 0; vertex < vertexCount; vertex++) {
                AIVector3D position = positions.get(vertex);
                float x = position.x();
                float y = position.y();
                float z = position.z();
                int vertexOffset = vertex * 8;
                vertices[vertexOffset] = x;
                vertices[vertexOffset + 1] = y;
                vertices[vertexOffset + 2] = z;
                if (normals != null) {
                    AIVector3D normal = normals.get(vertex);
                    vertices[vertexOffset + 3] = normal.x();
                    vertices[vertexOffset + 4] = normal.y();
                    vertices[vertexOffset + 5] = normal.z();
                } else {
                    vertices[vertexOffset + 4] = 1f;
                }
                if (uvs != null) {
                    AIVector3D uv = uvs.get(vertex);
                    vertices[vertexOffset + 6] = uv.x();
                    vertices[vertexOffset + 7] = uv.y();
                }
                if (boundsContributor) {
                    minX = Math.min(minX, x);
                    minY = Math.min(minY, y);
                    minZ = Math.min(minZ, z);
                    maxX = Math.max(maxX, x);
                    maxY = Math.max(maxY, y);
                    maxZ = Math.max(maxZ, z);
                }

                normalizeWeights(weights, boneIds, vertex);
            }

            int[] indices = copyIndices(mesh);
            if (indices.length == 0) {
                continue;
            }
            TextureData texture = texture(scene, mesh.mMaterialIndex(), path);
            meshes.add(new MeshData(vertices, weights, boneIds, indices, texture));
        }
        if (meshes.isEmpty()) {
            throw new IOException("В модели нет мешей со скелетом: " + path);
        }

        Map<String, Clip> clips = new LinkedHashMap<>();
        PointerBuffer animationPointers = scene.mAnimations();
        for (int index = 0; index < scene.mNumAnimations(); index++) {
            AIAnimation animation = AIAnimation.create(animationPointers.get(index));
            Clip clip = copyClip(animation, nodeByName);
            if (clip != null) {
                clips.putIfAbsent(clip.name(), clip);
            }
        }

        // Боковой шаффл: верх тела — стойка Blocking, а ноги переступают
        // поочерёдно. Левая и правая нога разводятся в противофазе, а колено
        // поднимается на переносе — это читается как шаг, а не как «вместе-врозь».
        Clip blocking = clips.get("Blocking");
        Integer leftLeg = nodeByName.get("upperleg.l");
        Integer rightLeg = nodeByName.get("upperleg.r");
        Integer leftKnee = nodeByName.get("lowerleg.l");
        Integer rightKnee = nodeByName.get("lowerleg.r");
        if (blocking != null && leftLeg != null && rightLeg != null) {
            Clip shuffle = sideShuffle("Guard_Shuffle", blocking,
                    leftLeg, rightLeg, leftKnee, rightKnee, nodes.size());
            if (shuffle != null) {
                clips.putIfAbsent(shuffle.name(), shuffle);
            }
        }

        Matrix4f rootInverse = matrix(scene.mRootNode().mTransformation()).invert();
        return new SkinnedModelData(meshes, bones, nodes, clips, nodeByName,
                rootInverse, minY, maxY, (minX + maxX) * 0.5f, (minZ + maxZ) * 0.5f);
    }

    private static Clip sideShuffle(String name, Clip base, int leftLeg,
                                    int rightLeg, Integer leftKnee,
                                    Integer rightKnee, int nodeCount) {
        List<Channel> channels = new ArrayList<>();
        for (int node = 0; node < nodeCount; node++) {
            Channel channel = base.channel(node);
            if (channel == null) {
                continue;
            }
            if (node == leftLeg || node == rightLeg) {
                QuatKey[] rotations = shuffleRotations(channel.rotations(),
                        base.duration(), node == leftLeg ? -1f : 1f,
                        node == leftLeg ? 0f : 0.5f);
                channels.add(new Channel(node, channel.translations(),
                        rotations, channel.scales()));
            } else if (node == (leftKnee == null ? -1 : leftKnee)
                    || node == (rightKnee == null ? -1 : rightKnee)) {
                QuatKey[] rotations = shuffleKneeRotations(channel.rotations(),
                        base.duration(), node == leftKnee ? 0f : 0.5f);
                channels.add(new Channel(node, channel.translations(),
                        rotations, channel.scales()));
            } else {
                channels.add(channel);
            }
        }
        if (channels.isEmpty()) {
            return null;
        }
        return new Clip(name, Math.max(0.001f, base.duration()),
                channels.toArray(Channel[]::new));
    }

    /**
     * Ключи разведения бёдер: нога уходит в сторону и возвращается, а левая и
     * правая работают в противофазе. Поворот вокруг локальной Z двигает стопу
     * вбок, поэтому шаг остаётся боковым.
     */
    private static QuatKey[] shuffleRotations(QuatKey[] base, float duration,
                                              float side, float phaseOffset) {
        QuatKey[] rotations = new QuatKey[SHUFFLE_KEYS + 1];
        for (int index = 0; index <= SHUFFLE_KEYS; index++) {
            float time = duration * index / SHUFFLE_KEYS;
            float wave = (float) Math.cos(2d * Math.PI
                    * (index / (double) SHUFFLE_KEYS + phaseOffset));
            float spread = SHUFFLE_MAX_SPREAD * 0.5f * (1f - wave);
            Quaternionf rotation = new Quaternionf();
            sampleRotation(base, time, rotation);
            rotation.mul(new Quaternionf().rotateZ(side * spread)).normalize();
            rotations[index] = new QuatKey(time, rotation.x, rotation.y,
                    rotation.z, rotation.w);
        }
        return rotations;
    }

    /** Колено поднимается, пока нога переносится в сторону, и опускается на шаге. */
    private static QuatKey[] shuffleKneeRotations(QuatKey[] base, float duration,
                                                  float phaseOffset) {
        QuatKey[] rotations = new QuatKey[SHUFFLE_KEYS + 1];
        for (int index = 0; index <= SHUFFLE_KEYS; index++) {
            float time = duration * index / SHUFFLE_KEYS;
            float lift = (float) Math.max(0d, Math.sin(2d * Math.PI
                    * (index / (double) SHUFFLE_KEYS + phaseOffset)));
            Quaternionf rotation = new Quaternionf();
            sampleRotation(base, time, rotation);
            rotation.mul(new Quaternionf().rotateX(SHUFFLE_KNEE_BEND * lift))
                    .normalize();
            rotations[index] = new QuatKey(time, rotation.x, rotation.y,
                    rotation.z, rotation.w);
        }
        return rotations;
    }

    private static void normalizeWeights(float[] weights, int[] boneIds, int vertex) {
        int offset = vertex * MAX_WEIGHTS;
        float sum = 0f;
        for (int slot = 0; slot < MAX_WEIGHTS; slot++) {
            if (weights[offset + slot] > 0f) {
                sum += weights[offset + slot];
            }
        }
        if (sum <= 1e-6f) {
            weights[offset] = 1f;
            boneIds[offset] = 0;
            return;
        }
        float inverse = 1f / sum;
        for (int slot = 0; slot < MAX_WEIGHTS; slot++) {
            weights[offset + slot] *= inverse;
        }
    }

    private static int[] copyIndices(AIMesh mesh) {
        AIFace.Buffer faces = mesh.mFaces();
        int[] indices = new int[mesh.mNumFaces() * 3];
        int count = 0;
        for (int faceIndex = 0; faceIndex < mesh.mNumFaces(); faceIndex++) {
            AIFace face = faces.get(faceIndex);
            if (face.mNumIndices() != 3) {
                continue;
            }
            IntBuffer faceIndices = face.mIndices();
            indices[count++] = faceIndices.get(0);
            indices[count++] = faceIndices.get(1);
            indices[count++] = faceIndices.get(2);
        }
        int[] result = new int[count];
        System.arraycopy(indices, 0, result, 0, count);
        return result;
    }

    /**
     * Меш с материалом {@code shield} — аксессуар, а не часть тела. Такой щит
     * грузится и рисуется вместе с моделью, но не двигает её рост и центр:
     * в rest-позе (T-поза) он торчит вбок и иначе сдвинул бы гнома с линии
     * удара. Имя материала задаёт сборка Blender ({@code export_shield.py}).
     */
    private static boolean isShieldMaterial(AIScene scene, int materialIndex) {
        if (materialIndex < 0 || materialIndex >= scene.mNumMaterials()) {
            return false;
        }
        AIMaterial material = AIMaterial.create(
                scene.mMaterials().get(materialIndex));
        try (AIString name = AIString.calloc()) {
            int result = Assimp.aiGetMaterialString(material,
                    Assimp.AI_MATKEY_NAME, 0, 0, name);
            return result == Assimp.aiReturn_SUCCESS
                    && "shield".equals(name.dataString());
        }
    }

    private static TextureData texture(AIScene scene, int materialIndex, Path modelPath) {
        if (materialIndex < 0 || materialIndex >= scene.mNumMaterials()) {
            return null;
        }
        AIMaterial material = AIMaterial.create(scene.mMaterials().get(materialIndex));
        try (AIString texturePath = AIString.calloc()) {
            int result = Assimp.aiGetMaterialTexture(material,
                    Assimp.aiTextureType_DIFFUSE, 0, texturePath,
                    new int[1], new int[1], new float[1],
                    new int[1], new int[1], new int[1]);
            if (result != Assimp.aiReturn_SUCCESS || texturePath.length() == 0) {
                return null;
            }
            String name = texturePath.dataString();
            if (name.startsWith("*")) {
                int textureIndex = Integer.parseInt(name.substring(1));
                if (textureIndex < 0 || textureIndex >= scene.mNumTextures()) {
                    return null;
                }
                AITexture texture = AITexture.create(
                        scene.mTextures().get(textureIndex));
                return embeddedTexture(texture, textureIndex);
            }
            Path resolved = modelPath.toAbsolutePath().getParent().resolve(name);
            return new TextureData(resolved.toString(), null, resolved, 0, 0, null);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static TextureData embeddedTexture(AITexture texture, int index) {
        if (texture.mHeight() == 0) {
            ByteBuffer compressed = texture.pcDataCompressed();
            byte[] bytes = new byte[compressed.remaining()];
            compressed.duplicate().get(bytes);
            return new TextureData("embedded:" + index, bytes, null, 0, 0, null);
        }
        int width = texture.mWidth();
        int height = texture.mHeight();
        int[] pixels = new int[width * height];
        AITexel.Buffer texels = texture.pcData();
        for (int pixel = 0; pixel < pixels.length; pixel++) {
            AITexel texel = texels.get(pixel);
            pixels[pixel] = (texel.a() & 0xFF) << 24
                    | (texel.r() & 0xFF) << 16
                    | (texel.g() & 0xFF) << 8
                    | (texel.b() & 0xFF);
        }
        return new TextureData("embedded:" + index, null, null, width, height, pixels);
    }

    private static Clip copyClip(AIAnimation animation, Map<String, Integer> nodeByName) {
        if (animation.mNumChannels() == 0) {
            return null;
        }
        double ticks = animation.mTicksPerSecond();
        if (ticks <= 0d) {
            ticks = DEFAULT_TICKS_PER_SECOND;
        }
        double duration = animation.mDuration() / ticks;
        List<Channel> channels = new ArrayList<>();
        PointerBuffer channelPointers = animation.mChannels();
        for (int index = 0; index < animation.mNumChannels(); index++) {
            AINodeAnim channel = AINodeAnim.create(channelPointers.get(index));
            Integer node = nodeByName.get(channel.mNodeName().dataString());
            if (node == null) {
                continue;
            }
            VectorKey[] translations = copyVectorKeys(channel.mPositionKeys(), ticks);
            QuatKey[] rotations = copyQuatKeys(channel.mRotationKeys(), ticks);
            VectorKey[] scales = copyVectorKeys(channel.mScalingKeys(), ticks);
            if (translations.length == 0 && rotations.length == 0 && scales.length == 0) {
                continue;
            }
            channels.add(new Channel(node, translations, rotations, scales));
        }
        if (channels.isEmpty()) {
            return null;
        }
        String name = animation.mName().dataString();
        return new Clip(name.isBlank() ? "clip" : name,
                (float) Math.max(0.001d, duration), channels.toArray(Channel[]::new));
    }

    private static VectorKey[] copyVectorKeys(AIVectorKey.Buffer keys, double ticks) {
        if (keys == null) {
            return new VectorKey[0];
        }
        VectorKey[] result = new VectorKey[keys.remaining()];
        for (int index = 0; index < result.length; index++) {
            AIVectorKey key = keys.get(index);
            AIVector3D value = key.mValue();
            result[index] = new VectorKey((float) (key.mTime() / ticks),
                    value.x(), value.y(), value.z());
        }
        return result;
    }

    private static QuatKey[] copyQuatKeys(AIQuatKey.Buffer keys, double ticks) {
        if (keys == null) {
            return new QuatKey[0];
        }
        QuatKey[] result = new QuatKey[keys.remaining()];
        for (int index = 0; index < result.length; index++) {
            AIQuatKey key = keys.get(index);
            result[index] = new QuatKey((float) (key.mTime() / ticks),
                    key.mValue().x(), key.mValue().y(), key.mValue().z(),
                    key.mValue().w());
        }
        return result;
    }

    private static int addNode(AINode node, int parent, List<NodeData> nodes,
                               Map<String, Integer> nodeByName) {
        int index = nodes.size();
        Matrix4f localMatrix = matrix(node.mTransformation());
        Vector3f translation = localMatrix.getTranslation(new Vector3f());
        Quaternionf rotation = localMatrix.getUnnormalizedRotation(new Quaternionf());
        Vector3f scale = localMatrix.getScale(new Vector3f());
        String name = node.mName().dataString();
        nodes.add(new NodeData(parent, translation, rotation, scale));
        nodeByName.putIfAbsent(name, index);
        PointerBuffer children = node.mChildren();
        for (int child = 0; child < node.mNumChildren(); child++) {
            addNode(AINode.create(children.get(child)), index, nodes, nodeByName);
        }
        return index;
    }

    private static Matrix4f matrix(AIMatrix4x4 source) {
        return new Matrix4f(
                source.a1(), source.b1(), source.c1(), source.d1(),
                source.a2(), source.b2(), source.c2(), source.d2(),
                source.a3(), source.b3(), source.c3(), source.d3(),
                source.a4(), source.b4(), source.c4(), source.d4());
    }

    List<MeshData> meshes() {
        return meshes;
    }

    int boneCount() {
        return bones.size();
    }

    Set<String> clipNames() {
        return clips.keySet();
    }

    /** Имена костей скелета: проверка, что модель использует тот же риг. */
    Set<String> boneNames() {
        Set<Integer> boneNodes = new java.util.HashSet<>();
        for (BoneData bone : bones) {
            boneNodes.add(bone.node());
        }
        Set<String> names = new java.util.HashSet<>();
        for (Map.Entry<String, Integer> entry : nodeByName.entrySet()) {
            if (boneNodes.contains(entry.getValue())) {
                names.add(entry.getKey());
            }
        }
        return names;
    }

    Clip clip(String name) {
        return name == null ? null : clips.get(name);
    }

    Integer nodeIndex(String name) {
        return name == null ? null : nodeByName.get(name);
    }

    Clip firstClip() {
        return clips.isEmpty() ? null : clips.values().iterator().next();
    }

    float height() {
        return maxY - minY;
    }

    float minY() {
        return minY;
    }

    float centerX() {
        return centerX;
    }

    float centerZ() {
        return centerZ;
    }

    /**
     * Считает матрицы костей на момент {@code timeSeconds} и складывает их в
     * {@code out} (по 16 float на кость, column-major). {@code out} должен быть
     * не короче {@code boneCount() * 16}.
     */
    void evaluate(Clip clip, double timeSeconds, float[] out) {
        evaluate(clip, timeSeconds, null, 0f, 0f, out);
    }

    private void evaluate(Clip clip, double timeSeconds, String turnBone,
                          float turnYaw, float turnPitch, float[] out) {
        float time = clip == null ? 0f : (float) (timeSeconds % clip.duration());
        for (int index = 0; index < nodes.size(); index++) {
            NodeData node = nodes.get(index);
            Vector3f translation = new Vector3f(node.translation());
            Quaternionf rotation = new Quaternionf(node.rotation());
            Vector3f scale = new Vector3f(node.scale());
            if (clip != null) {
                Channel channel = clip.channel(index);
                if (channel != null) {
                    sampleVector(channel.translations(), time, translation);
                    sampleRotation(channel.rotations(), time, rotation);
                    sampleVector(channel.scales(), time, scale);
                }
            }
            local[index].translationRotateScale(translation, rotation, scale);
        }
        finish(out, turnNode(turnBone), turnYaw, turnPitch);
    }

    /**
     * Смешивает две позы по узлам: {@code blend=0} — first, {@code blend=1} —
     * second. Нужен для кросс-фейда стойка↔шаг и удара, без резкой смены клипа.
     */
    void evaluateBlend(Clip first, double firstTime, Clip second, double secondTime,
                       float blend, float[] out) {
        evaluateBlend(first, firstTime, second, secondTime, blend,
                null, 0f, 0f, out);
    }

    /**
     * То же смешивание, но после него выбранная кость ({@code turnBone})
     * и её потомки дополнительно поворачиваются вокруг сустава в мировых осях
     * модели: {@code turnYaw} вокруг вертикали, {@code turnPitch} — наклон
     * вперёд (вниз). Нужно для следящей за мячом головы мага.
     */
    void evaluateBlend(Clip first, double firstTime, Clip second, double secondTime,
                       float blend, String turnBone, float turnYaw, float turnPitch,
                       float[] out) {
        if (first == null) {
            evaluate(second, secondTime, turnBone, turnYaw, turnPitch, out);
            return;
        }
        if (second == null || blend <= 0f) {
            evaluate(first, firstTime, turnBone, turnYaw, turnPitch, out);
            return;
        }
        if (blend >= 1f) {
            evaluate(second, secondTime, turnBone, turnYaw, turnPitch, out);
            return;
        }
        float f = blend;
        float tFirst = (float) (firstTime % first.duration());
        float tSecond = (float) (secondTime % second.duration());
        for (int index = 0; index < nodes.size(); index++) {
            NodeData node = nodes.get(index);
            Vector3f firstTranslation = new Vector3f(node.translation());
            Quaternionf firstRotation = new Quaternionf(node.rotation());
            Vector3f firstScale = new Vector3f(node.scale());
            Channel firstChannel = first.channel(index);
            if (firstChannel != null) {
                sampleVector(firstChannel.translations(), tFirst, firstTranslation);
                sampleRotation(firstChannel.rotations(), tFirst, firstRotation);
                sampleVector(firstChannel.scales(), tFirst, firstScale);
            }
            Vector3f secondTranslation = new Vector3f(node.translation());
            Quaternionf secondRotation = new Quaternionf(node.rotation());
            Vector3f secondScale = new Vector3f(node.scale());
            Channel secondChannel = second.channel(index);
            if (secondChannel != null) {
                sampleVector(secondChannel.translations(), tSecond, secondTranslation);
                sampleRotation(secondChannel.rotations(), tSecond, secondRotation);
                sampleVector(secondChannel.scales(), tSecond, secondScale);
            }
            firstTranslation.lerp(secondTranslation, f);
            firstRotation.slerp(secondRotation, f).normalize();
            firstScale.lerp(secondScale, f);
            local[index].translationRotateScale(firstTranslation, firstRotation, firstScale);
        }
        finish(out, turnNode(turnBone), turnYaw, turnPitch);
    }

    /**
     * Рассчитывает положение rest-точки модели (координаты glTF, метры) после
     * скиннинга в позе клипа. Веса берутся у ближайшей вершины меша, поэтому
     * точка движется вместе с видимой поверхностью. Повторные запросы одной и
     * той же точки используют кэш привязки.
     */
    boolean surfacePoint(Clip first, double firstTime, Clip second,
                         double secondTime, float blend,
                         float x, float y, float z, Vector3f out) {
        return surfacePoint(first, firstTime, second, secondTime, blend,
                null, 0f, 0f, x, y, z, out);
    }

    /** То же с дополнительным поворотом кости {@code turnBone}. */
    boolean surfacePoint(Clip first, double firstTime, Clip second,
                         double secondTime, float blend,
                         String turnBone, float turnYaw, float turnPitch,
                         float x, float y, float z, Vector3f out) {
        String key = Math.round(x * ANCHOR_SCALE) + ":"
                + Math.round(y * ANCHOR_SCALE) + ":"
                + Math.round(z * ANCHOR_SCALE);
        SurfaceAnchor anchor = surfaceAnchors.get(key);
        if (anchor == null) {
            anchor = nearestAnchor(x, y, z);
            if (anchor == null) {
                return false;
            }
            surfaceAnchors.put(key, anchor);
        }
        evaluateBlend(first, firstTime, second, secondTime, blend,
                turnBone, turnYaw, turnPitch, queryScratch);
        out.set(0f, 0f, 0f);
        Vector3f point = new Vector3f(x, y, z);
        Vector3f skinned = new Vector3f();
        for (int slot = 0; slot < MAX_WEIGHTS; slot++) {
            float weight = anchor.weights()[slot];
            if (weight <= 0f) {
                continue;
            }
            boneMatrices[anchor.boneIds()[slot]].transformPosition(point, skinned);
            out.add(skinned.x * weight, skinned.y * weight, skinned.z * weight);
        }
        return true;
    }

    private SurfaceAnchor nearestAnchor(float x, float y, float z) {
        float best = Float.POSITIVE_INFINITY;
        int[] bestIds = null;
        float[] bestWeights = null;
        for (MeshData mesh : meshes) {
            float[] vertices = mesh.vertices();
            float[] weights = mesh.weights();
            int[] boneIds = mesh.boneIds();
            int count = vertices.length / 8;
            for (int vertex = 0; vertex < count; vertex++) {
                float dx = vertices[vertex * 8] - x;
                float dy = vertices[vertex * 8 + 1] - y;
                float dz = vertices[vertex * 8 + 2] - z;
                float distance = dx * dx + dy * dy + dz * dz;
                if (distance < best) {
                    best = distance;
                    int offset = vertex * MAX_WEIGHTS;
                    bestIds = new int[MAX_WEIGHTS];
                    bestWeights = new float[MAX_WEIGHTS];
                    for (int slot = 0; slot < MAX_WEIGHTS; slot++) {
                        bestIds[slot] = boneIds[offset + slot];
                        bestWeights[slot] = weights[offset + slot];
                    }
                }
            }
        }
        return bestIds == null ? null : new SurfaceAnchor(bestIds, bestWeights);
    }

    private void finish(float[] out) {
        finish(out, -1, 0f, 0f);
    }

    private int turnNode(String turnBone) {
        if (turnBone == null) {
            return -1;
        }
        Integer node = nodeByName.get(turnBone);
        return node == null ? -1 : node;
    }

    private void finish(float[] out, int turnNode, float turnYaw, float turnPitch) {
        for (int index = 0; index < nodes.size(); index++) {
            int parent = nodes.get(index).parent();
            if (parent < 0) {
                global[index].set(local[index]);
            } else {
                global[index].set(global[parent]).mul(local[index]);
            }
        }
        if (turnNode >= 0 && (turnYaw != 0f || turnPitch != 0f)) {
            // Поворот вокруг сустава выбранной кости в мировых осях модели:
            // вершины, привязанные к голове, поворачиваются вместе с ней.
            Vector3f pivot = global[turnNode].getTranslation(new Vector3f());
            Matrix4f rotation = new Matrix4f()
                    .translation(pivot)
                    .rotateY(turnYaw)
                    .rotateX(turnPitch)
                    .translate(-pivot.x, -pivot.y, -pivot.z);
            Matrix4f current = new Matrix4f();
            for (int index = 0; index < nodes.size(); index++) {
                if (!isDescendant(index, turnNode)) {
                    continue;
                }
                current.set(global[index]);
                global[index].set(rotation).mul(current);
            }
        }
        for (int bone = 0; bone < bones.size(); bone++) {
            BoneData data = bones.get(bone);
            if (data.node() < 0) {
                boneMatrices[bone].identity();
            } else {
                boneMatrices[bone].set(rootInverse)
                        .mul(global[data.node()])
                        .mul(data.offset());
            }
            boneMatrices[bone].get(out, bone * 16);
        }
    }

    private boolean isDescendant(int index, int ancestor) {
        int current = index;
        while (current >= 0) {
            if (current == ancestor) {
                return true;
            }
            current = nodes.get(current).parent();
        }
        return false;
    }

    private static void sampleVector(VectorKey[] keys, float time, Vector3f out) {
        if (keys.length == 0) {
            return;
        }
        if (time <= keys[0].time()) {
            out.set(keys[0].x(), keys[0].y(), keys[0].z());
            return;
        }
        int last = keys.length - 1;
        if (time >= keys[last].time()) {
            out.set(keys[last].x(), keys[last].y(), keys[last].z());
            return;
        }
        int low = 0;
        int high = last;
        while (high - low > 1) {
            int middle = (low + high) >>> 1;
            if (keys[middle].time() <= time) {
                low = middle;
            } else {
                high = middle;
            }
        }
        VectorKey from = keys[low];
        VectorKey to = keys[high];
        float span = to.time() - from.time();
        float alpha = span <= 0f ? 0f : (time - from.time()) / span;
        out.set(from.x() + (to.x() - from.x()) * alpha,
                from.y() + (to.y() - from.y()) * alpha,
                from.z() + (to.z() - from.z()) * alpha);
    }

    private static void sampleRotation(QuatKey[] keys, float time, Quaternionf out) {
        if (keys.length == 0) {
            return;
        }
        if (time <= keys[0].time()) {
            out.set(keys[0].x(), keys[0].y(), keys[0].z(), keys[0].w()).normalize();
            return;
        }
        int last = keys.length - 1;
        if (time >= keys[last].time()) {
            out.set(keys[last].x(), keys[last].y(), keys[last].z(),
                    keys[last].w()).normalize();
            return;
        }
        int low = 0;
        int high = last;
        while (high - low > 1) {
            int middle = (low + high) >>> 1;
            if (keys[middle].time() <= time) {
                low = middle;
            } else {
                high = middle;
            }
        }
        QuatKey from = keys[low];
        QuatKey to = keys[high];
        float span = to.time() - from.time();
        float alpha = span <= 0f ? 0f : (time - from.time()) / span;
        out.set(from.x(), from.y(), from.z(), from.w())
                .slerp(new Quaternionf(to.x(), to.y(), to.z(), to.w()), alpha)
                .normalize();
    }

    record MeshData(float[] vertices, float[] weights, int[] boneIds, int[] indices,
                    TextureData texture) {
    }

    record TextureData(String id, byte[] encoded, Path path, int width, int height,
                       int[] pixels) {
    }

    record BoneData(int node, Matrix4f offset) {
    }

    /** Кости и веса ближайшей вершины: ими скиннится произвольная rest-точка. */
    private record SurfaceAnchor(int[] boneIds, float[] weights) {
    }

    record NodeData(int parent, Vector3f translation,
                    Quaternionf rotation, Vector3f scale) {
    }

    record VectorKey(float time, float x, float y, float z) {
    }

    record QuatKey(float time, float x, float y, float z, float w) {
    }

    record Channel(int node, VectorKey[] translations, QuatKey[] rotations,
                   VectorKey[] scales) {
    }

    static final class Clip {
        private final String name;
        private final float duration;
        private final Map<Integer, Channel> byNode = new HashMap<>();

        Clip(String name, float duration, Channel[] channels) {
            this.name = name;
            this.duration = duration;
            for (Channel channel : channels) {
                byNode.put(channel.node(), channel);
            }
        }

        String name() {
            return name;
        }

        float duration() {
            return duration;
        }

        Channel channel(int node) {
            return byNode.get(node);
        }
    }
}
