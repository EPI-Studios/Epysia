package fr.epistudio.epysia.scripting;

import java.util.ArrayList;
import java.util.List;

public final class DefaultHud implements Hud {

    public static final float DEFAULT_PIXEL_SIZE = 32.0f;

    public record Entry(float x, float y, String message, float pixelSize, float red, float green, float blue) {
        public Entry(float x, float y, String message) {
            this(x, y, message, DEFAULT_PIXEL_SIZE, 1.0f, 1.0f, 1.0f);
        }
    }

    private final List<Entry> entries = new ArrayList<>();

    @Override
    public void text(float x, float y, String message) {
        if (message != null && !message.isEmpty()) {
            entries.add(new Entry(x, y, message));
        }
    }

    @Override
    public void text(float x, float y, String message, float pixelSize, float red, float green, float blue) {
        if (message != null && !message.isEmpty()) {
            entries.add(new Entry(x, y, message, pixelSize, red, green, blue));
        }
    }

    public List<Entry> entries() {
        return entries;
    }

    public void clear() {
        entries.clear();
    }
}
