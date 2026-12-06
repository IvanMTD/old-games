package ru.morgan.oldgames.desktop;

import java.util.HashSet;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.Set;

import org.lwjgl.glfw.GLFWErrorCallback;
import org.lwjgl.glfw.GLFWVidMode;
import org.lwjgl.opengl.GL;

import ru.morgan.oldgames.core.input.Action;
import ru.morgan.oldgames.core.input.InputState;
import ru.morgan.oldgames.core.platform.DisplaySettings;

import static org.lwjgl.glfw.Callbacks.glfwFreeCallbacks;
import static org.lwjgl.glfw.GLFW.GLFW_CONTEXT_VERSION_MAJOR;
import static org.lwjgl.glfw.GLFW.GLFW_CONTEXT_VERSION_MINOR;
import static org.lwjgl.glfw.GLFW.GLFW_DONT_CARE;
import static org.lwjgl.glfw.GLFW.GLFW_FALSE;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_A;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_D;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_DOWN;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_P;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_S;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_SPACE;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_UP;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_W;
import static org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_LEFT;
import static org.lwjgl.glfw.GLFW.GLFW_OPENGL_CORE_PROFILE;
import static org.lwjgl.glfw.GLFW.GLFW_OPENGL_FORWARD_COMPAT;
import static org.lwjgl.glfw.GLFW.GLFW_OPENGL_PROFILE;
import static org.lwjgl.glfw.GLFW.GLFW_PRESS;
import static org.lwjgl.glfw.GLFW.GLFW_RELEASE;
import static org.lwjgl.glfw.GLFW.GLFW_RESIZABLE;
import static org.lwjgl.glfw.GLFW.GLFW_TRUE;
import static org.lwjgl.glfw.GLFW.GLFW_VISIBLE;
import static org.lwjgl.glfw.GLFW.glfwCreateWindow;
import static org.lwjgl.glfw.GLFW.glfwDefaultWindowHints;
import static org.lwjgl.glfw.GLFW.glfwDestroyWindow;
import static org.lwjgl.glfw.GLFW.glfwGetFramebufferSize;
import static org.lwjgl.glfw.GLFW.glfwGetPrimaryMonitor;
import static org.lwjgl.glfw.GLFW.glfwGetVideoMode;
import static org.lwjgl.glfw.GLFW.glfwGetWindowSize;
import static org.lwjgl.glfw.GLFW.glfwInit;
import static org.lwjgl.glfw.GLFW.glfwMakeContextCurrent;
import static org.lwjgl.glfw.GLFW.glfwPollEvents;
import static org.lwjgl.glfw.GLFW.glfwSetCursorPosCallback;
import static org.lwjgl.glfw.GLFW.glfwSetErrorCallback;
import static org.lwjgl.glfw.GLFW.glfwSetFramebufferSizeCallback;
import static org.lwjgl.glfw.GLFW.glfwSetKeyCallback;
import static org.lwjgl.glfw.GLFW.glfwSetMouseButtonCallback;
import static org.lwjgl.glfw.GLFW.glfwSetWindowMonitor;
import static org.lwjgl.glfw.GLFW.glfwSetWindowShouldClose;
import static org.lwjgl.glfw.GLFW.glfwSetWindowSizeLimits;
import static org.lwjgl.glfw.GLFW.glfwSetWindowTitle;
import static org.lwjgl.glfw.GLFW.glfwShowWindow;
import static org.lwjgl.glfw.GLFW.glfwSwapBuffers;
import static org.lwjgl.glfw.GLFW.glfwSwapInterval;
import static org.lwjgl.glfw.GLFW.glfwTerminate;
import static org.lwjgl.glfw.GLFW.glfwWindowHint;
import static org.lwjgl.glfw.GLFW.glfwWindowShouldClose;
import static org.lwjgl.system.MemoryUtil.NULL;

/** Окно GLFW, контекст OpenGL 3.3 core и ввод клавиатуры/мыши. */
public final class DesktopWindow implements AutoCloseable {

