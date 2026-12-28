package com.malbers.eversignal;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Everything the screen shows about the current track, read from getState.
 *
 * Rules measured on the DMP-A6 (2026-11-15):
 * - playType 5 = the A6's own player: playingMusic is live. Anything else (AirPlay, TIDAL Connect)
 *   leaves playingMusic STALE and puts the track in everSoloPlayInfo.everSoloPlayAudioInfo.
 * - Rates and bits read 0 for the first ~3 s of a stream.
 * - The output block lags a track change by 1-2 polls (the caller passes outputSettled=false then).
 * - Output bit depth is always 0 (never reported).
 */
public final class Track {

    public enum Badge { DSD_NATIVE, DSD_DOP, DSD_TO_PCM, MQA, LOSSY, BIT_PERFECT, VOLUME, HIRES_STREAM, RESAMPLED, EQ_ACTIVE, EXTERNAL_APP, INPUT, UNVERIFIED, PAUSED, CHECKING, NONE }

    /** Volume can't alter the samples: locked (fixed output), at 0 dB, or at its maximum step. */
    public boolean volumeOk = true;
    /** Bitrate as a number (bits per second), for the session's lowest/highest. */
    public Double bitrateBps;
    /** "24-bit / 48 kHz", or "DSD256 / 11.29 MHz": shown at the end of the badge sentence. */
    public String formatShort;

    // identity
    public String title, artist, album, key;
    public final List<String> tags = new ArrayList<>();
    public String trackId, albumId, fileSize, replayGain;
    public boolean favourite, lyrics;
    // playback
    public int state;          // 3 playing, 4 paused, 0 stopped
    public long positionMs, durationMs;
    /** How far the player has loaded ahead (ms) on a stream; 0 on local files, where it is never filled. 1.0.24-beta.3. */
    public long bufferMs;
    // source
    public boolean ownPlayer;
    /**
     * 1.0.12.6: playType 8 = an Android app on the Eversolo (Apple Music, Amazon Music), not the player or a cast.
     * Measured 2026-11-22 on the A6 Gen 1 + SMSL SU-9: that audio goes through Android's mixer unless EOS (Settings >
     * Playback, "Eversolo Original sampling-rate audio engine") is on. EOS off: 44.1 and 48 kHz both left USB at
     * 192 kHz and optical at 44.1 kHz (48 downsampled); EOS on: native rate. The player, in-player TIDAL and TIDAL
     * Connect were untouched either way. An app cannot read the EOS switch (zidoo_prop, system services only), and
     * the player does not report the app's source rate, so this path never gets a Bit-perfect verdict.
     */
    public boolean externalApp;
    /**
     * 1.0.21-beta.3 (IN2, measured 2026-12-13 on the A6 Gen 2): one of the player's own inputs (Optical In playType 2,
     * ARC In playType 11; any other "... In" label too: Coaxial, USB, Bluetooth). Incoming rate/bits read 0 there, the
     * live rate is the OUTPUT rate (44100 with a CD on optical, as the stock screen shows), playingMusic is stale, there
     * is no spectrum and no file. Before this, an input fell through to "Hi-res stream" (its name went in as the service).
     */
    public boolean input;
    /** "Optical In", "ARC In": the player's own name for the input. */
    public String inputName;

    /** IN2: the player's inputs, by playType or by its "... In" label (Michael 12/13: "minimally like optical show what we get"). */
    static boolean isInput(int playType, String label) {
        if (playType == 2 || playType == 11) return true;
        return label != null && label.trim().matches("(?i).*\\S\\s+In");
    }
    public String playerLabel, service, quality;
    public boolean canSeek, hasQueue;
    // signal
    public String container, codec, bitrate;
    public Double rateHz, bits, channels;
    public boolean dsd, lossy, m4a;
    /** 1.0.12.7: an .m4a whose codec hasn't been read from the file yet (see M4aCodec): no Bit-perfect until it is. */
    public boolean codecUnknown;
    /** 1.0.12.7: the .m4a holds Dolby (E-AC-3 / AC-3 / AC-4): decoded on the player, and its bits/channels are unreliable. */
    public boolean dolby;
    /** 1.0.12.8: E-AC-3 with the Atmos (JOC) flag in the file header. */
    public boolean atmos;
    public String outCodec;
    public Double outRateHz;
    public String iface, ifaceRaw;
    public boolean mqaOut, eq, dsp, sub, mute, volumeLocked, isDsdOut;
    /** 1.0.18: deviceInfo.model ("DMP-A6" on the Gen 1 ME), and whether this output's volume is analog (A8/A10 XLR/RCA). */
    public String model;
    public boolean analogVolume;
    /** 1.0.14: a sound style (Voice Style, new in firmware 1.6.40) is on. The player only applies it to PCM. */
    public boolean style;
    /** 1.0.14: the player reports sound styles at all (firmware 1.6.40 and later). Older firmware: no EVS line. */
    public boolean styleKnown;
    /** 1.0.14: an Android app's own quality claim ("Hi-Res Lossless") and its reported rate (trusted only with EOS on). */
    public String appTier;
    public Double appRateHz;
    /** 1.0.16-beta.8 (Q6): the app by name ("TIDAL app") and the codec it hands the player ("PCM": decoded by the app). */
    public String appName, appCodec;

    /** 1.0.16-beta.8 (Q7, Michael 2026-11-29): an app at 192 kHz out of USB. A true 192k track with EOS ON leaves at 192 too
     *  ("O Sole Mio", TIDAL app, Gen 1), so "EOS off?" was a false alarm there: no field separates the two. */
    static final String EOS_192_HINT = "192 kHz: a hi-res track, or EOS is off. Check EOS in Settings.";
    /** The same, for the narrow cells (PROCESSING node, Detail EOS row). */
    static final String EOS_192_SHORT = "192: check EOS";
    /** 1.0.14: an SACD ISO's second (multichannel) area, e.g. 6. The stock screen shows "2&6 ch". About the DISC, not the output. */
    public Double channelsSecond;
    public String volume, sacdArea;
    // art: a web URL, a path on the player, or a library track id
    public String artUrl, artPath, artId;
    /** 1.0.14: a cover the player cached as a local file (Apple Music app, casts): /storage/emulated/0/.zcontrol/... */
    public String artFile;

    public Badge badge = Badge.NONE;
    public String badgeText = "", badgeNote = "";

    private static final Pattern LOSSY = Pattern.compile("(?i)^(mp3|aac|m4a|ogg|opus|wma|vorbis|sbc|ldac|aptx)$");

