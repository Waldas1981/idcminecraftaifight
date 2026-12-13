# Minecraft PvP AI — Fabric client mod

A configurable **Minecraft Java 26.3** practice mod with a rule-based sword/axe combat baseline, local hazard escape, read-only kit recognition, safe-gap consumables, and a manual movement override. It does **not** implement every PvP kit or promise human-level play. Current build and runtime limitations are listed below so that inventory recognition is not confused with specialist combat support.

> **Use only where automation is permitted.** AI is off by default. Remote-server automation is separately off by default. The mod does not bypass server rules or anti-cheat. Try it first in a private local practice world or on a server that has explicitly authorized it.

## Install and try it

Requirements: **Minecraft Java 26.3**, **Java 25+**, **Fabric Loader 0.20.1+**, and **Fabric API 0.169.0+26.3**.

1. Install Fabric Loader and Fabric API for Minecraft 26.3.
2. Download **[`minecraft-pvp-ai-0.3.1.jar`](https://github.com/Waldas1981/idcminecraftaifight/releases/tag/v0.3.1%2B26.3)** from the v0.3.1+26.3 release.
3. Put that jar, unchanged, in the same profile's `mods` folder as Fabric API.
4. Launch the profile and press **`[`** to open the dashboard.
5. Press **Scan kit**, then **Auto recommend** if you want the conservative preset. Start the AI explicitly; recommendations do not silently enable it.
6. Press **F8** or the dashboard's **EMERGENCY STOP** button to stop the AI. The dashboard hotkey and emergency-stop key can be rebound in Minecraft's Controls menu.

Build from source with a Java 25 JDK using `./gradlew build` (Windows: `gradlew.bat build`). Output: `build/libs/minecraft-pvp-ai-0.3.1.jar`. The 0.3.0 release is superseded; use 0.3.1 for unconditional manual-movement priority.

## Dashboard, permissions, and taking control

The dashboard has **Start AI**, **Emergency Stop**, **Scan kit**, **Auto recommend**, and a cycling **kit override**. The in-game HUD shows controller state, health, target distance, detected kit, and inventory counts. Movement, combat, and safety settings are saved immediately in `config/minecraft-pvp-ai.properties`.

**You can always move while the AI is running.** Physically held movement, sprint, or jump keys unconditionally take priority over AI steering; this is not configurable or disabled by recommendations. If you press a movement key, the mod passes through your movement inputs instead of forcing its own direction, although the combat controller may continue aiming and deciding attacks. F8 and the dashboard emergency-stop button stop the AI immediately. When the AI is off, paused, or stopped, movement keys are restored from the actual bound key state rather than held false by the mod. Mouse look remains separate.

The mod uses Minecraft's **current key mappings** for its dashboard and vanilla action paths. It does not read `options.txt`, request a controls file, or claim that keybinds control actions implemented by a separate bot framework. No external API or server bot is used.

The in-memory inventory snapshot reads **only the local player's hotbar/main inventory, armor, and offhand**. It refreshes when a screen opens, during periodic scans, and from the dashboard's **Scan kit** button. It retains occupied slot indices, item IDs, stack counts, and kit-relevant category counts for the current connection only; it does not store item components/NBT or write inventory contents to disk, and the snapshot is cleared when leaving the world. It never reads an open chest/container's slots, rearranges armor, inspects another player's hidden inventory, or accesses data through walls. Optional ground-drop approach is limited to a visible useful drop within 14 blocks, with an empty main-inventory slot and no visible active player or local hazard; vanilla/server pickup protection still decides whether anything is collected. It never clicks a container or forces pickup.

## What the kit scanner recognizes

Kit names and contents vary by server. Auto-detection is an **item-composition heuristic**, not proof of a server's rules. You can select an override from the dashboard when a kit is ambiguous. **Recognition is not the same as a completed kit strategy.**

| Detected profile | Signals used | Current behavior |
|---|---|---|
| Sword | Sword present | Sword/axe melee baseline: range, cooldown gate, aim, approach/retreat, strafe, optional falling-hit timing. |
| Axe / shield | Axe and shield present | Same melee baseline; uses an axe when a visible shield is actively blocking, then reassesses. Uses its own offhand shield conservatively. |
| UHC-style | Bow/crossbow, web, bucket, and blocks together | Recognized; survival and melee baseline only. No bow/crossbow attack, lava placement, or block-building strategy. |
| Potion | Several potion stacks | Recognized; supported **drinkable beneficial** effects and safe-gap healing only. No splash-potion aim/throw controller. |
| SMP / mixed | Totem + shield + pearls or several golden apples | Recognized; safe melee baseline and hotbar totem support only. |
| Crystal | End crystal plus obsidian or respawn anchor | Recognized; backs away from a nearby visible end crystal. No crystal/anchor placement, detonation, or crystal-combo automation. |
| Mace | Mace present | Recognized; no smash attack, wind-charge launch, or mace weapon controller. |
| Bow / crossbow | Bow or crossbow | Recognized; can make a short local dodge for a visible incoming arrow/trident, but does not aim or fire bows/crossbows. |
| No melee weapon | No supported sword/axe found | Does not pretend to have a weapon; keeps distance. |

The **Auto recommend** button selects conservative movement, reaction, spacing, safety, and inventory settings from the scan. It does not enable remote automation, and it does not unlock unimplemented kit mechanics. `AUTO_DETECT` can also be overridden manually. Different loadouts can classify differently on different servers.

## Implemented baseline

- **Observation:** selects the nearest alive, non-spectator player among client-rendered player entities (up to 32 blocks); sees visible held/offhand items, position changes, local terrain, and visible arrows/tridents/crystals only. It cannot know the opponent's hidden inventory, true intentions, health, cooldown, ping, or server state.
- **Opponent model:** short-lived heuristics for closing/retreating, circling, direction changes, jumping, visible shield use, and visible ranged use. These are uncertain tendencies, not learning or guaranteed prediction. Aim uses a very small capped lead from recent observed movement.
- **Movement:** strafing/circling with periodic side changes; approaches at an angle, holds a configurable range, retreats while consuming items or at critical health, sprints on approach, jumps only for optional spacing/collision recovery, avoids short locally visible blocked/unsupported/hazardous steps, and retries a different angle after collision. This is **local short-horizon route checking**, not full pathfinding.
- **Attack:** uses Minecraft's normal client attack mapping when a sword/axe is actually held, the target is visible, aim is aligned, range is within the baseline's 3-block heuristic, and attack cooldown is at least 92%. Server hit validation remains authoritative. It does not spam swings continuously.
- **Weapon choice:** scans the hotbar and selects sword/axe material tiers. It prefers the axe only while a target visibly has a shield raised; otherwise it prefers the sword. It does not score every enchantment, durability state, custom attribute, or server-specific weapon rule.
- **Safety and recovery:** recognizes a local cobweb, fire/lava/nearby magma or fire, a nearby visible end crystal, and an arrow/trident whose short linear path estimate may intersect the player. It tries an available sword to break a web; water is a fallback only if no sword is available and the local environment permits water. It can use a water bucket or fire-resistance potion for eligible fire/lava situations, backs away from a nearby crystal, and strafes away from an imminent visible projectile estimate.
- **Healing and defensive items:** uses hotbar golden apples, safe ordinary food, selected beneficial drinkable potions, and an offhand shield under conservative distance/health conditions. It retreats to create a gap before healing instead of intentionally eating at point-blank range. These choices do not predict final damage or guarantee safety.
- **Totem of Undying:** when enabled and a Totem is in the hotbar, equip it in the offhand if local health is **3 health points or less (1.5 hearts)**, or if the local inventory has **neither food nor any shield**. This is the confirmed fixed threshold/OR rule; it does not predict an opponent's exact next-hit damage. At the low-health threshold, it may replace an offhand shield (the shield is preserved in the Totem's former hotbar slot); otherwise it leaves an offhand shield alone. The previous selected hotbar slot is restored when safe. It does not move a Totem out of the main inventory automatically. A held Totem is single-use and cannot prevent every death cause.
- **Ground items:** approaches a useful client-rendered drop within 14 blocks only when no other active player is in the rendered entity set, no local hazard is active, and an empty main-inventory slot is available. No custom pickup packet is sent; standard game/server pickup and ownership rules apply.
- **Logging and failure handling:** state transitions are logged when enabled. Runtime controller errors release AI-held inputs and disable the controller.

