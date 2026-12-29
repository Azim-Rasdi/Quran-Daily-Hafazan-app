# Stage 1: Verified Quran Data and Mushaf Tab Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** An installable offline APK showing all 604 Madinah pages with colour tajwid, an ayah-by-ayah view, IndoPak, translations and page/surah/juz jumping.

**Architecture:** A Node tool reads version-pinned npm sources, verifies them, shapes every word once with HarfBuzz and writes compact assets. A pure Kotlin module `core` parses the assets and computes layout. The Android module `app` only draws glyph outlines and handles input. Pre-shaping keeps joined letters intact when single letters are coloured, identically on every Android version.

**Tech Stack:** Node 22, harfbuzzjs 1.6.4, wawoff2 2.0.1; Kotlin, Jetpack Compose, Gradle 8.14; JUnit, Robolectric with native graphics for screenshots.

**Spec:** `docs/superpowers/specs/2026-12-29-daily-hafazan-app-design.md`

## Global Constraints

- Quran text and translations are never typed, generated or corrected by hand or AI. Tests refer to words by index or key, not by typed Arabic.
- Build stops unless: 114 surahs, 6236 ayat, 604 pages, every word placed exactly once and in order, text agrees with a second source except for listed encoding differences.
- Colouring never changes the text or the glyph shapes.
- Android 8.0 (API 26) or later. English interface. No network permission in stage 1.
- Defaults: page view, Uthmani with colour tajwid, Malay only.
- IndoPak is ayah view only. Colour applies to Uthmani only.
- The signing key is never committed.

## Sources (exact versions in `tools/quranpack/package-lock.json`)

| Use | Package |
|---|---|
| Uthmani text, lines, pages, juz, KFGQPC Hafs v3 font | `@quran.ws/text` 0.1.1 |
| Second text source (QUL) | `quran-validator` 1.3.0 |
| Second line source (1441H print) | `quran-qcf4` 1.1.0 |
| Tajwid rules, engine, Dar al-Ma'rifah colours | `@quran.ws/tajweed` 0.4.1, `-rules` 0.3.1, `-schemes` 0.3.1 |
| Second tajwid source (Quran.com) | `react-native-quran-tajweed` 0.1.3 |
| IndoPak text and font | `quran-madina-html` 2.2.2 |
| Saheeh International | `quran-json` |
| Basmeih | Not on npm. Tanzil `ms.basmeih`, needs host access |

## Review Focus

- Pages 1 and 2, and short last lines of a surah: centred, never stretched across the page. (Task 3)
- Longest printed line: must fit the width, never clipped. (Task 3)
- A page where one surah ends and others begin (604): each heading and basmalah on its own line; none before at-Tawbah (187). (Task 1)
- Rotation, process death or relaunch: returns to the same page and settings. (Task 5)
- Jump input of 0, 605, blank or letters: no crash, no movement. (Task 3)

---

### Task 1: Verified data pack

**Files:** Create `tools/quranpack/{package.json,package-lock.json,sources.mjs,verify.mjs,shape.mjs,build.mjs}`, `tools/quranpack/test/pack.test.mjs`, `tools/quranpack/reports/`; generated `app/src/main/assets/quran/`.

**Interfaces, produces:**
- `meta.json`: `{surahs:[{n,ar,en,ayahCount,firstAyah,page}], ayahs:[{s,a,word,page}], juz:[{n,page,ayah}], pages:[[line]], legend:[{en,color}], wordCount}` where `line` is `["h",surah]`, `["b",surah]` or `["t",firstWord,endWord]`.
- `uthmani.bin`, `indopak.bin`, little-endian: `"QPK1"`, u16 upem, u16 ascent, u16 descent, u8 colourCount, u32 per colour ARGB, u32 glyphCount, per glyph u16 length and commands (`0 M,1 L,2 Q,3 C,4 Z` with i16 coordinates), u32 wordCount, per word u16 advance, u8 count, per glyph u16 id, i16 x, i16 y, u8 colour (0 = ink). Ayah-end markers follow as a second run list of 6236, in the same word format.
- `text.json` (6236 strings, for screen readers); `en.json`, `ms.json` (6236 strings each).

