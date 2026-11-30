package com.malbers.eversignal;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** 1.0.16-beta.6 (Pierre C., 2026-11-27): the "This track" DR row while an album run is going. */
public class Fixes116b6Test {

    private static DrScan.Album album(int done, int total, boolean running) {
        DrScan.Album a = new DrScan.Album("/music/Black Sabbath/Paranoid");
        a.done = done; a.total = total; a.running = running;
        return a;
    }

    /** His screenshot: album at "measuring 3 of 7", tracks 1-2 done, the playing track not reached yet. */
    @Test public void waitingWhileAlbumRunHasNotReachedTheTrack() {
        assertEquals("waiting, album at 3 of 7…", ScreenView.trackDrLabel(false, null, null, album(2, 7, true)));
    }

    @Test public void resultWinsOnceTheRunReachesTheTrack() {
        DrScan.Item t = new DrScan.Item("03 - Planet Caravan.flac", 10.2, -1.5, -16.0);
        assertEquals("DR10   peak -1.5 dB · rms -16.0 dB", ScreenView.trackDrLabel(false, t, null, album(3, 7, true)));
    }

    @Test public void notMeasuredWhenNoRunIsGoing() {
        assertEquals("not measured", ScreenView.trackDrLabel(false, null, null, album(0, 7, false)));
        assertEquals("not measured", ScreenView.trackDrLabel(false, null, null, null));
    }

    @Test public void ownTrackMeasureAndReasonsStillWin() {
        assertEquals("measuring…", ScreenView.trackDrLabel(true, null, null, album(2, 7, true)));
        assertEquals("can't measure: DSD", ScreenView.trackDrLabel(false, null, "DSD", album(2, 7, true)));
    }

    @Test public void counterNeverPassesTheTotal() {
        assertEquals("waiting, album at 7 of 7…", ScreenView.trackDrLabel(false, null, null, album(7, 7, true)));
    }
}
