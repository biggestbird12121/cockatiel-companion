package com.example.companion;

import com.google.gson.JsonParser;
import org.vosk.Model;
import org.vosk.Recognizer;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.TargetDataLine;
import java.io.ByteArrayOutputStream;
import java.nio.file.Path;

/** Records your own microphone while the talk key is held, then transcribes offline with Vosk. */
public class Listener {
    private static final AudioFormat FORMAT = new AudioFormat(16000f, 16, 1, true, false);
    private static Model model;

    private TargetDataLine line;
    private ByteArrayOutputStream buf;
    private Thread thread;
    private volatile boolean recording;
    private boolean viaVoicechat;

    /** True if the last recording took its audio from Simple Voice Chat. */
    public boolean usedVoicechat() { return viaVoicechat; }

    public boolean start() {
        viaVoicechat = "voicechat".equals(Config.get().micSource) && VoiceBridge.isAvailable();
        if (viaVoicechat) { VoiceBridge.begin(); return true; }
        try {
            DataLine.Info info = new DataLine.Info(TargetDataLine.class, FORMAT);
            if (!AudioSystem.isLineSupported(info)) return false;
            line = (TargetDataLine) AudioSystem.getLine(info);
            line.open(FORMAT);
            line.start();
            buf = new ByteArrayOutputStream();
            recording = true;
            thread = new Thread(() -> {
                byte[] b = new byte[4096];
                while (recording) {
                    int n = line.read(b, 0, b.length);
                    if (n > 0) buf.write(b, 0, n);
                }
            }, "companion-rec");
            thread.setDaemon(true);
            thread.start();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public byte[] stop() {
        if (viaVoicechat) return VoiceBridge.end();
        recording = false;
        try { thread.join(500); } catch (InterruptedException ignored) {}
        line.stop();
        line.close();
        return buf.toByteArray();
    }

    public static synchronized String transcribe(byte[] pcm) throws Exception {
        if (model == null) {
            Path dir = Config.dir().resolve(Config.get().voskModelDir);
            model = new Model(dir.toString());
        }
        try (Recognizer r = new Recognizer(model, 16000f)) {
            r.acceptWaveForm(pcm, pcm.length);
            return JsonParser.parseString(r.getFinalResult()).getAsJsonObject().get("text").getAsString();
        }
    }
}
