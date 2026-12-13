# Minecraft PvP AI (Fabric client mod)

A **Fabric client mod** for **Minecraft: Java Edition 26.3** and Java 25+. It provides a configurable **sword/axe PvP practice controller**. Press **`[`** in-game to open the settings screen. Enable **Autonomous AI** there; once the screen is closed, the mod takes over aiming and vanilla movement/attack/use key mappings so no keyboard input is needed during the fight. A prebuilt, versioned `.jar` is available from the [v0.2.0+26.3 release](https://github.com/Waldas1981/idcminecraftaifight/releases/tag/v0.2.0%2B26.3).

> **Use only where automation is permitted.** The AI is off by default, and automation on remote servers is separately off by default. The setting is an explicit opt-in; it does not bypass server rules or anti-cheat. Test first in a local practice world or a server that has authorized bots.

## Target and dependencies

| Component | Version |
|---|---|
| Minecraft | Java Edition **26.3** (“Wilderness Bound”) |
| Java | **25** or newer |
| Fabric Loader | **0.20.1** or newer |
| Fabric API | **0.169.0+26.3** |
| Fabric Loom | **1.19.4** |

The project uses the named Minecraft classes used by Fabric's 26.3 API sources; it intentionally does not add a Yarn mappings dependency. Minecraft 26.3 moved input handling to SDL3, so the settings key uses the 26.3 SDL3 scancode for `[` rather than depending on GLFW key constants. It is not a Bedrock mod and is not advertised as compatible with 26.4 or other Minecraft versions.

## Install the Fabric mod (.jar)

1. Install a Minecraft Java Edition **26.3** Fabric client profile with Fabric Loader **0.20.1+**.
2. Install Fabric API **0.169.0+26.3** into that profile's `mods` folder.
3. Download **`minecraft-pvp-ai-0.2.0.jar`** from the [v0.2.0+26.3 GitHub release](https://github.com/Waldas1981/idcminecraftaifight/releases/tag/v0.2.0%2B26.3).
4. Put the downloaded mod jar in the same profile's `mods` folder. Do not unzip it; leave the Fabric API jar alongside it.
5. Launch the 26.3 Fabric profile. In a world, press **`[`**. Configure the AI and turn **Autonomous AI** on, then close the screen. Press `[` again or reopen the settings and turn it off to stop.

The AI and remote-server automation are both off by default. Use automation only where it is permitted; the mod does not bypass server rules or anti-cheat.

### Build from source

To build instead of downloading the release jar, install a Java 25 JDK and run:

```sh
./gradlew build
```

On Windows use `gradlew.bat build`. Gradle downloads the game and build dependencies on the first build. The Fabric mod jar is `build/libs/minecraft-pvp-ai-0.2.0.jar`. For a development client, Loom normally provides `./gradlew runClient`.

The config is stored at `.minecraft/config/minecraft-pvp-ai.properties` (or the active launcher's equivalent config directory). The settings screen saves changes immediately.

## Source tree

```text
.
├── build.gradle
├── gradle.properties
├── settings.gradle
├── gradlew / gradlew.bat
├── gradle/wrapper/
├── src/main/java/dev/arena/minecraftpvpai/
│   ├── MinecraftPvpAiClient.java
│   ├── ClientPerception.java
│   ├── PvpAiConfig.java
│   ├── PvpAiController.java
│   ├── MovementPlanner.java
│   ├── HazardAssessment.java
│   ├── MeleeCombatController.java
│   ├── OpponentModel.java
│   └── PvpAiSettingsScreen.java
└── src/main/resources/
    ├── fabric.mod.json
    └── assets/minecraft_pvp_ai/lang/en_us.json
```

## Controls and settings

The **`[`** key opens (and toggles closed) the settings screen. The key is registered in Minecraft's Controls menu and can be rebound if the keyboard layout does not produce the expected bracket key.

The screen exposes:

- AI on/off, difficulty/aim turn rate, tactical reaction delay, and preferred melee spacing.
- Circle-strafing, optional jump assist, pursuit sprinting, hotbar weapon selection, and optional falling-hit timing.
- Golden-apple healing, regular hotbar food (with several risky vanilla foods excluded), food/health thresholds, and offhand shield use.
- Helpful drinkable potions (fire resistance, healing, strength, and speed) plus optional water-bucket escape where the environment permits water placement.
- Remote-server automation permission (off by default) and debug HUD / decision logging.

When the AI is active, it pauses and releases its simulated controls whenever a GUI is open, the player is unavailable, or a remote server is not opted into. It only chooses targets among other player entities currently rendered by the client; it does not reveal entities through walls. The AI does not automate menus, matchmaking, shops, or inventory/armor rearrangement.

## What is implemented

| Area | Status | Behavior / boundary |
|---|---|---|
| Perception and target selection | **Implemented*** | Chooses the nearest alive, non-spectator player among client-rendered entities, up to 32 blocks away. It does not infer unseen players or filter teams. |
| Aim | **Implemented*** | Smoothly turns toward the target's eye position, with a turn-rate limit selected by difficulty. A line-of-sight and aim-alignment check gates attacks. |
| Movement | **Implemented*** | Alternates left/right circling; closes distance outside the preferred range; backs away when crowded, critically low, or consuming food/potions. Collision recovery and a local escape vector respond to fire, lava, nearby fire/magma, and cobwebs. This is not pathfinding or edge avoidance. |
| Combat | **Implemented*** | Uses the vanilla attack key path, waits for a near-full Java attack cooldown, and uses a conservative 3-block melee-distance heuristic. It selects a hotbar sword or axe by material tier, preferring an axe when the target holds a shield. Optional falling-hit timing waits through an airborne ascent and attacks on a falling window; vanilla still decides whether a swing is critical. Copper weapons are included. |
| Defense and recovery | **Partial*** | Uses hotbar golden apples and regular food while excluding several risky vanilla foods, and recognizes drinkable fire-resistance, healing, Strength, and Speed potions by their effect components. It can place a hotbar water bucket for fire/lava escape only where the effective environment attribute allows water, and attacks a detected cobweb with a sword when available. Offhand shield use is limited to nearby non-axe threats at low health. All item choices are conservative heuristics, not full inventory management. |
| Opponent adaptation | **Partial heuristic*** | Counts whether the opponent tends to close, retreat, or circle, then adjusts spacing slightly or counters a lateral tendency. This is a short online heuristic, not a trained model. |
| Configuration, logs, recovery | **Implemented*** | Properties file, in-game settings, state HUD, transition-only decision logs, and fail-safe input release/disable on a runtime exception. |
| Navigation and other PvP styles | **Future** | No pathfinding, cliff/edge avoidance, crystal PvP, bows/crossbows, splash/lingering potion throws, pearls, tridents, spears, mace/crystal combos, building, armor swapping, totem management, or server-specific combat rules. |

\* Status describes source completeness only; no runtime behavior is claimed as verified in this workspace.

### Movement controller: how the techniques become code

- **Spacing and pursuit:** target distance is compared with the selected preferred distance (default 3.1 blocks). The controller advances when outside a tolerance band and backs up when too close. If recent observations say the target often closes distance, the preferred range moves outward slightly.
- **Strafing/circling:** the controller holds one lateral vanilla movement key, switches sides periodically, and uses a small count of the opponent's observed lateral movement to choose the other direction. It does not claim to perform frame-perfect counter-strafing.
- **Sprint management:** sprint is held during pursuit, not intentionally during close-range attacks. A sprinting attack can add knockback and terminate sprinting, so the simple controller avoids sprinting in its close-range band rather than trying to time repeated sprint resets.
- **Jumping and critical hits:** jump assist is optional and deliberately coarse. When falling-hit timing is enabled, attacks are deferred while the player is rising and may be queued during a falling window once cooldown and aim checks pass. It does not schedule or initiate a jump specifically for a crit, model every crit-blocking condition, or promise critical hits; vanilla/server rules decide the result.
- **Knockback and recovery:** after knockback changes the distance, the spacing controller pursues again. It can move away from locally detected fire/lava/magma and attacks a cobweb while escaping, with a recovery jump where appropriate. Recovery is still local and heuristic: there is no route planner, hazard prediction, or edge/cliff avoidance.
- **Aim and attacks:** yaw/pitch move by a bounded amount each tick. A swing is queued through the vanilla attack mapping when distance, visibility, aim alignment, weapon, and cooldown checks all pass. It does not fabricate attack packets or claim to bypass reach checks.
- **Projectiles and dodging:** not implemented. Current lateral movement may incidentally avoid some shots, but it has no projectile detection, trajectory prediction, or dodge evaluation.

## Research notes: confirmed mechanics vs implementation assumptions

### Combat and movement mechanics survey

| Topic | Confirmed Java behavior / tactical consequence | Current AI behavior |
|---|---|---|
| Weapon damage | A fully charged, unenchanted sword's base damage varies by tier: wooden/golden 4, stone/copper 5, iron 6, diamond 7, netherite 8; swords use 1.6 attacks/second ([melee attack](https://minecraft.wiki/w/Melee_attack), [copper sword](https://minecraft.wiki/w/Copper_Sword)). Axes generally trade slower recovery for harder single hits and can disable shields ([copper axe](https://minecraft.wiki/w/Copper_Axe)). Actual damage also depends on attack attributes, cooldown, enchantments/effects, armor and toughness. | Selects by material tier and shield context; does not calculate expected post-armor damage or compare enchantments/durability. |
| Timing and cooldown | Java's attack cooldown reduces undercharged damage. About 84.8% charge is the documented threshold for critical, sweep and sprint-knockback attacks ([attack cooldown](https://minecraft.wiki/w/Attack_cooldown)). | Queues vanilla attacks at 92% charge; no custom damage or attack packet. |
| Reach and line of sight | The normal Java entity-attack range is 3 blocks by default, but attack-range components/attributes and server configuration can change it. Vanilla also validates the actual hit. | Uses a 3.0-block range heuristic plus line-of-sight; the server remains authoritative. |
| Critical hits | A normal critical hit must connect while falling and also obey cooldown and other state conditions; Java critical hits add 50% to base melee damage. Sprinting changes the hit into a sprint-knockback attack instead ([melee attack](https://minecraft.wiki/w/Melee_attack), [sprinting](https://minecraft.wiki/w/Sprinting)). | Optional falling-hit timing defers attacks during ascent and permits them while descending after cooldown/aim checks. It does not initiate a jump or promise a critical hit. |
| Sprinting / knockback | Sprinting increases travel speed; sprint-attacks add knockback and end the sprint. Knockback changes spacing and can move either player into/out of range. | Sprint only while pursuing; the next spacing plan reacts to the new distance. No precise sprint-reset timing or velocity prediction. |
| Shields / armor / healing | Shields block many frontal attacks after a raise delay, but axes can disable them. Armor, toughness and protection enchantments reduce damage; food, golden apples, and potions have use times and item effects. | Uses an offhand shield only against a nearby non-axe threat at low health; can eat hotbar golden apples/regular food and drink selected beneficial potions. No armor swap or totem logic; splash/lingering potions are not thrown. |
| Strafing / opponent tracking | Lateral movement changes the opponent's view and attack alignment; repeating the same direction is predictable. | Alternates circle direction and weakly counters an observed lateral tendency. It does not model human reaction or network latency. |
| Projectiles | Bow/crossbow/projectile attacks require projectile-specific launch, travel-time, gravity and target-motion handling; an aim-at-current-position rule is not sufficient. | Not implemented; lateral movement is incidental, not a deliberate projectile dodge. |
| Terrain / elevation / hazards | Obstacles, ledges, water, fire, fall risk, uneven ground and vertical separation affect reach, movement and survival. | Detects local fire/lava/magma and cobweb hazards and chooses an escape direction; can try Fire Resistance, water-bucket placement, or cobweb attacks. No pathfinding, edge avoidance, hazard map, or deliberate high-ground planner. |
| PvP styles | Sword/axe melee, shield play, ranged, potions, pearl use and crystal-style combat have different timing, item and risk rules. Java combat is not Bedrock combat. | Sword/axe melee remains the only combat profile. A few drinkable potion and hazard-recovery actions are item support, not full potion PvP; other styles remain extension points. |

The numbers above describe ordinary vanilla Java item/mechanic references, not a promise for a custom server. The official 26.3 notes do not announce a combat-system rewrite; item components, attributes, plugins/mods, datapacks, and server rules can still alter the outcome.

### Movement tactics: when they help and where they fail

| Technique | Useful when | Risk / limitation | AI translation |
|---|---|---|---|
| Lateral strafe / circle | Close-range tracking, reducing a straight-line approach, and forcing the opponent to keep adjusting aim. | A fixed direction becomes predictable; circling into blocks or edges can be worse than a straight retreat. | Alternate the side on a timer and bias toward the side opposite a detected opponent orbit; collision recovery flips the side. |
| Sprint pursuit | Closing an open gap or catching a retreating target. | Consumes hunger/saturation; sprint-attacks trade damage timing for knockback and cancel sprint. | Sprint only while outside the preferred-distance band, not as a permanent close-range input. |
| Spacing / retreat | Staying near the useful melee band; retreat can buy time for food or prevent a low-health trade. | Backpedaling can lose pressure or walk off an edge; there is no edge detector yet. | Advance when too far, back up when crowded, and retreat while consuming items or when critically low. |
| Jump / crit positioning | A properly timed falling hit can be a critical in Java; jumps can also clear a small obstruction. | Jumping at the wrong phase is not a crit, predictable hopping is easy to read, and low ceilings/ledges can punish it. | Optional coarse jump assist; falling-hit timing can wait through ascent, but does not start jumps or model every critical-hit condition. |
| Knockback response | Re-acquiring range after a hit, especially if pushed away from the target. | The same knockback can push a player toward hazards or break line of sight; latency affects observed positions. | Recompute spacing from the next client observation; no momentum or server-latency model. |
| Terrain / elevation | Cover can break projectile line-of-sight; high ground can improve visibility and change vertical aim/reach. | Chasing blindly around corners, water/fire/fall hazards, and confined spaces requires path and hazard planning. | Local heat/cobweb escape checks are implemented, but terrain routing and ledge avoidance are still future work. |
| Projectile dodge | Irregular lateral changes can make a shot harder to lead. | A fixed circle is still predictable; proper dodging needs projectile tracking and travel-time prediction. | No projectile recognition or deliberate dodge yet. |

Java's modern attack cooldown dates from post-1.8 combat and differs from Bedrock's combat rules. 26.3 also changes input handling to SDL3, but its official release notes do not describe a PvP combat rewrite. The mod targets only Java 26.3 and does not attempt to auto-detect custom “1.8-style” server rules.

### Confirmed for Java Edition

- Minecraft 26.3 is the “Wilderness Bound” Java release. Its official notes focus on the content drop and do not announce a PvP combat-system rewrite. That is not proof that every server or datapack uses vanilla combat values.
- Java melee attacks use an attack cooldown: undercharged hits do less damage. The attack-cooldown reference documents a threshold of about **84.8%** for critical, sweep, and sprint-knockback attacks. This mod waits until **92%** before queuing an attack as a conservative controller threshold; vanilla/server rules still decide the actual outcome.
- A Java critical hit requires a falling hit and has other conditions; sprint-knockback attacks take precedence over crits. Swords have higher attack speed and sweep behavior; axes deal more damage per committed hit and can disable shields. Copper swords/axes exist in this version family and are considered by hotbar selection.
- Default Java survival entity attack range is **3 blocks**; attributes and item attack-range components can change it. This implementation's 3.0-block distance test is a vanilla default heuristic, not a substitute for the server's authoritative hitbox/range test.
- Shields have a raise delay and can be disabled by axe attacks. Sprinting increases travel speed but consumes food/saturation and an attack while sprinting produces a different knockback tradeoff. Armor, toughness, enchantments, effects, and item attributes alter dealt/received damage; this controller does not calculate a prediction of final damage.

### Assumptions and scope boundaries

- The initial mode assumes ordinary survival-style Java melee combat and a cooperative practice target. A server can change item components, reach, cooldowns, protection, teams, or anti-cheat policy.
- “Difficulty” currently changes aim turn rate; reaction delay changes how often the tactical movement plan is refreshed. A 0 ms setting means every client tick (nominally 50 ms at 20 TPS), not sub-tick decisions. These are hand-designed control settings, not calibrated human reaction distributions.
- The opponent model sees position changes only. It cannot reliably know attack cooldown, attack intent, shield-use state, armor enchantments, ping, or server-side hidden state.
- The mod drives the local client through vanilla movement, item-use, and attack input paths. It has not been measured against server anti-cheat or validated against every server-side configuration.

## Architecture

1. `MinecraftPvpAiClient` registers the `[` key, client tick, and debug HUD.
2. `PvpAiConfig` loads/saves the properties file and validates values.
3. `ClientPerception` selects a target from client-rendered player entities.
4. `OpponentModel` tracks short-term distance and lateral movement tendencies.
5. `HazardAssessment` detects local fire/lava/heat and cobweb conditions and proposes a short escape vector.
6. `MovementPlanner` produces pursuit, spacing, strafe, sprint, and recovery decisions.
7. `MeleeCombatController` handles hotbar weapons, food, supported drinkable potions, shield, water-bucket/cobweb recovery, attack timing, and the vanilla attack-key click.
8. `PvpAiController` coordinates the modules, assesses hazards even when no opponent is visible, smooths aim, applies controls, and releases inputs on unsafe/error states; `PvpAiSettingsScreen` exposes configuration.

The planner is a priority-ordered threshold state machine: safety/pause, local hazard escape, target search, emergency consumables/cobweb recovery, healing/food, shield, then pursue/space/circle and obstacle recovery. Safety gates win over combat actions. This is easier to inspect and tune than reinforcement learning without a resettable, version-exact training arena and measured data. No language model or reinforcement-learning model is used in the tick loop. A future learned policy should propose high-level actions offline; timing-sensitive aim, collision, and input control should remain in the game-side controller.

## Adding more PvP styles

Keep each style behind a `CombatProfile`/strategy interface that consumes a shared immutable observation and returns a proposed movement/combat action. Then:

1. Add its settings to `PvpAiConfig` and the screen.
2. Add a profile implementation without moving Minecraft input writes into the opponent model.
3. Validate item components, attack range, cooldowns, and use timing for the exact target version.
4. Add isolated arena scenarios and compare against the sword/axe baseline before enabling the profile by default.

Suggested order: refine item selection and hazard recovery, add ranged bow/crossbow and projectile dodging, then consider splash/lingering potion throws and specialized crystal or other server-specific styles. Those additions are roadmap items, not current features.

## Training and evaluation plan

No matches have been run and no win rate, accuracy, or training result is claimed. Once built, evaluate in a repeatable private arena with fixed gear, food, terrain, and starting distance. Record each match manually or with a separate authorized test harness; do not compare runs with different kits or server rules.

| Scenario / baseline | What it tests |
|---|---|
| Stationary target at 2, 3, and 5 blocks | Aim, range gate, approach/retreat transitions, attack cooldown behavior |
| Human strafes left/right on a fixed 32-tick rhythm | Lateral tracking and side adaptation |
| Human circles consistently in one direction | Whether opponent tendency changes the chosen strafe side |
| Aggressive melee pursuit | Retreat/spacing and survival with/without shield and golden apples |
| Shield user with axe available | Weapon preference and shield interaction |
| Flat arena, then a small obstacle arena and a raised platform | Collision recovery; document that edge avoidance/pathfinding is not implemented |
| No apples / no sword or axe in hotbar | Safe fallback and understandable diagnostics |

For each condition, use a fixed number of rounds (for example, 20 per opponent style), rotate which side starts, and repeat after every controller change. Track win/loss/draw, hits attempted and landed, hit accuracy, damage dealt/received, time in the preferred distance band, time sprinting, movement-direction changes, recoveries from collision/knockback, healing items used, survival time, and average client tick cost. Report the sample size and server/version/config with any result. Hold out at least one opponent movement pattern and one arena layout from tuning to identify overfitting.

A reinforcement-learning stage is not included. It would require a controllable, resettable server-side simulation, logged state/action/reward traces, a reward that values survival and positioning as well as damage, and held-out evaluation against scripted and human opponents. Until that exists, the rule-based baseline is more transparent and practical.

## Sources

- [Mojang: Minecraft Java Edition 26.3 release notes](https://www.minecraft.net/en-us/article/minecraft-java-edition-26-3)
- [Minecraft Wiki: Java Edition 26.3](https://minecraft.wiki/w/Java_Edition_26.3)
- [Minecraft Wiki: Melee attack](https://minecraft.wiki/w/Melee_attack) and [attack cooldown](https://minecraft.wiki/w/Attack_cooldown)
- [Minecraft Wiki: Interaction range](https://minecraft.wiki/w/Interaction_range), [sprinting](https://minecraft.wiki/w/Sprinting), [knockback](https://minecraft.wiki/w/Knockback_(mechanic)), [shield](https://minecraft.wiki/w/Shield), and [armor](https://minecraft.wiki/w/Armor)
- [Minecraft Wiki: Copper sword](https://minecraft.wiki/w/Copper_Sword) and [copper axe](https://minecraft.wiki/w/Copper_Axe)
- [Fabric Loader 0.20.1 release](https://github.com/FabricMC/fabric-loader/releases/tag/0.20.1)
- [Fabric API 0.169.0+26.3 release](https://modrinth.com/mod/fabric-api/version/0.169.0+26.3)
- [Fabric API 26.3 key mapping API source](https://github.com/FabricMC/fabric-api/tree/26.3/fabric-key-mapping-api-v1/src/client/java/net/fabricmc/fabric/api/client/keymapping/v1) and [HUD API source](https://github.com/FabricMC/fabric-api/tree/26.3/fabric-rendering-v1/src/client/java/net/fabricmc/fabric/api/client/rendering/v1/hud)

## Verification status

**The installable v0.2.0 jar was built by GitHub Actions; gameplay is not verified.** Commit `4f31349` passed `./gradlew --no-daemon clean build` with Java 25 (CI run [49141917694](https://github.com/Waldas1981/idcminecraftaifight/actions/runs/49141917694)); the run attached `minecraft-pvp-ai-0.2.0.jar` to the [v0.2.0+26.3 release](https://github.com/Waldas1981/idcminecraftaifight/releases/tag/v0.2.0%2B26.3). The sandbox itself has no Java executable. The mod has not been launched in Minecraft, and no combat, server-compatibility, win-rate, or performance tests have been run. A successful compile is not an in-game smoke test.
