package com.example.companion;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.CompletableFuture;

/** Talks to the Anthropic Messages API. Runs async so the game never freezes. */
public class ClaudeClient {
    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final Deque<String[]> HISTORY = new ArrayDeque<>(); // {role, text}

    public static CompletableFuture<String> ask(String question, String gameContext) {
        String pv = Config.get().provider;
        if ("claude".equals(pv)) return askClaude(question, gameContext);
        if ("gemini".equals(pv)) return askGemini(question, gameContext);
        return askOllama(question, gameContext);
    }

    // ---------------------------------------------------------------- Ollama (local, free)
    private static CompletableFuture<String> askOllama(String question, String gameContext) {
        Config c = Config.get();
        JsonArray messages = new JsonArray();
        messages.add(message("system", c.systemPrompt));
        synchronized (HISTORY) {
            for (String[] h : HISTORY) messages.add(message(h[0], h[1]));
        }
        String userText = gameContext.isBlank() ? question
            : question + "\n\n[Game context: " + gameContext + "]";
        messages.add(message("user", userText));

        JsonObject options = new JsonObject();
        options.addProperty("num_predict", c.ollamaMaxWords);
        options.addProperty("num_thread", c.ollamaThreads);
        if (!c.ollamaUseGpu) options.addProperty("num_gpu", 0); // 0 = run on the CPU only

        JsonObject body = new JsonObject();
        body.addProperty("model", c.ollamaModel);
        body.add("messages", messages);
        body.addProperty("stream", false);
        body.addProperty("keep_alive", "2m"); // free the memory soon after answering
        body.add("options", options);

        HttpRequest req = HttpRequest.newBuilder(URI.create(c.ollamaUrl + "/api/chat"))
            .header("content-type", "application/json")
            .timeout(Duration.ofSeconds(120))
            .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
            .build();

        return HTTP.sendAsync(req, HttpResponse.BodyHandlers.ofString()).handle((r, err) -> {
            if (err != null) {
                throw new RuntimeException("Can't reach Ollama. Is it installed and running? "
                    + "Install it from ollama.com, then run: ollama pull " + c.ollamaModel);
            }
            if (r.statusCode() == 404) {
                throw new RuntimeException("Ollama doesn't have the model '" + c.ollamaModel
                    + "'. Run in a terminal: ollama pull " + c.ollamaModel);
            }
            if (r.statusCode() / 100 != 2) {
                String b = r.body();
                throw new RuntimeException("Ollama error " + r.statusCode() + ": "
                    + (b.length() > 200 ? b.substring(0, 200) : b));
            }
            JsonObject root = JsonParser.parseString(r.body()).getAsJsonObject();
            String text = "";
            if (root.has("message") && root.getAsJsonObject("message").has("content")) {
                text = root.getAsJsonObject("message").get("content").getAsString().trim();
            }
            if (text.isEmpty()) text = "(no answer)";
            remember(question, text);
            return text;
        });
    }

    // ---------------------------------------------------------------- Google Gemini
    private static CompletableFuture<String> askGemini(String question, String gameContext) {
        Config c = Config.get();
        if (c.geminiApiKey == null || c.geminiApiKey.isBlank() || c.geminiApiKey.startsWith("PASTE")) {
            return CompletableFuture.failedFuture(
                new IllegalStateException("Add your Gemini key as geminiApiKey in config/companion.json"));
        }

        JsonArray contents = new JsonArray();
        synchronized (HISTORY) {
            for (String[] h : HISTORY) {
                contents.add(geminiMessage("assistant".equals(h[0]) ? "model" : "user", h[1]));
            }
        }
        String userText = gameContext.isBlank() ? question
            : question + "\n\n[Game context: " + gameContext + "]";
        contents.add(geminiMessage("user", userText));

        JsonObject textPart = new JsonObject();
        textPart.addProperty("text", c.systemPrompt);
        JsonArray sysParts = new JsonArray();
        sysParts.add(textPart);
        JsonObject system = new JsonObject();
        system.add("parts", sysParts);

        JsonObject body = new JsonObject();
        body.add("systemInstruction", system);
        body.add("contents", contents);
        JsonObject gen = new JsonObject();
        gen.addProperty("maxOutputTokens", 1024); // thinking models spend some of this before answering
        body.add("generationConfig", gen);
        if (c.geminiSearch) {
            JsonObject tool = new JsonObject();
            tool.add("google_search", new JsonObject());
            JsonArray tools = new JsonArray();
            tools.add(tool);
            body.add("tools", tools);
        }

        HttpRequest req = HttpRequest.newBuilder(URI.create(
                "https://generativelanguage.googleapis.com/v1beta/models/" + c.geminiModel + ":generateContent"))
            .header("content-type", "application/json")
            .header("x-goog-api-key", c.geminiApiKey)
            .timeout(Duration.ofSeconds(60))
            .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
            .build();

        return HTTP.sendAsync(req, HttpResponse.BodyHandlers.ofString()).thenApply(r -> {
            if (r.statusCode() == 429) {
                throw new RuntimeException("Gemini free limit reached. Wait a minute and try again.");
            }
            if (r.statusCode() / 100 != 2) {
                String b = r.body();
                throw new RuntimeException("Gemini error " + r.statusCode() + ": "
                    + (b.length() > 200 ? b.substring(0, 200) : b));
            }
            StringBuilder out = new StringBuilder();
            JsonObject root = JsonParser.parseString(r.body()).getAsJsonObject();
            if (root.has("candidates") && root.getAsJsonArray("candidates").size() > 0) {
                JsonObject cand = root.getAsJsonArray("candidates").get(0).getAsJsonObject();
                if (cand.has("content") && cand.getAsJsonObject("content").has("parts")) {
                    for (JsonElement el : cand.getAsJsonObject("content").getAsJsonArray("parts")) {
                        JsonObject part = el.getAsJsonObject();
                        if (part.has("text")) out.append(part.get("text").getAsString());
                    }
                }
            }
            String text = out.toString().trim();
            if (text.isEmpty()) text = "(no answer)";
            remember(question, text);
            return text;
        });
    }

