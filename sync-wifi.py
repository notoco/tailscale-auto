#!/usr/bin/env python3
"""Copies the names of the phone's saved Wi-Fi networks into the app (over adb)."""
import re, shlex, subprocess

def adb(cmd):
    return subprocess.run(["adb", "shell", cmd], check=True, capture_output=True, text=True).stdout

names = set(re.findall(r"^\d+\s+(.+?)\s{2,}\S+\s*$", adb("cmd wifi list-networks"), re.M))
# Start from an empty list, so that networks forgotten on the phone disappear too.
adb("am broadcast -n 'local.tsauto/.WatchService$Import' --ez clear true")
for name in names:
    adb("am broadcast -n 'local.tsauto/.WatchService$Import' --es ssid " + shlex.quote(name))
print(len(names), "sieci")
