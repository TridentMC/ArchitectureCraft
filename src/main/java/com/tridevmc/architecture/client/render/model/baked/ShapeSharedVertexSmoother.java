package com.tridevmc.architecture.client.render.model.baked;

import com.google.common.collect.ImmutableList;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.neoforged.neoforge.client.model.quad.BakedNormals;
import org.joml.Vector3fc;

import java.util.Arrays;

// Averages desired vertex colors across coincident corners of quads that share an authored face or smooth normal.
final class ShapeSharedVertexSmoother {
    private static final long EMPTY_POSITION_KEY = Long.MIN_VALUE;
    private static final float MATCHING_NORMAL_DOT = 0.9999F;
    private static final int NORMAL_TABLE_MIN_SIZE = 8;

    private final int[] directionFirst = new int[6];
    private long[] positionKeys = new long[0];
    private int[] positionHeads = new int[0];
    private int[] positionNext = new int[0];
    private int[] clusterVertices = new int[0];
    private int[] clusterParents = new int[0];
    private int[] normalKeys = new int[0];
    private int[] normalValues = new int[0];
    private int[] normalStamps = new int[0];
    private byte[] normalShareable = new byte[0];
    private int[] uniqueNormalKeys = new int[0];
    private int[] uniqueNormalValues = new int[0];
    private int stamp = 0;

    void smooth(ImmutableList<BakedQuad> allQuads, float[] desiredRgb, int[] packedNormals) {
        int quadCount = allQuads.size();
        int vertices = quadCount * 4;
        if (vertices == 0) {
            return;
        }
        // Retained scratch arrays may be larger than this block needs; use only a table sized for its vertices.
        int tableLength = tableSizeFor(vertices);
        this.ensureCapacity(vertices, tableLength);
        long[] keys = this.positionKeys;
        int[] heads = this.positionHeads;
        int[] next = this.positionNext;
        int mask = tableLength - 1;
        Arrays.fill(keys, 0, tableLength, EMPTY_POSITION_KEY);
        for (int qi = 0; qi < quadCount; qi++) {
            BakedQuad quad = allQuads.get(qi);
            long key0 = positionKey(quad.position(0));
            long key1 = positionKey(quad.position(1));
            long key2 = positionKey(quad.position(2));
            long key3 = positionKey(quad.position(3));
            int base = qi * 4;
            insertVertex(keys, heads, next, mask, base, key0);
            // Triangle expansion repeats the first corner; keep each coincident corner in a quad only once.
            if (key1 != key0) {
                insertVertex(keys, heads, next, mask, base + 1, key1);
            }
            if (key2 != key0 && key2 != key1) {
                insertVertex(keys, heads, next, mask, base + 2, key2);
            }
            if (key3 != key0 && key3 != key1 && key3 != key2) {
                insertVertex(keys, heads, next, mask, base + 3, key3);
            }
        }

        int[] verticesAtPosition = this.clusterVertices;
        int[] parents = this.clusterParents;
        int[] dirFirst = this.directionFirst;
        int[] normKeys = this.normalKeys;
        int[] normValues = this.normalValues;
        int[] normStamps = this.normalStamps;
        byte[] shareable = this.normalShareable;
        int[] uniqueKeys = this.uniqueNormalKeys;
        int[] uniqueValues = this.uniqueNormalValues;
        int normalMask = tableLength - 1;
        for (int bucket = 0; bucket < tableLength; bucket++) {
            if (keys[bucket] == EMPTY_POSITION_KEY) {
                continue;
            }
            int count = 0;
            for (int vi = heads[bucket]; vi != -1; vi = next[vi]) {
                verticesAtPosition[count++] = vi;
            }
            if (count < 2) {
                continue;
            }
            for (int i = 0; i < count; i++) {
                parents[i] = i;
            }
            Arrays.fill(dirFirst, -1);
            int uniqueNormalCount = 0;
            int currentStamp = nextStamp();
            for (int i = 0; i < count; i++) {
                int vi = verticesAtPosition[i];
                int direction = allQuads.get(vi >> 2).direction().ordinal();
                if (dirFirst[direction] >= 0) {
                    union(parents, i, dirFirst[direction]);
                } else {
                    dirFirst[direction] = i;
                }

                int normal = packedNormals[vi];
                int slot = mixNormal(normal) & normalMask;
                while (normStamps[slot] == currentStamp && normKeys[slot] != normal) {
                    slot = (slot + 1) & normalMask;
                }
                if (normStamps[slot] == currentStamp) {
                    if (shareable[slot] != 0) {
                        union(parents, i, normValues[slot]);
                    }
                } else {
                    normStamps[slot] = currentStamp;
                    normKeys[slot] = normal;
                    normValues[slot] = i;
                    shareable[slot] = (byte) (normalMatchesItself(normal) ? 1 : 0);
                    uniqueKeys[uniqueNormalCount] = normal;
                    uniqueValues[uniqueNormalCount] = i;
                    uniqueNormalCount++;
                }
            }
            // Exact normal buckets cover almost all smooth seams; only distinct normals need a dot check.
            for (int i = 0; i < uniqueNormalCount; i++) {
                int normalA = uniqueKeys[i];
                if (BakedNormals.isUnspecified(normalA)) {
                    continue;
                }
                float ax = BakedNormals.unpackX(normalA);
                float ay = BakedNormals.unpackY(normalA);
                float az = BakedNormals.unpackZ(normalA);
                for (int j = i + 1; j < uniqueNormalCount; j++) {
                    int normalB = uniqueKeys[j];
                    if (BakedNormals.isUnspecified(normalB)) {
                        continue;
                    }
                    float dot = ax * BakedNormals.unpackX(normalB)
                            + ay * BakedNormals.unpackY(normalB)
                            + az * BakedNormals.unpackZ(normalB);
                    if (dot > MATCHING_NORMAL_DOT) {
                        union(parents, uniqueValues[i], uniqueValues[j]);
                    }
                }
            }
            averageClusters(desiredRgb, verticesAtPosition, parents, count);
        }
    }

