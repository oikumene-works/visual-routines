# Visual Routines

Visual Routines is a free and open-source Android app for creating and
following simple everyday routines one step at a time.

[User guide in English](docs/guide/en.md) · [Käyttöohje suomeksi](docs/guide/fi.md)

Try **Change bed linen** to see how a routine works. Each step has a short
instruction. If you pause, you can pick up where you left off. You can
also read the guide offline in **Settings → User guide**.

Visual Routines is designed for everyday tasks. It provides no medical,
therapeutic, emergency, productivity, habit tracking or remote care services.

## Release Status

[F-Droid](https://f-droid.org/packages/io.github.ewoc2026.visualroutines/)
is the preferred place to install the app and check which version is
available. This source tree describes [changes for 1.0.0](CHANGELOG.md#100).
F-Droid builds, signs and distributes the app separately. This repository
does not publish APKs or Android App Bundles.

## Features

- Create a routine from scratch, copy an example or adapt one of your own
  routines. Editing the copy leaves the original intact.
- Add a note, an image or both to a step. Choose a picture from your
  device or one of the built-in images, such as keys or a phone.
- Mark a step done, skip it or go back. You can pause several routines.
  Each keeps its own place and step marks.
- Turn on completion history for the routines you choose. View a calendar
  for one routine or see all recorded completions together. You decide
  how long to keep them.
- Use the app and guide in English or Finnish. You can hide the examples,
  turn off editing and choose a light or dark theme.

## Privacy And Data

Visual Routines works offline. It has no account, backend, ads, analytics,
tracking or Internet permission. It stores routines, progress, settings and
copies of selected images on your device. Completion history and technical
error logging are off by default.

Cloud backup is disabled. Visual Routines has no export or import feature.
Android may transfer your data to another supported device. Check your
routines, images, saved progress and history on the new device before you
erase the old one. See the [privacy policy](docs/privacy-policy.md).

## Accessibility

Each instruction makes sense without its image. You can add a description
for screen readers if the image conveys extra information. The app supports
large text. For each of your own routines, you can tell TalkBack which
language to use for instructions and notes.

### How we checked TalkBack for 1.0.0

Codex independently planned and ran TalkBack trials. A recorder based on
scrcpy captured one action at a time. Codex listened to the recordings,
compared speech with accessibility focus and saved data, traced problems
in the code and checked fixes with fresh recordings.

On a Galaxy A36, Android exposed the right number of routines to copy.
Yet when Codex switched to the examples, the recording contained only
“Valittu” (“Selected”). Codex changed how the app announces the count.
On retest, focus stayed on the group button and TalkBack said
“Valittavana on neljä rutiinia” (“Four routines are available”) once.

The maintainer made product decisions and listened to selected cases.
In their view, testing at this scale would have been impossible if they
had needed to listen to every trial personally. These were development
checks on specific devices. No user study took place.

## Build From Source

The project uses Kotlin, Jetpack Compose, and the Gradle Wrapper. Android
Studio is optional. See [BUILDING.md](BUILDING.md) for the command-line toolchain
and validation commands.

## Project Contact

In **Settings → Feedback**, select **Open email app** or **Copy email address**.
You can also write to <visual-routines@oikumene.works>. Replies are not
guaranteed. For a public report, use
[GitHub Issues](https://github.com/oikumene-works/visual-routines/issues).
Please leave out personal or sensitive information. Use the private route in
[SECURITY.md](SECURITY.md) for a possible vulnerability.

## Contributing And Continuation

The current individual maintainer has accepted active, best-effort maintenance
of the upstream project and its F-Droid distribution. This does not promise a
support service, response times, a release schedule, or acceptance of every
report or contribution. Changes that improve source clarity, buildability,
accessibility, translations, documentation, or F-Droid metadata are welcome.

You can [contribute a translation](TRANSLATING.md) in plain text, even
one sentence at a time.

Read [CONTRIBUTING.md](CONTRIBUTING.md),
[CODE_OF_CONDUCT.md](CODE_OF_CONDUCT.md), [SECURITY.md](SECURITY.md), and
[MAINTAINERSHIP.md](MAINTAINERSHIP.md) before participating.

A willing successor may propose stewardship. Repository administration and
distribution identity are transferred only through an explicit agreement. If
no transfer is agreed, the GPL permits continued development in a fork, which
may need a new name and application id.

## License And Assets

The [GPL-3.0-or-later license](LICENSE) covers the application source
and documentation. The four bed-linen and seven everyday object PNGs
are dedicated to the public domain under CC0 1.0 as recorded in
[their provenance document](docs/bundled-image-provenance.md).

See [CHANGELOG.md](CHANGELOG.md) for release contents and known limitations.

Codex updated this README for 1.0.0 and prepared the bilingual guides
with the maintainer.
