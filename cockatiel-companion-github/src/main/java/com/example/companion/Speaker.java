package com.example.companion;

import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

/** Text-to-speech using the operating system's built-in voice. */
public class Speaker {
    private static volatile Process proc;

    public static void speak(String text, Runnable done) {
        Config c = Config.get();
        if (!"os".equals(c.tts)) { done.run(); return; }
        String t = text.length() > c.maxSpokenChars ? text.substring(0, c.maxSpokenChars) : text;
        stop();
        Thread th = new Thread(() -> {
            try {
                String os = System.getProperty("os.name").toLowerCase();
                boolean win = os.contains("win");
                ProcessBuilder pb;
                if (win) {
                    // text goes in an environment variable so it can't be interpreted as a command
                    pb = new ProcessBuilder("powershell", "-NoProfile", "-Command",
                        "Add-Type -AssemblyName System.Speech;"
                        + "$s = New-Object System.Speech.Synthesis.SpeechSynthesizer;"
                        + "$s.Speak($env:COMPANION_TEXT)");
                    pb.environment().put("COMPANION_TEXT", t);
                } else if (os.contains("mac")) {
                    pb = new ProcessBuilder("say");
                } else {
                    pb = new ProcessBuilder("espeak", "--stdin");
                }
                pb.redirectOutput(ProcessBuilder.Redirect.DISCARD);
                pb.redirectError(ProcessBuilder.Redirect.DISCARD);
                Process p = pb.start();
                proc = p;
                try (OutputStream o = p.getOutputStream()) {
                    if (!win) o.write(t.getBytes(StandardCharsets.UTF_8));
                }
                p.waitFor();
            } catch (Exception ignored) {
            } finally {
                done.run();
            }
        }, "companion-tts");
        th.setDaemon(true);
        th.start();
    }

    public static void stop() {
        Process p = proc;
        if (p != null) p.destroyForcibly();
    }
}