    /** 1.0.15: a DTS core stream (lossy), from the file extension or the player's codec; never DTS-HD, DTS:X or MA. */
    static boolean isDtsCore(String container, String codec) {
        String all = ((container == null ? "" : container) + " " + (codec == null ? "" : codec)).toLowerCase(Locale.US);
        if (all.matches("(?s).*(dts[-_ ]?hd|dts:?x|\\bma\\b|master|lossless).*")) return false;
        return all.matches("(?s).*\\b(dts|dca)\\b.*");
    }

    public static Track from(Map<String, String> s, boolean outputSettled) {
        Track t = new Track();
        String pm = "playingMusic.", info = "everSoloPlayInfo.", ain = info + "everSoloPlayAudioInfo.",
            aout = info + "everSoloPlayOutputInfo.", vol = "volumeData.";

        Double pt = Flat.num(Flat.str(s, "playType"));
        t.ownPlayer = pt == null || pt.intValue() == 5;
        t.externalApp = pt != null && pt.intValue() == 8;
        Double st = Flat.num(Flat.str(s, "state"));
        t.state = st == null ? 0 : st.intValue();
        Double pos = Flat.num(Flat.str(s, "position"));
        if (pos == null) pos = Flat.num(Flat.str(s, info + "currentPosition"));
        Double dur = Flat.num(Flat.str(s, "duration"));
        if (dur == null || dur <= 0) dur = Flat.num(Flat.str(s, info + "duration"));
        t.positionMs = pos == null ? 0 : pos.longValue();
        t.durationMs = dur == null ? 0 : dur.longValue();
        Double buf = Flat.num(Flat.str(s, "bufferPosition"));
        if (buf == null) buf = Flat.num(Flat.str(s, info + "bufferPosition"));
        t.bufferMs = buf == null || buf < 0 ? 0 : buf.longValue();

        String label = Flat.str(s, info + "playTypeSubtitle");
        t.input = !t.ownPlayer && !t.externalApp && isInput(pt == null ? -1 : pt.intValue(), label);
        t.playerLabel = t.ownPlayer ? "Internal player" : pretty(label);
        if (t.externalApp) t.playerLabel = t.appName = appName(Flat.str(s, info + "playTypePackageName"), label);

        if (t.ownPlayer) {
            t.title = Flat.str(s, pm + "title");
            t.artist = Flat.str(s, pm + "artist");
            String rawAlbum = Flat.str(s, pm + "album");
            splitAlbum(t, rawAlbum);
            t.container = upper(Flat.str(s, pm + "extension"));
            t.codec = Flat.str(s, pm + "codec");
            t.rateHz = realRate(Flat.pos(s, pm + "sampleRateNumber"));
            if (t.rateHz == null) t.rateHz = realRate(parseRate(Flat.str(s, pm + "sampleRate")));
            t.bits = Flat.pos(s, pm + "bits");
            t.channels = Flat.pos(s, pm + "channels");
            // 1.0.14 (Pierre C. I1, measured on the Gen 1 2026-11-25, Genesis SACD ISO): channels 2 + channelsSecond 6
            // on every port and SACD area setting. Output channels are never reported (outPutChannels 0).
            Double c2 = Flat.pos(s, pm + "channelsSecond");
            if (c2 != null && t.channels != null && Math.round(c2) != Math.round(t.channels)) t.channelsSecond = c2;
            String br = Flat.str(s, pm + "bitrate");
            t.bitrate = Flat.pos(s, pm + "bitrate") == null ? null : br.replace(',', '.');
            t.trackId = Flat.str(s, pm + "id");
            t.albumId = Flat.str(s, pm + "albumId");
            t.fileSize = Flat.str(s, pm + "fileSize");
            t.replayGain = Flat.str(s, pm + "replayGain");
            t.favourite = Flat.yes(s, pm + "favor");
            t.lyrics = Flat.yes(s, "hasLyric");
            t.service = Flat.str(s, pm + "streamId");
            t.quality = Flat.str(s, pm + "streamQuality");
            t.artUrl = firstUrl(Flat.str(s, pm + "albumArtBig"), Flat.str(s, pm + "albumArt"));
            String type = Flat.str(s, pm + "type");
            // Own files: type 1 = played from the Library, type 2 = played from the file browser (measured
            // 2026-11-17; covers were missing for file-browser play, reported by an owner). getImage serves both.
            if (t.artUrl == null && t.trackId != null && ("1".equals(type) || "2".equals(type))) t.artId = t.trackId;
            if (t.service != null) t.playerLabel = "Internal player";
        } else {
            // playingMusic is STALE here (TIDAL app 2026-11-29: still the last local track); the live names are audioInfo's
            t.title = Flat.str(s, ain + "songName");
            if (t.title == null) t.title = Flat.str(s, ain + "title");
            t.artist = Flat.str(s, ain + "artistName");
            if (t.artist == null) t.artist = Flat.str(s, ain + "artist");
            splitAlbum(t, Flat.str(s, ain + "albumName"));
            t.container = upper(Flat.str(s, ain + "audioDecodec"));
            t.rateHz = Flat.pos(s, ain + "audioSampleRate");
            t.bits = Flat.pos(s, ain + "audioBitsPerSample");
            t.channels = Flat.pos(s, ain + "audioChannels");
            Double kbps = Flat.pos(s, ain + "audioBitrate");
            t.bitrate = kbps == null ? null : (kbps > 20000 ? fmt1(kbps / 1e6) + " Mbps" : fmt1(kbps) + " kbps");
            t.service = label;
            String art = Flat.str(s, ain + "albumUrl");
            String icon = Flat.str(s, info + "icon");
            t.artUrl = firstUrl(art, icon);
            if (t.artUrl == null) t.artPath = icon != null && icon.startsWith("/SystemSettings/") ? icon : null;
            // 1.0.14: the Apple Music app's albumUrl is a FILE the player cached on its own storage (seen 2026-11-24:
            // /storage/emulated/0/.zcontrol/cache/phonecontrol/online_app_<hash>); the stock screen shows it, we skipped it.
            if (t.artUrl == null && art != null && art.startsWith("/storage/")) t.artFile = art;
            // 1.0.12.9: for an Android app the "source" block is Android's mixer, not the file: a 44.1/48 kHz track read
            // 192 kHz "Hi-res" with EOS off (A6 Gen 1, 2026-11-22). Show no source format at all; OUTPUT carries the rate.
            // 1.0.14 (Michael 2026-11-25, Apple Music app, fw 1.6.40): the app's own tier is in qualityIcon
            // (".../applemusic_hires_lossless.png"), where the stock screen's "Hi-Res Lossless" comes from. The rate is
            // kept aside: with EOS on it is the track's (176.4 kHz read 176400, 2026-11-22), with EOS off it is
            // Android's 192 kHz, so it is only shown when EOS is on.
            t.appTier = tierFromIcon(Flat.str(s, ain + "qualityIcon"));
            t.appRateHz = t.rateHz;
            // 1.0.16-beta.8 (F1): the codec the app hands over ("PCM", decoded by the app) is shown as the app's, never as the file's
            if (t.externalApp) t.appCodec = t.container;
            if (t.externalApp) { t.container = null; t.rateHz = null; t.bits = null; t.channels = null; }
            // IN2: an input has no track, no service and no source format of its own; only the player's input icon and
            // the output block are real. The names are cleared so a stale title can never show as playing.
            if (t.input) {
                t.inputName = label == null ? "Input" : label.trim();
                t.title = null; t.artist = null; t.album = null; t.tags.clear();
                t.container = null; t.rateHz = null; t.bits = null; t.channels = null; t.bitrate = null;
                t.service = null; t.quality = null; t.appTier = null; t.appRateHz = null;
            }
        }
        t.canSeek = Flat.yes(s, info + "isCanSeek") || t.ownPlayer;
        t.hasQueue = t.ownPlayer && Flat.yes(s, "hasPlayQueue");
        t.key = (t.ownPlayer ? "own" : "ext") + "|" + Flat.str(s, pm + "id") + "|" + t.title + "|" + t.artist;

        String c = (t.container == null ? "" : t.container) + " " + (t.codec == null ? "" : t.codec);
        // 1.0.14: "sacd" added. The A6 reports a track played from an SACD ISO as "SACD" (Pierre C.'s screenshot,
        // 2026-11-24), which none of the old words matched: it showed Hi-res + Bit-perfect instead of DSD native.
        t.dsd = c.matches("(?is).*\\b(dsf|dff|dsd|iso|sacd)\\b.*") || c.toUpperCase(Locale.US).contains("DSD");
        t.lossy = t.container != null && LOSSY.matcher(t.container).matches();
        // 1.0.15 (Pierre C., Uriah Heep DVD .dts: Source DTS 48 kHz / 32-bit / 6 ch read Bit-perfect): DTS core is lossy,
        // and the A6 decodes it to PCM (Eversolo R&D 2026-11-02), so the 32 bits are the decoder's, as with Dolby.
        // DTS-HD Master Audio is lossless: left alone until one is seen.
        if (isDtsCore(t.container, t.codec)) { t.lossy = true; t.container = "DTS"; t.bits = null; }
        // 1.0.8: .m4a holds ALAC (lossless) or AAC (lossy), and the player names neither (no codec field; its
        // isLossless flag is false even for ALAC). Measured 2026-11-17 on the A6: ALAC 24/96 reports bits 24 and
        // 1.75 Mbps, AAC 256k reports bits 16 and 188 kbps. AAC tops out near 320 kbps, so 24-bit or >= 400 kbps = ALAC.
        if ("M4A".equals(t.container) || "MP4".equals(t.container)) {
            Double b = bps(t.bitrate);
            boolean alac = (t.bits != null && t.bits >= 24) || (b != null && b >= 400_000);
            t.container = alac ? "ALAC" : "AAC";
            t.lossy = !alac;
            t.m4a = true;
            t.codecUnknown = true;
        }
        if (t.dsd && t.bits == null) t.bits = 1.0;
        // 1.0.11: lossy no longer blanks the depth. MP3 reports 0, which Flat.pos already drops ("0 bit" never shows);
        // AirPlay AAC reports a real 16 (the decoder's output), the same as the Eversolo's own screen (Michael, 2026-11-19).

        // output
        if (outputSettled) {
            t.outCodec = Flat.str(s, aout + "outPutDecodec");
            t.outRateHz = Flat.pos(s, aout + "outPutSampleRate");
            Double mqa = Flat.pos(s, aout + "outPutMqaType");
            t.mqaOut = (t.outCodec != null && t.outCodec.toUpperCase(Locale.US).contains("MQA")) || mqa != null;
        }
        t.ifaceRaw = Flat.str(s, vol + "volumeTag");
        t.iface = iface(t.ifaceRaw);
        // 1.0.18: the DMP-A8 and A10 set the XLR/RCA volume in the analog domain (relay R-2R ladder after the DAC,
        // eversolo.com product pages read 2026-12-04; owner reports Nuno B. 11/18, Rich P. 12/04), so their volume
        // doesn't change the samples there. getState reports no volume type (volumeType is 1 on the A6 and on the
        // docs' fw 1.2.22 example alike, measured 12/04), so this goes by model name, never by a field.
        t.model = Flat.str(s, "deviceInfo.model");
        t.analogVolume = analogVolumeModel(t.model) && !t.digitalPort();
        t.volume = Flat.str(s, vol + "display");
        t.volumeLocked = Flat.yes(s, vol + "isLock");
        t.mute = Flat.yes(s, vol + "isMute");
        t.isDsdOut = Flat.yes(s, vol + "isDsdOut");
        Double area = Flat.num(Flat.str(s, vol + "sacdArea"));
        // Preferred SACD area (Settings, HDMI output), measured on the A6 2026-11-16: 0 = Stereo, 1 = Multichannel.
        t.sacdArea = !t.dsd || area == null ? null
                : area.intValue() == 1 ? "Multichannel" : area.intValue() == 0 ? "Stereo" : null;
        t.eq = Flat.yes(s, "eqActive");
        t.dsp = Flat.yes(s, "dspActive");
        // 1.0.14 (measured on the Gen 1, fw 1.6.40, 2026-11-25): voiceStyleActive is true for a FLAC 44.1/24 with a style on,
        // output still PCM 44.1 (so the old rules said Bit-perfect); false on a DSF, where the stock player hides the option.
        t.style = Flat.yes(s, "voiceStyleActive");
        t.styleKnown = Flat.str(s, "voiceStyleActive") != null;
        t.sub = Flat.yes(s, "subActive");

        // volume: locked, or 0 dB, or current step == max step
        Double cur = Flat.num(Flat.str(s, vol + "currenttVolume")), max = Flat.num(Flat.str(s, vol + "maxVolume"));
        Double db = t.volume != null && t.volume.toLowerCase(Locale.US).contains("db") ? Flat.num(t.volume) : null;
        t.volumeOk = t.volumeLocked || (db != null && Math.abs(db) < 0.01) || (db == null && cur != null && max != null && cur >= max);

        t.bitrateBps = bps(t.bitrate);
        t.formatShort();

        t.computeBadge(outputSettled);
        return t;
    }

