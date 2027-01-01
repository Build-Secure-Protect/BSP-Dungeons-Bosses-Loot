# In-game checks

What the GameTests cannot see (anything on a screen, in a client, in single player, on Mohist, or across servers) is checked in game. Each task adds a dated section of tick boxes. A release turns a section's "(date, unreleased)" into its version.

## DBL-0: the project (2026-12-10, unreleased)
- [ ] The jar loads in the pack's client (with BSP-Core 1.31.0 or newer and GeckoLib) and the mods list shows "BSP-Dungeons-Bosses-Loot".
- [ ] The jar loads on a Forge server with the same mods, and on a Mohist server with BSP-Core's slim jar.
- [ ] The server log says "BSP-Dungeons-Bosses-Loot loaded (api version 1)".
- [ ] A client without the mod is refused by a server that has it, and the other way round.

## DBL-2e1: the trap blocks' shared groundwork (2026-12-13, unreleased)
Run these with Crumbling Tiles and Flame Vents (from DBL-2e2), then again for each new trap. Until the dungeons register their copies, every trap a player sets down is unarmed: to see a trap work, set it armed with a command, for example `/setblock ~ ~-1 ~ bsp_dungeons_bosses_loot:flame_vents[armed=true]`.
- [ ] A silk-touch pickaxe breaking a trap drops the trap, once. Placed again outside any dungeon, it looks the same as before (F3 shows `armed=false`).
- [ ] Breaking a trap by hand, with a plain pickaxe, a Fortune pickaxe or a silk-touch shovel drops nothing.
- [ ] TNT and a creeper next to a trap break it and drop nothing.
- [ ] A vanilla piston does not push a trap, and a sticky piston does not pull one.
- [ ] Create: a contraption (a mechanical piston, a bearing, a cart assembler) built against a trap leaves the trap where it is. A mechanical drill breaking a trap drops nothing.
- [ ] FramedBlocks: a framed block given a trap as its camouflage does not take the trap's state or work as a trap.
- [ ] Creative pick-block on a trap gives the plain trap item.
- [ ] The same checks in single player and on a Mohist server.

## DBL-2e2: Crumbling Tiles and Flame Vents (2026-12-14, unreleased)
Get them with `/give @s bsp_dungeons_bosses_loot:crumbling_tiles` and `/give @s bsp_dungeons_bosses_loot:flame_vents`. Set down by hand they are unarmed (no dungeon registers its bounds yet); arm one with `/setblock <pos> bsp_dungeons_bosses_loot:crumbling_tiles[armed=true]` (or `flame_vents[armed=true]`). Build a patch of tiles over a pit 4 deep, and a 5 by 3 floor of vents.

Crumbling Tiles:
- [ ] The tile looks like the mock-up's thin crust: six slate plates with fine joints on a stone ledge; from the pit below, the hollow under the crust and the dripstone hanging in it show. The item in the hand and in the inventory shows the same block.
- [ ] Standing on an armed tile: over one second the joints widen, the middle sags and cracks spread on the top, with grit falling underneath and a creak at each stage; then it breaks with a crumble and the player drops. Sneaking does not stop it.
- [ ] The touching tiles go a quarter of a second apart, so a patch goes as one; a tile two blocks away, not touching, stays.
- [ ] The rubble falls as broken plates and crumbles where it lands: nothing is placed, nothing drops (also onto grass, a snow layer, a torch, into water).
- [ ] After a minute the tiles reform. With something standing in a tile's space (a player in the pit standing up into it, an armor stand), that tile waits until it is clear.
- [ ] A zombie walking over the tiles, an item thrown on them, and a player in creative mode leave them whole.
- [ ] An unarmed tile does nothing when stood on.
- [ ] Leaving the area while a patch is cracking or broken, and coming back after the chunks unloaded, finds them carrying on where they stopped (cracking, or reforming once a minute of loaded time has passed).
- [ ] Water poured next to a broken tile does not flow into its space.

Flame Vents:
- [ ] The vent looks like the mock-up's iron grate: a stone block with a square well, glowing coals at the bottom, an iron grate across it and soot round the rim. It gives off a little light.
- [ ] On an armed floor, the vents burst in three groups in turn (diagonal stripes, as `(x + z) mod 3` sets them): a second of flame about two blocks high, then two seconds off. Half a second before each burst the coals brighten and the vent hisses.
- [ ] Two players watching the same floor see the same vents burst at the same moment.
- [ ] Standing in a burst: fire damage as in a fire, set alight for about three seconds after. The death message is the vanilla fire one.
- [ ] With a fire resistance potion: no damage.
- [ ] Wool, leaves and planks beside and over the vents never catch fire; a candle or campfire beside them stays unlit.
- [ ] A block set on the grate chokes the flame (smoke only) and nobody standing on that block burns.
- [ ] Items dropped on a vent (a player dying on the floor) do not burn.
- [ ] An unarmed vent shows no flame and no glow beyond its coals, and burns nothing.
- [ ] A vent with no player within 16 blocks burns nothing (a mob led onto it, watched from further away).

Both:
- [ ] The DBL-2e1 checks above (silk touch, explosions, pistons, Create, FramedBlocks, pick-block), with both traps.
- [ ] Lag: a room of 50 vents and 50 tiles, with the F3 frame time and the server's tick time (`/forge tps`) compared to the same room without them.
- [ ] The same in single player and on a Mohist server.

## DBL-2e3: the Watcher Statue (2026-12-14, unreleased)
Get it with `/give @s bsp_dungeons_bosses_loot:watcher_statue`. Set down by hand it is unarmed (no dungeon registers its bounds yet). To arm one, set both halves with commands, for example `/setblock ~ ~ ~ bsp_dungeons_bosses_loot:watcher_statue[facing=south,half=lower,armed=true]` then `/setblock ~ ~1 ~ bsp_dungeons_bosses_loot:watcher_statue[facing=south,half=upper,armed=true]`. Build a corridor 3 wide and 4 high, at least 14 long, with the statue at one end facing down it and a pillar halfway along.

The look:
- [ ] The statue looks like the mock-up's owl sentinel: a squat stone owl gripping a carved perch with bronze talons over its front edge, chest feathers in rows, folded wings with darker bands, wing tips crossed over the tail; a head with brows, ear tufts, a bronze beak and one great bronze-rimmed lens.
- [ ] The item in the hand, in the inventory and on the ground shows the whole owl, small enough to fit its slot.
- [ ] Set down by hand, it faces the player and takes two blocks; it cannot be set down under a block.
- [ ] The head sits on the body with no gap or overlap showing as it turns, in all four facings, and stays drawn from across a large hall.
- [ ] Unarmed: the head stays still and the eye is dim.
- [ ] Armed, nobody near: the head sweeps slowly from side to side. With the player standing in its sight, the head follows them.
- [ ] Walking in its sight: a click, the head fixes on the player and tilts to and fro, the iris ring spins faster, the pupil flares red, a faint red line runs from the lens to the player (to their chest in first person, to their eyes in third person), and grey motes swirl round them.
- [ ] A second player watching sees the same head, line and swirl on the watched player.

