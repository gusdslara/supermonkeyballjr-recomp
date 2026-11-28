package com.wearosports.smbjr;

import android.app.Activity;
import android.util.Log;

import com.google.android.gms.tasks.Tasks;
import com.google.android.gms.wearable.ChannelClient;
import com.google.android.gms.wearable.MessageClient;
import com.google.android.gms.wearable.MessageEvent;
import com.google.android.gms.wearable.Wearable;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

/**
 * Bluetooth side of {@link RomInbox}: the companion phone app (same applicationId, same signing
 * key) talks to the watch through the Wear OS Data Layer, which runs over the Bluetooth link the
 * watch already has with the phone. No internet and no Wi-Fi needed.
 *
 * Protocol (paths):
 *   phone -> watch  message /rominbox/hello                  (empty)
 *   watch -> phone  message /rominbox/state                  {"game","url","busy","multi","accept"}
 *   phone -> watch  channel /rominbox/file?name=&size=&pos=&batch=&last=&offset=&total=   (bytes from pos)
 *   watch -> phone  message /rominbox/result                 {"ok","msg"[,"retry","have"]}
 * A cut transfer keeps its bytes on the watch: the phone resends from "have" (pos=have).
 * When /state carries a url the phone first tries plain HTTP to it (same Wi-Fi: much faster),
 * then falls back to the channel.
 * Shared across every Wear OS port; keep the copies identical except for the package.
 */
final class RomLink {

    private static final String TAG = "RomLink";
    static final String HELLO = "/rominbox/hello";
    static final String STATE = "/rominbox/state";
    static final String FILE = "/rominbox/file";
    static final String RESULT = "/rominbox/result";

    /** Application context: Data Layer listeners must outlive the activity (screen off/locked). */
    private final android.content.Context activity;
    private final RomInbox inbox;
    private volatile String peer;  // last phone that said hello
    private MessageClient.OnMessageReceivedListener msgListener;
    private ChannelClient.ChannelCallback channelCallback;
    private boolean started;

    RomLink(Activity activity, RomInbox inbox) {
        this.activity = activity.getApplicationContext();
        this.inbox = inbox;
    }

    void start() {
        try {
            msgListener = this::onMessage;
            Wearable.getMessageClient(activity).addListener(msgListener);
            channelCallback = new ChannelClient.ChannelCallback() {
                @Override
                public void onChannelOpened(ChannelClient.Channel channel) {
                    if (channel.getPath().startsWith(FILE)) {
                        new Thread(() -> receive(channel), "RomLink-Receive").start();
                    }
                }
            };
            Wearable.getChannelClient(activity).registerChannelCallback(channelCallback);
            started = true;
        } catch (Throwable t) {
            // No Google Play services (or no Data Layer): Wi-Fi still works.
            Log.w(TAG, "Data Layer unavailable", t);
        }
    }

    void stop() {
        if (!started) return;
        started = false;
        try { Wearable.getMessageClient(activity).removeListener(msgListener); } catch (Throwable ignored) {}
        try { Wearable.getChannelClient(activity).unregisterChannelCallback(channelCallback); } catch (Throwable ignored) {}
    }

    private void onMessage(MessageEvent e) {
        if (HELLO.equals(e.getPath())) {
            peer = e.getSourceNodeId();
            send(peer, STATE, stateJson());
        }
    }

    /** The Wi-Fi address changed: tell the phone so it can switch to the faster route. */
    void announce() {
        String p = peer;
        if (p != null) send(p, STATE, stateJson());
    }

    void result(boolean ok, String msg) {
        String p = peer;
        if (p != null) send(p, RESULT, "{\"ok\":" + ok + ",\"msg\":\"" + RomInbox.jesc(msg) + "\"}");
    }

    private String stateJson() {
        String url = inbox.url();
        return "{\"game\":\"" + RomInbox.jesc(RomInboxConfig.GAME) + "\""
                + ",\"url\":" + (url == null ? "null" : "\"" + url + "\"")
                + ",\"busy\":" + inbox.isBusy()
                + ",\"multi\":" + RomInboxConfig.MULTI
                + ",\"accept\":\"" + RomInbox.jesc(RomInboxConfig.ACCEPT) + "\""
                + ",\"hint\":\"" + RomInbox.jesc(RomInboxConfig.hint(inbox.lang)) + "\"}";
    }

    private void send(String node, String path, String body) {
        try {
            Wearable.getMessageClient(activity).sendMessage(node, path, body.getBytes(StandardCharsets.UTF_8));
        } catch (Throwable t) {
            Log.w(TAG, "sendMessage " + path, t);
        }
    }

    private void receive(ChannelClient.Channel channel) {
        ChannelClient cc = Wearable.getChannelClient(activity);
        peer = channel.getNodeId();
        String p = channel.getPath();
        try (InputStream in = Tasks.await(cc.getInputStream(channel), 20, TimeUnit.SECONDS)) {
            long size = parse(RomInbox.queryParam(p, "size"));
            long pos = parse(RomInbox.queryParam(p, "pos"));
            RomInbox.Result r = inbox.accept(in, size - pos, size, pos,
                    RomInbox.queryParam(p, "name"), "bt-" + RomInbox.queryParam(p, "batch"),
                    "1".equals(RomInbox.queryParam(p, "last")),
                    parse(RomInbox.queryParam(p, "offset")), parse(RomInbox.queryParam(p, "total")),
                    true);
            // Non-final files and refusals answer right away; the final one answers from install.
            if (!r.ok && r.retry) send(peer, RESULT, "{\"ok\":false,\"retry\":true,\"have\":" + r.have
                    + ",\"msg\":\"" + RomInbox.jesc(r.msg) + "\"}");
            else if (!r.ok) result(false, r.msg);
            else if (!r.pending) send(peer, RESULT, "{\"ok\":true,\"next\":true,\"msg\":\"\"}");
        } catch (Throwable t) {
            Log.w(TAG, "channel receive", t);
            result(false, Page.t(inbox.lang, "cut"));
        } finally {
            try { cc.close(channel); } catch (Throwable ignored) {}
        }
    }

    private static long parse(String s) {
        try { return Long.parseLong(s); } catch (Exception e) { return 0; }
    }
}
