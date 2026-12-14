# SkinSatchel for Minecraft 26.3 (Fabric)

By AverageCritter. Version 0.9.1.2. Licensed under MPL-2.0.

Caches your skin on Mojang or Ely.by accounts and reuses it offline.

## Build
JDK 25, then `./gradlew build` (Windows: `gradlew.bat build`). The jar is in `build/libs/`.
Or push this folder to a GitHub repository and download the jar from the Actions tab.

## Install
Put the jar, Fabric API and Cloth Config in your `mods` folder (Fabric Loader 0.20.1 or newer).

## Account gate
1. authlib-injector pointing at ely.by: Ely.by (another server: Unverified).
2. Offline-style UUID: Offline.
3. Mojang accepts the session token: Mojang.
4. Ely.by profile UUID matches yours: Ely.by.
5. Otherwise: Unverified, which uses the cache.

The button at the top right of the skin screen overrides this.

## Settings
Open from the skin screen or from Mod Menu: rotation mode, direction, speed, title and pause previews, background.

## Limits
- Ely.by uploads happen on the website; the mod opens the page.
- Offline skins are visible only to you.
- 64x64 skins only.
- With authlib-injector, Mojang username and UUID lookups may be redirected to the other service.
- The cached skin replaces your own player model, not the tab list head.
