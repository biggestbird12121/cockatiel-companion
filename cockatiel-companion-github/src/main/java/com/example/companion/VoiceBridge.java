package com.example.companion;

import java.io.ByteArrayOutputStream;

/**
 * Receives microphone frames from Simple Voice Chat (via CompanionVoicePlugin) while the talk key is
 * held. Has no Simple Voice Chat imports, so the mod still loads when voice chat isn't installed.
 */
public final class VoiceBridge {
    static volatile boolean pluginLoaded;
    private static volatile boolean capturing;
    private static final ByteArrayOutputStream BUF = new ByteArrayOutputStream();
    private static final int MAX_BYTES = 16000 * 2 * 30; // keep at most 30 seconds

    private VoiceBridge() {}

    public static boolean isAvailable() { return pluginLoaded; }

    public static synchronized void begin() { BUF.reset(); capturing = true; }

    /** Returns 16 kHz, 16-bit, mono, little-endian PCM (what Vosk wants). */
    public static synchronized byte[] end() {
        capturing = false;
        byte[] b = BUF.toByteArray();
        BUF.reset();
        return b;
    }

    /**
     * Takes one 48 kHz mono frame from Simple Voice Chat and downsamples it to 16 kHz.
     * Returns true if the frame was taken for Claude (so the plugin can keep it from other players).
     */
    public static synchronized boolean onFrame(short[] raw) {
        if (!capturing || raw == null || raw.length == 0) return false;
        for (int i = 0; i + 2 < raw.length && BUF.size() < MAX_BYTES; i += 3) {
            int avg = (raw[i] + raw[i + 1] + raw[i + 2]) / 3;
            BUF.write(avg & 0xFF);
            BUF.write((avg >> 8) & 0xFF);
        }
        return true;
    }
}
