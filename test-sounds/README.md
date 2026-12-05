# Test sounds

Test files we built while developing EverSignal, for anyone who wants to check what their Eversolo is doing, or help test a beta. Every file here is generated: tones, sweeps and noise. No commercial music.

**Download:** each folder is a zip on the [Test sounds release](https://github.com/malbers/eversignal/releases/tag/test-sounds-1). Unzip it onto a USB drive, the internal SSD, or a network share, and play it from the Eversolo's own file browser.

Each folder has its own README: what it tests, how to use it, and what we measured on our own players.

> ⚠ **Turn the volume down before you play anything here.** Steady tones at high level are hard on speakers (and ears), and some files reach 0 dBFS. Start low and raise it slowly.

## Level meter and spectrum (Eversolo firmware 1.6.40 or newer)

| Folder | What it tests |
|---|---|
| [meter-quick-check](meter-quick-check/) | One 1 kHz tone at -10 dB. Does EverSignal's PEAK read about -10 on your model? |
| [meter-calibration](meter-calibration/) | Level steps from 0 to -60 dB, left and right channel check, and a frequency sweep from 20 Hz up. The full map of your meter. |
| [meter-peak-vs-average](meter-peak-vs-average/) | Sine, square, short bursts and pink noise. Shows the meter reads peak, not average, and how much it under-reads very short peaks. |
| [spectrum-250hz-ladder](spectrum-250hz-ladder/) | 250 Hz at -10 down to -60 dB, one file per level. Calibrates how tall the spectrum bars should be. |

More sets (file formats, cover art, lyrics, multi-disc, EQ, ReplayGain, DSD, speakers and room) are on the way.

## Helping test

If you run one of these on a model we haven't measured yet (A8, A10, Play, T8), we'd love your numbers. Use gear › Send feedback in EverSignal, or open an issue here. Photos of the screen are perfect.

## Make them yourself

The generators are in [tools/](tools/). Python 3, standard library only, no installs needed.
