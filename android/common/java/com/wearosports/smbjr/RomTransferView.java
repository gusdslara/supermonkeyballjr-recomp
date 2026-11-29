package com.wearosports.smbjr;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.Build;
import android.provider.Settings;
import android.view.GestureDetector;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.LinearInterpolator;

import java.io.File;
import java.util.Locale;

/**
 * Full-screen ROM transfer screen sized to the watch face: no scrolling, everything is laid out
 * relative to the display radius so it fits any round or square watch.
 * Top: game name. Middle: QR code (or upload percentage). Bottom: address + rotating hints.
 * The rim shows a spinner while waiting and the progress while receiving.
 *
 * Gestures: without Wi-Fi a tap opens the watch's own network (no router needed); with the Wi-Fi
 * QR on screen a long press does it. On the watch network a tap switches between step 1 (join
 * QR) and step 2 (page QR); a long press closes it.
 * Shared across every Wear OS port; keep the copies identical except for the package.
 */
public class RomTransferView extends View {

    /** Called once the ROM is installed. */
    public interface OnReceived { void onReceived(File file); }

    private static final int GREY = 0xFFB4B4B4;
    static final int OK = 0xFF66F28C;
    static final int ERR = 0xFFFF7366;

    private final boolean pt = Locale.getDefault().getLanguage().equals("pt");
    private final int accent = RomInboxConfig.ACCENT;

    private final Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint qrPaint = new Paint();
    private final Paint card = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint title = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint urlPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint statusPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ringTrack = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint big = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint chip = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    private boolean[][] qr;          // Wi-Fi / page QR
    private String url;
    private boolean[][] joinQr;      // watch network, step 1
    private String ssid;
    private boolean hotspot;
    private int step = 1;
    private String status;           // sticky message (error / ok / progress); null = rotating hints
    private int statusColor = GREY;
    private long statusUntil;
    private int progress = -1;
    private boolean installing;
    private float spin;
    private int hintIndex;
    private final ValueAnimator spinner;
    private final boolean animate;
    private RomInbox inbox;
    private final GestureDetector gestures;

