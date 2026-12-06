// Конвертер CC0-моделей Poly Haven (glTF 2.0) в компактный формат движка.
//
// Формат .mesh (little-endian):
//   "MESH" (5 байт), uint8 версия = 1
//   uint32 vertexCount, uint32 indexCount
//   6 * float32 bounds (minX,minY,minZ,maxX,maxY,maxZ)
//   vertexCount * (float32 x,y,z, nx,ny,nz, u,v)
//   indexCount * uint32
//   uint32 textureNameLength, UTF-8 имя текстуры рядом с .mesh
//
// Модель центрируется по X/Z, ставится на Y=0 и нормируется по высоте в 1.0.
// Наборы Poly Haven иногда содержат несколько предметов в одной сцене; их можно
// разделить, передав имя узла и/или имя материала.
// Использование: node tools/gltf-to-mesh.mjs model.gltf out.mesh
//                [grid] [texture.jpg] [nodeName] [materialName]

import fs from 'node:fs';
import path from 'node:path';

const [, , gltfPath, outPath, gridArg, textureNameArg,
  nodeNameArg, materialNameArg] = process.argv;
if (!gltfPath || !outPath) {
  console.error('usage: node tools/gltf-to-mesh.mjs model.gltf out.mesh'
    + ' [grid] [texture.jpg] [nodeName] [materialName]');
  process.exit(2);
}
const baseDir = path.dirname(gltfPath);
const gltf = JSON.parse(fs.readFileSync(gltfPath, 'utf8'));
const buffers = (gltf.buffers ?? []).map((buffer) => {
  if (buffer.uri?.startsWith('data:')) {
    const comma = buffer.uri.indexOf(',');
    return Buffer.from(buffer.uri.slice(comma + 1), 'base64');
  }
  return fs.readFileSync(path.join(baseDir, buffer.uri));
});

const COMPONENTS = { SCALAR: 1, VEC2: 2, VEC3: 3, VEC4: 4, MAT4: 16 };
const BYTES = { 5120: 1, 5121: 1, 5122: 2, 5123: 2, 5125: 4, 5126: 4 };
const READERS = {
  5120: (buffer, offset) => buffer.readInt8(offset),
  5121: (buffer, offset) => buffer.readUInt8(offset),
  5122: (buffer, offset) => buffer.readInt16LE(offset),
  5123: (buffer, offset) => buffer.readUInt16LE(offset),
  5125: (buffer, offset) => buffer.readUInt32LE(offset),
  5126: (buffer, offset) => buffer.readFloatLE(offset),
};

function accessor(index) {
  const source = gltf.accessors[index];
  const view = gltf.bufferViews[source.bufferView];
  const buffer = buffers[view.buffer];
  const components = COMPONENTS[source.type];
  const bytes = BYTES[source.componentType];
  const start = (view.byteOffset ?? 0) + (source.byteOffset ?? 0);
  const stride = view.byteStride ?? components * bytes;
  const read = READERS[source.componentType];
  const values = new Array(source.count * components);
  for (let i = 0; i < source.count; i++) {
    for (let c = 0; c < components; c++) {
      values[i * components + c] = read(buffer, start + i * stride + c * bytes);
    }
  }
  return { components, values };
}

function multiply(a, b) {
  const out = new Array(16).fill(0);
  for (let column = 0; column < 4; column++) {
    for (let row = 0; row < 4; row++) {
      let sum = 0;
      for (let k = 0; k < 4; k++) {
        sum += a[k * 4 + row] * b[column * 4 + k];
      }
      out[column * 4 + row] = sum;
    }
  }
  return out;
}

function quaternionMatrix(q) {
  const [x, y, z, w] = q;
  return [
    1 - 2 * (y * y + z * z), 2 * (x * y + z * w), 2 * (x * z - y * w), 0,
    2 * (x * y - z * w), 1 - 2 * (x * x + z * z), 2 * (y * z + x * w), 0,
    2 * (x * z + y * w), 2 * (y * z - x * w), 1 - 2 * (x * x + y * y), 0,
    0, 0, 0, 1,
  ];
}

function localMatrix(node) {
  if (node.matrix) {
    return node.matrix;
  }
  const t = node.translation ?? [0, 0, 0];
  const r = node.rotation ?? [0, 0, 0, 1];
  const s = node.scale ?? [1, 1, 1];
  const m = quaternionMatrix(r);
  m[0] *= s[0]; m[1] *= s[0]; m[2] *= s[0];
  m[4] *= s[1]; m[5] *= s[1]; m[6] *= s[1];
  m[8] *= s[2]; m[9] *= s[2]; m[10] *= s[2];
  m[12] = t[0]; m[13] = t[1]; m[14] = t[2];
  return m;
}

