# Stage 4: Two steps, revision, backup

**Goal:** Finish the approved design, with a simpler session: Listen, then Test.
**Spec:** `docs/superpowers/specs/2026-12-29-daily-hafazan-app-design.md` (updated by this plan).
**Architecture:** Rules in `core` (Journey, Revision, Backup). One screen part shows a portion to
be recited, used by Hafazan and by Revision.

The user withdrew the Subuh reminder: hafazan is done at any time of day.

## Tasks
- [x] **1 Two steps** (user's change): Listen plays each ayah 3, 5 or endless times. Test hides it. Next and Previous move freely. Old saved steps open as Listen.
- [x] **2 Revision** rules and tab.
- [x] **3 Backup and restore**.
- [x] **4 Listen tab** (user's addition): a range of pages or a juz, in the background; speed.
- [x] **5 Listen merged into Mushaf** (0.5, user's change), and a translation button in ayah view.
- [x] **6 APK** 0.4, installs over 0.3.

## Review Focus
- Progress from 0.3, saved in the middle of Repeat or Join, opens with nothing lost.
- A page partly known by tick and partly by session; undo; the same day's portion is not yet revision.
- Restore: wrong file, damaged file, file from this app's other data, phone data kept before it is replaced.
