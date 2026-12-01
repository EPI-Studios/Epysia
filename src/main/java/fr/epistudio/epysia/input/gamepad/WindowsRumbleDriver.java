package fr.epistudio.epysia.input.gamepad;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.util.HashMap;
import java.util.Map;

import static org.lwjgl.glfw.GLFW.glfwGetJoystickGUID;

final class WindowsRumbleDriver implements RumbleDriver {

    private static final String XINPUT_GUID_PREFIX = "78696e707574";
    private static final int MAXIMUM_USERS = 4;
    private static final int MAXIMUM_MOTOR = 0xFFFF;
    private static final long NANOS_PER_MILLI = 1_000_000L;

    private final MethodHandle setState;
    private final Arena arena = Arena.ofShared();
    private final Map<Integer, Long> stopDeadlines = new HashMap<>();

    WindowsRumbleDriver() {
        SymbolLookup xinput = SymbolLookup.libraryLookup("xinput1_4.dll", arena);
        setState = Linker.nativeLinker().downcallHandle(xinput.find("XInputSetState").orElseThrow(),
                FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.JAVA_INT, ValueLayout.ADDRESS));
    }

    @Override
    public boolean play(int joystick, float strong, float weak, int milliseconds) {
        int user = userIndex(joystick);
        if (user < 0) {
            return false;
        }
        boolean applied = apply(user, strong, weak);
        if (applied) {
            stopDeadlines.put(user, System.nanoTime() + milliseconds * NANOS_PER_MILLI);
        }
        return applied;
    }

    @Override
    public void stop(int joystick) {
        int user = userIndex(joystick);
        if (user >= 0) {
            apply(user, 0.0f, 0.0f);
            stopDeadlines.remove(user);
        }
    }

    @Override
    public void update(long nowNanos) {
        stopDeadlines.entrySet().removeIf(entry -> {
            if (nowNanos < entry.getValue()) {
                return false;
            }
            apply(entry.getKey(), 0.0f, 0.0f);
            return true;
        });
    }

    private static int userIndex(int joystick) {
        int user = 0;
        for (int other = 0; other <= joystick; other++) {
            String guid = glfwGetJoystickGUID(other);
            boolean xinput = guid != null && guid.startsWith(XINPUT_GUID_PREFIX);
            if (other == joystick) {
                return xinput && user < MAXIMUM_USERS ? user : -1;
            }
            if (xinput) {
                user++;
            }
        }
        return -1;
    }

    private boolean apply(int user, float strong, float weak) {
        try (Arena call = Arena.ofConfined()) {
            MemorySegment vibration = call.allocate(4, 2);
            vibration.set(ValueLayout.JAVA_SHORT, 0, (short) Math.round(strong * MAXIMUM_MOTOR));
            vibration.set(ValueLayout.JAVA_SHORT, 2, (short) Math.round(weak * MAXIMUM_MOTOR));
            return (int) setState.invokeExact(user, vibration) == 0;
        } catch (Throwable failed) {
            return false;
        }
    }
}
