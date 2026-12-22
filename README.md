<p align="center">
  <a href="../../releases/latest"><img alt="Latest release" src="https://img.shields.io/github/v/release/Virus7976/Obsi-Learn?style=for-the-badge&label=release&color=7C4DFF&labelColor=000000"></a>
  <img alt="Android 8 or newer" src="https://img.shields.io/badge/Android-8%2B-7C4DFF?style=for-the-badge&labelColor=000000">
  <img alt="Kotlin and Jetpack Compose" src="https://img.shields.io/badge/Kotlin-Compose-7C4DFF?style=for-the-badge&labelColor=000000">
  <a href="LICENSE"><img alt="Licence GPL-3.0" src="https://img.shields.io/badge/licence-GPL--3.0-7C4DFF?style=for-the-badge&labelColor=000000"></a>
</p>

<p align="center"><img src="docs/ecosystem/icons/obsilearn-large.png" width="128" alt="ObsiLearn icon"></p>

<h1 align="center">ObsiLearn</h1>

<p align="center">
  <b>Your video courses, from wherever they are. What you learn, in Obsidian.</b><br>
  Point ObsiLearn at a folder, a NAS, Google Drive or a feed. It finds the modules and lessons, keeps your place, and lets you highlight what the teacher says.
</p>

<p align="center">
  <a href="../../releases/latest"><b>Download the latest APK</b></a>
</p>

<!-- obsi-family:start -->
<p align="center">
  <a href="https://github.com/Virus7976/obsidian-web-clipper-YouTube-android-Private"><img src="docs/ecosystem/icons/obsitube.png" width="30" alt="ObsiTube"></a>
  <a href="https://github.com/Virus7976/obsiread"><img src="docs/ecosystem/icons/obsiread.png" width="30" alt="ObsiRead"></a>
  <a href="https://github.com/Virus7976/Obsi-Learn"><img src="docs/ecosystem/icons/obsilearn.png" width="30" alt="ObsiLearn"></a>
  <a href="https://github.com/Virus7976/Obsitime"><img src="docs/ecosystem/icons/obsitime.png" width="30" alt="ObsiTime"></a>
  &nbsp;&middot;&nbsp;
  <a href="https://community.obsidian.md/plugins/hours"><img src="docs/ecosystem/icons/hours.png" width="30" alt="Hours"></a>
  <a href="https://community.obsidian.md/plugins/clips"><img src="docs/ecosystem/icons/clips.png" width="30" alt="Clips"></a>
  <a href="https://community.obsidian.md/plugins/reel"><img src="docs/ecosystem/icons/reel.png" width="30" alt="Reel"></a>
  <a href="https://community.obsidian.md/plugins/spaced-writing"><img src="docs/ecosystem/icons/spaced-writing.png" width="30" alt="Spaced Writing"></a>
  <br><sub>Part of the <a href="#part-of-the-obsi-family">Obsi family</a>: four Android apps and four Obsidian plugins that share one vault.</sub>
</p>
<!-- obsi-family:end -->

<p align="center"><img src="docs/images/hero.png" alt="ObsiLearn: your courses, a highlighted transcript, and a course with its modules"></p>

---

## A closer look

<table>
  <tr>
    <td width="50%"><img src="docs/images/courses.png" alt="All your courses, with progress"></td>
    <td width="50%"><img src="docs/images/course.png" alt="Modules and lessons, found from the folders"></td>
  </tr>
  <tr>
    <td width="50%"><img src="docs/images/highlight.png" alt="Highlight what was said and add a note"></td>
    <td width="50%"><img src="docs/images/sources.png" alt="Add a course from anywhere"></td>
  </tr>
</table>

## How it works

1. **Add a course.** Tap **+** and pick where it is.
2. **Watch.** ObsiLearn finds the modules and lessons from the folders and the file numbers. It opens each lesson where you stopped.
3. **Highlight.** The transcript follows the video, word by word. Hold a word and drag to mark it. Add a note.
4. **Keep it.** One tap saves your highlights as a note in your Obsidian vault, with links back to the exact second.

## Where your courses can be

| | |
|---|---|
| **A folder on this phone** | Also an SD card, a USB stick, or any cloud app that shows its folders in the file picker. |
| **Google Drive** | Sign in with Google and pick a folder. |
| **NAS or cloud (WebDAV)** | Synology, QNAP, Nextcloud, ownCloud, pCloud, Koofr and more. Turn WebDAV on in your NAS first. |
| **Windows or NAS share (SMB)** | A shared folder on your Wi-Fi, like `smb://192.168.1.20/Courses`. |
| **Imperium PC hub** | The desktop hub on your PC. |
| **Web folder** | A web page that lists the files. |
| **Podcast or feed** | An RSS or Atom feed with audio or video. |
| **Video links** | Paste links to video or audio files. |
| **Shared from any app** | Share video or audio files to ObsiLearn from a file app, a chat or a download app. Several at once become one course. |

