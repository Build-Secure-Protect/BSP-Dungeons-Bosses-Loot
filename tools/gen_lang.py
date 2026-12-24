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
