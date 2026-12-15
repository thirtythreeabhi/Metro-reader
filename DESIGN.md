# Metro Reader — Design Document

A **read-only, offline code viewer for Android**, built for reading source code on a moving metro train with one hand and as few touches as possible.

---

## 1. Problem

* Reading code on a phone during a commute currently means juggling a file manager, an archive app and an editor app.
* Editor apps are built for *writing*. A stray tap focuses the text area and the **keyboard pops up**, covering half the code and scrolling the view away from where you were reading.
* On a crowded train you hold the phone in one hand and often can't (or don't want to) touch the screen at all. Every accidental touch is a scroll jump, a selection or a keyboard.
* Code usually arrives as a **GitHub "Download ZIP"** file or a folder in Downloads, and has to be extracted before an editor can open it.

## 2. Goals & Non-Goals

### Goals
1. **Open anything GitHub gives you:** a folder, a single file, or a `.zip` / `.tar.gz` archive opened **directly without extracting**.
2. **Never show a keyboard** unless the user explicitly taps a search button.
3. **Read without touching the screen:** volume-key paging, auto-scroll and a touch lock.
4. **Comfortable code reading on a narrow screen:** syntax highlighting, soft wrap with hanging indents, adjustable font, and dark and light themes.
5. **Pick up where you left off:** remembered position per file, recent files and bookmarks.
6. **Fully offline:** no network permission at all.

### Non-Goals (v1)
* Editing, saving or creating files.
* Git operations (clone, log, blame, diff).
* Language servers, go-to-definition across files, compiling or running code.
* Cloud storage integrations beyond what Android's system file picker already provides.

---

## 3. Core Principles

* **Read-only by construction:** The UI contains **no editable text fields** in reading mode. Code is rendered as non-focusable text, so no tap can summon the IME. The only text input in the app is inside explicitly opened search sheets, and it closes the keyboard as soon as results show.
* **Zero-touch first:** Every reading action has a hardware or no-touch path (volume keys, auto-scroll). Touch is a convenience, not a requirement.
* **Bottom-reachable:** All controls live in the bottom 30% of the screen, for one-thumb use.
* **Instant:** Cold start to the last-read file in **< 700ms**. Opening a 5,000-line file shows the first screen in **< 150ms**.
* **Private:** No `INTERNET` permission, no analytics and no crash upload. Files are only read through permissions the user grants.

---

## 4. Opening Code

### Sources
| Source | Mechanism | Notes |
| :--- | :--- | :--- |
| Folder | `ACTION_OPEN_DOCUMENT_TREE` (Storage Access Framework) | Persist access with `takePersistableUriPermission` so the folder reappears in Library after a restart. |
| Single file | `ACTION_OPEN_DOCUMENT` | Any MIME type; content sniffing decides how to show it. |
| `.zip` archive | `ACTION_OPEN_DOCUMENT` filtered to `application/zip` | Browsed **in place**. See below. |
| `.tar.gz` / `.tgz` | Same | Indexed once by streaming through it, then cached. See below. |
| "Open with" / share | `ACTION_VIEW` / `ACTION_SEND` intent filters for text, source MIME types, zip and tar.gz | So a download notification or the browser can hand the archive straight to Metro Reader. |

### Archives without extracting
* GitHub ZIPs wrap everything in one top-level folder (`repo-main/`). The app **auto-collapses** that single root, so the tree starts at the real project root.
* **ZIP:** Open the URI as a `ParcelFileDescriptor` and wrap its `FileChannel` as a `SeekableByteChannel` for a random-access ZIP reader (e.g. Apache Commons Compress `ZipFile`). Only the central directory is read up front, and individual entries are decompressed when opened. No temp copy is needed for local files.
* **Fallback:** If the provider can't seek (some cloud providers), the archive is copied once to app cache, with a progress bar, and evicted with LRU at a `500MB` cache cap.
* **tar.gz:** It has no index, so the app makes one streaming pass that records entry offsets in the decompressed stream and caches small text entries (≤ 256KB each, ≤ 50MB total) on disk. Larger entries are re-streamed when opened.
* **Safety:** Paths are normalized and `../` entries rejected (zip-slip). Archives over `20,000` entries or `2GB` uncompressed ask for confirmation. Nested archives are shown as files, not auto-opened.