### Movement techniques: mechanic vs. technique

- **Verified game mechanic:** sprinting changes movement speed and consumes hunger/saturation; jumping changes vertical movement and can combine with sprinting. Repeated jumps can be predictable and expose the player. The controller sprints for pursuit, not as a permanent input, and jump assist is optional and off by default.
- **Verified Java combat mechanic:** an attack while sprinting can produce extra knockback and end sprinting; that attack takes precedence over a critical hit. A critical hit requires a falling attack and several other conditions. The controller's fall-timing option only waits for a falling window—it does not guarantee a critical hit.
- **Community technique, not a special game rule:** W-tapping/S-tapping and spacing are player timing techniques often used to manage sprint state/knockback. The optional W-tap setting briefly releases forward/sprint after a **queued swing**, not a confirmed hit. It is off by default and has not been shown to improve results on this bot or any server. S-tapping and jump resets are researched but not implemented.
- **Counter-strafing / circling:** the mod changes its lateral direction based on observed movement and periodically changes sides. There is no claim of frame-perfect counter-strafing or guaranteed evasion.

## Java 26.3 mechanics and scope notes

The official 26.3 release notes describe the content update and SDL3 input changes; they do not announce a new PvP combat system. That does **not** prove that every server uses vanilla values: attributes, datapacks, plugins, custom items, latency, and anti-cheat can change outcomes.

