#!/bin/bash
# pics.sh: 4K screenshots of the demo VM
. "$(dirname "$0")/../env.sh"; cd "$W"; rm -rf pics; mkdir -p pics; A="adb -s 127.0.0.1:5599"
P() { $A exec-out screencap -p > "pics/$1.png" </dev/null; }
K() { for k in "$@"; do $A shell input keyevent $k </dev/null; sleep 0.4; done; sleep 1.2; }
G() { $A shell "$1 >/dev/null 2>&1" </dev/null; sleep $2; }
G 'am start -n dev.kotik.tv/.Home' 3; K 3; P '01 Главный экран'
K 20 22; P '02 Приложение в фокусе'; K 20; P '03 Все приложения'; K 3
K 82; P '04 Быстрые настройки'; K 20 20; P '05 Быстрые настройки, громкость и обои'; K 4
G 'am start -n dev.kotik.tv/.Remote' 3; P '06 Обучение пульта'; K 3
G 'am start -n dev.kotik.tv/.Update; echo check > /data/data/dev.kotik.tv/files/cmd' 1; P '07 Поиск обновления, новая полоса ожидания'; sleep 8; P '08 Обновление системы'; K 3
G 'am start -a android.settings.SETTINGS' 3; K 20 20 20 20; P '09 Настройки'; K 3
G 'monkey -p com.android.vending -c android.intent.category.LEANBACK_LAUNCHER 1' 6; P '10 Google Play'; K 3
G 'monkey -p com.google.android.youtube.tv -c android.intent.category.LEANBACK_LAUNCHER 1' 12; P '11 YouTube'; K 3
ls -la pics; echo PICS-END
