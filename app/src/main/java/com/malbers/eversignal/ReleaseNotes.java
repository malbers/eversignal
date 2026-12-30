package com.malbers.eversignal;

import java.util.ArrayList;
import java.util.List;

/**
 * 1.0.10: release notes inside the app. The notes ship in the APK (no network), newest first, written from the
 * GitHub release text. The update offer (A2) shows the NEXT version's notes, taken from the release text the
 * once-a-day update check already downloads, so it adds no request of its own.
 *
 * Dialog lines use two prefixes: "# " = version header, "• " = bullet; anything else is a plain line.
 */
public final class ReleaseNotes {
    private ReleaseNotes() {}

    /** 1.0.12: the last bullet of 1.0.12, right above the "Allow file access" button in the update dialog. */
    static final String WHY_FILES_NOTE = "One new permission: EverSignal asks to read your files, so it can show the art in your album folders and your lyrics. It only reads. It never changes or deletes anything.";

    /** {version, date, bullet...}, newest first. Add the new release at the top on every version bump. */
    static final String[][] NOTES = {
        // 1.0.25: MZ1, CV1, RG1.
        {"1.0.25", "2026-12-30",
            "Happy New Year! Thank you all for your support. What should EverSignal do in 2027? Send me your suggestions, wishes or dreams: Settings › Help & feedback.",
            "See loud tracks move! Tap AVG on the Level page: the bar follows an estimated average, thin lines mark the peaks. Left channel only (all Eversolo's API shares). Not on DMP-A8/A10 yet.",
            "Meter trim, truer than before! Drag the L/R bars left: the numbers and colors now move with them. Audio, PEAK and HOT never change. Thanks to Volodymyr!",
            "Converting to DSD? Know what changes! On a DMP-A6's own outputs it plays about 1.7 dB quieter. Tap the badge to see it, so you can match the volume before you compare.",
            "ReplayGain in your language! If your player writes decimals with a comma (\"-7,36 dB\"), EverSignal now reads the value right. Thanks to Luigi L.!",
            "The holiday theme is packed away! The snow, the lights and the switch are gone."},
        // 1.0.24: BG1 / LC1 / LY4. Short, exciting first (RN1).
        {"1.0.24", "2026-12-24",
            "Happy Holidays! Thank you all for your support and your feedback.",
            "EQ with Roon, read right! With Roon Ready playing and your Eversolo's EQ on, EverSignal now says \"EQ active\", not \"EQ skipped\". Thanks to Dave M.!",
            "DSD over DoP, read right! A USB DAC that takes DSD as DoP now shows \"DSD via DoP\", in green, instead of \"DSD → PCM\".",
            "Pick up where you left off! Turn on \"Reopen on last screen\" in Settings › Playback & app to open on the screen you last used, art and lyrics too. Thanks to Luigi L.!",
            "The queue button stays put! On the last song it now says \"QUEUE · Last song\", so you can still open the list and jump back.",
            "See who's next! The queue now shows the artist and album next to every song, and UP NEXT shows the artist too. Long lines scroll by themselves.",
            "foobar DR logs, found far more often! EverSignal now reads your foo_dr.txt when file names are cut short, have no track numbers, or the files have no tags.",
            "Lyrics for more songs! Files with no tags, named like \"V23_14 - Artist - Title\", can now find their lyrics.",
            "Streaming buffer! A blue-gray band on the seek bar shows how much of a Tidal or Qobuz track is loaded ahead. It follows Eversolo's caching for online music. Thanks to Dave M. for the idea!",
            "Meter trim! Bars stuck in the red? On the Level page, swipe right to left on the bars to lower them. Tap the TRIM badge to switch it off. Display only: audio and PEAK never change.",
            "A prettier art page! The cover now sits on a soft, blurred glow of its own colours, the same look as the lyrics page. Thanks to Pierre C.",
            "Tidier when there are no lyrics! The big cover is gone and the message and buttons sit in the middle, well clear of the seek bar, so no more skipping ahead by accident.",
            "The album's measuring time stays! The \"took 10:13\" on the Level page is now kept with the album and shows every time you come back, and it is in Save to Download too. Thanks to Pierre C.",
            "A glow on the bar! The Simple screen's seek bar now has a soft glow at the playhead while a track plays."},
        // RN1 (Michael 12/15): from 1.0.23 the app shows SHORT bullets, headline + 2.5 sentences max ("a lot to parse
        // on a small screen"); the fuller text for the release page lives in LONG below.
        // 1.0.22 shipped only as betas and is folded into 1.0.23 (Michael 12/16: "let's combine them both").
        {"1.0.23", "2026-12-18",
            "How was this CD ripped? Now EverSignal tells you! Detail › Track & file reads the log EAC (any language) or the Eversolo's CD Ripper left in the album folder and shows if the rip checks out.",
            "A tidier Settings! Sections run down the left, one screen each, so everything is easy to find. Tap a QR code to enlarge it for scanning.",
            "Which version am I on? It's now at the bottom right of the Simple screen too.",
            "DMP-A10 level meter, read right! The A10 meters about 8 dB higher than the A6, so EverSignal now reads it the A10's way: the real PEAK down to −45 dB, and HOT off. Thanks to Jos V.",
            "Why does DSD light HOT so often? Now the Level page tells you! The player meters DSD about 6 dB hot, and the music reaches your DAC as DSD, untouched, so nothing is clipped.",
            "New free app from me: EverEQ! Your hearing test, turned into an EQ for your player. Find it in Settings › My free apps.",
            "Happy Holidays to everyone! Thanks for your support and feedback."},
        {"1.0.21", "2026-12-14",
            "Help on your phone! Settings has a Help button next to Release notes: scan its QR code, or go to malbers.github.io/eversignal/help, for every screen, what to tap, and answers to common questions.",
            "Everything in the file! Detail › Track & file has a new Metadata section with the file's own tags: comments first, then anything Credits can't show, custom tags included. SACD ISOs show the disc's own text: songwriter, ISRC, catalogue number, disc date. Thanks to René G. C.",
            "Auto-fetch lyrics for a whole album! On a track with no lyrics, tap \"Auto-fetch this album\" next to Fetch lyrics: this track and the rest of the album get their lyrics from LRCLIB by themselves while the lyrics screen is up. Your own lyrics files still come first. Thanks to Jos V.",
            "Optical, coax, USB and ARC inputs, read right! Play a CD player or TV into the Eversolo and EverSignal shows the input and the rate the player sends out (\"PCM 44.1 kHz\"), with the level meter. No more \"Hi-res stream\", no old track title, and no spectrum, time or DR where an input has none, the same as the Eversolo's own screen. Thanks to Ola L.",
            "Jump to any song! UP NEXT is now a button above the cover. Tap it for the whole queue, with the playing track marked, then tap any track to play it. Works for albums and SACD ISOs, so no more leaving EverSignal to pick a song.",
            "Numbers on the Level page! Switch the spectrum to NUMBERS for each channel's level now, max and min in dBFS, next to the file's own DR. Thanks to Rich P.",
            "What does the lock mean? Tap the volume or its lock at the top: it says whether volume passthrough is on, what the volume is doing to your music, and why. Thanks to Miki222.",
            "Calmer Detail pages! The page dots fade out after 5 seconds and come back when you touch or swipe. Thanks to Miki222.",
            "No more clearing PEAK by accident! UP NEXT moved away from the meter, and the right side has more room to breathe.",
            "Cleaner lyrics screen! The black blocks on either side of the stats strip under the lyrics are gone.",
            "foobar DR logs on 2-disc albums! When both discs sit in one folder, EverSignal now matches the log by song title, so the foobar results show. Don't forget EverSignal reads the foo_dr.txt in each directory for the DR screen!",
            "How long did that take? A finished album measurement now says how long it took. Thanks to Pierre C.",
            "Want to say thanks? Settings has a Donate button next to Send feedback, with QR codes to buy me a coffee or subscribe to my YouTube channel (https://www.youtube.com/@malbers). Thank you!",
            "Which version am I on? It's now at the bottom right of every Detail page but the first."},
        {"1.0.20", "2026-12-12",
            "Big release! Thank you to Pierre C., Jos V., Rich P. and Václav H. Most of what's below came from your feedback, so keep it coming!",
            "## Signal path",
            "DSD sent as PCM over HDMI? Now you see why! When your HDMI amp or TV is off, in standby, or can't take DSD, the Eversolo sends PCM, and the OUTPUT box now says \"HDMI: no DSD\". Tap the badge for the full story. Thanks to Pierre C.",
            "## Lyrics",
            "Lyrics with the album! The lyrics view now shows the cover, title, artist and time at the top right, with the cover softly blurred behind the words. Thanks to Pierre C. for the design.",
            "Your own lyrics files! A .txt with the same name as the song, next to it, now shows as lyrics. It isn't timed, so tap Look for timed lyrics to get a timed version from LRCLIB when there is one. Thanks to Pierre C.",
            "A seek bar you can read! Ticks mark every minute, and the times sit at both ends. Ticks the song has passed turn dark, so they never disappear. Thanks to Pierre C.",
            "A seek bar even without lyrics! A song with no lyrics now has the same seek bar as one with lyrics. Thanks to Pierre C.",
            "Clearer lyrics lookups! When LRCLIB has nothing, the line under the cover says so for a few seconds, then just \"No lyrics\". Only real buttons have a box now. Thanks to Pierre C.",
            "SAVE LYRICS remembers! Once a song's lyrics are saved, the button says LYRICS SAVED, and a tap just reminds you where the file is. Thanks to Pierre C.",
            "## Full-screen mode",
            "Zoom in further on wide booklet pages! A long fold-out page now pinches in as far as a cover does, so the small print gets big enough to read.",
            "Huge pictures no longer close EverSignal! A very large cover or booklet scan now opens like any other.",
            "A tap no longer closes full screen! Tap the picture to bring the controls back. To leave, tap ✕ at the top left, or Back on the Eversolo. Thanks to Pierre C.",
            "Nothing in the way of your art! Left alone, the buttons now disappear completely. One tap brings them back.",
            "One ZOOM button! FIT is gone. The button at the top right zooms in 2x on the centre, and tapped again shows the whole picture. Pinch and double-tap still work. While you're zoomed in, the slideshow waits, and Back takes you out of the zoom before it leaves full screen. This one's for you, Václav H. No more squinting at the liner notes.",
            "Easier to tap from a phone! The ✕ and ZOOM buttons are a bit bigger, and can be tapped well around them. ZOOM also moved away from the Eversolo's spinning disc. Handy when you control the Eversolo from its app's Screen page. Thanks to Pierre C.",
            "COVER is now ART. With lyrics up, the button that takes you back to the pictures says ART, since it shows booklet pages too.",
            "Skip through a track in cover view! A thick seek bar, with a tick every minute, sits above the stats line. Tap where you want to go.",
            "Only a cover? Swipe for more! On an album with just its cover, or no art at all, EverSignal points you to AddMyCoverArt, my free app that finds the back cover, booklet and disc. Already have it? One tap opens it.",
            "No lyrics? You get the cover. A track without lyrics now shows its cover, big, with a small note instead of an empty screen.",
            "Looking for more art? If you have AddMyCoverArt, swipe past an album's last picture for a quick way to open it. The slideshow never stops there.",
            "## Player buttons",
            "DSP on the A8 and A10! On their XLR/RCA outputs, the EQ button now says DSP and opens the player's DSP page, where the processing for those outputs lives. Thanks to Rich P.",
            "The VU button now names your own player, instead of always saying DMP-A6. Thanks to Jos V.",
            "A rare crash when touching the screen with more than one finger is caught. Thanks to Jos V.",
            "## Dynamic range",
            "Already measured in foobar? EverSignal reads it! Keep foobar's DR log (foo_dr*.txt) in the album folder, and EverSignal shows those numbers for the tracks it hasn't measured, marked \"foobar log\". Thanks to Pierre C.",
            "Dynamic range has its own page! Tap Detail and swipe once: it now sits right after Overview, and Overview tells you it's there. Everything else moves along one page.",
            "See the format next to the DR! FLAC, WAV, ALAC, DSF and more, for the track and the album. While it measures, you see what it's reading and for how long.",
            "SACD ISO track names from the disc itself! The dynamic range list now names every track of an ISO, not only the one that's playing.",
            "DST-compressed SACD tracks now say \"DST not supported\" instead of \"can't read\".",
            "Saved files all go to one place: Download/EverSignal.",
            "No file access? The dynamic range page now has an Open Settings button to allow it.",
            "## Level meter",
            "A steadier meter! When one reading from the player arrives late or empty, the bars now hold instead of dipping for a moment. Thanks to Rich P.",
            "## Reliability",
            "New pictures show up right away! Pictures you add with AddMyCoverArt now count on Simple as soon as you come back. Thanks to Pierre C.",
            "If EverSignal ever gets stuck, it now notes where, and offers that through Feedback next time, just like a crash report. Thanks to Jos V.",
            "When Android closes EverSignal for not responding, the report now says why, and what the screen was busy drawing. Thanks to Jos V.",
            "## Housekeeping",
            "Read the notes on your phone! What's New has a Read on phone button that shows a QR code to the full release notes, handy for reading or translating them. Thanks to Pierre C.",
            "Old installers tidied up! After an update, EverSignal offers to remove the old installers its own Download button saved. It lists every file first, and nothing goes without your tap. Installers you copied in yourself are only pointed out, in Files › Download. Thanks to Pierre C."},
        {"1.0.19", "2026-12-09",
            "Big release! Thank you to Pierre C., Václav H., Rich P., Justin P. and Ola L. Most of what's below came from your feedback, so keep it coming!",
            "## Dynamic range",
            "Dynamic range for DSD! DSF, DFF and SACD ISO files can now be measured. Android can't decode DSD, so EverSignal converts it itself, and the results match foobar track for track (checked on a real SACD). An SACD ISO is measured as its own album, from its stereo area. DST-compressed SACDs can't be measured yet. Thanks to Pierre C. for asking.",
            "ALAC and AIFF too! Apple Lossless (.m4a) and AIFF files, which the player can't decode for apps, now measure as well, sample for sample the same as on a computer.",
            "Measuring pauses the music. A whole album, or a DSD track, reads every file in full, so EverSignal pauses playback first and lets the player do one job at a time. It's quicker that way too. You choose: Pause and measure, or Not now. A single track of anything else just measures.",
            "Re-measure track! A track you already measured gets a Re-measure track button, handy when a folder holds just one FLAC or MP3. The album button reads Re-measure album, and a one-track album now says \"1 track\". Thanks to Václav H. for spotting that one.",
            "## Lyrics",
            "Lyrics you can read from the couch! Full-screen lyrics are twice as big, the current line stands out, and long lines shrink to fit instead of losing words. Reading on a nearby screen or a PC? Switch off Large lyrics in Settings for the normal size. The LYRICS, COVER and SAVE LYRICS buttons now dim instead of disappearing, so they're always there to tap, and the bar under the lyrics is thicker and dims instead of vanishing, so a tap on it always jumps. Tap any lyric line to jump there too. Thanks to Pierre C.",
            "## Full-screen mode",
            "Pinch to zoom! In full screen, spread two fingers on a cover or booklet page to zoom in, then drag with one finger to look around. To see the whole picture again, double-tap, or tap FIT at the top right. Zoomed pictures stay sharp: EverSignal reads the part you're looking at from the original file. Leave it alone and the slideshow moves on as usual. Václav, this one is for you.",
            "## Performance",
            "Smoother and cooler! EverSignal now draws on the Eversolo's GPU instead of its CPU. Scrolling titles, zoom, lyrics and the meters all move more smoothly, and EverSignal uses a fraction of the CPU it did, so the player runs cooler. With nothing playing, the level meter now checks the player once a second instead of about 25 times, and jumps back to full speed the moment you press play. We found all this while measuring the A6's temperatures. Thanks to Pierre C. for pushing on it.",
            "## Level meter",
            "Meters that move like the Eversolo's own! The spectrum and level bars jump with the music and fall the way the player's own screen does, and the peak marks drift down instead of snapping. Pause, and the bars drop cleanly to zero.",
            "Tap to clear! Tap PEAK, HOT COUNT or a HOT light to start PEAK and the HOT count over, without leaving the track. Works on the Level page and on Simple's HOT light. Thanks to Rich P. for the idea.",
            "DMP-A8 owners: the level meter reads right! The A8's meter covers 50 dB in a straight line, where the A6's covers about 20, so EverSignal showed levels too high: a −10 dB tone read −3.3. Now −10 reads −10, HOT lights at the same level as on the A6 (about −2 dB), and PEAK shows the real number, from −45 to 0 dB. Thanks to Rich P. for measuring it, tone by tone.",
            "DMP-A8 owners: the spectrum is labelled right! Rich P. filmed a full test sweep on his A8 Gen 2, and it showed the A8's 20 bars cover about 40 Hz to 1 kHz, where the A6's run from 50 Hz to 20 kHz. The bars now carry the A8's own labels. And thanks to Rich's test-tone ladder, their height now means the same level as on the A6. The A8's spectrum data stops at about −11 dB, so on an A8 the bars never quite reach the top.",
            "## Reliability",
            "Fixed a crash on lossless streams! Swiping to the Track & file page while Qobuz or Spotify Lossless played could close EverSignal, seen on a DMP-A8. Found the same evening thanks to Justin P., who sent the first crash report through the new Feedback code.",
            "Fixed a crash while measuring an album! If a track finished measuring at the exact moment the screen redrew, EverSignal could close. Rare, but it's been there since dynamic range arrived, and the new crash report caught it right away.",
            "Crash reports! If EverSignal ever closes by itself, it tells you the next time you open it. Scan the Feedback code (gear › Feedback) with your phone: the crash report is already filled in, so just add what you were doing and press Submit. A copy is also saved in Download › EverSignal. Nothing is sent on its own.",
            "## Small fixes",
            "Pop-up messages now stay on screen for at least 5 seconds.",
            "Settings now says File access is what DR needs. Thanks to Ola L.",
            "The last lyric line no longer sits under the bar at the bottom. Thanks to Pierre C.",
            "The badge no longer gets stuck on \"Checking…\" on some files."},
        {"1.0.18", "2026-12-04",
            "HOT now tells you why! We measured it: the level meter reads after the Eversolo's EQ. So when a track hits the top while EQ is on, the Level page says so and points you at EQ GAIN, the setting that gives you headroom. Thanks to Rich P. for asking where the meter reads.",
            "DMP-A8 and A10 owners: the volume verdict is right now! On the A8 and A10 the XLR/RCA volume is analog, set after the DAC, so turning it down doesn't change the samples. EverSignal no longer says \"Volume −20 dB\" or tells you to use passthrough there: it shows the real verdict, with \"analog volume\" under it. USB, optical, coax and HDMI are unchanged. Thanks to Rich P. and Nuno B.",
            "Install from Settings! Check for updates now installs the new version right there, the same way the update pill does. No more hunting for the file in Download.",
            "5.1 on a stereo output, spelled out! When a 5.1 or 7.1 file plays out XLR/RCA, optical or coax, the OUTPUT box now says \"2 ch · downmix\", so you can see at a glance it leaves as stereo. Thanks to Pierre C.",
            "Save lyrics! Lyrics you fetched can now be saved as an .lrc file: tap SAVE LYRICS next to COVER. It goes to Download › EverSignal › Lyrics, named after the song, so you can copy it next to the song and keep it with your music. A box tells you where it went and which album folder to copy it into. SACD ISOs and CUE albums get one file per song, and lyrics without timings are saved as plain text (.txt). If a song only has untimed lyrics, full screen now says so. EverSignal still never writes into your music folders itself. Thanks to Pierre C.",
            "ReplayGain, caught! With ReplayGain on, the Eversolo turns tagged tracks up or down, so they aren't bit-perfect. EverSignal now says so (\"ReplayGain −6 dB\") instead of Bit-perfect. Files without ReplayGain tags are untouched. Thanks to a viewer for asking.",
            "Passthrough at a glance! The lock next to the volume is now always there: yellow and closed when Passthrough is on, grey and open when it's off. Detail spells it out (\"Passthrough On (0 dB)\").",
            "Fetch lyrics finds more! If nothing turns up, EverSignal tries the song title on its own as a last step, keeping only a match by the same artist. Thanks to Pierre C. for the tip.",
            "Don't see the level meter? It needs Eversolo firmware 1.6.40 or newer, a public beta right now. On older firmware the player doesn't report levels, so the meter stays hidden. Check your firmware in Settings › About. Thanks to an owner for asking.",
            "Smaller fixes: Apple Lossless (ALAC) files now say plainly that this player can't decode them for dynamic range. The HOT note now points to EQ GAIN inside your EQ preset. The HOT count no longer runs away on a loud passage that sits right at the top: a new HOT counts only after the level drops back a step. The meter is calibrated on the DMP-A6; readings on the DMP-A8 Gen 2 are under investigation."},
        {"1.0.17", "2026-12-02",
            "Level meter (Eversolo firmware 1.6.40 or newer)! A debugging meter under the cover: see how hot the output is, whether it hit the top of the scale (HOT), and whether both channels are alive. Tap it for the Level page: peak, how often it hit the top, left/right balance with a plain-words note when one side is lower, and the spectrum (left channel). Needs Eversolo firmware 1.6.40 or newer; on older firmware nothing changes.",
            "Fetch lyrics finds more! For your own files, EverSignal now looks a song up by the title and artist stored in the file, not just the file name, so a rip like \"01.Run-Around-Blues Traveler\" is found. No tags? It leaves off the track number and the artist. No artist? It uses the artist folder. And if a song has timed lyrics, you now get those, even when the closest match only has plain text. Songs you fetched without timing can be fetched again. Thanks to Pierre C.",
            "Smaller fix: if the daily update check can't reach GitHub, EverSignal tries again the next time it starts instead of waiting a day."},
        {"1.0.16", "2026-11-27",
            "Fetch lyrics! No .lrc file for a song? Tap LYRICS, then Fetch lyrics, and EverSignal looks it up on LRCLIB (lrclib.net), a free lyrics library, with synced lyrics when they exist. Works for streams too. They're kept in EverSignal's own storage, so next time they're just there. Only your tap sends anything: the song's artist, title, album and length.",
            "Your DR results come back from your saved logs! EverSignal takes results back from the DR logs you saved to Download › EverSignal, even logs saved on another Eversolo with the same music. And results measured before 1.0.15 now get their backup the first time you open the app.",
            "Dynamic range follows along! While an album is measuring, the screen scrolls with the results so the newest track is always in view. Scroll up to read earlier tracks and it waits; scroll back down and it follows again.",
            "Lyrics you can jump around in! Drag the lyrics (or use the mouse wheel or the Up and Down arrows) to read ahead or back without the music moving; after a few seconds they glide back to where you are. Tap any line of synced lyrics to jump straight to it, and a thin progress bar under the lyrics lets you tap anywhere in the song. It fades away after a few seconds so full screen stays clean; touch it to bring it back. Thanks to Pierre C.",
            "Apps, read honestly! Playing the TIDAL app, Apple Music or another app on the Eversolo? Instead of \"Format not reported\", EverSignal now names the app and shows what the player gets from it (\"PCM 44.1 kHz\"), its live output rate, and MQA whenever the player flags it. At 192 kHz it no longer guesses \"EOS off?\": a hi-res track leaves at 192 too, so it asks you to check EOS in Settings.",
            "Tap to skip ahead! Tap anywhere on the progress bar on the Simple screen to jump to that moment, just like the Eversolo's own player.",
            "Time to read! Info panels and the \"DR log saved\" message now stay on screen until you tap, so there's time to note where the file went. Thanks to Pierre C.",
            "Smaller fixes: while an album is measuring, the track playing now says it's waiting its turn instead of \"not measured\". An MP2 file now says DR isn't available for MP2, instead of \"files on the Eversolo only\"."},
        {"1.0.15", "2026-11-27",
            "SACD ISOs, each with its own art! When several ISOs share a folder, every album now shows only its own cover (\"<ISO name>.jpg\") and its own extras from Scans/<ISO name>/, the layout AddMyCoverArt 1.1.2 saves. An ISO alone in its folder works as before.",
            "Full-Screen Album Mode, truly full screen! Once the slideshow turns the page, the stats line fades away and the picture gets the whole screen. Swipe, or a new track, and it comes back until the next page turn. Lyrics keep it.",
            "Back goes back! Back now steps out one screen at a time: Detail to Simple, Settings to where you opened it, and only Back from Simple leaves EverSignal.",
            "Dynamic range, tidier! The Measure buttons sit right under the results, the explanation moved behind an Info button (with where saved logs go), a track you measured on its own shows in the album list straight away, and the \"Saved\" message stays up long enough to read. Thanks to Pierre C.",
            "Your DR results survive a reinstall! EverSignal keeps a copy of its measurements in Download › EverSignal and takes them back after a fresh install.",
            "Smaller fixes: DTS tracks show as Lossy, never Bit-perfect (thanks to Pierre C.); Dynamic range on an SACD ISO says it isn't available for DSD yet, instead of \"files on the Eversolo only\"; the Device panel's output line now says it's the Eversolo's own description (\"HDMI, per the Eversolo\")."},
        {"1.0.14", "2026-11-25",
            "Sound styles, caught! On firmware 1.6.40 and later, a sound style (EVS) changes your music, so EverSignal no longer calls it Bit-perfect: you see an amber Sound style on, it leads the Processing column, and an EVS on/off line sits under Sub. Older firmware is unaffected.",
            "SACD ISO, done right! ISO tracks show as DSD native, with 2&6 ch and DST64 just like the Eversolo's own screen, and the badge explains both. Thanks to Pierre C.",
            "Apple Music, in full! The Apple Music app's cover shows up, and its own quality, like Hi-Res Lossless, appears next to the badge. With EOS on you also see the track's sample rate.",
            "Beta builds! A new Beta updates switch in Settings lets you try new features a few days before everyone else. Betas show up in the same Update pill. It's off by default, so nothing changes unless you switch it on.",
            "Install updates in one tap! The Update pill now downloads and installs the new version itself. The first time, Android asks you to allow EverSignal to install apps.",
            "Lyrics, calmer! Lyrics stay on from track to track, say \"No lyrics\" when a track has none, and sit on a soft gradient in the album's own colour. The button says COVER while lyrics are up, so the way back is obvious. Thanks to Pierre C.",
            "Dynamic Range for Library plays! Albums played from the Library now measure too, EverSignal tells you why a file can't be measured (Dolby, DSD), and Save to Download keeps a foobar-style log. Thanks to Pierre C.",
            "Full-Screen Album Mode follows the track! In a folder that mixes albums, the picture now changes with each track, and long titles scroll gently instead of being cut off. Thanks to Václav H.",
            "Smaller fixes: ALAC 24/96 tracks the Eversolo reports as \"0.001 kHz\" now read right; three copies of the same song no longer get mixed up; PCM sent out as DSD says Converted to DSD; a 5.1 track on a stereo output says it's downmixed; a fresh open always starts on Simple."},
        {"1.0.13", "2026-11-22",
            "Dynamic Range! See how much a master was squashed, per track and per album: DR, peak and loudness, measured right on your Eversolo, with the same numbers as foobar's DR Meter. Detail, Track & file, then Measure track or Measure album (needs File access). The track's DR shows on the Simple screen too. Thanks to Pierre C.",
            "Simple Redesign! A cleaner Simple screen: a big verdict badge with the quality next to it, a signal path from Source to Port that turns amber exactly where your music gets changed, and bitrate, file size and input in one row.",
            "New Settings! Everything on one screen in two columns: a Slideshow speed for Full-Screen Album Mode (5 to 60 s), a File access switch, and Send feedback one tap away. File access switch thanks to Pierre C.",
            "EOS, made visible! Playing Apple Music or another app on the Eversolo? EverSignal shows EOS on when the Eversolo's original-sample-rate engine is passing the app's music through, and an amber EOS off? when Android looks to be resampling it to 192 kHz. Tap the badge for how to fix it.",
            "Dolby Atmos files, fixed! Atmos .m4a tracks no longer show as Bit-perfect ALAC. EverSignal reads the real format from the file: E-AC-3, 5.1, Dolby Atmos. Thanks to Pierre C.",
            "Smaller fixes: the quality word in orange; the Eversolo's generic music-note picture counts as no cover; Checking when you come back to EverSignal, instead of an old verdict."},
        {"1.0.12", "2026-11-20",
            "Full-Screen Album Mode! Tap the cover to see every picture for the album: front, back, inlay, booklet scans in a subfolder, even the art tucked inside your files. It flips through them on its own every 10 seconds. Swipe to step through, tap to close. A tiny 1/3 in the corner of the cover tells you there's more to see. Thanks to Václav H.",
            "Lyrics! If a track has an .lrc file with the same name, a LYRICS button appears in Full-Screen Album Mode and shows the words big, in time with the music. Thanks to Pierre C.",
            "Missing covers, fixed! EverSignal now finds your covers itself, straight from the album folder: cover.jpg, folder.jpg or the art inside your files. Multi-disc sets with the cover one folder up work too. No more blank squares or generic music notes. Thanks to Václav H. and Pierre C.",
            "Channels on screen! 24-bit · 2 ch, 1-bit · 5 ch, right on the Simple screen and in Full-Screen Album Mode.",
            "Framed covers! A thin border in a colour picked from the art. Prefer it plain? Switch it off on Settings & about. Thanks to Václav H. for the idea.",
            "VU button, fixed! It goes to the VU meters and stays there, no more bouncing back. Thanks to Pierre C.",
            "Stay in front, smoother! Allow the permission once and it switches on by itself.",
            WHY_FILES_NOTE},
        {"1.0.11", "2026-11-19",
            "Clearer updates! You see the download's progress, on Settings too, and the reason if it fails. A download that stops moving is cancelled after a minute.",
            "EQ, the way the Eversolo really does it! It only applies EQ to its own player, stereo PCM up to 192 kHz. For DSD, multichannel, higher rates and AirPlay or casts, EverSignal now says EQ skipped.",
            "AAC, matched! It shows 16-bit, the same as the Eversolo's own screen.",
            "Stay in front, sticky! It stays on when you leave with Back. Only a tap on the switch itself turns it off.",
            "Easier QR code! Bigger blocks on the Feedback page, quicker to scan.",
            "More patient covers! If the player first says a track has no cover, EverSignal asks again before giving up."},
        {"1.0.10", "2026-11-18",
            "Settings & about page! Tap the gear at the top (tap it again to go back).",
            "Everything in one place! Your version, these release notes, Check for updates, the Stay in front switch, Reset today's listening stats, and the feedback QR code. The swipe pages are back to the five stats pages.",
            "A real Stay in front switch! It used to hide at the bottom of the first Detail page, and it now comes back faster after you start music from the Eversolo phone app or AirPlay.",
            "What's new, built in! After an update, EverSignal shows what's new once. Tapping the Update pill shows it before you download.",
            "Faster covers! They load in the background and retry if the player is slow to send them."},
        {"1.0.9", "2026-11-18",
            "A neater Simple screen! The play controls sit centred on the whole screen, Up next moved under the cover, and the rows have a little more space."},
        {"1.0.8", "2026-11-18",
            "Apple Lossless, fixed! ALAC .m4a files no longer show as Lossy, and hi-res ALAC shows its true rate. Thanks to Nic S.",
            "\"Checking…\" badge! While a new track settles, the badge shows a grey \"Checking…\" instead of a blank.",
            "Centred controls! The play buttons sit centred under the progress bar. Thanks to Bruce M.",
            "Readable bitrate! The Bitrate tile reads in kbps / Mbps."},
        {"1.0.7", "2026-11-17",
            "File browser covers, fixed! Album covers now show for songs started from the file browser, not only from the Library. Thanks to Jaro S. and Giuseppe V."},
        {"1.0.6", "2026-11-17",
            "EQ button! It sits next to VU: one tap opens the Eversolo's EQ screen, and it lights up when EQ is on.",
            "A steadier badge! It only changes once the new verdict has held for two seconds.",
            "Pause, fixed! Pausing a file no longer shows Resampled.",
            "Passthrough warning! Every badge panel that mentions volume passthrough carries a red warning. Passthrough is full volume."},
        {"1.0.5", "2026-11-17",
            "Tap the badge! See what it means on your player right now, with a live checklist when you're not bit-perfect.",
            "SACD area, fixed! It showed Stereo when the player was set to Multichannel."},
        {"1.0.4", "2026-11-16",
            "Wider screens! On the DMP-T10, EverSignal uses the full width. Thanks to Steve C.-H.",
            "Device panel, fixed! It now fits models with more inputs (A6 Master Gen 2). Thanks to René G. C.",
            "Mouse wheel! It scrolls the Detail pages; a sideways scroll changes page."},
        {"1.0.3", "2026-11-16",
            "Feedback page! Scan the QR code with your phone to send a bug, an idea, or \"it works on my model\".",
            "Screen size! The Device page shows it."},
        {"1.0.2", "2026-11-16",
            "Bigger everything! Text and controls you can read standing at the rack. Detail pages scroll."},
    };

