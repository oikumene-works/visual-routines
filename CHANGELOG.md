# Changelog

All notable user-visible changes are recorded here.

## 1.0.0

### Routines and history

- Pause several routines and continue each from its own saved step with
  the done and skipped marks intact. Paused routines appear first on Home.
- Turn on completion history for individual routines. Recording is off by
  default. Keep entries for 30, 90 or 365 days or until you delete the
  history. You can retry pending completions from Home.
- See recorded dates, monthly totals and consecutive days in a routine's
  calendar. On Home, select the clock with an arrow to open the combined
  calendar. Select a day to see which routines you completed.
- Copy a personal routine as well as an example. The copy starts with its
  own history turned off. Progress and recorded completions stay with the
  original.
- Give personal routines distinct names. If several share a name after
  an update, compare their steps and rename them or let the app number
  them. Each keeps its own progress and history.
- Choose from seven new images for your own steps, including keys, a wallet
  and a water bottle. You can restore a removed image before saving.

### Languages, accessibility and help

- Use the interface, examples and offline guide in [Finnish](docs/guide/fi.md)
  or [English](docs/guide/en.md). A paused example keeps its original
  instructions if you change the app language.
- Choose a TalkBack reading language for each personal routine. The app
  uses it for the step instructions, notes and built-in image descriptions.
- Hear clearer TalkBack announcements for step positions, image actions
  and the number of routines available to copy.
- Check whether a save succeeded and retry when needed. Optional technical
  error logging is off by default.

Codex implemented and tested changes and wrote these notes. The maintainer
made product decisions and listened to selected TalkBack trials. See
[how the TalkBack checks worked](README.md#how-we-checked-talkback-for-100).

## 0.3.0 - 2026-11-19

### Added

- Choose System, Light or Dark appearance, with Standard or Black (AMOLED)
  styling for dark appearance. Both choices are stored on the device.
- Keep the selected dark style while using Light; System applies it when the
  device switches to dark appearance.

### Fixed

- Match Android's launch screen to the selected appearance on Android 12 and
  later. On older versions, wait for the correctly colored app window instead
  of showing a mismatched starting preview.
- Keep the editor's active writing line above the keyboard, including short
  landscape layouts with large text.

- Keep a new routine's identity when restoring its editor after an uncertain
  save, so retrying the save updates that routine instead of creating a duplicate.
- Preserve stored image copies when recovery is uncertain, including when the
  routine catalog is missing and new routines are later saved. Normal successful
  removal of an image's last saved reference still permits deletion after editing
  finishes. Uncertain copies may remain until app storage is cleared or the app
  is uninstalled.
- Ignore wrongly typed saved progress during startup so intact routines remain
  accessible, without clearing the stored progress snapshot.

Codex implemented the changes and ran local and device checks, including
synthetic recovery cases. The operator selected the Appearance design
and confirmed the focused TalkBack listening checks on phone and tablet.
Validation covers the recorded cases, not every device or the frequency of
exceptional recovery conditions. A new F-Droid binary has not been validated.

## 0.2.0 - 2026-10-30

### Added

- Create an independent, editable personal routine from a bundled example.
  The original example and its progress stay unchanged.
- Send feedback through your email app or copy the project contact address
  from Settings.

### Unchanged Limitations

- Routine and image export/import remain unavailable.
- Feedback is handled on a best-effort basis; replies are not guaranteed.

This candidate was implemented and tested by Codex with operator-directed
wording and human TalkBack listening checks. Automated checks and those bounded
listening checks do not establish usability for every user or device.

## 0.1.0 - 2026-09-17

### Added

- Local creation, editing, ordering, and deletion of routines.
- One-step-at-a-time routine execution with previous, done, skip, pause,
  continue, reset, and completion behavior.
- Stable local routine and step identities with protected JSON migration.
- Optional notes and one optional bundled or locally selected image per step.
- Four CC0 bed-linen instructional images with recorded provenance.
- Local settings for bundled examples and routine-management visibility.
- Large-text-safe layouts, TalkBack semantics, and phone/tablet adaptation.
- Explicit no-cloud-backup policy with narrowly allowlisted Android
  device-to-device migration.

### Known Limitations

- The app does not provide routine or image export/import.
- There is no account, synchronization, remote editing, timer, reminder,
  text-to-speech feature, in-app camera capture, or completion history.
- Images are optional aids; some bundled routine steps have no image.
- F-Droid availability is not guaranteed until its independent review, build,
  and publication complete.