    // compact so the whole badge sentence fits on one line : "24bit/192kHz", "DSD256/11.29MHz"
    private void formatShort() {
        if (dsd) formatShort = dsdName(rateHz) + (rateHz == null ? "" : "/" + rateCompact(rateHz));
        else if (rateHz != null) formatShort = (bits == null ? "" : Math.round(bits) + "bit/") + rateCompact(rateHz);
    }

    /**
     * 1.0.8: for a hi-res ALAC .m4a the live state reports the wrong source rate (a 96 kHz file shows 48 kHz,
     * measured 2026-11-17), while the queue entry for the same file has the true rate (96000). So for .m4a only,
     * the queue entry's rate and bit depth win. Returns true when it changed anything (badge recomputed).
     */
    boolean applyQueueFile(Map<String, String> q, boolean settled) {
        if (!m4a || q == null) return false;
        // Same track if the id OR the title matches (as the Poller decides). The A6 is inconsistent both ways,
        // both seen 2026-11-17 on one file: same id 32592 with titles "01 ALAC 24-96" vs "EverSignal test ALAC
        // 24-96" (Back, then play), and the same title with ids 32592 vs 735278916 (started from the file browser).
        String qid = Flat.str(q, "id");
        boolean sameId = trackId != null && qid != null && !"-1".equals(qid) && trackId.equals(qid);
        boolean sameTitle = title != null && title.equalsIgnoreCase(Flat.str(q, "title"));
        if (!sameId && !sameTitle) return false;
        Double qr = realRate(Flat.pos(q, "sampleRateNumber"));   // 1.0.14: the queue says 1 for some ALAC 24/96
        Double qb = Flat.pos(q, "bits");
        boolean changed = false;
        if (qr != null && !qr.equals(rateHz)) { rateHz = qr; changed = true; }
        if (!lossy && qb != null && !qb.equals(bits)) { bits = qb; changed = true; }
        if (changed) { formatShort(); computeBadge(settled); }
        return changed;
    }