    public RomTransferView(Context context) {
        super(context);
        setKeepScreenOn(true);
        animate = !reducedMotion(context);
        bg.setColor(Color.BLACK);
        qrPaint.setColor(Color.BLACK);
        qrPaint.setAntiAlias(false);
        card.setColor(Color.WHITE);
        title.setColor(accent);
        title.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        title.setTextAlign(Paint.Align.CENTER);
        title.setLetterSpacing(0.04f);
        urlPaint.setColor(Color.WHITE);
        urlPaint.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
        urlPaint.setTextAlign(Paint.Align.CENTER);
        statusPaint.setTextAlign(Paint.Align.CENTER);
        big.setColor(Color.WHITE);
        big.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        big.setTextAlign(Paint.Align.CENTER);
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeCap(Paint.Cap.ROUND);
        ring.setColor(accent);
        ringTrack.setStyle(Paint.Style.STROKE);
        ringTrack.setColor(0xFF262626);
        chip.setColor(accent);
        chip.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        chip.setTextAlign(Paint.Align.CENTER);

        spinner = ValueAnimator.ofFloat(0f, 360f);
        spinner.setDuration(1400);
        spinner.setRepeatCount(ValueAnimator.INFINITE);
        spinner.setInterpolator(new LinearInterpolator());
        spinner.addUpdateListener(a -> {
            spin = (float) a.getAnimatedValue();
            if (currentQr() == null && progress < 0 || installing) invalidate();
        });

        gestures = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDown(MotionEvent e) { return true; }
            @Override public boolean onSingleTapUp(MotionEvent e) {
                if (inbox == null || progress >= 0) return true;
                if (hotspot) { step = step == 1 ? 2 : 1; invalidate(); }
                else if (qr == null) toggleHotspot();
                return true;
            }
            @Override public void onLongPress(MotionEvent e) {
                if (inbox == null || progress >= 0) return;
                performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                toggleHotspot();
            }
        });
    }

    private void toggleHotspot() {
        if (inbox != null) inbox.toggleHotspot();
    }

    /**
     * Wires this view to an inbox: returns the listener to pass to the RomInbox constructor.
     * Usage: view.bind(inbox = new RomInbox(act, dir, view.listener(file -> ...)));
     */
    public RomInbox.Listener listener(final OnReceived onReceived) {
        return new RomInbox.Listener() {
            @Override public void onServerReady(String u, boolean[][] q) { setQrCode(u, q); }
            @Override public void onProgress(int percent) { setProgress(percent); }
            @Override public void onError(String msg) { setStatus(msg, ERR); }
            @Override public void onStatus(String msg) { setInfo(msg); }
            @Override public void onHotspot(String s, String pass, boolean[][] q) { setHotspot(s, q); }
            @Override public void onHotspotOff() { clearHotspot(); }
            @Override public void onServerLost() { setQrCode(null, null); }
            @Override public void onFileReceived(File file) {
                setStatus(okText(), OK);
                if (onReceived != null) onReceived.onReceived(file);
            }
        };
    }

    public void bind(RomInbox inbox) { this.inbox = inbox; }

    private static boolean reducedMotion(Context c) {
        try {
            return Settings.Global.getFloat(c.getContentResolver(), Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f;
        } catch (Exception e) {
            return false;
        }
    }

    private final Runnable hintTick = new Runnable() {
        @Override public void run() {
            hintIndex++;
            invalidate();
            postDelayed(this, 3500);
        }
    };

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (animate) spinner.start();
        postDelayed(hintTick, 3500);
    }

    @Override
    protected void onDetachedFromWindow() {
        spinner.cancel();
        removeCallbacks(hintTick);
        super.onDetachedFromWindow();
    }

    /** Swallow touches so the game/overlay underneath never reacts while this screen is up. */
    @Override
    public boolean onTouchEvent(MotionEvent e) {
        gestures.onTouchEvent(e);
        return true;
    }

    private static boolean isPt() { return Locale.getDefault().getLanguage().equals("pt"); }

    /** Shown once the file is on the watch, while the game starts. */
    public static String okText() { return isPt() ? "ROM recebida! Abrindo o jogo..." : "ROM received! Starting game..."; }

    /** Shown if the received file could not be imported. */
    public static String failText() { return isPt() ? "Arquivo recusado. Envie outra ROM." : "File refused. Send another ROM."; }

    public void setQrCode(String url, boolean[][] qr) {
        this.url = url;
        this.qr = qr;
        invalidate();
    }

    public void setHotspot(String ssid, boolean[][] joinQr) {
        this.hotspot = true;
        this.ssid = ssid;
        this.joinQr = joinQr;
        this.step = 1;
        status = null;
        invalidate();
    }

    public void clearHotspot() {
        hotspot = false;
        joinQr = null;
        ssid = null;
        invalidate();
    }

    public void setProgress(int percent) {
        progress = Math.max(0, Math.min(100, percent));
        installing = false;
        invalidate();
    }

    /** Neutral info line (route + speed, "Preparing 40%"...). */
    public void setInfo(String text) {
        if (text != null && text.startsWith(Page.t(Locale.getDefault().getLanguage(), "installing"))) {
            installing = true;
            progress = -1;
        }
        status = text;
        statusColor = GREY;
        statusUntil = 0;
        invalidate();
    }

    public void setStatus(String text, int color) {
        status = text;
        statusColor = color;
        statusUntil = color == ERR ? System.currentTimeMillis() + 9000 : 0;
        // Error: drop the percentage and show the QR again so the user can retry.
        if (color == ERR || Color.red(color) > Color.green(color)) { progress = -1; installing = false; }
        invalidate();
    }

    private boolean[][] currentQr() {
        if (hotspot) return step == 1 ? joinQr : qr;
        return qr;
    }

    private String hint() {
        if (hotspot) {
            if (step == 1) return pt ? "1/2 Conecte o celular · toque: passo 2" : "1/2 Join with your phone · tap: step 2";
            return pt ? "2/2 Abra no navegador · toque: voltar" : "2/2 Open in a browser · tap: back";
        }
        String[] hints;
        if (qr == null) {
            hints = pt ? new String[]{"Procurando Wi-Fi...", "Sem Wi-Fi? Toque: rede do relógio", "Ou use o app do celular (Bluetooth)"}
                       : new String[]{"Looking for Wi-Fi...", "No Wi-Fi? Tap: watch network", "Or use the phone app (Bluetooth)"};
        } else {
            hints = pt ? new String[]{"Escaneie ou digite no navegador", "Ou use o app do celular (Bluetooth)", "Sem roteador? Segure: rede do relógio"}
                       : new String[]{"Scan or type it in a browser", "Or use the phone app (Bluetooth)", "No router? Hold: watch network"};
        }
        return hints[hintIndex % hints.length];
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        if (w == 0 || h == 0) return;
        c.drawRect(0, 0, w, h, bg);
        float cx = w / 2f, cy = h / 2f;
        float r = Math.min(w, h) / 2f;
        boolean round = Build.VERSION.SDK_INT >= 23 && getResources().getConfiguration().isScreenRound();
        boolean[][] shownQr = currentQr();

        // Rim: spinner while waiting/installing, progress while receiving.
        float stroke = Math.max(3f, r * 0.03f);
        ring.setStrokeWidth(stroke);
        ringTrack.setStrokeWidth(stroke);
        float rr = r - stroke * 1.2f;
        rect.set(cx - rr, cy - rr, cx + rr, cy + rr);
        if (progress >= 0) {
            c.drawArc(rect, 0, 360, false, ringTrack);
            c.drawArc(rect, -90, progress * 3.6f, false, ring);
        } else if (shownQr == null || installing) {
            c.drawArc(rect, spin - 90, 70, false, ring);
        }

        // Title (top band).
        String head = RomInboxConfig.GAME.toUpperCase(Locale.ROOT);
        fitText(title, head, chord(r, 0.67f, round) * 0.88f, r * 0.085f);
        c.drawText(head, cx, cy - r * 0.585f, title);

        // Middle: QR on a white card (quiet zone), or the big percentage while receiving.
        float side = r * 0.98f;
        float top = cy - side / 2f;
        if (progress >= 0 || installing) {
            big.setTextSize(r * (installing ? 0.16f : 0.42f));
            String t = installing ? (pt ? "Preparando" : "Preparing") : progress + "%";
            c.drawText(t, cx, top + side / 2f + r * (installing ? 0.05f : 0.15f), big);
        } else if (shownQr != null) {
            float pad = side * 0.06f;
            rect.set(cx - side / 2f, top, cx + side / 2f, top + side);
            c.drawRoundRect(rect, side * 0.06f, side * 0.06f, card);
            int n = shownQr.length;
            float mod = (float) Math.floor((side - 2 * pad) / n);
            if (mod < 1f) mod = (side - 2 * pad) / n;
            float q = mod * n;
            float x0 = Math.round(cx - q / 2f), y0 = Math.round(top + side / 2f - q / 2f);
            for (int y = 0; y < n; y++) {
                boolean[] row = shownQr[y];
                for (int x = 0; x < n; x++) {
                    if (row[x]) c.drawRect(x0 + x * mod, y0 + y * mod, x0 + (x + 1) * mod, y0 + (y + 1) * mod, qrPaint);
                }
            }
        } else {
            statusPaint.setColor(0xFF8A8A8A);
            statusPaint.setTextSize(r * 0.075f);
            c.drawText(hotspot ? (pt ? "Rede do relógio" : "Watch network") : "Wi-Fi · Bluetooth", cx, cy, statusPaint);
        }

        // Address the user can type (no "http://": browsers accept it, and it reads bigger),
        // or the network name on step 1 of the watch network.
        float urlY = cy + r * 0.635f;
        String line = null;
        if (hotspot && step == 1 && ssid != null) line = ssid;
        else if (url != null && (!hotspot || step == 2)) line = url.replace("http://", "");
        if (line != null && progress < 0 && !installing) {
            fitText(urlPaint, line, chord(r, 0.66f, round) * 0.9f, r * 0.11f);
            c.drawText(line, cx, urlY, urlPaint);
        }

        String s = status;
        int color = statusColor;
        if (s != null && statusUntil > 0 && System.currentTimeMillis() > statusUntil) { status = null; s = null; }
        if (s == null) { s = hint(); color = GREY; }
        statusPaint.setColor(color);
        float sy = cy + r * 0.785f;
        float maxSize = r * 0.066f;
        float maxW = chord(r, 0.82f, round) * 0.9f;
        statusPaint.setTextSize(maxSize);
        int split = statusPaint.measureText(s) > maxW * 1.25f ? s.lastIndexOf(' ', s.length() / 2 + 4) : -1;
        if (split > 0) {
            // Long message: two lines, the second one narrower (closer to the rim).
            String a = s.substring(0, split), b = s.substring(split + 1);
            float size = maxSize * 0.9f;
            fitText(statusPaint, a, maxW, size);
            float sa = statusPaint.getTextSize();
            fitText(statusPaint, b, chord(r, 0.9f, round) * 0.9f, size);
            float sz = Math.min(sa, statusPaint.getTextSize());
            statusPaint.setTextSize(sz);
            c.drawText(a, cx, sy - sz * 0.15f, statusPaint);
            c.drawText(b, cx, sy + sz * 1.05f, statusPaint);
        } else {
            fitText(statusPaint, s, maxW, maxSize);
            c.drawText(s, cx, sy, statusPaint);
        }
    }

    /** Width available at vertical offset k*r from the centre (full width on square screens). */
    private static float chord(float r, float k, boolean round) {
        if (!round) return 2f * r;
        return 2f * r * (float) Math.sqrt(Math.max(0.0, 1.0 - k * k));
    }

    private static void fitText(Paint p, String s, float maxW, float maxSize) {
        p.setTextSize(maxSize);
        float tw = p.measureText(s);
        if (tw > maxW && tw > 0) p.setTextSize(Math.max(maxSize * 0.45f, maxSize * maxW / tw));
    }
}