    /**
     * RN1 (Michael 12/15: "on the site readme, or read via phone we can be a bit more verbose!"): the release page's
     * fuller bullets, {version, bullet...}, one per short bullet in NOTES and with the same headline (tested). A
     * version without an entry here uses its NOTES text on the release page too.
     */
    static final String[][] LONG = {
        {"1.0.25",
            "Happy New Year! Thank you all for your support and your feedback. What would you love EverSignal to do in 2027? Send me your suggestions, wishes or dreams: it's a short form, no account needed, and I read and reply to every one. In the app, it's the QR code under Settings › Help & feedback.",
            "See loud tracks move! On very loud masters the L/R peaks hardly change, so the bars just sit there. Tap AVG at the top of the Level page: one colored bar now follows an estimated average level, which does move with the music, and thin white lines mark the L and R peaks. The average includes the left channel only: Eversolo's API doesn't share the right one. In PEAK, stretch the scale and the average shows as a white line. Display only, the audio never changes. Not on the DMP-A8 and A10 yet. Great idea, Volodymyr!",
            "Meter trim, truer than before! On the Level page, drag the L/R bars to the left and the scale stretches with your finger, from -1 up to +6 dB. The numbers and the colors now move with the bars, so every level still sits at its own dB. Tap RESET or the bars to go back. Audio, PEAK and HOT never change. Thanks to Volodymyr!",
            "Converting to DSD? Know what changes! On a DMP-A6's own outputs, PCM converted to DSD plays about 1.7 dB quieter than with the setting off (measured on a Gen 1, RCA). Tap the \"Converted to DSD\" badge to see it, so you can match the volume before you compare.",
            "ReplayGain in your language! If your Eversolo writes decimals with a comma (\"-7,36 dB\"), EverSignal now reads the ReplayGain value right. Thanks to Luigi L.!",
            "The holiday theme is packed away! The snow, the lights and the switch in Settings are gone."},
        {"1.0.23",
            "How was this CD ripped? Now EverSignal tells you! If EAC or the Eversolo's own CD Ripper left its log in the album folder, Detail › Track & file shows a new Rip section: whether the track matches other rips in AccurateRip or the CUETools database, whether EAC's two reads matched, EAC's own track quality, and any read trouble. EverSignal only reads the log, and only shows it when every track it lists is in the folder. Works with EAC logs in any language, and with whole-CD rips. Thanks to Václav H. and Pierre C. for asking.",
            "A tidier Settings! Sections run down the left, one screen each, so everything is easy to find: Display, Playback & app, Updates, Help & feedback and My free apps. Tap a QR code to enlarge it for scanning.",
            "Which version am I on? It's now at the bottom right of the Simple screen too, as on every Detail page but the first, so a photo of either screen shows what you're running.",
            "DMP-A10 level meter, read right! The A10 reports levels on its own scale, about 8 dB higher than the A6, so its meter read too loud. EverSignal now reads it the A10's way: PEAK shows the real level down to −45 dB, and \"−8 dB or above\" at the top, which is as high as the A10's meter goes. HOT is off on the A10, because its meter can't see that close to full scale. Thanks to Jos V. for the test run.",
            "Why does DSD light HOT so often? Now the Level page tells you! The player meters DSD about 6 dB hot, so a loud SACD reaches the top of the meter, while the music goes to your DAC as DSD, untouched, so nothing is clipped.",
            "New free app from me: EverEQ! Your hearing test, turned into an EQ for your player, and EverEQ puts it on the player for you. It also imports and exports EQ configs, even straight from another Eversolo on your network. Find it in Settings › My free apps.",
            "Happy Holidays to everyone! Thanks for your support and feedback."},
    };

