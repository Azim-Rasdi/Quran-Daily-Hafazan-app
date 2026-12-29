# Daily Quran Hafazan: Android app design

Status: approved 2026-12-29. "(call)" marks a builder's decision the user has not explicitly made.

## Intent

A small fixed portion of the Quran to memorise every day, in one sitting of about
30 minutes after Subuh. The user has no fixed method today, so the app supplies one.
It must work with no internet connection.

**Goals**
- Open the app and see at once what to memorise today.
- Remember each ayah by its place on the Madinah mushaf page.
- Keep older portions alive through a separate revision tab.

**Non-goals:** accounts, multiple profiles, syncing, grading recitation, Play Store release, iPhone.

**This has failed if** any Quran text is wrong, progress is lost, a missed day skips a
portion, or the morning session needs internet after audio has been downloaded.

## Decisions made by the user

| Topic | Decision |
|---|---|
| Platform | Android app, usable offline, one phone and one profile |
| Portion | 1/3, 1/2 or 1 page at a time |
| Order | Juz by juz from Juz 30 (30, 29, 28...), forward within each juz |
| Already memorised | User ticks it; the app skips it |
| Method | Listen, then Test, then Memorised (simplified by the user after stage 3), forward or back at any time |
| Repeat and speed | Each ayah 3, 5 or without end; 0.75×, 1×, 1.25×, 1.5× |
| Views | Exact page (opens first) and ayah by ayah, with a switch |
| Script | Uthmani mainly; Uthmani with colour tajwid (on by default); IndoPak |
| Qari | Selector; Mishary Alafasy by default |
| Translation | Selector; Malay only by default |
| Revision | Separate tab |
| Reminder | None; withdrawn by the user, who does hafazan at any time |
| Missed day | The portion waits |
| Backup | Progress can be saved to a file |

## Approaches considered

- **A. Mushaf text coloured by the app (chosen).** Unicode Uthmani text laid out with the
  Madinah line data: same page, same 15 lines, same words per line, with tajwid colours.
  Letter shapes and spacing differ slightly from print.
- **B. Print-identical page fonts.** Matches print, but has no colour on the page: QUL has
  disabled its colour V4 font while proofreading it.
- **C. Both.** Larger, more to verify, and words shift when switching.

A was chosen because colour tajwid is on by default, so it is the page seen daily.
B can be added later without touching progress.

## Screens

Three tabs: **Hafazan**, **Mushaf**, **Revision**. Settings opens from the top bar.

### Hafazan

```
An-Naba' · Page 582 · Part 1 of 3    Ayah view  Settings
  the page: this portion bright, the rest dimmed
[ Listen ] [ Test ]
 ▶  Repeat ayah  3  5  ∞      Speed 1×
 Juz 30: 4 of 23 pages memorised
 [ ‹ Previous ]  [ Test › / Memorised, next › ]
```

1. **Listen:** the qari recites the portion, each ayah 3 or 5 times before the next. With ∞ he stays
   on an ayah until "Next ayah". Tapping an ayah shows its meaning and can play from there.
2. **Test:** all text hidden; tapping an ayah's place reveals it.
3. **Memorised, next:** the user's own judgement. The next portion opens at once, with Undo.
4. **Previous:** opens the portion before. It stays memorised unless "Not firm yet" is chosen.

There is no daily limit and no "done for today". An interrupted session resumes at the same step.
Speed is 0.75×, 1×, 1.25× or 1.5× everywhere.

### Mushaf

Swipe through all 604 pages. Jump by page, surah or juz. "Start hafazan here" moves the
starting point. A page can be marked as memorised. Tapping an ayah shows its translation, without
disturbing what is playing, and can play from there.

A bar under the page plays the open page, one page to another, or a whole juz, each ayah 1, 3 or 5
times or until "Next ayah". It goes on with the screen off, in other apps and in other tabs, until it
is paused or other audio is started. The page turns with the recitation unless the user is looking at
another page. Recordings heard from the internet are kept for a while (100 MB), so repeating them uses
no more data.

In ayah view, here and in the other tabs, a button hides or shows the translation under the ayat.

### Revision

A list of pages with memorised ayat, longest-unrevised first; ticked pages never revised
come before all others, in mushaf order (call). A portion appears from the day after it was
memorised. Only the memorised part of a page is bright. "Recited" records today and moves
the page to the end. There are no overdue warnings.

### Settings