- [ ] Write tests: counts 114/6236/604/30; line word ranges are contiguous from 0 to wordCount; pages 3 to 604 have exactly 15 lines; page 187 has no `b` line; page 604 has 3 `h` and 3 `b`; no glyph id 0; shaped glyph ids and positions are identical with and without colour; each translation has 6236 non-empty strings; no HTML left in translations.
- [ ] Run `npm test` in `tools/quranpack`. Expected: fails, no assets.
- [ ] Implement `verify.mjs`: compare consonant skeleton and vowel marks per ayah after a listed encoding map; compare lines with `quran-qcf4`; allowed line differences are exactly pages 345 and 577. Any other mismatch throws. Write `reports/text.md`.
- [ ] Implement `shape.mjs` (cluster level that keeps marks separate; a glyph covering letters of different colours takes the colour of its first coloured base letter) and `build.mjs`.
- [ ] Run `npm run build && npm test`. Expected: pass. Commit.

### Task 2: Tajwid cross-check

**Files:** Create `tools/quranpack/tajwid-check.mjs`, `tools/quranpack/reports/tajwid.md`.

- [ ] Compare base letters marked qalqalah, ghunnah, ikhfa, iqlab, idgham and madd with the Quran.com data. Report totals per rule and every differing ayah.
- [ ] Commit the report. It is for a teacher's review and does not stop the build, since schools and conventions differ.

### Task 3: Core module

**Files:** Create `core/src/main/kotlin/hafazan/core/{QuranMeta,GlyphPack,LineLayout,Jump}.kt` and matching tests.

**Interfaces, produces:**
- `QuranMeta.parse(json: String): QuranMeta`; `pageOfSurah(n)`, `pageOfJuz(n)`, `juzOfPage(p)`, `surahsOnPage(p)`, `ayahOfWord(word: Int): Int`.
- `GlyphPack.read(bytes: ByteArray): GlyphPack`; `word(i): Run`, `marker(ayah): Run`, `outline(id): Outline`.
- `justify(widths: FloatArray, lineWidth: Float, minGap: Float): PlacedLine(xs: FloatArray, scale: Float, centred: Boolean)`, right to left.
- `flow(widths: FloatArray, lineWidth: Float, gap: Float): List<IntRange>` for the ayah view.
- `parsePage(input: String): Int?` returns 1 to 604 or null.

- [ ] Write tests: wide line gives `scale < 1` and fits; line under 70% of width is centred; normal line touches both edges; `flow` never drops or reorders a word; `parsePage` of "0", "605", "", "abc" is null and of " 604 " is 604; juz 30 is page 582, juz 7 is page 121; a truncated pack throws `IllegalArgumentException`; every page's words map back to ayat on that page.
- [ ] Run `gradle :core:test`. Expected: fails. Implement. Run again: pass. Commit.

### Task 4: Page and ayah views

**Files:** Create `app/build.gradle.kts`, manifest, `app/src/main/kotlin/hafazan/app/{MainActivity,QuranRepository,GlyphPainter,MushafPage,AyahList}.kt`; test `app/src/test/kotlin/hafazan/app/ScreenshotTest.kt`.

**Interfaces, consumes** Task 3. **Produces:** `MushafPage(page, coloured, selectedAyah, onAyahTap)`, `AyahList(page, script, coloured, translation, onAyahTap)`.

- [ ] Screenshot tests for pages 1, 2, 3, 48, 50, 187, 582, 604 at phone width: 15 lines inside the canvas, no ink touching the edges.
- [ ] Implement drawing, tap to select an ayah, pinch zoom, screen-reader text per page. Inspect every screenshot by eye. Commit.

### Task 5: Mushaf screen

**Files:** Create `app/src/main/kotlin/hafazan/app/{MushafScreen,JumpSheet,DisplaySheet,TajwidGuide,Sources,Settings}.kt`; test `MushafScreenTest.kt`.

- [ ] Tests: opens on the page view with colour and Malay; jump to surah 78 shows page 582; invalid page input does not move; choosing IndoPak switches to the ayah view and explains why the page view is unavailable; last page and settings survive activity recreation and relaunch.
- [ ] Implement right-to-left paging, the view switch, jump by page/surah/juz, translation selector and panel, tajwid guide, Sources screen with licences. Commit.

### Task 6: APK

- [ ] Create the signing key outside the repository; `gradle :app:assembleRelease`; `apksigner verify`. Confirm no network permission, no key in git, and record size. Send the APK.
