# CON — Creator of Masterpieces

<img src="assets/icon.png" width="96" alt="Кот CON / CON cat">

**[Русский](#русский) · [English](#english)**  
Mindustry 160.9 · Desktop / ПК · Java 17 · 0.7.1 · con

## Русский

CON превращает картинки и короткие анимации в схемы Mindustry. Выбери файл, посмотри, как он будет выглядеть на дисплеях или холстах, и сохрани результат прямо в игре.

[Скачать мод](https://github.com/vlad-rgh/CreatorOfMasterpieces/releases) · [Подробная инструкция](START_RU.txt) · [Что изменилось](RELEASE_NOTES.md) · [Примеры схем](tests/examples)

### Установка и первая схема

1. В разделе Releases скачай **CreatorOfMasterpieces.jar**. Если обновляешь мод, убери старую копию.
2. Импортируй JAR через «Модификации» и перезапусти Mindustry.
3. В главном меню или в «Схемах» нажми **Create a Masterpiece**. Нажми «Выбрать файл» и открой PNG или JPEG.
4. Для первой картинки выбери «Баланс» → «Большой логический дисплей» → «На один экран».
5. Нажми «Создать схему». Проверь цвета в предпросмотре и нажми «Сохранить».
6. На карте нажми **T**, построй всю схему и сними игру с паузы. Оставь дисплей в кадре, пока процессоры рисуют.

### Как выбрать режим

| Задача | С чего начать |
| --- | --- |
| Статичная картинка без процессоров | Холст или большой холст. Для плавных переходов попробуй диффузию ошибки. |
| Несколько обычных дисплеев | Включи учёт рамок, чтобы линии продолжались под тем же углом. |
| Бесшовное поле для игроков без CON | До 16×16 блоков. Оставь зазор до соседних бесшовных полей. |
| Обои в одиночной игре | Для 16∶9 попробуй 64×36, для квадрата — 64×64. Начни с «Баланса». |

**Если хотя бы одна сторона бесшовного поля больше 16 блоков, каждому зрителю нужна совместимая версия CON.** Без неё поле может остаться серым. Размеры свыше 32 блоков по любой стороне экспериментальные и предназначены для статичных картинок в одиночной игре.

В 0.7.1 процессоры таких полей стартуют с разными задержками. После прохода каждый ждёт 30 секунд. Чтобы обновить программы, пересоздай старую схему из картинки. Возможны пропуски и зависания при массовом сносе во время отрисовки.

### GIF и MP4

Для картинок, GIF и воспроизведения готовых схем FFmpeg не нужен. Для импорта MP4 в Windows x64 установи [CON FFmpeg Library](https://github.com/vlad-rgh/CON-FFmpeg-Library/releases) через «Модификации» и перезапусти игру.

Можно использовать и [системный FFmpeg](https://ffmpeg.org/download.html). Добавь папку с программой в `PATH` или положи файл в `C:/ffmpeg/ffmpeg.exe` на Windows. После изменения `PATH` перезапусти Steam и игру. Проверь импорт на [тестовом видео](tests/media/sample.mp4).

MP4 импортируется без звука. Пределы — 10 секунд, 128 МиБ, 12 кадров/с и 480 пикселей по длинной стороне.

### Процессоры и охлаждение

Если схеме не хватает места, увеличь группу пикселей или уменьши сетку. Для анимации можно включить «Меньше процессоров».

Для каждого гиперпроцессора, включая управляющий, резервируется соседняя клетка под охлаждение. В песочнице оставь включёнными источники криогена. В других режимах отключи их и подведи охлаждение самостоятельно. Другим процессорам мод источники не добавляет.

### Обратная связь

Сначала проверь [открытые обсуждения](https://github.com/vlad-rgh/CreatorOfMasterpieces/issues). Писать можно на русском и английском.

[Сообщить об ошибке](https://github.com/vlad-rgh/CreatorOfMasterpieces/issues/new?template=bug.md) · [Предложить идею](https://github.com/vlad-rgh/CreatorOfMasterpieces/issues/new?template=idea.md)

### Сборка и проверка

Установи JDK 17. В корне проекта выполни `gradlew.bat clean build` в командной строке Windows или `sh gradlew clean build` в Linux и macOS. Для локальной сборки с уже скачанной зависимостью положи [dependencies.jar версии 160.9](https://github.com/Anuken/Mindustry/releases/download/v160.9/dependencies.jar) в `libs/dependencies.jar`.

Сборка запускает проверки `verifyPreview`, `verifyExport` и `verifyGif`. Готовый мод появится в `build/libs/CreatorOfMasterpieces.jar`.

[Тестовые файлы](tests/media) · [Проверка вручную](tests/TESTS_RU.txt) · [Наверх](#русский)

---

## English

CON turns pictures and short animations into Mindustry schematics. Pick a file, preview it on displays or canvases, and save the result in the game.

[Download](https://github.com/vlad-rgh/CreatorOfMasterpieces/releases) · [Release notes](RELEASE_NOTES.md) · [Example schematics](tests/examples)

### Installation and first schematic

1. Download **CreatorOfMasterpieces.jar** from Releases. Remove the old copy when upgrading.
2. Import the JAR through Mods and restart Mindustry.
3. Open **Create a Masterpiece** from the main menu or Schematics. Choose a PNG or JPEG.
4. Start with Balanced → Large Logic Display → Fit to one screen.
5. Click Create schematic, check the preview colors and click Save.
6. Press **T** on a map, build the entire schematic and unpause. Keep the display in view while the processors draw.

### Choosing a mode

| Goal | Starting point |
| --- | --- |
| Still image without processors | Canvas or Large Canvas. Try error diffusion for gradients. |
| Multiple standard displays | Enable bezel compensation to keep lines aligned across screens. |
| Seamless field for players without CON | Stay within 16×16 blocks. Leave a gap between adjacent seamless fields. |
| Single-player wallpapers | Try 64×36 for widescreen or 64×64 for square images. Start with Balanced. |

**If either side of a seamless field exceeds 16 blocks, every viewer needs a compatible CON build.** Otherwise the field may stay gray. Sizes above 32 blocks on either axis are experimental and intended for single-player still images.

In 0.7.1 processors on these oversized fields start at staggered intervals. Each waits 30 seconds after a pass. Regenerate older schematics from the original image to update their programs. Missing pixels and stalls during mass demolition while drawing are possible.

### GIF and MP4

Pictures, GIFs and playback of saved schematics need no FFmpeg. For MP4 import on Windows x64, import [CON FFmpeg Library](https://github.com/vlad-rgh/CON-FFmpeg-Library/releases) through Mods and restart the game.

Alternatively, add [system FFmpeg](https://ffmpeg.org/download.html) to `PATH` or place the executable at `C:/ffmpeg/ffmpeg.exe` on Windows. Restart Steam and the game after changing `PATH`. Try the [sample video](tests/media/sample.mp4).

MP4 import is silent and limited to 10 seconds, 128 MiB, 12 fps and 480 pixels on the longer side.

### Processors and cooling

If a schematic runs out of space, increase the pixel group size or shrink the grid. For animations, try Fewer processors.

Each hyper processor, including the animation clock, gets an adjacent cooling tile. Leave cryofluid sources enabled in sandbox. Disable them and supply coolant manually elsewhere. Other processor types receive no sources.

### Feedback

Check [existing issues](https://github.com/vlad-rgh/CreatorOfMasterpieces/issues) first. English and Russian are welcome.

[Report a bug](https://github.com/vlad-rgh/CreatorOfMasterpieces/issues/new?template=bug.md) · [Suggest a feature](https://github.com/vlad-rgh/CreatorOfMasterpieces/issues/new?template=idea.md)

### Build and verification

Install JDK 17. From the project root run `gradlew.bat clean build` in Windows Command Prompt or `sh gradlew clean build` on Linux and macOS. To use a local dependency, place [dependencies.jar for 160.9](https://github.com/Anuken/Mindustry/releases/download/v160.9/dependencies.jar) in `libs/dependencies.jar`.

The build runs `verifyPreview`, `verifyExport` and `verifyGif`. Find the mod at `build/libs/CreatorOfMasterpieces.jar`.

[Test files](tests/media) · [Manual checks in Russian](tests/TESTS_RU.txt) · [Back to top](#english)
