# CON — Creator of Masterpieces

<img src="assets/icon.png" width="96" alt="CON cat">

Create Mindustry schematics from PNG, JPEG, GIF and short MP4 files. Desktop, Mindustry 160.9, Java 17. English and Russian UI. Author **con**.

[Инструкция на русском](START_RU.txt) · [Test files](tests/media)

## Feedback · Обратная связь

[Report a bug · Сообщить об ошибке](https://github.com/vlad-rgh/CreatorOfMasterpieces/issues/new?template=bug.md) · [Suggest a feature · Предложить идею](https://github.com/vlad-rgh/CreatorOfMasterpieces/issues/new?template=idea.md)

Please check [existing issues](https://github.com/vlad-rgh/CreatorOfMasterpieces/issues) first. English and Russian are welcome.

## First schematic

1. Download CreatorOfMasterpieces.jar from [Releases](https://github.com/vlad-rgh/CreatorOfMasterpieces/releases). Import it in Mods and restart Mindustry. Keep one copy installed.
2. Open **Create a Masterpiece** from the main menu or Schematics.
3. Choose an image. Start with Balanced, Large Logic Display and Fit to one screen.
4. Create the schematic, check the preview and save. Open Schematics on a map and build all blocks. Unpause to run the processors.

PNG, JPEG, GIF and playback of existing schematics require no FFmpeg. For MP4 on Windows x64, import [CON FFmpeg Library](https://github.com/vlad-rgh/CON-FFmpeg-Library) and restart. Alternatively, install [FFmpeg](https://ffmpeg.org/download.html) in PATH or put ffmpeg.exe in C:/ffmpeg/ on Windows. Restart Steam and the game after changing PATH. Video import is limited to 10 seconds, 128 MiB, 12 fps and 480 pixels on the longer side. No audio.

## Hyper processors

In 0.4.4 each hyper processor gets a dedicated adjacent cooling tile, including the animation clock. Cryofluid sources are enabled by default for hyper processors. Use them in sandbox. Disable them and supply coolant manually elsewhere. Other processor types do not receive sources. More space may be needed around the displays.

## Build

Use JDK 17 and run `gradlew.bat clean build` on Windows or `sh gradlew clean build` on Linux and macOS. The output is `build/libs/CreatorOfMasterpieces.jar`. The build runs verifyPreview, verifyExport and verifyGif. For a local dependency place the [160.9 dependencies JAR](https://github.com/Anuken/Mindustry/releases/download/v160.9/dependencies.jar) in libs/dependencies.jar.
