package com.mrgregles.bsp_dungeons_bosses_loot.gametest;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.io.InputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The dungeon data the generators write for the server: the four chest tiers' placeholder tables (D14, D339, D358;
 * {@code tools/gen_loot_tables.py}) load and hand out vanilla items, and the pipeline's test copy (the Carvers' Deep Open
 * Pit at its smallest, D340; {@code tools/gen_structures.py}) lies in the mod's data in its own format (D354) and reads
 * with the game's own NBT reader: every block state it names exists, and its parts agree with its blocks.
 */
@GameTestHolder(BspDungeonsBossesLoot.MODID)
@PrefixGameTestTemplate(false)
public class DungeonDataGameTests {
    /** D14, D358: the four tables' ids, Basic and Mid under chests/. */
    static final List<String> TABLES = List.of("chests/dungeon_basic", "chests/dungeon_mid", "vault/epic", "altar/legendary");
    /** The test copy's file (D340). */
    static final ResourceLocation TEST_COPY = new ResourceLocation(BspDungeonsBossesLoot.MODID, "dungeons/carvers_deep/1s.nbt");
    static final ResourceLocation LOOTR_CHEST = new ResourceLocation("lootr", "lootr_chest");

    @GameTest(template = SetupGameTests.EMPTY)
    public void the_four_chest_tiers_tables_load_and_hand_out_a_few_vanilla_items(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        for (String path : TABLES) {
            ResourceLocation id = new ResourceLocation(BspDungeonsBossesLoot.MODID, path);
            LootTable table = level.getServer().getLootData().getLootTable(id);
            if (table == LootTable.EMPTY) {
                h.fail("the table " + id + " did not load");
                return;
            }
            for (int roll = 0; roll < 20; roll++) {
                LootParams params = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(h.absolutePos(BlockPos.ZERO)))
                        .create(LootContextParamSets.CHEST);
                List<ItemStack> items = table.getRandomItems(params);
                if (items.isEmpty()) {
                    h.fail("the table " + id + " handed out nothing");
                    return;
                }
                for (ItemStack stack : items) {
                    ResourceLocation item = BuiltInRegistries.ITEM.getKey(stack.getItem());
                    if (stack.isEmpty() || !"minecraft".equals(item.getNamespace())) {
                        h.fail("the placeholder table " + id + " handed out " + stack);
                        return;
                    }
                }
            }
        }
        h.succeed();
    }

    @GameTest(template = SetupGameTests.EMPTY)
    public void the_test_copy_reads_with_the_games_own_nbt_reader_and_its_parts_agree_with_its_blocks(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        Optional<Resource> resource = level.getServer().getResourceManager().getResource(TEST_COPY);
        if (resource.isEmpty()) {
            h.fail("the test copy " + TEST_COPY + " is not in the mod's data");
            return;
        }
        CompoundTag root;
        try (InputStream in = resource.get().open()) {
            root = NbtIo.readCompressed(in);
        } catch (Exception e) {
            h.fail("the test copy does not read: " + e);
            return;
        }
        if (root.getInt("format") != 1 || root.getInt("DataVersion") != 3465 || !"carvers_deep".equals(root.getString("dungeon")) || !"1S".equals(root.getString("id"))) {
            h.fail("the test copy's header is " + root.getInt("format") + " " + root.getInt("DataVersion") + " " + root.getString("dungeon") + " " + root.getString("id"));
            return;
        }
        int[] size = root.getIntArray("size");
        ListTag palette = root.getList("palette", Tag.TAG_COMPOUND);
        BlockState[] states = new BlockState[palette.size()];
        for (int i = 0; i < states.length; i++) {
            CompoundTag entry = palette.getCompound(i);
            ResourceLocation name = ResourceLocation.tryParse(entry.getString("Name"));
            if (name == null || !BuiltInRegistries.BLOCK.containsKey(name)) {
                h.fail("the test copy names a block no mod registers: " + entry.getString("Name"));
                return;
            }
            states[i] = NbtUtils.readBlockState(level.holderLookup(Registries.BLOCK), entry);
            CompoundTag props = entry.getCompound("Properties");
            for (String key : props.getAllKeys()) {
                Property<?> prop = states[i].getBlock().getStateDefinition().getProperty(key);
                if (prop == null || prop.getValue(props.getString(key)).isEmpty()) {
                    h.fail("the test copy's state " + entry + " names " + key + "=" + props.getString(key) + ", which its block lacks");
                    return;
                }
            }
        }
        // the base, column by column: every cell inside the copy, each once
        Map<Integer, Integer> cells = new HashMap<>();
        for (Tag t : root.getList("columns", Tag.TAG_COMPOUND)) {
            CompoundTag column = (CompoundTag) t;
            int[] pos = column.getIntArray("pos"), state = column.getIntArray("state");
            for (int i = 0; i < pos.length; i++) {
                BlockPos p = unpack(pos[i]);
                if (p.getX() >> 4 != column.getInt("x") || p.getZ() >> 4 != column.getInt("z") || p.getX() >= size[0] || p.getY() >= size[1] || p.getZ() >= size[2]) {
                    h.fail("the cell " + p + " lies outside its column or the copy");
                    return;
                }
                if (cells.put(pos[i], state[i]) != null) {
                    h.fail("the cell " + p + " is written twice");
                    return;
                }
            }
        }
        CompoundTag parts = root.getCompound("parts");
        // exactly one Legendary chest, a Lootr chest carrying the Legendary table, on the altar's step (D208, D358)
        int legendary = 0;
        for (Tag t : parts.getList("chests", Tag.TAG_COMPOUND)) {
            CompoundTag chest = (CompoundTag) t;
            CompoundTag entry = palette.getCompound(cells.getOrDefault(chest.getInt("pos"), 0));
            String table = entry.getCompound("nbt").getString("LootTable");
            if (!LOOTR_CHEST.toString().equals(entry.getString("Name")) || !table.equals(chest.getString("table"))
                    || !table.equals(BspDungeonsBossesLoot.MODID + ":" + TABLES.get("BMEL".indexOf(chest.getString("tier"))))) {
                h.fail("the " + chest.getString("tier") + " chest at " + unpack(chest.getInt("pos")) + " is " + entry);
                return;
            }
            if ("L".equals(chest.getString("tier"))) {
                legendary++;
                if (chest.getInt("pos") != parts.getCompound("altar").getInt("step")) {
                    h.fail("the Legendary chest is not on the altar's step");
                    return;
                }
            }
        }
        if (legendary != 1) {
            h.fail(legendary + " Legendary chests in the test copy");
            return;
        }
        // the altar's master and its step, and the vault door's master, as their blocks say
        CompoundTag altar = parts.getCompound("altar");
        BlockState master = states[cells.getOrDefault(altar.getInt("master"), 0)];
        Direction front = Direction.byName(altar.getString("facing"));
        if (front == null || !master.hasProperty(BlockStateProperties.HORIZONTAL_FACING) || master.getValue(BlockStateProperties.HORIZONTAL_FACING) != front
                || !unpack(altar.getInt("master")).relative(front).equals(unpack(altar.getInt("step")))) {
            h.fail("the altar's master " + master + " does not face its step");
            return;
        }
        for (Tag t : parts.getList("vault_doors", Tag.TAG_COMPOUND)) {
            BlockState door = states[cells.getOrDefault(((CompoundTag) t).getInt("master"), 0)];
            if (!BuiltInRegistries.BLOCK.getKey(door.getBlock()).getPath().endsWith("sealed_vault_door")) {
                h.fail("the vault door's master is " + door);
                return;
            }
        }
        // the counterweights: a puzzle with its rule, 31 spots, five stones of 1, 2, 3, 5 and 8
        boolean found = false;
        for (Tag t : root.getList("puzzles", Tag.TAG_COMPOUND)) {
            CompoundTag p = (CompoundTag) t;
            if (!"counterweights".equals(p.getString("rule"))) continue;
            found = true;
            ListTag weights = p.getList("weights", Tag.TAG_COMPOUND);
            int sum = 0;
            for (Tag w : weights) sum += ((CompoundTag) w).getInt("weight");
            if (p.getIntArray("spots").length != 31 || weights.size() != 5 || sum != 19) {
                h.fail("the counterweights hold " + p.getIntArray("spots").length + " spots and " + weights.size() + " stones weighing " + sum);
                return;
            }
        }
        if (!found) {
            h.fail("the test copy has no counterweights");
            return;
        }
        // every trap block a variant records is armed (D115)
        for (Tag s : root.getList("traps", Tag.TAG_COMPOUND)) {
            for (Tag v : ((CompoundTag) s).getList("variants", Tag.TAG_COMPOUND)) {
                CompoundTag variant = (CompoundTag) v;
                int[] pos = variant.getIntArray("pos"), state = variant.getIntArray("state");
                for (Tag b : variant.getList("traps", Tag.TAG_COMPOUND)) {
                    int at = ((CompoundTag) b).getInt("pos"), ix = -1;
                    for (int i = 0; i < pos.length; i++) if (pos[i] == at) ix = state[i];
                    CompoundTag entry = ix < 0 ? null : palette.getCompound(ix);
                    if (entry == null || !entry.getString("Name").equals(((CompoundTag) b).getString("block"))
                            || !"true".equals(entry.getCompound("Properties").getString("armed"))) {
                        h.fail("the " + variant.getString("kind") + " variant's trap at " + unpack(at) + " is " + entry);
                        return;
                    }
                }
            }
        }
        h.succeed();
    }

    /** A position in the file: x | z << 8 | y << 16, from the copy's lowest corner. */
    static BlockPos unpack(int p) {
        return new BlockPos(p & 255, (p >> 16) & 255, (p >> 8) & 255);
    }
}
