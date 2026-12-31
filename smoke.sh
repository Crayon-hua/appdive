#!/usr/bin/env bash
set -eu
mkdir -p smoke
trap 'adb logcat -b crash -d > smoke/crash.txt' EXIT
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -W --ez ui_test true -n dev.appdive/.MainActivity
sleep 7
adb exec-out screencap -p > smoke/home.png
adb shell uiautomator dump /sdcard/view.xml
adb pull /sdcard/view.xml smoke/home.xml
grep -q '开始实时协助' smoke/home.xml
python3 - <<'PY'
import re,subprocess,xml.etree.ElementTree as ET
n=next(e for e in ET.parse('smoke/home.xml').iter() if '开始实时协助' in e.get('text',''))
x,y,a,b=map(int,re.findall(r'\d+',n.get('bounds')))
subprocess.check_call(['adb','shell','input','tap',str((x+a)//2),str((y+b)//2)])
PY
sleep 2
adb shell uiautomator dump /sdcard/view.xml
adb pull /sdcard/view.xml smoke/settings.xml
grep -Eq '共享整个屏幕和语音|暂时无法连接' smoke/settings.xml
grep -Eq '继续授权|重新检测|正在检测' smoke/settings.xml
adb exec-out screencap -p > smoke/disclosure.png
adb shell am force-stop dev.appdive



