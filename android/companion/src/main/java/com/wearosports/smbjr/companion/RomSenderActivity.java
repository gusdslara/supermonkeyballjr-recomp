package com.wearosports.smbjr.companion;

import android.app.Activity;
import android.content.ClipData;
import android.content.Intent;
import android.content.res.Configuration;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Parcelable;
import android.provider.OpenableColumns;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import com.google.android.gms.tasks.Tasks;
import com.google.android.gms.wearable.ChannelClient;
import com.google.android.gms.wearable.MessageClient;
import com.google.android.gms.wearable.MessageEvent;
import com.google.android.gms.wearable.Node;
import com.google.android.gms.wearable.Wearable;

import org.json.JSONObject;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

/**
 * Companion phone app: sends the player's own ROM / disc image to the watch.
 * Route picked automatically, fastest first:
 *   1. Wi-Fi: when the watch reports an address the phone can reach (same Wi-Fi or the watch's
 *      own network), plain HTTP straight to the watch (several MB/s).
 *   2. Bluetooth: Wear OS Data Layer channel over the link the phone already has with the watch.
 *      Works with no Wi-Fi and no internet; slower, fine for cartridge ROMs.
 * Nothing is uploaded anywhere else. Must share applicationId and signing key with the watch app.
 */
public class RomSenderActivity extends Activity implements MessageClient.OnMessageReceivedListener {

    private static final int PICK = 41;
    private static final String HELLO = "/rominbox/hello";
    private static final String STATE = "/rominbox/state";
    private static final String FILE = "/rominbox/file";
    private static final String RESULT = "/rominbox/result";

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final boolean pt = Locale.getDefault().getLanguage().equals("pt");

    private TextView watchLine, watchSub, fileList, status, route, intro;
    private ProgressBar bar;
    private Button pick;
    private View dot;

    private volatile String nodeId, nodeName;
    private volatile JSONObject watchState;
    private volatile boolean sending;
    private volatile boolean resumed;
    private volatile JSONObject lastResult;
    private final Object resultLock = new Object();
    private List<Uri> pending;

    private String t(String ptText, String enText) { return pt ? ptText : enText; }

    // ------------------------------------------------------------------ UI

