# Blackwake Casino

A Paper 26.2 add-on for CorporateCraft with three tiers of animated slots plus roulette, blackjack, and Casino War. Deckhand's Lucky Bones is the low-stakes machine, Blackwake Skulljack is the standard-stakes machine, and Dread Admiral's Kraken Jackpot is the high-stakes machine. All winnings are physical Blackwake Gold Doubloon items.

Placed machines use the supplied five-bone Paper display rig. Starting a wager triggers the authored `Pull & Spin` clip: the side lever pulls and returns while all three physical reels spin with staggered timing synchronized to the GUI.

Slot tiers have exclusive default stake bands: Lucky Bones offers `$5/$6/$7/$8`, Skulljack offers `$10/$50/$100/$500`, and Dread Admiral offers `$1,000/$2,500/$5,000/$10,000`. Lucky Bones starts at `$5` so its 2x win always produces at least one physical doubloon with the default `$10` coin value. The odds and default multipliers are shared so visual tier changes risk and prize scale without changing fairness. Machine type and facing persist through restarts; legacy placed machines migrate as Skulljacks.

During resource-pack assembly, each exported bone model is shifted from full-model coordinates into pivot-local coordinates centered on `[8,8,8]`. The runtime places each ItemDisplay entity itself at the exported pixel pivot (converted to blocks and rotated by the parent machine yaw), then applies only the child animation rotation. This prevents reels and levers from orbiting the machine origin and keeps their render origins aligned with their visible geometry.

The newer Emerald Fortune export is already pivot-local, so it is included without another coordinate shift. A roulette wager triggers its authored 40-tick wheel-and-ball loop; the wheel rotates clockwise while the ball counter-rotates at twice its speed. Either occupied barrier cell opens or removes the same persisted table.

The Blackwake Blackjack export is also pivot-local. Starting a hand triggers its authored 20-tick opening deal, moving the two player cards and two dealer cards from the shoe to their authored pivots. The GUI then shows the actual randomized hand; the modeled cards provide the physical table animation. Either half of the two-block table opens or removes the same game.

All 52 visible GUI cards use the matching model from the Blackwake Playing Cards collection. Build-time physical variants preserve the table's pivot-local 3x3 card geometry, so its opening animation deals the actual randomized player cards and dealer up-card. The dealer's physical hole card uses the authored Blackwake back and changes to its real face when the hand resolves.

Player Hit and Double Down cards, plus every dealer draw, animate from the authored card-shoe point into compact fanned positions on their respective side of the physical table. Extra cards remain visible until the next hand begins.

Successive cards in each physical fan are raised by 0.20 model pixels, slightly more than the 0.15-pixel card thickness. This preserves the overlapping card-table look without coplanar faces flickering at shallow camera angles.

The Casino War table reuses all 52 Blackwake card faces on its own four pivot-local card bones. The opening pair follows the authored 12-tick deal. When ranks tie, going to war burns three cards and triggers the authored 16-tick tie-break deal. Ace is high; the opening Tie side bet and all return multipliers are configurable.

The Blackwake Wall Derby is a persistent 17x7 wall attraction shared by one global schedule. Admins place its controller at the bottom center of a clear supported wall; the plugin assembles all seven rows, five horse rigs, start markers, and finish markers automatically. Players may place one horse bet per round until the configured lock time. Every horse plays its supplied 12-tick side-view run while the plugin moves its root across the wall, with the predetermined winner reaching the finish first. Interrupted open bets are refunded through Vault, and winning 5x returns are queued as physical doubloons.

## Protected cities

Administrators can define multiple full-height, chunk-aligned cities without WorldEdit. A city is a square centered on the chunk where it is created. Radius `0` is 1x1 chunk, radius `1` is 3x3, and radius `3` is 7x7 (112x112 blocks). Cities cannot overlap. Creates, resizes, recenters, and deletes require `/casino city confirm`; boundary-changing operations show a 30-second particle preview first.

Broad protection zones are a separate, silent layer stored in `plugins/BlackwakeCasino/zones.yml`. A zone uses the same chunk-radius geometry but may contain any number of cities plus roads, scenery, and undeveloped land. Zones do not create entry titles and do not appear on the World Atlas. Zones cannot overlap other zones, but intentionally overlap cities. Their default maximum radius is `1024`, configured by `zone-max-chunk-radius`.

The default maximum radius is `512`, producing a 1025x1025-chunk region approximately 16,400x16,400 blocks wide. Change `city-max-chunk-radius` in `config.yml` if needed (hard safety ceiling: 4096). Large cities use a per-world region index rather than allocating an entry for every claimed chunk.

