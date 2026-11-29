package com.wearosports.smbjr;

import android.Manifest;
import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.IBinder;
import android.os.PowerManager;
import android.content.Context;
import android.content.pm.PackageManager;
import android.net.ConnectivityManager;
import android.net.LinkAddress;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.StatFs;
import android.util.Log;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URLDecoder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * ROM transfer to the watch, no internet needed. Three ways in, all running at once while the
 * transfer screen is up; whichever the player uses wins:
 * <ul>
 *   <li><b>Wi-Fi (fastest)</b>: tiny HTTP server + QR with its address. The phone/PC only has to
 *   be on the same Wi-Fi as the watch; the router does not need internet.</li>
 *   <li><b>Watch network (no router)</b>: the watch opens its own local Wi-Fi (LocalOnlyHotspot);
 *   the QR joins it, a second QR opens the page. Needs no router and no internet.</li>
 *   <li><b>Bluetooth</b>: the companion phone app sends the file through the Wear OS Data Layer
 *   ({@link RomLink}). It switches to Wi-Fi by itself when both are on the same network.</li>
 * </ul>
 * Files of one upload (e.g. .bin + .cue, or two discs) form a batch staged under
 * targetDir/.inbox and handed to {@link RomInboxConfig#install} once the last one arrives.
 * Shared across every Wear OS port; keep the copies identical except for the package.
 */
public class RomInbox {

    private static final String TAG = "RomInbox";
    /** Preferred port; if busy the next free one up to +10 is used, then any free port. */
    private static final int PORT = 8080;
    static final int PERMISSION_REQUEST = 0x5A1;

    public interface Listener {
        /** url is "http://IP:PORT"; qr is a matrix (true = dark), never null. */
        void onServerReady(String url, boolean[][] qr);
        void onProgress(int percent);
        void onFileReceived(File file);
        void onError(String msg);
        /** Watch network is up: join QR (WIFI:...) for step 1. */
        default void onHotspot(String ssid, String pass, boolean[][] joinQr) {}
        /** Watch network is off again (stopped or failed). */
        default void onHotspotOff() {}
        /** The address in the QR is gone (Wi-Fi or watch network dropped): hide the QR. */
        default void onServerLost() {}
        /** Neutral progress text (e.g. "Receiving over Bluetooth", "Preparing 40%"). */
        default void onStatus(String msg) {}
    }

    /** Progress of {@link RomInboxConfig#install} (CHD conversion can take a while). */
    public interface Progress { void update(int percent); }

    /** Install refused: key is a {@link Page} text key (or a literal message). */
    public static final class Refused extends Exception {
        public final String key;
        public Refused(String key) { super(key); this.key = key; }
    }

    private final Activity activity;
    private final File targetDir;
    private final File inboxDir;
    private final Listener listener;
    private final Handler mainHandler;
    final String lang;

    private volatile ServerSocket server;
    private volatile int boundPort = -1;
    private ConnectivityManager connectivityManager;
    private ConnectivityManager.NetworkCallback wifiCallback;
    private volatile String serverIp;
    /** IPv4 of the Wi-Fi network the watch is actually on (from its LinkProperties). */
    private volatile String wifiIp;
    private boolean autoHotspotTried = false;
    /** No Wi-Fi address after this long: open the watch's own network by itself. */
    private static final long AUTO_HOTSPOT_MS = 10000;
    private volatile String serverUrl;
    private volatile boolean running = false;
    private volatile boolean busy = false;
    private RomLink link;

    // Status polled by the page / companion after the last file of a batch.
    private volatile String state = "idle";      // idle | receiving | installing | done | error
    private volatile int statePct = 0;
    private volatile String stateMsg = "";

    // Watch network (LocalOnlyHotspot).
    private Object hotspotReservation;
    private volatile boolean hotspotWanted = false;

    public RomInbox(Activity activity, File targetDir, Listener listener) {
        this.activity = activity;
        this.targetDir = targetDir;
        this.inboxDir = new File(targetDir, ".inbox");
        this.listener = listener;
        this.mainHandler = new Handler(Looper.getMainLooper());
        this.lang = Locale.getDefault().getLanguage();
    }

    public synchronized void start() {
        if (running) return;
        running = true;
        // A transfer cut by a crash or a force-stop leaves partial files behind: drop them.
        deleteTree(inboxDir);
        new File(targetDir, "upload.part").delete();
        startServer();
        requestWifi();
        link = new RomLink(activity, this);
        link.start();
        // Keep the CPU and Wi-Fi awake while waiting/receiving, even with the screen off or locked.
        KeepAlive.start(activity);
        // Interfaces can come up late (Wi-Fi wakes on demand on watches): poll the IP for a while.
        mainHandler.postDelayed(ipPoll, 1500);
        // Nowhere to connect (no known Wi-Fi in range): open the watch's own network by itself.
        mainHandler.postDelayed(autoHotspot, AUTO_HOTSPOT_MS);
    }

    private final Runnable autoHotspot = new Runnable() {
        @Override
        public void run() {
            if (!running || autoHotspotTried || serverIp != null || busy
                    || hotspotReservation != null || hotspotWanted) return;
            autoHotspotTried = true;
            Log.i(TAG, "No Wi-Fi address: starting the watch network");
            startHotspot();
        }
    };

    public synchronized void stop() {
        running = false;
        mainHandler.removeCallbacks(ipPoll);
        mainHandler.removeCallbacks(autoHotspot);
        final ServerSocket s = server;
        server = null;
        if (s != null) {
            // Right after a successful install the page/phone still polls /status once: keep the
            // socket a few seconds so it sees "done" instead of a dropped connection.
            Runnable close = () -> { try { s.close(); } catch (IOException ignored) {} };
            if ("done".equals(state)) new Handler(Looper.getMainLooper()).postDelayed(close, 4000);
            else close.run();
        }
        releaseWifi();
        stopHotspot();
        if (link != null) { link.stop(); link = null; }
        // After a successful install the socket lingers 4 s (see above): keep awake until then.
        if ("done".equals(state)) mainHandler.postDelayed(() -> KeepAlive.stop(activity), 4500);
        else KeepAlive.stop(activity);
    }

    boolean isRunning() { return running; }
    boolean isBusy() { return busy; }
    String url() { return serverUrl; }

    private final Runnable ipPoll = new Runnable() {
        @Override
        public void run() {
            if (!running) return;
            checkAndUpdateIp();
            mainHandler.postDelayed(this, serverIp == null ? 1500 : 5000);
        }
    };

    // ---------------------------------------------------------------- Wi-Fi

    private void releaseWifi() {
        if (wifiCallback != null && connectivityManager != null) {
            try { connectivityManager.unregisterNetworkCallback(wifiCallback); } catch (Exception ignored) {}
        }
        wifiCallback = null;
        wifiIp = null;
    }

    private void requestWifi() {
        if (wifiCallback != null) return;
        connectivityManager = (ConnectivityManager) activity.getSystemService(Context.CONNECTIVITY_SERVICE);
        if (connectivityManager == null) return;
        NetworkRequest req = new NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build();
        wifiCallback = new ConnectivityManager.NetworkCallback() {
            @Override public void onAvailable(Network network) {
                String ip = ipv4(connectivityManager.getLinkProperties(network));
                if (ip != null) wifiIp = ip;
                checkAndUpdateIp();
            }
            @Override public void onLinkPropertiesChanged(Network network, LinkProperties lp) {
                wifiIp = ipv4(lp);
                checkAndUpdateIp();
            }
            @Override public void onLost(Network network) { wifiIp = null; checkAndUpdateIp(); }
        };
        // Already on Wi-Fi: take its address right away instead of waiting for the callback.
        try {
            for (Network n : connectivityManager.getAllNetworks()) {
                NetworkCapabilities caps = connectivityManager.getNetworkCapabilities(n);
                if (caps == null || !caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) continue;
                String ip = ipv4(connectivityManager.getLinkProperties(n));
                if (ip != null) { wifiIp = ip; break; }
            }
        } catch (Exception e) {
            Log.w(TAG, "getAllNetworks", e);
        }
        try {
            // Keeps Wi-Fi up on the watch (it prefers Bluetooth through the phone otherwise).
            // No internet capability required: a router without internet works too.
            connectivityManager.requestNetwork(req, wifiCallback);
        } catch (Exception e) {
            Log.w(TAG, "requestNetwork error", e);
        }
        checkAndUpdateIp();
    }

    /**
     * Address to put in the QR. The watch network (when on) wins, then the Wi-Fi network's own
     * address, then a wlan interface. Never another interface: a wrong QR is worse than a spinner.
     */
    private String currentIp() {
        if (hotspotReservation != null) {
            String ap = getLocalIpAddress(true);
            if (ap != null) return ap;
        }
        if (wifiIp != null) return wifiIp;
        return getLocalIpAddress(false);
    }

    private static String ipv4(LinkProperties lp) {
        if (lp == null) return null;
        for (LinkAddress la : lp.getLinkAddresses()) {
            InetAddress a = la.getAddress();
            if (a instanceof Inet4Address && !a.isLoopbackAddress() && !a.isLinkLocalAddress()) return a.getHostAddress();
        }
        return null;
    }

    private synchronized void checkAndUpdateIp() {
        String ip = currentIp();
        int port = boundPort;
        if (ip == null || port <= 0) {
            if (ip == null && serverUrl != null) {
                // Never leave a QR on screen that points nowhere.
                serverIp = null;
                serverUrl = null;
                final boolean ap = hotspotReservation != null || hotspotWanted;
                post(() -> {
                    if (listener == null) return;
                    listener.onServerLost();
                    if (!ap) listener.onError(Page.t(lang, "noWifi"));
                });
            }
            return;
        }
        if (ip.equals(serverIp)) return;
        serverIp = ip;
        final String url = "http://" + ip + ":" + port;
        serverUrl = url;
        final boolean[][] qr = qrMatrix(url);
        post(() -> { if (listener != null && qr != null) listener.onServerReady(url, qr); });
        if (link != null) link.announce();
    }

    void post(Runnable r) { mainHandler.post(r); }

    // ---------------------------------------------------------------- Watch network (no router)

    /** Permission the watch network needs on this Android version. */
    private static String hotspotPermission() {
        return Build.VERSION.SDK_INT >= 33 ? "android.permission.NEARBY_WIFI_DEVICES"
                : Manifest.permission.ACCESS_FINE_LOCATION;
    }

    public boolean hotspotActive() { return hotspotReservation != null; }

    /** Toggle the watch's own Wi-Fi network (for places with no router at all). */
    public void toggleHotspot() {
        if (hotspotReservation != null || hotspotWanted) { stopHotspot(); return; }
        startHotspot();
    }

    public void startHotspot() {
        if (Build.VERSION.SDK_INT < 26) { hotspotFailed(); return; }
        hotspotWanted = true;
        String perm = hotspotPermission();
        if (activity.checkSelfPermission(perm) != PackageManager.PERMISSION_GRANTED) {
            activity.requestPermissions(new String[]{perm}, PERMISSION_REQUEST);
            return;  // continues in onRequestPermissionsResult
        }
        if (listener != null) listener.onStatus(Page.t(lang, "hotspotStarting"));
        // Most watches have one Wi-Fi radio: holding a station (Wi-Fi) request makes the system
        // tear the watch network down right after it starts. Let go of it while the network is on.
        releaseWifi();
        KeepAlive.start(activity, false);
        WifiManager wm = (WifiManager) activity.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        if (wm == null) { hotspotFailed(); return; }
        try {
            wm.startLocalOnlyHotspot(new WifiManager.LocalOnlyHotspotCallback() {
                @Override
                public void onStarted(WifiManager.LocalOnlyHotspotReservation reservation) {
                    if (!running || !hotspotWanted) { reservation.close(); return; }
                    hotspotReservation = reservation;
                    String[] cred = credentials(reservation);
                    if (cred == null) { stopHotspot(); hotspotFailed(); return; }
                    String payload = "WIFI:T:WPA;S:" + wifiEsc(cred[0]) + ";P:" + wifiEsc(cred[1]) + ";;";
                    boolean[][] qr = qrMatrix(payload);
                    if (listener != null && qr != null) listener.onHotspot(cred[0], cred[1], qr);
                    serverIp = null;  // the hotspot interface brings a new address
                    checkAndUpdateIp();
                }
                @Override public void onStopped() {
                    Log.w(TAG, "LocalOnlyHotspot stopped by the system");
                    hotspotReservation = null;
                    hotspotWanted = false;
                    if (running) { requestWifi(); KeepAlive.start(activity, true); }
                    serverIp = null;  // back to the Wi-Fi address, if any
                    checkAndUpdateIp();
                    post(() -> { if (listener != null) listener.onHotspotOff(); });
                }
                @Override public void onFailed(int reason) {
                    Log.w(TAG, "LocalOnlyHotspot failed: " + reason);
                    hotspotReservation = null;
                    hotspotFailed();
                }
            }, mainHandler);
        } catch (Throwable t) {
            Log.w(TAG, "startLocalOnlyHotspot", t);
            hotspotFailed();
        }
    }

    private void hotspotFailed() {
        hotspotWanted = false;
        if (running) mainHandler.post(() -> { requestWifi(); KeepAlive.start(activity, true); });
        post(() -> {
            if (listener == null) return;
            listener.onHotspotOff();
            listener.onError(Page.t(lang, "hotspotFail"));
        });
    }

    public void stopHotspot() {
        hotspotWanted = false;
        Object r = hotspotReservation;
        hotspotReservation = null;
        if (r != null && Build.VERSION.SDK_INT >= 26) {
            try { ((WifiManager.LocalOnlyHotspotReservation) r).close(); } catch (Exception ignored) {}
            if (running) { requestWifi(); KeepAlive.start(activity, true); serverIp = null; checkAndUpdateIp(); }
            post(() -> { if (listener != null) listener.onHotspotOff(); });
        }
    }

    /** Forward Activity.onRequestPermissionsResult here. */
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        if (requestCode != PERMISSION_REQUEST || !hotspotWanted) return;
        if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) startHotspot();
        else hotspotFailed();
    }

    @SuppressWarnings("deprecation")
    private static String[] credentials(WifiManager.LocalOnlyHotspotReservation r) {
        try {
            if (Build.VERSION.SDK_INT >= 30) {
                android.net.wifi.SoftApConfiguration c = r.getSoftApConfiguration();
                String ssid = c.getSsid();
                if (ssid == null && Build.VERSION.SDK_INT >= 33 && c.getWifiSsid() != null) ssid = c.getWifiSsid().toString();
                if (ssid != null && ssid.length() > 1 && ssid.startsWith("\"") && ssid.endsWith("\"")) ssid = ssid.substring(1, ssid.length() - 1);
                return ssid == null ? null : new String[]{ssid, c.getPassphrase() == null ? "" : c.getPassphrase()};
            }
            android.net.wifi.WifiConfiguration c = r.getWifiConfiguration();
            return c == null ? null : new String[]{c.SSID, c.preSharedKey == null ? "" : c.preSharedKey};
        } catch (Exception e) {
            return null;
        }
    }

    private static String wifiEsc(String s) {
        StringBuilder b = new StringBuilder();
        for (char ch : s.toCharArray()) {
            if (ch == '\\' || ch == ';' || ch == ',' || ch == ':' || ch == '"') b.append('\\');
            b.append(ch);
        }
        return b.toString();
    }

    // ---------------------------------------------------------------- HTTP server

    private void startServer() {
        new Thread(() -> {
            ServerSocket s = bind();
            if (s == null) {
                post(() -> { if (listener != null) listener.onError(Page.t(lang, "noPort")); });
                return;
            }
            server = s;
            boundPort = s.getLocalPort();
            Log.i(TAG, "ROM inbox listening on port " + boundPort);
            checkAndUpdateIp();
            while (running && !s.isClosed()) {
                try {
                    final Socket client = s.accept();
                    client.setSoTimeout(60000);
                    new Thread(() -> handleClient(client), "RomInbox-Client").start();
                } catch (IOException e) {
                    // closed
                }
            }
        }, "RomInbox-Server").start();
    }

    private static ServerSocket bind() {
        for (int p = PORT; p <= PORT + 10; p++) {
            try {
                ServerSocket s = new ServerSocket();
                s.setReuseAddress(true);
                s.bind(new InetSocketAddress(p));
                return s;
            } catch (IOException ignored) {}
        }
        try {
            ServerSocket s = new ServerSocket();
            s.bind(new InetSocketAddress(0));
            return s;
        } catch (IOException e) {
            return null;
        }
    }

    private void handleClient(Socket client) {
        try (Socket c = client;
             InputStream in = new BufferedInputStream(c.getInputStream(), 65536);
             OutputStream out = c.getOutputStream()) {

            String header = readHeader(in);
            if (header == null) return;
            String[] lines = header.split("\r\n");
            String[] first = lines[0].split(" ");
            if (first.length < 2) return;
            String method = first[0];
            String path = first[1];

            long contentLength = -1;
            for (int i = 1; i < lines.length; i++) {
                int colon = lines[i].indexOf(':');
                if (colon > 0 && lines[i].substring(0, colon).trim().equalsIgnoreCase("content-length")) {
                    try { contentLength = Long.parseLong(lines[i].substring(colon + 1).trim()); }
                    catch (NumberFormatException ignored) {}
                }
            }

            if ("GET".equalsIgnoreCase(method) && (path.equals("/") || path.startsWith("/index") || path.startsWith("/?"))) {
                sendResponse(out, 200, "text/html; charset=utf-8", Page.html(lang).getBytes("UTF-8"));
            } else if ("GET".equalsIgnoreCase(method) && path.startsWith("/status")) {
                sendResponse(out, 200, "application/json", statusJson());
            } else if ("GET".equalsIgnoreCase(method) && path.startsWith("/have")) {
                // Resume: how many bytes of this file the watch already has.
                sendResponse(out, 200, "application/json",
                        ("{\"have\":" + have(queryParam(path, "batch"), queryParam(path, "name")) + "}").getBytes("UTF-8"));
            } else if ("POST".equalsIgnoreCase(method) && path.startsWith("/upload")) {
                Result r = accept(in, contentLength, parseLong(queryParam(path, "size")), parseLong(queryParam(path, "pos")),
                        queryParam(path, "name"), queryParam(path, "batch"),
                        "1".equals(queryParam(path, "last")),
                        parseLong(queryParam(path, "offset")), parseLong(queryParam(path, "total")),
                        false);
                sendResponse(out, r.code, "application/json", json(r));
            } else if ("GET".equalsIgnoreCase(method) && path.startsWith("/favicon")) {
                sendResponse(out, 204, "text/plain", new byte[0]);
            } else {
                sendResponse(out, 404, "text/plain", "Not Found".getBytes("UTF-8"));
            }
        } catch (Exception e) {
            Log.w(TAG, "client error", e);
        }
    }

    // ---------------------------------------------------------------- receiving (HTTP and Bluetooth)

    static final class Result {
        final int code; final boolean ok; final String msg; final boolean pending;
        /** Connection cut: the partial file is kept, resend from {@link #have}. */
        boolean retry; long have;
        Result(int code, boolean ok, String msg, boolean pending) { this.code = code; this.ok = ok; this.msg = msg; this.pending = pending; }
    }

    /** Bytes of batch/name already staged (0 if none): where a resumed upload continues. */
    long have(String batch, String name) {
        if (batch == null || batch.isEmpty()) batch = "single";
        File f = new File(new File(inboxDir, safe(batch)), safe(name).isEmpty() ? "upload.bin" : safe(name));
        return f.isFile() ? f.length() : 0;
    }

    /**
     * One file of a batch. Streams it into the staging folder; when it is the last one, the batch
     * is installed on a background thread and the result is reported through /status (pending=true).
     */
    Result accept(InputStream in, long length, long size, long pos, String name, String batch, boolean last,
                  long offset, long total, boolean bluetooth) {
        if (name == null) name = "";
        if (batch == null || batch.isEmpty()) batch = "single";
        if (pos < 0) pos = 0;
        if (size <= 0) size = pos + length;  // older clients: one request per file, no resume
        if (total <= 0) total = size;
        synchronized (lock) {
            // The last file already arrived and the answer got lost in a dropped connection:
            // the sender retries it; point it to /status instead of installing twice.
            if (batch.equals(installedBatch)) {
                return new Result(200, true, stateMsg, true);
            }
            // A batch abandoned halfway (page closed) must not lock the inbox forever.
            boolean stale = busy && !"installing".equals(state) && System.currentTimeMillis() - lastActivity > 120000;
            if (busy && !stale && (receivingNow || !batch.equals(currentBatch))) {
                return new Result(409, false, Page.t(lang, "busy"), false);
            }
            if (stale && currentBatch != null && !batch.equals(currentBatch)) deleteTree(new File(inboxDir, safe(currentBatch)));
            busy = true;
            receivingNow = true;
            currentBatch = batch;
            lastActivity = System.currentTimeMillis();
        }
        try {
            return acceptLocked(in, length, size, pos, name, batch, last, offset, total, bluetooth);
        } finally {
            receivingNow = false;
            lastActivity = System.currentTimeMillis();
        }
    }

    private final Object lock = new Object();
    private volatile boolean receivingNow = false;
    private volatile long lastActivity = 0;

    private Result acceptLocked(InputStream in, long length, long size, long pos, String name, String batch, boolean last,
                                long offset, long total, boolean bluetooth) {
        if (length < 0 || (length == 0 && pos == 0) || pos + length != size || size > RomInboxConfig.MAX_UPLOAD || !RomInboxConfig.wants(name, size)) {
            final String err = Page.t(lang, RomInboxConfig.refuseKey(name, size));
            post(() -> { if (listener != null) listener.onError(err); });
            abandon(batch);
            return new Result(413, false, err, false);
        }
        if (freeBytes() < length + RomInboxConfig.extraSpace(name, size) + (8L << 20)) {
            final String err = Page.t(lang, "noSpace");
            post(() -> { if (listener != null) listener.onError(err); });
            abandon(batch);
            return new Result(507, false, err, false);
        }
        final String via = Page.t(lang, bluetooth ? "viaBt" : "viaWifi");
        File dir = new File(inboxDir, safe(batch));
        dir.mkdirs();
        File dest = new File(dir, safe(name).isEmpty() ? "upload.bin" : safe(name));
        if (pos > 0 && (!dest.isFile() || dest.length() < pos)) {
            // Resume from a position we do not have: tell the sender where to restart.
            Result r = new Result(409, false, Page.t(lang, "cut"), false);
            r.retry = true;
            r.have = dest.isFile() ? dest.length() : 0;
            return r;
        }
        state = "receiving";
        stateMsg = "";
        boolean okFile = receive(in, length, dest, pos, offset, total, via);
        if (!okFile) {
            // Connection cut (Wi-Fi blip, phone locked, Bluetooth hiccup): keep what arrived so the
            // sender can resume. An abandoned batch is dropped by the stale check in accept().
            Result r = new Result(500, false, Page.t(lang, "cut"), false);
            r.retry = true;
            r.have = dest.isFile() ? dest.length() : 0;
            post(() -> { if (listener != null) listener.onStatus(Page.t(lang, "cut")); });
            return r;
        }
        if (!last) return new Result(200, true, "", false);
        installAsync(dir);
        return new Result(200, true, Page.t(lang, "installing"), true);
    }

    private volatile String currentBatch;

    /** Drops a batch that failed halfway and frees the inbox. */
    private void abandon(String batch) {
        deleteTree(new File(inboxDir, safe(batch)));
        busy = false;
        currentBatch = null;
    }

    private volatile String installedBatch;

    private void installAsync(final File dir) {
        installedBatch = currentBatch;
        state = "installing";
        statePct = 0;
        stateMsg = Page.t(lang, "installing");
        post(() -> { if (listener != null) listener.onStatus(Page.t(lang, "installing")); });
        new Thread(() -> {
            File result = null;
            String err = null;
            try {
                File[] files = dir.listFiles();
                List<File> staged = new ArrayList<>();
                if (files != null) Collections.addAll(staged, files);
                Collections.sort(staged);
                targetDir.mkdirs();
                result = RomInboxConfig.install(staged, targetDir, pct -> {
                    statePct = pct;
                    final String m = Page.t(lang, "installing") + " " + pct + "%";
                    stateMsg = m;
                    post(() -> { if (listener != null) listener.onStatus(m); });
                });
            } catch (Refused r) {
                err = Page.t(lang, r.key);
            } catch (Throwable t) {
                Log.e(TAG, "install failed", t);
                err = Page.t(lang, "cut");
            } finally {
                deleteTree(dir);
                busy = false;
                currentBatch = null;
            }
            if (err != null || result == null) {
                final String e = err != null ? err : Page.t(lang, "notRom");
                state = "error";
                stateMsg = e;
                post(() -> { if (listener != null) listener.onError(e); });
                if (link != null) link.result(false, e);
            } else {
                final File f = result;
                state = "done";
                statePct = 100;
                stateMsg = Page.t(lang, "okGame");
                post(() -> { if (listener != null) listener.onFileReceived(f); });
                if (link != null) link.result(true, stateMsg);
            }
        }, "RomInbox-Install").start();
    }

    private byte[] statusJson() {
        String s = "{\"state\":\"" + state + "\",\"pct\":" + statePct + ",\"msg\":\"" + jesc(stateMsg) + "\"}";
        try { return s.getBytes("UTF-8"); } catch (Exception e) { return s.getBytes(); }
    }

    private long freeBytes() {
        try {
            targetDir.mkdirs();
            return new StatFs(targetDir.getAbsolutePath()).getAvailableBytes();
        } catch (Exception e) {
            return Long.MAX_VALUE;
        }
    }

    private boolean receive(InputStream in, long length, File dest, long pos, long offset, long total, String via) {
        int lastPct = -1;
        try (java.io.RandomAccessFile fos = new java.io.RandomAccessFile(dest, "rw")) {
            fos.setLength(pos);
            fos.seek(pos);
            byte[] buf = new byte[65536];
            long done = 0;
            long t0 = System.nanoTime();
            while (done < length) {
                int n = in.read(buf, 0, (int) Math.min(buf.length, length - done));
                if (n < 0) break;
                fos.write(buf, 0, n);
                done += n;
                final int pct = (int) ((offset + pos + done) * 100 / Math.max(1, total));
                if (pct != lastPct) {
                    lastPct = pct;
                    statePct = pct;
                    double secs = (System.nanoTime() - t0) / 1e9;
                    final String speed = secs > 0.5 ? String.format(Locale.ROOT, " · %.1f MB/s", done / secs / 1048576.0) : "";
                    post(() -> {
                        if (listener == null) return;
                        listener.onProgress(pct);
                        listener.onStatus(via + speed);
                    });
                }
            }
            if (done < length) return false;
            fos.getFD().sync();
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    // ---------------------------------------------------------------- helpers

    static String safe(String name) {
        String n = name == null ? "" : name;
        int slash = Math.max(n.lastIndexOf('/'), n.lastIndexOf('\\'));
        if (slash >= 0) n = n.substring(slash + 1);
        n = n.replaceAll("[^A-Za-z0-9._ ()\\-\\[\\]]", "_");
        while (n.startsWith(".")) n = n.substring(1);
        return n.length() > 120 ? n.substring(n.length() - 120) : n;
    }

    static void deleteTree(File f) {
        if (f == null || !f.exists()) return;
        File[] kids = f.listFiles();
        if (kids != null) for (File k : kids) deleteTree(k);
        f.delete();
    }

    private static long parseLong(String s) {
        try { return s == null || s.isEmpty() ? 0 : Long.parseLong(s); } catch (NumberFormatException e) { return 0; }
    }

    static String queryParam(String path, String key) {
        int q = path.indexOf('?');
        if (q < 0) return "";
        for (String kv : path.substring(q + 1).split("&")) {
            int eq = kv.indexOf('=');
            if (eq > 0 && kv.substring(0, eq).equals(key)) {
                try { return URLDecoder.decode(kv.substring(eq + 1), "UTF-8"); } catch (Exception e) { return ""; }
            }
        }
        return "";
    }

    private static String readHeader(InputStream in) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        int state = 0;
        while (baos.size() < 16384) {
            int c = in.read();
            if (c < 0) return null;
            baos.write(c);
            if ((state == 0 || state == 2) && c == '\r') state++;
            else if ((state == 1 || state == 3) && c == '\n') state++;
            else state = (c == '\r') ? 1 : 0;
            if (state == 4) return baos.toString("ISO-8859-1");
        }
        return null;
    }

    private static void sendResponse(OutputStream out, int code, String type, byte[] body) throws IOException {
        String head = "HTTP/1.1 " + code + (code < 300 ? " OK" : " Error") + "\r\n"
                + "Content-Type: " + type + "\r\n"
                + "Content-Length: " + body.length + "\r\n"
                + "Cache-Control: no-store\r\n"
                + "Connection: close\r\n\r\n";
        out.write(head.getBytes("ISO-8859-1"));
        out.write(body);
        out.flush();
    }

    static String jesc(String s) {
        return s == null ? "" : s.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private static byte[] json(Result r) {
        String s = "{\"ok\":" + r.ok + ",\"pending\":" + r.pending + ",\"retry\":" + r.retry
                + ",\"have\":" + r.have + ",\"msg\":\"" + jesc(r.msg) + "\"}";
        try { return s.getBytes("UTF-8"); } catch (Exception e) { return s.getBytes(); }
    }

    /**
     * Interface scan. hotspot=true: the watch network's interface (ap*, swlan*, softap*, or a second
     * wlan when wlan0 is the station). hotspot=false: wlan0-style station interface only.
     */
    private static String getLocalIpAddress(boolean hotspot) {
        try {
            String wlan = null, wlanOther = null, ap = null;
            for (NetworkInterface nif : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!nif.isUp() || nif.isLoopback()) continue;
                String n = nif.getName();
                for (InetAddress addr : Collections.list(nif.getInetAddresses())) {
                    if (!(addr instanceof Inet4Address) || addr.isLoopbackAddress() || addr.isLinkLocalAddress()) continue;
                    String a = addr.getHostAddress();
                    if (n.startsWith("ap") || n.startsWith("swlan") || n.startsWith("softap")) { if (ap == null) ap = a; }
                    else if (n.equals("wlan0")) wlan = a;
                    else if (n.startsWith("wlan") && wlanOther == null) wlanOther = a;
                }
            }
            if (hotspot) return ap != null ? ap : (wlanOther != null ? wlanOther : wlan);
            return wlan != null ? wlan : wlanOther;
        } catch (Exception ignored) {}
        return null;
    }

    static boolean[][] qrMatrix(String content) {
        try {
            Map<EncodeHintType, Object> hints = new EnumMap<>(EncodeHintType.class);
            hints.put(EncodeHintType.MARGIN, 0);
            hints.put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M);
            hints.put(EncodeHintType.CHARACTER_SET, "UTF-8");
            // size 1 -> zxing returns the bare module matrix; the view scales it crisply.
            BitMatrix m = new QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, 1, 1, hints);
            int w = m.getWidth(), h = m.getHeight();
            boolean[][] out = new boolean[h][w];
            for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) out[y][x] = m.get(x, y);
            return out;
        } catch (Exception e) {
            Log.e(TAG, "QR generation failed", e);
            return null;
        }
    }

    // ---------------------------------------------------------------- keep alive

    /**
     * Foreground service that only holds a partial wake lock and a Wi-Fi lock while the transfer
     * screen is up, so a locked or dark watch keeps its Wi-Fi, its watch network and the upload
     * going. Declare it in the manifest as ".RomInbox$KeepAlive" with
     * foregroundServiceType="dataSync".
     */
    public static class KeepAlive extends Service {
        private static final String CHANNEL = "rom_transfer";
        private PowerManager.WakeLock wake;
        private WifiManager.WifiLock wifi;

        static void start(Context c) { start(c, true); }

        /** wifiLock=false while the watch network is on: a Wi-Fi lock makes Wear OS turn the
         *  station back on, which takes the watch network down. */
        static void start(Context c, boolean wifiLock) {
            try {
                Intent i = new Intent(c, KeepAlive.class).putExtra("wifiLock", wifiLock);
                if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i); else c.startService(i);
            } catch (Exception e) {
                Log.w(TAG, "KeepAlive start", e);
            }
        }

        static void stop(Context c) {
            try { c.stopService(new Intent(c, KeepAlive.class)); } catch (Exception ignored) {}
        }

        @Override
        @SuppressWarnings("deprecation")
        public int onStartCommand(Intent intent, int flags, int startId) {
            boolean pt = Locale.getDefault().getLanguage().equals("pt");
            Notification.Builder b;
            if (Build.VERSION.SDK_INT >= 26) {
                NotificationManager nm = getSystemService(NotificationManager.class);
                if (nm != null) nm.createNotificationChannel(new NotificationChannel(CHANNEL,
                        pt ? "Envio da ROM" : "ROM transfer", NotificationManager.IMPORTANCE_LOW));
                b = new Notification.Builder(this, CHANNEL);
            } else {
                b = new Notification.Builder(this);
            }
            Notification n = b.setSmallIcon(getApplicationInfo().icon)
                    .setContentTitle(RomInboxConfig.GAME)
                    .setContentText(pt ? "Aguardando a ROM" : "Waiting for the ROM")
                    .setOngoing(true)
                    .build();
            try {
                if (Build.VERSION.SDK_INT >= 29) startForeground(0x5A2, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
                else startForeground(0x5A2, n);
            } catch (Exception e) {
                Log.w(TAG, "startForeground", e);
            }
            if (wake == null) {
                PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
                if (pm != null) {
                    wake = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, getPackageName() + ":rom-transfer");
                    wake.setReferenceCounted(false);
                    wake.acquire(2 * 60 * 60 * 1000L);
                }
            }
            boolean wantWifiLock = intent == null || intent.getBooleanExtra("wifiLock", true);
            if (!wantWifiLock && wifi != null) {
                if (wifi.isHeld()) wifi.release();
                wifi = null;
            }
            if (wantWifiLock && wifi == null) {
                WifiManager wm = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
                if (wm != null) {
                    wifi = wm.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, getPackageName() + ":rom-transfer");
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
}