    private boolean night() {
        return (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }

    private int c(String token) {
        boolean n = night();
        switch (token) {
            case "bg": return n ? 0xFF0E0E10 : 0xFFF6F6F7;
            case "card": return n ? 0xFF18181C : 0xFFFFFFFF;
            case "fg": return n ? 0xFFF2F2F3 : 0xFF141416;
            case "muted": return n ? 0xFFA3A3AB : 0xFF5C5C66;
            case "line": return n ? 0xFF2A2A30 : 0xFFDCDCE0;
            case "ok": return n ? 0xFF3CCF6E : 0xFF16853F;
            case "err": return n ? 0xFFFF6B5E : 0xFFC42B1C;
            default: return 0xFF888888;
        }
    }

    private int accent() { return getResources().getColor(R.color.rominbox_accent, getTheme()); }

    private int dp(float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    private TextView text(float sp, int color, boolean bold) {
        TextView v = new TextView(this);
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        v.setTextColor(color);
        v.setLineSpacing(0, 1.2f);
        if (bold) v.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        return v;
    }

    private GradientDrawable round(int fill, int stroke, float radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        d.setCornerRadius(dp(radius));
        if (stroke != 0) d.setStroke(dp(1), stroke);
        return d;
    }

    private void buildUi() {
        getWindow().setStatusBarColor(c("bg"));
        getWindow().setNavigationBarColor(c("bg"));
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(c("bg"));
        scroll.setFillViewport(true);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(20), dp(40), dp(20), dp(24));
        scroll.addView(col, new ViewGroup.LayoutParams(-1, -2));

        TextView eyebrow = text(13, night() ? accent() : c("muted"), true);
        eyebrow.setText(getString(R.string.rominbox_game).toUpperCase(Locale.ROOT));
        eyebrow.setLetterSpacing(0.08f);
        col.addView(eyebrow);
        TextView h1 = text(26, c("fg"), true);
        h1.setText(t("Enviar para o relógio", "Send to your watch"));
        h1.setPadding(0, dp(4), 0, dp(8));
        col.addView(h1);
        TextView hint = intro = text(15, c("muted"), false);
        hint.setText(t("Escolha o arquivo do seu jogo. Ele vai direto para o relógio: pelo Wi-Fi quando os dois estão na mesma rede, senão pelo Bluetooth. Nada passa pela internet.",
                "Pick your game file. It goes straight to the watch: over Wi-Fi when both are on the same network, otherwise over Bluetooth. Nothing goes through the internet."));
        col.addView(hint);

        // Watch card.
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(16), dp(14), dp(16), dp(14));
        card.setBackground(round(c("card"), c("line"), 14));
        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(-1, -2);
        cardLp.topMargin = dp(24);
        col.addView(card, cardLp);
        dot = new View(this);
        dot.setBackground(round(c("muted"), 0, 6));
        card.addView(dot, new LinearLayout.LayoutParams(dp(10), dp(10)));
        LinearLayout wcol = new LinearLayout(this);
        wcol.setOrientation(LinearLayout.VERTICAL);
        wcol.setPadding(dp(12), 0, 0, 0);
        card.addView(wcol, new LinearLayout.LayoutParams(0, -2, 1));
        watchLine = text(16, c("fg"), true);
        watchLine.setText(t("Procurando o relógio...", "Looking for the watch..."));
        wcol.addView(watchLine);
        watchSub = text(14, c("muted"), false);
        wcol.addView(watchSub);

        pick = new Button(this);
        pick.setAllCaps(false);
        pick.setText(t("Escolher arquivo", "Choose file"));
        pick.setTextColor(0xFF111111);
        pick.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        pick.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        pick.setBackground(round(accent(), 0, 12));
        pick.setMinHeight(dp(52));
        pick.setStateListAnimator(null);
        pick.setOnClickListener(v -> openPicker());
        LinearLayout.LayoutParams pickLp = new LinearLayout.LayoutParams(-1, dp(52));
        pickLp.topMargin = dp(16);
        col.addView(pick, pickLp);

        fileList = text(14, c("fg"), false);
        fileList.setPadding(0, dp(14), 0, 0);
        col.addView(fileList);

        bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(1000);
        bar.setProgressTintList(android.content.res.ColorStateList.valueOf(accent()));
        bar.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(c("line")));
        bar.setVisibility(View.GONE);
        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(-1, dp(8));
        barLp.topMargin = dp(12);
        col.addView(bar, barLp);

        route = text(13, c("muted"), true);
        route.setPadding(0, dp(8), 0, 0);
        col.addView(route);
        status = text(15, c("fg"), true);
        status.setPadding(0, dp(6), 0, 0);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        col.addView(status);

        View spacer = new View(this);
        col.addView(spacer, new LinearLayout.LayoutParams(-1, 0, 1));
        TextView note = text(13, c("muted"), false);
        note.setText(t("Envie apenas cópias dos seus próprios cartuchos/discos. O app não baixa nem fornece jogos.",
                "Only send copies of your own cartridges/discs. This app does not download or provide games."));
        note.setPadding(0, dp(28), 0, 0);
        col.addView(note);

