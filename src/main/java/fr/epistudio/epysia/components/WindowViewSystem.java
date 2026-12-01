package fr.epistudio.epysia.components;

import fr.epistudio.epysia.EngineServices;
import fr.epistudio.epysia.EpysiaEngine;
import fr.epistudio.epysia.FramePresenter;
import fr.epistudio.epysia.GameSystem;
import fr.epistudio.epysia.input.InputState;
import fr.epistudio.epysia.render.ViewOverlay;
import fr.epistudio.epysia.render.texture.RenderTexture;
import fr.epistudio.epysia.scene.Scene;
import fr.epistudio.epysia.scripting.DefaultHud;
import fr.epistudio.epysia.window.SecondaryWindow;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class WindowViewSystem implements GameSystem, FramePresenter {

    private static final float TITLE_X = 9.0f;
    private static final float TITLE_Y = 5.0f;

    private final Map<WindowView, Presentation> presentations = new IdentityHashMap<>();
    private EpysiaEngine engine;

    private static final class Presentation {
        private SecondaryWindow window;
        private RenderTexture texture;
        private boolean presented;
    }

    @Override
    public void initialize(EngineServices services) {
        if (services instanceof EpysiaEngine actual) {
            engine = actual;
            engine.addFramePresenter(this);
        }
    }

    @Override
    public void update(Scene scene, InputState input, float deltaTimeSeconds) {
    }

    @Override
    public void presentFrame(EpysiaEngine target, float interpolationAlpha) {
        if (target.window().isHeadless()) {
            return;
        }
        Set<WindowView> seen = new HashSet<>();
        for (WindowView view : target.scene().componentsOf(WindowView.class)) {
            if (!showable(view)) {
                continue;
            }
            seen.add(view);
            present(target, view, interpolationAlpha);
        }
        for (WindowView view : new ArrayList<>(presentations.keySet())) {
            if (!seen.contains(view)) {
                release(view);
            }
        }
    }

    private static boolean showable(WindowView view) {
        if (!view.enabled() || !view.isAlive() || !view.visible()) {
            return false;
        }
        return view.owner().map(owner -> owner.active()).orElse(false);
    }

    private void present(EpysiaEngine target, WindowView view, float interpolationAlpha) {
        Camera3D camera = view.ownerOrNull().getComponentOrNull(Camera3D.class);
        if (camera == null) {
            return;
        }
        Presentation presentation = presentations.computeIfAbsent(view, unused -> new Presentation());
        if (presentation.window == null) {
            presentation.window = SecondaryWindow.open(target.window(), view.title(), view.width(), view.height(),
                    view.x(), view.y(), view.floating());
        }
        if (presentation.texture == null || presentation.texture.width() != view.width()
                || presentation.texture.height() != view.height()) {
            if (presentation.texture != null) {
                presentation.texture.destroy(target);
            }
            presentation.texture = RenderTexture.create(target, view.width(), view.height());
        }
        presentation.window.setSize(view.width(), view.height());
        presentation.window.setPosition(view.x(), view.y());
        presentation.window.setFloating(view.floating());
        camera.setAspectRatio((float) view.width() / (float) view.height());
        target.render(List.of(camera), presentation.texture.target(), interpolationAlpha,
                ViewOverlay.window(view.width(), view.height(), titleOf(view)));
        boolean presented = target.renderBackend().presentToWindow(presentation.texture.texture(),
                presentation.window.handle(), view.width(), view.height());
        if (presented && !presentation.presented) {
            presentation.presented = true;
            presentation.window.setVisible(true);
        }
    }

    private static List<DefaultHud.Entry> titleOf(WindowView view) {
        if (view.title().isEmpty()) {
            return List.of();
        }
        return List.of(new DefaultHud.Entry(TITLE_X, TITLE_Y, view.title(), view.titleSize(),
                view.titleRed(), view.titleGreen(), view.titleBlue()));
    }

    private void release(WindowView view) {
        Presentation presentation = presentations.remove(view);
        if (presentation == null) {
            return;
        }
        if (presentation.window != null) {
            engine.renderBackend().releaseWindow(presentation.window.handle());
            presentation.window.close();
        }
        if (presentation.texture != null) {
            presentation.texture.destroy(engine);
        }
    }

    @Override
    public void shutdown() {
        for (WindowView view : new ArrayList<>(presentations.keySet())) {
            release(view);
        }
        if (engine != null) {
            engine.removeFramePresenter(this);
        }
    }
}