    /**
     * 1.0.12.7: the codec read from the .m4a file itself (M4aCodec), replacing the 1.0.8 guess. null = unknown
     * (file access off, a stream, or unreadable). Returns true when it changed anything (badge recomputed).
     */
    boolean applyM4aCodec(String fourcc, boolean settled) { return applyM4aCodec(fourcc, null, false, settled); }

    /** 1.0.12.8: plus the channel count and Atmos flag the Dolby header carries (the player's own count is unreliable). */
    boolean applyM4aCodec(String fourcc, Double headerChannels, boolean headerAtmos, boolean settled) {
        if (!m4a || fourcc == null) return false;
        String c; boolean ly, dl = false;
        switch (fourcc) {
            case "alac": c = "ALAC"; ly = false; break;
            case "flac": case "fla1": c = "FLAC"; ly = false; break;
            case "mp4a": c = "AAC"; ly = true; break;
            case "opus": c = "Opus"; ly = true; break;
            case "ec-3": c = "E-AC-3"; ly = true; dl = true; break;
            case "ac-3": c = "AC-3"; ly = true; dl = true; break;
            case "ac-4": c = "AC-4"; ly = true; dl = true; break;
            default: return false;
        }
        boolean at = dl && headerAtmos;
        Double ch = dl ? headerChannels : channels;
        boolean changed = codecUnknown || !c.equals(container) || ly != lossy || dl != dolby || at != atmos
            || (ch == null ? channels != null : !ch.equals(channels));
        container = c; lossy = ly; dolby = dl; atmos = at; codecUnknown = false;
        // Dolby: the bit depth is the decoder's (32 or 16); channels come from the header, never the player
        if (dolby) { bits = null; channels = headerChannels; }
        if (changed) { formatShort(); computeBadge(settled); }
        return changed;
    }

    /**
     * 1.0.12.7: EOS can't be read by an app (zidoo_prop), but with EOS off Android pins an app's output rate:
     * 192 kHz on USB, 44.1 kHz on optical (A6 Gen 1 + SU-9, 2026-11-22). Any other rate on those ports proves
     * EOS is on. The pinned rate itself, or another port, can't be told apart: "check".
     */
    boolean eosOn() {
        if (!externalApp || outRateHz == null || ifaceRaw == null) return false;
        String p = ifaceRaw.toUpperCase(Locale.US);
        // 1.0.16-beta.9 (B1): the analog outputs pin to 192 like USB (Gen 1, XLR/RCA, TIDAL app: 44.1 out with EOS on,
        // 192 out with EOS off, measured 2026-11-29, one track). Before this, analog never proved EOS on.
        if (p.equals("USB") || analogPort()) return Math.abs(outRateHz - 192000) > 1;
        if (p.equals("OPT") || p.equals("SPDIF")) return Math.abs(outRateHz - 44100) > 1;
        return false;
    }

    /**
     * 1.0.16-beta.8 (F1, Michael 2026-11-29): the app's stream as the player gets it, "PCM 44.1 kHz". The rate only when EOS
     * is proven on (then it is the track's); otherwise it is Android's 192, so just "PCM". Never a guessed file codec (FLAC).
     */
    public String appFormat() {
        if (!externalApp) return null;
        String r = eosOn() && appRateHz != null ? rateText(appRateHz, false) : null;
        if (appCodec == null) return r;
        return r == null ? appCodec : appCodec + " " + r;
    }

    /** "44.1 kHz out", or "MQA 44.1 kHz out" while the player flags MQA; null until the output is reported. */
    public String appOutText() {
        return outRateHz == null ? null : (mqaOut ? "MQA " : "") + rateText(outRateHz, false) + " out";
    }

