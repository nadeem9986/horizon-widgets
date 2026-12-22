# Horizon — Android Widgets

A lightweight, Vanta Black AMOLED (`#000000`) Android widget suite built with pure Android SDK (`aapt2`, `javac`, `d8`, `apksigner` — zero Gradle overhead).

## Widgets Included

1. **Horizon System (`NothingWidgetProvider`)**
   - Dynamically detects **Device Model & SoC** (`Build.MODEL` / `Build.SOC_MODEL`) and **Display Refresh Rate** (`DisplayManager`).
   - Live **RAM**, **Storage**, **Battery & Temp**, and **Active CPU Cores** (`X/N ACTIVE`).
   - **GitHub-style CPU Core Grid**: 1 rounded square per core that gets progressively darker as each core works harder.
   - Smooth cubic ease-out in-widget bar fill animation on tap.

2. **Salah & Sky Tracker (`SalahWidgetProvider`)**
   - **100% Offline Astronomy**: Computes Fajr, Zohr, Asr, Maghrib, and Isha timings (Karachi 18°/18°, Shafi/Hanafi Asr toggle) and auto-resolves your city via `Geocoder`.
   - **Real Sun & Moon Textures**: Live solar horizon arc + Jean Meeus lunar phase disk.
   - **Time-Locked Prayer Ticking**: Prayers unlock only when their time arrives, with exact `AlarmManager` notifications + one-tap **Mark Prayed** action.
   - **7-Day Prayer Log Sheet**: Material You Vanta Black sheet with 144Hz animated sky arc, streak/completion stats, and read-only past history.

## Build
Update SDK paths in `compile_apk.py` and supply your own `debug.keystore`, then run:
```bash
python compile_apk.py
```
