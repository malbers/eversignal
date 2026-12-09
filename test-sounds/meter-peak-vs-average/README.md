# Peak vs average

**⬇ Download: [EverSignal-test-meter-peak-vs-average.zip](https://github.com/malbers/eversignal/releases/download/test-sounds-1/EverSignal-test-meter-peak-vs-average.zip)** (0.8 MB). Unzip it onto a USB drive, the internal SSD or a network share, and play it from the Eversolo's own file browser.

Answers two questions about the Eversolo's level meter: does it read the peak or the average, and can it miss a very short peak?

**File:** `peak vs average 48k.flac` (48 kHz, 24-bit, stereo, about 30 seconds). `peak vs average timeline.json` has the start and end time of each step, with its peak and average (RMS) level.

## What's in it

Four steps, 6 seconds each, 1 second of silence before each:

| Step | Peak | Average (RMS) |
|---|---|---|
| Sine, 1 kHz | -10 dBFS | -13 dBFS |
| Square, 1 kHz | -10 dBFS | -10 dBFS |
| Bursts: 1 kHz, 20 ms on, 480 ms off | -6 dBFS | -23 dBFS |
| Pink noise | -6 dBFS | -19.5 dBFS |

## How to use it

Play it from the Eversolo's file browser and watch EverSignal's Level page, or the raw `getVuData` numbers (see [meter-calibration](../meter-calibration/)).

- **Sine vs square:** same peak, but the square is 3 dB louder on average. If the meter reads them the same, it's a peak meter.
- **Bursts:** each burst lasts 20 ms. Watch how high the reading gets, and how much it jumps around.

## What we measured (DMP-A6 Gen 1)

- **Sine and square read the same,** so the Eversolo's meter responds to the peak, not the average.
- **It rises fast and falls back slowly.** The bursts read anywhere from well below to near their real peak, depending on when the reading was taken. A steady tone at the same peak reads higher. So very short peaks are under-read by several dB, and a brief hit at the top can be missed.
- **Pink noise** mostly reads about 3 dB under its peak, flickering up to it now and then.

That's why EverSignal's HOT means "came close to full scale", not a sample-accurate clipping detector. A true clip detector would need the audio samples themselves, and only the player has those.
