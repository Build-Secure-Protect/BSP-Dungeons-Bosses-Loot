package com.mrgregles.bsp_dungeons_bosses_loot.gametest;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.LightOfTheShard;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.ShadowClock;
import com.mrgregles.bsp_dungeons_bosses_loot.puzzle.TurningRings;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.DungeonFile;
import com.mrgregles.bsp_dungeons_bosses_loot.structure.DungeonStructure;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.CopySealGameTests.check;
import static com.mrgregles.bsp_dungeons_bosses_loot.gametest.SetupGameTests.EMPTY;

/**
 * The Shard Circle's four dungeon files (DBL-8c2c, D599, D607): each reads with its parts and its whole pool, and every block of
 * every palette exists. Its ore is the First Reliquary's kit (D602), rolled as {@link FirstReliquaryOreGameTests} shows; placing,
 * generating and solving its copies are DBL-8c3's.
 */
@GameTestHolder(BspDungeonsBossesLoot.MODID)
@PrefixGameTestTemplate(false)
public class ShardCircleFileGameTests {
    static final List<String> FORMS = List.of("1", "2", "3", "arena");
    /** The pool in the page's order (D85), and each puzzle's rule. */
    static final List<String> CODES = List.of("relPB", "relPF", "relPG");
    static final List<String> RULES = List.of(LightOfTheShard.ID, TurningRings.ID, ShadowClock.ID);
    /**
     * Each puzzle's spot count: the light of the shard's plinth, its form's mirrors (D608: two to sixteen) and the lens; the
     * rings' {@link TurningRings#SPOTS}; the clock's {@link ShadowClock#SPOTS}.
     */
    static boolean spotsFit(int i, int n) {
        return i == 0 ? n >= 4 && n <= 18 : n == (i == 1 ? TurningRings.SPOTS : ShadowClock.SPOTS);
    }

    static ResourceLocation fileId(String form) {
        return new ResourceLocation(BspDungeonsBossesLoot.MODID, "shard_circle/" + form);
    }

    @GameTest(template = EMPTY, batch = "dbl_shard_circle_files")
    public void every_shard_circle_form_reads_with_its_parts_and_its_whole_pool(GameTestHelper h) {
        for (String form : FORMS) {
            DungeonFile f = DungeonFile.get(fileId(form));
            check(f != null, "the form " + form + "'s file does not read");
            Structure s = h.getLevel().registryAccess().registryOrThrow(Registries.STRUCTURE).get(new ResourceLocation(BspDungeonsBossesLoot.MODID, "shard_circle_" + form));
            check(s instanceof DungeonStructure, "the structure shard_circle_" + form + " is not a dungeon structure: " + s);
            check("shard_circle".equals(f.dungeon), form + " is not a Shard Circle file: " + f.dungeon);
            check(f.sizeX <= 255 && f.sizeY <= 255 && f.sizeZ <= 255, form + " is wider than a packed position holds");
            check(f.paletteCount() == 3 && f.paletteNames.equals(List.of("A", "B", "C")), form + " does not carry the three palettes: " + f.paletteNames);
            check(f.puzzles.size() == 3 && f.ruledPuzzles().size() == 3, form + " has " + f.puzzles.size() + " puzzles, " + f.ruledPuzzles().size() + " with a rule");
            for (int i = 0; i < 3; i++) {
                DungeonFile.Puzzle p = f.puzzles.get(i);
                check(CODES.get(i).equals(p.code()) && RULES.get(i).equals(p.rule()), form + "'s puzzle " + i + " is " + p.code() + " (" + p.rule() + ")");
                check(spotsFit(i, p.spots().length), form + "'s " + p.rule() + " holds " + p.spots().length + " spots");
            }
            DungeonFile.Parts parts = f.parts;
            long legendary = parts.chests().stream().filter(c -> "L".equals(c.tier())).count();
            check(legendary == 1 && parts.altar() != null, form + " has " + legendary + " Legendary chests and " + (parts.altar() == null ? "no" : "an") + " altar");
            check(parts.chests().stream().filter(c -> "L".equals(c.tier())).allMatch(c -> c.pos() == parts.altar().step()), form + "'s Legendary chest is not on the altar's step");
            check(parts.vaultDoors().size() == 1 && parts.vaults().size() == 1, form + " has " + parts.vaultDoors().size() + " vault doors and " + parts.vaults().size() + " vaults");
            check(parts.entrance() >= 0, form + " has no entrance");
            check(parts.guards().length > 0 && parts.boss().length == 1, form + " has " + parts.guards().length + " guard spots and " + parts.boss().length + " bosses");
            // D602: ore in the three versions (the Reliquary's Tetrium and Illyrium), none in the arena form
            check("arena".equals(form) == (f.ores == null), form + (f.ores == null ? " has no ore" : " has ore"));
            check(f.ores == null || "ores".equals(f.ores.kit()) && f.ores.kinds() == 2, form + "'s ore is not the page's two kinds");
            // every trap spot keeps a trap in each band
            for (DungeonFile.TrapSpotData spot : f.traps) {
                for (String band : List.of("mild", "mid", "deadly")) {
                    check(spot.variants().stream().anyMatch(v -> band.equals(v.band())), form + "'s trap spot at " + spot.pos() + " keeps no " + band + " trap");
                }
            }
        }
        h.succeed();
    }

    @GameTest(template = EMPTY, batch = "dbl_shard_circle_files")
    public void every_block_of_every_palette_of_every_shard_circle_form_exists(GameTestHelper h) {
        boolean lootr = ModList.get().isLoaded("lootr");
        int entries = 0;
        for (String form : FORMS) {
            CompoundTag root;
            try (InputStream in = h.getLevel().getServer().getResourceManager().getResource(new ResourceLocation(BspDungeonsBossesLoot.MODID, "dungeons/shard_circle/" + form + ".nbt")).orElseThrow().open()) {
                root = NbtIo.readCompressed(in);
            } catch (Exception e) {
                throw new GameTestAssertException("the form " + form + " does not read: " + e);
            }
            List<ListTag> palettes = new ArrayList<>();
            palettes.add(root.getList("palette", Tag.TAG_COMPOUND));
            ListTag more = root.getList("palettes", Tag.TAG_LIST);
            for (int i = 0; i < more.size(); i++) palettes.add(more.getList(i));
            check(palettes.size() == 3, form + " carries " + palettes.size() + " palettes");
            for (ListTag pal : palettes) {
                check(pal.size() == palettes.get(0).size(), form + "'s palettes differ in length");
                for (int i = 0; i < pal.size(); i++) {
                    CompoundTag e = pal.getCompound(i);
                    ResourceLocation name = new ResourceLocation(e.getString("Name"));
                    if (!lootr && "lootr".equals(name.getNamespace())) continue;
                    check(BuiltInRegistries.BLOCK.containsKey(name), form + " names the block " + name + ", which does not exist");
                    Block block = BuiltInRegistries.BLOCK.get(name);
                    CompoundTag props = e.getCompound("Properties");
                    for (String key : props.getAllKeys()) {
                        Property<?> p = block.getStateDefinition().getProperty(key);
                        check(p != null && p.getValue(props.getString(key)).isPresent(), form + " gives " + name + " the state " + key + "=" + props.getString(key) + ", which it has not");
                    }
                    entries++;
                }
            }
        }
        check(entries > 4 * 3 * 50, "only " + entries + " palette entries read");
        h.succeed();
    }
}
