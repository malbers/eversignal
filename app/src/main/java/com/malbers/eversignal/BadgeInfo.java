package com.malbers.eversignal;

import java.util.ArrayList;
import java.util.List;

/**
 * The panel shown when the badge is tapped (1.0.5): what THIS badge means, and for anything that isn't
 * Bit-perfect, a live checklist of what it takes to get there. Volume comes first in the checklist because
 * a lowered digital volume is the most common reason a clean source isn't Bit-perfect.
 * Wording matches the README's "What the badge means".
 */
final class BadgeInfo {
    /** 1.0.20-beta.3-2 (B1): the reason line under the title starts with this, and the panel draws it in amber. */
    static final String WHY = "Why: ";

    static boolean isWhy(String line) { return line != null && line.startsWith(WHY); }

    private BadgeInfo() {}

    /** 1.0.11, from the Eversolo's own EQ screen. */
    static final String EQ_BYPASS = "EQ is switched on, but the Eversolo bypasses it here: it only applies to its own "
        + "player and Roon, stereo PCM below 192 kHz. DSD, multichannel, higher rates and AirPlay/casts go through untouched.";

    static List<String> lines(Track t) {
        List<String> l = new ArrayList<>();
        String note = t.badgeNote == null || t.badgeNote.isEmpty() ? null : t.badgeNote;
        switch (t.badge) {
            case BIT_PERFECT:
                l.add("Bit-perfect: the player passes the music to its output unchanged.");
                if (note != null) l.add(note);
                if (t.eqSkipped()) l.add(EQ_BYPASS);
                l.add("Shown when all of these are true:");
                l.add("•  PCM out at the source's own sample rate (no resampling)");
                l.add("•  EQ off and DSP off");
                l.add("•  Volume at 0 dB or locked (volume passthrough on)");
                // passthrough is full output level: never mention it without the warning
                warn(l);
                // 1.0.18: on an A8/A10 analog output Bit-perfect can show below 0 dB, so say why
                if (t.analogVolume && !t.volumeOk && !t.volumeLocked)
                    l.add(ANALOG_VOLUME_LINE.replace("%v", t.volume == null ? "lowered" : t.volume.replace("-", "−")));
                break;
            case RESAMPLED:
                if ("Converted to DSD".equals(t.badgeText)) {
                    l.add("Converted to DSD: the player turns your PCM music into DSD on the way out.");
                    if (note != null) l.add(note);
                    l.add("Usually the PCM Upsampling / DSD Conversion setting. Some people like the sound; it is not Bit-perfect.");
                    if (t.conversionQuieter()) l.add(Track.CONVERSION_LEVEL_LINE);   // 1.0.25 (CV1)
                } else {
                    l.add("Resampled: the player changes the sample rate on the way out.");
                    if (note != null) l.add(note);
                    l.add("Usually an upsampling setting or a fixed output rate.");
                }
                checklist(l, t);
                break;
            case EQ_ACTIVE:
                if (!t.eqApplied() && !t.style && !t.dsp && t.replayGainApplied())   // 1.0.18-beta.3 (B4)
                    l.add(t.replayGainText() + ": the player is changing this track's level from its ReplayGain tag.");
                else
                    l.add((t.eqApplied() ? "EQ active" : t.style && !t.dsp ? "Sound style on" : "DSP active") + ": a sound effect is changing the samples.");
                if (note != null) l.add(note);
                checklist(l, t);
                break;
            case VOLUME:
                l.add(t.badgeText + ": digital volume below 0 dB changes the samples.");
                l.add("Everything else is clean, so this is the only thing in the way.");
                checklist(l, t);
                break;
            case DSD_NATIVE:
            case DSD_DOP:
                l.add(t.badge == Track.Badge.DSD_DOP
                    ? "DSD via DoP: the DSD goes out untouched, packed in PCM-shaped frames (DoP). Your DAC unpacks it and plays DSD."
                    : "DSD native: the DSD file goes out as DSD, untouched.");
                if (note != null) l.add(note);
                l.add("This is DSD's version of Bit-perfect.");
                if (t.dstName() != null) l.add(t.dstName() + ": the disc stores DSD with lossless (DST) compression. The player unpacks it, nothing is lost.");
                if (t.channelsSecond != null) l.add(t.chText() + ": the disc has a stereo area and a " + Math.round(t.channelsSecond) + "-channel area. The SACD area setting picks which one plays; only HDMI carries multichannel.");
                if (t.eqSkipped()) l.add(EQ_BYPASS);
                break;
            case DSD_TO_PCM:
                l.add("DSD → PCM: the DSD file is converted to PCM on the way out.");
                // 1.0.20-beta.3 (D1, Pierre C.): why, only when the player reports it (Track.pcmWhy). beta.3-2 (B1,
                // Michael: "IT really isn't clear there"): right under the title, drawn in amber (isWhy)
                if (t.pcmWhy == Track.PcmWhy.NOT_CONNECTED)
                    l.add(WHY + "nothing is answering on HDMI right now (the device is off or in standby, or the cable is out), so the Eversolo sends PCM.");
                else if (t.pcmWhy == Track.PcmWhy.NO_DSD)
                    l.add(WHY + "the HDMI device reports it takes " + (t.pcmFormats == null ? "PCM" : t.pcmFormats) + ", no DSD, so the Eversolo sends PCM.");
                else if (t.pcmWhy == Track.PcmWhy.SETTING_PCM)
                    l.add(WHY + "this output's DSD audio setting is PCM, so the Eversolo converts DSD on purpose.");
                if (note != null) l.add(note);
                l.add("To keep it DSD:");
                if (t.pcmWhy == Track.PcmWhy.NOT_CONNECTED) l.add("•  Turn the HDMI device on before you play, if it takes DSD");
                l.add("•  Set this output's DSD mode to Native, if what it feeds takes DSD");
                volumeLine(l, t);
                break;
            case MQA:
                l.add(t.badgeText + (t.badgeText.startsWith("MQA to DAC")
                    ? ": the MQA stream goes to your DAC as is, for the DAC to unfold."
                    : ": the player unfolds MQA itself, to a higher rate."));
                if (note != null) l.add(note);
                volumeLine(l, t);
                break;
            case LOSSY:
                l.add("Lossy: the source itself is compressed with loss.");
                if (note != null) l.add(note);
                l.add("Nothing further down the chain can bring that back.");
                l.add("To get Bit-perfect:");
                l.add("•  Play a lossless version (FLAC, WAV, ALAC or a lossless stream)");
                volumeLine(l, t);
                break;
            case HIRES_STREAM:
                l.add("Hi-res stream: the service says it's hi-res, but the player");
                l.add("doesn't report what it sends out, so there's no verdict to give.");
                if (note != null) l.add(note);
                volumeLine(l, t);
                break;
            case INPUT:
                // 1.0.21-beta.3 (IN2): an input (optical, coax, USB, Bluetooth, ARC) plays through the player as a DAC
                l.add(t.inputName + ": another device is playing into the Eversolo, which works as its DAC.");
                if (note != null) l.add(note);
                l.add("The player shares only the rate it sends out, not what arrives, so there's no Bit-perfect verdict.");
                l.add("On an input it offers only the analog outputs (XLR and RCA). The level meter works, the spectrum doesn't.");
                volumeLine(l, t);
                break;
            case EXTERNAL_APP: {
                // 1.0.12.10 (Michael): action first, the "why no verdict" in one line at the end
                String app = t.playerLabel == null ? "The app" : t.playerLabel;
                l.add("Android app: " + (t.playerLabel == null ? "an app" : t.playerLabel) + " is playing on the Eversolo itself.");
                if (note != null) l.add(note);
                if (t.eosOffMaybe()) {
                    // 1.0.16-beta.8 (Q7): a true 192k track with EOS on leaves at 192 too, so no field tells them apart
                    l.add(Track.EOS_192_HINT);
                    l.add("Quick check: " + app + " shows the track's format. If it's lower than 192 kHz, turn EOS on:");
                } else if (t.eosOn()) {
                    l.add("EOS is on: the output rate isn't one Android forces, so the app's own rate is getting through.");
                } else {
                    l.add("Keep EOS on. With it off, Android picks the rate for apps (192 kHz out of USB and the analog outputs, 44.1 kHz out of optical).");
                }
                if (!t.eosOn()) l.add("•  Settings › Playback › Eversolo Original sampling-rate audio engine (applies from the next track)");
                // 1.0.16-beta.8 (Q6, measured 2026-11-29): the MQA flag comes and goes on one TIDAL-app track; the DAC's light doesn't
                l.add("For MQA, check your DAC's light. The player doesn't always report it from apps.");
                l.add("No Bit-perfect verdict for apps: the app decodes the track itself and doesn't share the file's format.");
                volumeLine(l, t);
                break;
            }
            case UNVERIFIED:
                l.add("No verdict: an .m4a can hold ALAC (lossless), AAC or Dolby (lossy),");
                l.add("and the player's own description of it isn't reliable (a Dolby Atmos file showed as 16-bit stereo).");
                if (note != null) l.add(note);
                l.add("To get a verdict:");
                l.add("•  Turn on File access (Settings), so EverSignal can read the codec from the file");
                volumeLine(l, t);
                break;
            case PAUSED:
                l.add("Paused: press play for the signal path.");
                l.add("While a file is paused, the player reports a stand-in output (PCM 192 kHz),");
                l.add("so EverSignal waits for playback instead of guessing.");
                l.add("Playing from another app (Apple Music, Amazon)? The Eversolo only reports it once its own");
                l.add("player is stopped, not just paused: play any track, stop it, then go back to the app.");
                break;
            default:
                l.add("No verdict yet: the player hasn't reported its output.");
        }
        l.add("Not checked: output bit depth (not reported), and anything after");
        l.add("the player's output (the DAC or amp it feeds).");
        // beta.3-2 (B2, Michael: two "Tap anywhere to close"): ScreenView.showInfo adds that line itself
        return l;
    }

