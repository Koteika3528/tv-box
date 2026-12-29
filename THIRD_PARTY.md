# Third-party parts / Чужие части

Nothing from this list is in the repository. You download it yourself or take it from images of Google.
Ничего из этого списка в репозитории нет. Это скачивается отдельно или берётся из образов Google.

| Part | Where from | Terms |
|---|---|---|
| LineageOS TV x86 21.0 | its own ISO | mostly Apache-2.0, the Linux kernel is GPL-2.0; some parts inside are proprietary (firmware, Widevine, libhoudini) |
| Google apps, Play Store, YouTube | MindTheGapps, emulator images | proprietary, terms of Google; may not be distributed |
| Chrome, TrichromeLibrary | emulator image of Android 16 | proprietary, terms of Google; may not be distributed |
| libhoudini | inside the base system | proprietary, Intel |
| GRUB | your Linux distribution | GPL-3.0 |
| busybox, e2fsprogs, util-linux, dosfstools, efibootmgr | the ISO of the base system | GPL-2.0 or later |
| android-all (Robolectric), only to compile | Maven Central | Apache-2.0 |
| golang.org/x/image, x/sys, x/text | fetched by Go for the installer | BSD-3-Clause |
| Go fonts (inside x/image) | the same | BSD-3-Clause |
| wallpaper video | your own | check its licence before you share the image |

**The finished ISO contains proprietary parts. Use it for yourself, do not publish it.**
**В готовом ISO есть закрытые части. Собирай для себя, не выкладывай.**

If you give the image to anybody anyway, the GPL also obliges you to offer the sources of the kernel, GRUB and busybox.
