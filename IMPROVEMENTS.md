# Risks and improvements

Weaker behaviour, performance risks and design improvements found by reading the code (reviewed 2026-12-16). None of these are confirmed crashes or data loss; those are in `KNOWN_ISSUES.md`. Nothing has been reproduced on a device.

`ReaderScreen.kt` means `feature/reader/src/main/java/com/metroreader/feature/reader/ReaderScreen.kt`.

The earlier notes (`POTENTIAL_PROBLEMS.md`) were checked against the code. Each entry kept from them is marked **(checked)**, and corrections are noted.

---

## Scrolling and navigation

### 1. Volume paging miscounts with wrapped or tall lines (checked)
- Paging counts the logical lines currently on screen, with a minimum of 5 (`ReaderScreen.kt:638`), instead of measuring viewport height.
- `PAGE` steps `visibleCount - 2` lines and lands with offset 0 (`:649`). If one wrapped line fills the screen, it is still counted as 5 lines, so a page press skips about 3 lines including the rest of the tall one.
- Rendered Markdown always scrolls 85% of the viewport (`:634-636`) and ignores the chosen paging unit.

**Better:** page by pixels in both views, `scrollBy(viewportHeight - overlap)`, where the overlap is one or two line heights. In "Lines" mode, use `lines × measured line height`.

### 2. Content jumps while lines load (checked)
Rows start empty and load their text in the background (`ReaderScreen.kt:1452-1461`). With Soft Wrap on, a row gets taller once its text arrives, which pushes visible content down. Restoring a position by pixel offset can also land in the wrong place for the same reason.

**Better:** read the visible window plus a margin in one batch before showing it, or keep a small line cache shared by all rows. One batched read is also much cheaper than one coroutine and one `readAt` per row.

### 3. Minimap precision (checked)
- It maps tap and drag height straight to raw line numbers (`ReaderScreen.kt:1710-1718`). It ignores wrapped-line height and folds, and its markers also ignore folds.
- A jump into a folded region goes to the next visible line. If there is none, `jumpToLine` falls back to visible index 0, the top of the file (`:533`).
- Every drag event calls `jumpToLine`, which starts a new `animateScrollToItem`. Many animations start and cancel each other, so scrubbing feels jerky.
- The 14 dp strip sits on top of the code and covers the end of each line.

**Better:** while dragging, use `scrollToItem` (no animation) and keep the animation for single taps. Map positions onto `visibleLineIndices`, not raw lines. Reserve the strip's width as end padding.

### 4. Auto-scroll speed doesn't match the setting (checked, with detail added)
- Speed uses a nominal line height `fontSizeSp × lineHeightMultiplier` in sp (`ReaderScreen.kt:564`). The code view renders its text at `fontSizeSp / fontScale` (`:1421`).
- With system font scale 1.3, auto-scroll therefore runs about 30% faster than the lines-per-minute setting.
- Wrapped lines and Markdown blocks are not taken into account at all.

**Better:** measure the real line height once with `TextMeasurer` or the first row's layout, using the same `TextStyle` as the code view.

### 5. Toolbar auto-hide is rough (checked)
- Direction is worked out from `(indexDelta × 1000) + offsetDelta` with a ±120 px threshold (`ReaderScreen.kt:496`). Slow scrolling inside one tall item may never pass the threshold. Crossing an item boundary counts as 1,000 px, so the bar toggles abruptly.
- Rendered Markdown scrolling isn't tracked.
- `lastScrollIdx`/`lastScrollOffset` aren't reset when the file changes.
- Hiding the bar also changes the content height, which shifts the text.

**Better:** use a `NestedScrollConnection` on the reader container. It receives real pixel deltas from both lists. Draw the bar as an overlay so hiding it doesn't relayout the text.

### 6. Volume-down waits 260 ms (checked)
- A single volume-down press waits 260 ms (`DOUBLE_PRESS_WINDOW_MS`) in case it is a double press, which starts auto-scroll.
- Pressing volume-up within that window cancels the pending page-down and pages up instead (`VolumeKeyController.kt:135-137`).
- The delayed action runs on a background executor thread and writes `lastVolDownTapMs` without synchronization. This is a small data race.

**Better:** run the delayed action on the main thread with a `Handler`. Optionally add a setting to turn off double-press so paging responds instantly.

### 7. Volume commands can be dropped while the listener restarts
The volume listener is a `LaunchedEffect` keyed on `settings`, `readyFile` and `visibleLineIndices` (`ReaderScreen.kt:595`). It restarts on every settings change, including speed changes made by the volume keys themselves, and on every fold toggle. `MutableSharedFlow` has no replay, so a key press that arrives during the restart gap is lost.

**Better:** collect once with `LaunchedEffect(Unit)` and read current values through `rememberUpdatedState`.

### 8. Top-bar Back and system Back behave differently
System Back stops auto-scroll (`ReaderScreen.kt:543`). The top-bar back arrow (`:801-808`) doesn't. Both should use the same function.

---

