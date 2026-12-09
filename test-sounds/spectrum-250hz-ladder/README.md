# Spectrum 250 Hz ladder

**⬇ Download: [EverSignal-test-spectrum-250hz-ladder.zip](https://github.com/malbers/eversignal/releases/download/test-sounds-1/EverSignal-test-spectrum-250hz-ladder.zip)** (0.1 MB). Unzip it onto a USB drive, the internal SSD or a network share, and play it from the Eversolo's own file browser.

Six files, one tone at six levels. Used to work out how tall the spectrum bars should be for a given level, starting with the DMP-A8.

**Files:** `250Hz minus10dB.flac` down to `250Hz minus60dB.flac`, in 10 dB steps. Each is 96 kHz, 24-bit, stereo: 1 second of silence, 20 seconds of tone, 1 second of silence.

Why 250 Hz: on the A8 it sits near the middle of one spectrum bar (around the 11th or 12th), so the bar it lights is clear. That also shows whether the tone spills into its neighbours.

## How to use it

1. Turn the volume down.
2. Play each file from the Eversolo's file browser.
3. For each level, note which bars light and how tall they get (a photo of EverSignal's Level page is perfect).
4. If you can, also copy the raw spectrum numbers while it plays: `http://<your player's IP>:9529/ZidooMusicControl/v2/getSpectrumData`. Two or three readings per file are plenty.

## What we know so far

- **DMP-A8 Gen 2:** the bars run hot. A -12 dB tone fills a bar to the top anywhere from about 50 Hz to 800 Hz, so -10 and probably -20 will just read full. The quieter files are the ones that show how the height scales.
- **DMP-A6 Gen 1:** not measured with this set yet.

Your readings help set the right bar heights for your model.
