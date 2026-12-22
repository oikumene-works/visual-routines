# Visual Routines Privacy Policy

Policy date: 2026-12-21

## Scope

This policy explains how Visual Routines 1.0.0 handles your data.
It also covers optional completion history and technical error logging.

The [0.3.0 policy](https://github.com/oikumene-works/visual-routines/blob/v0.3.0/docs/privacy-policy.md)
and [0.2.0 policy](https://github.com/oikumene-works/visual-routines/blob/v0.2.0/docs/privacy-policy.md)
continue to describe those versions.

## Data Stored On Your Device

Visual Routines stores the routines you create, including routine names,
steps, notes, order, selected image references, app-private copies of images
you select, and image descriptions. It also stores progress for unfinished
routines and local settings, including the error logging choice.
If you enable recording for a routine, the app stores the routine ID,
completion ID and local completion date for each recorded completion and
each saved completion awaiting recording. Routine text and selected
images may contain personal information if you choose to enter it. Selected
images are copied for offline use without changing the original files. Source
metadata is not kept in the normalized copies. Temporary import and recovery
files may be created while editing or saving.

## Collection And Sharing

The app does not transmit your routine data, image copies, progress, completion
history, pending completions or settings to the Visual Routines project,
advertisers, analytics providers, or another developer-operated service.
The current app has no app account, backend,
analytics, advertising, tracking, or Internet permission, and it integrates no
third-party data-collection service.

## Technical Error Logging

Technical error logging is off by default. You can enable or disable it in
Settings when editing is allowed. The app saves your choice. When enabled, it
writes predefined technical codes to the device's Android log for errors while
reading or saving routine data, identified problems restoring unfinished
progress, and technical image import or storage failures. The codes describe
the failure type or stage and the known result.
These entries contain no routine names, text, images, identifiers, file paths
or exception messages.

The app does not send these entries anywhere or create its own log file.
Disabling logging stops new entries from this feature but does not delete
earlier entries from Android's log or control logging by Android or other
software. Errors that occur while it is off cannot be added later by this
feature.

## Device-To-Device Transfer

Cloud backup is disabled. On supported Android versions, Android's device
migration can transfer routines, stored image copies, progress for unfinished
routines, completion history, saved completions awaiting recording and settings
to your new device. Android or the device migration service handles that
transfer. The app does not send the data to the Visual Routines project.

## Retention And Deletion

A routine remains on the device until you delete it in the app, clear the
app's storage, or uninstall the app.

The app saves progress separately for each routine.
When you finish a routine or discard an unfinished run, the app removes
its saved position and step marks. If removal fails, they may reappear.
Clearing app storage or uninstalling the app also removes this information.

The retention period you choose for each routine applies to recorded and
pending completions. It starts on the original completion date, even after
a device transfer. Expired entries are hidden and the app retries removal
if it fails. You can also keep entries until you delete them. Turning off
recording alone leaves existing entries subject to the same retention period.
You can delete a routine's history, including pending completions, or delete
pending completions separately.

An image copy can be removed after a successful change removes its last saved
reference and no editing draft needs it. Abandoned draft copies are removed.
Other saved copies are kept when their recovery status is uncertain, even if
the routine list is empty or new routines are saved. Uncertain copies can occupy
storage indefinitely. Clearing app storage or uninstalling removes all
app-private copies. Original images outside the app are unaffected.

Settings remain until you change them, clear app storage, or uninstall. Data
already transferred to another device must be removed separately on that
device.

## Local Security

Android's app sandbox protects the app-private files from ordinary access by
other apps. Visual Routines does not add its own encryption, so do not use
routine text as a secure vault for confidential information.

## Future Changes

This policy covers the current local-only app. If a future release adds
accounts, synchronization, remote routine management, or other network or data
processing, its maintainer must update this policy and the relevant user
disclosures before enabling or releasing that feature. This policy does not
describe or authorize features that are absent from the current version.

## Project Contact

For general feedback, email <visual-routines@oikumene.works>. On the **Feedback**
page, select **Open email app** to start a draft in your email app. You choose
whether to send it. Visual Routines does not attach routine content, images,
logs, or device identifiers. Sending email shares your sender address and
message with the maintainer and your email providers. Please leave out personal
or sensitive information. Replies are not guaranteed. This is not an emergency
or security service.

Project information and the private vulnerability-reporting route are at
<https://github.com/oikumene-works/visual-routines>.

Codex prepared this policy from the app implementation and validation records.