    /** 1.0.16-beta.8 (Q6): "TIDAL app" from the package (measured: com.aspiro.tidal), else the player's label, else "Android app". */
    static String appName(String pkg, String subtitle) {
        String n = null;
        if (pkg != null) switch (pkg.trim()) {
            case "com.aspiro.tidal": n = "TIDAL"; break;
            case "com.apple.android.music": n = "Apple Music"; break;
            case "com.amazon.mp3": n = "Amazon Music"; break;
            case "com.qobuz.music": n = "Qobuz"; break;
            case "com.spotify.music": n = "Spotify"; break;
            default: break;
        }
        if (n == null) n = pretty(subtitle);
        if (n == null || n.trim().isEmpty()) return "Android app";
        n = n.trim();
        return n.toLowerCase(Locale.US).endsWith(" app") ? n : n + " app";
    }

    /** 1.0.12.9: an app at exactly 192 kHz out of USB: EOS is off, unless the track itself is 192 kHz. */
    boolean eosOffMaybe() {
        return externalApp && outRateHz != null && ifaceRaw != null && ("USB".equalsIgnoreCase(ifaceRaw) || analogPort())
            && Math.abs(outRateHz - 192000) <= 1;   // 1.0.16-beta.9 (B1): analog too
    }

    /**
     * 1.0.11: whether the EQ actually changes the sound. The A6's own EQ screen (read 2026-11-19): "The EQ function
     * takes effect when the input source is the Internal player and the output sampling rate is lower than 192kHz
     * stereo PCM. All stereo, all multi-channel, and DSD audio with a sampling rate higher than 192kHz will be output
     * by Bypass." Measured the same day: DSD128 native with EQ on, no audible change. Exactly 192 kHz is counted as
     * EQ applied until measured (the text reads both ways there; wrongly claiming Bit-perfect is the worse error).
     */
    static final double EQ_MAX_HZ = 192000;
    boolean eqApplied() {
        if (!eq || !(ownPlayer || isRoon())) return false;
        if (outCodec == null || carriesDsd(outCodec)) return false;
        if (outRateHz != null && outRateHz > EQ_MAX_HZ + 1) return false;
        if (channels != null && channels > 2) return false;
        return true;
    }

    /**
     * 1.0.24-beta.4 (EQ2, Dave M.): the EQ does apply to Roon, whatever the EQ screen's text says. Measured on the Gen 1
     * (1.6.40, 2026-12-23): 1 kHz at -10 dB lowered the meter by about 10 dB over Roon Ready. AirPlay has the same playType (6)
     * and is not measured, so this goes by the name.
     */
    boolean isRoon() { return !ownPlayer && !externalApp && playerLabel != null && "Roon Ready".equalsIgnoreCase(playerLabel.trim()); }

    /** EQ switched on, but bypassed for this stream. */
    boolean eqSkipped() { return eq && !eqApplied(); }

    private static final java.util.regex.Pattern RG_DB = java.util.regex.Pattern.compile("(-?\\d+(?:[.,]\\d+)?)\\s*dB");

    /** "Gain: -6.00 dB" → -6.0, and "Gain: -6,00 dB" too (a player set to a comma-decimal language); empty or unreadable → null. */
    static Double replayGainDb(String s) {
        if (s == null) return null;
        java.util.regex.Matcher m = RG_DB.matcher(s);
        if (!m.find()) return null;
        try { return Double.parseDouble(m.group(1).replace(',', '.')); } catch (NumberFormatException e) { return null; }
    }

    /**
     * 1.0.18-beta.3 (B4, measured on the Gen 1, fw 1.6.40, 2026-12-03): playingMusic.replayGain is "" when the
     * ReplayGain setting is off or the file has no ReplayGain tag, and "Gain: -6.00 dB" when the player applies it.
     * A full getState diff showed it is the only field that changes, and the level meter dropped ~6 dB, so a non-zero
     * value means the samples are changed and the track is not Bit-perfect (same class as the sound style, 1.0.14).
     */
    boolean replayGainApplied() {
        Double db = replayGainDb(replayGain);
        return db != null && Math.abs(db) >= 0.005;
    }

    /** "ReplayGain −6 dB", "ReplayGain −7.5 dB", "ReplayGain +3 dB". */
    String replayGainText() {
        Double db = replayGainDb(replayGain);
        if (db == null) return "ReplayGain";
        double r = Math.round(db * 10) / 10.0;
        String n = r == Math.rint(r) ? String.valueOf((long) Math.abs(r)) : String.valueOf(Math.abs(r));
        return "ReplayGain " + (r < 0 ? "−" : "+") + n + " dB";
    }

    /**
     * 1.0.18-beta.3 (B5, measured 2026-12-03): volumeData.isLock is the Passthrough flag (false → true is the only
     * change when Passthrough goes on, volume 0 dB both times). "On (0 dB)" / "Off (−6.0 dB)".
     */
    String passthroughText() {
        String v = volume == null ? null : volume.replace("-", "−");
        return (volumeLocked ? "On" : "Off") + (v == null ? "" : " (" + v + ")");
    }

