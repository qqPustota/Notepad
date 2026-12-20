# Windows-style Notepad for Android

An offline Android text editor inspired by classic Windows Notepad. Package: `com.qqpustota.notepad`.

## Current implementation

- Create a document with an editable filename; `.txt` is the suggested default extension.
- Choose the destination and final filename through Android's Storage Access Framework.
- Open files through the system picker, including text documents without a known extension.
- Receive text files through Android `Open with` / `Edit` and text sharing intents.
- Save and Save As, with a modified marker in the title.
- UTF-8, UTF-8 BOM, UTF-16 LE/BE BOM, basic UTF-16 byte-pattern detection, and Windows-1252 fallback.
- Selectable UTF-8, UTF-16 LE/BE, and Windows-1252 output encoding.
- Basic binary-content rejection instead of blindly displaying files containing NUL bytes.
- Undo/redo history, find with match count, replace-all, go-to-line position, word wrap toggle, line-number toggle, document statistics, and font-size controls.
- Simplified command layout with one primary location for New/Open/Save, a compact editing toolbar, and a custom Windows Notepad-inspired launcher icon.
- Hardware keyboard shortcuts: Ctrl+N/O/S/F/H/Z/Y and Ctrl+Plus/Minus (device key mapping permitting).
- No broad storage permission and no network permission; normal editing is offline.

## Build

Requires JDK 17, Android SDK Platform 35, and Gradle 8.9.

```bash
gradle assembleDebug
```

APK output: `app/build/outputs/apk/debug/app-debug.apk`.

A GitHub Actions workflow is included to build and upload the debug APK as an artifact on pushes to `main`.

## Current limitations

This is an initial implementation, not yet a feature-for-feature Windows Notepad clone. The editor currently loads documents into memory. Find and go-to-line report match/position information but do not yet move the text cursor or highlight a selection. There is no full encoding picker, print/page setup, tabs, robust dirty-document confirmation before replacing the current document, or automated UI test suite yet. Build and device testing are still required.