### Library (home screen)
* A list of opened roots (folders and archives) with the project name, source type, size and "last read: `path/to/file.kt`".
* Each root has a **Resume** button that reopens the last file at the last position. Long-press removes the root, which releases its persisted URI permission.

---

## 5. Navigating a Project

* **File tree:** Collapsible tree in a bottom-anchored sheet (half or full height), with file-type icons, folders first and natural sort order.
  * The tree hides `.git/`, `node_modules/`, `build/`, `dist/`, `.gradle/`, `__pycache__/`, `target/` and `vendor/` by default, with a visible toggle to show them.
  * It respects the project's `.gitignore` when one is present (basic glob semantics).
* **README first:** When a root is opened, the app shows the root `README.md` rendered (see §7) if one exists.
* **Quick switcher (no keyboard):** Shows recent files in this project, sibling files of the current file, and files with the same name stem. For example, `Foo.kt` ↔ `FooTest.kt`, or `.h` ↔ `.cpp`.
* **Fuzzy file finder (keyboard, explicit):** A search icon opens a sheet with a text field for fuzzy path matching. This is one of only two places a keyboard can appear.
* **Breadcrumb bar:** Tapping a path segment jumps to that folder in the tree.
* **Back stack:** System back returns to the previous file *and* its scroll position, like a browser.

---

## 6. The Code View

### Rendering
* Each line is an item in a virtualized `LazyColumn`, so only visible lines are composed. Every line is a non-editable `Text` with an `AnnotatedString` holding its highlight spans.
* A **gutter** shows line numbers, which can be toggled, and highlights the current reading position.
* **Soft wrap is on by default**, with a hanging indent so wrapped continuations stay visually under the code, not under the gutter.
  * Optional "no-wrap" mode scrolls horizontally, with a sticky gutter.
  * Rotating to landscape keeps the reading position.
* **Indent guides** are drawn as faint vertical lines per indent level. They help a lot with deeply nested code on a narrow screen.
* **Font:** JetBrains Mono, with a size range of `10–22sp` set by pinch or a +/- control. Line height and letter spacing are adjustable, and size is stored globally.
* **Whitespace:** Tabs render at a configurable width (default 4). Trailing whitespace and mixed indentation can be shown optionally.

### Syntax highlighting
* **v1: built-in lightweight lexers** for the top ~20 languages:
  * Kotlin, Java, JavaScript/TypeScript, Python, Go, Rust, C/C++, C#, Swift, Ruby, PHP, Shell, HTML, CSS, JSON, YAML, TOML, XML, SQL and Markdown.
  * Token classes are keyword, type, string, comment, number, annotation and operator.
  * Each lexer carries **per-line state** (inside a block comment or multi-line string), so lines can be highlighted lazily and independently once their entry state is known.
* **Background pass:** Lines are first shown plain, then highlighted on a background thread from the top, and the visible window is prioritized. A full pass on a 10k-line file should finish in < 300ms on a mid-range phone.
* **v2 option:** TextMate grammars (VS Code-compatible) for much broader language coverage, at the cost of app size and speed.
* **Language detection:** By file extension, then shebang, then a few content heuristics. The detected language is shown in the bottom bar, and a tap overrides it for the session.

### Large and unusual files
* **Size tiers:**
  * Files over `2MB` open in **plain mode** (no highlighting, simpler layout) with a banner.
  * Files over `20MB` stream lines in pages.
* **Minified files:** Lines over `5,000` characters (minified JS, lockfiles) are truncated with a "show full line" affordance.
* **Binary files:** Detected by NUL bytes or invalid UTF-8 density. Images (`png`, `jpg`, `gif`, `webp`, `svg`) show in a basic image viewer; other binaries show size and type only.
* **Encoding:** UTF-8 by default, with BOM detection for UTF-16. Latin-1 is the fallback when decoding fails.

