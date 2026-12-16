# Known issues

Bugs found in Metro Reader, with their cause in the code and a suggested fix. Nothing here has been fixed yet.

All entries come from reading the code (reviewed 2026-12-16). None has been reproduced on a device unless it says "reported". Line numbers refer to the code at commit `e61a55d`.

Confidence labels:
- **Reported:** the user has seen it happen.
- **Confirmed in code:** the code clearly does this; it only needs a device check.
- **Likely:** depends on timing or framework behaviour; verify before fixing.

Main file: `feature/reader/src/main/java/com/metroreader/feature/reader/ReaderScreen.kt` (called `ReaderScreen.kt` below).

---

## 1. Sideways scrolling breaks, and lines scroll one at a time

**Reported.** After a few minutes of use, sideways scrolling stops working. It also works the wrong way: each line scrolls on its own instead of the whole page moving together.

**Applies to:** the source/code view with Soft Wrap off. Rendered Markdown is a separate path (see issue 13 in `IMPROVEMENTS.md`).

**Cause:**
- `CodeViewerBody` creates one `ScrollState` (`ReaderScreen.kt:1419`). It then adds a separate `.horizontalScroll(...)` with that same state to every line (`ReaderScreen.kt:1609`).
- Each line is its own scroll container. When a line is measured, it writes its own overflow width into the shared `maxValue`. Compose also clamps the current scroll value to that maximum. The scroll limit is therefore set by whichever line was measured last.
- Lines start out empty and load their text in the background (`ReaderScreen.kt:1452-1461`). Rows are also recreated as you scroll up or down. A blank or short line measured last sets the limit to 0 or close to it, and sideways scrolling stops. This is why it gets worse over time.
- Each line applies the shared value separately. Short lines stop at their own end while long lines keep moving, so the page doesn't move as one block.
- The left border and indent guides are drawn inside the scrolling area (`drawBehind`, `ReaderScreen.kt:1610`), so they scroll away with the text.

**Suggested fix (whole page scrolls as one unit):**
1. Remove `.horizontalScroll` from the per-line `Column`.
2. Keep one horizontal offset for the whole viewer, such as a single `ScrollState` or a `mutableFloatStateOf`.
3. Attach one horizontal gesture handler to the container around the `LazyColumn`, for example `Modifier.scrollable(orientation = Horizontal, state = rememberScrollableState { … })` with the default fling behaviour. Vertical drags still go to the `LazyColumn`, and Compose picks the axis that passes touch slop first, as in normal UIs.
4. In each row, let the text measure at unbounded width, clip the code area, and shift it with `graphicsLayer { translationX = -offset }`. All rows then move together without being remeasured. The gutter (line numbers, bookmark dot, fold icon) stays outside the shifted area, so it doesn't move.
5. Base the maximum offset on content that only grows, never on the last row measured:
   - Start with an estimate from the line index: the longest line's byte length, capped at `TextDocument.MAX_DISPLAY_LINE_CHARS` (5,000), times the character width. Record this maximum in `LineIndex.buildFromStream` so the file isn't scanned twice.
   - Raise the value when a measured row turns out wider, for example because of tab expansion. Never lower it while the file is open.
   - Reset the offset to 0 when a different file is opened. Optionally save it with the reading position.
6. Draw the left border outside the shifted area. Draw indent guides inside it so they stay lined up with the text.

**How to verify:** use a file with very long lines next to short or blank lines. Scroll sideways, then scroll far up and down and scroll sideways again. Check fast flings, and check that text selection and tapping an identifier still work.

---

## 2. The Pause button can't stop auto-scroll

**Confirmed in code.** When auto-scroll is running and touch lock is off:
- The whole screen has a touch listener that stops auto-scroll on any finger-down (`ReaderScreen.kt:768-780`). Pressing the Pause button therefore first sets `isAutoScrolling = false`.
- The button's `onClick` (`ReaderScreen.kt:1154-1159`) then runs `isAutoScrolling = !isAutoScrolling`. That turns auto-scroll back on, and it can also turn on touch lock if "auto-lock on auto-scroll" is enabled.

**Fix:** have the button set an explicit value (`isAutoScrolling = false` while it shows "Pause"). Alternatively, leave the bottom bar out of the "any touch pauses" listener.

---

## 3. Opening Settings from the reader loses your place

**Confirmed in code.** In `app/.../MainActivity.kt:265-304`, `SettingsScreen` replaces `ReaderScreen` in the same `when` block. `ReaderScreen` is disposed while Settings is open. Its current file, back stack, folds and search are all held in `remember`, so they are lost. When you come back, `ReaderScreen` starts again from `session.initialPath`, which is the first file opened in that session, not the file you were reading. `savedFilePath` is only updated in `openRoot` (`MainActivity.kt:140`).

