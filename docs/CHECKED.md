# What was checked

29 December 2026, this public version, on Ubuntu 26.04 with a QEMU virtual machine (4 GB of memory, UEFI). Not on a real mini PC: an older build with the same programs runs there.

| What | Result |
|---|---|
| All programs from source: launcher, five in C, three in Go (the installer is one of them) | built |
| The launcher with `android-all.jar` from Maven Central | the same bytecode as with the local copy |
| System image and installation ISO, 2.65 GB | built |
| Installation from the ISO to an empty disk | done, the system starts |
| Services after the start: remote control, statistics, watchdog, keyboard, casting | running, no crashes |
| `make-stick.sh` from the release archive, starting with the two downloads | an ISO of 2.4 GB in about five minutes |
| Installing that ISO to an empty disk in English, the first start | done |
| No update server set | the update page is off, the box asks nobody |
| Update from version .1 to .2 over the network, a package of 1.8 MB with 3 files | downloaded, installed to the second slot, started |
| A deliberately broken update (`test/brk.py`) | after three tries of five minutes the box returned to the working slot by itself |

# What was not checked

- Secure Boot, sound, 4K, HDMI-CEC, Wi-Fi, Bluetooth remotes: a virtual machine has none of them.
- Updates from a server on the internet, only from one on the same computer.
- Processors other than Intel.
