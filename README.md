| Is it bit-perfect? | How squashed is the master? |
|---|---|
| ![EverSignal Simple screen: a 24-bit FLAC from the library, Bit-perfect to the analog outputs, Hi-res, DR9, with the level meter under the cover](docs/screenshots/1-simple-meter-v1017.jpg) | ![Dynamic range for the whole album, measured on the Eversolo: DR, peak and loudness per track](docs/screenshots/2-detail-dr-v1017.jpg) |

# EverSignal: now-playing stats for Eversolo streamers

**See every bit of your music, from the file to your DAC.** A free, read-only Android app that runs right on your Eversolo streamer: the DMP-A6, DMP-A6 Master, DMP-A8, DMP-T8, DMP-T10 and Play ([full list](#what-devices-does-it-work-on)).

**📖 [Help: how to use EverSignal, screen by screen](https://malbers.github.io/eversignal/help/)**, made to read on your phone while you look at your Eversolo.

> [!TIP]
> **Own a DMP-A8, T8, T10, A10 or Play? I'm looking for beta testers!** I test on a DMP-A6 Gen 1 and Gen 2, so every fix for the other models so far came from owners trying test builds and telling me what they saw. To join, turn on **Beta updates** in EverSignal's Settings (the gear), or install the newest one from the [beta releases](https://github.com/malbers/eversignal/releases). Then tell me how it goes with **Send feedback**, in Settings too.

Are you a streaming nerd? Do you check the sample rate before the song title? Ever wondered whether that 24-bit TIDAL track really reaches your DAC untouched, or what your Eversolo is quietly doing to it on the way? **This player is for you.**

EverSignal is a now-playing screen for Eversolo streamers that shows the whole signal path at a glance and tells you, in plain words, whether it's **bit-perfect**. Then it goes further: it measures how much your masters were compressed, and shows your album art the way the booklet meant it.

- **Bit-perfect verdict and signal path:** Source → Processing → Output → Port, with the step that changes your music shown in amber.
- **[Dynamic Range](#dynamic-range-dr):** DR, peak and loudness per track and per album, measured on the Eversolo itself, with the same numbers as foobar's DR Meter.
- **[Full-Screen Album Mode](#full-screen-album-mode):** every picture for the album, booklet scans included, plus lyrics in time with the music.
- **Apps checked too:** Apple Music and other apps on the Eversolo, including whether the EOS setting is letting their sample rate through.
- **[Level meter](#level-meter):** how hot the output runs, whether it hits the top of the scale, left/right balance and a spectrum (firmware 1.6.40 or newer, or 1.2.15 or newer on the DMP-A8 Gen 2 and T10).
- **[Five pages of stats](#detail)** for everything else the player reports, six with the Level page.

**▶ Watch it in action (1 minute):** *Magical Mystery Tour* played from the library. EverSignal checks the signal path and calls it Bit-perfect at CD quality, then a tap on the cover opens Full-Screen Album Mode with all 7 pictures for the album, disc included.

https://github.com/user-attachments/assets/c1869368-19e8-4e4a-8ed3-7eeb2c798256

Your music keeps playing exactly as before; EverSignal just shows you what's going on.

**It only reads your music. It never changes it.** No settings changed, nothing in your library edited, no file in your music folders touched. The only things it ever asks the player to do are the buttons you tap: play/pause, next, previous, and the VU screen. On firmware with the level meter (1.6.40 or newer, or 1.2.15 or newer on the DMP-A8 Gen 2 and T10), the level meter asks the player to measure levels while the meter is on screen (two read-only calls), and stops asking when it isn't.

[![Downloads to date](https://img.shields.io/github/downloads/malbers/eversignal/total?label=downloads%20to%20date&color=2ea043)](https://github.com/malbers/eversignal/releases)

> **Made by Michael Albers.** I make honest videos about budget audio equipment, including a lot of Eversolo DMP-A6 how-tos. If you like this app, come find more on my YouTube channel: **[youtube.com/@malbers](https://www.youtube.com/@malbers)**
>
> **Enjoying EverSignal?** It's free. If you'd like to support it, you can [buy me a coffee](https://paypal.me/malberseversolo) or [subscribe to my YouTube channel](https://www.youtube.com/@malbers?sub_confirmation=1). Either one keeps me going. Thank you!

**Contents**

- [Why did I build this?](#why-did-i-build-this)
- [What people are saying](#what-people-are-saying)
- [What you get/Features](#what-you-get)
  - [Simple](#simple)
  - [Detail](#detail)
  - [Level meter](#level-meter)
  - [Dynamic range (DR)](#dynamic-range-dr)
  - [Full-Screen Album Mode](#full-screen-album-mode)
  - [Lyrics](#lyrics)
  - [Settings](#settings)
- [Help page (opens on your phone)](https://malbers.github.io/eversignal/help/)
- [How to use it](#how-to-use-it)
- [What "Bit-perfect" means here](#what-bit-perfect-means-here)
- [What it never does](#what-it-never-does)
- [Download](#download)
- [How to Install](#how-to-install)
  - [Option A: from a USB thumb drive](#option-a-from-a-usb-thumb-drive)
  - [Option B: the Eversolo's upload page](#option-b-the-eversolos-upload-page)
  - [Option C: copy it over the network, then tap to install](#option-c-copy-it-over-the-network-then-tap-to-install)
- [Updating](#updating)
- [What's new](#whats-new)
- [Tested on](#tested-on)
- [More from the community](#more-from-the-community)
- [Feedback](#feedback)
- [Donate](#donate)
- [Building from source](#building-from-source)
- [Credits](#credits)
- [Licence](#licence)
- [Other Eversolo Apps I made](#also-from-me)

## Why did I build this?

I always wanted to know what my DMP-A6 actually sends to my DAC. Is that TIDAL track really bit-perfect, or is something resampling it on the way? The player knows, it just doesn't show you. I was curious how much I could pull right on the device, and it turned out to be a lot. So I built a free app for it.

| The stock player screen | The same track in EverSignal |
|---|---|
| ![Stock Eversolo player](docs/screenshots/0-stock-player-v1013.jpg) | ![EverSignal Simple](docs/screenshots/1d-simple-dr8.jpg) |

## What people are saying

### Real use: the DSD that wasn't native

Martin M. was playing a DSD file (DSF, 2.8 MHz) to his amp over HDMI and assumed it was going out as native DSD. EverSignal showed otherwise: the badge read **DSD → PCM**, so the player was converting it on the way out. After checking the A6's HDMI DSD setting and a restart, EverSignal showed **DSD64, native**, all the way to the port. In his words: "working now after I did a restart bloody great app I like it."

That's what it's for: the player knows what it's doing to your music, it just doesn't show you.

### From owners

> "Thanks to your program, I'm enjoying my music more than ever before."<br>
> **Václav H.**

> "I'm a technician. That's why I'm also interested in all the technical details of the music being played, and if I have access to them, I enjoy the music even more, because those technical details tell me something extra about it."<br>
> **Václav H.**

### From the Eversolo Facebook groups

> "You sir are always a wealth of knowledge. Thank you for clarifying, Your app showed me exactly the signal path of my music files."<br>
> **Martin M.**

> "I just installed it. Very impressive.😊 It's my new favourite toy.😁"<br>
> **Ian J.**

> "Great app! I realized that my HDMI output was no longer in Native DSD because I had left the EQ set to ON. So it was still in PCM!"<br>
> **Pierre C.**

> "Got it working on my A6. I love all the info it gives!"<br>
> **Jason M.**

> "Amazing amount of information you have managed to squeeze onto that size display. … A really lovely app, well done."<br>
> **Steven W.**

> "works perfectly on the T10. Bigger screen not fully used, but centred nicely"<br>
> **Steven C-H.**

> "A8 here, seems to work perfectly. Great work"<br>
> **Michael W. S.**

**[See more comments ↓](#more-from-the-community)**

## What you get

**Jump to:** [Simple](#simple) · [Detail](#detail) · [Level meter](#level-meter) · [Dynamic range (DR)](#dynamic-range-dr) · [Full-Screen Album Mode](#full-screen-album-mode) · [Lyrics](#lyrics) · [Settings](#settings)

### Simple

**The couch view.** Big, readable from across the room:

- **Verdict badge:** Bit-perfect, Resampled, EQ active and more, with the quality next to it (CD quality, Hi-res, DSD) and the format: rate, bit depth, channels, and the track's **DR** once you've measured it. Tap the badge to see why.
- **Signal path:** Source → Processing → Output → Port. Green while your music passes untouched; the step that changes it turns amber.
- **Stats row:** bitrate, file size and input.
- **Source:** TIDAL, Apple Music, Amazon Music, AirPlay, or Library for your own files.
- **Controls:** play/pause, next, previous, **VU** for the Eversolo's own meters, and **EQ** to open the Eversolo's EQ app (lit like the EQ active badge when EQ is on).
- **Up next and the queue** (from 1.0.21): **UP NEXT** sits above the cover. Tap it for the whole queue, with the playing track marked, and tap any track to play it, albums and SACD ISOs alike. No more going to the stock player for jumping the queue. From 1.0.24 both show the artist, and the queue the album too, so you can see who's next in a mix.
- **Level meter** (firmware 1.6.40 or newer, or 1.2.15 or newer on the DMP-A8 Gen 2 and T10): left and right levels under the cover, the peak, and **HOT** when the output hits the top of the scale. Tap the meter for the Level page; tap the HOT light to start the HOT count over.
- **made by @malbers:** opens my YouTube channel.

| MQA from the library, sent to the DAC | EQ on: no longer bit-perfect, and it says so |
|---|---|
| ![MQA to DAC](docs/screenshots/1b-simple-mqa.jpg) | ![EQ active](docs/screenshots/1c-simple-eq.jpg) |

**Tap the badge** to see what it means on your player right now and, when you're not bit-perfect, a live checklist of what to change. Here, a Dolby Atmos file:

![Tap the badge: Lossy (Dolby Atmos), why, and what it takes to get Bit-perfect](docs/screenshots/1g-badge-panel.jpg)

### Detail

**Stats for nerds.** Tap **Detail**, then swipe left or right through five pages (six when your firmware has the [level meter](#level-meter)):

| Page | What's on it |
|---|---|
| 1. Overview | Music, signal path, device, today's listening session |
| 2. Track & file | Source, credits, file details, library data |
| 3. Queue & playback | Queue, up next, playback state |
| 4. Device | Model, firmware, memory, storage, network |
| 5. Inputs, outputs & volume | Every input and output, output settings, volume |
| 6. Level | Level meter, peak, how often it hit the top (HOT count), left/right balance for this track, spectrum (left channel) |

Each page scrolls. Top and scrolled views:

| Page | Top | Scrolled |
|---|---|---|
| **1 Overview** | ![Detail page 1](docs/screenshots/2-detail-1.jpg) | ![Detail page 1, scrolled](docs/screenshots/2-detail-1b.jpg) |
| **2 Track & file** | ![Detail page 2](docs/screenshots/2-detail-2.jpg) | |
| **3 Queue & playback** | ![Detail page 3](docs/screenshots/2-detail-3.jpg) | ![Detail page 3, scrolled](docs/screenshots/2-detail-3b.jpg) |
| **4 Device** | ![Detail page 4](docs/screenshots/2-detail-4.jpg) | ![Detail page 4, scrolled](docs/screenshots/2-detail-4b.jpg) |
| **5 Inputs, outputs & volume** | ![Detail page 5](docs/screenshots/2-detail-5.jpg) | ![Detail page 5, scrolled](docs/screenshots/2-detail-5b.jpg) |

**▶ Watch it (2 minutes):** all five Detail pages while *Magical Mystery Tour* plays, including measuring the track's dynamic range (DR11, which then shows on the Simple screen too), and the Settings screen at the end. MAC addresses are blurred.

https://github.com/user-attachments/assets/fe0807f4-1d64-4df3-bfb6-6f8e861ea74f

Missing info shows as N/A, so you can see what each source reports.

### Level meter

**Is it too hot, and are both channels there?** Tap the meter under the cover on Simple, or swipe to the last Detail page.

**Needs Eversolo firmware 1.6.40 or newer, or 1.2.15 or newer on the DMP-A8 Gen 2 and T10** (both public betas as of December 2026). Eversolo runs two firmware lines, so the right number depends on your model, not on which is higher:

| Your model | Firmware with the meter | Earlier release |
|---|---|---|
| DMP-A6 (Gen 1, Gen 2, Master), original DMP-A8, DMP-A10, Play, DMP-T8 | 1.6.40 or newer | 1.6.15 |
| DMP-A8 Gen 2 (and Master Gen 2), DMP-T10 | 1.2.15 or newer | 1.1.90 |

If your player is on an older version, wait for the next regular update, or turn on beta in the Eversolo's own updates. On older firmware the player doesn't report levels, so the meter doesn't appear. Check yours in Settings › About.

New in 1.0.17. The meter under the cover shows the left and right levels as the music plays, the peak, and **HOT** when the output hits the top of the scale. Tap it, or swipe to Detail page 6, for the full Level page: the peak, how many times it hit the top, the left/right balance for this track (with a note when one side is lower), and a spectrum of the left channel.

It's a debugging meter: it shows what the player itself reports, and it only asks while it's on screen. It's calibrated with test tones: **HOT lights at about −2 dBFS** and up. The bars jump with the music and fall the way the Eversolo's own meters do, and the peak marks drift down instead of snapping.

**Tap to clear.** Tap PEAK, HOT COUNT or a HOT light to start the peak and the HOT count over without leaving the track. Works on the Level page and on Simple's HOT light. Thanks to Rich P.

**DMP-A8 Gen 2: its own scale, from 1.0.19.** The A8 Gen 2 reports levels differently from the A6: its meter covers about 50 dB in a straight line, where the A6's covers about 20, and its 20 spectrum bars run from about 40 Hz to 1 kHz instead of 50 Hz to 20 kHz. EverSignal now reads the A8 on its own scale, so a −10 dB tone reads −10, HOT lights at the same level as on the A6, and the spectrum carries the A8's own labels. The A8's spectrum data stops at about −11 dB, so there the bars never quite reach the top. Thanks to Rich P. for measuring it tone by tone. Justin P. then checked the spectrum heights on his A8 Gen 2 Master with a ladder of test tones: from −10 dB down to −60 dB, each step drops the bars by the same amount, as it should. The DMP-T10 reads on the A6's scale, checked by an owner with a test tone. The original DMP-A8 (on the 1.6.x firmware) hasn't been checked yet; if you own one, a quick test tone report through Send feedback would help.

**It reads after the EQ.** Checked with test tones on firmware 1.6.40: with the Eversolo's EQ boosting 1 kHz by 6 dB, the meter followed the EQ curve. So when an EQ boost pushes the output to the top, HOT shows it. The fix is **EQ GAIN**, just above Graphic EQ on the Eversolo's EQ page: it lowers everything before the EQ bands, and it doesn't move on its own when you boost. A brand-new EQ preset starts at EQ GAIN −5 dB, which is built-in headroom; set it to 0 and a boost can reach the top.

**Room correction counts too, and the volume doesn't.** The meter also reads after room correction (which can set left and right differently, so their HOT counts can differ). It reads **before** the volume control: at −6 dB on the Eversolo's volume, the test tones read exactly the same as at 0 dB. So turning the volume down never clears HOT. Only EQ GAIN, the EQ itself, room correction or a quieter master does.

**DMP-A10: its own scale, from 1.0.23.** The A10 meters about 8 dB higher than the A6, so EverSignal now reads it its own way. PEAK shows the real level down to −45 dB, and "−8 dB or above" at the top, which is as high as the A10's meter goes. **HOT stays off on the A10**, because its meter can't see that close to full scale. A −10 dB test tone reads about −10. That comes from one measured run, so treat the numbers as close, not exact. Thanks to Jos V. for measuring it.

**Why does DSD light HOT so often?** The player meters DSD about 6 dB hot, so a loud SACD reaches the top of the meter. From 1.0.23, when the output is DSD, the Level page adds a note saying so: the music reaches your DAC as DSD, untouched, and nothing is clipped.

**Bars stuck at the top? Stretch the scale (Meter trim, from 1.0.25).** Drag the L/R bars to the left on the Level page: the right end of the scale grows from −1 up to +6 dB, and the numbers and colors move with the bars, so every level still sits at its own dB. The room above 0 stays dark, because digital audio ends at 0. Tap **RESET** or the bars to go back. It only changes how the bars are drawn: the audio, PEAK and the HOT count stay the same.

**PEAK or AVG? (from 1.0.25)** On a very loud master the peaks hardly move, but the average does. Tap **AVG** next to LEVEL and one colored bar follows the average, with thin white lines for the L and R peaks. Tap **PEAK** to go back to the two bars; stretch the scale there and the average shows as a white line. It's an estimate (AVG est.): the player doesn't report an average, so EverSignal adds up its 20 spectrum bands. That's the left channel only, because Eversolo's API doesn't share the right one. I checked it against the real level of eight songs on my DMP-A6 Gen 1: over a whole passage it came within about 1.5 dB on all eight, and from moment to moment it's usually within 2 dB. Noise-like sounds read a few dB lower. On DSD it reads high, like the peaks do, and the page says so. It's plain RMS, so expect it about 3 dB below the **RMS** on the Dynamic range page, which follows foobar's convention. Not shown on the DMP-A8 and A10, whose spectrum works differently, and not checked yet on other models.

**▶ The meter in action (12 seconds):**

https://github.com/user-attachments/assets/f04539bb-cf4d-48de-9194-b0146bf42087

![The Level page: levels with HOT, the spectrum, peak, HOT count and balance](docs/screenshots/2-detail-6-level.jpg)

### Dynamic range (DR)

**How squashed is your master?** It needs **File access** on in [Settings](#settings), since EverSignal reads the music file itself.

**Where to find it:** tap **Detail** and swipe once: **Dynamic range** has its own page, right after Overview. Tap **Measure track** or **Measure album**. EverSignal reads your files right on the Eversolo and shows each track's **DR**, **peak** and **RMS**, plus the album's DR. Measured before? The buttons read **Re-measure track** and **Re-measure album**. New in 1.0.13. It's the same method as foobar2000's DR Meter, and on the same file it gives the same numbers.

- **DR** is how much the master was compressed: 14 and up is very dynamic, 8 to 13 healthy, 7 or below heavily compressed (the "loudness war").
- **Peak** is the loudest moment. A master that stops at exactly the same peak on every track (often -1.0 dB) has a limiter on it.
- **RMS** is the average loudness. The closer to 0, the louder and more squashed.

**Checked, track by track.** On the same file it matches foobar's DR Meter. And a download of Agnes Obel's *Aventine (Deluxe Edition)* matched the CD in the [dr.loudness-war.info](https://dr.loudness-war.info/album/view/75205) database on all 22 tracks, DR6 to DR13, measured by someone else on their own copy with a different meter. That database is also a good place to look up which edition of an album is the least squashed.

Measured once, remembered: the next time you play that album, its DR is just there, and the track's DR shows on the Simple screen too. It only reads your own files (not streams or apps), and only when you tap Measure. Thanks to Pierre C. for the idea.

**Measuring a whole album, or a DSD track, pauses the music.** It reads every file in full, so EverSignal asks first: **Pause and measure**, or **Not now**. Letting the player do one job at a time is quicker too. A single track of anything else just measures while the music plays.

**What it measures:** FLAC (MQA too), WAV, MP3, AAC, OGG and Opus, plus (from 1.0.19) **DSD** (DSF and DFF), **SACD ISO**, **Apple Lossless (ALAC)** and **AIFF**. The Eversolo can't decode DSD, ALAC or AIFF for apps, so EverSignal decodes them itself, and the results match foobar track for track. An SACD ISO is measured as its own album, from its stereo area.

**What it can't measure (yet):** DST-compressed SACD ISOs and Dolby (E-AC-3) tracks.

**Already measured in foobar?** Keep foobar's DR log (`foo_dr.txt`, or any `foo_dr…txt`) in the album folder, and EverSignal shows those results for the tracks it hasn't measured, marked **foobar log**, with a **Source** line saying where they came from. Handy for a DST-compressed SACD, which EverSignal can't read yet. Your own measurement always wins: tap **Re-measure** to measure on the player instead. From 1.0.20. Thanks to Pierre C.

| One album, from DR6 to DR13: every track stops at -1.0 dB | An SACD ISO, measured as its own album |
|---|---|
| ![Dynamic range for a whole album](docs/screenshots/2-detail-dr-v1019.jpg) | ![Dynamic range for an SACD ISO](docs/screenshots/2-detail-dr-iso-v1019.jpg) |

![DR8 on the Simple screen](docs/screenshots/1d-simple-dr8.jpg)

> "I think that this data is available only in Foobar and now (to my great joy) in EverSignal. The large audiophile community will have something to talk about again and the competition will probably be completely taken aback, because I haven't seen anything like it anywhere yet …"<br>
> **Václav H.**

### Rip logs

**How was this CD ripped?** New in 1.0.23. If EAC or the Eversolo's own CD Ripper left its log in the album folder, **Detail › Track & file** shows a Rip section for the playing track: whether it matches other rips in AccurateRip or the CUETools database, whether EAC's two reads matched, EAC's own track quality, and any read trouble.

- **EAC logs in any language**, per-track or whole-CD rips, and the Eversolo CD Ripper's report.
- EverSignal only **reads** the log, and only shows it when every track the log lists is in the folder. The log is matched to the playing file by the track names inside it.
- A log with an AccurateRip section is never marked "Not checked". When nothing matched, it says **"Not in the AccurateRip database. EAC found no read errors."** When the log has no AccurateRip check at all, it says **"Not checked against AccurateRip. EAC found no read errors."**

Thanks to Václav H. and Pierre C. for asking, and to Václav for the Czech logs that taught it to read any language.

### Full-Screen Album Mode

Tap the cover to see every picture for the album, booklet scans included, full screen. It flips through them on its own (set the speed on the Settings page), swipe to step through, tap to close. Here it is on Václav H.'s DMP-A6, with his booklet scans (thank you, Václav):

| | |
|---|---|
| ![Full-Screen Album Mode: a gatefold booklet](docs/screenshots/4-fullscreen-booklet-1.jpg) | ![Full-Screen Album Mode: a booklet spread](docs/screenshots/4-fullscreen-booklet-2.jpg) |

> "I think booklets are an essential part of the experience… Until now, this feature hadn't been available on the DMP A6. And now, thanks to you, it's available, and I'm enjoying it immensely. … So far, I'm not aware of any competitor that offers something similar."<br>
> **Václav H.**

**Pinch to zoom** (from 1.0.19). Spread two fingers on a cover or booklet page to zoom in, then drag with one finger to look around. Double-tap to zoom too. To see the whole picture again, double-tap or tap **FIT** at the top right. Zoomed pictures stay sharp, because EverSignal reads the part you're looking at from the original file. Leave it alone and the slideshow moves on as usual.

**No cover, or no booklet scans?** [AddMyCoverArt](https://github.com/malbers/addmycoverart), my other free app, fills the album folder for you: it adds a missing cover, and **Find more art** fetches the back cover, booklet pages, disc and tray from the Cover Art Archive into the album's `Scan` folder. Full-Screen Album Mode shows whatever is in that folder, so once they're there, you see them here.

### Lyrics

If a track has an `.lrc` file with the same name next to it, a **LYRICS** button appears in Full-Screen Album Mode and shows the words in time with the music, big enough to read from the couch, with the current line standing out. Long lines shrink to fit instead of losing words. Reading on a nearby screen, a PC or a phone? Switch off **Large lyrics** in [Settings](#settings) for the normal size and more lines. The LYRICS, COVER and SAVE LYRICS buttons dim when you leave them alone, but they're always there to tap. Thanks to Pierre C.

**No .lrc file? Fetch them.** Tap **LYRICS**, then **Fetch lyrics**, and EverSignal looks the song up on [LRCLIB](https://lrclib.net), a free, open lyrics library, with synced lyrics when they exist. It works for streams too. For your own files it searches by the title and artist stored in the file, so a file name like "01.Run-Around-Blues Traveler" doesn't get in the way; with no tags it leaves off the track number and uses the artist folder. Synced lyrics win over plain text. Fetched lyrics stay in EverSignal's own storage, so next time they're just there. Only your tap sends anything: the song's artist, title, album and length.

**Keep them with your music.** Tap **SAVE LYRICS** next to **COVER** and EverSignal saves the lyrics as an `.lrc` file in **Download › EverSignal › Lyrics**, named after the song. A box tells you where it went and which album folder to copy it into, so it sits next to the song for good. SACD ISOs and CUE albums get one file per song, and lyrics without timings are saved as plain text (`.txt`). EverSignal never writes into your music folders itself: copying the file over is yours to do. From 1.0.18. Thanks to Pierre C.

**Jump around.** Tap a line of synced lyrics to jump to it, or drag the lyrics to read ahead without the music moving. The bar under the lyrics lets you tap anywhere in the song. From 1.0.16.

![Lyrics in Full-Screen Album Mode](docs/screenshots/4-fullscreen-lyrics-v1019.jpg)

### Settings

**Settings & about: the gear.** Tap the **gear** at the top (next to VU) for the Settings & about page. Tap it again to go back. From 1.0.23, sections run down the left and each one is its own screen, so everything is easy to find.

![Settings & about](docs/screenshots/3-settings-v1023.jpg)

- **Display**: **Frame covers**, **Large lyrics** (on by default, for reading from the couch) and **Slideshow speed** (5 to 60 seconds) for Full-Screen Album Mode.
- **Playback & app**: **Stay in front** (see [How to use it](#how-to-use-it)); **Reopen on last screen** (from 1.0.24, off by default), which opens EverSignal on the screen you last used instead of Simple; **File access**, where off means EverSignal reads no files at all (no folder art, lyrics or DR, just the player's own cover); and **Today's listening stats**, where Reset clears the Session panel on Detail page 1 (tap Reset, then tap again to confirm; they also clear on their own at midnight).
- **Updates**: your **Version**, **Check for updates** (installs the new version right there), **Release notes** (what changed in every version, right on the player) and **Beta updates**. On, the Update pill also offers [beta builds](#beta-builds).
- **Help & feedback**: **Help** opens a QR code to the help page on your phone. **Send feedback** opens a QR code for a bug, an idea, or "it works on my model". If EverSignal ever closed by itself, the crash report is already filled in. Nothing is sent on its own. **Donate** is here too.
- **My free apps**: the other free apps from me, each with a QR code.

**Tap any QR code to enlarge it** for scanning.

## How to use it

1. **Play some music** the way you always do: TIDAL, your library, the Eversolo phone app, AirPlay, anything.
2. **Press Home** on the Eversolo.
3. **Open EverSignal** from the **Apps** tab.
4. **Watch the stats.** Play/pause, next and previous work right there, and the Eversolo's own controls keep working as normal.

**Stay in front** (the switch on the Settings & about page, behind the gear): starting a track from the Eversolo phone app or connecting AirPlay makes the Eversolo jump to its own player screen. With Stay in front on, EverSignal comes back by itself a moment later. Music you start from the player's own file browser or library doesn't trigger it, because you left EverSignal yourself to go there. The first time, Android asks you to allow **Display over other apps**; turn it on, go back, and tap Stay in front again. It stays on until you switch it off, also when you leave with Back. It never traps the screen: it only comes back after you start music from the phone app or AirPlay.

### What devices does it work on?

EverSignal runs on the Eversolo itself, not on your phone. I built and test it on my DMP-A6 (Gen 1). Owners have confirmed it working on:

- DMP-A6 (Gen 1)
- DMP-A6 Master Gen 2
- DMP-A8
- DMP-T8
- DMP-T10 (uses the full width of its long screen from 1.0.4)
- Eversolo Play

It does not run on non-Eversolo Android boxes, and there is no iPhone or Android phone version. Tried it on a model that isn't listed? [Let me know](#feedback), works or not.

### My A6 doesn't support Atmos, so why does EverSignal show it?

Because the file is Atmos, even if your player can't output it. Atmos music files use Dolby's lossy E-AC-3 format, and the player can report them as ordinary 16-bit stereo, which is why earlier versions wrongly called them Bit-perfect ALAC. Knowing a track is lossy Atmos tells you you're not hearing the lossless version, which matters if you have the same album both ways.

## What "Bit-perfect" means here

Your music file is a long list of numbers. Bit-perfect means the exact same numbers that are in the file are the ones that leave the Eversolo: nothing added, nothing changed. Why make that the goal? You hear the recording as it was mastered, and your DAC gets to do the job you bought it for. It makes sure nothing in between is quietly changing the music. On its own it won't make a track sound better, and if you like EQ or upsampling, use them. Just know they're on.

The badge says **Bit-perfect** only when all of these are true:

- PCM goes out at the source's own sample rate (no resampling)
- EQ and DSP are off
- The volume is at 0 dB or locked, because digital volume changes the samples. (That's why volume passthrough is recommended, but ONLY if your DAC, preamp or amp controls the volume after the Eversolo. Passthrough sends full volume, so turn your amp down first.) **Except on the DMP-A8 and DMP-A10's XLR/RCA outputs:** there the volume is analog, set after the DAC ([Eversolo](https://www.eversolo.com/en/products/a8gen2)), so it doesn't change the samples and EverSignal doesn't count it (from 1.0.18).

**ReplayGain changes the music too.** With ReplayGain on in the Eversolo's settings, any track with a ReplayGain tag is turned up or down by that amount, so it isn't bit-perfect while that happens. Measured on firmware 1.6.40: a file tagged −6 dB played 6 dB quieter, from the Library and from the file browser. Files without ReplayGain tags play untouched, and a change to the setting applies from the next track. EverSignal flags it from 1.0.18 ("ReplayGain −6 dB" instead of Bit-perfect).

If one of these is not true, the badge says which one (Resampled, EQ active, Volume −12 dB). What it can't check: the output bit depth (the DMP-A6 never reports it), and anything after the Eversolo's output, like the DAC or amp it feeds.

### The other badges

- **Resampled:** the rate changes on the way out (say 44.1 kHz in, 96 kHz out). Check upsampling or a fixed output rate.
- **EQ active / DSP active:** EQ or a sound effect is changing the samples.
- **Volume −12 dB:** digital volume below 0 dB changes the samples. Fix: volume passthrough (0 dB), only if your amp or DAC has its own volume. **Turn it down first: passthrough is full volume.** Not shown on the DMP-A8 or A10's XLR/RCA outputs, where the volume is analog.
- **The lock next to the volume:** yellow and closed when volume passthrough is on, grey and open when it's off. Detail spells it out ("Passthrough On (0 dB)"). From 1.0.18.
- **ReplayGain −6 dB:** ReplayGain is on and this track carries a tag, so the player turns it up or down. From 1.0.18.
- **2 ch · downmix:** a 5.1 or 7.1 file playing out XLR/RCA, optical or coax leaves as stereo. Shown in the OUTPUT box. From 1.0.18.
- **DSD native:** DSD goes out as DSD, untouched.
- **DSD → PCM:** DSD is converted to PCM. Check that output's DSD setting.
- **Converted to DSD:** PCM is converted to DSD on the way out. On a DMP-A6's own outputs that also plays about 1.7 dB quieter than with the setting off (measured on a Gen 1, RCA), so match the volume before you compare. The note is there from 1.0.25.
- **MQA to DAC:** MQA goes to your DAC, for the DAC to unfold.
- **MQA unfolded ×2 / ×4:** the player unfolds MQA itself.
- **Lossy (MP3, AAC, …):** the source itself is compressed with loss. Nothing downstream brings it back.
- **Hi-res stream:** the service says hi-res, but the player doesn't report its output, so no verdict.
- **Android app:** Apple Music, Amazon Music or another app playing on the Eversolo itself. The player doesn't report the app's own format, so there's no Bit-perfect verdict, only what goes out. Its sound goes through Android, so it needs the Eversolo's **EOS** setting on (Settings › Playback › Eversolo Original sampling-rate audio engine). With EOS off, Android resamples apps: on my A6, everything left USB at 192 kHz and optical at 44.1 kHz. EverSignal shows **EOS on** when the output rate proves it, and an amber **EOS off?** at 192 kHz over USB (unless the track really is 192 kHz). A change to EOS takes effect from the next track. The Eversolo's own player, TIDAL inside the player and TIDAL Connect don't go through Android, so EOS doesn't affect them.
- **Lossy (E-AC-3):** a Dolby (Atmos) track in an .m4a file. EverSignal reads the real format from the file itself, because the player can describe these as 16-bit stereo. The badge describes the file, not what comes out of your player: on the DMP-A6, Atmos doesn't come out as Atmos. The player decodes the file and sends it out as regular PCM.

![Apple Music playing on the Eversolo with EOS off: the Processing step reads Android, EOS off? in amber, and the output is 192 kHz](docs/screenshots/1e-simple-eos-off.jpg)

## What it never does

- **Never touches your music.** No settings changed, no library or tag edits, nothing in your music folders written, moved or deleted. The only files it writes are its own, in **Download › EverSignal**: the DR logs you save, a backup of your DR results, and the lyrics you save.
- **Reads only what the music needs (from 1.0.12):** with your OK, it reads the image files and lyrics files in the playing track's album folder (and one folder up for multi-disc sets), plus the art inside the playing file. Nothing else on your drive, and it never changes or deletes anything. Say no and EverSignal works as before.
- **Only does what you tap:** play/pause, next, previous, jumping to a spot in the song (tap the progress bar or a lyric line), VU meters, fetching lyrics, and opening the EQ app. Switching EQ on or off is yours to do, in the Eversolo's own screen. The one thing it asks without a tap is the level meter's reading, and only while the meter is on screen.
- **Measures DR only when you tap Measure:** it reads the music files in the playing album's folder, nothing else, and never changes them.
- **Stores almost nothing:** today's listening totals, your settings, the last update check, the DR results you measured, and lyrics you fetched. All in its own app storage.
- **Talks only to your Eversolo.** Three exceptions: album covers load from the streaming service; once a day it asks GitHub if there's a new version (that check sends nothing about you); and when you tap **Fetch lyrics**, it asks [LRCLIB](https://lrclib.net) for that one song, sending only its artist, title, album and length. Nothing is sent unless you tap.
- **Never installs by itself:** tap the **Update** pill (or **Check for updates** in Settings) and it downloads the new version, then Android asks you to confirm the install. Nothing updates without your tap.
- **Feedback goes through your phone:** the QR code opens the form on your phone, filled in with model, firmware, version and screen size. Never your network address, MAC or device ID.
- **No accounts, no analytics, no Google services.**
- **Blur before you share:** the **Device** page shows your network address, MACs and device ID. Streaming links never show their signed part.

## Download

[**Download the latest EverSignal**](https://github.com/malbers/eversignal/releases/latest): on the release page, click `EverSignal-<version>.apk` under **Assets**. This link always opens the newest version.

- **Release Cycle** - My goal is to release a new update about once a week, while it's new I'm doing it twice a week right now (Wednesdays/Fridays) but slowing down.
- **Beta Cycles** - Beta's might release daily if not multiple times a day as I debug issues with users (if you want to join the beta releases - you can enable this in settings). Thank you, looking for users with non-A6s to help test - I only have an A6.

Download it to your laptop or desktop, not to the Eversolo. The next section shows how to get it onto the Eversolo.

## How to Install

**What you're doing:** an `.apk` file is an Android app. The Eversolo runs Android underneath, so it can install apps that aren't in its app store, usually called "sideloading". It takes a couple of minutes and you only do it once.

**For Options B and C:** your computer and the Eversolo must be on the same home network.

### Option A: from a USB thumb drive

No network needed.

1. **Copy the APK onto a USB thumb drive** (FAT32, exFAT or NTFS, which covers almost any drive).
2. **Plug it into a USB port on the back of the Eversolo.**
3. **Open the Files app**, pick the USB drive in the list on the left, and go to the folder with the APK.
4. **Tap the `EverSignal-<version>.apk` file, then Install.** If it asks to allow installs from unknown sources, turn that on for Files.
5. **Tap Done**, then find it in the **Apps** tab.

### Option B: the Eversolo's upload page

1. **Find the Eversolo's address.** On the Eversolo, go to **Settings > Network Settings > Transfer**. Under **Method 1** it shows a web address that starts with `http://` and ends in `:9587`.

   ![Eversolo Transfer screen, Method 1](docs/install/1-transfer-screen.jpg)

2. **Open that address on your computer** in any browser, including the `:9587` at the end. The Eversolo's upload page opens. Click **Upload Apk** at the right.

   ![Eversolo web upload page with the Upload Apk button](docs/install/2-upload-page.jpg)

3. **Send the app.** Click **Select APK File** and choose the `EverSignal-<version>.apk` file from your Downloads folder. It uploads and installs by itself.

   ![Select APK File](docs/install/3-select-apk.jpg)

4. **Find it on the Eversolo** in the **Apps** tab on the home screen.

   ![EverSignal in the Eversolo Apps tab](docs/install/4-apps-tab.jpg)

### Option C: copy it over the network, then tap to install

1. On the same **Transfer** screen, **Method 2** shows a network share address for Windows (starts with `\\`) and Mac (starts with `smb://`).
2. Open it on your computer: in Windows File Explorer type the `\\` address in the address bar; on a Mac use **Go > Connect to Server** with the `smb://` address (choose **Guest** if asked).
3. Copy the APK into any folder on the Eversolo, for example `Download` on the SSD.
4. On the Eversolo, open the **Files** app, go to that folder and tap the `EverSignal-<version>.apk` file. Tap **Install**.

   **Folder looks empty?** The Eversolo's file browser has a setting, **Show only music files**. While it's on, it hides the APK (and every other file that isn't music). Turn it off in the browser's **Settings** and the file shows up.

   ![Install prompt in the Eversolo Files app](docs/install/smb-1-install.jpg)

5. **Tap Open** to start it now, or **Done** and find it later in the **Apps** tab.

   ![EverSignal installed](docs/install/smb-2-installed.jpg)

### Is this file really from me?

Every official release is signed with the same key. If you want to check a copy you got somewhere else, its SHA-256 certificate fingerprint should be:

```
351e63f51b6bed49f8e5282c2cf1427ce8bb5e7fee3558ab4899c5b6ca146ca2
```

An APK with a different signer did not come from here.

## Updating

**Three ways to get a new version:** the **Update** pill under the cover (shows up by itself when a new version is out), the **gear › Check for updates** (right now), or download the APK yourself and install it like the first time (Options A to C above). Your settings stay.

From 1.0.1 on, EverSignal checks for a new version once a day. When one is out, tap **Update** under the cover. From 1.0.14 it downloads and installs the new version itself: the first time, Android asks you to allow EverSignal to install apps, then you confirm **Update**. Your settings stay. If you're on 1.0.0, install 1.0.1 by hand once, the same way you installed 1.0.0. On 1.0.13 or earlier, the pill only saves the new version to **Download** for you to install from the **Files** app: if that folder looks empty, turn off **Show only music files** (see Option C, step 4).

From 1.0.10, tapping the Update pill shows what's new in that version first, then **Download**. After you update, EverSignal shows what's new once when you open it.

**Want the update right now?** Tap the **gear**, then **Check for updates**. From 1.0.18 it downloads and installs right there, the same way the Update pill does. (On 1.0.9 or earlier: long-press **EverSignal** in Apps, choose **Clear data**, then open the app. It checks again straight away and the **Update** pill shows up. Clearing data only resets EverSignal itself: Simple or Detail, Stay in front, and today's listening stats. Nothing on your player changes.)

### Beta builds

Want new features a few days early? Tap the **gear** and switch on **Beta updates**. From then on the Update pill also offers beta versions (named like `1.0.15-beta.1`). When the final version comes out, the pill offers it as usual. Switch it off any time: you stay on the beta you have until the next regular release.

Betas are real releases, signed with the same key, but newer and less tested. If something looks wrong, the feedback page (gear › Send feedback) is the fastest way to tell me.

### Test sounds

Want to see what your Eversolo is really doing, or help test a beta on a model I don't own? The [test sounds](test-sounds/) are the tone files I built while developing EverSignal: a quick meter check, a full meter calibration, peak vs average, and a spectrum ladder. Each set comes with a README on what it tests and what to look for. All generated tones, no commercial music.

## What's new

**1.0.25** (30 December 2026)
- **Happy New Year!** Thank you all for your support and your feedback. What would you love EverSignal to do in 2027? **[Send me your suggestions, wishes or dreams](https://docs.google.com/forms/d/e/1FAIpQLSdaQcFaXOcaRyZr520Lxir_NmPKtZG6aojfJ15XBwSbSB9ffQ/viewform)**: it's a short form, no account needed, and I read and reply to every one. In the app, it's the QR code under Settings › Help & feedback.
- **See loud tracks move!** On very loud masters the L/R peaks hardly change, so the bars just sit there. Tap AVG at the top of the Level page: one colored bar now follows an estimated average level, which does move with the music, and thin white lines mark the L and R peaks. The average includes the left channel only: Eversolo's API doesn't share the right one. In PEAK, stretch the scale and the average shows as a white line. Display only, the audio never changes. Not on the DMP-A8 and A10 yet. Great idea, Volodymyr!
- **Meter trim, truer than before!** On the Level page, drag the L/R bars to the left and the scale stretches with your finger, from -1 up to +6 dB. The numbers and the colors now move with the bars, so every level still sits at its own dB. Tap RESET or the bars to go back. Audio, PEAK and HOT never change. Thanks to Volodymyr!
- **Converting to DSD? Know what changes!** On a DMP-A6's own outputs, PCM converted to DSD plays about 1.7 dB quieter than with the setting off (measured on a Gen 1, RCA). Tap the "Converted to DSD" badge to see it, so you can match the volume before you compare.
- **ReplayGain in your language!** If your Eversolo writes decimals with a comma ("-7,36 dB"), EverSignal now reads the ReplayGain value right. Thanks to Luigi L.!
- **The holiday theme is packed away!** The snow, the lights and the switch in Settings are gone.

**1.0.24** (24 December 2026)
- **Happy Holidays!** Thank you all for your support and your feedback.
- **Streaming buffer!** On a stream, a blue-gray band on the seek bar shows how much is already loaded ahead of the playhead. It follows Eversolo's own caching for online music: turn that on and the band shows. Thanks to Dave M. for the idea!
- **Meter trim!** Level bars sitting in the red on a loud track? On the Level page, swipe right to left on the L/R bars to draw them lower, up to 12 dB. Only the bars change: the audio, PEAK, the HOT count and the numbers stay the same.
- **A prettier art page!** The cover sits on a soft, blurred glow of its own colours, and it holds still while the slideshow flips. Thanks to Pierre C. for the idea!
- **Pick up where you left off!** Turn on "Reopen on last screen" in Settings › Playback & app, and EverSignal opens on the screen you last used, Album art and Lyrics included. It's off by default. Thanks to Luigi L. for the idea!
- **EQ with Roon, read right!** With Roon Ready playing and your Eversolo's EQ on, EverSignal now says "EQ active". Thanks to Dave M.!
- **DSD over DoP, read right!** A USB DAC that takes DSD as DoP now shows "DSD via DoP", in green, instead of "DSD → PCM".
- **foobar DR logs, found far more often!** EverSignal now reads your foo_dr.txt when file names are cut short, have no track numbers, or the files have no tags.
- **Lyrics for more songs!** Files with no tags, named like "V23_14 - Artist - Title", can now find their lyrics.
- **Tidier when there are no lyrics!** A clear message and the Fetch lyrics and Auto-fetch buttons sit in the middle, well clear of the seek bar.
- **See who's next!** The queue now shows the artist and album next to every song, and UP NEXT shows the artist too, so you can follow a mix. Lines too long to fit scroll by themselves.
- **The queue button stays put!** On the last song it now says "QUEUE · Last song", so you can still open the list and jump back.
- **The album's measuring time stays!** The "took 10:13" on the Level page is kept with the album, and Save to Download writes it into the log. Thanks to Pierre C.!
- **A glow on the bar!** The Simple screen's seek bar glows softly at the playhead while a track plays.

**1.0.23** (18 December 2026)
- **How was this CD ripped? Now EverSignal tells you!** If EAC or the Eversolo's own CD Ripper left its log in the album folder, Detail › Track & file shows a new Rip section: whether the track matches other rips in AccurateRip or the CUETools database, whether EAC's two reads matched, EAC's own track quality, and any read trouble. EverSignal only reads the log, and only shows it when every track it lists is in the folder. Works with EAC logs in any language, and with whole-CD rips. Thanks to Václav H. and Pierre C. for asking.
- **A tidier Settings!** Sections run down the left, one screen each, so everything is easy to find: Display, Playback & app, Updates, Help & feedback and My free apps. Tap a QR code to enlarge it for scanning.
- **Which version am I on?** It's now at the bottom right of the Simple screen too, as on every Detail page but the first, so a photo of either screen shows what you're running.
- **DMP-A10 level meter, read right!** The A10 reports levels on its own scale, about 8 dB higher than the A6, so its meter read too loud. EverSignal now reads it the A10's way: PEAK shows the real level down to −45 dB, and "−8 dB or above" at the top, which is as high as the A10's meter goes. HOT is off on the A10, because its meter can't see that close to full scale. Thanks to Jos V. for the test run.
- **Why does DSD light HOT so often? Now the Level page tells you!** The player meters DSD about 6 dB hot, so a loud SACD reaches the top of the meter, while the music goes to your DAC as DSD, untouched, so nothing is clipped.
- **New free app from me: EverEQ!** Your hearing test, turned into an EQ for your player, and EverEQ puts it on the player for you. It also imports and exports EQ configs, even straight from another Eversolo on your network. Find it in Settings › My free apps.
- **Happy Holidays to everyone!** Thanks for your support and feedback.

**1.0.21** (14 December 2026)
- **Help on your phone!** Settings has a Help button next to Release notes: scan its QR code, or go to [malbers.github.io/eversignal/help](https://malbers.github.io/eversignal/help/), for every screen, what to tap, and answers to common questions.
- **Everything in the file!** Detail › Track & file has a new Metadata section with the file's own tags: comments first, then anything Credits can't show, custom tags included. SACD ISOs show the disc's own text: songwriter, ISRC, catalogue number, disc date. Thanks to René G. C.
- **Auto-fetch lyrics for a whole album!** On a track with no lyrics, tap "Auto-fetch this album" next to Fetch lyrics: this track and the rest of the album get their lyrics from LRCLIB by themselves while the lyrics screen is up. Your own lyrics files still come first. Thanks to Jos V.
- **Optical, coax, USB and ARC inputs, read right!** Play a CD player or TV into the Eversolo and EverSignal shows the input and the rate the player sends out ("PCM 44.1 kHz"), with the level meter. No more "Hi-res stream", no old track title, and no spectrum, time or DR where an input has none, the same as the Eversolo's own screen. Thanks to Ola L.
- **Jump to any song!** UP NEXT is now a button above the cover. Tap it for the whole queue, with the playing track marked, then tap any track to play it. Works for albums and SACD ISOs, so no more leaving EverSignal to pick a song.
- **Numbers on the Level page!** Switch the spectrum to NUMBERS for each channel's level now, max and min in dBFS, next to the file's own DR. Thanks to Rich P.
- **What does the lock mean?** Tap the volume or its lock at the top: it says whether volume passthrough is on, what the volume is doing to your music, and why. Thanks to Miki222.
- **Calmer Detail pages!** The page dots fade out after 5 seconds and come back when you touch or swipe. Thanks to Miki222.
- **No more clearing PEAK by accident!** UP NEXT moved away from the meter, and the right side has more room to breathe.
- **Cleaner lyrics screen!** The black blocks on either side of the stats strip under the lyrics are gone.
- **foobar DR logs on 2-disc albums!** When both discs sit in one folder, EverSignal now matches the log by song title, so the foobar results show. Don't forget EverSignal reads the foo_dr.txt in each directory for the DR screen!
- **How long did that take?** A finished album measurement now says how long it took. Thanks to Pierre C.
- **Want to say thanks?** Settings has a Donate button next to Send feedback, with QR codes to buy me a coffee or subscribe to my YouTube channel ([https://www.youtube.com/@malbers](https://www.youtube.com/@malbers)). Thank you!
- **Which version am I on?** It's now at the bottom right of every Detail page but the first.

**1.0.20** (12 December 2026)
- **Big release!** Thank you to Pierre C., Jos V., Rich P. and Václav H. Most of what's below came from your feedback, so keep it coming!
- **Signal path**
  - **DSD sent as PCM over HDMI? Now you see why!** When your HDMI amp or TV is off, in standby, or can't take DSD, the Eversolo sends PCM, and the OUTPUT box now says "HDMI: no DSD". Tap the badge for the full story. Thanks to Pierre C.
- **Lyrics**
  - **Lyrics with the album!** The lyrics view now shows the cover, title, artist and time at the top right, with the cover softly blurred behind the words. Thanks to Pierre C. for the design.
  - **Your own lyrics files!** A .txt with the same name as the song, next to it, now shows as lyrics. It isn't timed, so tap Look for timed lyrics to get a timed version from LRCLIB when there is one. Thanks to Pierre C.
  - **A seek bar you can read!** Ticks mark every minute, and the times sit at both ends. Ticks the song has passed turn dark, so they never disappear. Thanks to Pierre C.
  - **A seek bar even without lyrics!** A song with no lyrics now has the same seek bar as one with lyrics. Thanks to Pierre C.
  - **Clearer lyrics lookups!** When LRCLIB has nothing, the line under the cover says so for a few seconds, then just "No lyrics". Only real buttons have a box now. Thanks to Pierre C.
  - **SAVE LYRICS remembers!** Once a song's lyrics are saved, the button says LYRICS SAVED, and a tap just reminds you where the file is. Thanks to Pierre C.
- **Full-screen mode**
  - **Zoom in further on wide booklet pages!** A long fold-out page now pinches in as far as a cover does, so the small print gets big enough to read.
  - **Huge pictures no longer close EverSignal!** A very large cover or booklet scan now opens like any other.
  - **A tap no longer closes full screen!** Tap the picture to bring the controls back. To leave, tap ✕ at the top left, or Back on the Eversolo. Thanks to Pierre C.
  - **Nothing in the way of your art!** Left alone, the buttons now disappear completely. One tap brings them back.
  - **One ZOOM button!** FIT is gone. The button at the top right zooms in 2x on the centre, and tapped again shows the whole picture. Pinch and double-tap still work. While you're zoomed in, the slideshow waits, and Back takes you out of the zoom before it leaves full screen. This one's for you, Václav H. No more squinting at the liner notes.
  - **Easier to tap from a phone!** The ✕ and ZOOM buttons are a bit bigger, and can be tapped well around them. ZOOM also moved away from the Eversolo's spinning disc. Handy when you control the Eversolo from its app's Screen page. Thanks to Pierre C.
  - **COVER is now ART.** With lyrics up, the button that takes you back to the pictures says ART, since it shows booklet pages too.
  - **Skip through a track in cover view!** A thick seek bar, with a tick every minute, sits above the stats line. Tap where you want to go.
  - **Only a cover? Swipe for more!** On an album with just its cover, or no art at all, EverSignal points you to AddMyCoverArt, my free app that finds the back cover, booklet and disc. Already have it? One tap opens it.
  - **No lyrics? You get the cover.** A track without lyrics now shows its cover, big, with a small note instead of an empty screen.
  - Looking for more art? If you have AddMyCoverArt, swipe past an album's last picture for a quick way to open it. The slideshow never stops there.
- **Player buttons**
  - **DSP on the A8 and A10!** On their XLR/RCA outputs, the EQ button now says DSP and opens the player's DSP page, where the processing for those outputs lives. Thanks to Rich P.
  - **The VU button now names your own player, instead of always saying DMP-A6.** Thanks to Jos V.
  - **A rare crash when touching the screen with more than one finger is caught.** Thanks to Jos V.
- **Dynamic range**
  - **Already measured in foobar? EverSignal reads it!** Keep foobar's DR log (foo_dr*.txt) in the album folder, and EverSignal shows those numbers for the tracks it hasn't measured, marked "foobar log". Thanks to Pierre C.
  - **Dynamic range has its own page!** Tap Detail and swipe once: it now sits right after Overview, and Overview tells you it's there. Everything else moves along one page.
  - **See the format next to the DR!** FLAC, WAV, ALAC, DSF and more, for the track and the album. While it measures, you see what it's reading and for how long.
  - **SACD ISO track names from the disc itself!** The dynamic range list now names every track of an ISO, not only the one that's playing.
  - DST-compressed SACD tracks now say "DST not supported" instead of "can't read".
  - Saved files all go to one place: Download/EverSignal.
  - No file access? The dynamic range page now has an Open Settings button to allow it.
- **Level meter**
  - **A steadier meter!** When one reading from the player arrives late or empty, the bars now hold instead of dipping for a moment. Thanks to Rich P.
- **Reliability**
  - **New pictures show up right away!** Pictures you add with AddMyCoverArt now count on Simple as soon as you come back. Thanks to Pierre C.
  - If EverSignal ever gets stuck, it now notes where, and offers that through Feedback next time, just like a crash report. Thanks to Jos V.
  - When Android closes EverSignal for not responding, the report now says why, and what the screen was busy drawing. Thanks to Jos V.
- **Housekeeping**
  - **Read the notes on your phone!** What's New has a Read on phone button that shows a QR code to the full release notes, handy for reading or translating them. Thanks to Pierre C.
  - **Old installers tidied up!** After an update, EverSignal offers to remove the old installers its own Download button saved. It lists every file first, and nothing goes without your tap. Installers you copied in yourself are only pointed out, in Files › Download. Thanks to Pierre C.

**1.0.19** (9 December 2026)
- **Big release!** Thank you to Pierre C., Václav H., Rich P., Justin P. and Ola L. Most of what's below came from your feedback, so keep it coming!
- **Dynamic range**
  - **Dynamic range for DSD!** DSF, DFF and SACD ISO files can now be measured. Android can't decode DSD, so EverSignal converts it itself, and the results match foobar track for track (checked on a real SACD). An SACD ISO is measured as its own album, from its stereo area. DST-compressed SACDs can't be measured yet. Thanks to Pierre C. for asking.
  - **ALAC and AIFF too!** Apple Lossless (.m4a) and AIFF files, which the player can't decode for apps, now measure as well, sample for sample the same as on a computer.
  - **Measuring pauses the music.** A whole album, or a DSD track, reads every file in full, so EverSignal pauses playback first and lets the player do one job at a time. It's quicker that way too. You choose: Pause and measure, or Not now. A single track of anything else just measures.
  - **Re-measure track!** A track you already measured gets a Re-measure track button, handy when a folder holds just one FLAC or MP3. The album button reads Re-measure album, and a one-track album now says "1 track". Thanks to Václav H. for spotting that one.
- **Lyrics**
  - **Lyrics you can read from the couch!** Full-screen lyrics are twice as big, the current line stands out, and long lines shrink to fit instead of losing words. Reading on a nearby screen or a PC? Switch off Large lyrics in Settings for the normal size. The LYRICS, COVER and SAVE LYRICS buttons now dim instead of disappearing, so they're always there to tap, and the bar under the lyrics is thicker and dims instead of vanishing, so a tap on it always jumps. Tap any lyric line to jump there too. Thanks to Pierre C.
- **Full-screen mode**
  - **Pinch to zoom!** In full screen, spread two fingers on a cover or booklet page to zoom in, then drag with one finger to look around. To see the whole picture again, double-tap, or tap FIT at the top right. Zoomed pictures stay sharp: EverSignal reads the part you're looking at from the original file. Leave it alone and the slideshow moves on as usual. Václav, this one is for you.
- **Performance**
  - **Smoother and cooler!** EverSignal now draws on the Eversolo's GPU instead of its CPU. Scrolling titles, zoom, lyrics and the meters all move more smoothly, and EverSignal uses a fraction of the CPU it did, so the player runs cooler. With nothing playing, the level meter now checks the player once a second instead of about 25 times, and jumps back to full speed the moment you press play. We found all this while measuring the A6's temperatures. Thanks to Pierre C. for pushing on it.
- **Level meter**
  - **Meters that move like the Eversolo's own!** The spectrum and level bars jump with the music and fall the way the player's own screen does, and the peak marks drift down instead of snapping. Pause, and the bars drop cleanly to zero.
  - **Tap to clear!** Tap PEAK, HOT COUNT or a HOT light to start PEAK and the HOT count over, without leaving the track. Works on the Level page and on Simple's HOT light. Thanks to Rich P. for the idea.
  - **DMP-A8 owners: the level meter reads right!** The A8's meter covers 50 dB in a straight line, where the A6's covers about 20, so EverSignal showed levels too high: a −10 dB tone read −3.3. Now −10 reads −10, HOT lights at the same level as on the A6 (about −2 dB), and PEAK shows the real number, from −45 to 0 dB. Thanks to Rich P. for measuring it, tone by tone.
  - **DMP-A8 owners: the spectrum is labelled right!** Rich P. filmed a full test sweep on his A8 Gen 2, and it showed the A8's 20 bars cover about 40 Hz to 1 kHz, where the A6's run from 50 Hz to 20 kHz. The bars now carry the A8's own labels. And thanks to Rich's test-tone ladder, their height now means the same level as on the A6. The A8's spectrum data stops at about −11 dB, so on an A8 the bars never quite reach the top.
- **Reliability**
  - **Fixed a crash on lossless streams!** Swiping to the Track & file page while Qobuz or Spotify Lossless played could close EverSignal, seen on a DMP-A8. Found the same evening thanks to Justin P., who sent the first crash report through the new Feedback code.
  - **Fixed a crash while measuring an album!** If a track finished measuring at the exact moment the screen redrew, EverSignal could close. Rare, but it's been there since dynamic range arrived, and the new crash report caught it right away.
  - **Crash reports!** If EverSignal ever closes by itself, it tells you the next time you open it. Scan the Feedback code (gear › Send feedback) with your phone: the crash report is already filled in, so just add what you were doing and press Submit. A copy is also saved in Download › EverSignal. Nothing is sent on its own.
- **Small fixes**
  - Pop-up messages now stay on screen for at least 5 seconds.
  - Settings now says File access is what DR needs. Thanks to Ola L.
  - The last lyric line no longer sits under the bar at the bottom. Thanks to Pierre C.
  - The badge no longer gets stuck on "Checking…" on some files.

**1.0.18** (4 December 2026)
- **HOT now tells you why!** We measured it: the level meter reads after the Eversolo's EQ. So when a track hits the top while EQ is on, the Level page says so and points you at EQ GAIN, the setting that gives you headroom. Thanks to Rich P. for asking where the meter reads.
- **DMP-A8 and A10 owners: the volume verdict is right now!** On the A8 and A10 the XLR/RCA volume is analog, set after the DAC, so turning it down doesn't change the samples. EverSignal no longer says "Volume −20 dB" or tells you to use passthrough there: it shows the real verdict, with "analog volume" under it. USB, optical, coax and HDMI are unchanged. Thanks to Rich P. and Nuno B.
- **Install from Settings!** Check for updates now installs the new version right there, the same way the update pill does. No more hunting for the file in Download.
- **5.1 on a stereo output, spelled out!** When a 5.1 or 7.1 file plays out XLR/RCA, optical or coax, the OUTPUT box now says "2 ch · downmix", so you can see at a glance it leaves as stereo. Thanks to Pierre C.
- **Save lyrics!** Lyrics you fetched can now be saved as an .lrc file: tap SAVE LYRICS next to COVER. It goes to Download › EverSignal › Lyrics, named after the song, so you can copy it next to the song and keep it with your music. A box tells you where it went and which album folder to copy it into. SACD ISOs and CUE albums get one file per song, and lyrics without timings are saved as plain text (.txt). If a song only has untimed lyrics, full screen now says so. EverSignal still never writes into your music folders itself. Thanks to Pierre C.
- **ReplayGain, caught!** With ReplayGain on, the Eversolo turns tagged tracks up or down, so they aren't bit-perfect. EverSignal now says so ("ReplayGain −6 dB") instead of Bit-perfect. Files without ReplayGain tags are untouched. Thanks to a viewer for asking.
- **Passthrough at a glance!** The lock next to the volume is now always there: yellow and closed when Passthrough is on, grey and open when it's off. Detail spells it out ("Passthrough On (0 dB)").
- **Fetch lyrics finds more!** If nothing turns up, EverSignal tries the song title on its own as a last step, keeping only a match by the same artist. Thanks to Pierre C. for the tip.
- **Don't see the level meter?** It needs Eversolo firmware 1.6.40 or newer, a public beta right now. On older firmware the player doesn't report levels, so the meter stays hidden. Check your firmware in Settings › About. Thanks to an owner for asking.
- **Smaller fixes:** Apple Lossless (ALAC) files now say plainly that this player can't decode them for dynamic range. The HOT note now points to EQ GAIN inside your EQ preset. The HOT count no longer runs away on a loud passage that sits right at the top: a new HOT counts only after the level drops back a step. The meter is calibrated on the DMP-A6; readings on the DMP-A8 Gen 2 are under investigation.

**1.0.17** (2 December 2026)
- **Level meter!** A debugging meter under the cover: see how hot the output is, whether it hit the top of the scale (HOT), and whether both channels are alive. Tap it for the Level page: peak, how often it hit the top, left/right balance with a plain-words note when one side is lower, and the spectrum (left channel). Needs Eversolo firmware 1.6.40 or newer; on older firmware nothing changes.
- **Fetch lyrics finds more!** For your own files, EverSignal now looks a song up by the title and artist stored in the file, not just the file name, so a rip like "01.Run-Around-Blues Traveler" is found. No tags? It leaves off the track number and the artist. No artist? It uses the artist folder. And if a song has timed lyrics, you now get those, even when the closest match only has plain text. Songs you fetched without timing can be fetched again. Thanks to Pierre C.
- **Smaller fix:** if the daily update check can't reach GitHub, EverSignal tries again the next time it starts instead of waiting a day.

**1.0.16** (27 November 2026)
- **Fetch lyrics!** No .lrc file for a song? Tap LYRICS, then Fetch lyrics, and EverSignal looks it up on LRCLIB (lrclib.net), a free lyrics library, with synced lyrics when they exist. Works for streams too. They're kept in EverSignal's own storage, so next time they're just there. Only your tap sends anything: the song's artist, title, album and length.
- **Your DR results come back from your saved logs!** EverSignal takes results back from the DR logs you saved to Download › EverSignal, even logs saved on another Eversolo with the same music. And results measured before 1.0.15 now get their backup the first time you open the app.
- **Dynamic range follows along!** While an album is measuring, the screen scrolls with the results so the newest track is always in view. Scroll up to read earlier tracks and it waits; scroll back down and it follows again.
- **Lyrics you can jump around in!** Drag the lyrics (or use the mouse wheel or the Up and Down arrows) to read ahead or back without the music moving; after a few seconds they glide back to where you are. Tap any line of synced lyrics to jump straight to it, and a thin progress bar under the lyrics lets you tap anywhere in the song. It fades away after a few seconds so full screen stays clean; touch it to bring it back. Thanks to Pierre C.
- **Apps, read honestly!** Playing the TIDAL app, Apple Music or another app on the Eversolo? Instead of "Format not reported", EverSignal now names the app and shows what the player gets from it ("PCM 44.1 kHz"), its live output rate, and MQA whenever the player flags it. At 192 kHz it no longer guesses "EOS off?": a hi-res track leaves at 192 too, so it asks you to check EOS in Settings.
- **Tap to skip ahead!** Tap anywhere on the progress bar on the Simple screen to jump to that moment, just like the Eversolo's own player.
- **Time to read!** Info panels and the "DR log saved" message now stay on screen until you tap, so there's time to note where the file went. Thanks to Pierre C.
- **Smaller fixes:** while an album is measuring, the track playing now says it's waiting its turn instead of "not measured". An MP2 file now says DR isn't available for MP2, instead of "files on the Eversolo only".

**1.0.15** (27 November 2026)
- **SACD ISOs, each with its own art!** When several ISOs share a folder, every album now shows only its own cover (`<ISO name>.jpg`) and its own extras from `Scans/<ISO name>/`, the layout AddMyCoverArt 1.1.2 saves. An ISO alone in its folder works as before.
- **Full-Screen Album Mode, truly full screen!** Once the slideshow turns the page, the stats line fades away and the picture gets the whole screen. Swipe, or a new track, and it comes back until the next page turn. Lyrics keep it.
- **Back goes back!** Back now steps out one screen at a time: Detail to Simple, Settings to where you opened it, and only Back from Simple leaves EverSignal.
- **Dynamic range, tidier!** The Measure buttons sit right under the results, the explanation moved behind an **Info** button (with where saved logs go), a track you measured on its own shows in the album list straight away, and the "Saved" message stays up long enough to read. Thanks to Pierre C.
- **Your DR results survive a reinstall!** EverSignal keeps a copy of its measurements in Download › EverSignal and takes them back after a fresh install.
- **Smaller fixes:** DTS tracks show as Lossy, never Bit-perfect (thanks to Pierre C.); Dynamic range on an SACD ISO says it isn't available for DSD yet; the Device panel's output line now says it's the Eversolo's own description ("HDMI, per the Eversolo").

**1.0.14** (25 November 2026)
- **Sound styles, caught!** On firmware 1.6.40 and later, a sound style (EVS) changes your music, so EverSignal no longer calls it Bit-perfect: you see an amber **Sound style on**, it leads the Processing column, and an EVS on/off line sits under Sub. Older firmware is unaffected.
- **SACD ISO, done right!** ISO tracks show as DSD native, with **2&6 ch** and **DST64** just like the Eversolo's own screen, and the badge explains both. Thanks to Pierre C.
- **Apple Music, in full!** The Apple Music app's cover shows up, and its own quality, like **Hi-Res Lossless**, appears next to the badge. With EOS on you also see the track's sample rate.
- **Beta builds!** A new **Beta updates** switch in Settings lets you try new features a few days before everyone else. Betas show up in the same Update pill. It's off by default, so nothing changes unless you switch it on.
- **Install updates in one tap!** The Update pill now downloads and installs the new version itself. The first time, Android asks you to allow EverSignal to install apps.
- **Lyrics, calmer!** Lyrics stay on from track to track, say "No lyrics" when a track has none, and sit on a soft gradient in the album's own colour. The button says **COVER** while lyrics are up, so the way back is obvious. Thanks to Pierre C.
- **Dynamic Range for Library plays!** Albums played from the Library now measure too, EverSignal tells you why a file can't be measured (Dolby, DSD), and Save to Download keeps a foobar-style log. Thanks to Pierre C.
- **Full-Screen Album Mode follows the track!** In a folder that mixes albums, the picture now changes with each track, and long titles scroll gently instead of being cut off. Thanks to Václav H.
- **Smaller fixes:** ALAC 24/96 tracks the Eversolo reports as "0.001 kHz" now read right; three copies of the same song no longer get mixed up; PCM sent out as DSD says **Converted to DSD**; a 5.1 track on a stereo output says it's downmixed; a fresh open always starts on Simple.

**1.0.13** (22 November 2026)
- **Dynamic Range!** See how much a master was squashed, per track and per album: DR, peak and loudness, measured right on your Eversolo, with the same numbers as foobar's DR Meter. Detail › Track & file › **Measure track** or **Measure album**. The track's DR shows on the Simple screen too. Thanks to Pierre C.
- **Simple Redesign!** A cleaner Simple screen: a big verdict badge with the quality next to it, a signal path from Source to Port that turns amber exactly where your music gets changed, and bitrate, file size and input in one row.
- **New Settings!** Everything on one screen in two columns: a **Slideshow speed** for Full-Screen Album Mode (5 to 60 s), a **File access** switch, and Send feedback one tap away. File access switch thanks to Pierre C.
- **EOS, made visible!** Playing Apple Music or another app on the Eversolo? EverSignal shows **EOS on** when the Eversolo's original-sample-rate engine is passing the app's music through, and an amber **EOS off?** when Android looks to be resampling it to 192 kHz. Tap the badge for how to fix it.
- **Dolby Atmos files, fixed!** Atmos .m4a tracks no longer show as "Bit-perfect ALAC". EverSignal reads the real format from the file: E-AC-3, 5.1, Dolby Atmos. Thanks to Pierre C.
- **Smaller fixes:** the quality word in orange; the Eversolo's generic music-note picture counts as "no cover"; "Checking…" when you come back to EverSignal, instead of an old verdict.

**1.0.12** (20 November 2026)
- **Full-Screen Album Mode!** Tap the cover to see every picture for the album: front, back, inlay, booklet scans in a subfolder, even the art tucked inside your files. It flips through them on its own every 10 seconds, even while paused. Swipe to step through, tap to close. Dots show where you are, and a tiny **1/3** in the corner of the cover tells you there's more to see. Thanks to Václav H.
- **Lyrics!** If a track has an `.lrc` file with the same name next to it, a **LYRICS** button appears in Full-Screen Album Mode and shows the words big, in time with the music. Thanks to Pierre C.
- **Missing covers, fixed!** EverSignal now finds your covers itself, straight from the album folder: `cover.jpg`, `folder.jpg` or the art inside your files. Multi-disc sets with the cover one folder up work too. No more blank squares or generic music notes. Thanks to Václav H. and Pierre C.
- **Channels on screen!** `24-bit · 2 ch`, `1-bit · 5 ch`, right on the Simple screen and in Full-Screen Album Mode.
- **Framed covers!** A thin border in a colour picked from the art. Prefer it plain? Switch it off on Settings & about. Thanks to Václav H. for the idea.
- **VU button, fixed!** It goes to the VU meters and stays there, no more bouncing back. Thanks to Pierre C.
- **Stay in front, smoother!** Allow the permission once and it switches on by itself.
- **One new permission:** EverSignal asks to read your files, so it can show the art in your album folders and your lyrics. It asks in the What's new screen, with the reason, never out of the blue. It only reads. It never changes or deletes anything.

**1.0.11** (19 November 2026)
- **Clearer updates!** While an update downloads you see its progress, also on Settings › Check for updates. If it fails you see why (for example "not enough space"), and a download that stops moving is cancelled after a minute instead of hanging. Thanks to Coffee M.
- **EQ, the way the Eversolo really does it!** The Eversolo only applies EQ to its own player, stereo PCM up to 192 kHz. For DSD, multichannel, higher sample rates and AirPlay or casts it passes the music through untouched, so EverSignal now says **EQ skipped** there. Thanks to Pierre C.
- **AAC, matched!** It shows 16-bit, the same as the Eversolo's own screen.
- **Stay in front, sticky!** It stays on when you leave with Back. Only a tap on the switch itself turns it off.
- **Easier QR code!** Bigger blocks on the Feedback page, easier for a phone to read.
- **More patient covers!** If the player first says a track has no cover, EverSignal asks again a couple of times before giving up.

**1.0.10** (18 November 2026)
- **Settings & about page!** Tap the **gear** at the top (tap it again to go back). It has your version, **Check for updates**, **Release notes**, the **Stay in front** switch, **Reset** for today's listening stats, and the feedback QR code. The swipe pages are back to the five stats pages.
- **A real Stay in front switch!** It used to hide at the bottom of Detail page 1, and it now comes back faster after you start music from the Eversolo phone app or AirPlay.
- **What's new, built in!** After an update, EverSignal shows what's new once. Tapping the Update pill shows what's new in that version before you download.
- **Faster covers!** They load in the background and retry if the player is slow to send them.
- **A tidier header!** The Simple / Detail switch is a little narrower, so the track time always fits in the Detail header.

**1.0.9** (17 November 2026)
- **A neater Simple screen!** The play controls sit centred on the whole screen, Up next moved under the cover, and the rows have a little more space between them.

**1.0.8** (17 November 2026)
- **Apple Lossless, fixed!** ALAC .m4a files no longer show as Lossy. EverSignal now tells ALAC from AAC inside an .m4a, and shows the true rate for hi-res ALAC (the player reports a 96 kHz ALAC file as 48 kHz in one place). Thanks to Nic S. for reporting it.
- **"Checking…" badge!** While a new track settles, the badge shows a grey "Checking…" instead of a blank.
- **Centred controls!** The play controls sit centred under the progress bar. Thanks to Bruce M.
- **Readable bitrate!** The Bitrate tile reads in kbps / Mbps.

**1.0.7** (17 November 2026)
- **File browser covers, fixed!** Album covers now show for songs you start from the file browser (folders on your drive), not only from the Library. Thanks to Jaro S. and Giuseppe V. for reporting it.

**1.0.6** (16 November 2026)
- **EQ button!** It sits next to VU: one tap opens the Eversolo's EQ screen, where you switch EQ on or off. It lights up like the EQ active badge when EQ is on.
- **A steadier badge!** It only changes once the new verdict has held for two seconds, so switching EQ or starting an MQA file no longer flashes through in-between badges.
- **Pause, fixed!** Pausing a file no longer shows "Resampled". While paused, the Eversolo reports a stand-in output (PCM 192 kHz), so EverSignal keeps showing what the track played at.
- **Passthrough warning!** Every badge panel that mentions volume passthrough now carries a red WARNING. Passthrough is full volume.
- **Update hint, fixed!** It now points to Files › Storage › Download.

**1.0.5** (16 November 2026)
- **Tap the badge!** Bit-perfect, Resampled, EQ active and the rest: see what it means on your player right now. When you're not bit-perfect, it shows a live checklist of what to change, volume passthrough first, with a caution to turn your amp down before you do.
- **SACD area, fixed!** It showed Stereo when the Eversolo's Preferred SACD area was set to Multichannel. Thanks to a French DMP-A6 owner for the report through the feedback form.

**1.0.4** (16 November 2026)
- **Wider screens!** On the DMP-T10's long display, EverSignal now uses the full width instead of leaving bands at the sides. Simple stretches the signal path and tiles; Detail shows three columns. The A6 looks the same as before. Thanks to Steve C.-H. for sending his T10's screen size.
- **Device panel, fixed!** On models that list more inputs (the DMP-A6 Master Gen 2 has six), the Device panel on the first Detail page no longer runs its outputs into the "can do" line. Thanks to René G. C. for the report.
- **Mouse wheel!** Scroll the Detail pages with a mouse wheel (for example through the Eversolo's PC control in a browser); a sideways scroll changes page.

**1.0.3** (16 November 2026)
- **Feedback page!** The last Detail page: scan the QR code with your phone to send a bug, an idea, or "it works on my model". It fills in your model, firmware and EverSignal version for you.
- **Screen size!** The **Device** page now shows the screen size and the area EverSignal gets, to help lay it out on other models (the T10's bigger screen is next).

**1.0.2** (15 November 2026)
- **Bigger everything!** Text readable standing at the rack: Detail is drawn 1.8x larger in two columns, and every page scrolls (page 1 too).
- **A clearer Simple screen!** Smaller cover, larger signal path, tiles and badge line; second lines in green, labels in tan.
- **Easier controls!** Larger Simple / Detail, VU and volume controls at the top right, easier to hit.
- **Smarter Up next!** It shows the format on the same line; long values wrap under their label.

**1.0.1** (15 November 2026)
- **Update check!** Once a day it asks GitHub for the latest release, and shows an Update pill when a newer one is out. Tap it to download, no browser needed.

**1.0.0** (15 November 2026)
- **First public release!** Simple and Detail screens, the bit-perfect verdict, five stats pages, today's listening session, Stay in front.

## Tested on

Eversolo DMP-A6 (Gen 1), firmware 1.6.15 and 1.6.40, Android 11, with the library (FLAC, WAV, DSD, MQA, MP3), TIDAL, Apple Music, Amazon Music, AirPlay and TIDAL Connect, on XLR/RCA and USB DAC outputs. Owners report it working on the DMP-A6 Master Gen 2, DMP-A8, DMP-T8, DMP-T10 and the Play. It does not run on non-Eversolo Android boxes.

EverSignal is an independent app. It is not made by or affiliated with Eversolo, and it reads the player's undocumented local interface, which a firmware update could change.

## More from the community

More from the Eversolo Facebook groups:

> "I installed it on my DMP A8 and my eversolo play qorks awesome on both"<br>
> **Sylvain A.**

> "Fantastico su T8 grazie !!!"<br>
> **Giuseppe V.**

> "I've installed an apk using a USB, but not directly. So straightforward!"<br>
> **Steve G.**

> "Great job !! Thanks for that."<br>
> **Fred F.**

> "Just loaded it.....good info for sure. Thanks"<br>
> **Stuart G.**

> "Very nice ! thank you"<br>
> **René G. C.**

> "Amazing, thanks for sharing."<br>
> **Sérgio P.**

> "Thanks for making this. Works perfect."<br>
> **Henri S.**

> "You sir are a clever little cookie"<br>
> **Martin M.**

> "I'm really enjoying this. Thanks!"<br>
> **Michael K.**

> "by the way, it looks like a great product. Thank you."<br>
> **David S.**

> "Pretty awesome!"<br>
> **Weston T.**

> "Congrats and Thanks for your APP."<br>
> **Patricio M.**

> "Very cool!"<br>
> **Lou S.**

> "Nice, thanks!"<br>
> **Emilio M.**

## Tips

**Measure a whole library in foobar.** foobar's DR Meter can write one `foo_dr.txt` per album folder in a single batch run, and EverSignal picks those up. Settings and steps: [foobar batch guide](docs/foobar-dr-batch-guide.txt).

## Feedback

Found a bug, have an idea, or tried it on another Eversolo model? Easiest: tap the **gear** and scan the QR code with your phone. Or **[tell me here](https://docs.google.com/forms/d/e/1FAIpQLSdaQcFaXOcaRyZr520Lxir_NmPKtZG6aojfJ15XBwSbSB9ffQ/viewform)**. It's a short form, no account needed, and I read every one. If you're on GitHub, you can also [open an issue](https://github.com/malbers/eversignal/issues). A screenshot of the Detail pages helps a lot (blur the Device page first).

## Donate

EverSignal is free. If it has become part of how you listen and you'd like to say thanks, you can [buy me a coffee](https://paypal.me/malberseversolo). Not a PayPal person? [Subscribing to my YouTube channel](https://www.youtube.com/@malbers?sub_confirmation=1) helps too. Thank you!

## Building from source

Java, plain Android SDK, no third-party libraries. JDK 17, then:

```
gradlew assembleRelease testDebugUnitTest
```

Release builds are signed with a key kept outside the repo (`scripts/new-signing-key.ps1`); without it they fall back to the debug key.

## Credits

Fonts: [Hanken Grotesk](https://fonts.google.com/specimen/Hanken+Grotesk) and [IBM Plex Mono](https://fonts.google.com/specimen/IBM+Plex+Mono), both under the SIL Open Font License 1.1 (licence texts in `app/src/main/assets/fonts/`). See [THIRD_PARTY.md](THIRD_PARTY.md).

## Licence

Copyright 2026 Michael Albers ([@malbers](https://www.youtube.com/@malbers)). Licensed under the [Apache License 2.0](LICENSE).

You're welcome to use it, modify it, build on it and send improvements. If you redistribute it or something built from it, keep the [NOTICE](NOTICE) file with it so the credit travels along. The licence doesn't cover the name: please don't publish a modified version as "EverSignal" or as coming from me.

Contributions are welcome. Anything you submit to this repository is accepted under the same Apache 2.0 licence.

## Also from me

Three more free apps for Eversolo players:

- **[EverEQ](https://github.com/malbers/evereq)** turns your hearing test into a Parametric EQ for your Eversolo: enter your audiogram, follow along on your phone while you type it into the Eversolo's EQ screen, then let it check every band landed. EverSignal's Level page is its HOT check. New!
- **[AddMyCoverArt](https://github.com/malbers/addmycoverart)** fills in missing album art on your ripped CDs, finds booklet pages, back covers and disc art for any album, and checks your rips for missing or cut-short tracks, right on the Eversolo.
- **[FixMyRips](https://github.com/malbers/fixmyrips)** fixes the tags the Eversolo CD Ripper leaves broken, and tells you from your phone whether a CD is already ripped.

And the videos that go with all four: **[youtube.com/@malbers](https://www.youtube.com/@malbers)**

If these apps are useful to you, a [coffee](https://paypal.me/malberseversolo) or a [subscribe](https://www.youtube.com/@malbers?sub_confirmation=1) helps me keep building them. Thank you!
