# Fluency Trainer user guide

Fluency Trainer is a Precision Teaching tool for Android. You build flashcard decks for any skill,
do a one-minute timing each day, and watch progress on a Standard Celeration Chart.

This guide covers **using the app**. For designing and building good decks, see
**[Creating study materials](STUDY_MATERIALS.md)**.

---

## Contents

1. [Install and update](#1-install-and-update)
2. [Quick start: your first timing in five minutes](#2-quick-start-your-first-timing-in-five-minutes)
3. [Managing decks](#3-managing-decks)
4. [Doing a timing (the SAFMEDS drill)](#4-doing-a-timing-the-safmeds-drill)
   - [Learn mode: memory before speed](#learn-mode-memory-before-speed)
5. [The Standard Celeration Chart](#5-the-standard-celeration-chart)
6. [Making decisions from the chart](#6-making-decisions-from-the-chart)
7. [Import, export, sharing and backup](#7-import-export-sharing-and-backup)
8. [Using the app with several learners](#8-using-the-app-with-several-learners)
9. [Privacy and permissions](#9-privacy-and-permissions)
10. [Troubleshooting and FAQ](#10-troubleshooting-and-faq)
11. [Glossary](#11-glossary)

---

## 1. Install and update

### Installing

1. On your Android phone or tablet (Android 8.0 or newer), open
   **<https://github.com/pizzacatz/fluency-trainer/releases/latest>**.
2. Download the file named `fluency-trainer-vX.Y.Z.apk`.
3. Open the downloaded file. If Android asks, allow your browser or file manager to
   *install unknown apps*, then tap **Install**.

The app is about 60 KB and has no ads, accounts or analytics.

> **Upgrading from 1.0.0 or an early test build?** Those copies were signed differently.
> Back up first (see [§7](#7-import-export-sharing-and-backup)), uninstall, install the latest
> release, then import the backup. You only need to do this once.

### Updating

Fluency Trainer updates itself from inside the app:

- **Automatic check:** at most once a day, when you open the app, it asks GitHub whether a newer
  version exists. If one does, a blue **Update available** banner appears at the top of the home
  screen.
- **Manual check:** tap **Version x.y.z · Check for updates** at the bottom of the home screen,
  or **Check for updates now** on the About screen.

To install an update:

1. Tap the banner (or **Download & install** in the dialog). The new version downloads with a
   progress bar. The app checks its size and checksum before using it.
2. **The first time only**, Android shows *Install unknown apps*. Turn on
   **Allow from this source**, then press Back. The install continues by itself.
3. Android asks **Do you want to update this app?** Tap **Update**.

Your decks and timings are kept. To stop the daily check, turn off
**Check automatically (daily)** on the About screen. Manual checks still work.

---

## 2. Quick start: your first timing in five minutes

1. Open the app and tap **New deck**.
2. Type a name, for example *Times tables 6–9*.
3. Tap **Paste many…** and type or paste one card per line:
   ```
   6 × 7 | 42
   7 × 8 | 56
   8 × 9 | 72
   ```
   Tap **Add**, then **Save deck**. (A real deck needs more cards than you can answer in a
   minute; see [deck size](STUDY_MATERIALS.md#4-how-many-cards).)
4. On the deck page, tap **Start 1-minute timing**. The clock starts straight away, so be ready.
5. For each card, **say the answer out loud**, then tap **Correct** or **Not Yet**. Go as fast as
   you can. The clock never stops.
6. When time is up you'll see your **Correct / min** and **Not Yet / min**. The timing is saved.
7. Do one timing a day. After three days with data, the chart shows your **celeration**, which is
   how fast you're improving per week.

Want to try it without typing? Import one of the ready-made decks in
[`docs/examples/`](examples/) (see [§7](#7-import-export-sharing-and-backup)).

---

## 3. Managing decks

### The home screen

The home screen lists your decks alphabetically. Each row shows the card count, your most
recent timing (corrects and not yets per minute, and the date), and a daily status line:
**✓ Timed today** (green) or **○ Not timed today** (amber), plus **🔥 N-day streak** once you've
timed the deck on two or more days in a row. The streak counts regular timings only, and isn't
broken until a whole day passes without one. Tap a deck to open it.

| Control | What it does |
|---|---|
| **New deck** | Opens the deck editor with an empty deck. |
| **Import** | Adds decks from a JSON file (see [§7](#7-import-export-sharing-and-backup)). |
| **Back up all decks and timings** | Saves everything to one file. |
| **Select** | Selection mode for deleting several decks at once (see below). |
| **About** | Precision Teaching primer, privacy information and update settings. |
| **Version … · Check for updates** | Checks for a new version now. |

If two decks have the same name (for example after importing an updated version of a deck), their
rows also show how many timings each has and when each was added, so you can tell them apart.

### Deleting several decks at once

1. Tap **Select** in the top bar, or **long-press** any deck.
2. Tap decks to tick them (☑). The title shows how many are selected. **All** selects every
   deck; tap it again (**None**) to clear.
3. **Select older duplicates** (shown only when two or more decks share a name) ticks every deck
   that has a newer deck with the same name. This is the quick way to clear out old copies after
   re-importing updated decks.
4. Tap **Delete**. The confirmation says how many timings will be deleted with the decks.
   **Timings belong to the deck they were recorded on.** If an old copy holds your chart history,
   back up first or keep it.
5. Press Back (or **←**) to leave selection mode without deleting anything.

### The deck page

| Control | What it does |
|---|---|
| Status line | Timed today / not yet today, and the streak. |
| Big numbers | Your last regular timing's Correct/min and Not Yet/min. |
| Aim line | The deck's aim, and how many days in a row you've been at it. **Fluent ✓** after 3 days in a row at or above aim. |
| Learned N / M | How many cards Learn mode has confirmed you know, and whether the deck is ready for timings (90% learned). |
| **Learn** | Untimed memory building for the next batch of unlearned cards (see [Learn mode](#learn-mode-memory-before-speed)). Never charted. |
| **Start 1-minute timing** | Starts a regular timing. Disabled while the deck has no cards. |
| **Not Yet practice (N cards)** | A one-minute practice of just your Not Yet cards (see [§4](#not-yet-practice)). Disabled when there are none. |
| **Standard Celeration Chart** | Opens the chart for this deck. |
| **Make a deck of the N hardest cards** | Creates a new deck from up to 20 cards: the ones you mark Not Yet most often, then your slow cards. The new deck gets its own chart; the original is unchanged. |
| **Export deck** | Saves this deck's cards (not timings) as a shareable file. |
| **Delete deck** | Deletes the deck **and all of its timings**, after a confirmation. |
| **Edit** (top right) | Opens the deck editor. |
| Not Yet cards | Each current Not Yet card with its answer and how many of its last 5 answers were Not Yet. |
| Slow cards | Your typical time per correct card, and the cards you get right but slowly (see below). |
| Card list | Preview of the first 30 cards. |

#### Slow cards

From v1.5.0 the app records how long each card takes, from the moment it appears until you score
it. Tapping to check the answer counts as part of that time.

- **Typical time per correct card** is the deck's median time for a correct answer.
- A card is **slow** when you get it right, but its typical time over its last 5 correct answers
  is **at least twice the deck's typical time, and over 1.5 seconds**.
- Slow cards matter because a card you know but have to think about isn't fluent yet. They hold
  your Correct/min down even with no Not Yets.
- The first card of each timing is left out, because its time includes getting started.
- The list appears once at least 5 cards have 2 or more timed correct answers.

### The deck editor

- **Deck name**: required.
- **Aim**: optional target in correct per minute (e.g. 60). It's drawn on the chart, compared
  with every result, and used to decide when the deck is fluent (3 days in a row at or above it).
  **Shortcut:** put the aim in the deck name, e.g. `VGC 01: Defensive Type Chart (aim 45)`. The
  aim field fills in as you type, and the name always wins: change it to `(aim 50)` and the aim
  line moves to 50. `(Aim: 45)`, `(aim 45/min)` and `(aim 45 per minute)` also work. Decks
  imported or created with an aim in the name get it automatically.
- **Card rows**: each row has a **Front** (what the learner sees) and a **Back** (the answer
  used to check). Tap **✕** to remove a card.
- **+ Add card**: adds an empty row and puts the cursor in it.
- **Paste many…**: adds many cards at once. Put one card per line and separate front from back
  with any of these:

  | Separator | Example |
  |---|---|
  | Tab | `perro⇥dog` (this is what you get when you copy two columns from a spreadsheet) |
  | `\|` | `perro \| dog` |
  | ` = ` (with spaces) | `9 - 2 = 7` |
  | ` - ` (with spaces) | `H - hydrogen` |
  | `;` | `Paris; France` |

  The first separator in that order (tab, then `|`, then `=`, then `-`, then `;`) that appears on a
  line is the one used, and only its first occurrence splits the line. So `9 - 2 = 7` becomes
  front `9 - 2`, back `7`. A line with no separator becomes a front-only card, which is fine for
  sight words. Blank lines are skipped.
- **Save** (top right) or **Save deck** (bottom) stores the deck. Rows with an empty front are
  dropped when you save.
- Pressing Back with unsaved changes asks **Discard changes?**

Editing a deck never changes its past timings, so you can fix typos or add cards at any time.
But a big change to a deck changes what you're measuring; see
[changing decks](STUDY_MATERIALS.md#9-changing-a-deck-over-time).

---

## 4. Doing a timing (the SAFMEDS drill)

### Learn mode: memory before speed

A timing builds speed on cards you already know. A card you don't know yet just gets a Not Yet and
a glance at its back, which builds little memory. **Learn** (on the deck page) comes first: it is
untimed, works on a batch of up to 12 unlearned cards, and is never charted.

**How you answer** depends on the deck, decided from the answers (the first line of each back):

| Deck's answers | You… | Example |
|---|---|---|
| 8 or fewer different answers | tap one of the answer buttons | type chart: Immune / Resistant / Neutral / Weak… |
| every answer starts with a whole number | type it on the number pad (± for negatives) | base speeds, priority (−7…+5) |
| anything else | pick from 4 answers, then recall it without options and grade yourself | natures, items |

Answer positions are **shuffled for every card**, so you can't learn a position instead of the
answer. In button decks each answer keeps **its own colour** wherever it lands (Weak is always the
same colour), so you can find it at a glance. With four or fewer answers the buttons are big squares
in a 2×2 grid. The number pad's keys stay put.

**Built for speed.** Answers register the moment your finger touches the screen. A right answer
flashes the card green and the next card is already there. Only a miss stops: the right answer is
outlined in white, the one you tapped in orange, and the card shows the full answer. Tap anywhere to
go on. Nothing on the screen moves between cards; only the words change. On the number pad the
answer is checked as soon as you've typed as many digits as it has (tap ± *first* for a negative
number), so **Check** is only needed for a shorter wrong guess.

**A card's progress:**

1. **Right once.** A miss shows the answer and brings the card back 3 cards later; any miss starts
   the card over.
2. **Recalled.** Right a second time later in the session. (For pick-from-4 decks, the second time
   has no options: you say it, tap **Show answer**, then **Got it** or **Missed**.) The batch ends
   when every card is recalled.
3. **Learned.** Recalled cards are checked once at the start of your *next* Learn session. Come back
   later rather than straight away, so the check tests memory. Right = learned; wrong = back into
   the batch.

Progress is saved after every answer, so you can leave part-way. When **90%** of the deck is learned,
the deck page and the end-of-batch screen say it is **ready for timings**. Start the daily timings
from there. Learn stays available for the remaining cards and for new cards added to the deck.


**SAFMEDS** stands for **S**ay **A**ll **F**ast, a **M**inute **E**very **D**ay, **S**huffled.

### Step by step

1. On the deck page, tap **Start 1-minute timing**. There is no countdown or instructions
   screen: the deck is **shuffled** (every timing gets a fresh order), the first card appears at
   once, and the 60-second clock is running. **Unseen cards come first**: cards never seen in a
   timing, then the ones seen longest ago, in random order within each group. So a deck bigger
   than you can finish in a minute rotates through every card over a few days. The deck page
   shows "N not seen yet" or "all cards seen". (Not Yet practice is a plain shuffle.)
2. Look at the front and **respond out loud**: say the answer, name the note, read the word.
3. If you need to check, **tap the card** to show the back. Tap again to hide it.
4. Score it, with the buttons or by **swiping the card**:
   - **Correct** (or swipe **right**): you gave the right answer fluently.
   - **Not Yet** (or swipe **left**): wrong, hesitant, or you didn't know it. It's "not yet"
     fluent, not a failure.

   The card follows your finger and its border turns green or amber once the swipe is long
   enough to count. A short drag springs back and scores nothing. Swiping keeps your eyes on the
   card, which makes timings faster.
5. The next card appears straight away. **The clock does not stop for Not Yets.** Keep going.
6. At 0:00 the phone beeps and the results screen appears.

The screen stays awake during a timing. The counts so far are shown at the top right.

### Scoring tips

- Decide before you start what counts as correct (for example, "only the first answer counts" or
  "self-corrections within a second are fine"), and use the same rule every day.
- Hesitation is information. If you had to think about it, many teachers score it Not Yet.
- Don't skip cards. Every card you see gets scored.
- If a learner is timing themselves, they score honestly. If a partner is scoring, the partner
  taps the buttons while the learner answers.

### The results screen

- **Correct / min** and **Not Yet / min** are the frequencies charted for this timing.
- Below that are the raw counts and the actual time, e.g. *34 correct and 3 not yet in 60 s*.
- If the deck has an aim: **Aim 60 correct/min: 12 to go**, or **At aim ✓**. After 3 days in
  a row at aim you'll see a **Fluent** message.
- **Not Yet this timing**: every card you marked Not Yet in this timing, with its answer, so you
  can review them straight away.
- **Slowest correct this timing**: your three slowest correct cards and their times, shown when
  at least one took over 1.5 s.
- **Not Yet practice (N cards)** starts a practice on the deck's current Not Yet cards.
- **View chart** opens the chart. **Another timing** immediately starts a new shuffled timing
  (extra timings are fine; see best-of-day in [§5](#how-a-day-is-plotted)). **Done** returns to
  the deck.

### Not Yet practice

Every regular timing records which cards you got Correct or Not Yet. A card is a **Not Yet card**
when **more than 25% of its last 5 answers** in regular timings were Not Yet (for example 2 of
its last 5). As you get it right in regular timings, its old misses drop out of the last 5 and it
stops being a Not Yet card.

**Not Yet practice** drills only those cards:

- It's one minute like a normal timing, but the small set **reshuffles and keeps coming** for
  the whole minute, so each card gets several repetitions.
- The result is **compared with the deck's aim** and saved as a **practice timing**. It shows on
  the chart as a ◇ and in the timings list tagged *Practice*.
- Practice **never changes which cards are Not Yets**, and it isn't part of the main chart line,
  the celeration, the streak or the fluency check. Only regular timings measure progress; practice
  is where you build it.

Card tracking started in version 1.3.0, so Not Yet cards appear after your first regular timing in
that version.

### Finishing the deck early

If you answer every card before 60 seconds, the timing stops right there and frequency is
computed over the time actually used: 20 cards in 30 seconds is **40 per minute**, and the
results screen tells you the deck ran out. A deck should normally be big enough
that you **can't** finish it in a minute; see
[How many cards](STUDY_MATERIALS.md#4-how-many-cards).

### Stopping a timing

Press Back during a timing and the app asks **Stop this timing?** Choosing **Discard** throws the
timing away. It is not charted.

### Interruptions

The timer uses the phone's real elapsed time. If you leave the app mid-timing, the minute keeps
running, and when you return the timing will have ended normally with whatever you'd scored.
If Android closed the app while it was in the background, that timing is lost. Just start a new
one.

---

## 5. The Standard Celeration Chart

Open it from the deck page (**Standard Celeration Chart**) or from the results screen
(**View chart**).

### Reading the chart

| Element | Meaning |
|---|---|
| **Vertical axis** | **Count per minute** on a *multiply* (logarithmic) scale from 0.1 to 1000. Each heavy line is ten times the one below it. The small "5" marks the halfway point of each cycle. |
| **Horizontal axis** | **Successive calendar days**, 140 of them (20 weeks). Heavy vertical lines are **Sundays**, and day 0 is the Sunday on or before your first timing (the date is printed under the chart). |
| **● dots** (blue) | **Corrects** per minute. |
| **× marks** (red) | **Not Yets** per minute. |
| **Thin lines** | Connect successive days so you can follow the path. |
| **Short dash** under each day | The **record floor**: the lowest non-zero count that timing could record (1 ÷ minutes timed, so 1 per minute for a full minute). |
| A dot or × **below** the dash | A **zero** for that day. Zero can't sit on a multiply scale, so it is drawn just under the floor. |
| **Dashed lines** with a label (e.g. `×1.36`) | **Celeration lines**, the best straight-line fit for Corrects and for Not Yets. |
| **Green dashed line** labelled `aim N` | The deck's **aim**. |
| **◇ diamonds** (purple) | **Not Yet practice** timings (Corrects per minute; the best practice of each day). Not part of any line or celeration. |

**Tap any point** to see its details under the chart: date and time, Correct/min, Not Yet/min,
the raw counts, and whether it was at aim.

**Why a multiply scale?** Equal ratios look equal. Going from 5 to 10 per minute (doubling) is
the same height as going from 50 to 100. That makes learning look like a straight line, and it
means every chart can be compared with every other chart.

**Why a fixed shape?** The chart's proportions follow the paper SCC, so a line that doubles every
week (×2) always rises at about 34°. A steeper line means faster learning, whatever the skill.

### Celeration values

Under the chart, for example:

```
Correct:  ×1.36 per week (acceleration)
Not Yet:  ÷1.4 per week (deceleration)
```

- **×1.36** means the count is multiplied by 1.36 each week, so up 36% a week.
- **÷1.4** means the count is divided by 1.4 each week, so falling.
- **×1** (or ÷1) means no change.

Celerations are always written as **×** or **÷**, never as a fraction such as ×0.71.

The ideal is **Corrects accelerating (×)** and **Not Yets decelerating (÷)**.

With phase change lines (below), celeration is shown separately for each phase.

A celeration appears once there are **three days with a non-zero count** for that line in the
visible 140-day window (and, with phases, within that phase). Until then the app shows how many it has. Zero days are charted but left
out of the line, because a zero has no position on a multiply scale.

### Phase change lines

When you change what you're doing, for example splitting the deck, trying a new memory trick or
practising Not Yets every day, mark it on the chart:

1. Chart → scroll down to **Phase changes** → **Add phase change**.
2. Type what changed (optional), then tap **Starts today** or **Pick date…**.

A solid vertical line appears before that day, labelled with your note. Each side of the line
gets its own celeration line and its own values under the chart, so you can see whether the
change helped. The line also appears in the Sessions view, before the first timing on or after
that date. Long-press a phase change in the list to delete it. Phase changes are included in
backups.

### How a day is plotted

The daily chart shows **one point per calendar day**: that day's **best timing** (most corrects,
ties broken by fewer Not Yets). So if you do a practice timing and then a better one, the better
one is charted. Every timing is still kept and listed.

### Calendar days vs Sessions

The two buttons at the top switch views:

- **Calendar days** (default): the standard chart. Missed days show as gaps, which is
  intentional. Celeration is calculated here.
- **Sessions**: every timing in order, one per column, regardless of date. Useful for seeing
  every timing, including several in a day. No celeration is shown in this view, because
  celeration is change per *calendar week*.

### More than 140 days

When your record runs past 140 days, **◀** and **▶** buttons appear under the chart to page
through 140-day windows. The celeration shown is for the window on screen.

### The timings list

Below the chart, every timing is listed newest first, with date and time, Correct/min,
Not Yet/min, and the raw counts and duration.

**Long-press a timing to delete it**, for example a timing that was interrupted or scored by
mistake. This cannot be undone.

---

## 6. Making decisions from the chart

The chart exists so you can **change what isn't working**. A common routine:

1. **Set an aim**, a target frequency, in the deck editor (see
   [Setting aims](STUDY_MATERIALS.md#8-setting-aims)). It appears as a green line on the chart.
2. **Time once a day** for at least a week before judging.
3. **Look at the picture**, not single days. Day-to-day bounce is normal.

| What you see | What it usually means | What to try |
|---|---|---|
| Corrects ×, Not Yets ÷ (a "jaws" opening) | Learning well | Keep going |
| Corrects flat, Not Yets flat after 1–2 weeks | Stalled | Smaller deck, more practice between timings, or a different practice method |
| Corrects ×, Not Yets × too | Getting faster but sloppier | Slow down a little, practise the Not Yet cards untimed |
| Corrects ÷ | Too hard, or a motivation problem | Split the deck, go back to an easier deck, add a reward |
| Very high Not Yets from day 1 | Not ready for timed practice | Teach the cards untimed first, then start timing |
| Corrects at or near aim for 2–3 days | Fluent | Move on to the next deck; keep the old one for occasional review |

When you change something, **add a phase change line** on the chart (see
[Phase change lines](#phase-change-lines)). Celeration is then worked out separately before and
after the change, so within a week or so you can see whether it helped. If you changed the cards
themselves a lot, a new deck (for example *Times tables 6–9 v2*) is another option.

If Correct/min is low but there are few Not Yets, check the deck's **Slow cards**: those are the
cards to practise.

---

## 7. Import, export, sharing and backup

All file operations use Android's standard file picker. The app never asks for storage
permission and can only see the files you pick.

### Export one deck (to share it)

Deck page → **Export deck** → choose a location (Downloads, Google Drive, etc.) → **Save**.
This saves the cards only, without timings, as a small `.json` file you can email or share.

### Automatic backup (recommended)

Home → **Backup** → **Choose backup folder** → pick a folder → **Use this folder** → **Allow**.

- Pick a folder such as **Documents** or a folder you create. Android doesn't allow the
  Download folder itself. A Google Drive folder works if the Drive app is installed and
  appears in the picker.
- From then on the app writes `fluency-trainer-backup.json` (every deck and timing) to that folder
  whenever your data changes: after each timing and whenever you leave the app.
- It also keeps a dated copy for each of the last 7 days
  (`fluency-trainer-backup-2026-12-01.json` and so on), so a bad day can't overwrite your only
  copy.
- The home screen button shows whether automatic backup is on, and warns if the last backup failed.
  If it fails (for example because the folder was deleted), choose the folder again.
- An empty app never overwrites a backup.

### One-off backup file

Home → **Backup** → **Save a backup file…** → **Save**. Do this **before uninstalling**:
uninstalling an Android app deletes its data.

To restore, use **Import** on the home screen and pick the backup file.

### Import

Home → **Import** → pick a `.json` file. The app accepts:

- a single exported deck,
- a full backup (decks *and* their timings are restored),
- a list of decks, or
- a hand-written deck file (see the [file format](STUDY_MATERIALS.md#7-the-deck-file-format)).

If a deck in the file has the **same name as one you already have**, the app asks what to do:

- **Replace cards**: the existing deck gets the file's cards (and its aim, if the file has one)
  but **keeps its timings, chart and Not Yet history**. Use this when you've updated a deck.
  Timings included in the file are merged in, skipping any you already have.
- **Add as new**: the file's decks are added as separate decks alongside the old ones.
- **Cancel**: nothing is imported.

Card history follows each card's front text, so a card you didn't change keeps its record.

Decks with new names are always added as new decks.

To move to a new phone: back up on the old phone → copy the file over (cloud drive, cable,
email) → install the app on the new phone → **Import** the backup.

---

## 8. Using the app with several learners

The app has no user profiles. Some workable setups:

- **One device per learner**, the simplest option.
- **Shared device**: prefix deck names with the learner, e.g. *Sam – Times tables*,
  *Alex – Times tables*. Each deck keeps its own chart. Decks are sorted alphabetically, so each
  learner's decks group together.
- **Teacher setup**: build a deck once, **Export** it, and **Import** it on each learner's device.

---

## 9. Privacy and permissions

- Decks and timings are stored **only on the device**, in the app's private storage. Nothing is
  uploaded.
- The only network use is the **update check and download**. The app asks GitHub for the latest
  Fluency Trainer release and, if you choose, downloads it. No account, identifier, analytics or
  study data is sent. You can turn off the automatic check in About.
- Permissions:
  - **Internet**: update check and download only.
  - **Install apps**: to hand a downloaded update to Android's installer. Android still asks you
    to confirm every install.
- Android's cloud backup is **disabled** for this app, so turn on **automatic backup** (Home →
  Backup). The backup folder is one you choose, and the app can only see that folder.

---

## 10. Troubleshooting and FAQ

**The Start button is grey.**
The deck has no cards. Tap **Edit** and add some.

**My timing ended before the minute was up.**
You answered every card. Frequency was scaled to per minute. Add more cards (see
[deck size](STUDY_MATERIALS.md#4-how-many-cards)).

**There's no celeration value, just "needs 3 days…".**
Celeration needs at least three calendar days with a non-zero count in the visible window.
Several timings on the same day count as one day.

**Not Yets show no celeration even though I time every day.**
Days with zero Not Yets are left out of the line. That's good news: if most days are zero, you
probably don't need a Not Yet celeration.

**A day is missing from the chart.**
There was no timing that day. Gaps are part of a calendar chart.

**I did two timings today but only one is on the chart.**
The daily chart shows the day's best timing. Switch to **Sessions** to see both.

**Import failed: "No decks found".**
The file must contain a `"cards"` list of `{"front": …, "back": …}` items. Check the
[file format](STUDY_MATERIALS.md#7-the-deck-file-format).

**The update says "signed differently from the installed app".**
Your installed copy came from a different build (for example the very first test build). Back
up, uninstall, install the latest release from GitHub, then import your backup.

**"Couldn't check for updates".**
No internet connection, or GitHub was unreachable. Try again later. The app works fully offline.

**Can cards have pictures or sound?**
No, cards are text only. Unicode works, so you can use symbols (♩ ♯ ♭ → √ π ≤), accented and
non-Latin scripts, and emoji. See
[ideas for non-text skills](STUDY_MATERIALS.md#6-ideas-by-subject).

**Can I change the timing length?**
No, timings are always one minute, the SAFMEDS standard. A deck that runs out early produces a
shorter timing automatically.

---

## 11. Glossary

| Term | Meaning |
|---|---|
| **Precision Teaching (PT)** | A measurement system for learning: count observable behaviour per unit of time, chart it daily on a standard chart, and change instruction based on what the chart shows. |
| **SAFMEDS** | Say All Fast, a Minute Every Day, Shuffled: one-minute timed flashcard practice. |
| **Frequency** | Count per unit of time, here per minute. PT's basic measure, used instead of percent correct. |
| **Fluency** | Accurate *and* fast responding. Fluent skills are retained longer, hold up under distraction, and combine more easily into complex skills. |
| **Standard Celeration Chart (SCC)** | Chart with a multiply (log) vertical scale and calendar days across, with a fixed shape so every chart is comparable. |
| **Celeration** | Change in frequency per week, written as a multiplier (×1.5) or divisor (÷1.2). The slope of the line on the SCC. |
| **Acceleration / deceleration** | Celeration greater than ×1 (frequency rising) or written as ÷ (frequency falling). |
| **Record floor** | The lowest non-zero frequency a timing can show: 1 ÷ timing length in minutes. |
| **Aim** | The target frequency that indicates fluency for a skill. |
| **Learning picture** | The combined shape of the Correct and Not Yet lines, e.g. "jaws" (Corrects up, Not Yets down). |
| **Not Yet** | PT term for an error: a response that is not *yet* fluent. |