### Reading aids (all touch-light, no keyboard)
* **Tap an identifier** to highlight every occurrence in the file. Small up/down arrows then jump between occurrences, and the volume keys can be switched to do the same.
* **Outline:** A symbol list of classes, functions and headings, built from the lexer plus simple per-language rules. It opens as a bottom sheet, and tapping a symbol jumps to it.
* **Fold regions** by brace or indentation, toggled from the gutter. *Fold all to signatures* gives a quick skim of a file.
* **Minimap scrollbar:** A thin right-edge scrollbar showing outline marks and occurrence marks. Dragging it is the fastest way through long files.
* **Long-press to select and copy.** Selection is read-only text selection and cannot trigger the IME.

---

## 7. Markdown & Docs

* `.md` files open **rendered** by default, with a toggle to view the source.
* Rendering covers headings, lists, tables, code blocks highlighted by the same lexers, images from the same archive or folder, and task lists.
* Relative links between files in the project open inside the app. External links show the URL and offer to copy it; nothing opens the browser by accident.

---

## 8. Hands-Free Reading

The headline feature: reading while holding the phone **without touching the screen**.

### Volume-key paging
* **Volume Down = next page, Volume Up = previous page** (configurable: page, half page or N lines, and the direction can be inverted).
* A page scroll keeps **2 lines of overlap**, so your eye has an anchor.
* The keys only work while a file is open and the app is in the foreground. Everywhere else, system volume behaves normally.
* **Long-press Volume Down** jumps to the next outline symbol, and long-press Volume Up to the previous one. This is configurable.

### Auto-scroll
* Starts from the bottom bar or with a **double-press of Volume Down**. Speed is measured in lines per minute (`20–400`), and the volume keys adjust it by ±10% while it runs.
* **Smooth pixel scrolling** at a constant velocity, not line jumps, so the eye can track it.
* It pauses automatically at the end of the file, when the screen turns off and on any touch. A double-press of Volume Down, or a tap on the play button, resumes it.

### Touch lock
* **Touch lock** makes the screen ignore *all* touches: palms, thumbs resting on the edge, a pocket or a jostling crowd. Only volume keys and auto-scroll keep working.
* It is enabled from the bottom bar, or automatically when auto-scroll starts (optional).
* **Unlock:** Press both volume keys together, or long-press a small lock badge in the corner for `1.5s`. Accidental unlocks need a deliberate action.
* A subtle top-edge indicator shows when touch lock is on, so a "frozen" screen isn't confusing.

### Screen & comfort
* **Keep screen on** while a file is open. It can be limited to "only while auto-scrolling" to save battery.
* An optional **reading ruler** is a faint band that highlights the current line during auto-scroll or after a page turn.
* **Orientation lock** toggle in the bottom bar, so the screen doesn't flip when you shift your grip.

---

## 9. Layout & Visual Design

### Screen zones (reading view)
1. **Top (minimal, auto-hides while scrolling):** Breadcrumb path and file name.
2. **Code (≈ 85%):** Full-bleed code view, gutter and minimap scrollbar.
3. **Bottom bar (thumb zone):** Tree, Outline, Quick switcher, Auto-scroll ▶, Touch lock 🔒 and an overflow menu (font size, wrap, theme, find in file).

### Themes
* **Dark (default):** Low-glare, high-contrast tokens suited to underground lighting.
* **OLED black:** Saves battery on AMOLED screens.
* **Light:** For daylight on elevated tracks.
* **Sepia:** Low-blue paper tone for long reading.
* Theme can follow the system setting. All themes meet **WCAG AA contrast** for both base text and every token color, and token colors are also distinguished by weight or italics, not color alone.

