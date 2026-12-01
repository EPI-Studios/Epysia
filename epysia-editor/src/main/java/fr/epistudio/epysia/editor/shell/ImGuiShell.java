package fr.epistudio.epysia.editor.shell;

import imgui.ImFont;
import imgui.ImFontAtlas;
import imgui.ImFontConfig;
import imgui.ImFontGlyphRangesBuilder;
import imgui.ImGui;
import imgui.ImGuiIO;
import imgui.extension.imguizmo.ImGuizmo;
import imgui.flag.ImGuiConfigFlags;
import imgui.gl3.ImGuiImplGl3;
import imgui.glfw.ImGuiImplGlfw;
import fr.epistudio.epysia.window.WindowIcon;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWDropCallback;
import org.lwjgl.glfw.GLFWErrorCallback;
import org.lwjgl.opengl.GL;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import static org.lwjgl.opengl.GL11.GL_COLOR_BUFFER_BIT;
import static org.lwjgl.opengl.GL11.glClear;
import static org.lwjgl.opengl.GL11.glClearColor;
import static org.lwjgl.opengl.GL11.glViewport;
import static org.lwjgl.opengl.GL30.GL_FRAMEBUFFER;
import static org.lwjgl.opengl.GL30.glBindFramebuffer;

public final class ImGuiShell {

    private static final String WINDOW_TITLE = "Epysia Editor";
    private static final long IDLE_GRACE_NANOS = 700_000_000L;

    private long lastInputNanos = System.nanoTime();
    private float lastMouseX;
    private float lastMouseY;

    private static final int WINDOW_WIDTH = 1600;
    private static final int WINDOW_HEIGHT = 900;
    private static final int OPENGL_MAJOR = 4;
    private static final int OPENGL_MINOR = 3;
    private static final String GLSL_VERSION = "#version 430";
    private static final String FONT_RESOURCE = "/fonts/inter-regular.ttf";
    private static final String BOLD_FONT_RESOURCE = "/fonts/inter-semibold.ttf";
    private static final String MONOSPACE_FONT_RESOURCE = "/fonts/noto-sans-mono.ttf";
    private static final float CLEAR_RED = 0.117f;
    private static final float CLEAR_GREEN = 0.117f;
    private static final float CLEAR_BLUE = 0.117f;

    private final ImGuiImplGlfw imGuiGlfw = new ImGuiImplGlfw();
    private final ImGuiImplGl3 imGuiGl3 = new ImGuiImplGl3();
    private long windowHandle;
    private long pollNanos;
    private long uiBuildNanos;
    private long drawDataNanos;
    private long viewportsNanos;
    private long swapNanos;
    private ImFont monospaceFont;
    private Consumer<List<Path>> fileDropHandler = paths -> { };
    private boolean viewportsEnabled = true;
    private float uiScalePreference = EditorScale.AUTOMATIC;
    private boolean frameRateCapEnabled = true;
    private int frameRateCap;
    private boolean vsyncEnabled = true;

    public boolean isVsyncEnabled() {
        return vsyncEnabled;
    }

    public boolean isFrameRateCapEnabled() {
        return frameRateCapEnabled;
    }

    public int frameRateCap() {
        return frameRateCap;
    }

    public void setFrameRateCap(int framesPerSecond) {
        frameRateCap = framesPerSecond;
    }

    public void setFrameRateCapEnabled(boolean enabled) {
        frameRateCapEnabled = enabled;
    }

    public void setVsyncEnabled(boolean enabled) {
        vsyncEnabled = enabled;
        GLFW.glfwSwapInterval(enabled ? 1 : 0);
    }

    public void setViewportsEnabled(boolean enabled) {
        this.viewportsEnabled = enabled;
    }

    public void setFileDropHandler(Consumer<List<Path>> handler) {
        this.fileDropHandler = handler;
    }

    public void clearFileDropHandler() {
        this.fileDropHandler = paths -> { };
    }

    public void setUiScalePreference(float preferred) {
        uiScalePreference = preferred;
    }

    public void initialize() {
        initializeGlfwWindow();
        EditorScale.applyPreference(uiScalePreference);
        initializeImGui();
    }

