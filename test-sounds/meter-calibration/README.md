# Meter calibration

**⬇ Download: [EverSignal-test-meter-calibration.zip](https://github.com/malbers/eversignal/releases/download/test-sounds-1/EverSignal-test-meter-calibration.zip)** (2.4 MB). Unzip it onto a USB drive, the internal SSD or a network share, and play it from the Eversolo's own file browser.

One file, about 4 minutes, that walks your Eversolo's level meter and spectrum through every step we needed to understand them.

**File:** `meter calibration 96k.flac` (96 kHz, 24-bit, stereo). `meter calibration 96k timeline.json` lists every step with its start and end time, if you want to line readings up exactly.

## What's in it

Every step is a steady tone, 4 seconds long, with 1 second of silence before it.

1. **Level steps,** 1 kHz, both channels: 0, -1, -3, -6, -10, -15, -20, -30, -40, -50, -60 dBFS.
2. **Channel check,** 1 kHz at -6 dBFS: left only, then right only.
3. **Frequency steps** at -12 dBFS, both channels: 20 Hz to 20 kHz in third-octave steps, then 25, 30 and 40 kHz.

> ⚠ The first step is 0 dBFS, as loud as a digital file gets. Turn the volume down first.

## How to use it

1. Play it from the Eversolo's file browser.
2. Open EverSignal's Level page.
3. For each level step, note PEAK and whether HOT lights. During the frequency steps, watch which spectrum bar lights.

A phone video of the screen for the whole run is the easiest way to capture it.

## What we measured

**DMP-A6 (Gen 1):** the level meter covers about -20 to -1 dBFS. Above -1 it reads the top, below -20 nothing. HOT lights from about -2 dB. The spectrum's 20 bars run from about 50 Hz to 20 kHz.

**DMP-A8 (Gen 2), thanks to an owner's measurements:** the level meter covers a much wider range, about -50 to 0 dBFS, in a straight line. EverSignal reads it correctly from 1.0.19-beta.1. The spectrum's 20 bars cover only about 40 Hz to 1 kHz, about four bars per octave, and nothing above about 1.2 kHz shows. We're still working out whether that's the A8's real range.

**Both:** the spectrum shows the left channel only.

## For the curious

EverSignal reads the meter from the player's own local API. You can watch the raw numbers in a browser while a step plays: `http://<your player's IP>:9529/ZidooMusicControl/v2/getVuData` (level) and `.../getSpectrumData` (spectrum).