The same thing happens when the activity is recreated. The manifest handles orientation and screen size, but not dark-mode switches (`uiMode`), font scale or locale.

**Fix:**
- Move reader navigation state (current path, back stack) into a `ViewModel`, or at least into `rememberSaveable`.
- Show Settings as an overlay or a navigation destination that keeps the reader in the back stack.
- Update `savedFilePath` whenever the reader changes files.

---

## 4. Opening a shared file while reading mixes up two projects

**Confirmed in code.** An "Open with"/Share intent that arrives while the reader is open calls `openRoot`, which replaces `activeSession` (`MainActivity.kt:141, 195-207`). `ReaderScreen` stays at the same position in the composition and isn't keyed by session. It therefore keeps the old `currentPath`, back stack and file list (`ReaderScreen.kt:181-182`) but is given the new `fs` and `root`. The result is "file not found" or the wrong file, and back entries that point into the other project.

**Fix:** wrap the reader in `key(session.root.rootId, session.initialPath) { ReaderScreen(...) }`, or move the state into a `ViewModel` keyed by session.

---

## 5. Switching files can crash because the old file is closed mid-read

**Likely.** When the file changes, the load effect closes the previous document straight away (`ReaderScreen.kt:282`). Other code may still be reading that document at that moment:
- per-row line loaders (`ReaderScreen.kt:1455-1461`), still active in the same frame;
- search (`performSearch`, `:730`) and identifier scans (`selectIdentifier`, `:706`), launched on `rememberCoroutineScope` and never cancelled;
- "Show full line" (`:999`).

`FileSeekableSource` and `PfdSeekableSource` throw `ClosedChannelException` after `close()`. Nothing catches it, so an exception inside `scope.launch` or a `LaunchedEffect` crashes the app. The easiest way to trigger it is a search in a large file followed by switching files before it finishes.

**Fix:**
- Keep search and scan `Job`s and cancel them when the file changes.
- Close the old document only after those jobs have finished (`job.cancelAndJoin()`).
- Wrap reads in `runCatching`, or make `TextDocument.readLine` return an empty line after close.

---

## 6. Old search results can jump the new file, and searches can arrive out of order

**Confirmed in code.**
- A search started on file A can finish after you switch to file B. Its `jumpToLine` (`ReaderScreen.kt:749`) then scrolls file B to a line taken from file A's results.
- Two quick searches run in parallel. Whichever finishes last overwrites `searchState`, even if it is the older one. The same applies to `selectIdentifier`.

**Fix:** keep one search `Job` and one identifier-scan `Job`. Cancel the previous one before starting a new one, and also cancel both when the file changes.

---

## 7. Pinch-to-zoom stops after one step

**Likely.** The pinch handler is `pointerInput(settings.fontSizeSp)` (`ReaderScreen.kt:960`). Every zoom step saves a new font size, which changes that key and restarts the gesture handler partway through the pinch. The restarted handler waits for a new finger-down, which never comes, so the rest of the pinch is ignored. Each event also writes to DataStore.

**Fix:** use `pointerInput(Unit)` and read the font size through `rememberUpdatedState`. Track the scale locally during the pinch and save it once when the gesture ends, or throttle the saves.

---

## 8. Rendered Markdown doesn't keep its reading position

**Confirmed in code.**
- Saving and restoring the position, back-stack entries, toolbar hiding and line jumps all use the source view's `listState` (`ReaderScreen.kt:468-502, 515-520`).
- Rendered Markdown uses a separate `mdListState` (`:221`), and its position is never saved.
- `mdListState` is created once per reader, so it isn't reset between files. The scroll position from one Markdown file carries over to the next.
- Search, outline and bookmark jumps scroll the hidden source view, not what's on screen.

**Fix:** reset `mdListState` per file with `remember(currentPath)`. Save and restore its position separately, keyed by block index. Map line jumps to the block that contains the line; the parser would need to record a source line for each block.

---

## 9. The project archive is never closed

**Confirmed in code.** `ZipFs` implements `close()` (`core/vfs/.../ZipFs.kt:63`). `MainActivity` never calls it when the session ends or is replaced, so every opened archive leaks a file handle.

**Fix:** close `session.fs` when `activeSession` changes or becomes `null`, for example with a `DisposableEffect(session)`.

---

## Repository context

- Kotlin Android app using Jetpack Compose (BOM `2024.11.00`). Gradle modules: `app`, `core:{vfs,text,highlight,outline,design}`, `data`, `feature:{library,tree,reader,handsfree,markdown}`.
- `app/MainActivity.kt` handles the library, reader, settings, incoming files and opening projects.
- `data` stores project roots, reading history, bookmarks, repo downloads and settings (Room + DataStore).
- Unit tests exist in several modules. There is one Android UI test in `app`.
