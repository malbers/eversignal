# Test sounds

Test files we built while developing EverSignal, for anyone who wants to check what their Eversolo is doing, or help test a beta. Every file here is generated: tones, sweeps and noise. No commercial music.

## ⬇ Download

Each set is one zip. Click a **Download** link in the table below, unzip it onto a USB drive, the internal SSD or a network share, and play it from the Eversolo's own file browser. All sets are also on the [Test sounds release page](https://github.com/malbers/eversignal/releases/tag/test-sounds-1).

Each folder has its own README: what it tests, how to use it, and what we measured on our own players.

> ⚠ **Turn the volume down before you play anything here.** Steady tones at high level are hard on speakers (and ears), and some files reach 0 dBFS. Start low and raise it slowly.

## Level meter and spectrum (Eversolo firmware 1.6.40 or newer)

| Set | What it tests | Download |
|---|---|---|
| [meter-quick-check](meter-quick-check/) | One 1 kHz tone at -10 dB. Does EverSignal's PEAK read about -10 on your model? | [Download](https://github.com/malbers/eversignal/releases/download/test-sounds-1/EverSignal-test-meter-quick-check.zip) (0.1 MB) |
| [meter-calibration](meter-calibration/) | Level steps from 0 to -60 dB, left and right channel check, and a frequency sweep from 20 Hz up. The full map of your meter. | [Download](https://github.com/malbers/eversignal/releases/download/test-sounds-1/EverSignal-test-meter-calibration.zip) (2.4 MB) |
| [meter-peak-vs-average](meter-peak-vs-average/) | Sine, square, short bursts and pink noise. Shows the meter reads peak, not average, and how much it under-reads very short peaks. | [Download](https://github.com/malbers/eversignal/releases/download/test-sounds-1/EverSignal-test-meter-peak-vs-average.zip) (0.8 MB) |
| [spectrum-250hz-ladder](spectrum-250hz-ladder/) | 250 Hz at -10 down to -60 dB, one file per level. Calibrates how tall the spectrum bars should be. | [Download](https://github.com/malbers/eversignal/releases/download/test-sounds-1/EverSignal-test-spectrum-250hz-ladder.zip) (0.1 MB) |

More sets (file formats, cover art, lyrics, multi-disc, EQ, ReplayGain, DSD, speakers and room) are on the way.

## Helping test

If you run one of these on a model we haven't measured yet (A8, A10, Play, T8), we'd love your numbers. Use gear › Send feedback in EverSignal, or open an issue here. Photos of the screen are perfect.

## Make them yourself

The generators are in [tools/](tools/). Python 3, standard library only, no installs needed.
