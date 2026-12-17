package com.pamcal.net;

import android.net.wifi.WifiConfiguration;
import android.os.IBinder;
import android.os.ResultReceiver;

import java.lang.reflect.Method;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Starts and stops the open "PamCal" Wi-Fi through Android's own tethering, which an app may not
 * do. [NamedWifi] runs this class as the system user, through root:
 *
 * <pre>su 1000 -c "CLASSPATH=&lt;PamCal's apk&gt; app_process /system/bin com.pamcal.net.RootWifiMain up PamCal"</pre>
 *
 * Android 8.1 lets only the system user change the stored hotspot settings ("App not allowed to
 * read or update stored WiFi AP config" for root), and its tethering call must name a package
 * that belongs to the caller, which for the system user is "android".
 *
 * <ul>
 * <li>{@code up NAME}: stores an open network called NAME as the hotspot settings, starts Wi-Fi
 * tethering, waits until the access point is up, then puts the old hotspot settings back (the
 * running access point keeps NAME). Prints "ok" and exits 0, or prints why and exits 1 with
 * tethering stopped.</li>
 * <li>{@code down}: stops Wi-Fi tethering. Prints "ok".</li>
 * </ul>
 *
 * Plain Java with no Kotlin, so it starts quickly outside an app. README, "Use my phone: the
 * PamCal Wi-Fi".
 */
public final class RootWifiMain {
    private static final int TETHERING_WIFI = 0;
    private static final int AP_STATE_ENABLED = 13;
    private static final String CALLER = "android";

    private RootWifiMain() {}

    public static void main(String[] args) {
        int code;
        try {
            if (args.length >= 2 && args[0].equals("up")) code = up(args[1]);
            else if (args.length >= 1 && args[0].equals("down")) code = down();
            else { System.out.println("usage: up NAME | down"); code = 2; }
        } catch (Throwable t) {
            Throwable c = t.getCause() != null ? t.getCause() : t;
            System.out.println("failed: " + c);
            code = 1;
        }
        System.out.flush();
        System.exit(code);
    }

    private static int up(String ssid) throws Exception {
        Object wifi = service("wifi", "android.net.wifi.IWifiManager$Stub");
        Object conn = service("connectivity", "android.net.IConnectivityManager$Stub");
        Object old = method(wifi, "getWifiApConfiguration").invoke(wifi);

        WifiConfiguration open = new WifiConfiguration();
        open.SSID = ssid;
        open.allowedKeyManagement.set(WifiConfiguration.KeyMgmt.NONE);
        method(wifi, "setWifiApConfiguration").invoke(wifi, open);
        try {
            final int[] result = {-1};
            final CountDownLatch answered = new CountDownLatch(1);
            ResultReceiver receiver = new ResultReceiver(null) {
                @Override
                protected void onReceiveResult(int resultCode, android.os.Bundle data) {
                    result[0] = resultCode;
                    answered.countDown();
                }
            };
            Method start = method(conn, "startTethering");
            if (start.getParameterTypes().length == 4) start.invoke(conn, TETHERING_WIFI, receiver, false, CALLER);
            else start.invoke(conn, TETHERING_WIFI, receiver, false);
            if (!answered.await(10, TimeUnit.SECONDS)) return fail(conn, "tethering did not answer");
            if (result[0] != 0) return fail(conn, "tethering refused: " + result[0]);
            Method state = method(wifi, "getWifiApEnabledState");
            long until = System.currentTimeMillis() + 10_000;
            while ((Integer) state.invoke(wifi) != AP_STATE_ENABLED) {
                if (System.currentTimeMillis() > until) return fail(conn, "access point did not come up");
                Thread.sleep(200);
            }
            System.out.println("ok");
            return 0;
        } finally {
            // The running access point keeps the open settings; the stored ones go back as they were.
            if (old != null) method(wifi, "setWifiApConfiguration").invoke(wifi, old);
        }
    }

    private static int down() throws Exception {
        Object conn = service("connectivity", "android.net.IConnectivityManager$Stub");
        stop(conn);
        System.out.println("ok");
        return 0;
    }

    private static int fail(Object conn, String why) throws Exception {
        stop(conn);
        System.out.println("failed: " + why);
        return 1;
    }

    private static void stop(Object conn) throws Exception {
        Method stop = method(conn, "stopTethering");
        if (stop.getParameterTypes().length == 2) stop.invoke(conn, TETHERING_WIFI, CALLER);
        else stop.invoke(conn, TETHERING_WIFI);
    }

    private static Object service(String name, String stub) throws Exception {
        IBinder b = (IBinder) Class.forName("android.os.ServiceManager").getMethod("getService", String.class).invoke(null, name);
        if (b == null) throw new IllegalStateException("no " + name + " service");
        return Class.forName(stub).getMethod("asInterface", IBinder.class).invoke(null, b);
    }

    private static Method method(Object o, String name) {
        for (Method m : o.getClass().getMethods()) if (m.getName().equals(name)) return m;
        throw new IllegalStateException("no " + name);
    }
}