function transformPoint(m, x, y, z) {
  return [
    m[0] * x + m[4] * y + m[8] * z + m[12],
    m[1] * x + m[5] * y + m[9] * z + m[13],
    m[2] * x + m[6] * y + m[10] * z + m[14],
  ];
}

function transformDirection(m, x, y, z) {
  const nx = m[0] * x + m[4] * y + m[8] * z;
  const ny = m[1] * x + m[5] * y + m[9] * z;
  const nz = m[2] * x + m[6] * y + m[10] * z;
  const length = Math.hypot(nx, ny, nz) || 1;
  return [nx / length, ny / length, nz / length];
}

const positions = [];
const normals = [];
const uvs = [];
const indices = [];
const identity = [1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1];

function addNode(index, parentMatrix) {
  const node = gltf.nodes[index];
  const world = multiply(parentMatrix, localMatrix(node));
  // Узлы Poly Haven плоские: предметы лежат отдельными узлами сцены.
  const selectedNode = nodeNameArg === undefined || node.name === nodeNameArg;
  if (selectedNode && node.mesh !== undefined) {
    for (const primitive of gltf.meshes[node.mesh].primitives) {
      const material = gltf.materials?.[primitive.material];
      if (materialNameArg !== undefined && material?.name !== materialNameArg) {
        continue;
      }
      const attributes = primitive.attributes;
      const pos = accessor(attributes.POSITION);
      const normal = attributes.NORMAL !== undefined ? accessor(attributes.NORMAL) : null;
      const uv = attributes.TEXCOORD_0 !== undefined ? accessor(attributes.TEXCOORD_0) : null;
      const base = positions.length / 3;
      for (let i = 0; i < pos.values.length / 3; i++) {
        const x = pos.values[i * 3];
        const y = pos.values[i * 3 + 1];
        const z = pos.values[i * 3 + 2];
        positions.push(...transformPoint(world, x, y, z));
        if (normal) {
          normals.push(...transformDirection(world,
            normal.values[i * 3], normal.values[i * 3 + 1], normal.values[i * 3 + 2]));
        } else {
          normals.push(0, 1, 0);
        }
        if (uv) {
          uvs.push(uv.values[i * 2], uv.values[i * 2 + 1]);
        } else {
          uvs.push(0, 0);
        }
      }
      if (primitive.indices !== undefined) {
        const source = accessor(primitive.indices);
        for (const value of source.values) {
          indices.push(base + value);
        }
      } else {
        for (let i = 0; i < pos.values.length / 3; i++) {
          indices.push(base + i);
        }
      }
    }
  }
  for (const child of node.children ?? []) {
    addNode(child, world);
  }
}

const roots = gltf.scenes?.[gltf.scene ?? 0]?.nodes
  ?? gltf.nodes.map((_, index) => index).filter((index) => !gltf.nodes.some(
    (node) => (node.children ?? []).includes(index)));
for (const root of roots) {
  addNode(root, identity);
}
if (positions.length === 0) {
  console.error('фильтр не выбрал ни одного треугольника: проверьте nodeName/materialName');
  process.exit(1);
}

// Нормализация: центр по X/Z, пол на Y=0, высота ровно 1.
let minX = Infinity, minY = Infinity, minZ = Infinity;
let maxX = -Infinity, maxY = -Infinity, maxZ = -Infinity;
for (let i = 0; i < positions.length; i += 3) {
  minX = Math.min(minX, positions[i]);
  minY = Math.min(minY, positions[i + 1]);
  minZ = Math.min(minZ, positions[i + 2]);
  maxX = Math.max(maxX, positions[i]);
  maxY = Math.max(maxY, positions[i + 1]);
  maxZ = Math.max(maxZ, positions[i + 2]);
}
const height = maxY - minY || 1;
const scale = 1 / height;
const centerX = (minX + maxX) / 2;
const centerZ = (minZ + maxZ) / 2;
for (let i = 0; i < positions.length; i += 3) {
  positions[i] = (positions[i] - centerX) * scale;
  positions[i + 1] = (positions[i + 1] - minY) * scale;
  positions[i + 2] = (positions[i + 2] - centerZ) * scale;
}