    void computeBadge(boolean settled) {
        boolean eq = eqApplied();   // from here on, "eq" means the EQ really changes the samples
        boolean rg = replayGainApplied();   // 1.0.18-beta.3 (B4): ReplayGain changes the samples like a sound style
        String in = rateCompact(rateHz);
        String out = outCodec == null ? null : (carriesDsd(outCodec) ? dsdOutName(outCodec) : outCodec + " " + rateCompact(outRateHz));
        if (dsd && outCodec != null && isDsdCodec(outCodec)) {
            badge = Badge.DSD_NATIVE; badgeText = "DSD native";
            badgeNote = dsdName(rateHz) + " in → " + outCodec.replace(" ", "") + " out";
            // EQ lit + "DSD native" read as a bug (Pierre C.); the player bypasses EQ for DSD, so say so
            if (eqSkipped()) badgeNote += " · EQ skipped";
        } else if (dsd && isDopCodec(outCodec)) {
            // 1.0.24-beta.4 (DP1, a T8 owner): DoP carries the same DSD in PCM-shaped frames; nothing is converted
            badge = Badge.DSD_DOP; badgeText = "DSD via DoP";
            badgeNote = dsdName(rateHz) + " in → " + out + " out" + (eqSkipped() ? " · EQ skipped" : "");
        } else if (dsd && outCodec != null) {
            badge = Badge.DSD_TO_PCM; badgeText = "DSD → PCM";
            badgeNote = dsdName(rateHz) + " in → " + out + " out";
        } else if (mqaOut && rateHz != null && outRateHz != null) {
            long x = Math.round(outRateHz / rateHz);
            // same rate in and out = nothing unfolded on the A6: the MQA stream goes to the DAC as is (seen 2026-11-15,
            // USB DAC set to "Decoder and renderer"); "unfolded ×1" would claim an unfold that never happened
            badge = Badge.MQA; badgeText = x > 1 ? "MQA unfolded ×" + x : "MQA to DAC";
            badgeNote = in + " in → " + (x > 1 ? rateCompact(outRateHz) : "MQA " + rateCompact(outRateHz)) + " out";
        } else if (input) {
            // IN2: the input's name + what the player reports leaving it. No verdict: the player shares nothing about
            // what arrives (incoming rate/bits 0). No signal reads 0 out (Optical In, nothing connected, 12/13).
            badge = Badge.INPUT; badgeText = inputName == null ? "Input" : inputName;
            badgeNote = outRateHz == null ? "rate not reported by the player"
                : (outCodec == null ? "" : outCodec + " ") + rateCompact(outRateHz) + " out";
        } else if (externalApp && !lossy) {
            // 1.0.12.7: output only. The "source" rate the player gives for an app is Android's, not the file's
            // (176.4 kHz track: 176400 with EOS on, 192000 with EOS off, measured 2026-11-22).
            badge = Badge.EXTERNAL_APP; badgeText = "Android app";
            // 1.0.16-beta.8: "MQA" only while the player flags it. Its flag drops out mid-track (MQA + type 1, then PCM + type 0
            // on one TIDAL-app track while the SU-9 kept lighting MQA, 2026-11-29), so PCM is never read as "not MQA".
            badgeNote = (outRateHz == null ? "output not reported yet" : (mqaOut ? "MQA " : "") + rateCompact(outRateHz) + " out")
                // 1.0.12.9 (Michael): EOS off IS the problem the app exists to show. 1.0.16-beta.8 (Q7): 192 out of USB is
                // EOS off OR a true 192k track, so it says "check EOS", not "EOS off?".
                + (eosOn() ? " · EOS on" : eosOffMaybe() ? " · check EOS" : "");
        } else if (lossy) {
            badge = Badge.LOSSY; badgeText = "Lossy (" + container + ")";
            String what = atmos ? container + " · Dolby Atmos" : container;
            badgeNote = ownPlayer ? (bitrate == null ? what : what + " · " + bitrate) : playerLabel + " · no lossless path";
        } else if (outCodec != null && outRateHz != null && rateHz != null) {
            boolean same = Math.abs(outRateHz - rateHz) < 1;
            if (same && !eq && !dsp && !style && !rg && !volumeOk && !analogVolume) {
                badge = Badge.VOLUME; badgeText = "Volume " + (volume == null ? "lowered" : volume.replace("-", "−"));
                badgeNote = "digital volume changes the samples";
            } else if (same && !eq && !dsp && !style && !rg && codecUnknown) {
                badge = Badge.UNVERIFIED; badgeText = "No verdict";
                badgeNote = "M4A codec not checked" + analogVolumeNote();
            } else if (same && !eq && !dsp && !style && !rg) {
                badge = Badge.BIT_PERFECT; badgeText = "Bit-perfect";
                badgeNote = in + " in = " + rateCompact(outRateHz) + " out" + (eqSkipped() ? " · EQ skipped" : "") + analogVolumeNote();
            } else if (!same && !dsd && carriesDsd(outCodec)) {
                // 1.0.14: PCM in, DSD out (the player's DSD Conversion setting; DSD128 measured on 1.6.40, 2026-11-24).
                // Same verdict as Resampled (the samples change), but say what actually happened.
                badge = Badge.RESAMPLED; badgeText = "Converted to DSD";
                badgeNote = in + " in → " + dsdOutName(outCodec) + " out";
            } else if (!same) {
                badge = Badge.RESAMPLED; badgeText = "Resampled";
                badgeNote = in + " in → " + rateCompact(outRateHz) + " out";
            } else {
                badge = Badge.EQ_ACTIVE; badgeText = eq ? "EQ active" : style && !dsp ? "Sound style on" : rg && !dsp ? replayGainText() : "DSP active";
                badgeNote = in + " in → " + rateCompact(outRateHz) + " out";
            }
        } else if (!settled) {
            badge = Badge.NONE; badgeText = ""; badgeNote = "";
        } else if (service != null || quality != null) {
            badge = Badge.HIRES_STREAM; badgeText = "Hi-res stream";
            badgeNote = (quality == null ? "" : quality) + (service == null ? "" : " · " + pretty(service));
        } else {
            badge = Badge.NONE; badgeText = ""; badgeNote = "";
        }
        if (badge != Badge.NONE && badgeNote != null && !badgeNote.isEmpty()) badgeNote += downmixNote();
    }

    // ---------------------------------------------------------------- formatting helpers (shared with the view)

    /** 1.0.24-beta.4 (DP1): DSD sent as DoP. The Gen 1 reports "DOP64" (USB to an SU-9, which showed DSD 64, 2026-12-23). */
    static boolean isDopCodec(String c) { return c != null && c.toUpperCase(Locale.US).startsWith("DOP"); }
    /** DSD leaves the player as DSD, native or inside DoP. */
    static boolean carriesDsd(String c) { return isDsdCodec(c) || isDopCodec(c); }
    /** "DSD 64" → "DSD64", "DOP64" → "DoP64". */
    static String dsdOutName(String c) {
        String n = c.replace(" ", "");
        return isDopCodec(n) ? "DoP" + n.substring(3) : n;
    }

    static boolean isDsdCodec(String c) { return c != null && c.toUpperCase(Locale.US).startsWith("DSD"); }

    /**
     * 1.0.22-beta.1-3: DSD in and DSD out, the same test as the "DSD native" badge. NOT volumeData.isDsdOut: every
     * capture (DSD64/DSD128 out on XLR/RCA and USB) reads that flag false, which hid the DSD HOT note in beta.1-2.
     */
    boolean dsdOutNative() { return dsd && carriesDsd(outCodec); }

    /**
     * 1.0.25 (CV1, Michael's multimeter, 2026-12-28, A6 Gen 1, fw 1.6.40, RCA, 1 kHz at -12 and -3 dBFS): the player's
     * PCM to DSD conversion comes out 1.7-1.8 dB quieter than Off (DSD64 and DSD128; PCM 2x: no change), and the
     * player's own meter does not show it. True only where that was measured: an A6 on its analog outputs.
     */
    boolean conversionQuieter() {
        return "Converted to DSD".equals(badgeText) && analogPort()
                && model != null && model.toUpperCase(Locale.US).matches("(?s).*\\bA6\\b.*");
    }
    static final String CONVERSION_LEVEL_LINE = "On the DMP-A6's own outputs it plays about 1.7 dB quieter than with the setting off "
        + "(measured on a Gen 1, RCA). Match the volume before you compare.";
    static final String CONVERSION_METER_NOTE = "DSD conversion is on: this output plays about 1.7 dB quieter than the meter shows.";