Cities are stored separately in `plugins/BlackwakeCasino/cities.yml`. Their default policy denies building, containers, PvP, explosions, fire spread, and mob griefing while allowing public doors, buttons, workstations, and the casino attractions. Flags use readable `allow` or `deny` values and can be changed in game. Protections include blocks, buckets, fluid entry, cross-boundary pistons, farmland, paintings/item frames, armor stands, entity containers, and the Casino plugin's custom furniture placement path.

City commands:

- `/casino city create <id> <chunk-radius>` followed by `/casino city confirm`
- `/casino city list`, `here`, `inspect <id>`, or `preview <id>`
- `/casino city resize <id> <radius>` or `recenter <id>`, then `confirm`
- `/casino city setname <id> <display name>`
- `/casino city setspawn <id>` and `/casino city teleport <id>`
- `/casino city enable <id>` or `disable <id>`
- `/casino city flag <id> <flag> <allow|deny|inherit>`
- `/casino city delete <id>` followed by `/casino city confirm`
- `/casino city reload`

`casino.city.admin` manages cities and `casino.city.bypass` bypasses every city rule. Per-city builder and container permissions are dynamic: `casino.city.<id>.build` and `casino.city.<id>.containers`. Operators receive administration and bypass by default. Guild regions remain independent and can continue to enforce their own entry or level rules inside city boundaries.

Zone commands mirror boundary management: `/casino zone create <id> <radius>`, `resize`, `recenter`, `preview`, `inspect`, `here`, `list`, `enable`, `disable`, `flag`, `delete`, `confirm`, and `reload`. Zone flags establish the baseline. A city flag set to `inherit` uses that baseline; an explicit city `allow` or `deny` takes priority. Outside a zone, inherited city flags use the original protected-city defaults. Permissions are `casino.zone.admin`, `casino.protection.bypass`, `casino.zone.<id>.build`, and `casino.zone.<id>.containers`; the legacy `casino.city.bypass` remains a global bypass for compatibility.

Hostile spawning is controlled separately from mob griefing. `/casino zone flag <id> hostile-mob-spawning deny` blocks hostile natural, patrol, raid, reinforcement, spawner, egg, portal, and transformation spawns in that zone while leaving animals, villagers, managed NPCs, command summons, and plugin `CUSTOM` spawns alone. Existing hostile mobs are not removed and can still walk across the boundary. A contained city may use `allow`, `deny`, or `inherit` for the same flag.

## World Atlas

`/casino atlas` gives any player with `casino.atlas` a persistent filled-map atlas. Enabled protection zones define the mapped terrain extent and may contain any number of marked cities. When no zone exists, city boundaries remain the fallback extent. Cities use crisp native map markers with their full display names instead of tiny text painted into the image. A contextual cursor shows each viewer's own location and facing, and the footer identifies their current city, protection zone, or Wilderness. The atlas automatically surveys already-generated chunks throughout the claimed zone at a controlled rate, so water, vegetation, sand, snow, stone, wood, and ground colors fill in without a player physically visiting them. Survey results are shared by loaded atlas maps. It never generates missing chunks; genuinely ungenerated portions remain parchment. City boundaries remain translucent over the terrain and zone edges use a blue outline.

Atlases continue working after a restart: renderers are restored when players join, change held items, interact with the map, close an inventory, or when item frames load. The same atlas may therefore be carried or displayed as a public wall map. Administrators can use `/casino atlas give [player]` and `/casino atlas refresh`.

## Managed NPCs

The plugin includes a reusable administrator-managed NPC platform powered by Paper 26.2 mannequins. The visible mannequin supports player-profile skins, skin layers, equipment-ready entities, names, poses, and gaze. A silent, invisible villager carrier supplies native pathfinding, steps, doors, gravity, and hazard-aware navigation. Default AI goals are removed; the NPC engine controls stationary and radius-bounded wandering, return-home behavior, pauses, and stuck recovery.

NPC templates are drop-in content packs under `plugins/BlackwakeCasino/npc-packs/`. On first start the plugin installs an `example` pack containing `pack.yml`, `skins.yml`, an archetype, and a separate dialogue file. Packs can provide any number of reusable skins and archetypes. Skins accept a Minecraft player name or a signed/base64 `textures` profile property; archetypes define default name, skin, movement, radius, speed, gaze distance, behavior hook, and phrases. `/casino npc packs reload` validates and atomically swaps the loaded templates without rebuilding the plugin.

