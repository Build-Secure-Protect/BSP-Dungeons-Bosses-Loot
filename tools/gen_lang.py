#!/usr/bin/env python3
"""Writes BSP-Dungeons-Bosses-Loot's language file. Edit this script, never the output.

  python3 tools/gen_lang.py
"""
import json
from pathlib import Path

LANG = Path(__file__).resolve().parent.parent / "src/main/resources/assets/bsp_dungeons_bosses_loot/lang/en_us.json"
MOD = "bsp_dungeons_bosses_loot"

KEYS = {
    f"{MOD}.name": "BSP-Dungeons-Bosses-Loot",
    # a trap that moves a player, when the Warp Ward check cannot be made (compat/BspCore)
    f"message.{MOD}.trap.ward_unknown": "The rune will not move you from here.",
    # placing and removing a dungeon copy by command (place/PlaceCommands, place/Site, place/Placements, DBL-5a1): staff only
    f"message.{MOD}.place.not_loaded": "The land at %s, %s is not loaded.",
    f"message.{MOD}.place.look": "The land at %s, %s is not loaded: it is held loaded for a minute. Run the command again in a few seconds.",
    f"message.{MOD}.place.height": "The copy would reach from height %s to %s; the world holds %s to %s.",
    f"message.{MOD}.place.border": "The copy would cross the world border.",
    f"message.{MOD}.place.overlap_copy": "It would overlap dungeon copy %s.",
    f"message.{MOD}.place.overlap_job": "It would overlap a copy being placed or removed now.",
    f"message.{MOD}.place.overlap_unloaded": "A copy made with new land may reach here from the chunk at %s, %s, which is not loaded.",
    f"message.{MOD}.place.overlap_new_land": "A copy made with new land, its middle at %s, %s, reaches here.",
    f"message.{MOD}.place.fluid": "Water or lava lies on %s of the footprint's %s columns: a copy goes under water or lava only where one of them covers every column.",
    f"message.{MOD}.place.fluid_mixed": "Both water and lava lie on the footprint.",
    f"message.{MOD}.place.fluid_water": "water",
    f"message.{MOD}.place.fluid_lava": "lava",
    f"message.{MOD}.place.under": "The footprint is under %s: the copy stands on the bed, with an airlock at its entrance (its door at %s %s %s).",
    f"message.{MOD}.place.under_lava": "Reaching the airlock under lava needs fire resistance.",
    f"message.{MOD}.place.airlock_none": "No airlock fits at this form's entrance: the copy's own rooms are in its way.",
    f"message.{MOD}.place.airlock_well": "The airlock's well meets no %s within %s blocks above its floor.",
    f"message.{MOD}.place.player": "%s stands where the copy would go.",
    f"message.{MOD}.place.totem": "Shatter Totems within %2$s blocks of the copy: %1$s (the nearest %3$s blocks away).",
    f"message.{MOD}.place.no_totem_server": "This is a no-totem server.",
    f"message.{MOD}.place.region": "It overlaps these regions and claims: %s.",
    f"message.{MOD}.place.region_unknown": "BSP-Region Guard's regions and claims could not be read.",
    f"message.{MOD}.place.slope": "A corner's ground lies %s blocks above or below the middle's (more than %s).",
    f"message.{MOD}.place.no_level": "The dimension %s is not loaded.",
    f"message.{MOD}.place.report": "%s, form %s, %s: its middle at %s %s %s, its box from %s to %s (%s by %s by %s).",
    f"message.{MOD}.place.turn.0": "not turned",
    f"message.{MOD}.place.turn.1": "turned a quarter clockwise",
    f"message.{MOD}.place.turn.2": "turned half round",
    f"message.{MOD}.place.turn.3": "turned a quarter anticlockwise",
    f"message.{MOD}.place.refuses": "Refused: %s",
    f"message.{MOD}.place.warns": "Warning: %s",
    f"message.{MOD}.place.clear": "Nothing refuses the site and nothing warns.",
    f"message.{MOD}.place.button": "[Place]",
    f"message.{MOD}.place.button_hover": "Queue this placement",
    f"message.{MOD}.place.confirm": "%s within %s seconds to place it.",
    f"message.{MOD}.place.unknown_dungeon": "No dungeon %s. Dungeons: %s.",
    f"message.{MOD}.place.unknown_form": "The dungeon %s has no form %s. Forms: %s.",
    f"message.{MOD}.place.nothing_to_confirm": "Nothing waits for your confirm.",
    f"message.{MOD}.place.expired": "That report is more than %s seconds old: run the command again.",
    f"message.{MOD}.place.busy": "A copy being placed or removed now overlaps the site: run the command again later.",
    f"message.{MOD}.place.queued": "Queued as placement job %s (%s jobs ahead of it).",
    f"message.{MOD}.place.refused_now": "Placement job %s was not made: %s",
    f"message.{MOD}.place.place_failed": "Placement job %s failed (see the server log). Standing in the copy, /dbl remove puts its land back.",
    f"message.{MOD}.place.remove_failed": "Removal job %s failed (see the server log).",
    f"message.{MOD}.place.placed_unregistered": "Placement job %s is written but its copy could not be registered (see the server log). Standing in it, /dbl remove puts its land back.",
    f"message.{MOD}.place.placed": "Placement job %s is done: dungeon copy %s, its middle at %s %s %s.",
    f"message.{MOD}.place.removed": "Dungeon copy %s is removed and its land put back.",
    f"message.{MOD}.place.not_placed": "Dungeon copy %s was not placed by /dbl place (it came with new land or from BSP-Region Guard): only placed copies can be removed.",
    f"message.{MOD}.place.no_copy": "No dungeon copy %s placed by /dbl place.",
    f"message.{MOD}.place.stand_in": "Stand in a dungeon copy placed by /dbl place, or give its number.",
    f"message.{MOD}.place.removal_queued": "Dungeon copy %s is already waiting to be removed.",
    f"message.{MOD}.place.remove_report": "Remove dungeon copy %s (%s, its middle at %s %s %s)? Its land is put back as it was when the copy was placed.",
    f"message.{MOD}.place.remove_warning": "Anything built or left inside it goes with it.",
    f"message.{MOD}.place.remove_button": "[Remove]",
    f"message.{MOD}.place.remove_hover": "Queue this removal",
    f"message.{MOD}.place.remove_confirm": "%s within %s seconds to remove it.",
    f"message.{MOD}.place.removal_queued_ok": "Queued as removal job %s (%s jobs ahead of it).",
    f"message.{MOD}.place.list_empty": "No copies placed by command, and no job waiting.",
    f"message.{MOD}.place.list_placed": "Placement %s: dungeon copy %s, %s, its middle at %s %s %s, by %s.",
    f"message.{MOD}.place.list_job": "Job %s: %s %s, %s, part %s of %s.",
    f"message.{MOD}.place.job_place": "placing",
    f"message.{MOD}.place.job_remove": "removing",
    f"message.{MOD}.place.remove_refused_player": "Dungeon copy %s is not removed: %s stands inside it.",
    f"message.{MOD}.place.paused": "Placement job %s is paused: %s stands where the copy is being written. It goes on once no one is inside.",
    f"message.{MOD}.place.thread": "The placement api answers on the server thread only.",
    f"message.{MOD}.place.no_report": "No site report %s waits to be started (it was started already, refused, or made before a restart).",
    f"message.{MOD}.place.no_job": "No job %s waits in the queue.",
    f"message.{MOD}.place.cancel_started": "Job %s has started: it runs to its end (a finished copy can be removed).",
    f"message.{MOD}.place.cancelled": "Job %s is cancelled.",
    # trap blocks (trap/TrapBlocks); the items take the blocks' names
    f"block.{MOD}.crumbling_tiles": "Crumbling Tiles",
    f"block.{MOD}.crumbling_tiles_rubble": "Crumbling Tiles Rubble",
    f"block.{MOD}.flame_vents": "Flame Vents",
    f"block.{MOD}.watcher_statue": "Watcher Statue",
    f"block.{MOD}.pendulum_blade": "Pendulum Blade",
    f"block.{MOD}.recall_rune": "Recall Rune",
    f"block.{MOD}.memory_stone": "Memory Stone",
    f"block.{MOD}.sealing_door": "Sealing Door",
    f"block.{MOD}.sealing_plate": "Sealing Plate",
    f"block.{MOD}.sand_spout": "Sand Spout",
    f"block.{MOD}.sealing_lever": "Sealing Lever",
    f"block.{MOD}.trap_sand": "Trap Sand",
    f"block.{MOD}.mirror_shade": "Mirror Shade",
    # the Totem Shard's three shapes (block/DungeonBlocks, D214), and its one tooltip line (block/TotemShardBlock): what it
    # is and nothing more, so it is never taken for a part of BSP-Core's Shatter Totem
    f"block.{MOD}.totem_shard_cluster": "Totem Shard Cluster",
    f"block.{MOD}.totem_shard_spike": "Totem Shard Spike",
    f"block.{MOD}.great_totem_shard": "Great Totem Shard",
    f"tooltip.{MOD}.totem_shard": "A shard of the Great Totem, still glowing where it broke.",
    # the Marked Tile in its four stones (block/DungeonBlocks, D212)
    f"block.{MOD}.marked_tile": "Marked Tile",
    f"block.{MOD}.blackstone_marked_tile": "Blackstone Marked Tile",
    f"block.{MOD}.basalt_marked_tile": "Basalt Marked Tile",
    f"block.{MOD}.end_stone_marked_tile": "End Stone Marked Tile",
    # the Sealed Vault Door in its four stones (block/DungeonBlocks, D212); a sealed door answers a hand from the corridor
    # with the seal's line (message...seal.holds, D224)
    f"block.{MOD}.sealed_vault_door": "Sealed Vault Door",
    f"block.{MOD}.blackstone_sealed_vault_door": "Blackstone Sealed Vault Door",
    f"block.{MOD}.basalt_sealed_vault_door": "Basalt Sealed Vault Door",
    f"block.{MOD}.end_stone_sealed_vault_door": "End Stone Sealed Vault Door",
    # the Boss Altar in its four stones (block/DungeonBlocks, D212), and the words a hand on it hears (D209,
    # block/BossAltarBlockEntity.words): never an exact time
    f"block.{MOD}.boss_altar": "Boss Altar",
    f"block.{MOD}.blackstone_boss_altar": "Blackstone Boss Altar",
    f"block.{MOD}.basalt_boss_altar": "Basalt Boss Altar",
    f"block.{MOD}.end_stone_boss_altar": "End Stone Boss Altar",
    f"message.{MOD}.altar.awake": "The keeper is awake.",
    f"message.{MOD}.altar.solved": "The keeper is awake, but its seal lies broken.",
    f"message.{MOD}.altar.sleeps": "The keeper sleeps.",
    f"message.{MOD}.altar.minutes": "The keeper stirs within minutes.",
    f"message.{MOD}.altar.hour": "The keeper stirs within the hour.",
    f"message.{MOD}.altar.hours": "The keeper stirs within hours.",
    # the Turning Plinth in its four stones (block/DungeonBlocks, D212, D285), and the light of the shard's lines on the
    # action bar (puzzle/LightOfTheShard): a hand on the shard's own plinth, and any hand once the lens holds the light
    f"block.{MOD}.turning_plinth": "Turning Plinth",
    f"block.{MOD}.blackstone_turning_plinth": "Blackstone Turning Plinth",
    f"block.{MOD}.basalt_turning_plinth": "Basalt Turning Plinth",
    f"block.{MOD}.end_stone_turning_plinth": "End Stone Turning Plinth",
    f"message.{MOD}.plinth.fixed": "The shard's plinth is fixed: the light starts here.",
    f"message.{MOD}.plinth.held": "The lens holds the light: the seal stays broken until the keeper returns.",
    # the Puzzle Lever in its four stones (block/DungeonBlocks, D212, D285), and the pouring channels' line on the action
    # bar (puzzle/PouringChannels): any hand on a lever once the gold fills the gate's moulds
    f"block.{MOD}.puzzle_lever": "Puzzle Lever",
    f"block.{MOD}.blackstone_puzzle_lever": "Blackstone Puzzle Lever",
    f"block.{MOD}.basalt_puzzle_lever": "Basalt Puzzle Lever",
    f"block.{MOD}.end_stone_puzzle_lever": "End Stone Puzzle Lever",
    f"message.{MOD}.lever.held": "The moulds are full: the seal stays broken until the keeper returns.",
    # the Puzzle Piece in its four stones (block/DungeonBlocks, D212, D285), and the counterweights' lines on the action
    # bar (puzzle/Counterweights): any hand once the pan holds the gate's weight, a piece someone else holds, a spot taken
    # by another piece while one is held, and a spot something fills
    f"block.{MOD}.puzzle_piece": "Puzzle Piece",
    f"block.{MOD}.blackstone_puzzle_piece": "Blackstone Puzzle Piece",
    f"block.{MOD}.basalt_puzzle_piece": "Basalt Puzzle Piece",
    f"block.{MOD}.end_stone_puzzle_piece": "End Stone Puzzle Piece",
    f"message.{MOD}.piece.held": "The pan holds the gate's weight: the seal stays broken until the keeper returns.",
    f"message.{MOD}.piece.other": "Someone else holds that piece.",
    f"message.{MOD}.piece.taken": "That spot is taken.",
    f"message.{MOD}.piece.blocked": "That spot is blocked.",
    # the Libation Basin in its four stones (block/DungeonBlocks, D212, D285), and the libation basins' lines on the action
    # bar (puzzle/LibationBasins): any hand once the named basin holds the measure, a basin someone else has chosen, an
    # empty basin chosen, and a pour into a full one
    f"block.{MOD}.libation_basin": "Libation Basin",
    f"block.{MOD}.blackstone_libation_basin": "Blackstone Libation Basin",
    f"block.{MOD}.basalt_libation_basin": "Basalt Libation Basin",
    f"block.{MOD}.end_stone_libation_basin": "End Stone Libation Basin",
    f"message.{MOD}.basin.held": "The basin holds the measure: the seal stays broken until the keeper returns.",
    f"message.{MOD}.basin.other": "Someone else has chosen that basin.",
    f"message.{MOD}.basin.empty": "That basin is empty.",
    f"message.{MOD}.basin.full": "That basin is full.",
    # the rail yard's lines on the action bar (puzzle/RailYard): any hand once the cart has reached the gate's bay, a hand
    # while the cart runs, the cart in a bay the gate does not want (bay, wanted bay), a route that ends short of a bay, and a
    # hand on the cart while the yard's land has not loaded its creatures (D461)
    f"message.{MOD}.rail.held": "The cart has reached the gate's bay: the seal stays broken until the keeper returns.",
    f"message.{MOD}.rail.running": "The cart is running.",
    f"message.{MOD}.rail.wrong": "The cart rolls into bay %1$s; the gate wants bay %2$s.",
    f"message.{MOD}.rail.short": "The cart stops short of every bay.",
    f"message.{MOD}.rail.waiting": "The cart is held a moment; try again.",
    # the fitting stones (puzzle/FittingStones, D419 to D424)
    f"message.{MOD}.fitting.held": "The socket is full: the seal stays broken until the keeper returns.",
    f"message.{MOD}.fitting.wont": "The stone will not sit there.",
    f"message.{MOD}.fitting.rock": "That cell is rock: no stone sits there.",
    f"message.{MOD}.fitting.lift": "Lift a stone from the sill first.",
    f"message.{MOD}.fitting.holding": "You already hold a stone.",
    # the turning rings and the shadow clock (puzzle/TurningRings, puzzle/ShadowClock, D592 to D595): any hand once solved
    f"message.{MOD}.rings.held": "The three glyphs meet under the gate: the seal stays broken until the keeper returns.",
    f"message.{MOD}.clock.held": "The shard lies in the third shadow: the seal stays broken until the keeper returns.",
    # the Mirror Shade's shade (trap/TrapBlocks.SHADE)
    f"entity.{MOD}.shade": "Shade",
    # a copy's protected spots and its Legendary chest's seal, on the action bar (copy/ProtectedSpots)
    f"message.{MOD}.protected.held": "An old binding holds this in place.",
    f"message.{MOD}.seal.holds": "The seal holds while the keeper lives.",
    # a block of the tag barred_in_copies (a Create drill or saw) set down inside a copy (copy/BarredInCopies)
    f"message.{MOD}.protected.barred": "An old binding will not let this machine stand here.",
    # the Recall Rune's fizzles, on the action bar (trap/RecallRuneBlock)
    f"message.{MOD}.recall_rune.no_way_back": "The rune finds no way back.",
    f"message.{MOD}.recall_rune.unloaded": "The way back is too far for the rune to reach.",
    f"message.{MOD}.recall_rune.blocked": "Something stands where the rune would send you.",
    # the traps' own damage types (tools/gen_trap_assets.py, DAMAGE_TYPES); ".player" when a mob or player hurt them just before
    f"death.attack.{MOD}.pendulum_blade": "%1$s was cut by a Pendulum Blade",
    f"death.attack.{MOD}.pendulum_blade.player": "%1$s was cut by a Pendulum Blade while fighting %2$s",
    f"death.attack.{MOD}.sand_stream": "%1$s was worn down by pouring sand",
    f"death.attack.{MOD}.sand_stream.player": "%1$s was worn down by pouring sand while fighting %2$s",
    # the shade's hit has the shade as its attacker, so the plain line is the one shown
    f"death.attack.{MOD}.shade": "%1$s was struck down by a mirror's shade",
    f"death.attack.{MOD}.shade.player": "%1$s was struck down by a mirror's shade while fighting %2$s",
}


def main():
    LANG.parent.mkdir(parents=True, exist_ok=True)
    LANG.write_text(json.dumps(KEYS, indent=2, ensure_ascii=False) + "\n")
    print(f"{LANG.relative_to(LANG.parents[6])}: {len(KEYS)} lines")


if __name__ == "__main__":
    main()
