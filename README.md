# Human PvP — Crystal & Totem (Fabric 26.3)

A **client-side only** Minecraft Fabric mod that plays crystal PvP and totem
handling *like a human*: every click, slot switch, camera turn and swing is
randomised between a min and max delay, the inventory GUI is opened and clicked
through with realistic pauses, and the camera eases towards each aim point
with mouse jitter instead of snapping.

No server component, no packets sent beyond what a real player would send —
it works on any server, including anarchy servers. Follow the rules of the
server you play on.

## Features

Open the in-game click GUI with **`]`** (ESC also closes it). Sections on the
left, toggle cards on the right, every toggle persists to disk.

### Crystal (technique toggles)
| Module | What it does |
| --- | --- |
| **Hitcrystaling** | Sword hit pops them into the air, obsidian + crystal drops under the airborne hitbox |
| **D-Tap** | Hit, one crystal midair, second detonation before they land |
| **Butterfly** | D-Tap variant: second obsidian + crystal midair using the first blast's knockback |
| **Faceplacing** | Crystal aimed at the upper section of their hitbox |
| **Ledging** | Crystals an opponent above you by placing obsidian near the ledge edge |
| **Rainbow Anchoring** | Respawn-anchor knockback/crater combos on a midair target |
| **Double Anchoring** | Two rapid anchor cycles to mimic D-Tap damage |
| **Chainpopping** | Keeps crystaling while their totem is down or they just re-equipped one |

### Advanced
| Module | What it does |
| --- | --- |
| **Air Placing** | Shortens the pause between technique cycles for a more aggressive pace |
| **Th3bes Anchor** | Ledge + face-crystal until they pop, then anchor on your obsidian |
| **Double Handing** | Keeps a totem in the main hand as well as offhand |
| **Safe Anchor** | Places a blast shield between you and your own anchor |
| **Retoteming** | Opens the inventory GUI like a real player and moves a fresh totem to the offhand with human delays |

### Defensive
W-Tapping, Totem Tapping, Jump Timing, Pearl Flashing, Auto Shield,
Firetick, Firefighting, Topblocking, Blocking Off — sprint resets timed
around your own swings, jumps timed to incoming hitcrystals, pearl-flash
i-frames after a hit, shield raised when a crystal appears next to you,
stepping into fire for refreshed i-frames, extinguishing fire near your
opponent, and covering your own obsidian so it can't be crystaled.

### Utility
Low Ground, Gear Check (Blast Protection IV / totems / gapples / pearls /
shield warnings on the HUD), Auto Gapple, Container Guard, Pearl Out,
Dig Down.

### Settings
Sliders for every humanised delay: reaction, place, break, slot switch,
attack CPS window, camera turn speed and crystal range. All values are
randomised between the min and max on every action.

## HUD
While playing, the top-left shows the enabled modules, live crystal-engine
and totem-routine status lines, and gear warnings. It hides while the click
GUI is open.

## Building

Requirements: **JDK 25** (Minecraft 26.3).

```bash
./gradlew build        # Windows: gradlew.bat build
```

The jar lands in `build/libs/humanpvp-1.0.0+26.3.jar`.

Offline / no-Maven environments can use the bundled TeaVM-wasm javac
pipeline instead (stubs in `build26/stubs` encode the 26.3 API surface):

```bash
node tools/compile.mjs     # -> build26/classes (+ mixin annotation patch)
```

## Installing

1. Install [Fabric Loader](https://fabricmc.net/use/) ≥ 0.20.1 for Minecraft **26.3**.
2. Drop `fabric-api` (0.169.0+26.3) and `humanpvp-1.0.0+26.3.jar` into your `mods` folder.
3. Launch the game, join a world/server, press **`]`**.

## Config

`config/humanpvp.json` stores every delay and module state; it is written
when you close the GUI and on game shutdown, and loaded on startup.

## Notes

- Client side only — there is nothing to install on the server.
- Timings are intentionally imperfect: no two actions repeat the same delay.
- The mod never talks to other players' clients; totem state of opponents is
  inferred from what is visible to you (offhand polling), like a spectator
  would see it.