Any layout works: one folder of videos, a folder for each module, or a folder of many courses. Files that share a number (`03. Intro.mp4`, `03. Intro.pdf`) are one lesson. A subtitle file with the video's name is its transcript.

## Features

### Watch

| | |
|---|---|
| **Pick up where you left off** | Every course shows how far you are and what comes next. |
| **Offline** | Save a lesson, a module or a whole course on the phone: the full video, or the sound only. Sound only is much smaller. |
| **Listen with the screen off** | Lessons keep playing in the background and on the lock screen. |
| **Speed** | Play faster or slower, from the player. |
| **Skip quiet parts** | Jumps over pauses, so a lesson takes less time. |
| **Files with the lesson** | PDFs, slides and pages that sit next to a lesson open from that lesson. |

### Transcripts

| | |
|---|---|
| **From subtitle files** | `.srt` and `.vtt` files next to a video are read as its transcript. |
| **Make one** | For a lesson, a module or a whole course that has none. |
| **On the phone** | Free and offline. The speech model is fetched once. English, Spanish, French, German, Portuguese, Italian and Dutch. |
| **With your own key** | Faster and more exact. Works with OpenAI, Groq, or your own server. |
| **Word by word** | The word being said is marked as the video plays. |

### Obsidian

| | |
|---|---|
| **Your templates** | The same templates and vault setup as the other Obsi apps. |
| **Links to the second** | Each highlight links back to its exact moment in the lesson. |
| **One note per course** | Your progress lives in your vault, so it syncs with everything else. Nothing more is written. |
| **Both ways** | Tick a lesson in Obsidian, and ObsiLearn sees it. |
| **See every note** | Settings, then **Vault notes**, shows each note ObsiLearn wrote, and how many. |

A course note looks like this. Write your own notes under the last line, and ObsiLearn keeps them.

```markdown
---
type: obsilearn-progress
course: "Photography Basics"
lessons: 7
done: 1
progress: 14
tags:
  - obsilearn/progress
---

# Photography Basics

**1 of 7 lessons done** (14%)

## Seeing Light

- [x] [What light does](obsilearn://lesson/4be92e72f3ef468f) · 1 highlight
- [ ] [Golden hour](obsilearn://lesson/6bad8283db68f3ec)
- [ ] [Shooting in shade](obsilearn://lesson/5e0dc5acaf9a605c)
```

To keep these notes out of your searches: in Obsidian search, add `-tag:#obsilearn`. In Bases, filter on `type` is not `obsilearn-progress`. Or turn on **Keep out of search** in ObsiLearn, which adds the folder to Obsidian's Excluded files.

<!-- obsi-ecosystem:start -->
## Part of the Obsi family

<p align="center"><img src="docs/ecosystem/banner.png" width="880" alt="Four Android apps and four Obsidian plugins around one Obsidian vault. ObsiTube, ObsiRead, ObsiLearn and ObsiTime write into Obsi/ and your daily notes. Spaced Writing, Reel, Clips and Hours read them. GitSync on Android and Obsidian Git on your computer keep the notes the same."></p>

**Four Android apps and four Obsidian plugins. One vault, in plain markdown.**
Each app writes its notes into its own folder under `Obsi/` in your Obsidian vault. The plugins read them on
your computer. Nothing runs on a server, and every part works on its own.