    static String dsdName(Double hz) {
        if (hz == null) return "DSD";
        long m = Math.round(hz / 44100.0);
        return (m == 64 || m == 128 || m == 256 || m == 512 || m == 1024) ? "DSD" + m : "DSD";
    }

    /** 1.0.12: the RATE / DEPTH tile's second line: "24-bit · 2 ch", "1-bit · 5 ch"; either half alone when the other is unknown. */
    /** 1.0.14: "2 ch", or "2&6 ch" for an SACD ISO with a multichannel area; null when unknown. */
    public String chText() {
        if (channels == null || channels < 1) return null;
        return Math.round(channels) + (channelsSecond == null ? "" : "&" + Math.round(channelsSecond)) + " ch";
    }

    /** 1.0.14: depth + channels for this track (knows about "2&6 ch"). */
    public String depthChannels() {
        String b = bits == null ? null : Math.round(bits) + "-bit", ch = chText();
        if (b == null) return ch == null ? "" : ch;
        return ch == null ? b : b + " · " + ch;
    }

    /** 1.0.14: "DST64" when the player says the DSD is DST-compressed (SACD ISO, codec "DST 64"), else null. */
    public String dstName() {
        return codec != null && codec.toUpperCase(Locale.US).replace(" ", "").startsWith("DST") ? codec.replace(" ", "").toUpperCase(Locale.US) : null;
    }

    public static String depthChannels(Double bits, Double channels) {
        String b = bits == null ? null : Math.round(bits) + "-bit";
        String ch = channels == null || channels < 1 ? null : Math.round(channels) + " ch";
        if (b == null) return ch == null ? "" : ch;
        return ch == null ? b : b + " · " + ch;
    }

    /** 192000 -> "192 kHz", 44100 -> "44.1 kHz", 11289600 -> "11.29 MHz". */
    public static String rateText(Double hz, boolean dsd) {
        if (hz == null) return "N/A";
        if (hz >= 1_000_000) return String.format(Locale.US, "%.2f MHz", hz / 1e6);
        double k = hz / 1000.0;
        return (Math.abs(k - Math.round(k)) < 0.05 ? String.valueOf(Math.round(k)) : fmt1(k)) + " kHz";
    }

    /** The badge sentence's compact form: 192000 -> "192kHz", 44100 -> "44.1kHz", 11289600 -> "11.29MHz", null -> "?". */
    public static String rateCompact(Double hz) {
        return hz == null ? "?" : rateText(hz, false).replace(" ", "");
    }

    /** "1.76 Mbps" -> 1760000, "826.04 Kbps" -> 826040, "5.64 Mbps" -> 5640000. */
    static Double bps(String v) {
        Double n = Flat.num(v);
        if (n == null || n <= 0) return null;
        String l = v.toLowerCase(Locale.US);
        if (l.contains("mbps")) return n * 1e6;
        if (l.contains("kbps")) return n * 1e3;
        return n;
    }

    static String bpsText(double b) {
        return b >= 1e6 ? fmt1(b / 1e6) + " Mbps" : fmt1(b / 1e3) + " kbps";
    }

    static String fmt1(double v) {
        String s = String.format(Locale.US, "%.2f", v);
        s = s.replaceAll("0+$", "").replaceAll("\\.$", "");
        return s;
    }

    /**
     * 1.0.14: no real audio runs below 8 kHz. fw 1.6.40 reports an ALAC 24/96 from the Library as 1 Hz ("0.001 kHz",
     * Eversolo bug B4), which made it read "Resampled" against 96 kHz out. Treated as unknown; the file header fills it.
     */
    static Double realRate(Double hz) { return hz == null || hz < 8000 ? null : hz; }

    /** 1.0.14: the header's rate for an .m4a when the player gave none (or a bogus one). True when it changed. */
    boolean applyHeaderRate(Double hz, boolean settled) {
        if (!m4a || hz == null || rateHz != null) return false;
        rateHz = hz;
        formatShort(); computeBadge(settled);
        return true;
    }

    /** 1.0.14: "applemusic_hires_lossless.png" -> "Hi-Res Lossless"; null when there is no recognisable tier. */
    static String tierFromIcon(String icon) {
        if (icon == null) return null;
        String n = icon.toLowerCase(Locale.US);
        int i = n.indexOf("iconname=");
        if (i >= 0) n = n.substring(i + 9);
        if (n.contains("atmos") || n.contains("dolby")) return "Dolby Atmos";
        if (n.contains("hires") || n.contains("hi_res") || n.contains("hi-res")) return "Hi-Res Lossless";
        if (n.contains("lossless")) return "Lossless";
        return null;
    }

    static Double parseRate(String v) {
        Double n = Flat.num(v);
        if (n == null || n <= 0) return null;
        String l = v.toLowerCase(Locale.US);
        if (l.contains("mhz")) return n * 1e6;
        if (l.contains("khz") || n < 1000) return n * 1000;
        return n;
    }

    static String upper(String v) { return v == null ? null : v.toUpperCase(Locale.US); }

    static String firstUrl(String... vals) {
        for (String v : vals) if (v != null && v.matches("(?i)^https?://.*")) return v;
        return null;
    }

    static String pretty(String label) {
        if (label == null) return null;
        String l = label.trim();
        if (l.equalsIgnoreCase("tidal connect")) return "TIDAL Connect";
        if (l.equalsIgnoreCase("tidal")) return "TIDAL";
        if (l.equalsIgnoreCase("qobuz")) return "Qobuz";
        if (l.equalsIgnoreCase("airplay")) return "AirPlay";
        if (l.equalsIgnoreCase("local")) return null;
        return l;
    }

    static String iface(String tag) {
        if (tag == null) return null;
        switch (tag.toUpperCase(Locale.US)) {
            case "XLRRCA": return "XLR/RCA";
            case "XLR": return "BAL-XLR";
            case "RCA": return "Analog-RCA";
            case "IIS": case "I2S": return "I²S";
            case "USB": return "USB DAC";
            case "SPDIF": case "OPT": case "COAX": return "OPT/COAX";
            case "HDMI": return "HDMI";
            default: return tag;
        }
    }

