package com.example.companion;

import de.maxhenkel.voicechat.api.VoicechatPlugin;
import de.maxhenkel.voicechat.api.events.ClientSoundEvent;
import de.maxhenkel.voicechat.api.events.EventRegistration;

/**
 * Hooks into Simple Voice Chat (client side). While the talk key is held, your microphone audio
 * comes from voice chat instead of a second mic connection, so the two never fight over the mic.
 * Loaded by voice chat itself via the "voicechat" entrypoint, and only if voice chat is installed.
 */
public class CompanionVoicePlugin implements VoicechatPlugin {
    @Override
    public String getPluginId() {
        return "companion";
    }

    @Override
    public void registerEvents(EventRegistration registration) {
        VoiceBridge.pluginLoaded = true;
        registration.registerEvent(ClientSoundEvent.class, this::onMic);
    }

    private void onMic(ClientSoundEvent event) {
        if (!"voicechat".equals(Config.get().micSource)) return;
        boolean taken = VoiceBridge.onFrame(event.getRawAudio());
        // Keep your questions to Claude away from other players in voice chat.
        if (taken && Config.get().keepQuestionsPrivate && event.isCancellable()) {
            event.cancel();
        }
    }
}
