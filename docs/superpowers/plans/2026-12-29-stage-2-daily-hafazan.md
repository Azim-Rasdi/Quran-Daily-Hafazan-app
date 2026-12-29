# Stage 2: Daily hafazan and progress

**Goal:** Open the app, see today's portion, work through it, and keep the progress safely.
**Spec:** `docs/superpowers/specs/2026-12-29-daily-hafazan-app-design.md` (Today, tick mode, Rules).
**Architecture:** All rules are plain Kotlin in `core` and tested first. The app keeps one JSON
progress file and draws it. Memorised text is stored as word ranges of the pinned KFGQPC text, so a
new portion size only re-divides what is left.

## Constraints
- Changing size, order, starting point or ticks never loses memorised text.
- A portion is one part of one page. Pages 1 and 2 are always one portion.
- No audio yet (stage 3). The Listen step says so plainly.

## Tasks
- [x] **1 Portions** (`core/Portions.kt`): `portionsOf(page, size, meta): List<Portion>`. Tests: every
  page at every size is covered once, in order; cuts are ayah ends, or line ends when no ayah ends
  within 2 lines; page 48 is cut by lines; pages 1 and 2 are single.
- [x] **2 Progress** (`core/Progress.kt`): memorised spans, page order, next portion, session steps,
  completing, undo, ticking, estimates.
- [x] **3 Store** (`app/ProgressStore.kt`): atomic file, a daily second copy; an unreadable file is kept
  aside, the copy is used, and the user is told.
- [x] **4 Screens**: Today, plan settings, ticking, "Start hafazan here", two tabs.
- [x] **5 Text size** (asked for during this stage): the Quran text in ayah view can be made larger or
  smaller from Display, in Today and Mushaf, and the choice is remembered. Page view keeps its zoom.
- [x] **6 APK** 0.2, signed with the same key, installs over 0.1.

## Review Focus
- A portion whose ayat are partly ticked asks only for the rest.
- Closing the app in the middle resumes at the same ayah and count.
- Midnight while the app is open moves from "done" to the next portion.
- A missed day changes nothing.
- Unticking something memorised in a session asks first.
- A damaged progress file neither crashes the app nor is overwritten.
