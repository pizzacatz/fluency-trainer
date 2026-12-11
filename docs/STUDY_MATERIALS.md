# Creating study materials

Fluency Trainer ships empty on purpose: it works for any skill you can put on a card. This
guide covers how to design decks that produce good learning **and** clean, meaningful charts,
and how to build them quickly.

For operating the app, see the **[User guide](USER_GUIDE.md)**.

---

## Contents

1. [What a SAFMEDS deck is](#1-what-a-safmeds-deck-is)
2. [Rules for a good card](#2-rules-for-a-good-card)
3. [Designing the front and back](#3-designing-the-front-and-back)
4. [How many cards](#4-how-many-cards)
5. [Organising a skill into decks](#5-organising-a-skill-into-decks)
6. [Ideas by subject](#6-ideas-by-subject)
7. [The deck file format](#7-the-deck-file-format)
8. [Setting aims](#8-setting-aims)
9. [Changing a deck over time](#9-changing-a-deck-over-time)
10. [Building decks quickly](#10-building-decks-quickly)
11. [Example decks](#11-example-decks)
12. [Checklist](#12-checklist)

---

## 1. What a SAFMEDS deck is

A SAFMEDS deck is a set of cards, each asking for **one short, countable response**. In a
one-minute timing the learner goes through as many shuffled cards as possible, and the app counts
Corrects and Not Yets per minute.

The goal is not just "knows it" but **fluency**: answering accurately *without hesitation*. A
learner who answers every card correctly but takes four seconds each (15 per minute) is accurate
but not fluent. The chart shows the difference.

---

## 2. Rules for a good card

1. **One card, one response.** A card asks for a single, short answer: a word, a number, a name.
   "Name the three branches of government" is three responses; make it three cards, or test
   it differently.
2. **The answer takes about a second to say.** Long answers cap frequency and make scoring
   fuzzy. "Mitochondria → powerhouse of the cell" works; "Explain mitosis" doesn't.
3. **One correct answer, decided in advance.** If several answers are acceptable, put them all
   on the back (`to know (facts)` vs `to know (people)`), or narrow the front so only one
   fits.
4. **No give-aways.** The front must not contain or strongly hint at the answer. Watch for
   cognates, word order, and cards whose wording reveals which "kind" of answer is expected.
5. **Similar difficulty across the deck.** One deck mixing trivially easy and very hard cards
   gives a noisy chart. Split very different material into separate decks.
6. **Front says only what's needed.** Short fronts read faster. `6 × 7` beats
   `What is six times seven?`.
7. **The back is for checking, not studying.** It should be quick to compare with what you
   said. Keep it short; put any explanation in parentheses after the answer.

---

## 3. Designing the front and back

### Direction matters

Recognising and producing are different skills. `perro → dog` (read Spanish, say English) is
easier than `dog → perro`. Make **separate decks for each direction** rather than mixing them,
so each has its own chart:

- *Spanish verbs (es → en)*
- *Spanish verbs (en → es)*

### Learning channels

Precision Teaching describes each skill by its **input → output** channel. The app supports any
channel where something can be shown and the response can be scored:

| Channel | How to run it | Example |
|---|---|---|
| **See / say** (default) | Learner reads the front and answers aloud. | `7 × 8` → "56" |
| **See / write** | Learner writes answers on paper while tapping through. | Spelling: front `the plural of mouse` → back `mice` |
| **Hear / say** | A partner holds the phone and reads the front aloud; the learner answers. | Partner says "perro" → learner says "dog" |
| **See / do** | Learner performs an action. | `Point to the Ctrl key` → back `bottom-left` |
| **Think / say** | Free recall from a prompt. | `Name a prime between 20 and 30` → `23 or 29` |

Pick one channel per deck and keep it the same every day, because the channel is part of what's
being measured.

### Formatting tips

- **Unicode works everywhere**: × ÷ − √ π ≤ ≥ ½ ⅓ ° ² ³ ∑ → ♩ ♪ ♯ ♭ ♮, accented and
  non-Latin scripts (日本語, Ελληνικά, Русский, עברית, العربية), and emoji.
- **Front text auto-sizes**, so a single character shows huge and a short phrase still fits. Aim
  for under about 40 characters on the front.
- **Use the back for check details** in parentheses: `C4 (middle C)`,
  `estar → to be (state, location)`.
- **Front-only cards** are fine when the response is reading the front itself, as with sight
  words, letter sounds, or reading numbers aloud. Leave the back empty; the checker can see the
  front.

---

## 4. How many cards

**A deck should be bigger than the learner can finish in one minute, even at the aim.** If
learners regularly finish the deck, you're measuring the size of the deck, not the learner.

Rule of thumb: **deck size ≥ aim + 25%**. For an aim of 60 per minute, use at least 75 cards.
Many SAFMEDS users keep decks at 60–100+ cards.

If the deck is short:

- The app still works. If the learner finishes early, frequency is computed over the time used
  (20 cards in 30 s = 40 per minute), and the results screen tells you the deck ran out.
- **The skill has only a few items** (e.g. 26 staff positions)? **Duplicate the cards.** Paste
  the list two or three times. Because the deck is shuffled, duplicates simply mean each item
  comes up more than once a minute, which is fine for practice and measurement.
- **Combine related small sets**: treble and bass clef together, or two adjacent times tables.

---

## 5. Organising a skill into decks

### Slice big skills

Don't make one 400-card "all of Spanish vocabulary" deck. Make **slices** that can reach aim in a
few weeks:

```
Spanish: top verbs 1–60
Spanish: top verbs 61–120
Spanish: food & drink
Spanish: numbers 1–100
```

When a slice reaches aim, move on to the next one and occasionally re-time the finished slices
to check retention.

### Component before composite

Fluent complex skills are built from fluent components. Chart the components first:

```
Number reading (0–100)  →  Addition facts  →  Subtraction facts  →  Mixed + / −
Letter sounds  →  CVC words  →  Sight words  →  Sentence reading
Note names  →  Intervals  →  Chord names
```

If a composite deck stalls, check whether one of its components isn't fluent yet.

### Mixed review decks

Once several slices are fluent, a **mixed review** deck (a sample from each) checks that the
skills hold up when interleaved. Expect frequency to dip at first. That's normal.

### Naming

Put the scope and direction in the name. Adding `(aim N)` at the end also sets the deck's aim
automatically, which is handy for decks you share as files:

```
Times tables 6–9 (aim 60)
Sam – Dolch primer
Anatomy: bones of the hand (term → location)
```

---

## 6. Ideas by subject

| Subject | Front | Back | Notes |
|---|---|---|---|
| **Math facts** | `7 × 8` | `56` | Slice by table or by fact family; separate decks per operation, then a mixed deck. |
| **Number reading** | `4,307` | `four thousand three hundred seven` | Front-only works too. |
| **Fractions** | `½ of 18` | `9` | Or `0.75 = ? fraction` → `¾`. |
| **Sight words** | `because` | *(empty)* | Front-only; the learner reads the word aloud. |
| **Phonics** | `sh` | `/ʃ/ as in ship` | Letter-sound and digraph decks. |
| **Spelling** | `plural of mouse` | `mice` | See/write: learner writes, then taps. |
| **Foreign vocabulary** | `perro` | `dog` | One direction per deck. |
| **Verb conjugation** | `tener – yo` | `tengo` | One tense per deck. |
| **Music: note reading** | `Treble line 3` | `B4` | Text describes the staff position; see [example](examples/staff-note-names.json). |
| **Music: key signatures** | `3 ♯` | `A major / F♯ minor` | |
| **Music: intervals** | `C → G` | `perfect 5th` | |
| **Keyboard / typing** | `Home row, left ring finger` | `S` | Key-location drills. Typing speed itself is better measured in a typing tool. |
| **Science terms** | `mitochondria` | `site of cellular respiration` | Keep the backs short. |
| **Chemistry** | `Na` | `sodium` | Also `sodium → Na` as a second deck. |
| **Geography** | `Kenya` | `Nairobi` | Or `capital → country`. |
| **History dates** | `Magna Carta` | `1215` | |
| **Medical / legal terms** | `-itis` | `inflammation` | Word-part decks build big vocabularies fast. |
| **Programming** | `Python: length of list xs` | `len(xs)` | Syntax recall. |
| **Sign language / gestures** | `Sign: thank you` | `flat hand from chin outward` | See/do: the learner performs it. |
| **Professional exams** | `Normal adult resting heart rate` | `60–100 bpm` | Facts with one canonical answer. |

**Pictures, diagrams and audio** aren't supported, since cards are text. Workarounds: describe the
stimulus in words (staff positions, map regions), use Unicode symbols, or run a **hear/say** deck
where a partner reads the prompt aloud.

---

## 7. The deck file format

Decks are plain JSON (UTF-8). You can write them by hand, generate them with a script, or export
them from the app.

### Minimal deck

```json
{
  "name": "Chemical symbols",
  "cards": [
    { "front": "Na", "back": "sodium" },
    { "front": "K",  "back": "potassium" },
    { "front": "Fe", "back": "iron" }
  ]
}
```

### Full deck (what Export produces)

```json
{
  "format": "fluency-trainer-deck",
  "version": 1,
  "name": "Chemical symbols",
  "cards": [
    { "front": "Na", "back": "sodium" }
  ]
}
```

| Field | Required | Notes |
|---|---|---|
| `name` | recommended | Missing or blank becomes "Untitled deck". |
| `cards` | **yes** | A list of objects with `front` and `back`. |
| `cards[].front` | **yes** | Cards with an empty front are skipped. |
| `cards[].back` | no | May be empty or missing. |
| `learnMode` | no | Learn mode answer style: `"buttons"`, `"numeric"` or `"choice"`. Used only when it fits the answers; otherwise automatic (see below). |
| `format`, `version` | no | Written by Export; ignored on import. |

**Backs and Learn mode.** Learn mode grades the **first line** of the back; any further lines are
notes shown after answering. Put the bare answer on line 1 and notes below it:
`"Tough Claws\n(Steel / Psychic)"`, not `"Tough Claws (Steel / Psychic)"`. In pick-from-4 decks, a
note on line 1 shows up inside the options and can give the answer away. A deck with at most 8
different answers gets answer buttons; one where every answer starts with a whole number gets a
number pad (only the number is checked); anything else gets 4 options.

Leading and trailing spaces are trimmed. Files up to 10 MB are accepted.

### Several decks in one file

Either a bare list:

```json
[
  { "name": "Deck A", "cards": [ { "front": "1", "back": "one" } ] },
  { "name": "Deck B", "cards": [ { "front": "2", "back": "two" } ] }
]
```

…or an object with a `decks` list, which is the format of a full backup:

```json
{
  "format": "fluency-trainer-backup",
  "version": 1,
  "decks": [
    {
      "name": "Deck A",
      "cards": [ { "front": "1", "back": "one" } ],
      "sessions": [
        { "startedAt": 1764590400000, "corrects": 34, "notYets": 2, "durationMs": 60000 }
      ]
    }
  ]
}
```

`sessions` is optional. When present, those timings are imported with the deck. `startedAt` is
milliseconds since 1970-01-01 UTC, and `durationMs` is the counting time (normally 60000).

---

## 8. Setting aims

An **aim** is the frequency that signals fluency: fast enough that the skill is retained, holds
up under distraction, and is ready to combine with other skills. Aims in Precision Teaching come
from measuring fluent performers, so the most reliable aim is **what a fluent person does on
your deck**. Have a competent adult or older student do a timing on it.

Commonly used starting points for see/say SAFMEDS (adjust to the learner and the material):

| Material | Typical starting aim (correct/min) |
|---|---|
| Simple facts, single words, symbols | 40–60+ |
| Short phrases, longer terms | 30–40 |
| Not Yets | 0–2 |

Also consider:

- **Physical limits.** Young children speak more slowly, and motor difficulties lower
  achievable rates. Measure what's realistic.
- **Aims are hypotheses.** If a learner hits the aim but forgets the material a week later,
  raise the aim. If they meet the aim and use the skill well in real work, it was the right aim.
- **The aim sets the deck size** ([§4](#4-how-many-cards)).

Set the aim in the deck editor (**Aim**, correct per minute), or write it in the deck name as
`(aim 45)`, which also travels with exported deck files. The app draws it on the chart,
compares every timing with it, and marks the deck **Fluent** after 3 days in a row at or above
it.

---

## 9. Changing a deck over time

Editing a deck doesn't touch its past timings, but the chart assumes you're measuring the same
thing over time. Guidelines:

- **Small fixes** (typos, clarifying a back) are fine; edit in place.
- **Adding a few cards** to keep the deck bigger than the learner's rate is fine.
- **Updating a deck from a file**: re-import the updated file and choose **Replace cards**. The
  deck keeps its chart, and each unchanged card keeps its Not Yet history (cards are matched by
  their front text).
- **Changing how you practise** (same cards): add a **phase change line** on the chart instead of
  a new deck. Celeration is then shown separately before and after the change.
- **Big changes** (new material, a different direction, a different channel) are a new skill.
  Make a **new deck** (e.g. *Times tables 6–9 v2*), or export, edit and re-import. Each phase
  then has its own clean chart and celeration.
- **Retired decks**: keep them. Re-timing a finished deck every week or two checks retention.

---

## 10. Building decks quickly

### From a spreadsheet (fastest for big decks)

1. Put fronts in column A and backs in column B (Google Sheets, Excel, LibreOffice…).
2. Select both columns and **copy**.
3. In the app: **New deck** → **Paste many…** → paste → **Add**.

Spreadsheet copies are tab-separated, which the app reads directly. This also works with text
copied from tables in documents and web pages.

### Typed or pasted lists

In **Paste many…**, one card per line:

```
perro | dog
gato | cat
casa | house
```

Separators the app recognises: tab, `|`, ` = `, ` - `, `;` (details in the
[user guide](USER_GUIDE.md#the-deck-editor)). For sight words or other front-only cards, just
list the words one per line.

### Generated decks (scripts)

For systematic material such as math facts or conjugation tables, generate the JSON with a short
script and import it:

```python
import json
cards = [{"front": f"{a} × {b}", "back": str(a * b)}
         for a in range(6, 10) for b in range(2, 10)]
json.dump({"name": "Times tables 6–9", "cards": cards},
          open("times-6-9.json", "w", encoding="utf-8"),
          ensure_ascii=False, indent=2)
```

Copy the file to your phone (cloud drive, email, USB) and **Import** it.

### Sharing with others

**Export deck** produces a file anyone with Fluency Trainer can import. A teacher can build a
deck once and share it with a whole class. Exports contain cards only, never anyone's timings.

---

## 11. Example decks

Ready to import from [`docs/examples/`](examples/). Download a file to your phone, then
**Import** it:

| File | Cards | Shows |
|---|---|---|
| [`times-tables-2-9.json`](examples/times-tables-2-9.json) | 64 | A systematic, generated math-facts deck |
| [`addition-facts-0-10.json`](examples/addition-facts-0-10.json) | 66 | A component skill for later mixed decks |
| [`dolch-pre-primer.json`](examples/dolch-pre-primer.json) | 40 | A front-only sight-word deck |
| [`spanish-verbs-es-en.json`](examples/spanish-verbs-es-en.json) | 60 | One-direction vocabulary with disambiguating backs |
| [`staff-note-names.json`](examples/staff-note-names.json) | 26 | A non-text skill described in text; small, so consider duplicating it ([§4](#4-how-many-cards)) |

On GitHub, open a file and tap **Download raw file** (the download icon) to save it.

---

## 12. Checklist

Before the first timing on a new deck:

- [ ] Each card asks for **one** short response.
- [ ] Each card has **one** agreed correct answer, and the back shows it.
- [ ] No front gives away its answer.
- [ ] Cards are of **similar difficulty**.
- [ ] **One direction** and **one channel** for the whole deck.
- [ ] **Deck size ≥ aim + 25%** (duplicate cards if the skill is small).
- [ ] The **aim** is decided and entered in the editor or as `(aim N)` in the name.
- [ ] The scoring rule is decided (hesitations, self-corrections).
- [ ] The deck is named with its scope and direction.
