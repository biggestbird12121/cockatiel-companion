package com.example.companion;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

import java.util.concurrent.CompletableFuture;

/**
 * Client-only mod for Minecraft 26.3: hold H to talk, release to send. Claude answers in chat and
 * out loud, and the 3D parrot reacts. Nothing here touches the server or other players.
 */
public class CompanionClient implements ClientModInitializer {
    private enum State { IDLE, LISTENING, THINKING, SPEAKING }

    private volatile State state = State.IDLE;
    private final Listener listener = new Listener();
    private KeyMapping talkKey, stopKey;
    private boolean wasDown;

    @Override
    public void onInitializeClient() {
        Config.get(); // creates config/companion.json on first launch
        CompanionRenderer.init();
        CompanionRenderer.mode = () -> state.ordinal(); // IDLE=0, LISTENING=1, THINKING=2, SPEAKING=3

        KeyMapping.Category category = KeyMapping.Category.register(
            Identifier.fromNamespaceAndPath("companion", "main"));
        talkKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
            "key.companion.talk", InputConstants.Type.KEYBOARD, InputConstants.KEY_H, category));
        stopKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
            "key.companion.stop", InputConstants.Type.KEYBOARD, InputConstants.KEY_J, category));

        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
    }

    private void tick(Minecraft mc) {
        if (mc.player == null) return;
        boolean down = talkKey.isDown();

        if (down && !wasDown && state == State.IDLE && mc.gui.screen() == null) {
            Speaker.stop();
            if (listener.start()) state = State.LISTENING;
            else chat("Couldn't open your microphone.");
        }
        if (!down && wasDown && state == State.LISTENING) {
            byte[] pcm = listener.stop();
            String ctx = buildContext(mc); // read game state on the client thread
            state = State.THINKING;
            CompletableFuture.runAsync(() -> handleVoice(pcm, ctx));
        }
        wasDown = down;

        while (stopKey.consumeClick()) Speaker.stop();
    }

    private void handleVoice(byte[] pcm, String ctx) {
        try {
            if (pcm.length < 9600) { // under ~0.3s of audio
                if (listener.usedVoicechat()) {
                    chat("No audio from Simple Voice Chat. Use voice activation, or hold your voice chat "
                        + "push-to-talk key too, and make sure you're not muted.");
                }
                state = State.IDLE;
                return;
            }
            String q = Listener.transcribe(pcm);
            if (q == null || q.isBlank()) { chat("Didn't catch that."); state = State.IDLE; return; }
            chat("You: " + q);
            ask(q, ctx);
        } catch (Throwable t) {
            chat("Voice error: " + t.getMessage() + " (is the Vosk model in config/companion/model?)");
            state = State.IDLE;
        }
    }

    private void ask(String question, String ctx) {
        state = State.THINKING;
        ClaudeClient.ask(question, ctx).whenComplete((reply, err) -> {
            if (err != null) {
                Throwable root = err.getCause() != null ? err.getCause() : err;
                chat("Error: " + root.getMessage());
                state = State.IDLE;
                return;
            }
            chat("Parrot: " + reply);
            state = State.SPEAKING;
            Speaker.speak(reply, () -> state = State.IDLE);
        });
    }

    private String buildContext(Minecraft mc) {
        Config c = Config.get();
        if (!c.includeGameContext || mc.player == null || mc.level == null) return "";
        StringBuilder sb = new StringBuilder();
        sb.append("position ").append(mc.player.blockPosition().toShortString());
        sb.append(", dimension ").append(mc.level.dimension());
        sb.append(", inventory: ");
        int shown = 0;
        for (int i = 0; i < mc.player.getInventory().getContainerSize(); i++) {
            ItemStack s = mc.player.getInventory().getItem(i);
            if (!s.isEmpty() && shown < 20) {
                sb.append(s.getCount()).append("x ").append(s.getHoverName().getString()).append("; ");
                shown++;
            }
        }
        return sb.toString();
    }

    private void chat(String msg) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            if (mc.player != null) mc.player.sendSystemMessage(Component.literal(msg));
        });
    }
}
