<h1 align="center">tv-box</h1>
<p align="center">Turns a cheap Intel mini PC into an Android TV box: my own home screen, an installer on a USB stick, updates that go back by themselves.</p>
<p align="center"><a href="https://github.com/Koteika3528/tv-box/releases/latest"><b>Download</b></a> · <a href="#make-your-own-stick">Make your own stick</a> · <a href="#what-was-hard">What was hard</a> · <a href="docs/CHECKED.md">What was checked</a> · <a href="README.ru.md">По-русски</a></p>

<p align="center"><img src="docs/home.jpg" width="820" alt="Home screen"></p>

It runs on computers like Celeron J3355 and J3455 with 4 GB of memory, and drives a 4K TV. LineageOS TV x86 21 (Android 14) is the base. My scripts take it apart, add the programs below and build a system image and an installer.

<p align="center">
<img src="docs/panel.jpg" width="405" alt="Quick settings"> <img src="docs/apps.jpg" width="405" alt="All apps">
<img src="docs/setup.jpg" width="405" alt="Installer, the first page"> <img src="docs/install.jpg" width="405" alt="Installer">
</p>

## What it does

- **Home screen** for a remote control: tiles you choose, quick settings on one button, video wallpaper, icon packs. Java, no libraries, 80 KB.
- **Installer** that starts from the stick in seconds, draws straight into the framebuffer and needs two presses.
- **Updates in two slots.** The new version goes to the slot that is not running, every file is checked, and if Android does not come up, the boot loader returns the old version.
- **Any infrared remote** can be taught button by button. USB and Bluetooth remotes work at once.
- **Casting from the YouTube app** on phones, no account needed.
- English and Russian, the language is chosen on the first page of the installer and in Android settings.

## Make your own stick

One command, about five minutes, nothing to compile:

1. Download [tv-box-1.0.tar.gz](https://github.com/Koteika3528/tv-box/releases/download/v1.0/tv-box-1.0.tar.gz) and unpack it on Linux.
2. Download LineageOS TV x86 21.0 for 64-bit machines and MindTheGapps 14.0.0 x86_64 ATV.
3. Run:

```
sudo apt install p7zip-full unzip squashfs-tools erofs-utils cpio curl xorriso mtools dosfstools \
  grub-efi-amd64-bin grub-common attr python3-pil ffmpeg
./make-stick.sh LINEAGE.iso GAPPS.zip
```

4. Write `tv-box.iso` to a USB stick (Rufus, GPT, UEFI), turn Secure Boot off and start the computer from it. **The installer erases the whole disk you choose.**

30 GB of free space are needed. The language of the first start is set with `TVBOX_LOCALE=ru-RU`, English is the default.

**Why there is no ready image:** it would contain apps of Google and an ARM translator, which only their owners may distribute. Please do not publish yours either.

The home screen also works on its own: [tv-box-launcher-1.0.apk](https://github.com/Koteika3528/tv-box/releases/download/v1.0/tv-box-launcher-1.0.apk) for Android TV 14. Quick settings that need system rights work only inside the image.

## What is inside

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


## What was hard

**Stutter a minute after start.** Google services were ARM programs running through a translator. One of its threads wanted all the others to stop, they never did, and all of them called `sched_yield()` up to 177 thousand times a second. `tvwatch` counts these calls: at first it moves the program to one core, and if that does not help it ends the program and Android starts it again. The program on the screen is never touched. Later Google services were replaced with builds for Intel.

**Play Store that installed apps for minutes.** Google signs its TV store only with ARM libraries inside. The app stays as Google signed it, and the libraries for Intel from the same version lie beside it. [image/abi.sh](src/image/abi.sh) tells Android to use them.

**An update must not leave a TV black.** There are two copies of the system. The new version is written into the one that is not running, every file is checked, and GRUB gives it three tries. If Android does not come up, GRUB returns the old version without any help.

**`dd` in Android silently writes zeros past 1.8 GB.** That is why the system image is copied with `cp` and compared after that.

**Sound went to the wrong place.** The audio policy knows only a "speaker", and [image/audio.sh](src/image/audio.sh) points it at the HDMI screen that says it can play sound, or at the headphones.

## Building from source

Besides the packages above you need `openjdk-21-jdk golang` and Android SDK in `~/android-sdk`: build-tools 36.0.0, platform android-36, NDK 28. The same `make-stick.sh` in a copy of this repository builds the programs first and makes your own signing keys. Keep a copy of `keys` and never publish it.

**Optional, in `work`:**

| | |
|---|---|
| `wp` | video wallpaper, made by `src/tools/wallpaper.sh YOUR_CLIP`. Without it the background is dark blue |
| `gp/x`, `gp/tubesky-x86` | Google services and store libraries for Intel, taken from the emulator images of Google (Android 14). Without them the ARM ones from MindTheGapps are used: it works, but slower |
| `gx36` | Chrome for Intel from the Android 16 emulator image |

## Updates

`sudo src/ota/release.py "What is new"` makes signed packages from all your earlier versions. Put `work/ota` on any web server and write its address into `keys/server` before building the image. A box asks the server only for files, it tells nothing about itself. Without an address the update screen says that updates are not set up, everything else works.

## State

An older build with the same programs works on my mini PCs. This public version was built by the command above from two clean downloads and installed in a virtual machine, see [docs/CHECKED.md](docs/CHECKED.md).

SELinux in the base system is always permissive. Widevine is L3, so paid services will not give the best quality. The box does not turn on from the network.

## Licence

My code is under MIT, see [LICENSE](LICENSE). Everything the build downloads or takes from other images has its own terms, see [THIRD_PARTY.md](THIRD_PARTY.md). Android, Google Play, YouTube and Chrome are trademarks of Google, the project is not related to it.

## Contact

I take on work like this: Android images and launchers, Linux systems for small computers, updates that cannot brick a device. Telegram [@kotik3528](https://t.me/kotik3528). Bugs go to [Issues](https://github.com/Koteika3528/tv-box/issues).

<sub>Written with the help of Claude.</sub>
