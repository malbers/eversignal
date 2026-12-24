package com.malbers.eversignal;

import static org.junit.Assert.assertEquals;

import java.io.File;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

/** 1.0.24 (OW18): the album's total measuring time is kept with the album and survives a restart. */
public class DrTookTest {
    @Rule public TemporaryFolder tmp = new TemporaryFolder();

    @Test public void topUpAddsFreshReplacesAndItSurvivesARestart() throws Exception {
        File dir = tmp.newFolder("files");
        DrScan.resetForTest();
        DrScan.init(dir);
        assertEquals(0, DrScan.tookFor("/music/album"));
        assertEquals(60_000, DrScan.addTook("/music/album", 60_000, false));
        assertEquals(90_000, DrScan.addTook("/music/album", 30_000, false));   // a top-up adds
        assertEquals(20_000, DrScan.addTook("/music/album", 20_000, true));    // a re-measure replaces
        assertEquals(20_000, DrScan.tookFor("/music/album"));
        DrScan.resetForTest();   // "app restart"
        DrScan.init(dir);
        assertEquals(20_000, DrScan.tookFor("/music/album"));
        assertEquals(0, DrScan.tookFor("/music/other"));
        DrScan.resetForTest();
    }
}
