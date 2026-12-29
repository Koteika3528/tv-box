# Paths for all scripts; every script sources this file. Nothing here has to be edited, the variables come from outside:
#   TVBOX_WORK    stock files and everything that is built (30 GB free), default: work next to src
#   TVBOX_KEYS    signing keys, never commit them, default: keys next to src (tools/keys.sh makes them)
#   ANDROID_HOME  Android SDK with build-tools 36.0.0, platform android-36 and NDK 28, default: ~/android-sdk
#   TVBOX_LOCALE  language of the first start, default: en-US. The menus also know ru-RU
#   TVBOX_TZ      time zone until the box finds its own, default: Etc/UTC
SRC=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
W=${TVBOX_WORK:-$(dirname "$SRC")/work}; K=${TVBOX_KEYS:-$(dirname "$SRC")/keys}
SDK=${ANDROID_HOME:-$HOME/android-sdk}; BT=$SDK/build-tools/36.0.0; AJ=$SDK/platforms/android-36/android.jar
export TVBOX_WORK=$W TVBOX_KEYS=$K TVBOX_LOCALE=${TVBOX_LOCALE:-en-US} TVBOX_TZ=${TVBOX_TZ:-Etc/UTC}
