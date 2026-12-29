package cn.local.quickrecorder;

/** Pure Java: two short complete presses, 450 ms between downs, no repeats. */
public final class DoublePress {
    public enum Result {
        DOWN("按下"), RECOVERED("上次未抬起，重新计数"), FIRST("已收到一次短按"),
        REPEAT("长按连发"), CANCELED("按键被取消"), ORPHAN("缺少按下"),
        LONG("按住超过 250 ms"), SLOW("间隔超过 450 ms，重新计数"),
        COOLDOWN("触发后 1 秒内忽略"), TRIGGER("双击成立");

        public final String reason;
        Result(String reason) { this.reason = reason; }
    }

    private long first = -1, downAt = -1, lastTrigger = -1000;

    public boolean event(boolean isDown, int repeats, long time) {
        return handle(isDown, repeats, time, false) == Result.TRIGGER;
    }

    public Result handle(boolean isDown, int repeats, long time, boolean canceled) {
        if (canceled || repeats > 0 || time - lastTrigger < 1000) {
            reset();
            if (canceled) return Result.CANCELED;
            return repeats > 0 ? Result.REPEAT : Result.COOLDOWN;
        }
        if (isDown) {
            // Android may omit an UP. The next fresh DOWN starts a new gesture.
            boolean recovered = downAt >= 0;
            if (recovered) first = -1;
            downAt = time;
            return recovered ? Result.RECOVERED : Result.DOWN;
        }
        long start = downAt;
        downAt = -1;
        if (start < 0 || time < start || time - start > 250) {
            first = -1;
            return start < 0 || time < start ? Result.ORPHAN : Result.LONG;
        }
        if (first >= 0 && start >= first && start - first <= 450) {
            first = -1;
            lastTrigger = time;
            return Result.TRIGGER;
        }
        boolean slow = first >= 0;
        first = start;
        return slow ? Result.SLOW : Result.FIRST;
    }
    public void reset() { first = -1; downAt = -1; }
}