    /**
     * 1.0.14: " · 5.1 downmixed to 2 ch" when a multichannel source plays out a port that only carries stereo
     * (optical/coax, XLR/RCA). HDMI carries 5.1, and a USB DAC could be multichannel, so those say nothing.
     */
    String downmixNote() {
        if (channels == null || channels <= 2 || ifaceRaw == null) return "";
        if (!ifaceRaw.toUpperCase(Locale.US).matches("SPDIF|OPT|COAX|XLRRCA|XLR|RCA")) return "";
        int ch = channels.intValue();
        String layout = ch == 6 ? "5.1" : ch == 8 ? "7.1" : ch + " ch";
        return " · " + layout + " downmixed to 2 ch";
    }

    public boolean analogPort() {
        return ifaceRaw != null && ifaceRaw.toUpperCase(Locale.US).matches("XLRRCA|XLR|RCA");
    }

    /** 1.0.18: " · analog volume" when the A8/A10 volume is below 0 dB on its analog outputs. Final drops beta.5's
     *  "(not checked)" (Michael, option B, 2026-12-04): Eversolo's own A8 Gen 2 and A10 pages state it. */
    String analogVolumeNote() {
        return analogVolume && !volumeOk ? " · analog volume" : "";
    }

    /** USB, I²S, optical/coax, HDMI: the samples leave as data, so any volume below 0 dB is digital. */
    boolean digitalPort() {
        return ifaceRaw != null && ifaceRaw.toUpperCase(Locale.US).matches("USB|IIS|I2S|SPDIF|OPT|COAX|HDMI");
    }

    /**
     * 1.0.20-beta.2 (Rich P., A8 Gen 2): on the DMP-A8 family and the A10 the player's DSP (PEQ, filters, loudness,
     * delay) serves the analog XLR/RCA outputs and its EQ only the digital outputs (A8 Gen 2 manual p.31-32; same DSP
     * lines in the A8, A8 Master Gen 2 and A10 manuals). So on those models, on XLR/RCA, the button is DSP.
     */
    boolean dspButton() {
        return analogVolumeModel(model) && !digitalPort();
    }

    /** 1.0.20-beta.2 (Jos V., A10): the player's own model in on-screen text, never a hardcoded "DMP-A6". */
    static String playerName(String model) {
        return model == null || model.trim().isEmpty() ? "player" : model.trim();
    }

    /** 1.0.18: every DMP-A8 (Gen 1, Gen 2, Master Gen 2) and the DMP-A10. Not the A6 family, T8/T10 or Play. */
    static boolean analogVolumeModel(String model) {
        return model != null && model.toUpperCase(Locale.US).matches("(?s).*\\bA(8|10)\\b.*");
    }

    /** 1.0.18 (Michael, Pierre's 5.1): the OUTPUT node says when a multichannel source leaves as 2 channels. */
    String downmixShort() {
        return downmixNote().isEmpty() ? "" : "2 ch · downmix";
    }

    /**
     * 1.0.20-beta.3 (D1, Pierre C. 12/10: a bare "DSD → PCM" makes an owner doubt their gear, and amp-off "silent" use
     * is the normal case): WHY a DSD file leaves as PCM over HDMI, only from what the player reports. Measured on the
     * Gen 1 2026-12-10 (DSD64, HDMI DSD audio Auto): cable out or monitor in standby = isConnect false, format "";
     * monitor on = isConnect true, format "2ch,PCM 24bit"; PCM 44.1k out each time. It explains; it never changes the
     * verdict. NONE = the player reports no reason, so nothing is said.
     */
    enum PcmWhy { NONE, SETTING_PCM, NOT_CONNECTED, NO_DSD }

    public PcmWhy pcmWhy = PcmWhy.NONE;
    /** The HDMI device's formats as the player reports them ("2ch · PCM 24bit"), for the NO_DSD panel line. */
    public String pcmFormats;

    static PcmWhy pcmWhy(boolean dsdIn, String outCodec, String ifaceRaw, Boolean connected, String formats, List<String[]> settings) {
        if (!dsdIn || outCodec == null || carriesDsd(outCodec) || !"HDMI".equalsIgnoreCase(ifaceRaw)) return PcmWhy.NONE;
        if (settings != null) for (String[] s : settings) {
            // the HDMI page's own setting; "PCM" is the value read as "convert on purpose" (Auto was measured, PCM not yet)
            if (s != null && s.length > 1 && s[0] != null && s[0].trim().equalsIgnoreCase("DSD audio")
                    && s[1] != null && s[1].toUpperCase(Locale.US).contains("PCM")) return PcmWhy.SETTING_PCM;
        }
        if (Boolean.FALSE.equals(connected)) return PcmWhy.NOT_CONNECTED;
        if (Boolean.TRUE.equals(connected) && formats != null && !formats.trim().isEmpty()
                && !formats.toUpperCase(Locale.US).contains("DSD")) return PcmWhy.NO_DSD;
        return PcmWhy.NONE;
    }

    /** The short tag under OUTPUT (a Signal Path column fits ~14 characters). */
    static String pcmTag(PcmWhy w) {
        switch (w == null ? PcmWhy.NONE : w) {
            case SETTING_PCM: return "DSD audio: PCM";
            case NOT_CONNECTED:
            case NO_DSD: return "HDMI: no DSD";
            default: return "";
        }
    }

    /** OUTPUT's last line: the downmix note, else (D1) why DSD left as PCM, only while the verdict says DSD → PCM. */
    String outputNote() {
        String d = downmixShort();
        if (!d.isEmpty()) return d;
        return badge == Badge.DSD_TO_PCM ? pcmTag(pcmWhy) : "";
    }

    /** "Aja (1977 Original Master · Analogue Productions SACD · DSD64)" -> album "Aja" + tags. */
    static void splitAlbum(Track t, String album) {
        t.album = album;
        if (album == null) return;
        Matcher m = Pattern.compile("^(.*?)\\s*\\(([^()]*)\\)\\s*$").matcher(album);
        if (!m.find()) return;
        t.album = m.group(1);
        for (String p : m.group(2).split("[·|•]")) { String x = p.trim(); if (!x.isEmpty()) t.tags.add(x); }
    }

    /** Session class: Hi-res / CD / DSD / Lossy. */
    public String formatClass() {
        if (dsd) return "dsd";
        if (lossy) return "lossy";
        if ((rateHz != null && rateHz > 48000) || (bits != null && bits > 16)) return "hires";
        return "cd";
    }
}
