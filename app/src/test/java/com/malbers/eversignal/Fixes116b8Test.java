package com.malbers.eversignal;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.HashMap;
import java.util.Map;

/**
 * 1.0.16-beta.8 (Michael, 2026-11-29): Q6 the TIDAL Android app (playType 8) said "Format not reported"; Q7 the 192 kHz
 * "EOS off?" hint was a false alarm for true 192k tracks. Field values as measured on the Gen 1 (fw 1.6.40) that day.
 */
public class Fixes116b8Test {

    private static final String AIN = "everSoloPlayInfo.everSoloPlayAudioInfo.", AOUT = "everSoloPlayInfo.everSoloPlayOutputInfo.";

    /** Hotel California in the TIDAL app, EOS on, USB; playingMusic still holds the previous local track. */
    private static Map<String, String> tidalApp(String outCodec, String mqaType, String outRate) {
        Map<String, String> s = new HashMap<>();
        s.put("playType", "8"); s.put("state", "3");
        s.put("everSoloPlayInfo.playTypePackageName", "com.aspiro.tidal");
        s.put("playingMusic.title", "Fivefold"); s.put("playingMusic.artist", "Agnes Obel");   // stale
        s.put("playingMusic.extension", "flac"); s.put("playingMusic.sampleRateNumber", "96000");
        s.put(AIN + "songName", "Hotel California (2013 Remaster)"); s.put(AIN + "artistName", "Eagles");
        s.put(AIN + "audioDecodec", "PCM"); s.put(AIN + "audioSampleRate", outRate); s.put(AIN + "qualityIcon", "");
        s.put(AOUT + "outPutDecodec", outCodec); s.put(AOUT + "outPutMqaType", mqaType); s.put(AOUT + "outPutSampleRate", outRate);
        s.put("volumeData.volumeTag", "USB"); s.put("volumeData.isLock", "true"); s.put("volumeData.display", "0 dB");
        return s;
    }

    private static String all(Track t) { return String.join("\n", BadgeInfo.lines(t)); }

    private static String screen(Track t) {
        return ScreenView.quality(t) + "\n" + ScreenView.qualityLine(t) + "\n" + ScreenView.appSourceLine1(t) + "\n"
            + ScreenView.appSourceLine2(t) + "\n" + t.badgeNote + "\n" + all(t);
    }

    @Test public void tidalAppWithMqaFlagged() {
        Track t = Track.from(tidalApp("MQA", "1", "44100"), true);
        assertTrue(t.externalApp);
        assertEquals("TIDAL app", t.appName);
        assertEquals("TIDAL app", t.playerLabel);
        assertTrue(t.mqaOut);
        assertEquals(Track.Badge.EXTERNAL_APP, t.badge);           // no MQA / Bit-perfect verdict for apps
        assertEquals("PCM 44.1 kHz", ScreenView.quality(t));       // F1: never "Format not reported", never a guessed FLAC
        assertEquals("decoded by TIDAL app · MQA 44.1 kHz out", ScreenView.qualityLine(t));
        assertEquals("MQA 44.1kHz out · EOS on", t.badgeNote);
        assertEquals("44.1 kHz", ScreenView.appSourceLine1(t));
        assertEquals("TIDAL app", ScreenView.appSourceLine2(t));
        assertTrue(all(t).contains("For MQA, check your DAC's light. The player doesn't always report it from apps."));
        assertFalse(screen(t).contains("Format not reported"));
        assertFalse(screen(t).contains("FLAC"));
    }

    /** Same track minutes later: PCM + type 0 while the SU-9 still lit MQA. Nothing may say "not MQA". */
    @Test public void tidalAppPcmNeverSaysNotMqa() {
        Track t = Track.from(tidalApp("PCM", "0", "44100"), true);
        assertFalse(t.mqaOut);
        assertEquals("decoded by TIDAL app · 44.1 kHz out", ScreenView.qualityLine(t));
        assertEquals("44.1kHz out · EOS on", t.badgeNote);
        String all = screen(t).toLowerCase(java.util.Locale.US);
        assertFalse(all.contains("not mqa"));
        assertFalse(all.contains("no mqa"));
        assertTrue(all(t).contains("For MQA, check your DAC's light."));
        assertEquals(Track.Badge.EXTERNAL_APP, t.badge);
    }

