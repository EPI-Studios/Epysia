package fr.epistudio.epysia.terrain;

import fr.epistudio.epysia.exceptions.EpysiaException;
import org.joml.Vector3f;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

public final class TerrainData {

    private static final int MAGIC = 0x54595045;
    private static final int VERSION = 1;
    private static final int HEADER_BYTES = 24;
    private static final int FLAG_CONTROL = 1;
    private static final int CONTROL_CHANNELS = 4;

    private final int width;
    private final int depth;
    private final float spacing;
    private final float[] heights;
    private final byte[] control;

    public TerrainData(int width, int depth, float spacing, float[] heights, byte[] control) {
        if (width < 2 || depth < 2 || heights.length != width * depth) {
            throw new EpysiaException("Terrain size " + width + "x" + depth + " does not match "
                    + heights.length + " heights.");
        }
        if (control != null && control.length != width * depth * CONTROL_CHANNELS) {
            throw new EpysiaException("Terrain control map must hold four channels per height.");
        }
        this.width = width;
        this.depth = depth;
        this.spacing = spacing;
        this.heights = heights;
        this.control = control;
    }

    public static TerrainData read(InputStream stream) throws IOException {
        byte[] bytes = new DataInputStream(stream).readAllBytes();
        ByteBuffer buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
        if (bytes.length < HEADER_BYTES || buffer.getInt() != MAGIC) {
            throw new EpysiaException("Not an Epysia terrain file.");
        }
        int version = buffer.getInt();
        if (version != VERSION) {
            throw new EpysiaException("Unsupported terrain version " + version);
        }
        int width = buffer.getInt();
        int depth = buffer.getInt();
        float spacing = buffer.getFloat();
        int flags = buffer.getInt();
        float[] heights = new float[width * depth];
        buffer.asFloatBuffer().get(heights);
        buffer.position(buffer.position() + heights.length * Float.BYTES);
        byte[] control = null;
        if ((flags & FLAG_CONTROL) != 0) {
            control = new byte[width * depth * CONTROL_CHANNELS];
            buffer.get(control);
        }
        return new TerrainData(width, depth, spacing, heights, control);
    }

    public void write(OutputStream stream) throws IOException {
        int controlBytes = control == null ? 0 : control.length;
        ByteBuffer buffer = ByteBuffer.allocate(HEADER_BYTES + heights.length * Float.BYTES + controlBytes)
                .order(ByteOrder.LITTLE_ENDIAN);
        buffer.putInt(MAGIC).putInt(VERSION).putInt(width).putInt(depth).putFloat(spacing)
                .putInt(control == null ? 0 : FLAG_CONTROL);
        for (float height : heights) {
            buffer.putFloat(height);
        }
        if (control != null) {
            buffer.put(control);
        }
        stream.write(buffer.array());
    }

    public int width() {
        return width;
    }

    public int depth() {
        return depth;
    }

    public float spacing() {
        return spacing;
    }

    public float sizeX() {
        return (width - 1) * spacing;
    }

    public float sizeZ() {
        return (depth - 1) * spacing;
    }

    public boolean hasControl() {
        return control != null;
    }

    public float heightAtVertex(int column, int row) {
        int clampedColumn = Math.clamp(column, 0, width - 1);
        int clampedRow = Math.clamp(row, 0, depth - 1);
        return heights[clampedRow * width + clampedColumn];
    }

    public float controlAtVertex(int column, int row, int channel) {
        if (control == null) {
            return channel == CONTROL_CHANNELS - 1 ? 1.0f : 0.0f;
        }
        int clampedColumn = Math.clamp(column, 0, width - 1);
        int clampedRow = Math.clamp(row, 0, depth - 1);
        return (control[(clampedRow * width + clampedColumn) * CONTROL_CHANNELS + channel] & 0xFF) / 255.0f;
    }

    public float heightAt(float localX, float localZ) {
        float column = localX / spacing;
        float row = localZ / spacing;
        int left = (int) Math.floor(column);
        int top = (int) Math.floor(row);
        float blendX = column - left;
        float blendZ = row - top;
        float upper = lerp(heightAtVertex(left, top), heightAtVertex(left + 1, top), blendX);
        float lower = lerp(heightAtVertex(left, top + 1), heightAtVertex(left + 1, top + 1), blendX);
        return lerp(upper, lower, blendZ);
    }

    public boolean contains(float localX, float localZ) {
        return localX >= 0.0f && localZ >= 0.0f && localX <= sizeX() && localZ <= sizeZ();
    }

    public Vector3f normalAtVertex(int column, int row, Vector3f destination) {
        float left = heightAtVertex(column - 1, row);
        float right = heightAtVertex(column + 1, row);
        float up = heightAtVertex(column, row - 1);
        float down = heightAtVertex(column, row + 1);
        return destination.set(left - right, 2.0f * spacing, up - down).normalize();
    }

    private static float lerp(float from, float to, float amount) {
        return from + (to - from) * amount;
    }
}