| Mechanic | Research finding | Implemented response / limit |
|---|---|---|
| Attack cooldown | Java melee has a weapon-dependent cooldown; a low charge reduces damage. Around 84.8% charge is the threshold for critical, sweep, and sprint-knockback attacks. Bedrock and legacy/custom server combat differ. | Waits for 92% before queuing a melee swing. This is a controller heuristic, not a server-confirmed hit. |
| Attack range | Default Java survival melee reach is commonly documented as 3 blocks; attributes/components or server rules can change it. | 3-block distance heuristic plus line-of-sight/aim checks; not authoritative hitbox or latency prediction. |
| Criticals and sweep | Java criticals require falling and other conditions; sprint knockback has priority over a crit. Sword sweeps require their own conditions and can be undesirable in some situations. | Falling timing is optional; no special sweep attack logic. Vanilla resolves the actual hit. |
| Shield / axe | Java shields have a raise delay and directional protection; an axe can disable a raised shield. An opponent merely carrying a shield is not proof that it is raised. | Responds to observed blocking with a hotbar axe if available; switches back to sword after the visible block ends. It does not calculate shield cooldown/durability. |
| Knockback | Knockback is a game mechanic influenced by attack type, resistance, enchantments, and server rules. W/S tapping is a community technique, not the knockback mechanic itself. | Recomputes spacing from client-observed positions; no authoritative knockback or hit confirmation. |
| Mace | In Java, a mace smash needs a fall of at least 1.5 blocks; fall distance, enchantments, and the landing position change damage and risk. | Detection only. No mace or wind-charge attack, fall planner, or landing-risk controller. |
| Totem | It must be held in main/offhand to trigger, is consumed on use, and has exceptions such as void damage and `/kill`. | User-confirmed hotbar-to-offhand rule: at ≤3 health points, or when both food and shields are absent. A shield is preserved except at the low-health threshold; no incoming-damage prediction. |
| Cobweb | Webs slow movement. Sword is a fast breaker; whether water washes a web is version/data-pack dependent. The 26.3 wiki change history records a snapshot change and re-addition to the fluid-washed tag, so custom servers must still be treated as unknown. | Sword first; water fallback only when no sword is available and local water placement is allowed. No water is assumed to be universal. |
| End crystals | Visible crystals can explode when damaged; proximity and terrain/armor affect risk. Crystal PvP is kit- and server-specific. | Escapes from a visible crystal within a short local radius; no crystal placement, attacking, explosion calculation, anchor, bed, minecart, or totem-pop combo logic. |
| Arrows / tridents | Projectile motion is affected by velocity, gravity, drag, and server corrections. | A short (10-tick) linear arrow/trident estimate may trigger a lateral dodge. No bow aiming, crossbow charging, projectile lead, cover planner, or ping compensation. |
| Armor / enchantments | Armor, toughness, protection, durability, effects, attributes, and server damage rules affect outcomes. | Inventory scan recognizes item classes, not a full damage simulator or every armor enchantment/durability value. |
| Kit formats | Community kit names/loadouts are not universal; server rules and inventories differ. | Profiles are guesses from local item composition and are manually overrideable. Unsupported styles remain unsupported. |

