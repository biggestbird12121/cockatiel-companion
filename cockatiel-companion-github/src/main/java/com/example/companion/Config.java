package com.example.companion;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;

/** Settings live in config/companion.json. Your API key goes there, never in code. */
public class Config {
    public String provider = "ollama";               // "ollama" (free, runs on your PC), "gemini" or "claude"
    public String ollamaUrl = "http://localhost:11434";
    public String ollamaModel = "llama3.2:3b";       // for a faster, dumber parrot try "llama3.2:1b"
    public int ollamaThreads = 4;                    // CPU threads it may use (you have 12)
    public boolean ollamaUseGpu = false;             // false = CPU only, so Minecraft keeps the GPU
    public int ollamaMaxWords = 120;                 // answer length cap (tokens) to keep it quick
    public String geminiApiKey = "PASTE_YOUR_GEMINI_KEY_HERE"; // from aistudio.google.com
    public String geminiModel = "gemini-3.8-flash";  // if you get a "model not found" error, try gemini-3.6-flash
    public boolean geminiSearch = false;             // Google Search for Gemini (may not be on the free tier)
    public String apiKey = "PASTE_YOUR_KEY_HERE";    // Anthropic key, only used when provider is "claude"
    public String model = "claude-sonnet-5-5";
    public boolean webSearch = true;          // let Claude search the web (must be enabled in your Anthropic console)
    public boolean includeGameContext = true; // send inventory + position with each question
    public String tts = "os";                 // "os" = built-in system voice, "off" = silent
    public int maxSpokenChars = 300;
    public String micSource = "voicechat";          // "voicechat" (Simple Voice Chat's mic) or "java" (opens the mic itself)
    public boolean keepQuestionsPrivate = true;     // don't send your questions to other players in voice chat
    public boolean showCompanion = true;
    public float companionSize = 1.0f;        // 1.0 is roughly a block tall
    public float companionForward = 1.1f;     // blocks in front of you
    public float companionRight = 0.7f;       // blocks to your right
    public float companionUp = 1.1f;          // blocks above your feet
    public String voskModelDir = "companion/model"; // relative to the config folder
    public String systemPrompt =
        "You are a tiny cockatiel-shaped companion in the player's Minecraft game. "
        + "Reply in one or two short sentences of plain text: no markdown, no emojis. "
        + "Help with Minecraft questions, including building and economy tips for survival servers like DonutSMP. "
        + "Never suggest cheats, exploits, duping, or breaking server rules. "
        + "If you used web search, mention that prices and methods may be out of date.";

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static Config instance;

    public static Path dir() {
        return FabricLoader.getInstance().getConfigDir();
    }

    public static synchronized Config get() {
        if (instance == null) {
            Path p = dir().resolve("companion.json");
            try {
                if (Files.exists(p)) {
                    instance = GSON.fromJson(Files.readString(p), Config.class);
                } else {
                    instance = new Config();
                    Files.writeString(p, GSON.toJson(instance));
                }
            } catch (Exception e) {
                instance = new Config();
            }
            if (instance == null) instance = new Config();
        }
        return instance;
    }
}
