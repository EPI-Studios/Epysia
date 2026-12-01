package fr.epistudio.epysia.input.gamepad;

import java.io.IOException;
import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.lwjgl.glfw.GLFW.glfwGetJoystickName;

final class LinuxRumbleDriver implements RumbleDriver {

    private static final int OPEN_READ_WRITE = 2;
    private static final int OPEN_NON_BLOCKING = 0x800;
    private static final int OPEN_CLOSE_ON_EXEC = 0x80000;
    private static final long REQUEST_UPLOAD_EFFECT = 0x40304580L;
    private static final long REQUEST_REMOVE_EFFECT = 0x40044581L;
    private static final int NAME_LENGTH = 256;
    private static final int FEATURE_BITS_LENGTH = 16;
    private static final int FORCE_FEEDBACK_RUMBLE = 0x50;
    private static final int EVENT_FORCE_FEEDBACK = 0x15;
    private static final int EFFECT_BYTES = 48;
    private static final int INPUT_EVENT_BYTES = 24;
    private static final int MAXIMUM_MAGNITUDE = 0xFFFF;

    private final MethodHandle open;
    private final MethodHandle ioctl;
    private final MethodHandle write;
    private final MethodHandle close;
    private final Map<Integer, Device> devices = new HashMap<>();
    private final Set<Integer> unsupported = new HashSet<>();

    private static final class Device {
        private final int descriptor;
        private short effect = -1;

        private Device(int descriptor) {
            this.descriptor = descriptor;
        }
    }

