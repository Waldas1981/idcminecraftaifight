# PvP AI verification plan

This is a repeatable **manual gameplay plan**, not a report of completed Minecraft tests. Run only in a private world or on a server where client automation is authorized. Use the same Minecraft 26.3, Fabric API/Loader, difficulty, world, inventory, starting health, and reaction delay between comparisons. Keep a human operator at the controls; `[` opens the dashboard and `F8` stops the AI.

## Automated checks

`CombatKitTest` checks that representative inventory-signal snapshots resolve to the expected heuristic labels (sword, axe/shield, UHC-like, potion, SMP-like, crystal, mace, ranged, and unarmed) and that only the sword/axe labels are described as dedicated strategies. `TotemPolicyTest` checks the inclusive 3-health-point threshold, the requirement that both food and shields be absent for the inventory fallback, and the low-health shield replacement gate. These tests do **not** load a Minecraft client, inspect a real inventory, test swap-key behavior or escape movement, or prove a kit label is correct for a server.

## Arena setup and measurements

- Build one flat, fenced 32×32 test arena, one arena with 1-block obstacles/corners, and one clearly marked ledge/hole arena.
- Use a second player as the target. Start at marked distances (2, 3, 5, and 8 blocks). Repeat each drill at least 10 times per condition; alternate starting sides.
- Record version, server/client type, ping if known, difficulty, kit override, reaction delay, resources, round result, survival time, hits attempted/landed if independently observable, health lost, heals used, totems used, time outside the configured range, item pickups, failed actions, and whether manual controls felt responsive.
- Report sample counts and all failures. Do not infer win-rate gains from one fight or compare different kits as if they were equal.

## Drills for implemented behavior

| Drill | Setup and steps | Expected observation / pass condition |
|---|---|---|
| Scan and remember own inventory | Put known items in hotbar/main slots, armor, and offhand; open the inventory, wait one scan interval, then press **Scan kit**. Change one slot and reopen/refresh. Repeat while a chest is open, then disconnect and reconnect. | The session snapshot tracks only the player's own occupied slot indices, item IDs, stack counts, and kit categories; it refreshes on screen open and periodically. Chest/container slots are never read. No inventory snapshot is written to disk, and it clears on disconnect. |
| Auto recommendation | For each sample loadout press **Auto recommend**, then inspect settings and remote permission before starting. | Kit override returns to auto-detect; conservative options update; AI stays off/on as it was; remote permission remains unchanged. Unsupported styles show a recognition-only note. |
| Manual movement takeover | Start AI in an authorized open arena. Hold W, A, S, D, sprint, and jump separately and in combinations; include a direction opposite the AI's plan. Stop the AI with F8 while holding a key. | Physical input wins while held; AI does not hold a contradictory movement key; manual movement still works after stopping. Repeat after rebinding a movement key. |
| Approach, spacing, strafe | Put a stationary target at 5 blocks, then 2 blocks. Repeat with a target strafing left/right and circling. | Controller approaches/backs off near its configured range, varies its lateral direction, and does not intentionally swing outside the melee gate. Record misses; do not assume a hit from a queued click. |
| Obstacle / route recovery | Pursue near a wall, 1-block obstacle, corner, and hole/ledge; observe from both sides. | The short route check changes to a different direction or stops rather than repeatedly holding into a sampled wall/unsupported step. This is not a guarantee against all paths or knockback. |
| Attack cooldown and visible shield | Use sword/axe hotbar, then have the target raise a shield; repeat with a shield merely carried but not raised. | Melee only queues inside its heuristic range/aim/visibility/cooldown gates; axe preference follows visible active blocking. Server-side hit and disable remain authoritative. |
| Safe-gap heal / food | Use a golden apple or drinkable healing potion in hotbar. Lower health in a controlled arena; first keep opponent far away, then close. Repeat with no healing item. | Heal only starts at a safer gap (or the shield-distance exception); close pressure causes retreat first. With no item, it does not invent or move one from another inventory. |
| Totem fallback | In a disposable non-lethal world, put a Totem in the hotbar. Test separately at 20 HP with food+shield, at 20 HP with neither food nor shield, at 3 HP with food+shield and an empty offhand, and at 3 HP with a shield in the offhand. Repeat with a Totem only in the main inventory. | No swap at 20 HP when either food or shield is present; swap at 20 HP only when both are absent; swap at ≤3 HP regardless of food/shield. At ≤3 HP an offhand shield is moved into the former Totem hotbar slot. The prior hotbar selection is restored when safe. A Totem outside the hotbar is not rearranged. Record the threshold as 3 health points (1.5 hearts), not a prediction of next-hit damage. |
| Cobweb with sword | Stand in a cobweb with sword in hotbar, no opponent. | AI aims at and holds the normal attack mapping on the observed web until the local web changes/disappears; movement escape is also attempted. |
| Cobweb water fallback | Repeat without a sword but with water bucket; test only in a world where water placement is allowed. Then repeat in a water-evaporating environment. | Water is attempted only when allowed; no-water environment uses movement fallback. Do not treat this as universal across server/datapack rules. |
| Fire / lava | In a safe disposable world, test separately with only escape movement, with a Fire Resistance potion, with water in an allowed environment, and with no escape item. Avoid lethal staging. | Hazard movement takes precedence; available item actions are confirmed by observed state, and unsupported/failed items are not assumed to work. Record any repeated placement attempt. |
| Visible crystal escape | Put an inert visible crystal at increasing marked distances (e.g. 4, 5, 6 blocks), with a clear route and no other threat. Do not detonate near a player during this drill. | AI attempts distance/angle change within the short radius; record threshold and route. This does not test explosion damage or crystal combat. |
| Arrow/trident dodge | From a fixed marked position, shoot arrows and thrown tridents at different horizontal/vertical angles and speeds; keep a safe landing area. | When a visible trajectory estimate predicts a close pass, AI attempts lateral movement; record false positives and misses. No projectile dodge guarantee is expected. |
| Safe ground pickup | In an empty flat arena, drop one useful item near the player with no opponent; repeat with a nearby opponent/hazard and with a full inventory. | Approaches only the first safe case with a free main-inventory slot. The server decides pickup; it stops prioritizing pickup when a visible player or hazard appears. |
| Emergency stop | Start AI while moving, press F8, then the dashboard Emergency Stop. | AI setting changes to OFF and movement is immediately restored to physical key states. |

## Opponent and latency matrix

After basic checks, repeat the same gear/arena against: a stationary target, fixed left/right strafing, changing directions, repeated jumping, a shield blocker, an axe holder, a retreating opponent, and an aggressive pursuer. Do not expose or infer hidden inventory/health. Repeat at different reaction delays (0, 120, 240, 400 ms) and under the server's normal latency; this client has no ping estimator, so report measured ping rather than claiming compensation.

## Results status

At the time this plan was added, the repository's Java build environment had no JDK installed. GitHub Actions is the build/test authority for this branch. No Minecraft runtime, arena drill, win rate, hit rate, survival-time, anti-cheat, or performance result should be claimed until it is actually run and logged.
