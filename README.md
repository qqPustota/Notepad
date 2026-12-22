# Windows-style Notepad for Android

An offline Android text editor inspired by Windows Notepad. Package: `com.qqpustota.notepad`. Current app version: **1.1.5**.

## Current implementation

- Create a document with an editable filename; `.txt` is the suggested default extension.
- Choose the destination and final filename through Android's Storage Access Framework.
- Open files through the system picker, including text documents without a known extension.
- Receive text files through Android `Open with` / `Edit` and text sharing intents.
- Save and Save As, with a modified marker in the title.
- Multiple document tabs with independent text, file URI, encoding, and undo/redo history; create, switch, and close tabs with unsaved-change confirmation.
- UTF-8, UTF-8 BOM, UTF-16 LE/BE BOM, and basic UTF-16 byte-pattern detection.
- Selectable UTF-8 and UTF-16 LE/BE output encoding.
- Basic binary-content rejection instead of blindly displaying files containing NUL bytes.
- Undo/redo history, find with match count, replace-all, go-to-line position, word wrap toggle, line-number toggle, document statistics, and font-size controls.
- Simplified command layout with one primary location for New/Open/Save, a compact editing toolbar, and the launcher artwork supplied for this project.
- Hardware keyboard shortcuts: Ctrl+N/O/S/F/H/P/A/Z/Y and Ctrl+Plus/Minus (device key mapping permitting).
- Print through Android's system print service, with monospaced text layout and preserved line breaks.
- No broad storage permission and no network permission; normal editing is offline.

## Build

Requires JDK 17, Android SDK Platform 35, and Gradle 8.9.

```bash
gradle assembleDebug
```

APK output: `app/build/outputs/apk/debug/app-debug.apk`.

A GitHub Actions workflow is included to build and upload the debug APK as an artifact on pushes to `main`.

## Current limitations

This is an initial implementation, not yet a feature-for-feature Windows Notepad clone. The editor currently loads documents into memory. Find selects the first match and go-to-line moves the text cursor; the status bar reports the current cursor line and column. Automated UI tests are not implemented yet. Printing is delegated to Android's system print service; page setup options are provided by the system print UI. The editor keeps each open document in memory, so very large files and many simultaneous tabs may use substantial RAM. The encoding selector supports UTF-8 and UTF-16 LE/BE. Files in other encodings are rejected with an explanation rather than silently converted. Device testing is still required.


## Icon source

The launcher icon uses the image supplied by the project owner. It is included as a 256 × 256 WebP resource and used by adaptive and legacy launcher icon resources.