    private static JsonObject geminiMessage(String role, String text) {
        JsonObject part = new JsonObject();
        part.addProperty("text", text);
        JsonArray parts = new JsonArray();
        parts.add(part);
        JsonObject m = new JsonObject();
        m.addProperty("role", role);
        m.add("parts", parts);
        return m;
    }

    // ---------------------------------------------------------------- Anthropic Claude
    private static CompletableFuture<String> askClaude(String question, String gameContext) {
        Config c = Config.get();
        if (c.apiKey == null || c.apiKey.isBlank() || c.apiKey.startsWith("PASTE")) {
            return CompletableFuture.failedFuture(
                new IllegalStateException("Add your API key to config/companion.json"));
        }

        JsonArray messages = new JsonArray();
        synchronized (HISTORY) {
            for (String[] h : HISTORY) messages.add(message(h[0], h[1]));
        }
        String userText = gameContext.isBlank() ? question
            : question + "\n\n[Game context: " + gameContext + "]";
        messages.add(message("user", userText));

        JsonObject body = new JsonObject();
        body.addProperty("model", c.model);
        body.addProperty("max_tokens", 400);
        body.addProperty("system", c.systemPrompt);
        body.add("messages", messages);
        if (c.webSearch) {
            JsonObject tool = new JsonObject();
            tool.addProperty("type", "web_search_20250305");
            tool.addProperty("name", "web_search");
            tool.addProperty("max_uses", 3);
            JsonArray tools = new JsonArray();
            tools.add(tool);
            body.add("tools", tools);
        }

        HttpRequest req = HttpRequest.newBuilder(URI.create("https://api.anthropic.com/v1/messages"))
            .header("content-type", "application/json")
            .header("x-api-key", c.apiKey)
            .header("anthropic-version", "2023-06-01")
            .timeout(Duration.ofSeconds(60))
            .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
            .build();

        return HTTP.sendAsync(req, HttpResponse.BodyHandlers.ofString()).thenApply(r -> {
            if (r.statusCode() / 100 != 2) {
                String b = r.body();
                throw new RuntimeException("API error " + r.statusCode() + ": "
                    + (b.length() > 200 ? b.substring(0, 200) : b));
            }
            StringBuilder out = new StringBuilder();
            for (JsonElement el : JsonParser.parseString(r.body()).getAsJsonObject().getAsJsonArray("content")) {
                JsonObject block = el.getAsJsonObject();
                if (block.has("type") && "text".equals(block.get("type").getAsString())) {
                    out.append(block.get("text").getAsString());
                }
            }
            String text = out.toString().trim();
            if (text.isEmpty()) text = "(no answer)";
            remember(question, text);
            return text;
        });
    }

    private static JsonObject message(String role, String text) {
        JsonObject m = new JsonObject();
        m.addProperty("role", role);
        m.addProperty("content", text);
        return m;
    }

    private static void remember(String q, String a) {
        synchronized (HISTORY) {
            HISTORY.addLast(new String[]{"user", q});
            HISTORY.addLast(new String[]{"assistant", a});
            while (HISTORY.size() > 6) { HISTORY.removeFirst(); HISTORY.removeFirst(); }
        }
    }
}