    private void initializeGlfwWindow() {
        GLFWErrorCallback.createPrint(System.err).set();
        applyPlatformHint();
        if (!GLFW.glfwInit()) {
            GLFW.glfwInitHint(GLFW.GLFW_PLATFORM, GLFW.GLFW_ANY_PLATFORM);
            if (!GLFW.glfwInit()) {
                throw new IllegalStateException("GLFW initialization failed");
            }
        }
        GLFW.glfwWindowHint(GLFW.GLFW_CONTEXT_VERSION_MAJOR, OPENGL_MAJOR);
        GLFW.glfwWindowHint(GLFW.GLFW_CONTEXT_VERSION_MINOR, OPENGL_MINOR);
        GLFW.glfwWindowHint(GLFW.GLFW_OPENGL_PROFILE, GLFW.GLFW_OPENGL_CORE_PROFILE);
        GLFW.glfwWindowHint(GLFW.GLFW_VISIBLE, GLFW.GLFW_FALSE);
        WindowIcon.hintApplicationClass();
        windowHandle = GLFW.glfwCreateWindow(WINDOW_WIDTH, WINDOW_HEIGHT, WINDOW_TITLE, 0L, 0L);
        if (windowHandle == 0L) {
            throw new IllegalStateException("GLFW window creation failed");
        }
        WindowIcon.applyDefault(windowHandle);
        GLFW.glfwMakeContextCurrent(windowHandle);
        GLFW.glfwSwapInterval(1);
        GL.createCapabilities();
        installDropCallback();
        GLFW.glfwShowWindow(windowHandle);
    }

