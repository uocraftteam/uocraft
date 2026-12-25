package com.github.uocraftteam.uocraft.gametest;

import com.github.uocraftteam.uocraft.Uocraft;
import com.github.uocraftteam.uocraft.block.ModBlocks;
import com.github.uocraftteam.uocraft.entity.ModEntities;
import com.github.uocraftteam.uocraft.item.ModItems;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.common.util.FakePlayer;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;

import static com.github.uocraftteam.uocraft.gametest.TestSupport.*;

/** Checks on the data of the mod: the things that compile fine but are easy to forget. */
final class ContentTests {
    private ContentTests() {
    }

    static void addTests() {
        ModGameTests.add("content/blocks_drop_themselves", ContentTests::blocksDropThemselves);
        ModGameTests.add("content/blocks_have_their_mining_tool", ContentTests::miningTags);
        ModGameTests.add("content/recipes", ContentTests::recipes);
        ModGameTests.add("content/names_in_both_languages", ContentTests::translations);
        // block.uocraft.server is in neither language file
        ModGameTests.addKnownBug("content/server_block_has_a_name", ContentTests::serverName);
        ModGameTests.add("content/coffee_gives_its_effects", ContentTests::coffeeEffects);
        ModGameTests.add("content/eii_structure_loads", ContentTests::structure);
        ModGameTests.add("content/ip_teacher_spawns", ContentTests::teacher);
    }

    private static void blocksDropThemselves(GameTestHelper helper) {
        for (var entry : ModBlocks.BLOCKS.getEntries()) {
            Block block = entry.get();
            if (block == ModBlocks.COFFEE_MACHINE.get()) {
                continue; // Drops nothing on purpose, see CoffeeMachineTests
            }
            FakePlayer player = player(helper, GameType.SURVIVAL);
            hold(player, new ItemStack(Items.IRON_PICKAXE)); // Some blocks drop nothing without their tool
            helper.setBlock(POS, block);
            clearDrops(helper);
            breakBlock(helper, player, POS);
            helper.assertValueEqual(dropped(helper, block.asItem()), 1, "drops of " + entry.getId());
        }
        helper.succeed();
    }

    private static void miningTags(GameTestHelper helper) {
        for (Block block : List.of(ModBlocks.EII_BLOCK.get(), ModBlocks.COFFEE_MACHINE.get())) {
            helper.assertTrue(block.defaultBlockState().is(BlockTags.MINEABLE_WITH_PICKAXE), "pickaxe tag of " + block);
        }
        helper.assertTrue(ModBlocks.GREEN_SEMINAR_TABLE.get().defaultBlockState().is(BlockTags.MINEABLE_WITH_AXE), "axe tag of the table");
        helper.succeed();
    }

    private static boolean hasRecipe(GameTestHelper helper, String name) {
        var key = ResourceKey.create(Registries.RECIPE, Identifier.fromNamespaceAndPath(Uocraft.MODID, name));
        return helper.getLevel().getServer().getRecipeManager().byKey(key).isPresent();
    }

    private static void recipes(GameTestHelper helper) {
        for (String name : List.of("eii_block", "computer", "keyboard", "mouse", "monitor", "green_seminar_table")) {
            helper.assertTrue(hasRecipe(helper, name), "missing recipe " + name);
        }
        helper.assertTrue(!hasRecipe(helper, "coffee_machine"), "the coffee machine is meant to be rare: it must have no recipe");
        helper.succeed();
    }

    private static JsonObject language(String code) {
        String path = "/assets/" + Uocraft.MODID + "/lang/" + code + ".json";
        try (var stream = Objects.requireNonNull(Uocraft.class.getResourceAsStream(path), path);
             var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void translations(GameTestHelper helper) {
        JsonObject spanish = language("es_es");
        JsonObject english = language("en_us");
        helper.assertValueEqual(spanish.keySet(), english.keySet(), "keys of es_es and en_us");

        for (var item : ModItems.ITEMS.getEntries()) {
            String key = item.get().getDescriptionId();
            if (item.get() == ModBlocks.SERVER_BLOCK.get().asItem()) {
                continue; // See serverName
            }
            helper.assertTrue(english.has(key), "missing name " + key);
        }
        helper.succeed();
    }

    private static void serverName(GameTestHelper helper) {
        String key = ModBlocks.SERVER_BLOCK.get().getDescriptionId();
        helper.assertTrue(language("es_es").has(key) && language("en_us").has(key), "missing name " + key);
        helper.succeed();
    }

    private static void coffeeEffects(GameTestHelper helper) {
        FakePlayer player = player(helper, GameType.SURVIVAL);
        new ItemStack(ModItems.COFFEE.get()).finishUsingItem(helper.getLevel(), player);

        MobEffectInstance speed = player.getEffect(MobEffects.SPEED);
        helper.assertTrue(speed != null && speed.getAmplifier() == 2, "coffee should give Speed III");
        helper.assertTrue(player.hasEffect(MobEffects.NIGHT_VISION), "coffee should give night vision");
        helper.succeed();
    }

    private static void structure(GameTestHelper helper) {
        var id = Identifier.fromNamespaceAndPath(Uocraft.MODID, "eii");
        helper.assertTrue(helper.getLevel().getStructureTemplateManager().get(id).isPresent(), "structure template " + id);
        helper.assertTrue(helper.getLevel().registryAccess().lookupOrThrow(Registries.STRUCTURE)
                .get(ResourceKey.create(Registries.STRUCTURE, id)).isPresent(), "structure " + id);
        helper.succeed();
    }

    private static void teacher(GameTestHelper helper) {
        var teacher = helper.spawn(ModEntities.IP_TEACHER.get(), POS);
        helper.assertValueEqual(teacher.getMaxHealth(), 20.0F, "health");
        helper.assertTrue(teacher.hasCustomName(), "the teacher should be named");
        teacher.discard();
        helper.succeed();
    }
}
