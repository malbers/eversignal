package com.malbers.eversignal;

import static org.junit.Assert.*;

import org.json.JSONObject;
import org.junit.Test;

/** 1.0.24-beta.5 (QU4, Michael 12/24): who is next in a mix: artist and album in the queue. */
public class Fixes124b5QueueTest {
    @Test public void oneLineWithArtistAndAlbum() {
        assertEquals("Ophelia  ·  The Lumineers  ·  Cleopatra", String.join("", ScreenView.queueParts("Ophelia", "The Lumineers", "Cleopatra")));
    }
    @Test public void missingPartsLeaveNoSeparator() {
        assertEquals("Song", String.join("", ScreenView.queueParts("Song", null, null)));
        assertEquals("Song", String.join("", ScreenView.queueParts("Song", "", "  ")));
        assertEquals("Song  ·  Album", String.join("", ScreenView.queueParts("Song", "", "Album")));
        assertEquals("Song  ·  Band", String.join("", ScreenView.queueParts("Song", "Band", null)));
        assertEquals("", String.join("", ScreenView.queueParts(null, null, null)));
    }
    @Test public void aJsonNullIsNotTheWordNull() throws Exception {
        JSONObject q = new JSONObject("{\"artist\":null,\"album\":\" Cleopatra \"}");
        assertEquals("", Poller.words(q, "artist"));
        assertEquals("Cleopatra", Poller.words(q, "album"));
        assertEquals("", Poller.words(q, "title"));
    }
    @Test public void theSoonerWakeWins() {
        assertEquals(0, ScreenView.sooner(0, 0));
        assertEquals(5, ScreenView.sooner(0, 5));
        assertEquals(5, ScreenView.sooner(5, 0));
        assertEquals(3, ScreenView.sooner(5, 3));
    }
}