    private static boolean normalMatchesItself(int normal) {
        if (BakedNormals.isUnspecified(normal)) {
            return false;
        }
        float x = BakedNormals.unpackX(normal);
        float y = BakedNormals.unpackY(normal);
        float z = BakedNormals.unpackZ(normal);
        return x * x + y * y + z * z > MATCHING_NORMAL_DOT;
    }

    private static void insertVertex(long[] keys, int[] heads, int[] next, int mask, int vertex, long key) {
        int slot = mixKey(key) & mask;
        while (keys[slot] != EMPTY_POSITION_KEY && keys[slot] != key) {
            slot = (slot + 1) & mask;
        }
        if (keys[slot] == EMPTY_POSITION_KEY) {
            keys[slot] = key;
            heads[slot] = -1;
        }
        next[vertex] = heads[slot];
        heads[slot] = vertex;
    }

    private static void union(int[] parents, int a, int b) {
        int rootA = findRoot(parents, a);
        int rootB = findRoot(parents, b);
        if (rootA != rootB) {
            parents[rootB] = rootA;
        }
    }

    private static void averageClusters(float[] desiredRgb, int[] verticesAtPosition, int[] parents, int count) {
        for (int i = 0; i < count; i++) {
            int root = findRoot(parents, i);
            if (root != i) {
                continue;
            }
            float sumR = 0.0F;
            float sumG = 0.0F;
            float sumB = 0.0F;
            int members = 0;
            for (int j = 0; j < count; j++) {
                if (findRoot(parents, j) != root) {
                    continue;
                }
                int offset = verticesAtPosition[j] * 3;
                sumR += desiredRgb[offset];
                sumG += desiredRgb[offset + 1];
                sumB += desiredRgb[offset + 2];
                members++;
            }
            float avgR = sumR / members;
            float avgG = sumG / members;
            float avgB = sumB / members;
            for (int j = 0; j < count; j++) {
                if (findRoot(parents, j) != root) {
                    continue;
                }
                int offset = verticesAtPosition[j] * 3;
                desiredRgb[offset] = avgR;
                desiredRgb[offset + 1] = avgG;
                desiredRgb[offset + 2] = avgB;
            }
        }
    }

    private static int findRoot(int[] parents, int i) {
        while (parents[i] != i) {
            parents[i] = parents[parents[i]];
            i = parents[i];
        }
        return i;
    }

    private static int tableSizeFor(int vertices) {
        int needed = 1;
        int target = Math.max(NORMAL_TABLE_MIN_SIZE, vertices * 2);
        while (needed < target) {
            needed <<= 1;
        }
        return needed;
    }

    private void ensureCapacity(int vertices, int tableLength) {
        if (this.positionNext.length < vertices) {
            this.positionNext = new int[vertices];
            this.clusterVertices = new int[vertices];
            this.clusterParents = new int[vertices];
        }
        if (this.positionKeys.length < tableLength) {
            this.positionKeys = new long[tableLength];
            this.positionHeads = new int[tableLength];
        }
        if (this.normalKeys.length < tableLength) {
            this.normalKeys = new int[tableLength];
            this.normalValues = new int[tableLength];
            this.normalStamps = new int[tableLength];
            this.normalShareable = new byte[tableLength];
        }
        if (this.uniqueNormalKeys.length < vertices) {
            this.uniqueNormalKeys = new int[vertices];
            this.uniqueNormalValues = new int[vertices];
        }
    }

    private int nextStamp() {
        this.stamp++;
        if (this.stamp == 0) {
            Arrays.fill(this.normalStamps, 0);
            this.stamp = 1;
        }
        return this.stamp;
    }

    private static long positionKey(Vector3fc position) {
        long x = Math.round(position.x() * 1024.0F) & 0x1FFFFFL;
        long y = Math.round(position.y() * 1024.0F) & 0x1FFFFFL;
        long z = Math.round(position.z() * 1024.0F) & 0x1FFFFFL;
        return (x << 42) | (y << 21) | z;
    }

    private static int mixKey(long key) {
        key ^= key >>> 33;
        key *= 0xFF51AFD7ED558CCDL;
        key ^= key >>> 33;
        return (int) key;
    }

    private static int mixNormal(int key) {
        key ^= key >>> 16;
        key *= 0x7FEB352D;
        key ^= key >>> 15;
        key *= 0x846CA68B;
        key ^= key >>> 16;
        return key;
    }
}
