package fr.epistudio.epysia.render;

import fr.epistudio.epysia.scripting.DefaultHud;

import java.util.List;
import java.util.Optional;

public record ViewOverlay(boolean screenInterface, int width, int height, Optional<List<DefaultHud.Entry>> texts) {

    private static final ViewOverlay SCREEN = new ViewOverlay(true, 0, 0, Optional.empty());

    public static ViewOverlay screen() {
        return SCREEN;
    }

    public static ViewOverlay window(int width, int height, List<DefaultHud.Entry> texts) {
        return new ViewOverlay(false, width, height, Optional.of(texts));
    }
}
