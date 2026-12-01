package fr.epistudio.epysia.window;

import fr.epistudio.epysia.exceptions.EpysiaException;
import fr.epistudio.epysia.render.GraphicsApi;

import static org.lwjgl.glfw.GLFW.GLFW_DECORATED;
import static org.lwjgl.glfw.GLFW.GLFW_FALSE;
import static org.lwjgl.glfw.GLFW.GLFW_FLOATING;
import static org.lwjgl.glfw.GLFW.GLFW_FOCUSED;
import static org.lwjgl.glfw.GLFW.GLFW_FOCUS_ON_SHOW;
import static org.lwjgl.glfw.GLFW.GLFW_RESIZABLE;
import static org.lwjgl.glfw.GLFW.GLFW_TRUE;
import static org.lwjgl.glfw.GLFW.glfwCreateWindow;
import static org.lwjgl.glfw.GLFW.glfwDestroyWindow;
import static org.lwjgl.glfw.GLFW.glfwGetCurrentContext;
import static org.lwjgl.glfw.GLFW.glfwHideWindow;
import static org.lwjgl.glfw.GLFW.glfwMakeContextCurrent;
import static org.lwjgl.glfw.GLFW.glfwSetWindowAttrib;
import static org.lwjgl.glfw.GLFW.glfwSetWindowPos;
import static org.lwjgl.glfw.GLFW.glfwSetWindowSize;
import static org.lwjgl.glfw.GLFW.glfwShowWindow;
import static org.lwjgl.glfw.GLFW.glfwSwapInterval;
import static org.lwjgl.glfw.GLFW.glfwWindowHint;

public final class SecondaryWindow {

    private long handle;
    private int width;
    private int height;
    private int x;
    private int y;
    private boolean visible;
    private boolean floating;

    private SecondaryWindow() {
    }

    public static SecondaryWindow open(Window owner, String title, int width, int height, int x, int y,
                                       boolean floating) {
        SecondaryWindow window = new SecondaryWindow();
        window.width = Math.max(1, width);
        window.height = Math.max(1, height);
        window.x = x;
        window.y = y;
        window.floating = floating;
        Window.applyWindowHints();
        glfwWindowHint(GLFW_DECORATED, GLFW_FALSE);
        glfwWindowHint(GLFW_RESIZABLE, GLFW_FALSE);
        glfwWindowHint(GLFW_FOCUSED, GLFW_FALSE);
        glfwWindowHint(GLFW_FOCUS_ON_SHOW, GLFW_FALSE);
        glfwWindowHint(GLFW_FLOATING, floating ? GLFW_TRUE : GLFW_FALSE);
        long shared = GraphicsApi.isVulkan() ? 0L : owner.handle();
        long previous = glfwGetCurrentContext();
        window.handle = glfwCreateWindow(window.width, window.height, title, 0L, shared);
        if (window.handle == 0L) {
            throw new EpysiaException("GLFW failed to create a secondary window.");
        }
        if (!GraphicsApi.isVulkan()) {
            glfwMakeContextCurrent(window.handle);
            glfwSwapInterval(0);
            glfwMakeContextCurrent(previous);
        }
        glfwSetWindowPos(window.handle, x, y);
        return window;
    }

    public long handle() {
        return handle;
    }

    public int width() {
        return width;
    }

    public int height() {
        return height;
    }

    public int x() {
        return x;
    }

    public int y() {
        return y;
    }

    public boolean visible() {
        return visible;
    }

    public void setPosition(int newX, int newY) {
        if (newX == x && newY == y) {
            return;
        }
        x = newX;
        y = newY;
        glfwSetWindowPos(handle, x, y);
    }

    public void setSize(int newWidth, int newHeight) {
        int safeWidth = Math.max(1, newWidth);
        int safeHeight = Math.max(1, newHeight);
        if (safeWidth == width && safeHeight == height) {
            return;
        }
        width = safeWidth;
        height = safeHeight;
        glfwSetWindowSize(handle, width, height);
    }

    public void setFloating(boolean wanted) {
        if (wanted == floating) {
            return;
        }
        floating = wanted;
        glfwSetWindowAttrib(handle, GLFW_FLOATING, floating ? GLFW_TRUE : GLFW_FALSE);
    }

    public void setVisible(boolean wanted) {
        if (wanted == visible) {
            return;
        }
        visible = wanted;
        if (visible) {
            glfwShowWindow(handle);
            glfwSetWindowPos(handle, x, y);
        } else {
            glfwHideWindow(handle);
        }
    }

    public void close() {
        if (handle == 0L) {
            return;
        }
        glfwDestroyWindow(handle);
        handle = 0L;
    }
}
