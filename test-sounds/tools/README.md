# Generators

Python 3, standard library only, no installs needed.

| Script | Makes |
|---|---|
| `meter_cal_wav.py` | [meter-calibration](../meter-calibration/) (default), and level ladders at any frequency with `--levels`, `--hz` and `--split` ([spectrum-250hz-ladder](../spectrum-250hz-ladder/)) |
| `meter_crest_wav.py` | [meter-peak-vs-average](../meter-peak-vs-average/): `python3 meter_crest_wav.py <out-folder>` |

Both write 24-bit WAV plus a `.json` timeline. `meter_cal_wav.py --dry-run` prints what it would write and stops.
