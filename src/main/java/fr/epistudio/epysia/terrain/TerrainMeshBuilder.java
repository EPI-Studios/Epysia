package fr.epistudio.epysia.terrain;

import fr.epistudio.epysia.render.mesh.MeshData;
import org.joml.Vector3f;

import java.util.List;

public final class TerrainMeshBuilder {

    private TerrainMeshBuilder() {
    }

    public static MeshData chunk(TerrainData data, int firstColumn, int firstRow, int quads, int stride,
                                 float skirtDepth) {
        int lastColumn = Math.min(firstColumn + quads, data.width() - 1);
        int lastRow = Math.min(firstRow + quads, data.depth() - 1);
        int columns = (lastColumn - firstColumn + stride - 1) / stride + 1;
        int rows = (lastRow - firstRow + stride - 1) / stride + 1;
        int surfaceVertices = columns * rows;
        int skirtVertices = skirtDepth > 0.0f ? 2 * (columns + rows) : 0;
        int vertexCount = surfaceVertices + skirtVertices;
        float[] positions = new float[vertexCount * MeshData.POSITION_COMPONENTS];
        float[] normals = new float[vertexCount * MeshData.NORMAL_COMPONENTS];
        float[] uvs = new float[vertexCount * MeshData.UV_COMPONENTS];
        float[] colors = new float[vertexCount * MeshData.COLOR_COMPONENTS];
        Vector3f normal = new Vector3f();
        for (int row = 0; row < rows; row++) {
            for (int column = 0; column < columns; column++) {
                int sourceColumn = Math.min(firstColumn + column * stride, lastColumn);
                int sourceRow = Math.min(firstRow + row * stride, lastRow);
                writeVertex(data, sourceColumn, sourceRow, row * columns + column,
                        positions, normals, uvs, colors, normal);
            }
        }
        int skirtIndexCount = skirtDepth > 0.0f ? (columns - 1 + rows - 1) * 2 * 6 : 0;
        int[] indices = new int[(columns - 1) * (rows - 1) * 6 + skirtIndexCount];
        int cursor = 0;
        for (int row = 0; row < rows - 1; row++) {
            for (int column = 0; column < columns - 1; column++) {
                int topLeft = row * columns + column;
                int topRight = topLeft + 1;
                int bottomLeft = topLeft + columns;
                int bottomRight = bottomLeft + 1;
                indices[cursor++] = topLeft;
                indices[cursor++] = bottomLeft;
                indices[cursor++] = topRight;
                indices[cursor++] = topRight;
                indices[cursor++] = bottomLeft;
                indices[cursor++] = bottomRight;
            }
        }
        if (skirtDepth > 0.0f) {
            SkirtWriter skirt = new SkirtWriter(positions, normals, uvs, colors, indices, cursor,
                    surfaceVertices, skirtDepth);
            int[] top = new int[columns];
            int[] bottom = new int[columns];
            int[] left = new int[rows];
            int[] right = new int[rows];
            for (int column = 0; column < columns; column++) {
                top[column] = column;
                bottom[column] = (rows - 1) * columns + column;
            }
            for (int row = 0; row < rows; row++) {
                left[row] = row * columns;
                right[row] = row * columns + columns - 1;
            }
            skirt.edge(top, false);
            skirt.edge(bottom, true);
            skirt.edge(left, true);
            skirt.edge(right, false);
        }
        return new MeshData(positions, normals, uvs, new float[0], colors,
                new short[0], new float[0], indices, List.of());
    }

