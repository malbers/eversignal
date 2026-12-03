package com.malbers.eversignal;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** 1.0.17-beta.4 (Pierre C., 2026-11-30 / 12-01): L1 + L1b, Fetch lyrics retries with a cleaned title. */
public class Fixes117b4Test {

    private static final class FakeHttp implements UpdateCheck.Http {
        final List<String> urls = new ArrayList<>();
        final Object[][] replies;
        FakeHttp(Object[]... replies) { this.replies = replies; }
        @Override public Object[] get(String url) {
            urls.add(url);
            // 1.0.18-beta.3: nothing found ends with a title-only search; anything past the scripted replies is empty
            return urls.size() <= replies.length ? replies[urls.size() - 1] : new Object[]{200, "[]".getBytes(StandardCharsets.UTF_8)};
        }
    }

    private static Object[] reply(int code, String body) { return new Object[]{code, body.getBytes(StandardCharsets.UTF_8)}; }

    @Test public void pierresTitles() {
        assertEquals("Boogie Wonderland", LrcLib.cleanTitle("Earth, Wind & Fire With The Emotions",
            "01 - Earth, Wind & Fire With The Emotions - Boogie Wonderland"));
        assertEquals("You Make Me Feel Like Dancing", LrcLib.cleanTitle("Leo Sayer", "03 - Leo Sayer - You Make Me Feel Like Dancing"));
        assertEquals("Fifty Fifty", LrcLib.cleanTitle("Kenia Os & Lola Indigo", "06 - Kenia Os & Lola Indigo - Fifty Fifty_5.1"));
        assertEquals("Slay", LrcLib.cleanTitle("Kenia Os", "02 - Kenia Os - Slay_5.1"));
    }

    @Test public void eachPartOnItsOwn() {
        assertEquals("Slay", LrcLib.cleanTitle("Kenia Os", "02 - Slay"));
        assertEquals("Slay", LrcLib.cleanTitle("kenia os ", "Kenia Os - Slay"));
        for (String s : new String[]{"_5.1", "_7.1", "_4.0", "_2.0"}) assertEquals("Slay", LrcLib.cleanTitle("Kenia Os", "Slay" + s));
    }

    @Test public void artistOnlyWhenItMatchesTheTag() {
        assertEquals("Somebody Else - Slay", LrcLib.cleanTitle("Kenia Os", "02 - Somebody Else - Slay"));
        assertNull(LrcLib.cleanTitle("Kenia Os", "Somebody Else - Slay"));
        assertNull(LrcLib.cleanTitle("Kenia", "Kenia Os - Slay"));
    }

    @Test public void ordinaryTitlesAreLeftAlone() {
        for (String t : new String[]{"Slay", "1999", "7/11", "Song 2", "Version 5.1", "Kenia Os", "Slay_5.1 live"})
            assertNull(t, LrcLib.cleanTitle("Kenia Os", t));
    }

    @Test public void neverEmpty() {
        assertNull(LrcLib.cleanTitle("Kenia Os", "_5.1"));
        assertNull(LrcLib.cleanTitle("Kenia Os", null));
        assertNull(LrcLib.cleanTitle(null, "Slay"));
    }

    @Test public void rawTitleFirstThenCleaned() throws Exception {
        FakeHttp h = new FakeHttp(reply(404, "{}"), reply(200, "[]"), reply(404, "{}"),
            reply(200, "[{\"duration\":182,\"syncedLyrics\":\"[00:06.19]Po\"}]"));
        assertEquals("[00:06.19]Po", LrcLib.fetch(h, "Kenia Os & Lola Indigo", "06 - Kenia Os & Lola Indigo - Fifty Fifty_5.1", "K de Karma", 181_000));
        assertEquals(4, h.urls.size());
        assertTrue(h.urls.get(0).contains("track_name=06+-+Kenia"));
        assertTrue(h.urls.get(2).contains("track_name=Fifty+Fifty&"));
        assertTrue(h.urls.get(3).contains("track_name=Fifty+Fifty&"));
    }

    @Test public void aHitOnTheRawTitleSendsNoRetry() throws Exception {
        FakeHttp h = new FakeHttp(reply(200, "{\"syncedLyrics\":\"[00:01.00]x\"}"));
        assertEquals("[00:01.00]x", LrcLib.fetch(h, "Kenia Os", "02 - Slay", null, 125_000));
        assertEquals(1, h.urls.size());
    }

    @Test public void anOrdinaryTitleIsAskedOnce() throws Exception {
        FakeHttp h = new FakeHttp(reply(404, "{}"), reply(200, "[]"));
        assertNull(LrcLib.fetch(h, "Kenia Os", "Slay", null, 125_000));
        assertEquals(3, h.urls.size());   // get, search, and (1.0.18-beta.3) the title-only last try
        assertTrue(h.urls.get(2).endsWith("/api/search?track_name=slay"));
    }

    @Test public void theRetryKeepsTheLengthCheck() throws Exception {
        FakeHttp h = new FakeHttp(reply(404, "{}"), reply(200, "[]"), reply(404, "{}"),
            reply(200, "[{\"duration\":220,\"syncedLyrics\":\"[00:01.00]wrong version\"}]"));
        assertNull(LrcLib.fetch(h, "Leo Sayer", "03 - Leo Sayer - You Make Me Feel Like Dancing", null, 171_000));
    }
}