Detailed kit categories (sword, axe, SMP, crystal, potion, UHC, cart, mace, spear, and vanilla) are useful vocabulary, not a promise that every server uses those definitions. The recognizer currently labels some of them from inventory signals; specialist cart, spear, bed, anchor, crystal, mace, ranged, and splash-potion play are not implemented.

## Threat-and-response guide

| Situation / recognition | Immediate behavior | Fallback and compatibility boundary |
|---|---|---|
| **Cobweb:** feet/body/head block is a cobweb | Stop melee targeting, aim at the web, break with a hotbar sword. | If no sword is in the hotbar, try a water bucket only if local water placement is allowed; otherwise keep trying to escape and report that no supported item is available. Custom server/block rules may differ. |
| **Repeated melee pressure / knockback:** opponent closes or recent positions change | Reassess range, use a changing lateral angle, avoid swinging outside the cooldown/range gate, and retreat at critical health. | No authoritative hit-event or combo detector; shield only when available and threat rules permit. Reposition after the next observation. |
| **Fire / lava / heat:** on fire, in lava, or adjacent to fire/magma | Move toward a locally safer direction; use an available Fire Resistance drink or water bucket where allowed. | Water is unavailable in evaporating-water environments; no guarantee against server-specific fluid rules. If no item exists, movement is the fallback. |
| **Crystal:** a visible End Crystal within about 5 blocks | Move away from the visible entity before normal combat decisions. | The mod does not estimate blast rays, armor, explosion knockback, or server protection; seek cover manually. It does not attack or place crystals. |
| **Shield pressure / axe:** target visibly uses a shield | If safe and available, choose a hotbar axe; reassess and return to sword after blocking stops. Avoid own shield use against a visible axe holder. | If no axe, reposition/wait; no repeated forced switch and no guarantee the axe hit connected or disabled a custom shield. |
| **Arrow / trident:** visible arrow/trident short path may pass close to player | Move laterally using the locally selected escape direction. | Linear prediction is short and can be wrong due to gravity, drag, latency, and corrections; no detection for every projectile class. Use cover manually. |
| **Hole, ledge, wall, corner:** the next two local movement samples lack support, intersect a block, or are hazardous | Reject that short route, try the strafe/reverse angle, and use collision recovery. | Not full pathfinding; no global escape-route search or guarantee against knockback from the server. Disable AI movement or take manual control at any time. |
| **Low health / depleted supplies** | Stop point-blank eating and create a gap before an available heal. With the option enabled, swap a hotbar Totem into the offhand at ≤3 health points, or when both food and shields are absent. | At ≤3 health points a shield may be swapped out but remains in the hotbar. Without a hotbar Totem, retreat/reposition is the fallback; no incoming-hit damage or server state is predicted. |
| **Ground item** | Approach a useful rendered drop within 14 blocks only with a free main slot, no active local hazard, and no other active player in the rendered entity set. | Vanilla/server ownership protection, pickup delay, or a full inventory may prevent collection; the AI does not force pickup. |