    public static MeshData collision(TerrainData data) {
        int vertexCount = data.width() * data.depth();
        float[] positions = new float[vertexCount * MeshData.POSITION_COMPONENTS];
        for (int row = 0; row < data.depth(); row++) {
            for (int column = 0; column < data.width(); column++) {
                int vertex = row * data.width() + column;
                positions[vertex * 3] = column * data.spacing();
                positions[vertex * 3 + 1] = data.heightAtVertex(column, row);
                positions[vertex * 3 + 2] = row * data.spacing();
            }
        }
        int[] indices = new int[(data.width() - 1) * (data.depth() - 1) * 6];
        int cursor = 0;
        for (int row = 0; row < data.depth() - 1; row++) {
            for (int column = 0; column < data.width() - 1; column++) {
                int topLeft = row * data.width() + column;
                int bottomLeft = topLeft + data.width();
                indices[cursor++] = topLeft;
                indices[cursor++] = bottomLeft;
                indices[cursor++] = topLeft + 1;
                indices[cursor++] = topLeft + 1;
                indices[cursor++] = bottomLeft;
                indices[cursor++] = bottomLeft + 1;
            }
        }
        return new MeshData(positions, new float[positions.length], new float[0], new float[0], new float[0],
                new short[0], new float[0], indices, List.of());
    }

    private static void writeVertex(TerrainData data, int column, int row, int vertex,
                                    float[] positions, float[] normals, float[] uvs, float[] colors,
                                    Vector3f normal) {
        float x = column * data.spacing();
        float z = row * data.spacing();
        positions[vertex * 3] = x;
        positions[vertex * 3 + 1] = data.heightAtVertex(column, row);
        positions[vertex * 3 + 2] = z;
        data.normalAtVertex(column, row, normal);
        normals[vertex * 3] = normal.x;
        normals[vertex * 3 + 1] = normal.y;
        normals[vertex * 3 + 2] = normal.z;
        uvs[vertex * 2] = x;
        uvs[vertex * 2 + 1] = z;
        for (int channel = 0; channel < MeshData.COLOR_COMPONENTS; channel++) {
            colors[vertex * 4 + channel] = data.controlAtVertex(column, row, channel);
        }
    }

    private static final class SkirtWriter {
        private final float[] positions;
        private final float[] normals;
        private final float[] uvs;
        private final float[] colors;
        private final int[] indices;
        private final float depth;
        private int indexCursor;
        private int vertexCursor;

        private SkirtWriter(float[] positions, float[] normals, float[] uvs, float[] colors,
                            int[] indices, int indexCursor, int vertexCursor, float depth) {
            this.positions = positions;
            this.normals = normals;
            this.uvs = uvs;
            this.colors = colors;
            this.indices = indices;
            this.indexCursor = indexCursor;
            this.vertexCursor = vertexCursor;
            this.depth = depth;
        }

        private void edge(int[] surfaceVertices, boolean flipped) {
            int firstSkirt = vertexCursor;
            for (int surfaceVertex : surfaceVertices) {
                int skirtVertex = vertexCursor++;
                System.arraycopy(positions, surfaceVertex * 3, positions, skirtVertex * 3, 3);
                positions[skirtVertex * 3 + 1] -= depth;
                System.arraycopy(normals, surfaceVertex * 3, normals, skirtVertex * 3, 3);
                System.arraycopy(uvs, surfaceVertex * 2, uvs, skirtVertex * 2, 2);
                System.arraycopy(colors, surfaceVertex * 4, colors, skirtVertex * 4, 4);
            }
            for (int index = 0; index < surfaceVertices.length - 1; index++) {
                int upperStart = surfaceVertices[index];
                int upperEnd = surfaceVertices[index + 1];
                int lowerStart = firstSkirt + index;
                int lowerEnd = lowerStart + 1;
                if (flipped) {
                    quad(upperStart, lowerStart, upperEnd, lowerEnd);
                } else {
                    quad(upperStart, upperEnd, lowerStart, lowerEnd);
                }
            }
        }

        private void quad(int first, int second, int third, int fourth) {
            indices[indexCursor++] = first;
            indices[indexCursor++] = second;
            indices[indexCursor++] = third;
            indices[indexCursor++] = third;
            indices[indexCursor++] = second;
            indices[indexCursor++] = fourth;
        }
    }
}
