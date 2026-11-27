# Remote text editor

NyaTerm uses Sora Editor and its TextMate module, pinned to 0.23.6 from Maven Central. There is no new JNI dependency. Public grammar sources and their licenses are bundled with the assets; BoxProxy is not a source of code or resources.

## Entry points and lifetime

Choose **Edit text** in a remote file's action menu. The file page also exposes **Editor drafts**, including when disconnected. One document is displayed at a time. Documents are identified by host profile ID, hostname, port, username, and absolute remote path; authentication data is never persisted in drafts.

The application-owned controller retains document state across view recreation. `AndroidView` updates appearance without calling `setText` on ordinary recompositions. Opening/reloading increments a revision; only that revision resets the view's content. Each native editor is released when its view leaves composition. The navigation back action and toolbar back action both use the same unsaved-changes flow.

Read/write limits are 2 MiB, enforced against actual downloaded bytes as well as server metadata. UTF-8 (with or without BOM), existing mixed line endings and the final newline are preserved. Invalid UTF-8, binary content, directories, and special files are rejected. Symbolic links may be viewed but cannot be saved over. Recognized grammars: Shell, JSON, YAML, XML, JavaScript. Other names use plain text.

## Saving and conflicts

`readEditorSnapshot` records a content SHA-256 and file attributes. `saveEditorSnapshot` compares that baseline before writing and again immediately before publishing. Normal uploads retain their existing create-only behavior.

The preferred save stages a file in the same directory, initially with mode 0600, restores UID/GID and permission bits, then uses the OpenSSH POSIX rename extension. If the extension or attribute preservation is unavailable, direct overwrite requires explicit confirmation for that save. The application never deletes the original first. Partial/direct writes and ambiguous commit outcomes retain a draft; a later manual save reads back an uncertain result before deciding whether another write is necessary.

Conflict confirmation is tied to the version shown in the dialog. Another change before commit produces another conflict. This is optimistic concurrency, not an atomic compare-and-swap against other SFTP clients. Atomic replacement does not preserve inode identity, hard links, ACLs, or extended attributes. Failure after a rename or direct write may require reconnecting and checking the server. Temporary staging files can remain after a connection loss.

## Drafts

Draft JSON is stored under `noBackupFilesDir/editor-drafts` using fsync and atomic rename. Writes are debounced by 500ms and flushed when leaving or entering the background; a draft is also written before a remote save. Sudden process termination can lose edits newer than the last successful local write. Explicit discard and successful save remove the persisted draft, and view-release callbacks cannot recreate a discarded draft.

Recovery works offline, including after process termination. Saving requires reconnecting to the exact matching target. Reloading the remote contents requires confirmation because it discards local changes. Drafts contain plaintext file contents within the Android application sandbox and do not participate in Android system backups.

## Verification

```sh
# Full JVM suite, including real SFTP against disposable loopback OpenSSH.
python3 scripts/test-file-transfers.py --all-unit

# Editor IME, highlighting, view recreation, theme, save, and process-recovery tests.
python3 scripts/test-file-transfers.py --skip-unit --device DEVICE_SERIAL --editor

# The same checks against a minified variant with a disposable test signature.
python3 scripts/test-file-transfers.py --skip-unit --device DEVICE_SERIAL --editor --release

./gradlew :app:lintDebug :app:assembleDebug :app:verifyDebugApkNativeLibs
```

Device tests install and remove only `com.nyakang.nyaterm.transferaudit` and its test package. They refuse to replace an existing audit installation. Release instrumentation adds test-only shared AndroidX/Kotlin runtime rules and preserves app entry points and public editor methods called by white-box tests. Other editor and TextMate code remains subject to R8. This is a minified test build, not a byte-identical production APK; production rules only add the JSch BC EdDSA/XDH implementations that Android selects by reflection. The two process-recovery methods run in separate instrumentation invocations, with `am force-stop` between them.

The device script changes the application ID only through a temporary Gradle init script. Run a normal `:app:assembleDebug` afterward to regenerate the regular app APK. The script writes instrumentation reports and an editor screenshot under `app/build/reports/`.

Verified on 2026-11-27: the full JVM suite reported 92 tests, with 91 passing and one optional local-backup fixture test skipped. All six real-SFTP integration tests ran. Debug and minified Release instrumentation each passed three editor tests and both separate-process draft-recovery steps on a Xiaomi 2211133C. Reports were retained as `app/build/reports/editor-debug-device-tests.txt` and `app/build/reports/editor-release-device-tests.txt`; the isolated test packages and reverse port forwarding were removed afterward.
