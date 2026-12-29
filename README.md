# tv-box

[По-русски](README.ru.md)

Android TV for a small Intel computer (Celeron J3355/J3455, 4 GB of RAM): my own home screen, an installer on a USB stick, an infrared remote that can be taught, and updates that go back by themselves when a new version does not start.

LineageOS TV x86 21.0 (Android 14) is the base. The scripts take it apart, add Google apps and my programs, and build a system image and an ISO.

**No ready image here, and please do not publish yours.** It contains apps of Google and the ARM translator, which nobody but their owners may distribute. Here are only my sources, you get the rest yourself.

## What is mine here

| Folder | What |
|---|---|
| `launcher` | home screen, quick settings, video wallpaper, teaching the remote, update screen (Java, no libraries) |
| `image` | building the system image; services: sound output, updates, first start |
| `install` | installer on the stick: Go, draws straight into the framebuffer, no X and no Android |
| `ota` | update packages: `release.py` makes them, `apply.sh` installs into the spare slot |
| `irmapd` | learns buttons of an infrared remote (C) |
| `tvwatch` | ends programs that hang in the ARM translator (C) |
| `tvkeys` | layouts for an ordinary keyboard, hides the on-screen one (C) |
| `tvstat` | load, frames and temperature for the debug overlay (C) |
| `tvdial` | the box shows up in the YouTube app on phones, no account needed (Go) |
| `test` | installing and driving a virtual machine, screenshots, load |

The interface and most of the messages are in Russian.

## What was hard

**Stutter a minute after start.** Google services were ARM programs running through a translator. One of its threads wanted all the others to stop, they never did, and all of them called `sched_yield()` up to 177 thousand times a second. `tvwatch` counts these calls: at first it moves the program to one core, and if that does not help it ends the program and Android starts it again. The program on the screen is never touched. Later Google services were replaced with builds for Intel.

**Play Store that installed apps for minutes.** Google signs its TV store only with ARM libraries inside. The app stays as Google signed it, and the libraries for Intel from the same version lie beside it. [image/abi.sh](src/image/abi.sh) tells Android to use them.

**An update must not leave a TV black.** There are two copies of the system. The new version is written into the one that is not running, every file is checked, and GRUB gives it three tries. If Android does not come up, GRUB returns the old version without any help.

**`dd` in Android silently writes zeros past 1.8 GB.** That is why the system image is copied with `cp` and compared after that.

**Sound went to the wrong place.** The audio policy knows only a "speaker", and [image/audio.sh](src/image/audio.sh) points it at the HDMI screen that says it can play sound, or at the headphones.

## State

An older build with the same programs runs on my mini PCs with J3355 and J3455. This public version was cleaned from everything personal and checked in a virtual machine: see [docs/CHECKED.md](docs/CHECKED.md).

SELinux in the base system is always permissive. Widevine is L3, so paid services will not give the best quality. The box does not turn on from the network.

## Building

You need Linux, root for the image itself, 30 GB of disk and:

```
sudo apt install p7zip-full unzip squashfs-tools erofs-utils cpio curl xorriso mtools dosfstools \
  grub-efi-amd64-bin grub-common attr openjdk-21-jdk golang python3-pil ffmpeg
```

and Android SDK in `~/android-sdk`: build-tools 36.0.0, platform android-36, NDK 28.

1. Download LineageOS TV x86 21.0 for 64-bit machines (I used the build of 31.03.2026) and MindTheGapps 14.0.0 x86_64 ATV.
2. Run:

```
src/tools/keys.sh                             # once: your signing keys. Keep a copy, never publish
src/tools/prepare.sh LINEAGE.iso GAPPS.zip    # unpacks the stock parts
src/build-bins.sh                             # launcher and services
sudo src/image/all.sh 20270101.1 tv.iso       # system image and the stick
```

3. Write `tv.iso` to a USB stick (Rufus, GPT, UEFI). Turn Secure Boot off. **The installer erases the whole disk you choose.**

Everything lands in `work`, keys in `keys`. Other places: `TVBOX_WORK` and `TVBOX_KEYS`, see [src/env.sh](src/env.sh).

**Optional, in `work`:**

| | |
|---|---|
| `wp` | video wallpaper, made by `src/tools/wallpaper.sh YOUR_CLIP`. Without it the background is dark blue |
| `gp/x`, `gp/tubesky-x86` | Google services and store libraries for Intel, taken from the emulator images of Google (Android 14). Without them the ARM ones from MindTheGapps are used: it works, but slower |
| `gx36` | Chrome for Intel from the Android 16 emulator image |

## Updates

`sudo src/ota/release.py "What is new"` makes signed packages from all your earlier versions. Put `work/ota` on any web server and write its address into `keys/server` before building the image. A box asks the server only for files, it tells nothing about itself. Without an address the update screen says that updates are not set up, everything else works.

## Licence

My code is under MIT, see [LICENSE](LICENSE). Everything the build downloads or takes from other images has its own terms, see [THIRD_PARTY.md](THIRD_PARTY.md). Written with the help of Claude. Android, Google Play, YouTube and Chrome are trademarks of Google, the project is not related to it.