    /** The bullets for a version's GitHub release page: LONG if it has them, else the app's own. */
    static String[] pageBullets(String version) {
        for (String[] l : LONG) if (l[0].equals(version)) return java.util.Arrays.copyOfRange(l, 1, l.length);
        for (String[] n : NOTES) if (n[0].equals(version)) return java.util.Arrays.copyOfRange(n, 2, n.length);
        return new String[0];
    }

    /** A headline (drawn bold) ends within this many characters, or the bullet has none. */
    static final int HEADLINE_MAX = 90;

    /**
     * RN1: where a bullet's bold punch line ends: through the first "!" (so "Why…? Now…!" bolds both), else through
     * the first "?", within HEADLINE_MAX characters. 0 = no headline ("Smaller fixes: …").
     */
    static int headlineEnd(String b) {
        if (b == null) return 0;
        int bang = b.indexOf('!');
        if (bang >= 0 && bang < HEADLINE_MAX) return bang + 1;
        int q = b.indexOf('?');
        if (q >= 0 && q < HEADLINE_MAX) return q + 1;
        return 0;
    }

    /** The headline plus the first sentence after it; a bullet without a headline is kept whole. */
    static String headlinePlusOne(String b) {
        int h = headlineEnd(b);
        if (h == 0) return b;
        for (int i = h + 1; i < b.length(); i++) {
            char ch = b.charAt(i);
            if ((ch == '.' || ch == '!' || ch == '?') && (i + 1 == b.length() || b.charAt(i + 1) == ' ')) return b.substring(0, i + 1);
        }
        return b;
    }