    private void installDropCallback() {
        GLFW.glfwSetDropCallback(windowHandle, (window, count, names) -> {
            List<Path> dropped = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                dropped.add(Path.of(GLFWDropCallback.getName(names, i)));
            }
            fileDropHandler.accept(dropped);
        });
    }

    private void applyPlatformHint() {
        String osName = System.getProperty("os.name", "").toLowerCase();
        if (!osName.contains("linux")) {
            GLFW.glfwInitHint(GLFW.GLFW_PLATFORM, GLFW.GLFW_ANY_PLATFORM);
            return;
        }
        GLFW.glfwInitHint(GLFW.GLFW_PLATFORM, GLFW.GLFW_PLATFORM_X11);
    }

    private void initializeImGui() {
        ImGui.createContext();
        ImGuiIO io = ImGui.getIO();
        io.addConfigFlags(ImGuiConfigFlags.DockingEnable);
        if (viewportsEnabled) {
            io.addConfigFlags(ImGuiConfigFlags.ViewportsEnable);
        }
        io.setIniFilename(null);
        ImFontConfig fontConfig = new ImFontConfig();
        fontConfig.setFontDataOwnedByAtlas(false);
        fontConfig.setGlyphRanges(editorGlyphRanges(io.getFonts()));
        byte[] interfaceFont = readFontBytes(FONT_RESOURCE);
        byte[] boldFont = readFontBytes(BOLD_FONT_RESOURCE);
        io.getFonts().addFontFromMemoryTTF(interfaceFont, EditorStyle.fontPixelHeight(), fontConfig);
        ImFont title = io.getFonts().addFontFromMemoryTTF(boldFont,
                EditorStyle.titleFontPixelHeight(), fontConfig);
        ImFont small = io.getFonts().addFontFromMemoryTTF(interfaceFont,
                EditorStyle.smallFontPixelHeight(), fontConfig);
        monospaceFont = io.getFonts().addFontFromMemoryTTF(readFontBytes(MONOSPACE_FONT_RESOURCE),
                EditorStyle.monospaceFontPixelHeight(), fontConfig);
        io.getFonts().build();
        fontConfig.destroy();
        EditorStyle.setMonospaceFont(monospaceFont);
        EditorStyle.setTitleFont(title);
        EditorStyle.setSmallFont(small);
        EditorStyle.apply();
        imGuiGlfw.init(windowHandle, true);
        imGuiGl3.init(GLSL_VERSION);
    }

    private static short[] editorGlyphRanges(ImFontAtlas fonts) {
        ImFontGlyphRangesBuilder builder = new ImFontGlyphRangesBuilder();
        builder.addRanges(fonts.getGlyphRangesDefault());
        builder.addRanges(fonts.getGlyphRangesCyrillic());
        return builder.buildRanges();
    }

    public ImFont monospaceFont() {
        return monospaceFont;
    }

    private static byte[] readFontBytes(String fontResource) {
        try (InputStream stream = ImGuiShell.class.getResourceAsStream(fontResource)) {
            if (stream == null) {
                throw new UncheckedIOException(new IOException("Missing font resource " + fontResource));
            }
            return stream.readAllBytes();
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    public long windowHandle() {
        return windowHandle;
    }

    public boolean isFocused() {
        return GLFW.glfwGetWindowAttrib(windowHandle, GLFW.GLFW_FOCUSED) == GLFW.GLFW_TRUE;
    }

    public boolean isInteracting() {
        return System.nanoTime() - lastInputNanos < IDLE_GRACE_NANOS;
    }

    private void refreshInputActivity() {
        float mouseX = ImGui.getMousePosX();
        float mouseY = ImGui.getMousePosY();
        boolean moved = mouseX != lastMouseX || mouseY != lastMouseY;
        lastMouseX = mouseX;
        lastMouseY = mouseY;
        if (moved || ImGui.isAnyMouseDown() || ImGui.getIO().getWantCaptureKeyboard()) {
            lastInputNanos = System.nanoTime();
        }
    }

    public boolean shouldClose() {
        return GLFW.glfwWindowShouldClose(windowHandle);
    }

    public void requestClose() {
        GLFW.glfwSetWindowShouldClose(windowHandle, true);
    }

    public void beginFrame() {
        long pollStart = System.nanoTime();
        GLFW.glfwPollEvents();
        imGuiGl3.newFrame();
        imGuiGlfw.newFrame();
        ImGui.newFrame();
        refreshInputActivity();
        ImGuizmo.beginFrame();
        pollNanos = System.nanoTime() - pollStart;
    }

    public void recordUiBuildNanos(long nanos) {
        uiBuildNanos = nanos;
    }

    public void endFrame() {
        long renderStart = System.nanoTime();
        ImGui.render();
        int[] width = new int[1];
        int[] height = new int[1];
        GLFW.glfwGetFramebufferSize(windowHandle, width, height);
        glBindFramebuffer(GL_FRAMEBUFFER, 0);
        glViewport(0, 0, width[0], height[0]);
        glClearColor(CLEAR_RED, CLEAR_GREEN, CLEAR_BLUE, 1.0f);
        glClear(GL_COLOR_BUFFER_BIT);
        imGuiGl3.renderDrawData(ImGui.getDrawData());
        long drawDataEnd = System.nanoTime();
        if (ImGui.getIO().hasConfigFlags(ImGuiConfigFlags.ViewportsEnable)) {
            long contextBackup = GLFW.glfwGetCurrentContext();
            ImGui.updatePlatformWindows();
            ImGui.renderPlatformWindowsDefault();
            GLFW.glfwMakeContextCurrent(contextBackup);
        }
        long viewportsEnd = System.nanoTime();
        GLFW.glfwSwapBuffers(windowHandle);
        long swapEnd = System.nanoTime();
        drawDataNanos = drawDataEnd - renderStart;
        viewportsNanos = viewportsEnd - drawDataEnd;
        swapNanos = swapEnd - viewportsEnd;
    }

    public long pollNanos() {
        return pollNanos;
    }

    public long uiBuildNanos() {
        return uiBuildNanos;
    }

    public long drawDataNanos() {
        return drawDataNanos;
    }

    public long viewportsNanos() {
        return viewportsNanos;
    }

    public long swapNanos() {
        return swapNanos;
    }

    public int framebufferWidth() {
        int[] width = new int[1];
        int[] height = new int[1];
        GLFW.glfwGetFramebufferSize(windowHandle, width, height);
        return width[0];
    }

    public int framebufferHeight() {
        int[] width = new int[1];
        int[] height = new int[1];
        GLFW.glfwGetFramebufferSize(windowHandle, width, height);
        return height[0];
    }

    public void dispose() {
        imGuiGl3.shutdown();
        imGuiGlfw.shutdown();
        ImGui.destroyContext();
        GLFW.glfwDestroyWindow(windowHandle);
        GLFW.glfwTerminate();
    }
}