    /** Live checklist for the PCM badges: what is already right, and what to change. Volume first. */
    private static void checklist(List<String> l, Track t) {
        l.add("To get Bit-perfect:");
        volumeLine(l, t);
        boolean same = t.rateHz != null && t.outRateHz != null && Math.abs(t.outRateHz - t.rateHz) < 1;
        l.add(same ? "•  OK: same sample rate in and out"
                   : "•  Fix: turn off upsampling or the fixed output rate, so the rate stays the same");
        boolean eq = t.eqApplied();
        l.add(!eq && !t.dsp ? (t.eqSkipped() ? "•  OK: EQ bypassed, DSP off" : "•  OK: EQ and DSP off")
            : "•  Fix: turn " + (eq && t.dsp ? "EQ and DSP" : eq ? "EQ" : "DSP") + " off");
        if (t.style) l.add("HDMI".equalsIgnoreCase(t.ifaceRaw)
            // 1.0.14 (Michael, fw 1.6.40, 2026-11-25): with HDMI as the output the EVS switch won't turn off; it does
            // after changing to another output. Reported to Eversolo (feedback list B12).
            ? "•  Fix: set the sound style (EVS) to off. On HDMI the Eversolo won't let you: switch to another output, turn EVS off, then switch back"
            : "•  Fix: set the sound style (EVS) to off");
        // 1.0.18-beta.3 (B4): ReplayGain only acts on files with a ReplayGain tag, from the next track on (measured 12/03)
        if (t.replayGainApplied()) l.add("•  Fix: turn ReplayGain off in the Eversolo's settings (it applies from the next track)");
    }

