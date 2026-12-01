package fr.epistudio.epysia.input.gamepad;

interface RumbleDriver {
    boolean play(int joystick, float strong, float weak, int milliseconds);

    void stop(int joystick);

    default void update(long nowNanos) {
    }

    default void close() {
    }
}