## Large files and performance

### 9. Very large files (checked)
- `visibleLineIndices` builds a `List<Int>` of every line (`ReaderScreen.kt:452`). Every number is boxed, so a few million lines in "huge" mode take tens to hundreds of MB.
- Opening a file always scans the whole thing to build the line index (`LineIndex.buildFromStream`).
- When the SAF file descriptor has no size, the whole file is copied to a temp file first (`SafFolderFs.kt:99-105`).

**Better:**
- When nothing is folded, pass `count = lineCount` to `LazyColumn` and map item index to line lazily. Build a mapping table only while folds exist, as an `IntArray`.
- Build the index in chunks and show the first screen before indexing finishes.

### 10. The same file is read up to three times on open
For a Markdown file under 2 MB, `ReaderScreen.kt:290-303` reads it three times: 30 sample lines, the full text for Markdown, then the full text again for the outline. Each read goes line by line with a separate `readAt`.

**Better:** read the file once into one `String`, split it into lines once, and use the same lines for language detection, outline, folds, Markdown and highlighting.

### 11. Highlighting wastes memory
The background lexer allocates `lineStates` of `lineCount + 1` (`ReaderScreen.kt:363`), fills it and never reads it. Either remove it or use it to re-lex from a saved state after edits or language changes.

### 12. Markdown is parsed on the main thread
`MarkdownParser.parse` runs inside `remember` during composition (`feature/markdown/.../MarkdownView.kt:88`). A large Markdown file freezes the UI while it is parsed.

**Better:** parse on `Dispatchers.Default` with `produceState` and show a spinner meanwhile.

### 13. Markdown code blocks lose their sideways position
Each code block and table has its own `rememberScrollState()` inside a lazy item (`MarkdownView.kt:229, 333`). This per-block design is correct and doesn't have issue 1's bug. The position resets to 0 when the block scrolls off screen and comes back. If that matters, use `rememberSaveable` or a state map keyed by block index.

### 14. Search and identifier scans
- In-file search reads every line with no progress indicator and can't be cancelled (`ReaderScreen.kt:737`). See `KNOWN_ISSUES.md` issue 6 for the ordering bug.
- Identifier scans stop at 25,000 lines without saying so (`:709`). Matches after that line are missing from the counter and the minimap.
- With "whole word" on, a query that starts or ends with a symbol (for example `foo(`) never matches. `\b` requires a word character next to the boundary.

**Better:** run scans as cancellable jobs that report progress and use lines that are already loaded. Show "limited to first N lines" when a scan hits the cap. Use `(?<!\w)` and `(?!\w)` instead of `\b`.

---

## Rendering details

### 15. Indent guides are misaligned
- Guide spacing uses `settings.fontSizeSp × 0.6` (`ReaderScreen.kt:1604`). The text is drawn at `fontSizeSp / fontScale` with extra `letterSpacing` (`:1421-1426`), so the guides drift whenever font scale ≠ 1 or letter spacing ≠ 0.
- `drawBehind` comes before `.padding(start = 6.dp)` in the modifier chain, so every guide is drawn 6 dp to the left of its column.

**Better:** measure the width of one character with `TextMeasurer` and the exact code `TextStyle`, then draw the guides inside the padded area.

### 16. The gutter doesn't scale
The gutter width is fixed at `digits × 9 + 22` dp (`ReaderScreen.kt:1415`). Line numbers use `fontSizeSp - 2` without the font-scale correction the code uses. With a large font or high system font scale, numbers are clipped.

**Better:** measure the widest line number with `TextMeasurer`.

### 17. Selection includes line numbers
The whole list is inside `SelectionContainer` (`ReaderScreen.kt:1442`), and the gutter text is part of it, so copying across lines also copies line numbers. Selection in Compose also breaks when selected rows scroll off screen and are disposed. Long-pressing the gutter for a bookmark competes with starting a selection.

**Better:** exclude the gutter with `DisableSelection`. Longer term, consider a custom selection or a "copy lines" action based on line numbers.

### 18. Very long lines can end in a broken character
`TextDocument.readLine` reads up to `5,000 × 4` bytes and decodes them (`core/text/.../TextDocument.kt:77-80`). If the cut falls in the middle of a multi-byte UTF-8 character, the shown line ends with a replacement character. The KDoc on `LineIndex.lineByteRange` also says the range excludes the newline, but it includes it; `readLine` strips the newline afterwards.

---

## Architecture

### 19. `ReaderScreen` holds too much state
`ReaderScreen` is a 1,200-line composable that holds all reader state in `remember`. Several bugs in `KNOWN_ISSUES.md` (3, 4, 5, 6) come from this: state is lost on recomposition or disposal, and coroutines aren't tied to the file they belong to.

**Better:** a `ReaderViewModel` per session that owns:
- the current document and its lifetime (opening, closing, cancelling readers);
- the back stack and positions for both views;
- search and identifier jobs;
- a line cache.

The composable would only render state and send events. This also makes the logic unit-testable.