    /** Drawn in the warning colour by ScreenView.drawInfo (one sentence; the panel wraps it). */
    static final String WARN = "    WARNING: only if your amp or DAC sets the volume. Turn it down first: passthrough is full volume.";

    /** 1.0.18: the DMP-A8 / A10 XLR/RCA volume line (%v = the player's volume text). */
    static final String ANALOG_VOLUME_LINE = "•  Volume %v: on the DMP-A8 and A10 the XLR/RCA volume is analog, set after the DAC, so it "
        + "doesn't change the samples (per Eversolo).";

    /** Passthrough is full output level: every line that mentions it is followed by this warning. */
    private static void warn(List<String> l) {
        l.add(WARN);
    }

    /**
     * 1.0.21-beta.4 (VL1, Michael 12/13, from owner feedback; answers Miki222's "what does the lock mean"): the panel
     * shown when the volume or its lock is tapped. Three states, each with what and why: lock closed (passthrough on),
     * lock open at 0 dB, and volume lowered. Every mention of passthrough carries the full-volume warning.
     */
    static List<String> volumeInfo(Track t) {
        List<String> l = new ArrayList<>();
        String v = t.volume == null ? null : t.volume.replace("-", "\u2212");
        if (t.volumeLocked) {
            l.add("Lock closed: volume passthrough is on.");
            l.add(WHY + "the Eversolo sends its full level and leaves the volume to the DAC or amp after it, so the music leaves it unchanged.");
            l.add("\u2022  The volume can't stand in the way of Bit-perfect.");
            l.add("\u2022  Set the volume on the DAC or amp after the Eversolo, not on the Eversolo.");
            warn(l);
        } else if (t.volumeOk) {
            l.add("Lock open: volume passthrough is off, and the volume is at 0 dB.");
            l.add(WHY + "at 0 dB the Eversolo's digital volume leaves the samples alone, so it doesn't stand in the way of Bit-perfect.");
            l.add("\u2022  Turn it down and the Eversolo plays quieter by making every sample smaller, which changes the music.");
            l.add("\u2022  For Bit-perfect at any volume, if you have a DAC or amp after the Eversolo that sets the volume: turn on volume passthrough and use its volume.");
            l.add("\u2022  No DAC or amp after the Eversolo that sets the volume? Keep passthrough off and use the Eversolo's volume. That's fine, it just isn't Bit-perfect below 0 dB.");
            warn(l);
        } else if (t.analogVolume) {
            l.add("Volume " + (v == null ? "lowered" : v) + ": analog volume on this output.");
            l.add(WHY + "on the DMP-A8 and A10 the XLR/RCA volume is analog, set after the DAC, so it doesn't change the samples.");
            l.add("\u2022  Turning it down doesn't stand in the way of Bit-perfect here.");
        } else {
            l.add("Volume " + (v == null ? "lowered" : v) + ": the Eversolo's digital volume is turned down.");
            l.add(WHY + "digital volume plays quieter by making every sample smaller, so the music leaving the Eversolo isn't Bit-perfect.");
            l.add("\u2022  Fix, if you have a DAC or amp after the Eversolo that sets the volume: turn on volume passthrough and use its volume instead.");
            l.add("\u2022  No DAC or amp after the Eversolo that sets the volume? Keep passthrough off and use the Eversolo's volume. That's fine, it just isn't Bit-perfect below 0 dB.");
            warn(l);
        }
        return l;
    }

    private static void volumeLine(List<String> l, Track t) {
        // 1.0.18-beta.3 (B5): volumeData.isLock is the Passthrough flag (measured 12/03), so name it
        if (t.volumeLocked) {
            l.add("•  OK: Passthrough " + t.passthroughText());
            warn(l);
        } else if (t.volumeOk) {
            l.add("•  OK: volume at 0 dB (Passthrough Off)");
            warn(l);
        } else if (t.analogVolume) {
            // 1.0.18 (Rich P., Nuno B.): no passthrough advice where the volume is analog; the line says why
            l.add(ANALOG_VOLUME_LINE.replace("%v", t.volume == null ? "lowered" : t.volume.replace("-", "−")));
        } else {
            l.add("•  Fix: Passthrough " + t.passthroughText() + ": turn on volume passthrough and use your amp's volume");
            // passthrough is full output level: never suggest it without the warning
            warn(l);
        }
    }
}