// Необязательная децимация кластеризацией вершин: нужна тяжёлым моделям
// (канделябр — 113k вершин, 212k треугольников).
const grid = Number.parseInt(gridArg ?? '0', 10);
if (grid > 0) {
  const cells = new Map();
  const remap = new Int32Array(positions.length / 3);
  const sums = [];
  let clusterCount = 0;
  for (let i = 0; i < positions.length; i += 3) {
    const cx = Math.min(grid - 1, Math.max(0, Math.floor(positions[i] * grid)));
    const cy = Math.min(grid - 1, Math.max(0, Math.floor(positions[i + 1] * grid)));
    const cz = Math.min(grid - 1, Math.max(0, Math.floor(positions[i + 2] * grid)));
    const key = `${cx},${cy},${cz}`;
    let target = cells.get(key);
    if (target === undefined) {
      target = clusterCount++;
      cells.set(key, target);
      sums.push({ count: 0, p: [0, 0, 0], n: [0, 0, 0], uv: [0, 0] });
    }
    remap[i / 3] = target;
    const sum = sums[target];
    sum.count++;
    for (let axis = 0; axis < 3; axis++) {
      sum.p[axis] += positions[i + axis];
      sum.n[axis] += normals[i + axis];
    }
    sum.uv[0] += uvs[(i / 3) * 2];
    sum.uv[1] += uvs[(i / 3) * 2 + 1];
  }
  const clusteredPositions = [];
  const clusteredNormals = [];
  const clusteredUvs = [];
  for (const sum of sums) {
    const inverse = 1 / sum.count;
    clusteredPositions.push(...sum.p.map((value) => value * inverse));
    const length = Math.hypot(...sum.n) || 1;
    clusteredNormals.push(...sum.n.map((value) => value / length));
    clusteredUvs.push(sum.uv[0] * inverse, sum.uv[1] * inverse);
  }
  const clusteredIndices = [];
  for (let i = 0; i < indices.length; i += 3) {
    const a = remap[indices[i]];
    const b = remap[indices[i + 1]];
    const c = remap[indices[i + 2]];
    if (a !== b && b !== c && a !== c) {
      clusteredIndices.push(a, b, c);
    }
  }
  positions.length = 0;
  normals.length = 0;
  uvs.length = 0;
  indices.length = 0;
  positions.push(...clusteredPositions);
  normals.push(...clusteredNormals);
  uvs.push(...clusteredUvs);
  indices.push(...clusteredIndices);
}

const vertexCount = positions.length / 3;
const indexCount = indices.length;
const textureName = textureNameArg ?? '';
const texture = Buffer.from(textureName, 'utf8');

let minX2 = Infinity, minY2 = Infinity, minZ2 = Infinity;
let maxX2 = -Infinity, maxY2 = -Infinity, maxZ2 = -Infinity;
for (let i = 0; i < positions.length; i += 3) {
  minX2 = Math.min(minX2, positions[i]);
  minY2 = Math.min(minY2, positions[i + 1]);
  minZ2 = Math.min(minZ2, positions[i + 2]);
  maxX2 = Math.max(maxX2, positions[i]);
  maxY2 = Math.max(maxY2, positions[i + 1]);
  maxZ2 = Math.max(maxZ2, positions[i + 2]);
}

// Заголовок: "MESH", версия, счётчики и границы — ровно 40 байт.
const header = Buffer.alloc(40);
header.write('MESH', 0, 'ascii');
header.writeUInt32LE(1, 4);
header.writeUInt32LE(vertexCount, 8);
header.writeUInt32LE(indexCount, 12);
header.writeFloatLE(minX2, 16);
header.writeFloatLE(minY2, 20);
header.writeFloatLE(minZ2, 24);
header.writeFloatLE(maxX2, 28);
header.writeFloatLE(maxY2, 32);
header.writeFloatLE(maxZ2, 36);

const vertexBuffer = Buffer.alloc(vertexCount * 8 * 4);
let offset = 0;
for (let i = 0; i < vertexCount; i++) {
  for (let axis = 0; axis < 3; axis++) {
    vertexBuffer.writeFloatLE(positions[i * 3 + axis], offset);
    offset += 4;
  }
  for (let axis = 0; axis < 3; axis++) {
    vertexBuffer.writeFloatLE(normals[i * 3 + axis], offset);
    offset += 4;
  }
  vertexBuffer.writeFloatLE(uvs[i * 2], offset);
  offset += 4;
  vertexBuffer.writeFloatLE(uvs[i * 2 + 1], offset);
  offset += 4;
}
const indexBuffer = Buffer.alloc(indexCount * 4);
for (let i = 0; i < indexCount; i++) {
  indexBuffer.writeUInt32LE(indices[i], i * 4);
}
const textureLength = Buffer.alloc(4);
textureLength.writeUInt32LE(texture.length, 0);

fs.mkdirSync(path.dirname(outPath), { recursive: true });
fs.writeFileSync(outPath, Buffer.concat([
  header, vertexBuffer, indexBuffer, textureLength, texture,
]));
console.log(`${outPath}: ${vertexCount} vertices, ${indexCount / 3} triangles`);