    private static final Logger LOG = Logger.getLogger(DesktopWindow.class.getName());

    private final long handle;
    private final Set<Action> pressedActions = new HashSet<>();
    private final Set<Action> heldActions = new HashSet<>();

    private double pointerX = 0.5d;
    private double pointerY = 0.5d;
    private int framebufferWidth;
    private int framebufferHeight;
    private int windowedWidth;
    private int windowedHeight;
    private boolean closeRequested;
    private boolean fullscreen;

    public DesktopWindow(int width, int height, String title, boolean visible) {
        GLFWErrorCallback errorCallback = GLFWErrorCallback.create(
                (code, description) -> LOG.log(Level.SEVERE, "GLFW " + code + ": " + description));
        glfwSetErrorCallback(errorCallback);
        if (!glfwInit()) {
            throw new IllegalStateException("Не удалось инициализировать GLFW");
        }
        glfwDefaultWindowHints();
        glfwWindowHint(GLFW_VISIBLE, visible ? GLFW_TRUE : GLFW_FALSE);
        glfwWindowHint(GLFW_RESIZABLE, GLFW_TRUE);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR, 3);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR, 3);
        glfwWindowHint(GLFW_OPENGL_PROFILE, GLFW_OPENGL_CORE_PROFILE);
        glfwWindowHint(GLFW_OPENGL_FORWARD_COMPAT, GLFW_TRUE);

        handle = glfwCreateWindow(width, height, title, NULL, NULL);
        if (handle == NULL) {
            glfwTerminate();
            throw new IllegalStateException("Не удалось создать окно OpenGL 3.3");
        }
        glfwMakeContextCurrent(handle);
        glfwSwapInterval(1);
        GL.createCapabilities();
        glfwSetWindowSizeLimits(handle, 1280, 720, GLFW_DONT_CARE, GLFW_DONT_CARE);
        if (visible) {
            glfwShowWindow(handle);
        }
        this.windowedWidth = width;
        this.windowedHeight = height;

        glfwSetKeyCallback(handle, (window, key, scancode, action, mods) -> {
            if (action == GLFW_PRESS) {
                handleKey(key, true);
            } else if (action == GLFW_RELEASE) {
                handleKey(key, false);
            }
        });
        glfwSetMouseButtonCallback(handle, (window, button, action, mods) -> {
            if (button != GLFW_MOUSE_BUTTON_LEFT) {
                return;
            }
            if (action == GLFW_PRESS) {
                pressedActions.add(Action.CLICK);
                heldActions.add(Action.CLICK);
            } else if (action == GLFW_RELEASE) {
                heldActions.remove(Action.CLICK);
            }
        });
        glfwSetCursorPosCallback(handle, (window, x, y) -> {
            int[] widthPx = new int[1];
            int[] heightPx = new int[1];
            glfwGetWindowSize(handle, widthPx, heightPx);
            if (widthPx[0] > 0 && heightPx[0] > 0) {
                pointerX = Math.max(0d, Math.min(1d, x / widthPx[0]));
                pointerY = Math.max(0d, Math.min(1d, y / heightPx[0]));
            }
        });
        glfwSetFramebufferSizeCallback(handle, (window, newWidth, newHeight) -> {
            framebufferWidth = newWidth;
            framebufferHeight = newHeight;
        });
        int[] widthPx = new int[1];
        int[] heightPx = new int[1];
        glfwGetFramebufferSize(handle, widthPx, heightPx);
        framebufferWidth = Math.max(1, widthPx[0]);
        framebufferHeight = Math.max(1, heightPx[0]);
    }

    private void handleKey(int key, boolean down) {
        switch (key) {
            case GLFW_KEY_W, GLFW_KEY_UP -> key(Action.MOVE_UP, down);
            case GLFW_KEY_S, GLFW_KEY_DOWN -> key(Action.MOVE_DOWN, down);
            case GLFW_KEY_A, GLFW_KEY_LEFT -> key(Action.MOVE_LEFT, down);
            case GLFW_KEY_D, GLFW_KEY_RIGHT -> key(Action.MOVE_RIGHT, down);
            case GLFW_KEY_ENTER -> key(Action.CONFIRM, down);
            case GLFW_KEY_SPACE -> key(Action.FIRE, down);
            case GLFW_KEY_ESCAPE -> {
                key(Action.CANCEL, down);
                key(Action.PAUSE, down);
            }
            case GLFW_KEY_P -> key(Action.PAUSE, down);
            default -> {
                // Прочие клавиши не участвуют в игровом вводе.
            }
        }
    }

    private void key(Action action, boolean down) {
        if (down) {
            heldActions.add(action);
            pressedActions.add(action);
        } else {
            heldActions.remove(action);
        }
    }

    public InputState pollInput() {
        float moveX = 0f;
        if (heldActions.contains(Action.MOVE_RIGHT)) {
            moveX += 1f;
        }
        if (heldActions.contains(Action.MOVE_LEFT)) {
            moveX -= 1f;
        }
        float moveY = 0f;
        if (heldActions.contains(Action.MOVE_UP)) {
            moveY += 1f;
        }
        if (heldActions.contains(Action.MOVE_DOWN)) {
            moveY -= 1f;
        }
        Set<Action> pressed = Set.copyOf(pressedActions);
        Set<Action> held = Set.copyOf(heldActions);
        pressedActions.clear();
        return new InputState(moveX, moveY, (float) pointerX, (float) pointerY,
                pressed.contains(Action.CONFIRM), pressed.contains(Action.CANCEL),
                pressed.contains(Action.PAUSE), pressed, held);
    }

    public void pollEvents() {
        glfwPollEvents();
    }

    public boolean shouldClose() {
        return closeRequested || glfwWindowShouldClose(handle);
    }

    public void requestClose() {
        closeRequested = true;
        if (handle != NULL) {
            glfwSetWindowShouldClose(handle, true);
        }
    }

    public void swapBuffers() {
        glfwSwapBuffers(handle);
    }

    public int framebufferWidth() {
        int[] width = new int[1];
        int[] height = new int[1];
        glfwGetFramebufferSize(handle, width, height);
        return Math.max(1, width[0]);
    }

    public int framebufferHeight() {
        int[] width = new int[1];
        int[] height = new int[1];
        glfwGetFramebufferSize(handle, width, height);
        return Math.max(1, height[0]);
    }

    public void applyDisplay(DisplaySettings settings) {
        if (handle == NULL) {
            return;
        }
        glfwSwapInterval(settings.vsync() ? 1 : 0);
        if (settings.fullscreen() && !fullscreen) {
            long monitor = glfwGetPrimaryMonitor();
            GLFWVidMode mode = monitor == NULL ? null : glfwGetVideoMode(monitor);
            if (monitor != NULL && mode != null) {
                int[] width = new int[1];
                int[] height = new int[1];
                glfwGetWindowSize(handle, width, height);
                windowedWidth = Math.max(1280, width[0]);
                windowedHeight = Math.max(720, height[0]);
                glfwSetWindowMonitor(handle, monitor, 0, 0, mode.width(), mode.height(),
                        mode.refreshRate());
                fullscreen = true;
            }
        } else if (!settings.fullscreen() && fullscreen) {
            glfwSetWindowMonitor(handle, NULL, 60, 60, windowedWidth, windowedHeight,
                    GLFW_DONT_CARE);
            fullscreen = false;
        }
    }

    public void setTitle(String title) {
        glfwSetWindowTitle(handle, title);
    }

    @Override
    public void close() {
        if (handle != NULL) {
            glfwFreeCallbacks(handle);
            glfwDestroyWindow(handle);
        }
        GLFWErrorCallback callback = glfwSetErrorCallback(null);
        if (callback != null) {
            callback.free();
        }
        glfwTerminate();
    }
}
