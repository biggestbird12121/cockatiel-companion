# Cockatiel Companion v2.1 (Fabric, Minecraft 26.3, client-side, Simple Voice Chat)

A 3D pied cockatiel that floats beside you. Hold **H**, talk, release. Claude answers in chat and out
loud while he reacts. **J** stops him mid-sentence. Client-only: servers and other players see nothing.

**STATUS: UNTESTED.** Written without being able to compile against Minecraft. Uses Mojang names
(26.x is unobfuscated), Java 25, and the 26.x "submit" renderer. Expect a few compile errors (step 6).

## Setup
1. Install JDK 25.
2. Go to https://fabricmc.net/develop, pick Minecraft 26.3, name the mod `companion`
   (package `com.example.companion`), and UNTICK "split client and common sources" if offered.
3. In the template, delete the example mod classes/mixins. Copy this project's `src/main` over the
   template's `src/main` (replace fabric.mod.json too).
4. In build.gradle, inside `dependencies { ... }`, add (no mappings line is needed on 26.x):

       implementation("com.alphacephei:vosk:0.3.45") { exclude group: "net.java.dev.jna" }
       include("com.alphacephei:vosk:0.3.45") { transitive = false }

   For the Simple Voice Chat hook, also add a repository and a compile-only dependency
   (check https://modrepo.de/minecraft/voicechat/api/getting_started for the current API version;
   I believe it is 2.6.0):

       repositories { maven { url = "https://maven.maxhenkel.de/repository/public" } }
       dependencies { compileOnly "de.maxhenkel.voicechat:voicechat-api:2.6.0" }

   If that artifact can't be found, the Modrinth maven also works:
   `exclusiveContent { forRepository { maven { url = "https://api.modrinth.com/maven" } }
   filter { includeGroup "maven.modrinth" } }` plus
   `compileOnly "maven.modrinth:simple-voice-chat:fabric-2.6.27+26.3"`.

   Keep the template's own Loom/Loader/Fabric API versions. Mods I saw on 26.3 used Loom 1.19.x,
   Loader 0.20.x, Fabric API 0.166.x and Gradle 9.9, but the Develop site is the source of truth.
5. Run `./gradlew build`. The jar is in `build/libs/` (use the one without `-sources`).
6. If it fails to compile, paste the errors into Claude Code / Cursor with:
   > Fix this Fabric mod so it compiles on Minecraft 26.3 (Mojang names, Java 25, Fabric API 26.3).
   > Keep behaviour the same. Likely trouble spots: LevelRenderEvents.COLLECT_SUBMITS and
   > submitCustomGeometry in CompanionRenderer, RenderTypes.entityCutoutNoCull, PoseStack.Pose.set,
   > KeyMapping.Category, and the Vosk jar-in-jar. Only change what the errors require.
   > Errors: ...

## Before first launch
- Install Fabric Loader and Fabric API for 26.3, put the jar in `mods/`.
- Launch once so `config/companion.json` is created, close the game, paste your Anthropic API key
  into `apiKey`. NEVER share the jar or that file with the key in it.
- Download the small English model from https://alphacephei.com/vosk/models (vosk-model-small-en-us),
  unzip it and put its contents in `config/companion/model/`.
- Web search must be enabled for your key in the Anthropic console, or set `"webSearch": false`.

## Simple Voice Chat (mic sharing)
- Install Simple Voice Chat 2.6.x for 26.3 (you already have it on DonutSMP). Mic source is set by
  `"micSource": "voicechat"` in config/companion.json (default). Use `"java"` to open the mic yourself.
- Voice chat only produces audio while it is transmitting. Easiest: set voice chat to **voice
  activation**, then hold **H** and speak. If you use push-to-talk, hold your voice chat PTT key too.
- While H is held, `"keepQuestionsPrivate": true` stops your questions being sent to other players.
  I couldn't confirm that voice chat lets plugins cancel mic frames, so test this with a friend
  before trusting it: if they can hear you ask Claude, mute voice chat and use `"micSource": "java"`.
- Voice chat's own menu key is V, which is why this mod uses H (talk) and J (stop).
- If voice chat isn't installed, the mod silently falls back to opening the mic itself.

## Animations
Idle: bobbing, breathing, tail sway, looking around, blinking, and an occasional feather shake.
Flying (when you move): big wing flaps, leaning forward, feet tucked, crest swept back.
Listening: head tilt, crest up, wings out. Thinking: looking side to side, crest pulsing.
Speaking: beak opens in rhythm, head nods, crest bounces, plus a wing flourish when the answer arrives.

## Notes
- Position and size: `companionSize`, `companionForward`, `companionRight`, `companionUp`,
  `showCompanion` in config/companion.json.
- Changed from v1: the `/ask` command and the on-screen text label were removed (their 26.x names
  were unconfirmed). Chat messages show what he heard and what Claude said.
- Mic is only recorded while V is held. `"tts": "off"` turns the voice off.
- DonutSMP: this only sends chat text you ask for. Don't use it to automate gameplay, and check the
  server rules before relying on it.

## Texture packs (colour variants)
Five resource packs are included separately: Pied (default look), NormalGrey, Lutino, Whiteface, Cinnamon.
Put one zip in `.minecraft/resourcepacks/`, then Options > Resource Packs and enable it. They override
`assets/companion/textures/entity/companion.png` (and `companion_blink.png`), so you can also edit those
two files yourself. pack.mcmeta uses min_format 97 for 26.3; if the game says a pack is incompatible,
change the numbers to what your version expects.
