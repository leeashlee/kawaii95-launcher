package com.kawaii95.systembar;

import android.app.AlarmManager;
import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.os.BatteryManager;
import android.provider.Settings;
import android.telephony.ServiceState;
import android.telephony.SignalStrength;
import android.telephony.TelephonyCallback;
import android.telephony.TelephonyManager;

import java.util.ArrayList;

import de.robv.android.xposed.XposedBridge;

/**
 * What the tray shows, read the same way as the launcher's PhoneStatus.kt. One instance for the
 * whole SystemUI process; it runs as long as SystemUI does (the status bar is always there).
 */
final class Status {
    int batteryPct = 0;
    boolean charging;
    /** Wi-Fi bars 0..3, or -1 when not on Wi-Fi. */
    int wifiLevel = -1;
    int cellLevel = 0;
    boolean simPresent = true;
    boolean inService = true;
    boolean airplane, dnd, alarmSet;
    /** AudioManager.RINGER_MODE_*: silent shows the mute glyph, vibrate the vibrate glyph. */
    int ringer = android.media.AudioManager.RINGER_MODE_NORMAL;
    /** Wired or USB headphones plugged in (Bluetooth keeps SystemUI's own icon). */
    boolean headset;

    private static Status instance;
    private final ArrayList<Runnable> listeners = new ArrayList<>();
    private final Context c;

    static Status get(Context ctx) {
        if (instance == null) {
            instance = new Status(ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx);
            instance.start();
        }
        return instance;
    }

    private Status(Context c) {
        this.c = c;
    }

    void listen(Runnable r) {
        listeners.add(r);
    }

    private void changed() {
        for (Runnable r : listeners) r.run();
    }

    private void readStatic() {
        try {
            TelephonyManager tm = c.getSystemService(TelephonyManager.class);
            simPresent = tm.getSimState() != TelephonyManager.SIM_STATE_ABSENT;
        } catch (Throwable ignored) {}
        airplane = Settings.Global.getInt(c.getContentResolver(), Settings.Global.AIRPLANE_MODE_ON, 0) == 1;
        try {
            dnd = c.getSystemService(NotificationManager.class).getCurrentInterruptionFilter()
                    > NotificationManager.INTERRUPTION_FILTER_ALL;
        } catch (Throwable ignored) {}
        readHeadset();
        try {
            ringer = c.getSystemService(android.media.AudioManager.class).getRingerMode();
        } catch (Throwable ignored) {}
        try {
            alarmSet = c.getSystemService(AlarmManager.class).getNextAlarmClock() != null;
        } catch (Throwable ignored) {}
    }

    void readHeadset() {
        boolean h = false;
        try {
            for (android.media.AudioDeviceInfo d : c.getSystemService(android.media.AudioManager.class)
                    .getDevices(android.media.AudioManager.GET_DEVICES_OUTPUTS)) {
                int t = d.getType();
                if (t == android.media.AudioDeviceInfo.TYPE_WIRED_HEADSET
                        || t == android.media.AudioDeviceInfo.TYPE_WIRED_HEADPHONES
                        || t == android.media.AudioDeviceInfo.TYPE_USB_HEADSET) h = true;
            }
        } catch (Throwable ignored) {}
        headset = h;
    }

    private void readBattery(Intent i) {
        if (i == null) return;
        int level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        int st = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
        if (level >= 0 && scale > 0) batteryPct = level * 100 / scale;
        charging = st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL;
    }

    static int wifiBars(int rssi) {
        if (rssi == NetworkCapabilities.SIGNAL_STRENGTH_UNSPECIFIED) return 3;
        if (rssi >= -55) return 3;
        if (rssi >= -67) return 2;
        if (rssi >= -78) return 1;
        return 0;
    }

    private void start() {
        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_BATTERY_CHANGED);
        f.addAction(Intent.ACTION_AIRPLANE_MODE_CHANGED);
        f.addAction(NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED);
        f.addAction(AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED);
        f.addAction("android.intent.action.SIM_STATE_CHANGED");
        f.addAction(android.media.AudioManager.RINGER_MODE_CHANGED_ACTION);
        f.addAction(android.media.AudioManager.ACTION_HEADSET_PLUG);
        f.addAction("android.media.INTERNAL_RINGER_MODE_CHANGED_ACTION");
        Intent sticky = c.registerReceiver(new Receiver(this), f, Context.RECEIVER_EXPORTED);
        readStatic();
        readBattery(sticky);
        try {
            TelephonyManager tm = c.getSystemService(TelephonyManager.class);
            SignalStrength s = tm.getSignalStrength();
            if (s != null) cellLevel = Math.max(0, Math.min(4, s.getLevel()));
            tm.registerTelephonyCallback(c.getMainExecutor(), new Phone(this));
        } catch (Throwable t) {
            XposedBridge.log("k95bar: telephony " + t);
        }
        try {
            NetworkRequest req = new NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build();
            c.getSystemService(ConnectivityManager.class).registerNetworkCallback(req, new Wifi(this),
                    new android.os.Handler(c.getMainLooper()));
        } catch (Throwable t) {
            XposedBridge.log("k95bar: wifi " + t);
        }
        try {
            c.getSystemService(android.media.AudioManager.class).registerAudioDeviceCallback(new Devices(this),
                    new android.os.Handler(c.getMainLooper()));
        } catch (Throwable t) {
            XposedBridge.log("k95bar: audio " + t);
        }
        changed();
    }

    static final class Devices extends android.media.AudioDeviceCallback {
        private final Status s;

        Devices(Status s) {
            this.s = s;
        }

        @Override
        public void onAudioDevicesAdded(android.media.AudioDeviceInfo[] added) {
            s.readHeadset();
            s.changed();
        }

        @Override
        public void onAudioDevicesRemoved(android.media.AudioDeviceInfo[] removed) {
            s.readHeadset();
            s.changed();
        }
    }

    static final class Receiver extends BroadcastReceiver {
        private final Status s;

        Receiver(Status s) {
            this.s = s;
        }

        @Override
        public void onReceive(Context c, Intent i) {
            if (Intent.ACTION_BATTERY_CHANGED.equals(i.getAction())) s.readBattery(i);
            else s.readStatic();
            s.changed();
        }
    }

    static final class Phone extends TelephonyCallback
            implements TelephonyCallback.SignalStrengthsListener, TelephonyCallback.ServiceStateListener {
        private final Status s;

        Phone(Status s) {
            this.s = s;
        }

        @Override
        public void onSignalStrengthsChanged(SignalStrength ss) {
            s.cellLevel = Math.max(0, Math.min(4, ss.getLevel()));
            s.changed();
        }

        @Override
        public void onServiceStateChanged(ServiceState st) {
            s.inService = st.getState() == ServiceState.STATE_IN_SERVICE;
            s.changed();
        }
    }

    static final class Wifi extends ConnectivityManager.NetworkCallback {
        private final Status s;

        Wifi(Status s) {
            this.s = s;
        }

        @Override
        public void onCapabilitiesChanged(Network n, NetworkCapabilities caps) {
            s.wifiLevel = wifiBars(caps.getSignalStrength());
            s.changed();
        }

        @Override
        public void onLost(Network n) {
            s.wifiLevel = -1;
            s.changed();
        }
    }
}
