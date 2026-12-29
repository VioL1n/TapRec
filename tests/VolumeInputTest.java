package cn.local.quickrecorder;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

public final class VolumeInputTest {
    private static void check(boolean ok, String name) {
        if (!ok) throw new AssertionError(name);
    }

    private static byte[] frame(long micros, int type, int code, int value) {
        return ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN)
                .putLong(micros / 1_000_000).putLong(micros % 1_000_000)
                .putShort((short) type).putShort((short) code).putInt(value).array();
    }

    public static void main(String[] args) {
        String caps = "add device 1: /dev/input/event3\n  name:     \"pmic_resin\"\n"
                + "  events:\n    KEY (0001): KEY_VOLUMEDOWN       \n  input props:\n    <none>\n";
        check(VolumeInput.dedicated(caps), "dedicated volume-down");
        check(!VolumeInput.dedicated(caps.replace("DOWN","DOWN KEY_POWER")), "no mixed key devices");
        check(!VolumeInput.dedicated(caps.replace("pmic_resin","external")), "no alternate input");
        check(!VolumeInput.dedicated(caps + caps), "no multiple devices");
        check("/dev/input/event3".equals(VolumeInput.findDevice(
                caps.replace("event3","event2").replace("DOWN","UP") + caps)), "select dedicated node");
        check(VolumeInput.findDevice(caps + caps) == null, "ambiguous device");
        check(VolumeInput.findDevice(caps.replace("DOWN","DOWN KEY_POWER")) == null, "mixed device");

        // Synthetic timestamps reproduce 251 ms and 294 ms pairs with the display off.
        long[] sample = {1_000_000L,1_097_000L,1_251_000L,1_361_000L,
                4_854_000L,4_996_000L,5_148_000L,5_267_000L};
        long wallOffset = 1_700_000_000_000L;
        long sleep = 80_000L;
        for (boolean wallClock : new boolean[]{true,false}) {
            VolumeInput input = new VolumeInput();
            DoublePress gesture = new DoublePress();
            for (int i=0;i<sample.length;i++) {
                long raw = sample[i] + (wallClock ? wallOffset * 1000 : 0);
                long t = sample[i] / 1000;
                int action = i % 2 == 0 ? VolumeInput.DOWN : VolumeInput.UP;
                check(input.decode(frame(raw,1,114,action)) == action, "decode " + i);
                long delay = (i % 2 == 0 ? 32 : 10);
                long ms = VolumeInput.elapsedTime(input.time(), t+wallOffset+delay, t+delay, t+sleep+delay);
                check(ms == t + sleep && VolumeInput.fresh(ms, t+sleep+delay), "event time " + i);
                check(gesture.event(action==VolumeInput.DOWN,0,ms) == (i==3 || i==7), "double " + i);
            }
        }
        VolumeInput v = new VolumeInput();
        check(v.decode(frame(1,1,115,1)) == -1, "reject other keys");
        check(v.decode(frame(1,1,114,2)) == VolumeInput.REPEAT, "hold");
        check(v.decode(frame(1,0,3,0)) == VolumeInput.CANCEL, "dropped");
        check(v.decode(frame(1,1,114,1)) == -1, "wait for sync");
        check(v.decode(frame(1,0,0,0)) == -1 && v.decode(frame(1,1,114,1)) == VolumeInput.DOWN, "sync");
        check(v.decode(new byte[8]) == VolumeInput.CANCEL, "short frame");
        check(VolumeInput.elapsedTime(1,50000,40000,45000)==-1, "stale input");
        check(!VolumeInput.fresh(10,2200) && !VolumeInput.fresh(4000,2200), "stale or future delivery");
        System.out.println("PASS: 2 double presses on both clocks, device scope, repeats, sync loss, stale data");
    }
}