### Find in file
* This is the second and last place a keyboard can appear.
* It opens a bottom sheet with a single-line field. Results show as minimap marks plus up/down navigation, and **the keyboard dismisses automatically** after you press search, leaving only the arrows.
* Supports plain text, case-sensitivity and whole-word matching (no regex in v1).

---

## 10. State & Persistence

* **Per-file reading position:** Saved as the first visible line plus offset and the fold state. The key is root ID plus relative path, so it survives re-downloading the same repo ZIP to a new filename when "Treat as same project" is confirmed.
* **Recent files:** Up to 50 overall and 20 per root.
* **Bookmarks:** Set by long-pressing a line number. Each bookmark has an optional label picked from a preset list (*TODO*, *Interesting*, *Question*, *Revisit*), so no keyboard is needed. There is a bookmark list per root.
* **Storage:**
  * Room for roots, positions, recents, bookmarks and the archive index cache.
  * `DataStore` for settings.
* **Stale roots:** If a persisted URI is revoked or the file has moved, the Library shows it as "unavailable" with a re-link action. It is never silently dropped.

---

## 11. Architecture

### Tech stack
* **Language & UI:** Kotlin, Jetpack Compose and Coroutines.
* **Persistence:** Room and DataStore.
* **Archives:** Apache Commons Compress for ZIP random access and tar/gzip streaming.
* **SDK levels:** `minSdk 26`, `targetSdk 35`.
* **Permissions:** None at install. All access goes through the Storage Access Framework, so no broad storage permission is needed, and there is no `INTERNET` permission.

### Modules
```text
app/                       # Activity, navigation, DI wiring
core/vfs/                  # Virtual file system: SafFolderFs, ZipFs, TarGzFs, SingleFileFs
core/text/                 # Encoding detection, line indexing, large-file paging
core/highlight/            # Lexers, per-line state, token themes, language detection
core/outline/              # Symbol extraction per language
feature/library/           # Home screen: roots, resume
feature/tree/              # File tree, quick switcher, fuzzy finder
feature/reader/            # Code view, gutter, folding, occurrences, minimap
feature/handsfree/         # Volume-key paging, auto-scroll, touch lock
feature/markdown/          # Markdown renderer
data/                      # Room DB, DataStore, repositories
```

### Virtual file system
A single interface hides the difference between folders, archives and single files:
```kotlin
interface VirtualFs {
    val rootId: String
    suspend fun list(path: VPath): List<VEntry>          // children, sorted
    suspend fun open(path: VPath): SeekableSource         // lazy, cancellable
    suspend fun stat(path: VPath): VEntry?
}

data class VEntry(
    val path: VPath,           // normalized, relative to root, never contains ".."
    val name: String,
    val isDirectory: Boolean,
    val sizeBytes: Long?,      // null if unknown (some SAF providers)
    val modifiedEpochMs: Long?
)
```

### Text pipeline
1. **Open** a `SeekableSource`, then **sniff** for binary content and encoding from the first 8KB.
2. **Index lines** in one pass, building a `LongArray` of line byte offsets (≈ 8 bytes per line). The code view then reads only the visible lines.
3. **Highlight** on `Dispatchers.Default`, in visible-window-first order. Per-line lexer states are cached, so scrolling backwards is free.
4. **Render:** Compose collects highlight results as a `StateFlow<Map<Int, Spans>>` and recomposes only the lines whose spans arrived.

### Hardware keys
* Volume keys are intercepted in `Activity.dispatchKeyEvent` only when the reader screen is active and the feature is enabled; otherwise the event is passed through.
* Long-press and double-press are detected with `repeatCount` and timing (`300ms` double-press window).
* Touch lock is a full-screen transparent overlay that consumes all pointer events. It doesn't use `FLAG_NOT_TOUCHABLE`, so the app still receives the volume keys.

---

