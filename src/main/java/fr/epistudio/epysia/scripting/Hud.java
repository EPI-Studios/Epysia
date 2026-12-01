package fr.epistudio.epysia.scripting;

public interface Hud {
    void text(float x, float y, String message);

    default void text(float x, float y, String message, float pixelSize, float red, float green, float blue) {
        text(x, y, message);
    }
}