Portion size with estimated minutes, juz order, qari, audio downloads,
script, translation (Malay, English, both, hidden), backup and restore, sources.

## Rules

**Dividing a page**
- Aim for equal shares of the page's text lines. Move each division to the nearest ayah end
  within 2 lines; if there is none, divide at the line end. Page 48 (al-Baqarah 2:282, one
  ayah) is therefore divided by lines.
- Pages 1 and 2 are short and are always one portion (call).
- Surah headings and the basmalah line do not count as text lines.

**Choosing the next portion**
- A page belongs to the juz under which printed indexes list it, so a page is never shared
  between two juz.
- Go through the juz order, forward within each juz, to the first portion not fully
  memorised. Within a portion, already memorised ayat are dimmed and left out of the session.
- "Start hafazan here" goes to that point, then to the end of its juz, then back to any
  unticked pages earlier in that juz, then on to the next juz.
- Progress is stored per ayah, or per line for an ayah divided by lines. Changing portion
  size therefore never loses progress; the remainder is simply re-divided.
- The estimated finish date is remaining portions at one a day.

**Views and scripts**
- IndoPak mushafs use other line breaks, so choosing IndoPak uses the ayah view only and the
  page switch explains why. Colour tajwid applies to Uthmani only.
- The page fits the screen width without reflowing; it can be zoomed.
- A tajwid colour guide opens from either view. Translation shows under each ayah in the ayah
  view, and in a bottom panel in the page view.

**Audio**
- Ayah-by-ayah recordings from EveryAyah: Mishary Alafasy, al-Husary (murattal and Muallim),
  al-Minshawi murattal, as-Sudais, ash-Shuraim, Maher al-Muaiqly; al-Ghamdi if a complete set
  is confirmed.
- Download by juz or whole Quran, with the size shown first. Wi-Fi only by default. Downloads
  resume, are checked for completeness, and can be deleted.
- If audio is not downloaded: stream when online; when offline, say so plainly and leave
  every other step usable.
- Playback continues with the screen off. Play the basmalah before the first ayah of a surah,
  except al-Fatihah (where it is ayah 1) and at-Tawbah.
- One qari per portion: a change of qari applies from the next portion, unless the user
  restarts the current one (call).
- For an ayah divided by lines, the recording plays the whole ayah. Known limit.

**Backup:** one file holding progress, revision dates and settings, not audio. Restoring
shows what will be replaced and asks first. An unreadable file changes nothing.

## Quran text integrity

- Quran text and translations are never typed, generated or corrected by hand or by AI.
  They are taken unaltered from named, version-pinned sources and bundled with the app.
- The build stops unless there are 114 surahs, 6236 ayat and 604 pages, every word is placed
  exactly once and in order, and the text agrees with a second independent source after
  allowing only for listed encoding differences.
- Tajwid colours come from rule data and are compared with a second source. Differences are
  listed for the user or a teacher to check. Colouring may never change the text itself.
- Automated checks do not replace checking by eye: review sample pages against a printed
  mushaf before relying on the app, including 1, 2, 48, 50, 582 and 604.

## How it is built

- Native Kotlin with Jetpack Compose, Media3 for audio, a local database for progress;
  Android 8.0 or later (call). Interface in Bahasa Malaysia or English: the
  phone's language when it is Malay, otherwise English, unless the user chooses one in Settings (0.6).
- Portion, ordering and revision rules live in plain Kotlin with no Android dependency, and
  are tested first, across all 604 pages and all three sizes.
- Candidate sources already found: KFGQPC Hafs text, QUL Madinah layout, `@quran.ws` tajwid
  annotations (CC BY 4.0), KFGQPC IndoPak text, and the Basmeih and Saheeh International
  translations via Tanzil. Confirm each licence and credit it on the Sources screen. Some mushaf
  fonts have no open licence, so check permission before any public release.
- The signing key is given to the user and never committed. Updates need the same key.

**Milestones**, each an installable APK:
1. Verified Quran data and the Mushaf tab, both views
2. Hafazan, portions, ticking and progress
3. Audio and downloads
4. Revision, backup

## Known risks

- The build environment currently blocks EveryAyah, so audio needs that host allowed, or
  testing on the user's phone.
- Tajwid colours on joined letters may break letter shaping on some Android versions. Test
  this first, in milestone 1; if it fails, come back to the user before changing approach.

## Left to the builder

Visual styling, dark theme, database layout, the time-estimate formula (shown as
approximate), and file formats.
