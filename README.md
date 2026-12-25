# Mono IDE

Native Android Python IDE starter using Kotlin, Jetpack Compose, and Chaquopy.

## Included
- Dark charcoal reference-inspired layout.
- Hamburger and red-marked bottom icon dock omitted.
- Preview card and draggable bottom Editor / Console tabs.
- Embedded local Python execution and console output.
- Syntax coloring for common Python tokens (regex-based).
- Cursor-aware completion suggestions for Python keywords, built-ins, and locally declared functions/classes/variables/imports.
- Python editor typing assistance: indentation continuation on Enter and paired brackets/quotes.
- Undo / redo snapshot history (up to 100 states).
- Open and Save As through Android's Storage Access Framework document picker.
- GitHub Actions workflow builds a debug APK and uploads it as an artifact.

## Build
Open in Android Studio with JDK 17 and Android SDK 36. Sync Gradle and run the `app` configuration.

## CI
Push to `main` or `master`, open a pull request, or manually run the Android CI workflow. Download `mono-ide-debug-apk` from the workflow artifacts.

## Known starter limitations
Completion uses cursor-aware local symbol scanning and Python keyword/builtin lists; it is not a full language server or type-aware completion engine. Syntax highlighting is regex-based. Undo is snapshot-based. Preview currently displays the first lines of program output; it does not render arbitrary Python GUI frameworks. A stop/interrupt control and persistent multi-file project explorer are not implemented yet.