The rules:
- [ ] Walking toward the statue: slowed and weakened (the Slowness II and Weakness I icons), renewed while walking in sight.
- [ ] Standing still in its sight: the effects run out after three seconds and are not renewed; walking again brings them back.
- [ ] Sneaking, even slowly, still counts as moving.
- [ ] Ducking behind the pillar escapes it; so does standing beside or behind it (outside the 120 degrees in front), straight above or below it, or more than 12 blocks away.
- [ ] Glass, stained and tinted glass, glass panes, leaves and iron bars do not hide a walking player: it still slows them through a window or a hedge. A solid block, a slab or a shut door does.
- [ ] A potion of invisibility escapes it; creative and spectator players are left alone.
- [ ] Mobs walking in its sight are never slowed.
- [ ] It never hurts anyone: health stays full, and no death message names it.
- [ ] Walking past a statue whose sight crosses into chunks no player has loaded (stand 10 blocks from it, near a chunk edge with nobody beyond): no chunk loads (`/forge tps` and F3's chunk counts unchanged).

The block:
- [ ] A silk-touch pickaxe on either half drops one statue and removes both halves; a plain pickaxe drops nothing and removes both; in creative, breaking either half removes both and drops nothing.
- [ ] The DBL-2e1 checks (explosions, pistons, Create, FramedBlocks, pick-block) with the statue.
- [ ] Lag: ten armed statues in one room with two players walking, the F3 frame time and `/forge tps` compared to the room without them.
- [ ] The same in single player and on a Mohist server.

## DBL-2e4: the Pendulum Blade (2026-12-14, unreleased)
Get it with `/give @s bsp_dungeons_bosses_loot:pendulum_blade`. Set down by hand it is unarmed (no dungeon registers its bounds yet). To arm one, set it with a command, for example `/setblock ~ ~4 ~ bsp_dungeons_bosses_loot:pendulum_blade[axis=z,armed=true]` for a corridor running north and south. Build a corridor 3 wide and 4 high with the blade in its ceiling, and cut a slot into each side wall in the blade's row, two blocks deep and two high (the blocks 1 and 2 above the floor), so the blade can swing into the stone.

The look:
- [ ] The ceiling block looks like the mock-up's crescent axe mount: a carved stone cap with a sunken square underneath, a stone lip, two bronze cheek plates with gold rivets, an iron axle with bronze caps and the bronze bearing between.
- [ ] The arm is dark iron with three bronze collars; at its foot a bronze hub with an iron pin holds a steel crescent, horns up, with a bright honed edge along its curve, and no gaps between the pieces at any angle.
- [ ] Armed, the blade swings smoothly across the corridor (no stutter between ticks), 43 degrees each side, a full swing every three seconds, deep into the wall slots; set with `axis=x` it swings north and south instead.
- [ ] Unarmed, it hangs straight down and still.
- [ ] Two players side by side see the blade in the same place at the same moment; two blades in a row swing out of step.
- [ ] A swish as the blade passes the middle, heard within about 24 blocks, none from an unarmed blade.
- [ ] The arm and crescent stay lit as the corridor is lit (not black, not glowing), and stay drawn while the mount is off screen or the player looks straight up the arm.
- [ ] The item in the hand, in the inventory and on the ground shows the mount with a short arm and the crescent, small enough to fit its slot.
- [ ] Set down by hand, the blade swings across the way the player faced.

The rules:
- [ ] Walking through the swing: cut for 4 hearts with no armour (fewer with armour, and the armour takes wear), pushed a little the way the blade was going. Standing in its path: cut once each time it passes, not once a tick.
- [ ] Crossing while the blade is away at the far side, swung into its wall slot: no cut.
- [ ] Standing pressed into a corner of the corridor, along a wall, or crawling flat under it in a 4-high corridor: still cut.
- [ ] A shield held up does not stop the cut.
- [ ] Killed by it: the death message reads "<name> was cut by a Pendulum Blade" (and "... while fighting <mob>" when a mob hit them just before).
- [ ] Zombies, pigs and other mobs walking under it are cut too; creative and spectator players are not.
- [ ] With no player within 8 blocks, mobs under it are not cut; walking up brings the cuts back.
- [ ] Standing under a blade in a corridor that runs into land no player has loaded (a blade at a chunk edge with nobody beyond): no chunk loads (`/forge tps` and F3's chunk counts unchanged).

The block:
- [ ] The DBL-2e1 checks (silk touch, explosions, pistons, Create, FramedBlocks, pick-block) with the blade.
- [ ] Lag: ten armed blades in one corridor with two players walking it, the F3 frame time and `/forge tps` compared to the corridor without them.
- [ ] The same in single player and on a Mohist server.

## DBL-2e5: the Recall Rune and the Memory Stone (2026-12-14, unreleased)
Get them with `/give @s bsp_dungeons_bosses_loot:recall_rune` and `/give @s bsp_dungeons_bosses_loot:memory_stone`. Set down by hand they are unarmed (no dungeon registers its bounds yet). To arm one, set it with a command: `/setblock ~ ~-1 ~ bsp_dungeons_bosses_loot:recall_rune[armed=true]` (a floor block) and `/setblock ~2 ~ ~ bsp_dungeons_bosses_loot:memory_stone[facing=south,armed=true]`.

**Not testable in game yet:** the send itself and the marks need a dungeon copy (its bounds, entrance and the stone on its spot list), and only the GameTests register copies until the structures do (DBL-2e8). Until then an armed rune charges and spins up but sends nobody, and an armed stone marks nobody. The rules below wait for the first dungeon that registers its copy.

The look:
- [ ] The rune looks like the mock-up's glyph circle: a dark flagstone with a dark border and a bronze stud in each corner, a bronze ring round a sunken, almost black disc, eight violet glyphs round the disc giving a little light, a ring of violet light inside them, and a pale violet gem floating over the middle.
- [ ] Armed, the inner ring turns slowly and the gem bobs; unarmed, both stand still and the glyphs do not brighten.
- [ ] Stepping on an armed rune: the ring spins up over half a second, the glyphs brighten, a charging sound and violet sparks; after a send a violet column flashes over the rune and fades, with sparks where the player left and where they arrive.
- [ ] Walking, standing and jumping on the rune feel like a full stone block; nothing of it pokes through the player's feet.
- [ ] The Memory Stone looks like the mock-up's rough standing stone: narrowing rough layers, a dressed panel with a carved spiral, a teal crystal in a bronze ring above it, moss on its sides and pebbles round its foot; set with each facing, the crystal faces that way.
- [ ] When it marks a player, its crystal lights for about three seconds and a ring of teal light spreads over the floor to three blocks and fades, with a chime; the crystal glows faintly the rest of the time.
- [ ] Both items in the hand, in the inventory and on the ground show the block (the rune with its ring and gem).

The rules (once a dungeon registers its copy):
- [ ] Walk past a Memory Stone (within three blocks), then step on a Recall Rune: after half a second the player stands in front of the stone, facing as they were, and the fall damage they would have taken is gone.
- [ ] Two stones passed in turn: the rune sends to the last one. Standing between two stones within reach of both does not flicker between them.
- [ ] No stone passed: sent to the dungeon's entrance. Stepping off the rune during the charge: still sent, from where the player stands.
- [ ] Straight back onto the rune: nothing for three seconds, then it works again. A second player is not held by the first one's rest.
- [ ] A block placed where the player would stand (feet or head), sand, a shut door or lava: the rune fizzles with "Something stands where the rune would send you." and nobody moves.
- [ ] A Warp Ward (BSP-Core projector with Warp Ward) covering the stone or the entrance, for a player it keeps out: BSP-Core's message on the action bar and nobody moves.
- [ ] A far entrance in land no player has loaded: "The way back is too far for the rune to reach." and no chunk loads (`/forge tps` and F3's chunk counts unchanged).
- [ ] Riding a horse or a pig onto the rune: the player is dismounted and sent alone; the mount stays.
- [ ] Mobs, dropped items, arrows, players in creative or spectator mode and sleeping players do nothing.
- [ ] A Memory Stone set down by hand inside a dungeon never marks anyone.
- [ ] Leaving the dungeon and coming back: the old mark is gone (the rune sends to the entrance). After 30 minutes in the dungeon without passing a stone again: the same.
- [ ] Logging out inside the dungeon and back in within 30 minutes: the mark holds. Switching server and back: the same, as long as the 30 minutes have not run out.
- [ ] The marks survive a server restart (the copy's saved data).

The block:
- [ ] The DBL-2e1 checks (silk touch, explosions, pistons, Create, FramedBlocks, pick-block) with the rune and the stone.
- [ ] Lag: twenty armed runes and stones in a corridor with two players walking it, the F3 frame time and `/forge tps` compared to the corridor without them.
- [ ] The same in single player and on a Mohist server, and with BSP-InventorySync loaded (a player arriving from another server is left alone until their items arrive).

## DBL-2e6: the Sealing Room (2026-12-14, unreleased)
Get the parts with `/give @s bsp_dungeons_bosses_loot:sealing_door`, `sealing_plate`, `sand_spout` and `sealing_lever`. Trap sand has no item. Set down by hand they are unarmed (no dungeon registers its bounds yet). To see a part's states, set it with a command, for example `/setblock ~ ~ ~ bsp_dungeons_bosses_loot:sealing_door[axis=x,shut=true,armed=true]`; a part set in a working state with no room puts itself back to rest within a second.

**Not testable in game yet:** a room seals only where a dungeon copy lists it (its inner space and every part on the copy's spot list), and only the GameTests register copies until the structures do (DBL-2e8). Until then no plate seals anything in game. The looks can be checked now; the rules below wait for the first dungeon that registers a Sealing Room.

The look:
- [ ] A doorway of shut doors (several blocks wide and high, `shut=true`) reads as one slab of polished dark stone with violet glowing seams between its blocks, and a round pale seal with a gold ring, a gold boss and violet glyphs on both faces of the doorway's middle; the glyphs glow violet.
- [ ] Open (`shut=false`), only the doorway's top row shows: the slab's foot under the ceiling with a teal seam; the rows below are empty and cannot be built into.
- [ ] The plate is a stone block with a mosaic of blue, violet and teal tiles and a bronze ring; pressed, the mosaic sits lower.
- [ ] The sand spout is a ceiling block of dressed stone with a carved square underneath; while pouring its four tiles hang open and a stream of sand falls to the floor with dust where it lands.
- [ ] The Sealing Lever is a wall block of dressed stone with a dull grey-teal shard upright in a carved socket; lit, the shard lies turned a quarter and glows teal and gives a little light.
- [ ] Trap sand: pale sand with a few teal and violet chips, in layers like snow.
- [ ] The items in the hand, in the inventory and on the ground show their blocks.

The rules (once a dungeon registers a Sealing Room):
- [ ] Step on the plate inside the room: a click, and a quarter of a second later the doors fall from the ceiling at both ends with a slam and dust, the seams turning from teal to violet and the seal turning a quarter. The slab is not seen through the ceiling as it falls.
- [ ] Shut doors: mining them does nothing (no crack), TNT and creepers outside leave them whole.
- [ ] A second later the ceiling tiles open and sand pours; the floor rises an eighth of a block at a time to two blocks deep in about nine seconds, lifting the player smoothly (watch for rubber-banding while it lifts), and stops with two blocks of air left. Jumping and walking on it feel right.
- [ ] Standing under a stream: half a heart a second, in any armour; the death message reads "was worn down by pouring sand".
- [ ] The Sealing Lever is above the sand and within reach from anywhere in the room: pulling it turns and lights the shard, the doors rise into the ceiling, and the sand crumbles with a puff and drops nothing.
- [ ] From outside the room, or on the socket's back, the lever does nothing; nobody outside can open the doors.
- [ ] Left alone, the doors open by themselves two minutes after they shut; 30 seconds after opening, the plate rises and the shard goes dull, and stepping on the plate seals the room again.
- [ ] A pig or a player standing in a doorway as it shuts: pushed out into the corridor and the door shuts. With the corridor walled up behind them: pushed into the room. Walled in on both sides: that part waits open until one side is cleared. The push looks like a short slide, not a jump.
- [ ] Mobs, dropped items, arrows, a redstone signal, and players in creative or spectator mode do not press the plate.
- [ ] A plate, doors, spouts and a Sealing Lever set down by hand never seal anything, inside a dungeon or out.
- [ ] Log out inside a shut room and back in after two minutes: the room is open or waiting again. Log out, let the land unload (walk another player away), wait two and a half minutes, come back: doors open, no sand left. Restart the server mid-cycle: the cycle goes on.
- [ ] Dig trap sand with any tool, silk touch included: nothing drops. Pistons and Create cannot move it.
- [ ] Mining any wall, floor or ceiling block of the room (and the corner blocks, and an open door) takes about a minute with a netherite pickaxe, Efficiency V and Haste II, while the same stone one block further out breaks at once. The crack grows smoothly and the block does not flicker back (the client mines at the server's speed). The same while the room waits and while it is sealed.
- [ ] TNT inside or outside the room leaves its walls, floor and ceiling whole; a wither does not break them; a piston (sticky or not) set against a wall from inside or outside does not move it.
- [ ] A Create drill or a mechanical piston against the walls: note how fast it breaks or moves them (the minute applies to players' mining only).
- [ ] Log in, change dimension and respawn: the walls are slow on the client each time. A second server whose rooms differ: the walls follow that server's rooms.

The block:
- [ ] The DBL-2e1 checks (silk touch, explosions, pistons, Create, FramedBlocks, pick-block) with the door (open), the plate, the spout and the lever.
- [ ] Lag: a shut room filling with sand and two players inside, the F3 frame time and `/forge tps` compared to the empty corridor.
- [ ] The same in single player and on a Mohist server.


## DBL-2e7: the Mirror Shade (2026-12-14, unreleased)
Get it with `/give @s bsp_dungeons_bosses_loot:mirror_shade`. Set down by hand it is unarmed (no dungeon registers its bounds yet). To arm one, set both halves with commands against a wall, for example `/setblock ~ ~ ~ bsp_dungeons_bosses_loot:mirror_shade[facing=south,half=lower,armed=true]` then `/setblock ~ ~1 ~ bsp_dungeons_bosses_loot:mirror_shade[facing=south,half=upper,armed=true]`. An armed mirror outside every dungeon works too; its shade then hunts players within 24 blocks. Use a survival player with armour on and a sword in hand.

The look:
- [ ] The mirror looks like the mock-up's silvered oval: a carved stone frame with a gold moulding line, an oval of silver glass with a light sheen sunk in a stepped gilt rim, four gold rosettes with violet hearts in the corners, and a keystone with a gold band and a glowing violet gem over the oval. The gem gives a little light.
- [ ] Hung on the face of a wall block it sits flat against the wall, its back hidden, in all four facings; set down on a floor it faces the player; it cannot be set down under a block.
- [ ] The item in the hand, in the inventory and on the ground shows the whole mirror, small enough to fit its slot.
- [ ] Look into the glass: it stirs with faint rings while the look is held. After three quarters of a second the glass ripples strongly, a chime sounds, violet motes come out and the shade appears in front of it.
- [ ] While the shade lives the glass is clouded with a dark, slowly turning swirl; once the shade is gone it stays half clouded for a minute and a half, then clears.
- [ ] The shade: the player's shape, dark blue-black and half see-through, smoky toward its hands and feet, with two red eyes that glow in the dark. It fades in over a second, then wears the player's armour (dyes, trims and the enchantment glint shown) and holds their weapon. It fades out at the end of its minute in a wisp of smoke; killed, it falls with the sound of breaking glass. It never shows a name tag.
- [ ] Another player sees the same shade wearing the same gear, including one who comes near after it appeared.

The rules:
- [ ] A glance of less than three quarters of a second, a look from further than six blocks, a look well to the side of the glass, a look through a stone wall, and walking past along the wall do not wake it. A look through glass does.
- [ ] The shade walks to the player who woke it and hits them about once a second. Against a player with no armour and no shield, a hit takes 7 from the shade of a diamond sword, 10 from a netherite axe's and 3 from an empty hand's. Armour and a raised shield count against it. Sharpness on the copied sword adds nothing.
- [ ] The death message reads "was struck down by a mirror's shade".
- [ ] With its waker gone (dead, left the dungeon, in creative mode), it goes for the nearest other player in the dungeon; it never goes for players in creative or spectator mode, who also never wake a mirror.
- [ ] Kill the shade with a looting sword, an axe, fire, lava, a fall, `/kill`, a Create saw or a Mob Grinding Utils grinder: no item, no gear, no experience orb, no Apotheosis gem or affix item, no wither rose. Throw an item at its feet: it never picks it up.
- [ ] Only one shade at a time: keep looking into the glass while the shade lives and no second one comes. After it is gone, looking does nothing for a minute and a half; then a held look wakes the mirror again.
- [ ] Walk far enough away that the shade's land unloads, and come back: the shade is gone and the mirror is resting. Log out and back in, and restart the server while a shade lives: no shade comes back.
- [ ] A mob-catching item (if the pack has one) cannot take a shade and let it out again; `/summon bsp_dungeons_bosses_loot:shade` is refused.
- [ ] An unarmed mirror (set down by hand) never ripples, clouds or wakes.

The block:
- [ ] The DBL-2e1 checks (silk touch, explosions, pistons, Create, FramedBlocks, pick-block) with the mirror: breaking either half with silk touch gives one mirror.
- [ ] Lag: several shades fighting at once, the F3 frame time and `/forge tps` compared to the empty corridor.
- [ ] The same in single player and on a Mohist server.

## DBL-2d1: the new blocks' groundwork (2026-12-17, unreleased)
No dungeon registers a copy in game yet, so these checks wait for the first structure that does (or a dev run with a copy registered by hand); a dev run can then move a copy's seal with `/dbl_dev seal slay`, `/dbl_dev seal return` and `/dbl_dev seal solve` while standing in it (`/dbl_dev seal` alone shows its state). The command exists only in dev runs.

The Legendary chest:
- [ ] Right-click the copy's Legendary chest while the copy is sealed: it stays shut, the lid does not move, and the action bar reads "The seal holds while the keeper lives." Nothing flickers open on the client.
- [ ] The same with an item in the hand, sneaking, and with a block in the hand (no block is placed against the chest).
- [ ] A creative player opens the sealed chest and finds their own loot; a survival player is still refused after.
- [ ] After `/dbl_dev seal slay`: two players each open it and find their own loot; taking it and opening again finds it empty; a relog and a server restart change nothing.
- [ ] After `/dbl_dev seal return`, it refuses again; after `/dbl_dev seal solve`, it opens with the boss alive.
- [ ] A hopper under the chest takes nothing, sealed or not.
- [ ] In a Region Guard arena copy the Legendary chest opens from the start.

Protected spots:
- [ ] A survival player mines a chest, a puzzle spot's block, a vault door block and an altar block of the copy: each comes back at once (no drop, no ghost block left on the client) and the action bar reads "An old binding holds this in place." Sneak-breaking a chest is refused the same way.
- [ ] A creative player breaks each of them.
- [ ] TNT, a creeper and a wither beside them: the protected blocks stay, the blocks round them go.
- [ ] A piston against a protected block, or pushing a block into an empty puzzle spot, does not move.
- [ ] Create's drill and saw (placed, and on a moving contraption), a Create contraption built round a chest, Mining Gadgets, the RFTools Builder (quarry, and move and swap), Chisels & Bits, Industrial Foregoing's block breaker and laser drill, Ballistix's explosives (the nuclear one and Rejuvination too), Nuclear Bombs and a Create Big Cannons shell: note what each does to a protected block.
- [ ] The same in single player and on a Mohist server.

## DBL-2d1b: Create and Chisels & Bits at protected spots (2026-12-17, unreleased)
These need a copy with protected spots registered (see DBL-2d1 above) and the pack's Create and Chisels & Bits.

Create:
- [ ] The log at start reads "Create found, contraptions never pick up a dungeon's protected spots".
- [ ] A mechanical piston, a mechanical bearing and a gantry built against a protected chest, and a contraption glued round one: none assembles, and the piston or bearing shows Create's "unmovable block" message on the goggles. The same contraptions against an ordinary block of the copy assemble as ever.
- [ ] A survival player cannot set a Mechanical Drill or a Mechanical Saw down inside the copy: the block does not appear (no ghost block on the client), the item stays in the hand, and the action bar reads "An old binding will not let this machine stand here." Outside the copy both go down as ever; inside, a creative player may.
- [ ] A deployer holding a drill, pointed inside the copy, does not set it down.
- [ ] Note what happens with a drill or saw that arrives without being placed inside: on a contraption built outside and driven in (piston, gantry, train), a drill pushed in by a piston contraption and left there, and a schematicannon printing one inside. These are not stopped (the brief's hazards).

Chisels & Bits:
- [ ] The log at start reads "Chisels & Bits found, a dungeon's protected spots cannot be chiselled".
- [ ] A survival player with a chisel cannot take a bit off a protected puzzle block, in every chisel mode (single bit, a whole block, a plane, a line); a block beside it chisels as ever; a creative player can chisel it. Note whether the client shows the bit gone for a moment before the server puts it back.
- [ ] Placing bits into a protected spot, and a pattern (single-use and multi-use, in each of its placement modes) over a protected spot: note what each does.
- [ ] The same in single player and on a Mohist server.

## DBL-2d1c: no item changes a protected spot (2026-12-17, unreleased)
These need a copy with protected spots registered (see DBL-2d1 above). Give the protected spots blocks to try: a log, a grass block, a dirt block, a tuft of short grass.

Tools:
- [ ] A survival player right-clicks a protected log with an axe: the log stays (no flicker of a stripped log on the client), the axe keeps its durability, no stripping sound plays, and the action bar reads "An old binding holds this in place." A log beside it strips as ever.
- [ ] The same with a shovel on a protected grass block (no path), a hoe on a protected dirt or grass block (no farmland), an axe on protected copper (no scraping or wax removal) and a shovel on a lit campfire at a protected spot.
- [ ] A creative player does each of them.
- [ ] A deployer holding an axe, pointed at a protected log: the log stays.

Placing:
- [ ] A survival player places a block on top of a protected tuft of grass (it would replace the tuft): the tuft stays, no ghost block is left on the client, the item stays in the hand.
- [ ] A bed whose head would land on a protected tuft: neither half appears and the bed stays in the hand.
- [ ] A block placed into an empty puzzle spot (air) goes in as ever (left to the puzzle tasks).
- [ ] A torch or block placed against a protected block (into the air beside it) goes in as ever.

Chisels & Bits' patterns:
- [ ] A survival player uses a pattern (single-use and multi-use, each placement mode: place, removal, impose, merge, carve) on a protected block, and on a block next to one: nothing changes, no bits arrive in the inventory or bit bag, no bits are taken, a single-use pattern is not used up, and the action bar reads the line above. Note whether the client's preview or a bit flickers.
- [ ] The same pattern two blocks away from every protected spot works as ever.
- [ ] Sneaking (the pattern placed at the exact point clicked) at the edge of a block next to a protected spot: refused too.
- [ ] A creative player uses each pattern on a protected block.
- [ ] Undo (Chisels & Bits' undo key) after a refused pattern does nothing to the protected block.
- [ ] All of the above in single player and on a Mohist server.


## DBL-2d2: the Totem Shard (2026-12-17, unreleased)
The three shapes have no creative tab: give them with `/give @s bsp_dungeons_bosses_loot:totem_shard_cluster` (and `totem_shard_spike`, `great_totem_shard`), or pick-block one in creative.

The look:
- [ ] Each shape stands on a floor, hangs from a ceiling and juts from each of the four walls, pointing away from the block it is set on; the great shard's tip carries on from its base with no gap or step at the join, in all six facings.
- [ ] The blades read as flat, broken crystal with jagged tops, pale violet, glowing evenly in the dark and in daylight; the glyph shows on both faces of the largest blade (spike and great shard) and is not seen through the blade.
- [ ] The crumbs at the foot look like end stone and sit on the support, not floating; nothing flickers where faces meet (z-fighting), and the block outline fits the shard.
- [ ] Pale violet motes drift up from each shape now and then, more often from the great shard.
- [ ] The three items look right in the hand (first and third person), in the inventory, on the ground and in an item frame; the great shard's item is not cut off.
- [ ] The tooltip reads "A shard of the Great Totem, still glowing where it broke." in grey.
- [ ] Breaking one plays amethyst's sound and shows violet break particles.

Light:
- [ ] In a dark room, the cluster lights its block to 7, the spike to 10 and the great shard's base and tip to 13 (F3 shows the block light).

Placing and breaking:
- [ ] A survival player sets each shape on a floor, a wall and a ceiling; on a fence post, a slab's side or any face that is not solid it is refused and the item stays in the hand, with no ghost block on the client.
- [ ] The great shard is refused with a block where its tip would go, and under the top of the world; set in water, both halves hold the water.
- [ ] A silk-touch pickaxe takes each shape as one item; breaking either half of the great shard gives one item and takes both halves. A plain pickaxe, a fortune pickaxe, a silk-touch shovel or axe, or a hand gives nothing.
- [ ] Taking away the block a shard grows from breaks it to nothing, for each shape.
- [ ] TNT and a creeper break shards to nothing; a piston pushing into one breaks it to nothing; a piston pushing its support away breaks it to nothing.
- [ ] A Create contraption with a shard on it will not assemble; a Mechanical Drill breaks a shard to nothing.
- [ ] A silk-touch pickaxe on its last use breaking the tip of a great shard: note whether an item comes (expected none; the base would give one).
- [ ] All of the above in single player and on a Mohist server.

## DBL-2d3: the Marked Tile (2026-12-17, unreleased)
The four tiles have no creative tab: give them with `/give @s bsp_dungeons_bosses_loot:marked_tile` (and `blackstone_marked_tile`, `basalt_marked_tile`, `end_stone_marked_tile`), or pick-block one in creative. Set the glyph and light with `/setblock ~ ~ ~ bsp_dungeons_bosses_loot:marked_tile[facing=up,glyph=5,light=lit]`.

The look:
- [ ] A floor of tiles reads as carved flagstones: each a sixteenth inside its block's edge, so a thin dark joint shows between neighbours; worn dark corners; a dark groove round the edge; the glyph cut into the middle. Nothing flickers where faces meet (z-fighting), and the block outline is a full block.
- [ ] The cut has depth: looking at a tile from the side, the cut's floor sits below the surface and is not seen through to the world below or beside it.
- [ ] All 16 glyphs (`glyph=0` to `glyph=15`) are clear and none looks like another; on a wall (`facing=north`, `south`, `east`, `west`) each glyph stands upright, not upside down or on its side; on a ceiling (`facing=down`) the glyph faces down.
- [ ] Each stone looks its own: temple stone (pale), blackstone (dark violet-grey), basalt (grey) and end stone (pale yellow). Note whether the basalt tile should carry bone, as the Ossuary's floors do.
- [ ] The items look like the block (glyph 0, lit) in the hand, in the inventory, on the ground and in an item frame; the four names read "Marked Tile", "Blackstone Marked Tile", "Basalt Marked Tile" and "End Stone Marked Tile".

The light in the cut:
- [ ] `light=dim`: the cut is dark grey and shaded with the world. `lit` teal, `half` pale blue, `wrong` red, `solved` gold, each drawn full bright: visible in a dark room and in daylight, the colour only in the glyph, not on the stone round it.
- [ ] In a dark room F3 shows the tile lighting its neighbours: 0 dim, 4 lit, half or wrong, 7 solved.
- [ ] `light=wrong` set by a command goes back to dim after one second.
- [ ] The dim glyph on blackstone is faint: say whether it should read more clearly.

Steps and hands (these need a registered copy: a dev run with a copy registered by hand and a test puzzle rule, or the first structure that registers one):
- [ ] A survival player walking onto a registered floor tile is reported once; standing, turning, crouching and walking about on it report nothing more; walking off and back reports again; walking from one tile straight onto the next reports the next.
- [ ] A jump on a tile and landing on it again reports nothing new; jumping from one tile onto another reports the other.
- [ ] Sprinting across a row of tiles reports each tile crossed (none skipped at sprint speed).
- [ ] An adventure player counts; a creative player, a spectator, a pig, a dropped item and an arrow on a tile, and redstone beside it, report nothing.
- [ ] A right-click on a registered wall tile reports once a click (holding the button repeats it); with a block in the hand nothing is placed in front of it; a creative player's click places as against stone. A floor or ceiling tile ignores a hand.
- [ ] A tile placed by staff outside a copy, or at a spot its copy did not register, does nothing for steps or hands.

Breaking, moving, placing:
- [ ] A survival player cannot break a tile with any tool (no crack shown); TNT and a creeper beside one leave it whole; a creative player breaks it with no drop.
- [ ] A survival player given a tile (`/give`) cannot set it down: the item stays and no ghost block stays on the client; a creative player sets it facing the face clicked.
- [ ] A piston cannot push or pull a tile; a Create contraption with a tile in it does not assemble; a Mechanical Drill does not break one.
- [ ] At a registered tile a survival player cannot place a slab, carpet, torch or any block on a floor tile, before a wall tile or under a ceiling tile, nor into a puzzle spot whose piece is gone; the action bar says "An old binding holds this in place."; the item stays in the hand and no ghost block stays on the client. A creative player can.
- [ ] A piston cannot push a block over a registered floor tile, nor extend its head over one.
- [ ] Not guarded (known limits, to see whether they matter in play): water or lava poured on a tile, sand or gravel falling onto one, snow, Chisels & Bits bits placed over one, a Create schematicannon.
- [ ] All of the above in single player and on a Mohist server.

## DBL-2d4: the Sealed Vault Door (2026-12-17, unreleased)
The four doors have no creative tab: give them with `/give @s bsp_dungeons_bosses_loot:sealed_vault_door` (and `blackstone_sealed_vault_door`, `basalt_sealed_vault_door`, `end_stone_sealed_vault_door`), or pick-block one in creative. A creative player sets one down by clicking the top of the block that will be the doorway's floor, looking the way the vault should be; it takes the three by three in front of them. Until a structure registers a dungeon's vault (DBL-2d8), a door in a world is decoration: it stands shut and answers nothing. The opening, the hands and the push need a registered copy (a dev run with a copy registered by hand, then `/dbl_dev seal slay|return|solve` standing in it).

The look:
- [ ] Shut, the door reads as two stone leaves under a carved lintel standing a little proud of the wall above the doorway, with dark jambs and bronze strips down both sides, a dark threshold, sunk panels on each leaf, three bronze straps with five studs each, and hinge pins at the outer edges. Nothing flickers where faces meet, at the lintel's back against the wall or where the frame meets the leaves.
- [ ] The round seal sits across the leaves' join: a stone disc with a dark rim, three bronze rings turned out of line, violet glyph marks on each ring and a violet boss in the middle. The lintel's three glyphs glow violet.
- [ ] The door looks the same facing each of the four ways (set one looking north, east, south and west); the frame and the leaves line up in each.
- [ ] Each stone looks its own: temple stone, blackstone, basalt and end stone, with the same bronze and glow.
- [ ] Seen from inside the vault, the leaves' backs are plain stone and nothing of the seal shows through.
- [ ] The leaves and the seal are drawn up to 96 blocks away; beyond that only the frame shows. Say whether that matters in a long corridor.
- [ ] The items look like a small door in the hand, the inventory, on the ground and in an item frame; the four names read "Sealed Vault Door", "Blackstone Sealed Vault Door", "Basalt Sealed Vault Door" and "End Stone Sealed Vault Door".
- [ ] Light passes a shut door (as vanilla's doors): the vault is lit a little through it.

Opening and shutting (a registered copy):
- [ ] After `/dbl_dev seal slay` with a player near, within half a second the rings turn into line one after another as their glyphs go from violet to teal, the seal draws back into the stone and is gone (about 1.5 s), then the leaves swing into the vault (about 1.5 s). The doorway can be walked through only once the leaves stand open. A deep resonating sound plays as it starts.
- [ ] After `/dbl_dev seal solve` the glyphs turn gold instead of teal.
- [ ] After `/dbl_dev seal return` the leaves swing home, the seal comes forward and the rings turn out of line (2 s in all), with a heavy door sound; the doorway is blocked from the start of the swing.
- [ ] A player who joins or comes into range while the door is open sees it open (not swinging); one who comes into range of a door that has not caught up sees it open or shut as they arrive.
- [ ] With no player within 32 blocks the door does not move; it catches up when one comes near.
- [ ] In an arena copy the door stands open from the start.

Never shut in (a registered copy):
- [ ] Standing in the open doorway at `/dbl_dev seal return`: the player is moved just out to the corridor side as the door shuts (watch for rubber-banding); with the corridor side blocked, just into the vault; a pig, a minecart and a boat likewise.
- [ ] A player walled in on both sides holds the door open; it shuts once one side is cleared.
- [ ] Sealed, a survival player inside the vault right-clicks the door: it opens (3 s), stays open 5 s, then shuts again. The glyphs stay violet. An adventure player inside can too; a creative player can from either side.
- [ ] Sealed, a hand from the corridor shows "The seal holds while the keeper lives." on the action bar, the glyphs flash red for a second and a dull click sounds; the door stays shut. Note whether the arm swing or any client flicker looks wrong.
- [ ] A deployer inside the vault right-clicking the door does not open it.

Breaking, moving, placing:
- [ ] A survival player cannot break any block of the door with any tool (no crack shown); TNT, a creeper and a wither beside it leave it whole; a creative player breaking any block takes the whole door with no drop. An open door's blocks cannot be clicked at all (break a shut one, or use `/setblock`).
- [ ] A survival player given a door cannot set it down: the item stays and no ghost blocks stay on the client.
- [ ] Nothing can be set in an open doorway (stone or a torch on the doorway's floor); water poured beside the doorway does not flow into it; sand dropped into it does not settle there.
- [ ] A piston cannot push or pull the door; a Create contraption with a door block in it does not assemble; a Mechanical Drill does not break one.
- [ ] The vault's walls, floor and ceiling (one block round the vault's inner space) take at least a minute to mine with the best pickaxe and Haste, on a client too (no block breaking and coming back); TNT in the vault and a piston against a wall leave them whole; the block behind a wall mines as usual.
- [ ] All of the above in single player and on a Mohist server.

## DBL-2d5: the Boss Altar (2026-12-17, unreleased)
The four altars have no creative tab: give them with `/give @s bsp_dungeons_bosses_loot:boss_altar` (and `blackstone_boss_altar`, `basalt_boss_altar`, `end_stone_boss_altar`), or pick-block one in creative. A creative player sets one down by clicking the top of a floor block: that spot becomes the altar's front middle, its front toward them, the back row behind. Until a structure registers a dungeon's altar and Legendary chest (DBL-2d8), an altar in a world is decoration: no ember, no seal, no words. The seal, the glyphs and the words need a registered copy whose altar box holds the six blocks and whose Legendary chest stands on the step (a dev run with a copy registered by hand, then `/dbl_dev seal slay 10`, `slay`, `return` or `solve` standing in it).

The look:
- [ ] The altar reads as a stone slab on two carved trestles over a dark plinth: sunk dark panels with a lighter inset on the trestles' fronts, a rounded rail along each trestle's top, a dark band under the slab, a pale strip along the slab's front edge with eight small carved glyphs on it, and a bronze eight-sided brazier with dark coals in the middle of the slab. Nothing flickers where faces meet, where the brazier's two turned halves cross or where the plinth meets the floor.
- [ ] The low dark step in front shows round the foot of a chest standing on it (the chest stands two pixels into it).
- [ ] The altar looks the same facing each of the four ways (set one looking north, east, south and west); the parts line up across the six blocks in each.
- [ ] Each stone looks its own: temple stone, blackstone, basalt and end stone, with the same bronze; the frieze's strip and the trestles' insets in each stone's accent tone.
- [ ] Walking on the slab, the player stands on its top (a little over a block high), not sunk into it; the outline when looking at each block follows the slab, trestles and brazier.
- [ ] The items look like a small altar in the hand, the inventory, on the ground and in an item frame; the four names read "Boss Altar", "Blackstone Boss Altar", "Basalt Boss Altar" and "End Stone Boss Altar".

The seal and the ember (a registered copy, the Legendary chest on the step):
- [ ] While the boss lives the brazier's coals glow and flicker orange, flames and a little smoke rise from it, and it lights the room (light 10). Three bands of violet glyphs, each tilted its own way, turn round the chest at different speeds and directions; they do not cut through the chest.
- [ ] `/dbl_dev seal slay 10`: within half a second the ember goes out (a fizz), the bands widen, turn teal and fade (2 s); over the next ten minutes the frieze's glyphs light one by one in orange from the left, all eight by the end.
- [ ] `/dbl_dev seal slay` (no time): the ember goes out and no glyph lights; a hand says "The keeper sleeps."
- [ ] `/dbl_dev seal solve` while the boss lives: the bands fade in gold (2 s), the frieze lights gold from the left, the ember keeps burning.
- [ ] `/dbl_dev seal return`: the ember catches (a whoosh and a low chime), the frieze goes dark and the bands close back round the chest in violet (1.5 s).
- [ ] A sealed chest on the step: a survival player's right-click shows "The seal holds while the keeper lives." and the bands flash red for a second. Note whether Lootr's client side shows the lid moving or any flicker.
- [ ] A player who joins or comes into range sees the altar as it stands (no replayed animation); with no player within 32 blocks it does not change, and catches up when one comes near.
- [ ] An altar whose copy's Legendary chest stands elsewhere shows the ember and the frieze but no bands.
- [ ] In an arena copy the altar stands still: no ember, no bands, no glyphs, no words.
- [ ] The bands and the glyphs are drawn up to 96 blocks away. Shaders and Embeddium draw them as without.

The hand's words (a registered copy):
- [ ] A right-click on any of the six blocks shows on the action bar: "The keeper is awake." (sealed); "The keeper is awake, but its seal lies broken." (solved); after `slay 10`, "The keeper stirs within minutes."; after `slay 30`, "within the hour"; after `slay 120`, "within hours". An item in hand does not get used on the altar.

Breaking, moving, placing, loot:
- [ ] A survival player cannot break any block of the altar with any tool (no crack shown); TNT, a creeper and a wither on it leave it and the chest on its step whole; a creative player breaking any block takes the whole altar with no drop.
- [ ] A survival player given an altar cannot set it down: the item stays and no ghost blocks stay on the client.
- [ ] A piston cannot push the altar; a Create contraption with an altar block does not assemble; a Mechanical Drill does not break one.
- [ ] Two players open the unsealed chest one after the other: each gets their own loot once; a second open shows it empty; nothing drops when the chest is blown at or sneak-broken (both refused).
- [ ] A hopper (and a Create funnel or chute, if to hand) under the Legendary chest takes nothing, sealed or open, and the loot is still there for the player.
- [ ] All of the above in single player and on a Mohist server.

## DBL-2d7a: the Turning Plinth and the light of the shard (2026-12-17, unreleased)
The four plinths have no creative tab: give them with `/give @s bsp_dungeons_bosses_loot:turning_plinth` (and `blackstone_turning_plinth`, `basalt_turning_plinth`, `end_stone_turning_plinth`), or pick-block one in creative. A creative player sets one down with a mirror on top, its front (the bronze index tooth) toward them; other tops with `/setblock ~ ~ ~ bsp_dungeons_bosses_loot:turning_plinth[top=statue,turn=2]` (`mirror`, `statue`, `socket`, `shard`; `turn` 0 to 7) or the debug stick. Until a structure registers a dungeon's puzzle (DBL-2d8), a plinth in a world is decoration: it does not turn and shows no light. The light of the shard needs a copy registered by hand in a dev run with the puzzle `light_of_the_shard` and its spots (the shard's plinth, the mirrors, a wall Marked Tile as the lens), then `/dbl_dev seal return` or `solve` standing in it.

The look:
- [ ] The plinth reads as a worn square foot with darker corners and a cut groove, a fluted eight-sided drum with two dark bands, a bronze index tooth at the front, and a stone disc in a bronze rim with eight small glyphs round its edge. Nothing flickers where the drum's turned faces cross or where the disc meets the drum.
- [ ] Each top: the mirror (an oval of silvered glass, the same on both sides, in a bronze rim with studs, held between two bronze posts on a bar), the hooded keeper in the stone's accent tone holding a small glowing shard, the empty socket (a stone cup with a bronze rim and a dark hollow), and the shard's socket with three small glowing crystals. The mirror and the keeper rise a little above the block; nothing is cut off at any angle.
- [ ] Each stone looks its own: temple stone, blackstone, basalt and end stone, with the same bronze.
- [ ] The items look like a small plinth with its mirror; the four names read "Turning Plinth", "Blackstone Turning Plinth", "Basalt Turning Plinth" and "End Stone Turning Plinth".
- [ ] The outline when looking at it follows the foot, the drum and the lower part of the top; a player can stand on the foot's edge but not walk through the drum.

The turn and the light (a registered copy with the light of the shard):
- [ ] A survival or adventure player's right-click on a mirror turns its disc and mirror a quarter in half a second, smoothly, with a stone grind and two clicks; clicking again while it turns does nothing; holding the button turns it once per half second.
- [ ] The glyph at the index tooth glows teal on every working plinth and stays lit after each turn (it dims while the disc turns); the shard's plinth's glyph glows violet and the shard lights the room (light 7).
- [ ] A creative player's right-click with a block places the block against the plinth; it never turns.
- [ ] A right-click on the shard's plinth shows "The shard's plinth is fixed: the light starts here." and it does not turn.
- [ ] The beam: a thin bright teal line with a soft halo leaves the shard at the height of the mirrors' middles, turns at each mirror the way its plane sends it, ends on a block's face or at the lens's face, and stops at a mirror while it turns. It passes through glass and through players; a stone set in its way cuts it within half a second, and taking the stone away lets it run on.
- [ ] Turning the mirrors until the light reaches the lens: a bright chime, the lens and every plinth turn gold, the beam turns gold, the vault door opens and the altar shows the seal broken. Every later right-click shows "The lens holds the light: the seal stays broken until the keeper returns." and nothing turns.
- [ ] `/dbl_dev seal return`: the mirrors turn to a new start (each turning in half a second), the lens goes dark, the plinths and the beam go back to teal, and the beam does not reach the lens at the start.
- [ ] Leave the puzzle's room far enough for its chunks to unload, `/dbl_dev seal return`, come back: the mirrors stand at the new start as soon as they load.
- [ ] The beam is drawn up to 64 blocks away and while the shard's plinth itself is out of view; shaders and Embeddium draw it as without.
- [ ] In an arena copy the plinths stand still and dim, no beam, and a hand does nothing.

Breaking, moving, placing:
- [ ] A survival player cannot break a plinth with any tool (no crack shown); TNT, a creeper and a wither leave it whole; a creative player breaks it with no drop.
- [ ] A survival player given a plinth cannot set it down: the item stays and no ghost block stays on the client.
- [ ] A piston cannot push a plinth; a Create contraption with a plinth does not assemble; a Mechanical Drill does not break one.
- [ ] All of the above in single player and on a Mohist server.

## DBL-2d7b: the Puzzle Lever and the pouring channels (2026-12-17, unreleased)
The four levers have no creative tab: give them with `/give @s bsp_dungeons_bosses_loot:puzzle_lever` (and `blackstone_puzzle_lever`, `basalt_puzzle_lever`, `end_stone_puzzle_lever`), or pick-block one in creative. A creative player sets one down on the face clicked (a floor, a wall or a ceiling), its front (the pips) toward them, a three-way lever at the left; other kinds with `/setblock ~ ~ ~ bsp_dungeons_bosses_loot:puzzle_lever[face=wall,facing=south,ways=pull]` (`ways` `three`, `two`, `pull`; `notch` `left`, `both`, `right`) or the debug stick. Until a structure registers a dungeon's puzzle (DBL-2d8), a lever in a world is decoration: it does not move and shows no light. The pouring channels need a copy registered by hand in a dev run with the puzzle `pouring_channels` and its spots in order (the three-way levers, the top fork first; the floor Marked Tiles as the moulds; one wall Marked Tile per mould as the gate), then `/dbl_dev seal return` or `solve` standing in it.

The look:
- [ ] The lever reads as a bevelled stone plate with darker worn corners, a dark slot across it between two bronze rails, a bronze haft with two collars rising from the slot to a carved knob in the stone's accent tone, and small dark cups under the slot: three on a three-way lever, two on a two-way lever, one (at the right) on a pull.
- [ ] On a floor, a wall and a ceiling, facing each of the four ways: the plate lies against what it is set on, the pips sit under the slot (below it on a wall), and the handle leans to the player's left at "left" seen from the front (on a ceiling it leans the other way).
- [ ] Each stone looks its own: temple stone, blackstone, basalt and end stone, with the same bronze.
- [ ] The items look like the plate with its upright handle and one teal pip; the four names read "Puzzle Lever", "Blackstone Puzzle Lever", "Basalt Puzzle Lever" and "End Stone Puzzle Lever".
- [ ] The outline when looking at it covers the plate and the handle; a player walks over a floor lever's plate and through its handle.

The throw and the pouring channels (a registered copy with the pouring channels):
- [ ] A survival or adventure player's right-click on a three-way lever swings the handle one notch in 0.3 s, smoothly, with a heavy clack: left, both, right, both, left. Clicking again while it swings does nothing; holding the button throws it about three times a second.
- [ ] A two-way lever swings between left and right; a pull swings out to the right, holds 0.6 s, and swings back with a ratchet; a click while it is out or on its way back does nothing.
- [ ] The pip at the notch glows teal on every working lever and the light around it is 4; it moves to the new notch as the handle lands.
- [ ] A creative player's right-click with a block places the block against the lever; it never moves.
- [ ] While any sluice swings the moulds are dark; when all are at rest the moulds the gold reaches glow teal and the wanted moulds' gate tiles glow pale.
- [ ] Throwing the sluices until the gold fills exactly the gate's moulds: a bright chime at the gate, the moulds, the gate tiles and the levers turn gold, the vault door opens and the altar shows the seal broken. Every later right-click on a lever shows "The moulds are full: the seal stays broken until the keeper returns." and nothing moves.
- [ ] `/dbl_dev seal return`: the sluices swing to a new start, the moulds go dark and then show the new start's gold, the gate shows its new moulds, and the start's gold does not fill exactly the gate's moulds.
- [ ] Leave the puzzle's room far enough for its chunks to unload, `/dbl_dev seal return`, come back: the sluices stand at the new start as soon as they load.
- [ ] No redstone: a redstone lamp or dust beside the lever, and a comparator reading it, stay dark at every notch; a redstone block beside it does not move it.
- [ ] In an arena copy the levers stand still and dark, and a hand does nothing.

Breaking, moving, placing:
- [ ] A survival player cannot break a lever with any tool (no crack shown); TNT, a creeper and a wither leave it whole; a creative player breaks it with no drop.
- [ ] Digging out the block a wall or floor lever is set on leaves the lever where it is; water poured beside it flows round it and never washes it away.
- [ ] A survival player given a lever cannot set it down: the item stays and no ghost block stays on the client.
- [ ] A piston cannot push a lever; a Create contraption with a lever does not assemble; a Mechanical Drill does not break one.
- [ ] All of the above in single player and on a Mohist server.

## DBL-2d7c: the Puzzle Piece and the counterweights (2026-12-18, unreleased)
The four pieces have no creative tab: give them with `/give @s bsp_dungeons_bosses_loot:puzzle_piece` (and `blackstone_puzzle_piece`, `basalt_puzzle_piece`, `end_stone_puzzle_piece`), or pick-block one in creative. A creative player sets one down as a weight of 1; other kinds with `/setblock ~ ~ ~ bsp_dungeons_bosses_loot:puzzle_piece[kind=cut]` (`kind` `weight`, `shard`, `cut`, `cast`, `mould`; `turn` 0 to 3; `flipped`; `lifted`) and what it carries with `/data merge block ~ ~ ~ {weight:5,glyph:3,cells:1234}` (cells: a cut stone's 16 bits or a mould plate's 25, row by row from the north-west). Until a structure registers a dungeon's puzzle (DBL-2d8), a piece in a world is decoration: it does not lift. The counterweights need a copy registered by hand in a dev run with the puzzle `counterweights` and its spots: the sill spots (where the five stones of 1, 2, 3, 5 and 8 stand, and a free one or more), the pan spots over the pan's floor Marked Tiles (registered too), and the gate's wall Marked Tiles in order (17 of them show any weight); then `/dbl_dev seal return` or `solve` standing in it.

The look:
- [ ] A weight reads as a bevelled stone block with darker worn corners, taller the heavier it is, the bronze pips of its weight on its front (one to eight, as dice), and a small bronze lifting ring on two lugs on top. Check each weight from 1 to 8.
- [ ] A shard lies in a carved stone cradle with its violet crystals standing in the dark slot, glowing in the dark; a cut stone is a dark tablet with raised cells of the accent stone; a cast piece is a bronze ingot with a dark glyph cut in its top (check a few of the 16); a mould plate is a stone plate in a bronze frame with dark holes.
- [ ] Each stone looks its own: temple stone, blackstone, basalt and end stone, with the same bronze.
- [ ] The items look like a weight of 5; the four names read "Puzzle Piece", "Blackstone Puzzle Piece", "Basalt Puzzle Piece" and "End Stone Puzzle Piece".
- [ ] The outline when looking at a piece fits it, and rises with it when lifted; a player walks over a cut stone's tablet and a mould plate and bumps into a weight.
- [ ] Breaking a piece in creative shows stone particles.

Lifting and setting (a registered copy with the counterweights):
- [ ] A survival or adventure player's right-click on a stone lifts it in 0.2 s with a stone scrape: it hangs about a third of a block over its spot, a teal ring glows on the floor under it, and the light around it is 4.
- [ ] A right-click on the floor of a free spot (a sill spot, or a pan tile with nothing on it) sends the stone there in an arc of 0.6 s that rises a little over half a block and glows as it flies, landing with a thunk; the arc is drawn smoothly between spots up to several blocks apart and is seen from 64 blocks away.
- [ ] A right-click on the lifted stone sets it back down where it lies with a soft thunk.
- [ ] Holding a stone, a right-click on another stone shows "That spot is taken."; a second player's right-click on a lifted stone shows "Someone else holds that piece."
- [ ] A lifted stone falls back by itself after 10 seconds, when its player walks more than 8 blocks away, dies, logs out, goes through a portal or turns creative.
- [ ] Water or snow poured into a free spot: a stone set there clears it. A block that fell into a free spot (sand, gravel): "That spot is blocked."
- [ ] A creative player's right-click with a block places the block against the piece; it never lifts.
- [ ] The pan's tiles under the stones glow teal once each stone has landed (dark while one is flying); when the pan holds more than the gate's weight they glow red for a second. The gate's tiles show the weight as a tally: that many tiles from the first glow pale.
- [ ] Setting stones until the pan holds exactly the gate's weight: a bright chime at the gate, the pan's tiles and the gate's tally turn gold, the vault door opens and the altar shows the seal broken. Every later right-click on a stone shows "The pan holds the gate's weight: the seal stays broken until the keeper returns." and nothing lifts.
- [ ] `/dbl_dev seal return`: every stone flies home to where it started, all at once, any lifted one drops first, the pan goes dark and the gate shows its new weight.
- [ ] Leave the room far enough for its chunks to unload, `/dbl_dev seal return`, come back: the stones fly home as soon as the room is loaded.
- [ ] In an arena copy the pieces stand still and a hand does nothing.

Breaking, moving, placing:
- [ ] A survival player cannot break a piece with any tool (no crack shown); TNT, a creeper and a wither leave it whole; a creative player breaks it with no drop and nothing in their inventory.
- [ ] Water poured beside a piece flows round it and never washes it away or fills it.
- [ ] A survival player given a piece cannot set it down: the item stays and no ghost block stays on the client.
- [ ] A piston cannot push a piece; a Create contraption with a piece does not assemble; a Mechanical Drill does not break one.
- [ ] No piece ever reaches a survival player's inventory, a hopper or the ground in any of the above.
- [ ] All of the above in single player and on a Mohist server.

## DBL-2d7d: the Libation Basin and the libation basins (2026-12-18, unreleased)
The four basins have no creative tab: give them with `/give @s bsp_dungeons_bosses_loot:libation_basin` (and `blackstone_libation_basin`, `basalt_libation_basin`, `end_stone_libation_basin`), or pick-block one in creative. A creative player sets one down empty, of size 3, its front toward them; other sizes and water with `/setblock ~ ~ ~ bsp_dungeons_bosses_loot:libation_basin[size=8,level=5,light=lit]` (`size` 3 to 12; `level` 0 to 12, never shown above the size; `light` `dim`, `lit`, `solved`; `chosen`; `facing`). Until a structure registers a dungeon's puzzle (DBL-2d8), a basin in a world is decoration: a hand chooses nothing. The libation basins need a copy registered by hand in a dev run with the puzzle `libation_basins` and its spots in this order: the three basins (I, II, III), a spill lever (a floor or wall Puzzle Lever set to `ways=pull`), then the wall's Marked Tiles: one over each basin (naming it), then twelve for the measure's tally; then `/dbl_dev seal return` or `solve` standing in it.

The look:
- [ ] A basin reads as a square stone font with darker worn corners on its rim, a small pouring lip with a groove at its front, a dark bowl floor as deep as its size (size 3 shallow, size 12 most of the block), thin cut lines inside the back wall one per measure, and a row of small notches across its face with a dark gem under each. Check sizes 3, 7 and 12.
- [ ] With water, the gems from the left light up to the level, teal (gold once solved), glowing in the dark; the light around a basin holding water is 4 (7 solved).
- [ ] The water's surface stands at its level, a measure a pixel above the bowl's floor, in the keepers' blue, gold once solved, and is seen through from above like water.
- [ ] Each stone looks its own: temple stone, blackstone, basalt and end stone.
- [ ] Basins set facing each way have their lip and notches toward their front; a structure turned turns them.
- [ ] The items look like a basin of 8; the four names read "Libation Basin", "Blackstone Libation Basin", "Basalt Libation Basin" and "End Stone Libation Basin".
- [ ] The outline fits the font and the bowl; a player standing in a deep bowl stands on its floor.
- [ ] Breaking a basin in creative shows stone particles.

Choosing and pouring (a registered copy with the libation basins):
- [ ] A survival or adventure player's right-click on a basin with water chooses it with a stone tap: a teal glow brightens round its rim in 0.2 s. A right-click on an empty basin shows "That basin is empty."
- [ ] A right-click on another basin pours the chosen one into it: the water falls in the one and rises in the other over 0.9 s, smoothly, a stream of drops arcs from the first to the second with a pour's sound, and it splashes on landing; the rim's glow goes out. The water that moves is the least of what the first holds and what the second has room for.
- [ ] A right-click on a full basin while holding a choice shows "That basin is full." and the choice stays; on the chosen basin it sets it down; a second player's right-click on a chosen basin shows "Someone else has chosen that basin."
- [ ] A choice ends by itself after 10 seconds, when its player walks more than 8 blocks away, dies, logs out, goes through a portal or turns creative.
- [ ] Right-clicking with a water bucket, an empty bucket, a bottle or a lava bucket in hand chooses or pours as an empty hand does: the item is unchanged and the basin takes or gives no water. Sneaking with a water bucket pours water on top of the font as against any block; it never fills the bowl. Rain and snow never fill it.
- [ ] A creative player's right-click with a block places the block against the basin; it never chooses.
- [ ] The wall: the tile over the named basin glows pale, and that many tally tiles from the first glow pale for the measure.
- [ ] Pouring until the named basin holds exactly the measure: once the last pour has ended, a bright chime at the wall, the basins' gems, the water, the levers and the wall turn gold, the vault door opens and the altar shows the seal broken. Every later right-click on a basin or the spill lever shows "The basin holds the measure: the seal stays broken until the keeper returns." and nothing moves.
- [ ] The spill lever: pulled, it springs back after 0.6 s with a ratchet; the basins drain and refill to the start over 0.9 s with a splash, and every choice ends. A right-click while a pour runs does nothing.
- [ ] `/dbl_dev seal return`: the basins take their new sizes (the bowls deepen or rise), the first full and the others empty, any choice ends, and the wall names the new basin and measure.
- [ ] Leave the room far enough for its chunks to unload, `/dbl_dev seal return`, come back: the basins take their new start as soon as the room is loaded.
- [ ] In an arena copy the basins stand still and dark and a hand does nothing.

Breaking, moving, placing:
- [ ] A survival player cannot break a basin with any tool (no crack shown); TNT, a creeper and a wither leave it whole; a creative player breaks it with no drop and nothing in their inventory.
- [ ] Water poured beside a basin flows round it and never fills it or washes it away.
- [ ] A survival player given a basin cannot set it down: the item stays and no ghost block stays on the client.
- [ ] A piston cannot push a basin; a Create contraption with a basin does not assemble; a Mechanical Drill does not break one; a comparator beside it reads nothing; a dispenser with a bucket facing it does not fill or empty it.
- [ ] All of the above in single player and on a Mohist server.

## DBL-2d9: puzzle test rooms (2026-12-19, dev runs only)
In a dev run (`./gradlew runClient`), an operator types `/dbl_dev puzzle` to list the rooms, then `/dbl_dev puzzle <id>` (`light_of_the_shard`, `pouring_channels`, `counterweights`, `libation_basins`), optionally followed by a stone (`temple`, `blackstone`, `basalt`, `end_stone`; without one, the puzzle's own dungeon's stone). The room is built two blocks in front, facing the way you look, with a doorway toward you; it is registered as a dungeon copy with that puzzle, so the checks of DBL-2d3 and DBL-2d7a to 2d7d that need "a registered copy" can be done there, and `/dbl_dev seal`, `seal return`, `seal solve` and `seal slay` work standing in it. `/dbl_dev puzzle clear` (standing in a room, or within 32 blocks of one) takes it away and puts back the land it replaced. The command does not exist outside a dev run.

- [ ] Each of the four rooms builds on flat land, on a hillside, in a cave and over water, facing each of the four ways: walls, floor, the doorway and a lantern on each corner; the pieces stand where the brief's puzzle has them, the pieces lit teal at once (the plinths, the levers, the gems), the mirrors and sluices turning or swinging to their start, the gate, tally or naming tiles showing the roll.
- [ ] The light of the shard: the beam leaves the shard along the first row; turning mirrors by hand leads it to the lens in the back wall; the chime, gold, and `/dbl_dev seal` says "open"; `/dbl_dev seal return` turns the mirrors to a new start.
- [ ] The pouring channels: seven sluices on the back wall in a tree, the top fork first; the gold runs into the moulds on the floor below; the gate's pale tiles over the moulds it wants; throwing the sluices until the gold fills exactly those moulds solves it.
- [ ] The counterweights: five stones of 1, 2, 3, 5 and 8 on the sill to your left with one free spot, the pan of four tiles to your right, the gate's tally across the back wall; setting stones on the pan until it holds the gate's weight solves it.
- [ ] The libation basins: three basins against the back wall, the first full; the naming tile over the named basin and the tally above; the spill lever beside them; pouring until the named basin holds the measure solves it.
- [ ] Each stone: `/dbl_dev puzzle counterweights blackstone` (and `basalt`, `end_stone`) builds the room's walls, floor and pieces in that stone.
- [ ] Refused with a line and nothing changed: building where a chest, sign or other block entity stands inside the room's space, over a dungeon copy or another test room, across the world border, above the build height, or where part of the land is not loaded; `clear` from more than 32 blocks from any room.
- [ ] `clear` from inside: the room is gone, the land, water and plants as they were (no items dropped, no block entity left), and `/dbl_dev seal` there says "Not inside a registered dungeon copy."
- [ ] Build a room, stop the server, start it again: `/dbl_dev seal` still works in the room and `clear` still puts the land back.
- [ ] Lift a stone or choose a basin, then `clear`: the lift or choice ends without an error and nothing reaches an inventory.
- [ ] In a game started from the built jar (not a dev run), `/dbl_dev` does not exist.

## DBL-3b: the dungeon exporter and the test copy's file (2026-12-19, unreleased)
Nothing places the file in a world yet (DBL-3c does); these checks are on the tools and the mock-up page.

- [ ] `python3 tools/gen_structures.py carvers_deep 1S` prints "all export checks passed" and writes `dungeons/carvers_deep/1s.nbt`; run again, the file's bytes are the same.
- [ ] `python3 tools/structure_palette.py` lists no kind without a block.
- [ ] `node tools/preview/dryrun.js` passes for every `tools/preview/*_versions.html` page.
- [ ] Open `tools/preview/carvers_deep_versions.html` in a browser, design 1 at S, M and L: the antechamber holds one puzzle, ROLL TRAPS steps through the counterweights (the rig, five stones on a sill, the pan of four floor tiles, the gate's seventeen tiles in the far wall), the rail yard and the fitting stones; the Legendary chest stands on the step in front of the altar; the colours are as before.


## DBL-3c: the dungeon structure and the test copy in the world (2026-12-19, unreleased)
The test copy does not appear in new land by itself yet (DBL-4). Place it as an operator with `/place structure bsp_dungeons_bosses_loot:carvers_deep_1s` in a normal world (survival-like land, not a flat world), standing a little away from where it should go: its footprint's middle lands in the middle of your chunk, on the surface, and it reaches about 40 blocks down.

- [ ] The copy appears at once: the Open Pit's entrance at the surface, its two levels below, the boss corridor and the boss room at the bottom; walls, floors, stairs of slabs, rails, ladders, lanterns, fences, bars and chains joined as on the page; no hole or stray block at a chunk border.
- [ ] In a dev run, `/dbl_dev seal` standing inside it names a registered copy, sealed. Stop the server and start it again: still the same copy (no second one).
- [ ] Every chest is a Lootr chest. Opening a Basic, Mid or vault chest gives you placeholder vanilla items; a second player opening the same chest gets their own; opening it again later gives you nothing new. A survival player cannot break a chest.
- [ ] The Legendary chest stands on the step in front of the Boss Altar, the way the altar faces, and refuses you while the seal holds ("The seal holds while the keeper lives."); a creative player opens it.
- [ ] The antechamber holds the counterweights: five stones on the sill, the pan of four floor tiles, the gate's seventeen tiles showing a pale tally. Setting stones on the pan until it holds the tally's weight solves it: the pan and gate turn gold, the vault door opens, the Legendary chest opens for each player once. Neither the rail yard nor the fitting stones ever appear.
- [ ] Place several copies (move a few chunks each time): the trap spots differ between copies (pits of different depths, arrows, statues, vents, runes, mirrors, blades; now and then a Sealing Room before the boss), the three dressed rooms change kind, and every trap block works (armed) inside the copy.
- [ ] The vanilla traps (dispensers, tripwire, pit lids and plates) are there but do nothing yet (DBL-3b2).
- [ ] No mob, spawner or monster appears from the structure; the copy brings no water or lava flooding its corridors (the lava pit's lava stays in its pit); gravel and sand in the copy stay in place until something next to them changes.
- [ ] In a world without Lootr (remove it from a test instance): the chests are vanilla chests with the same tables; the Legendary chest refuses survival players while sealed and opens once for everyone after; a second player finds it empty.
- [ ] In single player and on a Mohist server: the same.


## DBL-3c2: land fluids sealed beside a copy (2026-12-19, unreleased)
Place the test copy with `/place structure bsp_dungeons_bosses_loot:carvers_deep_1s` as in DBL-3c, in land with water under the surface (near a river, a lake or an aquifer: a swamp or a river's bank works; look underground with spectator mode first).

- [ ] Walk every corridor and room of the copy and wait a minute in each level: no water or lava pours in from the land and none stands in a corridor; the lava pit's own lava stays in its pit.
- [ ] Where land water or lava met the copy, a patch of the land's own ground stands instead (stone, deepslate, dirt, sandstone and so on, as around it); it looks like the land, not like the copy's bricks.
- [ ] A waterlogged block of the land at a copy's wall (glow lichen, dripstone, a mangrove root) is still there, dry.
- [ ] Place a copy in a lake or by the sea: water touching the copy's open space above ground is sealed with the ground beside it (stone where only water touches it), and no water flows into the entrance; describe how it looks.
- [ ] A copy written in new land (DBL-4, once copies appear by themselves): the same in every copy found; no corridor flooded.

## DBL-3d: traps come back with the boss (2026-12-19, unreleased)
In a dev run, place the test copy with `/place structure bsp_dungeons_bosses_loot:carvers_deep_1s` as in DBL-3c, and find a copy with statues, mirrors, runes, vents or tiles (place a few). Standing inside it, `/dbl_dev seal return` brings its boss back.

- [ ] Break every trap block you can reach with a silk-touch pickaxe: each drops its trap once (a statue or a mirror once for both halves). `/dbl_dev seal return`: every one is back where it stood, facing as before, and works (armed: a tile cracks, a vent burns, the statue watches, the rune sends). F3 shows `restored=true` on them.
- [ ] Break the traps that came back, with a silk-touch pickaxe: nothing drops. Return the boss again: they come back again, and still drop nothing.
- [ ] Build on a few trap spots before the return (a stone block, a torch, a crumbling tile from your inventory on a vent's spot, a plank where a statue's top stood): after `/dbl_dev seal return` your blocks are still there, and the statue whose top you built over has not come back as half a statue. Take your blocks away: nothing comes back until the next return.
- [ ] Set a silk-touched trap of your own back on its own spot: the return leaves it, and silk touch gives it back to you.
- [ ] Stand where a statue or a mirror stood and return the boss: it does not come back on top of you; step away, and it appears within a second.
- [ ] Break some traps, note a block inside the copy, walk far enough away that the copy's land unloads (more than your view distance; F3 + G shows chunk borders), and return the boss from there with `/execute positioned <x y z inside the copy> run dbl_dev seal return`. Walk back: the traps are back as soon as their land is in view. The return itself loads nothing (no lag spike, `/forceload query` unchanged).
- [ ] Stop the server between the return and walking back: after the restart the traps still come back when you walk in.
- [ ] Watch from a second client while the traps come back: they appear without flicker or a missing face, the statue's head and the mirror's glass draw correctly, a Sealing Room's doors stand open.
- [ ] The same in single player and on a Mohist server.


## DBL-3b3: room for the guards and the boss (2026-12-19, unreleased)
No guard or boss appears yet (DBL-3e and DBL-10); this task only keeps their places open. Place the test copy with `/place structure bsp_dungeons_bosses_loot:carvers_deep_1s` as in DBL-3c.

- [ ] Place copies (move a few chunks each time) until the cutting room on level 1 (the room north of the copy's middle) is dressed as an office (tables with cloth, books along the walls, a lectern in one corner). Its far corner (south-east) holds no plinth and no bust; everything else in the office stands as in other offices.
- [ ] In every copy you place, the boss room's floor and the corridors where guards will stand are clear to two blocks high: nothing a room's dressing, a trap or the puzzle sets down stands at head height there.
- [ ] Open `tools/preview/carvers_deep_versions.html` in a browser, design 1 at S, M and L: the page looks as before.


## DBL-3e: the guards (2026-12-19, unreleased)
In a dev run, place the test copy with `/place structure bsp_dungeons_bosses_loot:carvers_deep_1s` as in DBL-3c, in survival mode at a difficulty above peaceful, at night or day. `/dbl_dev seal` standing inside it shows its guard places, how many wait and how many guards live; `/dbl_dev seal return` brings its boss back.

- [ ] Walk in from the surface: guards (husks and cave spiders, one or two at each place) appear as you come within about 16 blocks of each place, not before. None is a baby, a jockey or wears armour; none burns in daylight in the open pit.
- [ ] Walk in again in creative or spectator mode in a fresh copy: no guard appears.
- [ ] Kill the guards of one room: they drop rotten flesh, string or spider eyes and experience as any husk or cave spider would, and nothing else. Walk away and back, relog, bring a second player: that room stays empty.
- [ ] Leave a few guards alive, walk far enough away that the copy's land unloads, come back: they are still there (they never despawn), and drop no item you threw at them (they pick up nothing).
- [ ] `/dbl_dev seal return` with some rooms cleared and some guards alive: walking back into the cleared rooms wakes their places again; a room whose guard still lives gets no second one.
- [ ] Set the difficulty to peaceful, walk into a fresh copy, then set it back: the guards appear at the next second while you stand near.
- [ ] Kill every guard of a copy: the vault door and the Legendary chest stay sealed (only the boss and the puzzle open them).
- [ ] The same in single player and on a Mohist server.

## DBL-2f5: the rail yard (2026-12-19, unreleased)
No dungeon copy rolls the rail yard yet (the Carvers' Deep's page lays its yard in DBL-8a). In a dev run, `/dbl_dev puzzle rail_yard` (optionally a stone) builds the yard of seven switches and eight bays two blocks in front of you; `/dbl_dev seal`, `seal return` and `seal solve` work standing in it; `/dbl_dev puzzle clear` takes it away. Work it in survival or adventure mode.

- [ ] The room: the start just inside the doorway, the rails running away from you and forking three times into eight bays against the back wall, a marked floor tile under each of the seven switches, four two-way Puzzle Levers on the floor to your left of the start, and eight gate tiles on the back wall, each above its bay. Bay 1 is on your left. A cart stands on the start.
- [ ] Every rail joins up as drawn (no rail bent toward a neighbour it should not meet), in each of the four facings.
- [ ] The floor tiles under the switches the cart would pass glow teal and the rest are dark; the levers' pips glow teal; one gate tile glows pale (the gate's bay).
- [ ] Throwing a lever: while it swings nothing changes; when it lands, each switch it throws turns to its other curve with an iron clank, and the teal tiles follow the new route.
- [ ] Right-clicking the cart sends it: it rolls along the rails at about five blocks a second, smoothly (no jumps or jitter), with the minecart's rolling sound, turning at each switch the way its curve points, into a bay; it waits there two seconds and is back at the start. You never sit in it.
- [ ] A wrong bay: that bay's gate tile glows red for a second and the action bar reads "The cart rolls into bay N; the gate wants bay M." with the right numbers.
- [ ] While the cart runs, a lever or the cart answers "The cart is running." and nothing moves.
- [ ] The gate's bay: a chime at the gate, the route's tiles, the gate tile and the levers turn gold, `/dbl_dev seal` says the seal is open; every later lever or cart click reads "The cart has reached the gate's bay: the seal stays broken until the keeper returns."
- [ ] `/dbl_dev seal return` while the cart runs: it is back at the start at once, the levers swing to the left, the switches take a new start and a new gate tile glows pale.
- [ ] The cart: hitting it in survival does nothing; a creative player's blow takes it away with no item dropped, and a new cart is on the start the next time a lever is thrown; a zombie or a pig led into it does not get in; pushing it off the start by walking into it, it goes back at the next lever throw or send.
- [ ] A survival player cannot break a rail, the floor under a rail or a switch tile; a creative player can.
- [ ] Leave the room far enough for its chunks to unload, `/dbl_dev seal return`, come back: the levers stand at the left as soon as they load and the switches at the new start; there is still exactly one cart.
- [ ] `clear` takes the cart away with the room.
- [ ] The same in single player and on a Mohist server.

## DBL-2f6: the fitting stones (2026-12-20, unreleased)
No dungeon copy rolls the fitting stones yet (the Carvers' Deep's page lays its socket in DBL-8a). In a dev run, `/dbl_dev puzzle fitting_stones` (optionally a stone) builds a room two blocks in front of you: four cut stones on the floor, two on each side with a gap between, a free spot in the middle, and the socket of sixteen marked tiles in the back wall. `/dbl_dev seal`, `seal return` and `seal solve` work standing in it; `/dbl_dev puzzle clear` takes it away. Work it in survival or adventure mode.

- [ ] The stones: dark tablets with raised cells in three to six cells' shapes, one cell of each a shade lighter (its first cell: the top-left one as you would see it set in the wall, looking at the wall). Each stone lies turned some way.
- [ ] The socket: a few tiles dim (rock), the rest pale (the hole to fill).
- [ ] Right-clicking a stone lifts it (it rises and glows teal); right-clicking it again turns it a quarter, clockwise as you look down at it, with a stone scrape, and it stays lifted; it stays up for ten seconds after the last turn. Sneak and right-click it (with a block in your hand too) and it settles where it lies, and no block is placed.
- [ ] Holding a stone, right-click a socket tile: the stone arcs over and stands in the wall over the tile you clicked, drawn full size as carved blocks a little proud of the wall, one over each tile it fills, with a thin teal line round its outline; the tiles it fills glow teal once it lands. Where its lighter cell cannot go on that tile but another of its cells can, it sits so that cell is on the tile.
- [ ] Holding a stone, right-click a tile where it cannot sit (off the edge, on rock, over another stone): the tile glows red for a second, the action bar reads "The stone will not sit there." (on rock: "That cell is rock: no stone sits there."), and the tile is pale again after.
- [ ] Right-click a set stone, or any tile it fills: it arcs back to its place on the sill, lying flat.
- [ ] Right-click a socket tile with nothing held: "Lift a stone from the sill first." A second player clicking your held stone: "Someone else holds that piece."; clicking a second stone while holding one: "You already hold a stone."
- [ ] Fill every pale tile: a chime at the socket, every filled tile and the stones' outlines turn gold, `/dbl_dev seal` says the seal is open; every later click on a stone or tile reads "The socket is full: the seal stays broken until the keeper returns." and nothing moves.
- [ ] Each of the four facings: the stones' lighter cells and their shapes in the wall match what you see lying on the floor as you face the wall (the side toward the wall goes up), and the set stones stand flat against the back wall.
- [ ] Looking at a set stone from the side and from close up: the carved faces line up with the tiles, no face flickers against another, and the outline looks right where two stones meet.
- [ ] `/dbl_dev seal return`: every stone, set, lifted or moved, goes back to its own place on the sill at once, lying, with new shapes and turns; the socket shows new rock.
- [ ] Drop sand or gravel in front of the socket (it settles on the floor in front of the bottom row): a stone whose first cell would go there hears "That spot is blocked."; `/dbl_dev seal return` clears it and nothing drops.
- [ ] Leave the room far enough for its chunks to unload, `/dbl_dev seal return`, come back: the stones go home with their new shapes within half a second of the room loading.
- [ ] A survival player cannot break a stone or a tile; a creative player can.
- [ ] The same in single player and on a Mohist server.

## DBL-8a1: the Carvers' Deep's three palettes (2026-12-20, unreleased)
Place the test copy as in DBL-3c (`/place structure bsp_dungeons_bosses_loot:carvers_deep_1s` in a normal world), moving a few chunks between copies, until you have seen all three palettes.

- [ ] Each copy is in one palette throughout: grey stone, stone brick and andesite with deepslate below; pink granite with mud brick, red brick and polished granite below; or tuff with deepslate brick and smooth basalt. No block of another palette's dress shows in it.
- [ ] Over a dozen copies, each palette turns up now and then (about a third each); `/place structure` twice at the same spot gives the same palette.
- [ ] In each palette: walls, fences and the andesite, granite or deepslate walls on posts join their neighbours as on the page; slabs, trapdoors, ladders, rails and lanterns sit as in the grey copy; the counterweights' gate weight is the palette's polished stone.
- [ ] The vault door, the Boss Altar, the marked tiles, the puzzle stones, the trap blocks and the chests look the same in every palette.
- [ ] Where a granite or tuff copy meets ordinary stone land, the seam is acceptable to the eye; water sealed against a copy's corridor shows as plain ground (stone, or the copy's granite or tuff beside it).
- [ ] Stop the server and start it again with a copy's chunks unloaded, then walk back in: chunks written after the restart are in the same palette as the rest.
- [ ] The same in single player and on a Mohist server.

## DBL-8a2: the Carvers' Deep's nine forms (2026-12-20, unreleased)
Place each form with `/place structure bsp_dungeons_bosses_loot:carvers_deep_<form>` (`1s`, `1m`, `1l`, `2s`, `2m`, `2l`, `3s`, `3m`, `3l`) in a normal world, moving a few chunks between copies; place each several times until it has rolled each of its three puzzles (`/dbl_dev seal` names the puzzle).

- [ ] The rail yard: the yard lies flat across the antechamber with the cart on its start; the four levers stand on the floor beside the start, lever 1 the outermost on the cart's left; the eight gate tiles are in the far wall, one behind each bay. Throw levers and send the cart: it follows the switches to a bay, a wrong bay lights its tile red, the gate's bay solves the copy.
- [ ] The fitting stones: the socket is four tiles by four in the far wall, its bottom row on the floor; three stones (small copies) or four lie on the floor three blocks out with one free spot between them. Lift, turn and set the stones until the socket is full: the copy is solved.
- [ ] The counterweights in the Slanted Mine and the Workshop Terraces: the crane rig, the pan of four tiles, the six-spot sill with its five stones and the seventeen gate tiles in one wall. Solve by hand.
- [ ] In each form, the lengthened antechamber reads as one room with the yard clear of the spiral stair or the stair's foot; nothing (a guard, a chest, rubble) stands on the rails.
- [ ] The Slanted Mine and the Workshop Terraces: the Boss Altar with the Legendary chest on its step, sealed until the boss is slain or the puzzle solved; the vault door opens on the seal; the Terraces' vault is a box room behind its door holding the two Epic chests, and its walls mine at a minute a block.
- [ ] The small Open Pit's upper corridors: a Sealing Room rolled there closes on all sides (no sand runs out into another corridor) and its lever is in reach.
- [ ] Gravel and sand: no rubble falls when you touch it, break a block beside it or open a pit's trapdoors; rubble over open space shows as cobblestone, granite or cobbled deepslate in the copy's palette.
- [ ] Ladders: every ladder (the hut's hatch, the scaffolds, the shafts) stays put when you break or place a block beside it; the hatch ladder in a room hangs on a timber post.
- [ ] Deep pits in the middle and large Open Pit never open into the corridor or room below.
- [ ] The same in single player and on a Mohist server.

## DBL-8a3: the Carvers' Deep walk-through (2026-12-20, unreleased)
Use a normal world in survival with operator rights. Place each form with `/place structure bsp_dungeons_bosses_loot:carvers_deep_<form>` (`1s`, `1m`, `1l`, `2s`, `2m`, `2l`, `3s`, `3m`, `3l`), moving a few chunks between copies. Stand inside a copy and run `/dbl_dev seal`: it names the copy's puzzle and its palette (A, B or C). Place each small form until it has rolled each of its three puzzles.

Every form:
- [ ] The copy sits in the land with nothing cut off at a chunk edge; no water or lava runs into its rooms or corridors; no mob stands in it when it is first seen (guards appear only once you walk in).
- [ ] `/dbl_dev seal` says "sealed", the puzzle and the palette; the copy's blocks are that palette's (grey stone brick and andesite, pink granite and mud brick, or tuff and deepslate brick).
- [ ] Walk from the entrance to the altar: every room and corridor can be reached on foot (ladders, stairs, shafts), and the secrets open.
- [ ] The Boss Altar stands in the boss's chamber with one Legendary chest on its step, facing the room; it stays shut while the copy is sealed ("sealed" on the action bar).
- [ ] The vault door is shut while sealed, and the vault behind it holds two Epic chests; the vault's walls and the altar take a minute a block to mine, and protected chests cannot be broken.
- [ ] Every other chest opens and gives its own loot once to each player; a second player gets their own.
- [ ] Each trap place holds a working trap (pits, arrow runs, pendulums, vents, Sealing Rooms, Memory Stones and the rest), armed, facing along its corridor.
- [ ] Guards (husks and cave spiders) appear at their places as you come within 16 blocks, one or two at each, and do not despawn.
- [ ] The puzzle shows its first roll as you enter the antechamber: the counterweights' gate tiles lit to the gate's weight; the rail yard's switches set, its gate's bay lit pale and its cart on the start; or the fitting stones' socket tiles lit pale where a stone must go, dark where the rock is.
- [ ] Solve it by hand: the vault door opens and the Legendary chest opens. `/dbl_dev seal return` seals the copy again with a new roll.
- [ ] Middle and large forms: Magnatite ore shows in small veins in the walls (deepslate Magnatite on the lower levels), more of it deeper down; none in the vault's or the boss chamber's walls, beside a door, or in a trap's or the puzzle's blocks. Mining it gives BSP-Core's Magnatite as anywhere else. Small forms show none.
- [ ] Two copies of the same form placed at different spots have their ore in different places; the same copy placed again at the same spot (same seed) has it in the same places.

The small forms' puzzles:
- [ ] The counterweights: lift stones from the sill and set them on the pan until it holds the gate's weight; the copy is solved only when the last stone settles.
- [ ] The rail yard: set your own minecart on a rail of the yard (in the gate's bay, say), throw the levers that lead to the gate's bay and right-click the yard's cart: it runs through to the bay and solves the copy; your own cart is still there afterwards, no rail has dropped, and the yard's cart goes back to its start.
- [ ] The fitting stones: lift each stone, turn it in the hand, and set it in the socket where it fits; the last one solves the copy.

Arenas:
- [ ] A small copy placed as an arena by BSP-Region Guard (once DBL-6 is in) is open from the start, its Legendary chest opens, and no guard appears. Until then this cannot be seen in game: a placed copy registers as a world copy.

- [ ] Stop the server with a copy half loaded and start it again: walking back in, the rest of the copy (ore included) is written as before and the copy is still one copy (`/dbl_dev seal` gives the same copy number).
- [ ] The same in single player and on a Mohist server.

## DBL-8a2b: a Sealing Room at every trap place, and the large Open Pit's ore cart (2026-12-20, unreleased)
Use a normal world in survival with operator rights. Place the forms with `/place structure bsp_dungeons_bosses_loot:carvers_deep_<form>`, moving a few chunks between copies; place a form several times to see its trap places roll different traps.

- [ ] The small Slanted Mine (`2s`): the two crosscuts from the upper station to the bunk room and to the workshop are longer than before; the hut's hatch still drops into the workshop. The middle Slanted Mine (`2m`): the flooded crosscut to the smithy is longer and the smithy's piston door still opens into the true reliquary.
- [ ] The Workshop Terraces (`3s`, `3m`, `3l`): each corner store's corridor leaves its workshop, turns once and runs straight into the store; the trap place stands in that straight run. In `3s` and `3l` the corridor from the antechamber to the cistern is longer and the boss, the altar and the guards stand in the cistern as before.
- [ ] Wherever a Sealing Room is rolled (any form, any trap place): step on its plate; both doors shut, sand pours and no sand runs out of the room into another corridor or room; the lever is in reach above the sand and opens the doors. Nothing (rubble, a lamp) stands over the plate.
- [ ] Every other trap a moved place rolls (pits, arrow runs, pendulums, vents, runes and Memory Stones, mirrors, watchers) works there as in any corridor, and no pit opens into a room below.
- [ ] The large Open Pit (`1l`): the rails on the pit floor that the preview page shows a loaded ore cart on are one whole rail line, with no barrel and no ore block on it; the copy's only Magnatite is in its veins in the walls.
- [ ] The same in single player and on a Mohist server.

## DBL-8a2c: no rubble on floor traps (2026-12-20, unreleased)
Use a normal world in survival with operator rights. Place the Open Pit and Slanted Mine forms (`1s`, `1m`, `1l`, `2s`, `2m`, `2l`) with `/place structure bsp_dungeons_bosses_loot:carvers_deep_<form>`, several times each, and walk their collapsed corridors (the ones with cracked walls and fallen stone).

- [ ] Wherever a trap place in a collapsed corridor rolled Crumbling Tiles: no stone or gravel stands on any tile; every tile cracks and breaks when stepped on.
- [ ] Wherever it rolled Flame Vents: no block stands on any grate; every grate bursts on its beat.
- [ ] Wherever it rolled a Recall Rune: nothing stands on the rune; stepping on it sends you back.
- [ ] Wherever it rolled a pit (shallow, deep, spike or lava): nothing stands on its lid; the lid opens under you and nothing falls in with you.
- [ ] Fallen stone and gravel elsewhere in those corridors are still there; only the trap's own floor is cleared.
- [ ] The same in single player and on a Mohist server.

## DBL-2f5c: the rail yard's cart held while its land loads (2026-12-20, unreleased)
The hold lasts only the few ticks a freshly loaded chunk takes to load its creatures, so it is hard to catch by hand. Use a normal world in survival with operator rights and a Carvers' Deep copy that rolls the rail yard (`/dbl_dev seal` inside a copy names its puzzle; place forms with `/place structure bsp_dungeons_bosses_loot:carvers_deep_<form>` until one does).

- [ ] Go far enough away for the copy's land to unload, come back (or teleport straight to the yard's start) and right-click the cart at once: either it runs, or the action bar reads "The cart is held a moment; try again." and it stays on the start. A click a moment later sends it.
- [ ] Every run, however soon after arriving, rolls all the way into a bay; the cart never vanishes or stops in the middle of the yard.
- [ ] With the land loaded, the cart is sent at the first click as before; the levers are never held.
- [ ] The same in single player and on a Mohist server.

## DBL-2f5b: a dungeon's rails kept from fluids and buckets (2026-12-20, unreleased)
Use a normal world with operator rights and a Carvers' Deep copy that rolls the rail yard (`/dbl_dev seal` inside a copy names its puzzle; place forms with `/place structure bsp_dungeons_bosses_loot:carvers_deep_<form>` until one does), or `/dbl_dev puzzle rail_yard` for the yard's test room. Bring water and lava buckets and a dispenser.

- [ ] In survival, empty a lava bucket at the block beside one of the yard's rails so the lava would go into the rail's own block (aim at the face that looks at the rail): nothing is poured, the rail stays, the bucket stays full, and the action bar reads "An old binding holds this in place." No lava flickers on the rail and the bucket in your hand never shows empty, even for a moment.
- [ ] In survival, empty a water bucket straight onto one of the yard's rails: refused the same way; the rail is not waterlogged.
- [ ] Empty water and lava buckets one block away from the rails: they pour as usual, flow up to the rails and stop there; no rail is waterlogged, washed off or dropped, and the cart still runs the yard.
- [ ] Put a water source on each side of one of the yard's rails: the rail stays dry. (A rail of your own, outside the dungeon, between two water sources does become waterlogged.)
- [ ] A dispenser facing one of the yard's rails, loaded with a lava bucket and powered, spits the bucket out instead of pouring it.
- [ ] In creative, the same lava pour takes the rail, as in vanilla.
- [ ] A rail you place yourself outside a dungeon is washed off by a poured lava bucket, as in vanilla.
- [ ] The game starts with no mixin error in the log (search for `bsp_dungeons_bosses_loot.mixins.json`), in single player, on a Forge server and on a Mohist server.

## DBL-3b2: the arrow traps and pits work by themselves (2026-12-21, unreleased)
Use a normal world in survival with operator rights. Place Carvers' Deep forms with `/place structure bsp_dungeons_bosses_loot:carvers_deep_<form>` (any of `1s`, `1m`, `1l`, `2s`, `2m`, `2l`, `3s`, `3m`, `3l`) until you find an arrow trap (string across a corridor, dispensers in both walls) and a pit (a lid of trapdoors with a stone pressure plate before it).

- [ ] Walk into an arrow trap's string: every dispenser of that trap, in both walls, shoots once, and no other trap fires. Standing in the string, nothing shoots again; step out and back in and they shoot again.
- [ ] Each end of the string meets a tripwire hook in the wall. No redstone shows in the corridor; it can be found only by digging into the wall behind the dispensers.
- [ ] Cut the string with shears and walk through: nothing shoots.
- [ ] Step on a pit's plate: the whole lid opens at once, the middle trapdoor too, and you fall in if you walk on. About a second after nothing stands on the plate, the lid shuts.
- [ ] Break the plate while standing on it: the lid shuts at once.
- [ ] A pressure plate and trapdoors you set yourself, inside or outside a copy, work only as in vanilla (a trapdoor opens only where the plate's power reaches it).
- [ ] In the large Open Pit (`1l`), the level-3 corridor west of the lower hall no longer runs along the cutting chamber's wall; its trap place, whichever trap it rolls, works.
- [ ] In the middle and large Slanted Mine (`2m`, `2l`), a pit's plate in the flooded corridor stands on a floor block and does not pop off.
- [ ] The trapdoors make their sound when the lid opens and shuts, for a player watching from nearby.
- [ ] The same in single player and on a Mohist server.

## DBL-3c3: no block-entity warnings when a dungeon is made with new land (2026-12-21, unreleased)
Dungeons are not yet made with new land on their own (that comes with DBL-4), and `/place structure` writes into the running world, which never had these warnings. To try it now, add a data pack with a structure set for a Carvers' Deep form (for example `random_spread`, spacing 6, separation 3) and explore new land; otherwise check it once DBL-4 is in.

- [ ] Explore new land until several copies have been made: the server log has no "Tried to load a block entity" and no "Tried to access a block entity before it was created" lines.
- [ ] In a copy made with new land, the Watcher Statue watches, the Mirror Shade wakes, the Boss Altar and the vault door work, every chest opens with its loot, and the arrow traps shoot, as in a placed copy.
- [ ] The same on a Mohist server.

## DBL-4a: the Carvers' Deep made with new land (2026-12-23, unreleased)
Use a new world (or land never visited) on a server with the jar and the pack.

- [ ] `/locate structure #bsp_dungeons_bosses_loot:carvers_deep` names a place; travelling there, a Carvers' Deep copy stands in that chunk, its landmark on the surface.
- [ ] Several copies found that way: all three designs and all three sizes turn up, roughly a few hundred blocks to a thousand or more apart.
- [ ] No copy stands in a sea, a river or on a beach, or with an edge reaching into one (look along coasts and rivers).
- [ ] The Structure Compass lists the dungeon (by the tag, by each form, or both: note which) and points to the same copy `/locate` names.
- [ ] A copy found in new land registers as a placed one does: `/dbl_dev seal` there names its puzzle and palette, its chests open with their loot once per player, its guards wake, its traps work.
- [ ] The server log has no "Structure set salt clash" line with the pack's mods, and (D488) no "Tried to load a block entity" or "Tried to access a block entity before it was created" line after exploring.
- [ ] With `carversDeep = false` in `config/bsp_dungeons_bosses_loot-common.toml` and a restart, `/locate structure #bsp_dungeons_bosses_loot:carvers_deep` finds nothing and new land has no new copy; set back to `true` and restart: copies again.
- [ ] `/place structure bsp_dungeons_bosses_loot:carvers_deep_1s` still places a copy where you stand, also on a beach.
- [ ] On a Mohist server, the same.

DBL-4c (2026-12-24) measured these in a dev world with the game's own biomes only (no pack), so every box above still needs the pack:
- `/locate` by the tag and by a form's id names the nearest copy (304 blocks from the centre on seed 20261224), and twelve copies made there stood where it said, each in the index once and turned as its seed says.
- About half of all regions hold a copy (508 and 526 of 1,024 on two seeds), every design and size about equally, the four turns about a quarter each.
- Known to fail until DBL-4d: a river crosses about one copy in seven between the points the rule reads (the box "with an edge reaching into one"), and on slopes rooms open sideways to the air where the ground falls away.
- No "Tried to load a block entity" or "Tried to access a block entity before it was created" line in the dev log after making twelve copies (D488); the pack's log still needs looking at.
- [ ] Walk-through (D525), in a dev client with `level-seed=20261224` in a new world: the middle Slanted Mine near 2290, 13330 and the large Open Pit near -11220, 11670. DBL-4d's slope rule no longer makes either in new land, so place each first at its start chunk's middle, which rolls the same copy: `/place structure bsp_dungeons_bosses_loot:carvers_deep_2m 2296 100 13336` and `/place structure bsp_dungeons_bosses_loot:carvers_deep_1l -11224 100 11672`. Both stand on sloping ground where some rooms are open at the side; note whether the openings look like part of the dungeon or like missing walls, and whether a room opens into a cave.

## DBL-5a3: placing under water and lava (2026-12-26, unreleased)
GameTests place copies in flooded far land and stir the fluid; what only a running game shows:

- [ ] `/dbl place carvers_deep 1m at <x> <z>` over a deep ocean says the copy goes under water, names the airlock's door, and places it on the bed.
- [ ] Swimming down the well beside the house, along the way under its floor and up into the pool, the trapdoor opens from below, and you climb out into a dry, lit room; the door opens onto the copy's entrance, and the copy is dry.
- [ ] The copy's roofs and walls over open rooms are its own stone with sea lanterns; nothing leaks after a while, nor after breaking and putting back a block next to the pool.
- [ ] Drowned or fish do not come up through the shut trapdoor.
- [ ] Under a lava lake (or the Nether's lava sea), with fire resistance, the same way in works; after a few minutes nothing in or on the copy has caught fire (the Slanted Mine's headframe is the one to watch).
- [ ] `/dbl place carvers_deep 3s` over the ocean is refused for its airlock; a site half on a beach is refused for the water.
- [ ] `/dbl remove` inside it puts back the ocean, the airlock included.

## DBL-5a2: the placement api (2026-12-26, unreleased)
GameTests drive the api on a test server; what only a running network shows:

- [ ] `/dbl cancel <job>` drops a job queued behind another (or still waiting for far land), and refuses one already writing.
- [ ] Once Server Utilities' staff panel uses the api: a report there matches `/dbl place` for the same place, PLACE starts it, the job's progress and its pause for a player show, and REMOVE takes it away.
- [ ] A panel left open over a restart shows the job resuming and asks for a new report.

## DBL-5a1: placing a dungeon by command, and removing it (2026-12-25, unreleased)
Use a server with the jar and the pack, as an operator. GameTests drive the job in far test land; what only a running game shows:

- [ ] `/dbl place carvers_deep` where you stand shows the report and a green `[Place]`; clicking it queues the job and, a moment later, the copy stands round you on the ground (step out first: a player inside refuses the site). Tab completion offers the dungeon and its forms.
- [ ] `/dbl place carvers_deep 3l at <x> <z>` for land far from any player says the land is not loaded; run again a few seconds later, it shows the report.
- [ ] Clicking `[Place]` more than a minute after the report says it is too old.
- [ ] While the copy is written, the server keeps up (no lag spike over a few ticks); Distant Horizons shows the copy once its chunks are sent again.
- [ ] Trees standing on the footprint are gone, none left floating over the copy; the land round it is untouched.
- [ ] A pond, a totem, a Region Guard claim and a hillside near or under a site each give their refusal or warning.
- [ ] The placed copy works as one made with new land: its guards wake, its puzzle can be solved, its chests give loot once.
- [ ] `/dbl_dev seal` (dev runs only) inside it names its turn.
- [ ] `/dbl remove` inside it, then `[Remove]`, puts back the land as it was, trees and chests included; nothing drops on the ground. `/dbl remove` in a copy made with new land is refused.
- [ ] A restart in the middle of writing or removing finishes the job after the restart.
- [ ] Walking into a copy while it is being written pauses it (the staff member who started it is told once); walking out lets it finish.
- [ ] `/dbl remove` while someone stands in the copy is refused, naming them.
- [ ] Guards of a removed copy that were far away (their land not loaded) are gone when you go back there.
- [ ] `/dbl placed` lists the copy, then nothing once it is removed.
- [ ] On a Mohist server, the same.

## DBL-4e: the size is rolled first (2026-12-24, unreleased)
Use a server with the jar and the pack, in a new world or land never visited. GameTests check the pick in a test overworld of their own; what only real land shows:

- [ ] Of a dozen copies found with `/locate structure #bsp_dungeons_bosses_loot:carvers_deep` (move on past each before locating again), about a quarter are large (the surveys found 24 %).
- [ ] `/locate structure bsp_dungeons_bosses_loot:carvers_deep_3l` (a form's own id) still finds a copy of that form, and the Structure Compass still points to copies.
- [ ] `/place structure bsp_dungeons_bosses_loot:carvers_deep_2s` still places that form wherever it is run.
- [ ] Making new land around copies feels no slower than before DBL-4e.
- [ ] On a Mohist server, the same.

## DBL-4d: no copies on steep ground or across rivers (2026-12-24, unreleased)
Use a server with the jar and the pack, in a new world or land never visited. GameTests check both rules in a test overworld of their own; what only real land shows:

- [ ] Copies found with `/locate structure #bsp_dungeons_bosses_loot:carvers_deep` stand on ground that is roughly level across them: no corner of a copy more than about 12 blocks above or below its middle's ground.
- [ ] No river runs through a copy, including between its corners; walk along a few rivers near copies.
- [ ] Copies are rarer than before DBL-4d (about one in every three regions of 1,024 by 1,024 blocks rather than one in two), and `/locate` still finds one within a few thousand blocks.
- [ ] `/place structure bsp_dungeons_bosses_loot:carvers_deep_1s` still places a copy on a hillside and by a river.
- [ ] With the pack's Terralith and Biomes O' Plenty land, copies still turn up in their biomes (mountains and canyons will hold fewer).
- [ ] On a Mohist server, the same.

## DBL-4b1: copies turn (2026-12-23, unreleased)
Use a server with the jar and the pack; a new world, or land never visited.

- [ ] Several Carvers' Deep copies found with `/locate structure #bsp_dungeons_bosses_loot:carvers_deep` face different ways; `/dbl_dev seal` inside each (dev runs only) names its turn, which matches what you see.
- [ ] In a turned copy: ladders sit on their walls, rails join up and the rail yard's cart runs, levers, tiles and the counterweights' gate read the right way, the altar's Legendary chest sits on its step facing out like the altar, vault doors open into their vaults, chests and dispensers face into their rooms, statues and mirrors look along their corridors, blades swing across them, tripwires and arrow traps fire.
- [ ] Decorated pots in a turned copy face the way the room's other dressing does.
- [ ] Each puzzle of a turned copy can be solved by hand (driven to a solve by GameTest in every turn since DBL-4b2; see below).
- [ ] No turned copy reaches into a sea, river, beach or stony shore with a corner.
- [ ] A copy made before this version still faces as it did.
- [ ] On a Mohist server, the same.

## DBL-4b2: the puzzles in turned copies (2026-12-23, unreleased)
Nothing changes in play; GameTests solve each small form's three puzzles in every turn. What only a client and a real server show:

- [ ] In copies facing each of the four ways (`/dbl_dev seal` names the turn), each puzzle solved by hand: the counterweights' stones lifted and set on the pan, the gate's tally reading as in an unturned copy; the rail yard's levers thrown and its cart sent, the cart running the rails it should and stopping in the gate's bay; the fitting stones lifted, turned in the hand and set in the socket.
- [ ] A fitting stone looks the same on the sill, in the hand and in the socket whichever way the copy faces: its cells drawn as its shape, its first cell lighter, nothing mirrored.
- [ ] A stone's lift and set (its short arc) and the rail yard's cart move smoothly in a turned copy.
- [ ] With BSP-Region Guard, an arena pinning a small Carvers' Deep form at each turn (0, 90, 180, 270) places it facing that way, whole, on the arena's ground, and nothing of it outside the arena. Its `/dbl_dev seal` line says "turn unknown" (such a copy keeps no start).
- [ ] On a Mohist server, the same.

DBL-4b2c (2026-12-23) adds one page check (every form's rail-yard start leads onto the yard one way only, in every palette and turn); nothing changes in play and there is nothing more to check in a client.


## DBL-2f1: the glyph murals and the founders' stars (2026-12-26, unreleased)
No dungeon copy rolls either puzzle yet (the First Reliquary is laid in DBL-8b). In a dev run, `/dbl_dev puzzle glyph_murals` or `/dbl_dev puzzle founders_stars` (optionally a stone) builds a room two blocks in front of you.

- [ ] Glyph murals: the back wall holds four rows of five tiles (I and II above, III and IV below, each from your left): each row's first tile glows teal with a glyph, and its next one, two, three or four tiles glow pale (the numeral). The floor's nine tiles, two apart, show glyphs and are dim.
- [ ] Step on the tile with mural I's glyph: it glows teal with a soft chime. Step on mural II's, III's and IV's glyphs in turn (off onto the stone between each time): each lights teal, and the fourth brings a chime and turns the floor and the murals gold; `/dbl_dev seal` says the seal is open. Walking over the floor afterwards changes nothing.
- [ ] `/dbl_dev seal return`, then step on a wrong glyph partway through the order: every floor tile glows red for a second with a low note, then goes dim, and the order starts from mural I again (stepping on mural I's glyph then counts as the first step).
- [ ] Standing still on a tile, or jumping on it, counts once; stepping off onto the stone and back on is a new step.
- [ ] Founders' stars: four to six ceiling tiles glow pale (the stars), the others are dim. Stepping on a floor lantern lights it teal with a soft tap; stepping on it again puts it out. Lighting exactly the lanterns under the stars brings a chime and turns the stars and those lanterns gold; with one extra lantern lit it does not solve.
- [ ] Looking up from each lit lantern, a star is directly overhead, in each of the four facings of the room.
- [ ] `/dbl_dev seal return` in each room: new glyphs (or new stars), every floor tile dim, unsolved.
- [ ] Leave a room far enough for its chunks to unload, `/dbl_dev seal return`, come back: the tiles show the new roll as the room loads.
- [ ] Take a few right steps (or light a few lanterns), restart the server, come back: the lit tiles are still lit and the order goes on from where it was.
- [ ] A survival player cannot break a tile; a creative player can, and creative and spectator players' steps count for nothing.
- [ ] The same in single player and on a Mohist server.

## DBL-2f2: the bell peal (2026-12-27, unreleased)
No dungeon copy rolls it yet (the First Reliquary is laid in DBL-8b). In a dev run, `/dbl_dev puzzle bell_peal` (optionally a stone) builds a room two blocks in front of you.

- [ ] The back wall holds a five by five board: one tile in each column glows pale, and every tile of a row shows the same glyph. Five bells stand across the room, each with a dim floor tile in front showing a glyph that matches one of the board's rows.
- [ ] Each bell sounds a different note when rung by hand, from the side you face; the bell whose tile matches the board's top row sounds highest. The notes sound like steps of one scale.
- [ ] Ring the bells in the board's order (column by column from your left): each note turns teal on the board; the fifth brings a full peal and turns the notes and the bells' tiles gold; `/dbl_dev seal` says the seal is open. Ringing afterwards changes nothing.
- [ ] `/dbl_dev seal return`, then ring a wrong bell partway through: the bells' tiles glow red for a second with a low note, the board's notes go pale again, and the peal starts from the first note.
- [ ] Double-clicking a bell counts as one note; clicking it again after half a second is a second ring.
- [ ] A button or lever powering a puzzle bell, an arrow and a thrown trident leave it silent and still; the same on a bell outside the room ring it as usual.
- [ ] A creative player's ring sounds and swings the bell and counts for nothing; a survival player cannot break a bell or a tile.
- [ ] Leave the room far enough for its chunks to unload, `/dbl_dev seal return`, come back: the board shows the new roll. Ring two right bells, restart the server, come back: the two notes are still teal and the peal goes on.
- [ ] The same in single player and on a Mohist server, where the bell mixin must apply (no mixin error in the log).

## DBL-2f3: the turning rings and the shadow clock (2026-12-28, unreleased)
No dungeon copy rolls them yet (the Shard Circle is laid in DBL-8c). In a dev run, `/dbl_dev puzzle turning_rings` or `/dbl_dev puzzle shadow_clock` (optionally a stone) builds a room two blocks in front of you.

The turning rings:
- [ ] Three rings of eight floor tiles round the room's middle, each tile showing a glyph; the tile of each ring nearest the back wall (the gate) glows pale, the rest are dim. Three levers on the back wall, outer ring to inner from your left, with the keystone's three teal tiles above them.
- [ ] Pull the outer ring's lever: it swings out and springs back with a ratchet, and the outer ring's glyphs move one tile clockwise (seen from above) with a grinding sound. In some rolls the middle ring turns with it; pulling the middle lever may turn the inner one too; the inner lever turns only the inner ring.
- [ ] A hand on a lever while it is out or springing back does nothing.
- [ ] Turn the rings until each ring's gate tile shows its keystone glyph (outer, middle, inner): every tile and lever turns gold with a chime, and `/dbl_dev seal` says the seal is open. Pulling afterwards turns nothing and says the seal stays broken.
- [ ] `/dbl_dev seal return`: new glyphs, the rings at a new start, the levers lit teal again.

The shadow clock:
- [ ] Twelve dim floor stones round a short stone pillar (the gnomon), each with its own glyph; the shard in its cradle by the doorway; three teal tiles on the back wall, hours I, II and III from your left.
- [ ] For hour I, find the stone showing the tablet's first glyph (where the sun stands) and lay the shard on the stone opposite it: lift the shard by hand, then use the top of the stone. The stone turns teal with a soft chime.
- [ ] Lay it on a stone that is not the next shadow: every stone flashes red with a low note, the hours start again, and the shard stays there.
- [ ] Lay it back in its cradle partway: the teal stones stay lit, and the next hour goes on from there.
- [ ] The three hours in order: the three stones and the tablet turn gold, `/dbl_dev seal` says the seal is open, and the shard can no longer be lifted.
- [ ] `/dbl_dev seal return`: the shard flies back to its cradle and the stones and tablet show a new roll.

Both:
- [ ] A creative player's steps and hands count for nothing; a survival player cannot break a tile, a lever, the shard or the cradle's piece.
- [ ] Leave the room far enough for its chunks to unload, `/dbl_dev seal return`, come back: the room shows the new roll, the levers at rest and the shard in its cradle. Turn a ring or keep an hour, restart the server, come back: the rings stand where they were and the hours are kept.
- [ ] The same in single player and on a Mohist server.

## DBL-8b3b: the First Reliquary walk-through (2026-12-28, unreleased)
Use a normal world in survival with operator rights. Place each form with `/dbl place first_reliquary <form>` (`1`, `2`, `3`, `arena`) or `/place structure bsp_dungeons_bosses_loot:first_reliquary_<form>`, a long way apart (a version is about 160 blocks across and 96 deep). Stand inside a copy and run `/dbl_dev seal`: it names the copy's puzzle, its turn and its palette (A, B or C). Place each version until it has rolled each of its three puzzles.

Every form:
- [ ] The copy sits in the land whole, nothing cut off at a chunk edge, no water or lava running into it, no mob in it when it is first seen.
- [ ] `/dbl_dev seal` says "sealed", the puzzle, the turn and the palette; the copy's blocks are that palette's (stone brick and deepslate, quartz and calcite, or blackstone and deepslate), its gold trims honeycomb blocks.
- [ ] Walk from the entrance to the altar: every hall, crypt, cloister and stair can be reached on foot, and the secrets open.
- [ ] The Boss Altar stands in the boss's chamber with one Legendary chest on its step, facing the room; it stays shut while the copy is sealed.
- [ ] The vault doors are shut while sealed; protected chests cannot be broken; every other chest gives its own loot once to each player.
- [ ] Each trap place holds a working trap, armed, facing along its corridor; at the six trap places too tight for some traps (an arrow run, a Sealing Room or a pit), those never roll there.
- [ ] Guards (zombies and skeletons) appear at their places as you come near, one or two at each, and do not despawn. Those near an opening to the sky burn by day.
- [ ] Versions 1, 2 and 3: Tetrium ore and Illyrium ore show in small veins in the walls (their deepslate ores on the two lowest levels), most of it deep down; none in a trap's or the puzzle's blocks. The arena form shows none.
- [ ] The puzzle shows its first roll as you reach it: the glyph murals' four murals lit, the floor's nine glyphs dim; the bell peal's board lit pale in one tile a column, its five bells with dim tiles; or four to six of the founders' stars lit pale on the ceiling over dim lanterns.
- [ ] Solve it as the puzzle's own walk-through (DBL-2f1, DBL-2f2) says: the vault doors open and the Legendary chest opens. `/dbl_dev seal return` seals the copy again with a new roll.
- [ ] A copy turned each of the four ways (`/dbl_dev seal` names the turn) reads the same: murals in order I to IV from the same end, the hymn board's top row the highest bell, each lantern under its star.

Arenas:
- [ ] The arena form placed as an arena by BSP-Region Guard (once DBL-6 is in) is open from the start, its Legendary chest opens, no guard appears, its bells ring as plain bells and its tiles show nothing. Until then this cannot be seen in game: a placed copy registers as a world copy.

- [ ] Stop the server with a copy half loaded and start it again: the rest of the copy (ore included) is written as before and it is still one copy.
- [ ] The same in single player and on a Mohist server.

## DBL-8b3c: the First Reliquary made with new land (2026-12-28, unreleased)
Use a new world (or land never visited) on a server with the jar and the pack. Copies are rare: about one region in seven holds one (DBL-8b3d), so expect a few thousand blocks between them.

- [ ] `/locate structure #bsp_dungeons_bosses_loot:first_reliquary` names a place; travelling there, a Reliquary copy stands in that chunk.
- [ ] Copies found that way are versions 1, 2 and 3 about equally, never the arena form; none stands in a sea, a river or on a beach, or with an edge reaching into one.
- [ ] A copy found in new land works as a placed one: `/dbl_dev seal` names its puzzle, turn and palette; its guards (zombies and skeletons) wake; its traps, chests and puzzle work.
- [ ] The Structure Compass lists it (note how) and points where `/locate` does.
- [ ] The server log has no "Structure set salt clash" line with the pack's mods.
- [ ] With `firstReliquary = false` in `config/bsp_dungeons_bosses_loot-common.toml` and a restart, `/locate` finds no Reliquary and new land has none, while the Carvers' Deep still comes; set back to `true` and restart: Reliquaries again.
- [ ] `/dbl place first_reliquary arena` still places the arena form.
- [ ] On a Mohist server, the same.

DBL-8b3c (2026-12-28) measured in a dev world's noise only (the game's own biomes, no pack): 41 and 36 of 1,024 regions on seeds 20261224 and 7777 hold a copy; most starts are refused because the 160-block footprint touches water (the middle in about 40 % of starts, a corner in about 28 %, water between the corners in about 19 %) and the slope rule refuses another 11 %.

## DBL-8b3d: the First Reliquary's footprint read over its middle half (2026-12-28, unreleased)
Use a new world on a server with the jar and the pack, and find several Reliquaries with `/locate structure #bsp_dungeons_bosses_loot:first_reliquary`.

- [ ] Each copy's middle (the nave and crossing) sits on dry, fairly level ground; no copy stands with its middle in a sea or a river.
- [ ] Where a copy's outer wings reach a slope's fall or a river's edge: note how it looks (wings open to the air at the side, a wall standing in the river, ground covering a surface part), and that no water or lava runs into a room or corridor.
- [ ] The Carvers' Deep is unchanged: no copy reaches into a sea, a river or a beach.

DBL-8b3d (2026-12-28) measured in a dev world's noise only (no pack): 156 and 136 of 1,024 regions on seeds 20261224 and 7777 hold a copy (41 and 36 before); in about 60 % of them the outer quarter of the footprint reaches water, mostly a river, and in about 40 % a corner of the whole footprint lies more than 12 blocks off the middle's surface.

## DBL-8c3a: the Shard Circle walk-through (2026-12-31, unreleased)
Use a normal world in survival with operator rights. Place each form with `/dbl place shard_circle <form>` (`1`, `2`, `3`, `arena`) or `/place structure bsp_dungeons_bosses_loot:shard_circle_<form>`, a long way apart (a version is about 155 blocks across and 90 deep). Stand inside a copy and run `/dbl_dev seal`: it names the copy's puzzle, its turn and its palette (A, B or C). Place each version until it has rolled each of its three puzzles.

Every form:
- [ ] The copy sits in the land whole, nothing cut off at a chunk edge, no water or lava running into it, no mob in it when it is first seen.
- [ ] `/dbl_dev seal` says "sealed", the puzzle, the turn and the palette; the copy's blocks are that palette's (grey sarsens, sun-baked sandstone, or shard-dark basalt), its gold trims honeycomb blocks.
- [ ] Walk from the entrance down to the boss circle: every ring, chamber, gallery and stair can be reached on foot, and the secrets open. In the arena form, the vault is reached down a stair from the ring corridor to its sealed door.
- [ ] The Boss Altar stands in the boss circle with one Legendary chest on its step, facing the boss; it stays shut while the copy is sealed.
- [ ] The vault door is shut while sealed; protected chests cannot be broken; every other chest gives its own loot once to each player.
- [ ] Each trap place holds a working trap, armed, facing along its corridor; at the nine trap places too tight for some traps, those never roll there.
- [ ] Guards (zombies and skeletons) appear at their places as you come near and do not despawn. None stands on a pit's gravel landing.
- [ ] Versions 1, 2 and 3: Tetrium and Illyrium ore show in small veins in the walls, most of it deep down; the arena form shows none.
- [ ] The puzzle shows its first roll as you reach it:
  - the light of the shard: the shard's plinth glows and throws its light across the floor of mirrors, which stands turned so the light misses the lens in the short wall;
  - the turning rings: three rings of glyph tiles in the antechamber's floor, the gate's tiles pale, three pull levers on its north wall; the keystone (three lit tiles) in a shrine (version 1: on level 1, west of the stair down; version 2: the last shrine on level 4; version 3: the level 4 shrine; the arena: a shrine off the ring corridor);
  - the shadow clock: twelve dim glyph stones round a stone gnomon, the shard in its cradle beside them; the tablet's three lit tiles in the star chamber (version 2: in the library the star archive leads into; the arena: a shrine off the ring corridor).
- [ ] Solve it as the puzzle's own walk-through (DBL-2d for the light, DBL-2f3 for the rings and the clock) says: the vault door opens and the Legendary chest opens. `/dbl_dev seal return` seals the copy again with a new roll.
- [ ] A copy turned each of the four ways (`/dbl_dev seal` names the turn) works the same: the shard's light still leaves toward the mirrors, the rings' gate is still by the levers, the clock's hours still go clockwise.

Arenas:
- [ ] The arena form placed as an arena by BSP-Region Guard (once DBL-6 is in) is open from the start, its Legendary chest opens, no guard appears, and its mirrors, levers and shard stand still. Until then this cannot be seen in game: a placed copy registers as a world copy.

- [ ] Stop the server with a copy half loaded and start it again: the rest of the copy (ore included) is written as before and it is still one copy.
- [ ] The same in single player and on a Mohist server.
