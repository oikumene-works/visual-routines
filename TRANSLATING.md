# Translate Visual Routines

**One sentence is enough to get started.** You can send a translation in
plain text. You don't need Android Studio, programming skills or a test
device. The maintainer and Codex handle integration, layout and TalkBack
checks.

## Find the words in context

Choose a task in the [English user guide](docs/guide/en.md) or
[Finnish user guide](docs/guide/fi.md). Each topic shows what people do,
the words they see and what happens next. For instance, the
[step notes example](docs/guide/en.md#step-notes--add-edit-or-remove-a-note)
explains where a note appears.

If you need the exact text of a message or the words a screen reader
speaks, tell us the task and the language you want to translate into.
You can ask for a small group of related texts with examples. You can
also send work in parts and leave a question beside an uncertain phrase.

## Send your translation

1. Name the language. Include the region or writing system if it matters.
2. Identify the screen or guide topic. Pair each original with your wording.
   Include the app version if you know it.
3. Paste your text into a [GitHub issue](https://github.com/oikumene-works/visual-routines/issues).
   Issues are public. You can also use [Project Contact](README.md#project-contact).
   Leave out personal routines, images and identifying details.

See the [contribution terms](CONTRIBUTING.md#licensing-and-assets) for how
the project can share your wording.

### Example message

The same button can appear on several steps. It has a short visible label.
Its spoken name tells the listener which step will get a note. This example
uses the app's existing Finnish translation.

```text
Finnish (fi) — routine editor, a step without a note

Button
English   Add note
Finnish   Lisää tarkennus

Screen reader label
English   Add note to step 3
Finnish   Lisää tarkennus askeleeseen 3

Use the current step number in place of 3.
```

Put the number where it sounds natural. We make sure it changes when the step moves.

## What you can translate

- **Interface and guide.** Use familiar words. Match button names in the guide
  to the ones on screen. For an error, explain what happened and what the
  person can do next. Keep any uncertainty about whether a save succeeded.
  We offer a new interface language when the complete in-app guide is also
  available in that language.
- **Spoken text.** Give the whole sentence, including any number or name.
  For plurals, show each form your language needs with a number that fits it.
  Tell us if a position such as “Step 2 of 5” would sound awkward when spoken.
- **Examples and pictures.** Keep one clear action per step. The instruction
  must work without the picture. Translate the picture's name and its short,
  neutral description separately. A screen reader can speak the description
  when someone reaches the picture. A step note is visible below the instruction.
- **A reading language for personal routines.** You can help with just the
  built-in image descriptions. Ask for the 11 pictures and the text that
  goes with each one. For example, *Keys* has the description “Two silver
  keys on a round key ring.” Send your descriptions in plain text, with
  the original picture names so we can match them. You can send a few at
  a time. Once all 11 are translated and checked, we can offer a reading
  language independently of the interface and guide. People write their
  own step instructions.

F-Droid descriptions, release notes and screenshots are separate.
You can contribute app text alone.

## What we check before release

The maintainer and Codex check every new language, whoever supplied the
translation. We check the parts that language supports.

- We check for missing text, unintended fallback to English, incorrect plurals
  and misplaced names or numbers. We check the layout on phones and tablets
  in both orientations at normal and 200% text size.
- We switch interface languages and resume a paused example. Buttons, step
  positions and done or skipped marks follow the interface. The example
  keeps its starting language, place and marks. Starting it again uses the
  current interface language.
- We check that personal copies keep the words they had when copied. Selecting
  a reading language tells TalkBack how to pronounce the instructions and
  supplies built-in descriptions in that language. It leaves the person's
  own writing intact.
- We check TalkBack focus, labels, reading order, announcements, instructions
  and image descriptions, including when the interface and routine use
  different languages. We assess clarity and pronunciation using TalkBack
  audio from a device. A person who speaks the language can give an
  additional listening review when available. That review is optional.

## Optional pull request

If you want to submit a complete change, follow
[Contributing](CONTRIBUTING.md) and [Building](BUILDING.md). Describe the
language, coverage and checks you ran. We still verify the result.

The [default resources](app/src/main/res/values) use English (`en`), the
final fallback. The [Finnish resources](app/src/main/res/values-fi) use
Finnish (`fi`). For a new interface language, use the appropriate Android
resource directory and language tag. Check the relevant files in both
languages. For a reading language alone, we handle the resource files.

- `strings.xml` contains controls, messages, screen reader text and image
  names and descriptions. `bundled_routines.xml` contains example names,
  steps and a step-specific image description.
- `routine_names.xml`, `history.xml`, `pending.xml` and `calendar.xml` cover
  name conflicts, completion history, pending entries and calendars.
- For the guide, supply the translated headings and text with the original
  links and emphasis. We generate `user_guide.xml` from the reviewed text.

In the example above, `add_note_accessibility_label` uses `%1$d` for the step
number. A placeholder such as `%2$s` holds text. Move placeholders as needed,
keeping their numbers and types. Preserve formatting and line breaks.
Leave `translatable="false"` entries alone. Flag shared strings that need
different translations in different contexts.

Keep resource names, step order and permanent routine, step and image IDs
intact so saved progress stays with the right action. We handle the language
choices in the app, [Android's language list](app/src/main/res/xml/locale_config.xml),
date patterns, speech rules and the separate `interface_language_tag` and
`example_content_language` settings.

Codex wrote this guide from the app's English and Finnish resources and
the maintainer's decisions about translation and testing.