Individual character skins use the simpler `plugins/BlackwakeCasino/npc-skins/` library. Each character consists of a 64x64 PNG and a same-named YAML metadata file, for example `dockhand.png` plus `dockhand.yml`. The YAML contains `texture-value` and an optional `texture-signature`; the value is Minecraft's base64 `textures` profile property, not the PNG bytes. A legacy 64x32 PNG is also accepted. `/casino npc skins reload` validates and reloads this library atomically, while `/casino npc skins list` shows the resulting `local:<name>` IDs.

```yaml
id: dockhand
texture-value: "BASE64_MINECRAFT_TEXTURES_PROPERTY"
texture-signature: "OPTIONAL_MOJANG_SIGNATURE"
```

Placed NPC instances and administrator overrides are stored in `npcs.db`, independently of their template packs. Sneak-right-click a managed NPC or use `/casino npc edit` to open the in-game editor. The menu changes name, skin, stationary/wander mode, radius, speed, behavior hook, home, enabled state, and greeting/interaction/additional phrases. NPCs do not speak merely because a player is nearby; all three phrase groups form the dialogue pool used when a player right-clicks the NPC. Movement speed remains adjustable, and shift-clicking its editor control resets it to the fixed normal walking speed of `1.0`. Text fields are entered through a one-message chat prompt; `cancel` aborts it. Shift-clicking a phrase button clears that phrase category, and deletion requires a shift-click.

Commands:

- `/casino npc create` places a blank NPC and opens its in-game editor
- `/casino npc create <archetype>` places a preconfigured NPC from a full pack
- `/casino npc wand` gives an administrator wand; hold it and right-click any managed NPC to open that NPC's editor
- `/casino npc edit`, `inspect`, `preview`, or `movehome` while looking at an NPC
- `/casino npc enable`, `disable`, `repair`, or `remove`
- `/casino npc list`
- `/casino npc packs list` or `packs reload`
- `/casino npc skins list` or `skins reload`

The permission is `casino.npc.admin` (operators by default). Generic `dialogue` behavior is built in. The behavior registry provides hooks named by each NPC definition so later exchange, shop, quest, travel, bank, and Grand Exchange modules can use the same skins, movement, persistence, and editor rather than implementing separate NPC engines.

## Requirements

- Java 25 and Paper 26.2
- CorporateCraft 0.1.0-SNAPSHOT
- Vault and a Vault-compatible economy provider
- BankATM's combined CorporateCraft resource pack must be built first

## Build

From this directory:

```powershell
..\CorporateCraft\gradlew.bat -p . clean build
```

Outputs:

- `build/libs/BlackwakeCasino-0.1.0-SNAPSHOT.jar`
- `build/distributions/CorporateCraft-GE-BankATM-Casino-Pack.zip`

## Commands

- `/casino give lucky-bones [player]`
- `/casino give skulljack [player]` (`machine` remains an alias)
- `/casino give dread-admiral [player]`
- `/casino give roulette [player]`
- `/casino give blackjack [player]`
- `/casino give war [player]` (`casino-war` and `casinowar` are aliases)
- `/casino give derby [player]` (`wall-derby` and `wallderby` are aliases)
- `/casino give coin [player] [amount]`
- `/casino remove` while looking at a machine
- `/casino derby start` to lock betting and start the current scheduled Derby immediately
- `/casino open [lucky-bones|skulljack|dread-admiral|roulette|blackjack|war|derby]` for remote admin testing

Wagers, payout multipliers, coin value, currency symbol, and animation lengths are configurable. Roulette outside bets pay 2x and exact numbers pay 18x by default; zero loses all outside bets. Each doubloon represents 10 units of prize value. Every spin is logged to SQLite and winning coin payouts are persisted before animation, allowing interrupted payouts to be delivered when the player rejoins.

Blackjack wins return 2x total, natural blackjack returns 2.5x total, and pushes return 1x by default. Closing the menu or disconnecting automatically stands. Active wagers are persisted before the deal; if the server stops before a hand resolves, the cash wager is refunded when that player next joins or opens blackjack.

Casino War regular wins return 2x. An opening tie can surrender for a 0.5x return or place an equal additional wager to go to war; a War win returns 3x of the original main wager and a second tie returns 2x. The optional equal-sized Tie side bet returns 11x on an opening tie. Active main, Tie, and War wagers are all persisted and refundable after interruption.
