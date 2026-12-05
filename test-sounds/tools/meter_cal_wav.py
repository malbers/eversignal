"""Make one calibration WAV for the Eversolo getVuData / getSpectrumData meter (fw 1.6.40+).

Stdlib only. Stereo 24-bit. Every step is a steady sine with 1 s of silence before it,
so readings can be matched to steps by the player's playback position (ms).

Segments (in order):
  A. level steps: 1 kHz at 0, -1, -3, -6, -10, -15, -20, -30, -40, -50, -60 dBFS (both channels)
  B. channel check: 1 kHz -6 dBFS LEFT only, then RIGHT only
  C. frequency steps at -12 dBFS (both channels): 20 Hz .. 20 kHz, plus 25/30/40 kHz when rate >= 96k

Writes <out>/eversolo-meter-cal-<rate>.wav and a matching .json timeline.
Usage:
  python3 meter_cal_wav.py --out <dir> [--rate 96000] [--step 4] [--dry-run]
  python3 meter_cal_wav.py --out <dir> --levels=-10,-20,-30 --hz 250 --split --step 20
      (one file per level at 250 Hz, as in the spectrum-250hz-ladder set)
On Windows, use `py -3` instead of `python3`. Convert to FLAC with any lossless tool if you like;
the test sounds on the release are these WAVs converted with ffmpeg, bit-identical.
"""
import argparse, json, math, os, struct, sys, wave

LEVELS = [0, -1, -3, -6, -10, -15, -20, -30, -40, -50, -60]
FREQS = [20, 31.5, 50, 63, 100, 125, 160, 200, 250, 315, 400, 500, 630, 800, 1000, 1250, 1600,
         2000, 2500, 3150, 4000, 5000, 6300, 8000, 10000, 12500, 14000, 16000, 18000, 20000]
HIRES = [25000, 30000, 40000]


def plan(rate, step, levels=None, hz=1000):
    # levels given (--levels): level steps at `hz` ONLY, no channel or frequency segments
    segs = [("level", hz if levels else 1000, db, "LR") for db in (levels or LEVELS)]
    if levels:
        t, out = 0.0, []
        for kind, f, db, ch in segs:
            t += 1.0
            out.append({"kind": kind, "hz": f, "dbfs": db, "ch": ch, "start_ms": round(t * 1000), "end_ms": round((t + step) * 1000)})
            t += step
        return out, t + 1.0
    segs += [("channel", 1000, -6, "L"), ("channel", 1000, -6, "R")]
    segs += [("freq", f, -12, "LR") for f in FREQS + (HIRES if rate >= 96000 else []) if f < rate / 2]
    t, out = 0.0, []
    for kind, f, db, ch in segs:
        t += 1.0  # silence gap
        out.append({"kind": kind, "hz": f, "dbfs": db, "ch": ch, "start_ms": round(t * 1000), "end_ms": round((t + step) * 1000)})
        t += step
    return out, t + 1.0


def write(path, rate, step, timeline, total):
    full = (1 << 23) - 1
    fade = int(0.02 * rate)
    with wave.open(path, "wb") as w:
        w.setnchannels(2); w.setsampwidth(3); w.setframerate(rate)
        def silence(sec):
            w.writeframes(b"\x00" * 6 * int(sec * rate))
        for seg in timeline:
            silence(1.0)
            n = int(step * rate); amp = full * 10 ** (seg["dbfs"] / 20)
            buf = bytearray()
            for i in range(n):
                g = min(1.0, i / fade, (n - 1 - i) / fade)
                v = int(round(amp * g * math.sin(2 * math.pi * seg["hz"] * i / rate)))
                l = v if "L" in seg["ch"] else 0; r = v if "R" in seg["ch"] else 0
                buf += struct.pack("<i", l)[:3] + struct.pack("<i", r)[:3]
            w.writeframes(bytes(buf))
        silence(1.0)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--out", required=True); ap.add_argument("--rate", type=int, default=96000)
    ap.add_argument("--step", type=float, default=4.0); ap.add_argument("--dry-run", action="store_true")
    ap.add_argument("--levels", help="comma list of dBFS, e.g. 0,-0.5,-1,-1.5: level steps only")
    ap.add_argument("--hz", type=float, default=1000, help="tone frequency for --levels (default 1000)")
    ap.add_argument("--split", action="store_true", help="with --levels: one file per level, named by level")
    a = ap.parse_args()
    levels = [float(x) for x in a.levels.split(",")] if a.levels else None
    if a.split and not levels:
        sys.exit("--split needs --levels")
    tl, total = plan(a.rate, a.step, levels, a.hz)
    name = f"eversolo-meter-cal-{a.rate // 1000}k" + ("-levels" if levels else "")
    print(f"{len(tl)} steps, {total:.0f} s ({total / 60:.1f} min)" + (f", {len(tl)} files" if a.split else ""))
    if a.dry_run:
        sys.exit(2)
    os.makedirs(a.out, exist_ok=True)
    if a.split:
        hz = f"{a.hz:g}"
        for seg in tl:
            db = f"{seg['dbfs']:g}".replace("-", "minus")
            fn = f"{hz}Hz {db}dB.wav"
            one = dict(seg, start_ms=1000, end_ms=round((1 + a.step) * 1000))
            write(os.path.join(a.out, fn), a.rate, a.step, [one], a.step + 2)
            print("wrote", fn)
        return
    write(os.path.join(a.out, name + ".wav"), a.rate, a.step, tl, total)
    json.dump({"rate": a.rate, "step_s": a.step, "total_s": total, "steps": tl}, open(os.path.join(a.out, name + ".json"), "w"), indent=1)
    print("wrote", os.path.join(a.out, name + ".wav"))


if __name__ == "__main__":
    main()