        setContentView(scroll);
    }

    private void setStatus(String s, String token) {
        ui.post(() -> { status.setText(s); status.setTextColor(c(token)); });
    }

    // ------------------------------------------------------------------ lifecycle

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        buildUi();
        pending = urisFrom(getIntent());
        if (!pending.isEmpty()) showFiles(pending);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        List<Uri> u = urisFrom(intent);
        if (!u.isEmpty()) { pending = u; showFiles(u); maybeSend(); }
    }

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
        // Application-context client: the listener survives the screen turning off mid-transfer.
        try { Wearable.getMessageClient(getApplicationContext()).addListener(this); } catch (Throwable ignored) {}
        ui.post(hello);
    }

    @Override
    protected void onPause() {
        resumed = false;
        ui.removeCallbacks(hello);
        // While sending, keep listening: the watch's answer must not be lost with the screen off.
        if (!sending) {
            try { Wearable.getMessageClient(getApplicationContext()).removeListener(this); } catch (Throwable ignored) {}
        }
        super.onPause();
    }

    /** Asks every connected watch for its inbox state; repeats until one answers. */
    private final Runnable hello = new Runnable() {
        @Override public void run() {
            new Thread(() -> {
                try {
                    List<Node> nodes = Tasks.await(Wearable.getNodeClient(RomSenderActivity.this).getConnectedNodes(), 5, TimeUnit.SECONDS);
                    if (nodes.isEmpty()) {
                        watchState = null;
                        showWatch(t("Nenhum relógio conectado", "No watch connected"),
                                t("Pareie o relógio com este celular (app Wear OS / Galaxy Wearable) e ligue o Bluetooth.",
                                  "Pair the watch with this phone (Wear OS / Galaxy Wearable app) and turn Bluetooth on."), "muted");
                    } else {
                        for (Node n : nodes) Wearable.getMessageClient(RomSenderActivity.this).sendMessage(n.getId(), HELLO, new byte[0]);
                        if (watchState == null) {
                            showWatch(nodes.get(0).getDisplayName(),
                                    t("Abra " + getString(R.string.rominbox_game) + " no relógio: ele mostra a tela de envio.",
                                      "Open " + getString(R.string.rominbox_game) + " on the watch: it shows the transfer screen."), "muted");
                        }
                    }
                } catch (Throwable e) {
                    showWatch(t("Wear OS indisponível", "Wear OS unavailable"),
                            t("Este celular não tem os serviços do Wear OS. Use o QR do relógio no navegador.",
                              "This phone lacks Wear OS services. Use the watch's QR in a browser."), "err");
                }
            }).start();
            ui.postDelayed(this, watchState == null ? 3000 : 8000);
        }
    };

    private void showWatch(String line, String sub, String dotToken) {
        ui.post(() -> {
            watchLine.setText(line);
            watchSub.setText(sub);
            ((GradientDrawable) dot.getBackground()).setColor(dotToken.equals("ok") ? c("ok") : dotToken.equals("err") ? c("err") : c("muted"));
        });
    }

    @Override
    public void onMessageReceived(MessageEvent e) {
        try {
            JSONObject j = new JSONObject(new String(e.getData(), StandardCharsets.UTF_8));
            if (STATE.equals(e.getPath())) {
                boolean first = watchState == null;
                watchState = j;
                nodeId = e.getSourceNodeId();
                String via = j.isNull("url") ? t("Pronto · Bluetooth", "Ready · Bluetooth") : t("Pronto · Wi-Fi disponível", "Ready · Wi-Fi available");
                final String id = nodeId;
                // Message callbacks arrive on the main thread: look the name up in the background.
                new Thread(() -> {
                    String name = nodeName != null ? nodeName : t("Relógio", "Watch");
                    try {
                        for (Node n : Tasks.await(Wearable.getNodeClient(this).getConnectedNodes(), 3, TimeUnit.SECONDS)) {
                            if (n.getId().equals(id)) name = n.getDisplayName();
                        }
                    } catch (Throwable ignored) {}
                    nodeName = name;
                    showWatch(name, via, "ok");
                }).start();
                final String gameHint = j.optString("hint", "");
                if (!gameHint.isEmpty()) ui.post(() -> intro.setText(gameHint + "\n\n" + t(
                        "Vai direto para o relógio: pelo Wi-Fi quando os dois estão na mesma rede, senão pelo Bluetooth. Nada passa pela internet.",
                        "It goes straight to the watch: over Wi-Fi when both are on the same network, otherwise over Bluetooth. Nothing goes through the internet.")));
                if (first) maybeSend();
            } else if (RESULT.equals(e.getPath())) {
                synchronized (resultLock) { lastResult = j; resultLock.notifyAll(); }
            }
        } catch (Exception ignored) {}
    }

    // ------------------------------------------------------------------ picking

    private void openPicker() {
        if (sending) return;
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, getResources().getBoolean(R.bool.rominbox_multi));
        startActivityForResult(i, PICK);
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != PICK || res != RESULT_OK || data == null) return;
        List<Uri> u = new ArrayList<>();
        ClipData clip = data.getClipData();
        if (clip != null) for (int i = 0; i < clip.getItemCount(); i++) u.add(clip.getItemAt(i).getUri());
        else if (data.getData() != null) u.add(data.getData());
        if (u.isEmpty()) return;
        pending = u;
        showFiles(u);
        maybeSend();
    }

    @SuppressWarnings("deprecation")
    private static List<Uri> urisFrom(Intent in) {
        List<Uri> u = new ArrayList<>();
        if (in == null) return u;
        if (Intent.ACTION_SEND.equals(in.getAction())) {
            Parcelable p = in.getParcelableExtra(Intent.EXTRA_STREAM);
            if (p instanceof Uri) u.add((Uri) p);
        } else if (Intent.ACTION_SEND_MULTIPLE.equals(in.getAction())) {
            ArrayList<Parcelable> list = in.getParcelableArrayListExtra(Intent.EXTRA_STREAM);
            if (list != null) for (Parcelable p : list) if (p instanceof Uri) u.add((Uri) p);
        } else if (Intent.ACTION_VIEW.equals(in.getAction()) && in.getData() != null) {
            u.add(in.getData());
        }
        return u;
    }

    private static final class Item { Uri uri; String name; long size; }

    private List<Item> describe(List<Uri> uris) {
        List<Item> out = new ArrayList<>();
        for (Uri u : uris) {
            Item it = new Item();
            it.uri = u;
            it.name = "file";
            it.size = -1;
            try (Cursor cur = getContentResolver().query(u, new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE}, null, null, null)) {
                if (cur != null && cur.moveToFirst()) {
                    if (!cur.isNull(0)) it.name = cur.getString(0);
                    if (!cur.isNull(1)) it.size = cur.getLong(1);
                }
            } catch (Exception ignored) {}
            out.add(it);
        }
        Collections.sort(out, (a, b) -> a.name.compareToIgnoreCase(b.name));
        return out;
    }

    private static String size(long n) {
        if (n >= 1L << 30) return String.format(Locale.ROOT, "%.2f GB", n / 1073741824.0);
        if (n >= 1L << 20) return String.format(Locale.ROOT, "%.1f MB", n / 1048576.0);
        return Math.max(1, n / 1024) + " KB";
    }

    private void showFiles(List<Uri> uris) {
        new Thread(() -> {
            StringBuilder sb = new StringBuilder();
            for (Item it : describe(uris)) sb.append(it.name).append("  ·  ").append(it.size < 0 ? "?" : size(it.size)).append('\n');
            ui.post(() -> fileList.setText(sb.toString().trim()));
        }).start();
    }

    private void maybeSend() {
        if (sending || pending == null || pending.isEmpty()) return;
        if (watchState == null || nodeId == null) {
            setStatus(t("Arquivo pronto. Abra o jogo no relógio para enviar.", "File ready. Open the game on the watch to send it."), "muted");
            return;
        }
        final List<Uri> uris = pending;
        pending = null;
        sending = true;
        SendKeepAlive.start(this);
        ui.post(() -> {
            getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            pick.setEnabled(false); pick.setAlpha(.45f); bar.setVisibility(View.VISIBLE); bar.setProgress(0);
        });
        new Thread(() -> {
            boolean ok = false;
            String msg;
            try {
                msg = send(describe(uris));
                ok = msg != null && !msg.startsWith("!");
                if (msg != null && msg.startsWith("!")) msg = msg.substring(1);
            } catch (Throwable e) {
                msg = t("O envio foi interrompido. Tente de novo.", "The transfer was interrupted. Try again.");
            }
            final boolean fOk = ok;
            final String fMsg = msg;
            sending = false;
            SendKeepAlive.stop(this);
            if (!resumed) {
                try { Wearable.getMessageClient(getApplicationContext()).removeListener(this); } catch (Throwable ignored) {}
            }
            ui.post(() -> {
                getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                pick.setEnabled(true);
                pick.setAlpha(1f);
                pick.setText(fOk ? t("Enviar outro arquivo", "Send another file") : t("Escolher arquivo", "Choose file"));
                bar.setProgress(fOk ? 1000 : 0);
            });
            setStatus(fMsg, fOk ? "ok" : "err");
        }).start();
    }

    // ------------------------------------------------------------------ sending

    /** Returns the watch's final message; "!" prefix = failure. */
    private String send(List<Item> items) throws Exception {
        long total = 0;
        for (Item it : items) {
            if (it.size < 0) return "!" + t("Não foi possível ler o tamanho do arquivo.", "Could not read the file size.");
            total += it.size;
        }
        String accept = watchState != null ? watchState.optString("accept", "") : "";
        List<String> exts = new ArrayList<>();
        for (String a : accept.toLowerCase(Locale.ROOT).split(",")) if (a.trim().startsWith(".")) exts.add(a.trim());
        if (!exts.isEmpty()) {
            for (Item it : items) {
                boolean okExt = false;
                for (String e : exts) okExt |= it.name.toLowerCase(Locale.ROOT).endsWith(e);
                if (!okExt) return "!" + t("Esse arquivo não é aceito por este jogo: ", "This game does not accept that file: ") + it.name;
            }
        }
        String batch = Long.toString(System.currentTimeMillis(), 36);
        String url = watchState != null && !watchState.isNull("url") ? watchState.optString("url", null) : null;
        if (url != null && reachable(url)) {
            ui.post(() -> route.setText(t("VIA WI-FI · RÁPIDO", "OVER WI-FI · FAST")));
            try {
                return sendHttp(url, items, batch, total);
            } catch (java.io.IOException wifiGone) {
                // Wi-Fi did not come back: finish over Bluetooth (new batch, from the start).
                batch = Long.toString(System.currentTimeMillis(), 36);
            }
        }
        ui.post(() -> route.setText(t("VIA BLUETOOTH", "OVER BLUETOOTH")));
        return sendChannel(items, batch, total);
    }

    private static boolean reachable(String url) {
        try {
            HttpURLConnection c = (HttpURLConnection) new URL(url + "/status").openConnection();
            c.setConnectTimeout(1500);
            c.setReadTimeout(2000);
            int code = c.getResponseCode();
            c.disconnect();
            return code == 200;
        } catch (Exception e) {
            return false;
        }
    }

    private String query(Item it, String batch, boolean last, long offset, long total, long pos) throws Exception {
        return "?name=" + URLEncoder.encode(it.name, "UTF-8") + "&size=" + it.size + "&pos=" + pos + "&batch=" + batch
                + "&last=" + (last ? 1 : 0) + "&offset=" + offset + "&total=" + total;
    }

    /** Attempts per file before giving up (a dropped link is retried from where it stopped). */
    private static final int TRIES = 30;

    private void resuming() {
        setStatus(t("Conexão oscilou. Retomando de onde parou...", "Connection dropped. Resuming where it stopped..."), "fg");
    }

    private static void backoff(int attempt) throws InterruptedException {
        Thread.sleep(Math.min(5000, 500L * attempt));
    }

    /** Bytes of this file the watch already has (resume point), or -1 if the watch is unreachable. */
    private long have(String url, String batch, Item it) {
        try {
            HttpURLConnection c = (HttpURLConnection) new URL(url + "/have?batch=" + batch + "&name="
                    + URLEncoder.encode(it.name, "UTF-8")).openConnection();
            c.setConnectTimeout(3000);
            c.setReadTimeout(5000);
            long h = new JSONObject(readAll(c.getInputStream())).optLong("have", 0);
            c.disconnect();
            return h;
        } catch (Exception e) {
            return -1;
        }
    }

    private static void skip(InputStream in, long n) throws java.io.IOException {
        while (n > 0) {
            long k = in.skip(n);
            if (k <= 0) { if (in.read() < 0) throw new java.io.IOException("short file"); k = 1; }
            n -= k;
        }
    }

    private String sendHttp(String url, List<Item> items, String batch, long total) throws Exception {
        long offset = 0;
        long t0 = System.nanoTime();
        for (int i = 0; i < items.size(); i++) {
            Item it = items.get(i);
            boolean last = i == items.size() - 1;
            long pos = 0;
            JSONObject r = null;
            for (int attempt = 0; r == null; attempt++) {
                if (attempt > 0) {
                    if (attempt >= TRIES) throw new java.io.IOException("Wi-Fi lost");
                    resuming();
                    backoff(attempt);
                    long h = have(url, batch, it);
                    if (h < 0) continue;  // watch not reachable yet: wait and ask again
                    pos = Math.min(h, it.size);
                }
                HttpURLConnection c = null;
                try {
                    c = (HttpURLConnection) new URL(url + "/upload" + query(it, batch, last, offset, total, pos)).openConnection();
                    c.setDoOutput(true);
                    c.setRequestMethod("POST");
                    c.setFixedLengthStreamingMode(it.size - pos);
                    c.setRequestProperty("Content-Type", "application/octet-stream");
                    c.setConnectTimeout(4000);
                    c.setReadTimeout(60000);
                    try (InputStream in = getContentResolver().openInputStream(it.uri); OutputStream out = c.getOutputStream()) {
                        skip(in, pos);
                        copy(in, out, it.size - pos, offset + pos, total, t0);
                    } catch (java.io.IOException e) {
                        // The watch may refuse before reading the whole body: show its reason.
                        JSONObject why = null;
                        try { why = new JSONObject(readAll(c.getErrorStream())); } catch (Exception ignored) {}
                        if (why != null && !why.optBoolean("retry") && !why.optString("msg", "").isEmpty()) return "!" + why.optString("msg");
                        continue;
                    }
                    JSONObject resp = new JSONObject(readAll(c.getResponseCode() < 400 ? c.getInputStream() : c.getErrorStream()));
                    if (!resp.optBoolean("ok") && resp.optBoolean("retry")) continue;
                    r = resp;
                } catch (java.io.IOException e) {
                    // connection dropped before or after the body: resume
                } finally {
                    if (c != null) c.disconnect();
                }
            }
            if (!r.optBoolean("ok")) return "!" + r.optString("msg");
            offset += it.size;
            if (last && r.optBoolean("pending")) return pollHttp(url);
            if (last) return r.optString("msg");
        }
        return null;
    }

    private String pollHttp(String url) throws Exception {
        setStatus(t("Preparando o jogo no relógio...", "Preparing the game on the watch..."), "fg");
        for (int i = 0; i < 1800; i++) {
            Thread.sleep(800);
            try {
                HttpURLConnection c = (HttpURLConnection) new URL(url + "/status").openConnection();
                c.setConnectTimeout(3000);
                c.setReadTimeout(5000);
                JSONObject r = new JSONObject(readAll(c.getInputStream()));
                c.disconnect();
                String st = r.optString("state");
                if ("done".equals(st)) return r.optString("msg");
                if ("error".equals(st)) return "!" + r.optString("msg");
                int pct = r.optInt("pct");
                if (pct > 0) setStatus(r.optString("msg"), "fg");
            } catch (Exception ignored) {}
        }
        return "!" + t("O relógio não respondeu.", "The watch stopped answering.");
    }

    private String sendChannel(List<Item> items, String batch, long total) throws Exception {
        ChannelClient cc = Wearable.getChannelClient(getApplicationContext());
        long offset = 0;
        long t0 = System.nanoTime();
        for (int i = 0; i < items.size(); i++) {
            Item it = items.get(i);
            boolean last = i == items.size() - 1;
            long pos = 0;
            JSONObject r = null;
            for (int attempt = 0; r == null; attempt++) {
                if (attempt > 0) {
                    if (attempt >= TRIES) return "!" + t("O relógio não respondeu.", "The watch stopped answering.");
                    resuming();
                    backoff(attempt);
                }
                synchronized (resultLock) { lastResult = null; }
                ChannelClient.Channel ch;
                try {
                    ch = Tasks.await(cc.openChannel(nodeId, FILE + query(it, batch, last, offset, total, pos)), 15, TimeUnit.SECONDS);
                } catch (Exception e) {
                    continue;  // Bluetooth not back yet
                }
                boolean sent = false;
                try (InputStream in = getContentResolver().openInputStream(it.uri);
                     OutputStream out = Tasks.await(cc.getOutputStream(ch), 15, TimeUnit.SECONDS)) {
                    skip(in, pos);
                    copy(in, out, it.size - pos, offset + pos, total, t0);
                    sent = true;
                } catch (Exception e) {
                    // cut or refused: the watch's answer says which (and where to resume)
                }
                if (sent && last) setStatus(t("Preparando o jogo no relógio...", "Preparing the game on the watch..."), "fg");
                JSONObject res = awaitResult(!sent ? 8 : last ? 30 * 60 : 120);
                try { cc.close(ch); } catch (Throwable ignored) {}
                if (res == null) {
                    if (!sent) continue;  // no answer to a cut channel: resend this file from the start
                    return "!" + t("O relógio não respondeu.", "The watch stopped answering.");
                }
                if (!res.optBoolean("ok") && res.optBoolean("retry")) {
                    pos = Math.max(0, Math.min(res.optLong("have", 0), it.size));
                    continue;
                }
                r = res;
            }
            if (!r.optBoolean("ok")) return "!" + r.optString("msg");
            offset += it.size;
            if (last) return r.optString("msg");
        }
        return null;
    }

    private JSONObject awaitResult(int seconds) throws InterruptedException {
        long end = System.currentTimeMillis() + seconds * 1000L;
        synchronized (resultLock) {
            while (lastResult == null && System.currentTimeMillis() < end) resultLock.wait(1000);
            return lastResult;
        }
    }

    private void copy(InputStream in, OutputStream out, long len, long offset, long total, long t0) throws Exception {
        byte[] buf = new byte[64 * 1024];
        long done = 0;
        long lastUi = 0;
        int n;
        while (done < len && (n = in.read(buf, 0, (int) Math.min(buf.length, len - done))) > 0) {
            out.write(buf, 0, n);
            done += n;
            long now = System.nanoTime();
            if (now - lastUi > 150_000_000L || done == len) {
                lastUi = now;
                final long sent = offset + done;
                double secs = (now - t0) / 1e9;
                double rate = secs > 0 ? sent / secs : 0;
                long eta = rate > 0 ? (long) ((total - sent) / rate) : -1;
                final String line = String.format(Locale.ROOT, "%d%%  ·  %.1f MB/s%s", sent * 100 / Math.max(1, total), rate / 1048576.0,
                        eta >= 0 && sent < total ? "  ·  " + (eta >= 60 ? eta / 60 + " min" : eta + " s") : "");
                ui.post(() -> { bar.setProgress((int) (sent * 1000 / Math.max(1, total))); status.setText(line); status.setTextColor(c("fg")); });
            }
        }
        out.flush();
        if (done < len) throw new java.io.IOException("short read");
    }

    private static String readAll(InputStream in) throws Exception {
        if (in == null) return "{}";
        java.io.ByteArrayOutputStream b = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = in.read(buf)) > 0) b.write(buf, 0, n);
        in.close();
        return b.toString("UTF-8");
    }
}