    /** Every bundled release as dialog lines, newest first. */
    public static List<String> all() {
        List<String> out = new ArrayList<>();
        for (String[] n : NOTES) {
            out.add("# " + n[0] + "  ·  " + n[1]);
            for (int i = 2; i < n.length; i++) out.add(n[i].startsWith("## ") ? n[i] : "• " + n[i]);   // 1.0.19: "## " = group title
        }
        return out;
    }

    /**
     * GitHub release text (Markdown) → dialog lines: the bullet points only, with bold, code and link markup
     * removed. Install instructions, signing hashes and "New in" headers are left out. No bullets → the first
     * paragraph. Empty or null → an empty list (the caller then skips the dialog and downloads directly).
     */
    public static List<String> fromMarkdown(String md) {
        List<String> bullets = new ArrayList<>(), para = new ArrayList<>();
        if (md == null) return bullets;
        boolean paraDone = false;
        String[] lines = md.replace("\r", "").split("\n");
        for (int k = 0; k < lines.length; k++) {
            String raw = lines[k], line = raw.trim();
            if (line.startsWith("- ") || line.startsWith("* ")) {
                String t = clean(line.substring(2));
                // 1.0.19: a top-level bullet followed by indented sub-bullets is a group title
                boolean group = raw.equals(line) && k + 1 < lines.length && !lines[k + 1].isEmpty()
                    && Character.isWhitespace(lines[k + 1].charAt(0))
                    && (lines[k + 1].trim().startsWith("- ") || lines[k + 1].trim().startsWith("* "));
                // RN1 (12/15): the offer shows the release page's (long) text on the player: headline + one sentence
                if (!t.isEmpty()) bullets.add(group ? "## " + t : "• " + headlinePlusOne(t));
            } else if (line.isEmpty()) {
                if (!para.isEmpty()) paraDone = true;
            } else if (!paraDone && !line.startsWith("#")) {
                String t = clean(line);
                if (!t.isEmpty() && !t.toLowerCase().startsWith("new in")) para.add(t);
            }
        }
        if (!bullets.isEmpty()) return bullets;
        if (para.isEmpty()) return para;
        List<String> one = new ArrayList<>();
        one.add(String.join(" ", para));
        return one;
    }

    /** Strips Markdown emphasis, inline code and links ([text](url) → text). */
    static String clean(String s) {
        s = s.replaceAll("\\[([^\\]]*)\\]\\([^)]*\\)", "$1");
        s = s.replace("**", "").replace("__", "").replace("`", "");
        return s.trim();
    }
}
