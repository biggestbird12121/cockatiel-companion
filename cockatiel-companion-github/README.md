# Cockatiel Companion (Fabric 26.3) - cloud build

This is a complete project. GitHub can build the .jar for you, so you don't install Java or Gradle.

## Build the jar on GitHub
1. Make a free account at github.com.
2. Click "+" (top right) > New repository. Name it `cockatiel-companion`. Leave everything else as it is
   (do NOT tick "Add a README"). Click Create repository.
3. On the empty repository page click the "uploading an existing file" link.
4. Open this folder, select EVERYTHING inside it (Ctrl+A), and drag it into the browser page.
   Check that the `.github` folder is in the upload list. Click "Commit changes".
5. Click the "Actions" tab. A run called "build" starts by itself. Wait a few minutes.
   Green tick = it worked. Red cross = tell Claude (see below).
6. Click the finished run, scroll down to "Artifacts", and download `Artifacts`. Unzip it.
   You want `companion-1.0.0.jar` (NOT the one ending in -sources).

## If the build fails (red cross)
Click the failed run > the "build" step, and copy the red error lines. Paste them to Claude and it
will tell you which files to change. Re-upload the changed files (Add file > Upload files) and it
rebuilds. Likely trouble spots: the Simple Voice Chat API line in build.gradle (try changing
`2.6.+` to `2.6.0`), the Vosk lines, and the 3D drawing code in CompanionRenderer.java.

## Put it in Minecraft (OneClient)
1. Put the jar in your 26.3 instance's `mods` folder. Also install Fabric API and Simple Voice Chat for 26.3.
2. Launch once, close, then open `config/companion.json` in that instance and paste your Anthropic
   API key (console.anthropic.com). Never share that file.
3. Download vosk-model-small-en-us from https://alphacephei.com/vosk/models, unzip it, and put its
   contents in `config/companion/model/` in that instance.
4. In game: hold H and talk (use voice chat voice activation), J stops him.
5. Texture packs go in the instance's `resourcepacks` folder (keep them zipped).
