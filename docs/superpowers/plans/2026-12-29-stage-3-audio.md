# Stage 3: Qari audio and downloads

**Goal:** Hear the portion from a chosen qari, offline once downloaded.
**Spec:** `docs/superpowers/specs/2026-12-29-daily-hafazan-app-design.md` (Audio).
**Architecture:** `core` decides what plays and in what order. Media3 plays it in a media service, so it
goes on with the screen off. WorkManager downloads one juz at a time. UI talks to a `Reciter`
interface, so screens are tested without a real player.

## Constraints
- Recordings: EveryAyah.com, one file an ayah. All eight folders checked: 6,236 of 6,236 ayat.
- Audio lives in no-backup storage, so that it never pushes progress out of Android's backup.
- A file counts as downloaded only when its whole length arrived; it is written aside, then renamed.
- Nothing uses mobile data unless the user presses Play or allows it for downloads.

## Tasks
- [x] **1 Catalogue** (`tools/quranpack/audio.mjs` -> `assets/audio/sizes.bin`): stops if any ayah is missing.
- [x] **2 Rules** (`core/Recital.kt`): qaris, file names, basmalah, repeats, ayat of a juz, qari per portion.
- [x] **3 Files and downloads** (`AudioFiles`, `DownloadWorker`).
- [x] **4 Player** (`PlaybackService`, `MediaReciter`).
- [x] **5 Screens**: Today, Mushaf, "Qari and downloads".
- [x] **6 APK** 0.3.

## Review Focus
- Offline and not downloaded: says so, and every other step still works.
- A download cut off half way leaves no broken file and goes on where it stopped.
- Changing qari in the middle of a portion does not change its voice unless restarted.
- Progress saved by 0.2 opens unchanged.
- No space left.