    LinuxRumbleDriver() {
        Linker linker = Linker.nativeLinker();
        SymbolLookup libc = linker.defaultLookup();
        open = linker.downcallHandle(libc.find("open").orElseThrow(),
                FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS, ValueLayout.JAVA_INT),
                Linker.Option.firstVariadicArg(2));
        ioctl = linker.downcallHandle(libc.find("ioctl").orElseThrow(),
                FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.JAVA_INT, ValueLayout.JAVA_LONG,
                        ValueLayout.ADDRESS),
                Linker.Option.firstVariadicArg(2));
        write = linker.downcallHandle(libc.find("write").orElseThrow(),
                FunctionDescriptor.of(ValueLayout.JAVA_LONG, ValueLayout.JAVA_INT, ValueLayout.ADDRESS,
                        ValueLayout.JAVA_LONG));
        close = linker.downcallHandle(libc.find("close").orElseThrow(),
                FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.JAVA_INT));
    }

    @Override
    public boolean play(int joystick, float strong, float weak, int milliseconds) {
        Device device = deviceFor(joystick);
        if (device == null) {
            return false;
        }
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment effect = arena.allocate(EFFECT_BYTES, 8);
            effect.set(ValueLayout.JAVA_SHORT, 0, (short) FORCE_FEEDBACK_RUMBLE);
            effect.set(ValueLayout.JAVA_SHORT, 2, device.effect);
            effect.set(ValueLayout.JAVA_SHORT, 10, (short) Math.min(milliseconds, MAXIMUM_MAGNITUDE));
            effect.set(ValueLayout.JAVA_SHORT, 16, (short) Math.round(strong * MAXIMUM_MAGNITUDE));
            effect.set(ValueLayout.JAVA_SHORT, 18, (short) Math.round(weak * MAXIMUM_MAGNITUDE));
            if (invokeIoctl(device.descriptor, REQUEST_UPLOAD_EFFECT, effect) < 0) {
                forget(joystick);
                return false;
            }
            device.effect = effect.get(ValueLayout.JAVA_SHORT, 2);
            return sendEvent(arena, device.descriptor, device.effect, 1);
        }
    }

    @Override
    public void stop(int joystick) {
        Device device = devices.get(joystick);
        if (device == null || device.effect < 0) {
            return;
        }
        try (Arena arena = Arena.ofConfined()) {
            sendEvent(arena, device.descriptor, device.effect, 0);
        }
    }

    @Override
    public void close() {
        for (Integer joystick : new ArrayList<>(devices.keySet())) {
            forget(joystick);
        }
    }

    private boolean sendEvent(Arena arena, int descriptor, short code, int value) {
        MemorySegment event = arena.allocate(INPUT_EVENT_BYTES, 8);
        event.set(ValueLayout.JAVA_SHORT, 16, (short) EVENT_FORCE_FEEDBACK);
        event.set(ValueLayout.JAVA_SHORT, 18, code);
        event.set(ValueLayout.JAVA_INT, 20, value);
        return invokeWrite(descriptor, event) == INPUT_EVENT_BYTES;
    }

    private Device deviceFor(int joystick) {
        Device known = devices.get(joystick);
        if (known != null) {
            return known;
        }
        if (unsupported.contains(joystick)) {
            return null;
        }
        String name = glfwGetJoystickName(joystick);
        Device found = name == null ? null : openMatching(name, joystick);
        if (found == null) {
            unsupported.add(joystick);
            return null;
        }
        devices.put(joystick, found);
        return found;
    }

    private Device openMatching(String name, int joystick) {
        int skip = sameNameJoysticksBefore(name, joystick);
        for (Path path : eventDevices()) {
            int descriptor = openDevice(path);
            if (descriptor < 0) {
                continue;
            }
            if (name.equals(deviceName(descriptor)) && supportsRumble(descriptor)) {
                if (skip == 0) {
                    return new Device(descriptor);
                }
                skip--;
            }
            invokeClose(descriptor);
        }
        return null;
    }

    private static int sameNameJoysticksBefore(String name, int joystick) {
        int count = 0;
        for (int other = 0; other < joystick; other++) {
            if (name.equals(glfwGetJoystickName(other))) {
                count++;
            }
        }
        return count;
    }

    private static List<Path> eventDevices() {
        List<Path> paths = new ArrayList<>();
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(Path.of("/dev/input"), "event*")) {
            stream.forEach(paths::add);
        } catch (IOException unreadable) {
            return paths;
        }
        paths.sort((first, second) -> Integer.compare(eventNumber(first), eventNumber(second)));
        return paths;
    }

    private static int eventNumber(Path path) {
        String file = path.getFileName().toString();
        try {
            return Integer.parseInt(file.substring("event".length()));
        } catch (NumberFormatException unexpected) {
            return Integer.MAX_VALUE;
        }
    }

    private int openDevice(Path path) {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment text = arena.allocateFrom(path.toString(), StandardCharsets.UTF_8);
            return (int) open.invokeExact(text, OPEN_READ_WRITE | OPEN_NON_BLOCKING | OPEN_CLOSE_ON_EXEC);
        } catch (Throwable failed) {
            return -1;
        }
    }

    private String deviceName(int descriptor) {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment buffer = arena.allocate(NAME_LENGTH);
            long request = 0x80000000L | ((long) NAME_LENGTH << 16) | 0x4506L;
            if (invokeIoctl(descriptor, request, buffer) < 0) {
                return "";
            }
            return buffer.getString(0, StandardCharsets.UTF_8);
        }
    }

    private boolean supportsRumble(int descriptor) {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment bits = arena.allocate(FEATURE_BITS_LENGTH);
            long request = 0x80000000L | ((long) FEATURE_BITS_LENGTH << 16) | 0x4500L | (0x20L + EVENT_FORCE_FEEDBACK);
            if (invokeIoctl(descriptor, request, bits) < 0) {
                return false;
            }
            byte rumbleByte = bits.get(ValueLayout.JAVA_BYTE, FORCE_FEEDBACK_RUMBLE / 8);
            return (rumbleByte & (1 << (FORCE_FEEDBACK_RUMBLE % 8))) != 0;
        }
    }

    private void forget(int joystick) {
        Device device = devices.remove(joystick);
        if (device == null) {
            return;
        }
        if (device.effect >= 0) {
            invokeIoctl(device.descriptor, REQUEST_REMOVE_EFFECT, MemorySegment.ofAddress(device.effect));
        }
        invokeClose(device.descriptor);
    }

    private int invokeIoctl(int descriptor, long request, MemorySegment argument) {
        try {
            return (int) ioctl.invokeExact(descriptor, request, argument);
        } catch (Throwable failed) {
            return -1;
        }
    }

    private long invokeWrite(int descriptor, MemorySegment data) {
        try {
            return (long) write.invokeExact(descriptor, data, data.byteSize());
        } catch (Throwable failed) {
            return -1L;
        }
    }

    private void invokeClose(int descriptor) {
        try {
            int result = (int) close.invokeExact(descriptor);
        } catch (Throwable failed) {
            throw new IllegalStateException("close failed", failed);
        }
    }
}
