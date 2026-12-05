"""Peak-vs-average test file for the Eversolo getVuData meter. Stdlib only, 48 kHz 24-bit stereo.
Steps (6 s each, 1 s silence before): sine 1k -10 dBFS peak; square 1k -10 dBFS peak;
1k bursts 20 ms on / 480 ms off at -6 dBFS peak; pink noise scaled to -6 dBFS peak.
Writes <out>/eversolo-meter-crest.wav + .json (with measured peak and RMS dBFS per step)."""
import json, math, os, random, struct, sys, wave
R, STEP = 48000, 6.0
FULL = (1 << 23) - 1
def sine(db):  a = 10 ** (db / 20); return [a * math.sin(2 * math.pi * 1000 * i / R) for i in range(int(STEP * R))]
def square(db):a = 10 ** (db / 20); return [a if math.sin(2 * math.pi * 1000 * i / R) >= 0 else -a for i in range(int(STEP * R))]
def bursts(db):
    a = 10 ** (db / 20); on, per = int(0.02 * R), int(0.5 * R)
    return [a * math.sin(2 * math.pi * 1000 * i / R) if (i % per) < on else 0.0 for i in range(int(STEP * R))]
def pink(db):
    random.seed(1); b = [0.0] * 7; out = []
    for _ in range(int(STEP * R)):
        w = random.uniform(-1, 1)
        b[0] = 0.99886*b[0] + w*0.0555179; b[1] = 0.99332*b[1] + w*0.0750759; b[2] = 0.96900*b[2] + w*0.1538520
        b[3] = 0.86650*b[3] + w*0.3104856; b[4] = 0.55000*b[4] + w*0.5329522; b[5] = -0.7616*b[5] - w*0.0168980
        out.append(b[0]+b[1]+b[2]+b[3]+b[4]+b[5]+b[6]+w*0.5362); b[6] = w*0.115926
    m = max(abs(x) for x in out); a = 10 ** (db / 20) / m
    return [x * a for x in out]
steps = [("sine", sine(-10)), ("square", square(-10)), ("bursts", bursts(-6)), ("pink", pink(-6))]
out = sys.argv[1]; os.makedirs(out, exist_ok=True)
tl, t = [], 0.0
with wave.open(os.path.join(out, "eversolo-meter-crest.wav"), "wb") as w:
    w.setnchannels(2); w.setsampwidth(3); w.setframerate(R)
    for name, s in steps:
        w.writeframes(b"\x00" * 6 * R); t += 1.0
        pk = max(abs(x) for x in s); rms = math.sqrt(sum(x * x for x in s) / len(s))
        tl.append({"kind": name, "start_ms": round(t * 1000), "end_ms": round((t + STEP) * 1000),
                   "peak_dbfs": round(20 * math.log10(pk), 2), "rms_dbfs": round(20 * math.log10(rms), 2)})
        buf = bytearray()
        for x in s:
            v = struct.pack("<i", int(round(x * FULL)))[:3]; buf += v + v
        w.writeframes(bytes(buf)); t += STEP
    w.writeframes(b"\x00" * 6 * R)
json.dump(tl, open(os.path.join(out, "eversolo-meter-crest.json"), "w"), indent=1)
for s in tl: print(s)
