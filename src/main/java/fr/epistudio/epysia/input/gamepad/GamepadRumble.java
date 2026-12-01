package fr.epistudio.epysia.input.gamepad;

import java.util.Locale;

import static org.lwjgl.glfw.GLFW.GLFW_JOYSTICK_1;
import static org.lwjgl.glfw.GLFW.glfwJoystickPresent;

public final class GamepadRumble {

    private static final GamepadRumble SHARED = new GamepadRumble(createDriver());

    private final RumbleDriver driver;

    private GamepadRumble(RumbleDriver driver) {
        this.driver = driver;
    }

    public static GamepadRumble shared() {
        return SHARED;
    }

    private static RumbleDriver createDriver() {
        String osName = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        try {
            if (osName.contains("linux")) {
                return new LinuxRumbleDriver();
            }
            if (osName.contains("windows")) {
                return new WindowsRumbleDriver();
            }
        } catch (RuntimeException | LinkageError unavailable) {
            System.err.println("[input] gamepad rumble unavailable: " + unavailable);
        }
        return new SilentRumbleDriver();
    }

    public boolean play(int gamepad, float strong, float weak, float seconds) {
        if (gamepad < 0 || gamepad >= GamepadPoller.MAXIMUM_GAMEPADS) {
            return false;
        }
        int joystick = GLFW_JOYSTICK_1 + gamepad;
        if (!glfwJoystickPresent(joystick)) {
            return false;
        }
        int milliseconds = Math.max(1, Math.round(seconds * 1000.0f));
        return driver.play(joystick, Math.clamp(strong, 0.0f, 1.0f), Math.clamp(weak, 0.0f, 1.0f), milliseconds);
    }

    public void playAll(float strong, float weak, float seconds) {
        for (int gamepad = 0; gamepad < GamepadPoller.MAXIMUM_GAMEPADS; gamepad++) {
            play(gamepad, strong, weak, seconds);
        }
    }

    public void stop(int gamepad) {
        if (gamepad >= 0 && gamepad < GamepadPoller.MAXIMUM_GAMEPADS) {
            driver.stop(GLFW_JOYSTICK_1 + gamepad);
        }
    }

    public void update() {
        driver.update(System.nanoTime());
    }

    private static final class SilentRumbleDriver implements RumbleDriver {
        @Override
        public boolean play(int joystick, float strong, float weak, int milliseconds) {
            return false;
        }

        @Override
        public void stop(int joystick) {
        }
    }
}