    @Test public void stalePlayingMusicIsIgnored() {
        Track t = Track.from(tidalApp("PCM", "0", "44100"), true);
        assertEquals("Hotel California (2013 Remaster)", t.title);
        assertEquals("Eagles", t.artist);
        assertEquals(null, t.container);    // never the stale FLAC
        assertEquals(null, t.rateHz);       // never the stale 96 kHz
        // audioInfo "title"/"artist" when songName/artistName are missing
        Map<String, String> s = tidalApp("PCM", "0", "44100");
        s.remove(AIN + "songName"); s.remove(AIN + "artistName");
        s.put(AIN + "title", "Hotel California (2013 Remaster)"); s.put(AIN + "artist", "Eagles");
        Track u = Track.from(s, true);
        assertEquals("Hotel California (2013 Remaster)", u.title);
        assertEquals("Eagles", u.artist);
    }

    /** Q7: "O Sole Mio" (true 192k) with EOS on leaves at 192, same as EOS off. */
    @Test public void app192UsesTheNewWording() {
        Track t = Track.from(tidalApp("PCM", "0", "192000"), true);
        assertTrue(t.eosOffMaybe());
        assertEquals("PCM", ScreenView.quality(t));     // 192 may be Android's: no rate claimed
        assertEquals("192 kHz: a hi-res track, or EOS is off. Check EOS in Settings.", ScreenView.qualityLine(t));
        assertEquals("192kHz out · check EOS", t.badgeNote);
        assertTrue(all(t).contains("192 kHz: a hi-res track, or EOS is off. Check EOS in Settings."));
        assertEquals("", ScreenView.appSourceLine1(t));
        assertFalse(screen(t).contains("EOS off?"));
    }

    /** B1 (beta.9): XLR/RCA pins to 192 with EOS off, like USB (Gen 1, 2026-11-29). */
    @Test public void analogProvesEos() {
        Map<String, String> on = tidalApp("MQA", "1", "44100");
        on.put("volumeData.volumeTag", "XLRRCA");
        Track t = Track.from(on, true);
        assertTrue(t.eosOn());
        assertEquals("PCM 44.1 kHz", ScreenView.quality(t));
        assertEquals("MQA 44.1kHz out · EOS on", t.badgeNote);
        assertEquals("44.1 kHz", ScreenView.appSourceLine1(t));

        Map<String, String> off = tidalApp("PCM", "0", "192000");
        off.put("volumeData.volumeTag", "XLRRCA");
        Track u = Track.from(off, true);
        assertFalse(u.eosOn());
        assertTrue(u.eosOffMaybe());
        assertEquals("PCM", ScreenView.quality(u));
        assertEquals(Track.EOS_192_HINT, ScreenView.qualityLine(u));
        assertEquals("192kHz out · check EOS", u.badgeNote);

        Map<String, String> hdmi = tidalApp("PCM", "0", "44100");
        hdmi.put("volumeData.volumeTag", "HDMI");
        assertFalse(Track.from(hdmi, true).eosOn());   // not measured: still "Can't be read"
    }

    @Test public void appNames() {
        assertEquals("TIDAL app", Track.appName("com.aspiro.tidal", null));
        assertEquals("Apple Music app", Track.appName(null, "Apple Music"));
        assertEquals("Apple Music app", Track.appName("com.apple.android.music", "Apple Music"));
        assertEquals("Android app", Track.appName("com.example.player", null));
        assertEquals("Foo app", Track.appName(null, "Foo app"));
    }

    /** The built-in TIDAL (playType 5) is untouched. */
    @Test public void builtInTidalUnchanged() {
        Map<String, String> s = new HashMap<>();
        s.put("playType", "5"); s.put("state", "3");
        s.put("playingMusic.title", "Hotel California (2013 Remaster)"); s.put("playingMusic.streamId", "tidal");
        s.put("playingMusic.streamQuality", "highres");
        Track t = Track.from(s, true);
        assertFalse(t.externalApp);
        assertEquals(null, t.appName);
        assertEquals("Internal player", t.playerLabel);
    }
}
