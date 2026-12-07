package com.malbers.eversignal;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.FileNotFoundException;

/**
 * Reads the level meter (Api.VU_DATA + Api.SPECTRUM_DATA) about 15 times a second, but only while the
 * meter is on screen (setActive). A separate thread and Api instance, so a slow player never delays the
 * main Poller. Firmware without the calls: two "not there" answers in a row and it stops asking for good.
 */
final class MeterPoller implements Runnable {
    /** 1.0.19-beta.2 (S1): level and spectrum are asked for at the same time, a new round at most every 40 ms
     *  (was one after the other, every 66 ms: about 9 updates a second on the Gen 1 vs ~22 for the stock screen). */
    static final long PERIOD_MS = 40, SLOW_MS = 500;
    /**
     * 1.0.19 (heat check 2026-12-06, Michael: "I like the proposal"): with EverSignal open and nothing playing it still
     * asked ~25 times a second and was the busiest process on the A6 (~25% of a core). Not playing = once a second,
     * enough to show silence; play wakes it at once (setPlaying notifies, the wait is on the lock).
     */
    static final long IDLE_MS = 1000;

    static long periodFor(boolean slow, boolean playing) {
        if (!playing) return IDLE_MS;
        return slow ? SLOW_MS : PERIOD_MS;
    }
    static final int SLOW_AFTER_ERRORS = 5, UNSUPPORTED_AFTER = 2;

    static final class Reading {
        Integer l, r;          // null = no reading (not available yet, or an error): draw the bars off
        int[] spectrum;        // 20 bands, or null
        boolean supported = true;
        boolean valid;         // a well-formed meter answer (even "not available yet")
    }

    interface Listener { void onMeter(Reading r); }

    private final Api api;
    private final Listener listener;
    private final Object lock = new Object();
    private final java.util.concurrent.ExecutorService side = java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "meter-spectrum"); t.setDaemon(true); return t;
    });
    private volatile boolean running = true, active, supported = true, playing = true;

    MeterPoller(Api api, Listener listener) { this.api = api; this.listener = listener; }

    void setActive(boolean on) {
        if (active == on) return;
        active = on;
        synchronized (lock) { lock.notifyAll(); }
    }

    /** The player's state, from the main Poller (~2x a second). Starting to play wakes the meter at once. */
    void setPlaying(boolean on) {
        if (playing == on) return;
        playing = on;
        synchronized (lock) { lock.notifyAll(); }
    }

    void stop() { running = false; side.shutdownNow(); synchronized (lock) { lock.notifyAll(); } }

    boolean supported() { return supported; }

    static Reading parse(String vuJson, String specJson) {
        Reading r = new Reading();
        try {
            JSONObject vu = new JSONObject(vuJson);
            JSONObject d = vu.optJSONObject("data");
            if (vu.optInt("status") != 200 || d == null || !d.has("available")) { r.supported = false; return r; }
            r.valid = true;
            if (d.optBoolean("available")) { r.l = d.optInt("leftVoltage"); r.r = d.optInt("rightVoltage"); }
        } catch (Exception e) {
            return r;   // unreadable: dark, still supported
        }
        try {
            JSONObject d = new JSONObject(specJson).optJSONObject("data");
            JSONArray a = d == null ? null : d.optJSONArray("spectrum");
            if (d != null && d.optBoolean("available") && a != null && a.length() == 20) {
                r.spectrum = new int[20];
                for (int i = 0; i < 20; i++) r.spectrum[i] = (int) Math.round(a.optDouble(i, 0));
            }
        } catch (Exception ignored) { }
        return r;
    }

    @Override public void run() {
        MeterProbe probe = new MeterProbe();
        while (running) {
            if (!active || !supported) {
                synchronized (lock) { try { lock.wait(1000); } catch (InterruptedException e) { return; } }
                continue;
            }
            long t0 = System.currentTimeMillis();
            Reading r;
            MeterProbe.Outcome o;
            try {
                java.util.concurrent.Future<String> spec = side.submit(() -> api.text(Api.SPECTRUM_DATA));
                String vu;
                try { vu = api.text(Api.VU_DATA); }
                catch (Exception e) { spec.cancel(true); throw e; }
                String sp;
                try { sp = spec.get(); }
                catch (java.util.concurrent.ExecutionException e) {
                    throw e.getCause() instanceof Exception ? (Exception) e.getCause() : e;
                }
                r = parse(vu, sp);
                o = !r.supported ? MeterProbe.Outcome.NOT_THERE : r.valid ? MeterProbe.Outcome.VALID : MeterProbe.Outcome.UNREADABLE;
            } catch (FileNotFoundException e) {   // HTTP 404: the call isn't there
                r = new Reading(); o = MeterProbe.Outcome.NOT_THERE;
            } catch (Exception e) {
                r = new Reading(); o = MeterProbe.Outcome.ERROR;
            }
            probe.cycle(o);
            supported = probe.supported();
            r.supported = supported;
            if (running && active) listener.onMeter(r);
            boolean wasPlaying = playing;
            long wait = periodFor(probe.slow(), wasPlaying) - (System.currentTimeMillis() - t0);
            if (wait > 0) synchronized (lock) {
                // idle: wait on the lock so setPlaying(true) cuts the 1 s wait short
                if (playing == wasPlaying) try { lock.wait(wait); } catch (InterruptedException e) { return; }
            }
        }
    }
}
