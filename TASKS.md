# Task log

This file records tasks discussed for Metro Reader. Each task will include the relevant code findings and any open questions; entries are not implementation commitments beyond what was discussed.

## Tasks

### Sideways scrolling stops working after app use; scroll the whole code page instead of single lines

- **Reported behavior:** Sideways scrolling stops working after a few minutes of using the app. The user also dislikes that individual lines scroll on their own.
- **Desired behavior:** The entire code page scrolls sideways as one unit, as in ordinary UIs. All visible lines move together, and the line-number gutter stays fixed.
- **Status:** Cause found by code inspection; redesign pending. No device reproduction has been done.
- **Cause (source view, Soft Wrap off):** In `CodeViewerBody` (`feature/reader/src/main/java/com/metroreader/feature/reader/ReaderScreen.kt`), one `ScrollState` is shared by a `.horizontalScroll(...)` on every line. Each line writes its own overflow width into the shared maximum when it is measured, so the last measured line sets the limit. Lines start empty and load asynchronously, and rows are recreated during vertical scrolling. The limit can therefore drop to 0 and sideways scrolling stops.
- **Planned change:** Replace per-line scrolling with one horizontal scroll container around the whole line list.
  - Keep the gutter (line numbers, bookmarks, fold icons) outside the scrolling area so it stays fixed.
  - Give the scrolling content a width derived from the longest line (for example, longest line length times character width) so the scroll limit is stable.
  - Move the left border and indent guides so they do not scroll away with the text.
  - Check that `SelectionContainer`, tap-on-identifier, and fast vertical scrolling still work.
  - Keep Soft Wrap on unchanged; it needs no horizontal scrolling.
- **Open points:** The longest line is not known without scanning the file, and very large files are only loaded partially. Decide whether to use the longest loaded line, a cap, or an index-time maximum. Rendered Markdown code blocks and tables keep their own scrolling.

## Initial repository context

- Kotlin Android application using Jetpack Compose, organized into Gradle modules in `settings.gradle.kts`.
- `app` coordinates the library, reader, settings, incoming files, and project opening in `MainActivity.kt`.
- `data` handles project roots, reading history, bookmarks, repository downloads, and settings, using Room and DataStore.
- `core` contains virtual filesystems, text processing, syntax highlighting, outline extraction, and shared design.
- `feature` contains library, file tree, reader, hands-free controls, and Markdown rendering.
- Unit tests exist across several modules, with an Android UI regression test in `app`.