A situation not listed above may have no specialist response. In particular, crystal/anchor placement, traps made from blocks, lava placement, holes that are not in the local movement sample, potion splash timing, elytra/mace dives, and server-specific abilities are **not** implemented.

## Architecture

```text
MinecraftPvpAiClient   key mappings, tick hook, HUD, F8 emergency stop
PvpAiSettingsScreen    dashboard, scan/recommend controls, settings
InventorySnapshot      session-only local slot IDs/counts and profile signals
ClientPerception       rendered player selection and safe-state ground drops
OpponentModel          uncertain movement/visible-item tendencies
HazardAssessment       web, heat, visible crystals, short arrow/trident trajectory
MovementPlanner        spacing, strafe, sprint/jump decisions, local route checks
MeleeCombatController  sword/axe attacks, consumables, shield, web fallback, totem swap
PvpAiController        state priorities, manual input arbitration, logs, safe release
PvpAiConfig            persisted settings and recommendations
```

The controller is a priority state machine (pause/permission → immediate hazard → limited inventory safety action → safe healing/defence → melee spacing/attack → safe pickup/search). Utility is hand-coded rather than learned. No trained machine-learning model is included. A future model would need a resettable version-matched arena, logged state/action/reward data, held-out opponents, and controlled evaluation before it could be called an improvement.

## Repeatable testing

The repository contains kit-recognition and Totem-policy unit tests, plus a manual arena drill plan in [`docs/TEST_PLAN.md`](docs/TEST_PLAN.md). CI's `build` runs the tests and compiles the jar. **No Minecraft launch, PvP match, escape drill, win rate, survival time, hit rate, latency test, or performance measurement has yet been run.** Compilation and unit tests do not establish gameplay correctness.

## Research sources

Official and API sources:

- [Mojang: Minecraft Java Edition 26.3 release notes](https://www.minecraft.net/en-us/article/minecraft-java-edition-26-3) — version-specific release changes; absence of a combat change in the notes is not proof against server customization.
- [Fabric documentation: key mappings](https://docs.fabricmc.net/develop/key-mappings) — client key mappings and client tick usage.
- [Fabric Loader 0.20.1 release](https://github.com/FabricMC/fabric-loader/releases/tag/0.20.1) and [Fabric API 0.169.0+26.3](https://modrinth.com/mod/fabric-api/version/0.169.0+26.3).

Detailed mechanics references (community-maintained secondary references, checked for Java behavior; verify custom server rules independently):

- [Minecraft Wiki: melee attack and cooldown](https://minecraft.wiki/w/Melee_attack), [sprinting](https://minecraft.wiki/w/Sprinting), [jumping](https://minecraft.wiki/w/Jumping), and [knockback](https://minecraft.wiki/w/Knockback_(mechanic)).
- [Minecraft Wiki: shield](https://minecraft.wiki/w/Shield), [armor](https://minecraft.wiki/w/Armor), [interaction range](https://minecraft.wiki/w/Interaction_range), and [totem of undying](https://minecraft.wiki/w/Totem_of_Undying).
- [Minecraft Wiki: mace](https://minecraft.wiki/w/Mace), [cobweb](https://minecraft.wiki/w/Cobweb), [end crystal](https://minecraft.wiki/w/End_crystal), and [PvP kit categories](https://minecraft.wiki/w/PvP_kit).

## Build and gameplay verification

The source targets Minecraft Java **26.3**, Fabric Loader **0.20.1+**, Fabric API **0.169.0+26.3**, and Java **25+**. The current work is not in-game verified. Test only where you have permission, and share logs/config/version details if reporting a bug; do not send credentials.
