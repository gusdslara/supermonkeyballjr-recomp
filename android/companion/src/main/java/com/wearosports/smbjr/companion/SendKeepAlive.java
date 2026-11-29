package com.wearosports.smbjr.companion;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;
import android.util.Log;

import java.util.Locale;

/**
 * Keeps the phone awake (CPU + Wi-Fi) while a ROM is being sent, so locking the phone or the
 * screen timing out does not cut the transfer. Foreground service of type dataSync; it only
 * holds locks, the sending itself runs in {@link RomSenderActivity}'s worker thread.
 */
public class SendKeepAlive extends Service {
    private static final String CHANNEL = "rom_send";
    private PowerManager.WakeLock wake;
    private WifiManager.WifiLock wifi;

    static void start(Context c) {
        try {
            Intent i = new Intent(c, SendKeepAlive.class);
            if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i); else c.startService(i);
        } catch (Exception e) {
            Log.w("SendKeepAlive", "start", e);
        }
    }

    static void stop(Context c) {
        try { c.stopService(new Intent(c, SendKeepAlive.class)); } catch (Exception ignored) {}
    }

    @Override
    @SuppressWarnings("deprecation")
    public int onStartCommand(Intent intent, int flags, int startId) {
        boolean pt = Locale.getDefault().getLanguage().equals("pt");
        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm != null) nm.createNotificationChannel(new NotificationChannel(CHANNEL,
                    pt ? "Envio para o relógio" : "Sending to the watch", NotificationManager.IMPORTANCE_LOW));
            b = new Notification.Builder(this, CHANNEL);
        } else {
            b = new Notification.Builder(this);
        }
        Notification n = b.setSmallIcon(getApplicationInfo().icon)
                .setContentTitle(getString(R.string.rominbox_game))
                .setContentText(pt ? "Enviando a ROM para o relógio" : "Sending the ROM to the watch")
                .setOngoing(true)
                .build();
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(0x5A3, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
            else startForeground(0x5A3, n);
        } catch (Exception e) {
            Log.w("SendKeepAlive", "startForeground", e);
        }
        if (wake == null) {
            PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
            if (pm != null) {
                wake = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, getPackageName() + ":rom-send");
                wake.setReferenceCounted(false);
                wake.acquire(2 * 60 * 60 * 1000L);
            }
        }
        if (wifi == null) {
            WifiManager wm = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            if (wm != null) {
                wifi = wm.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, getPackageName() + ":rom-send");
                wifi.setReferenceCounted(false);
                wifi.acquire();
            }
        }
        return START_NOT_STICKY;
    }

    @Override
    public void onDestroy() {
        if (wake != null && wake.isHeld()) wake.release();
        if (wifi != null && wifi.isHeld()) wifi.release();
        wake = null;
        wifi = null;
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}
