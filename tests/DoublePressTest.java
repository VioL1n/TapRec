import cn.local.quickrecorder.DoublePress;
import cn.local.quickrecorder.DoublePress.Result;
public class DoublePressTest {
    static void check(boolean x,String name) { if(!x) throw new AssertionError(name); }
    static boolean tap(DoublePress d, long t) {
        check(!d.event(true,0,t), "never trigger on down");
        return d.event(false,0,t+60);
    }
    public static void main(String[] args) {
        DoublePress d = new DoublePress();
        check(!d.event(true,0,100),"first down"); check(!d.event(false,0,150),"first up");
        check(!d.event(true,0,300),"second down"); check(d.event(false,0,350),"double tap");
        check(!d.event(true,0,450),"bounce down"); check(!d.event(false,0,500),"bounce up");
        check(!d.event(true,0,550),"bounce2 down"); check(!d.event(false,0,600),"cooldown");
        d.reset(); d.event(true,0,2000); d.event(true,1,2100); check(!d.event(false,0,2400),"hold");
        d.event(true,0,2500); check(!d.event(false,0,2550),"after hold");
        d.reset(); d.event(true,0,3000); d.event(false,0,3050); d.event(true,0,3600); check(!d.event(false,0,3650),"slow taps");
        d.reset(); check(!d.event(false,0,4000),"orphan up");
        d.event(true,0,4100); d.event(false,0,4150); d.reset(); d.event(true,0,4250); check(!d.event(false,0,4300),"reset");
        for (int gap : new int[]{80, 220, 3000, 60000}) {
            d = new DoublePress();
            d.event(true,0,100);
            check(d.handle(true,0,100+gap,false)==Result.RECOVERED, "missing UP");
            check(!d.event(false,0,160+gap), "incomplete tap is discarded");
            check(tap(d,310+gap), "first valid pair after missing UP");
        }
        d = new DoublePress();
        d.event(true,0,100); d.event(true,1,140);
        check(!d.event(false,0,180) && !tap(d,260), "early repeat is not a tap");
        d.reset();
        check(!tap(d,500), "first tap");
        d.event(true,0,660);
        check(d.handle(false,0,705,true)==Result.CANCELED && !tap(d,810), "canceled release");
        check(!d.event(false,0,910) && !tap(d,1000), "orphan clears previous tap");
        check(tap(d,1200), "valid double after orphan");
        check(!tap(d,2090) && !tap(d,2300), "cooldown tap cannot seed a double");
        check(tap(d,2490), "next double after cooldown");
        d = new DoublePress();
        d.event(true,0,10); check(!d.event(false,0,260), "250ms accepted");
        check(tap(d,460), "450ms accepted");
        check(!tap(d,1520) && !tap(d,1971), "451ms not accepted");
        check(tap(d,2250), "slow second tap seeds a fresh pair");
        d.event(true,0,4000); check(!d.event(false,0,4251) && !tap(d,4400), "251ms rejected");
        System.out.println("PASS: normal, missing UP, repeats, hold, cancellation, cooldown, timing boundaries, orphan UP, reset");
    }
}
