package cn.local.quickrecorder;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.regex.Pattern;
import java.util.regex.Matcher;

/** Wire format and decoder for the dedicated 64-bit pmic_resin volume-down device. */
final class VolumeInput {
    static final int UP = 0, DOWN = 1, REPEAT = 2, CANCEL = 3;
    static final int EVENT_SIZE = 24;
    static final int MAX_AGE_MS = 1500;
    private static final int EV_SYN = 0, SYN_REPORT = 0, SYN_DROPPED = 3;
    private static final int EV_KEY = 1, KEY_VOLUMEDOWN = 114;
    private static final Pattern DEDICATED_KEY = Pattern.compile(
            "(?s)\\A\\s*add device \\d+: /dev/input/event\\d+\\s+name:\\s*\"pmic_resin\"\\s+" +
            "events:\\s+KEY \\(0001\\):\\s+KEY_VOLUMEDOWN\\s+input props:\\s*<none>\\s*\\z");

    static boolean dedicated(String description) {
        return DEDICATED_KEY.matcher(description).matches();
    }

    // Inspect capabilities only. Node numbers can change between boots.
    static String findDevice(String capabilities) {
        String result = null;
        for (String entry : capabilities.split("(?m)(?=^add device )")) {
            if (!dedicated(entry)) continue;
            Matcher node = Pattern.compile("/dev/input/event[0-9]{1,3}\\b").matcher(entry);
            if (!node.find() || result != null) return null;
            result = node.group();
        }
        return result;
    }

    // Linux evdev normally uses CLOCK_REALTIME. Some kernels use a monotonic clock.
    // Keep event time, not queue drain time, for the two short-press intervals.
    static long elapsedTime(long eventMs, long wall, long uptime, long elapsed) {
        long age = wall - eventMs;
        if (age < -10 || age > MAX_AGE_MS) age = uptime - eventMs;
        if (age < -10 || age > MAX_AGE_MS) age = elapsed - eventMs;
        return age < -10 || age > MAX_AGE_MS ? -1 : elapsed - age;
    }

    private boolean dropped;
    private long millis;

    long time() { return millis; }

    /** Returns -1 for sync frames and unrelated events, CANCEL for lost input. */
    int decode(byte[] event) {
        if (event.length != EVENT_SIZE) return CANCEL;
        ByteBuffer data = ByteBuffer.wrap(event).order(ByteOrder.LITTLE_ENDIAN);
        long seconds = data.getLong(), micros = data.getLong();
        int type = data.getShort(), code = data.getShort(), value = data.getInt();
        if (type == EV_SYN) {
            if (code == SYN_DROPPED) { dropped = true; return CANCEL; }
            if (code == SYN_REPORT) dropped = false;
            return -1;
        }
        if (dropped || type != EV_KEY || code != KEY_VOLUMEDOWN) return -1;
        if (seconds < 0 || seconds > Long.MAX_VALUE / 1000 - 1 ||
                micros < 0 || micros >= 1_000_000 || value < UP || value > REPEAT) return CANCEL;
        millis = seconds * 1000 + micros / 1000;
        return value;
    }

    static boolean fresh(long time, long now) {
        return time >= 0 && time <= now + 10 && time >= now - MAX_AGE_MS;
    }
}