| | Name | What it does | Get it |
|:-:|---|---|---|
| <img src="docs/ecosystem/icons/obsitube.png" width="40" alt=""> | [**ObsiTube**](https://github.com/Virus7976/obsidian-web-clipper-YouTube-android-Private)<br><sub>Android app</sub> | Watch YouTube and films with the words on screen. Highlight what is said and keep it as a note. | [APK](https://github.com/Virus7976/obsidian-web-clipper-YouTube-android-Private/releases/latest) |
| <img src="docs/ecosystem/icons/obsiread.png" width="40" alt=""> | [**ObsiRead**](https://github.com/Virus7976/obsiread)<br><sub>Android app</sub> | Read web pages, books and PDFs in a clean reader. Highlight them and clip them to your vault. | [APK](https://github.com/Virus7976/obsiread/releases/latest) |
| <img src="docs/ecosystem/icons/obsilearn.png" width="40" alt=""> | [**ObsiLearn**](https://github.com/Virus7976/Obsi-Learn)<br><sub>Android app<br><b>you are here</b></sub> | Your video courses from a folder, a NAS, Drive or a feed. Highlight what the teacher says. | [APK](https://github.com/Virus7976/Obsi-Learn/releases/latest) |
| <img src="docs/ecosystem/icons/obsitime.png" width="40" alt=""> | [**ObsiTime**](https://github.com/Virus7976/Obsitime)<br><sub>Android app</sub> | Track your time with one tap, rate how it went, and find it in your daily notes. | [APK](https://github.com/Virus7976/Obsitime/releases/latest) |
| <img src="docs/ecosystem/icons/hours.png" width="40" alt=""> | [**Hours**](https://github.com/Virus7976/Time-tracker-integration-)<br><sub>Obsidian plugin</sub> | The ObsiTime timer inside Obsidian. Start, stop, and read your days back like a diary. | [Plugin](https://community.obsidian.md/plugins/hours) |
| <img src="docs/ecosystem/icons/clips.png" width="40" alt=""> | [**Clips**](https://github.com/Virus7976/Obsi-Clips)<br><sub>Obsidian plugin</sub> | Puts the highlights that fit the note you are writing beside it, and brings back ones you forgot. | [Plugin](https://community.obsidian.md/plugins/clips) |
| <img src="docs/ecosystem/icons/reel.png" width="40" alt=""> | [**Reel**](https://github.com/Virus7976/2026-08-16_obsidian_plugin-movie-tracker_v1)<br><sub>Obsidian plugin</sub> | Tracks films and series. A film you watch in ObsiTube shows in its diary, with your quotes. | [Plugin](https://community.obsidian.md/plugins/reel) |
| <img src="docs/ecosystem/icons/spaced-writing.png" width="40" alt=""> | [**Spaced Writing**](https://github.com/Virus7976/obsidian-spaced-witing-repetition)<br><sub>Obsidian plugin</sub> | Spaced repetition by writing. The words and quotes you save in the apps come in too. | [Plugin](https://community.obsidian.md/plugins/spaced-writing) |

The four apps are built on one shared library, [obsi-core](https://github.com/Virus7976/obsi-core): one look, one vault setup, one review.

### How they work together

- **Highlight on the phone, use it at the desk.** Save a highlight in ObsiTube, ObsiRead or ObsiLearn. It lands in `Obsi/<App>/`. On your computer, **Clips** shows it beside the note you are writing.
- **Films go to Reel.** Watch a film in ObsiTube and keep a quote. **Reel** logs the day in its diary and shows your quotes on the film's page.
- **One timer, two screens.** Start a timer in ObsiTime. The entry goes into today's daily note, and **Hours** on your computer shows it running. Stop it on the computer and Hours asks Obsidian Git to push, so the phone has it when you open ObsiTime.
- **The timer peeks in every app.** While ObsiTime runs, ObsiTube, ObsiRead and ObsiLearn show it now and then. Tap it for Stop, Switch or Open ObsiTime.
- **One tap between apps.** Hold the bottom bar to switch apps, or swipe it sideways for the next one. A link shared to the wrong app is passed to the right one.
- **Set up once.** A new app offers "Set up like ObsiRead": the same vault and the same tags, in one tap. Your look, your saved words and your review are shared too.
- **Words you save, written about later.** A word saved in any app joins one vocabulary. **Spaced Writing** brings it into your list, and a review on either side sets the same next date.

### Sync

It is all plain markdown in your vault, so any sync that moves files works. With git, the apps and plugins
help each other:

- **On Android, [GitSync](https://play.google.com/store/apps/details?id=com.viscouspot.gitsync).** The apps ask GitSync to pull when one opens, and to push about 25 seconds after the last write. Four apps make one request. It turns itself on when the vault is a git repo (Settings › Obsidian › Git).
- **On your computer, [Obsidian Git](https://github.com/Vinzent03/obsidian-git).** Hours pushes a few seconds after you start or stop a timer.

How it avoids merge conflicts: [obsi-core/docs/gitsync.md](https://github.com/Virus7976/obsi-core/blob/main/docs/gitsync.md).
<!-- obsi-ecosystem:end -->

## Coming next

- Highlight inside a lesson's PDF or slides.

## Install

1. Download the newest `ObsiLearn-v*.apk` from [Releases](../../releases/latest).
2. Open it on your phone. Allow installs from your browser or file app if Android asks.
3. Later updates show inside the app, in Settings, then **Updates**.

## Privacy

Your courses stay where they are. ObsiLearn reads them from there, and only writes to your phone and your vault. There are no ads and no tracking. A transcript made with your own key sends the lesson's sound to the service you chose, and nothing else.

## Build

Needs JDK 21. The shared core is the `core/` submodule. On a PC with `../obsi-core` next to this folder, that copy is used instead.

```bash
git clone --recursive https://github.com/Virus7976/Obsi-Learn.git
cd Obsi-Learn
./gradlew :app:assembleDebug
```

Releases are built by GitHub when a `v*` tag is pushed. See `.github/workflows/release.yml`.