## 12. Performance & Budgets
| Metric | Target |
| :--- | :--- |
| Cold start to last-read file visible | < 700ms |
| Open 5k-line file, first screen | < 150ms |
| Full highlight pass, 10k lines | < 300ms (mid-range phone) |
| Open 50MB GitHub ZIP (central directory only) | < 500ms |
| Scroll / auto-scroll frame time | < 16ms (60fps), no jank on 120Hz devices |
| Memory for a 20MB file | < 150MB heap |
| App size | < 12MB (v1 lexers, one bundled font) |

---

## 13. Accessibility
* Respect the system font scale. The code font size is separate but starts from it.
* TalkBack: Tree items and outline entries are labelled, and the code view exposes lines as a list. Each line announces its line number and text, without token noise.
* Every action has a ≥ 48dp touch target. Volume-key features are announced in Settings with a toggle to turn them off.
* "Reduce motion" turns smooth auto-scroll into gentle line-step scrolling.

---

## 14. Roadmap

### Phase 1: Open & Read (MVP)
1. `VirtualFs` for SAF folders, single files and ZIP (random access). Auto-collapse of the GitHub root folder.
2. Library screen with persisted roots and Resume.
3. File tree sheet with default ignores.
4. Code view: virtualized lines, gutter, soft wrap with hanging indent, font sizing, dark and light themes. **No editable fields anywhere.**
5. Volume-key paging, keep-screen-on and per-file position memory.

### Phase 2: Comfortable Reading
1. Lexers for the top 20 languages, with lazy background highlighting.
2. Indent guides, outline sheet, folding and identifier occurrence highlighting.
3. Auto-scroll and touch lock.
4. Markdown rendering with in-project links.
5. OLED and sepia themes.

### Phase 3: Navigation & Polish
1. tar.gz support, the large-file tiers and the image viewer.
2. Quick switcher, fuzzy finder, find in file and back stack with positions.
3. Bookmarks with preset labels, and recent files.
4. Minimap scrollbar with outline and occurrence marks.
5. "Open with" and share intents, and re-link for stale roots.

### Later (unscheduled)
* TextMate grammar support for broad language coverage.
* Side-by-side split view in landscape, for example a header and its implementation.
* Optional download of a public repo ZIP by URL. This would add the network permission, so it would be opt-in and possibly a separate build flavor.
* Cross-file "find usages" via a simple local symbol index.
* Reading-time stats per project (local only).

---

## 15. Testing
* **Unit tests:**
  * Path normalization and zip-slip rejection.
  * GitHub root-folder collapse.
  * Line indexing (CRLF, LF and mixed line endings, no trailing newline).
  * Encoding detection.
  * Lexer token output and per-line state continuity (block comments split across lines).
  * Outline extraction for each language.
* **Archive fixtures:**
  * Real GitHub ZIPs (small, large and deeply nested).
  * A `.tar.gz`.
  * A malicious zip-slip archive.
  * A non-seekable provider (to test the cache fallback).
* **UI tests:**
  * No IME is ever shown during a scripted session of taps, long-presses and scrolls across the code view, tree and outline. This is the **core regression test**.
  * Volume-key paging moves by exactly page − 2 lines.
  * Touch lock blocks all touches and unlocks only with the configured gestures.
* **Performance tests:** Macrobenchmark for cold start and file open, and a scroll jank benchmark on a 10k-line file.

---

## 16. Open Questions
1. **Volume keys vs media:** Should volume-key paging be disabled automatically while audio from another app (podcast or music) is playing, so the user can still change the volume? Or should it rely on the explicit toggle?
2. **Highlighting engine:** Hand-written lexers (small and fast) vs TextMate grammars from day one (broad coverage, bigger and slower)?
3. **Re-downloaded repos:** How should the app detect that `repo-main (1).zip` is the same project, so positions and bookmarks carry over? Options are the root folder name, a hash of the file list, or asking the user.
4. **Folder watching:** Should an opened folder refresh when files change on disk? SAF has no reliable change notification, so this would mean polling or a manual refresh.
5. **Bluetooth page-turners:** Support cheap Bluetooth remotes and earbud buttons as page keys? They send key events or media buttons, and media buttons need a `MediaSession`.
