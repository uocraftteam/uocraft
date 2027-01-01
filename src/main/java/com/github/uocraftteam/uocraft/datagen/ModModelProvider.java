package com.github.uocraftteam.uocraft.datagen;

import com.github.uocraftteam.uocraft.Uocraft;
import com.github.uocraftteam.uocraft.block.ModBlocks;
import com.github.uocraftteam.uocraft.block.custom.CoffeeMachineBlock;
import com.github.uocraftteam.uocraft.block.custom.ComputerBlock;
import com.github.uocraftteam.uocraft.block.custom.NetworkCableBlock;
import com.github.uocraftteam.uocraft.block.custom.TableBlock;
import com.github.uocraftteam.uocraft.item.ModItems;
import net.minecraft.client.data.models.*;
import net.minecraft.client.data.models.blockstates.ConditionBuilder;
import net.minecraft.client.data.models.blockstates.MultiPartGenerator;
import net.minecraft.client.data.models.blockstates.MultiVariantGenerator;
import net.minecraft.client.data.models.blockstates.PropertyDispatch;
import net.minecraft.client.data.models.model.*;
import net.minecraft.client.renderer.block.dispatch.Variant;
import net.minecraft.client.renderer.block.dispatch.VariantMutator;
import net.minecraft.core.Direction;
import net.minecraft.data.PackOutput;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;

public final class ModModelProvider extends ModelProvider {
    public static final PropertyDispatch<VariantMutator> HORIZONTAL_ROTATOR = PropertyDispatch.modify(BlockStateProperties.HORIZONTAL_FACING)
            .select(Direction.NORTH, BlockModelGenerators.NOP)
            .select(Direction.WEST, BlockModelGenerators.Y_ROT_270)
            .select(Direction.SOUTH, BlockModelGenerators.Y_ROT_180)
            .select(Direction.EAST, BlockModelGenerators.Y_ROT_90);

    BlockModelGenerators blockModels;
    ItemModelGenerators itemModels;

    public ModModelProvider(PackOutput output) {
        super(output);
    }

    @Override
    protected void registerModels(@NotNull BlockModelGenerators blockModels, @NotNull ItemModelGenerators itemModels) {
        this.blockModels = blockModels;
        this.itemModels = itemModels;

        Block eii_block = ModBlocks.EII_BLOCK.get();
        blockModels.blockStateOutput.accept(createSimpleBlock(eii_block,
                BlockModelGenerators.plainVariant(TexturedModel.CUBE_BOTTOM_TOP.create(eii_block, blockModels.modelOutput))));

        Block server_block = ModBlocks.SERVER_BLOCK.get();
        blockModels.blockStateOutput.accept(createSimpleBlock(server_block,
                BlockModelGenerators.plainVariant(TexturedModel.CUBE_BOTTOM_TOP.create(server_block, blockModels.modelOutput))));

        generateComputerModel(blockModels);
        generateCableModel(blockModels);
        generateTableModels(blockModels);
        generateCoffeeMachineModel(blockModels, itemModels);

        itemModels.generateFlatItem(ModItems.MUSIC_DISK_DEMASIADO_JAVA.get(), ModelTemplates.FLAT_ITEM);
        itemModels.generateFlatItem(ModItems.KEYBOARD.get(), ModelTemplates.FLAT_ITEM);
        itemModels.generateFlatItem(ModItems.MOUSE.get(), ModelTemplates.FLAT_ITEM);
        itemModels.generateFlatItem(ModItems.MONITOR.get(), ModelTemplates.FLAT_ITEM);
        itemModels.generateFlatItem(ModItems.COFFEE.get(), ModelTemplates.FLAT_ITEM);
    }

    private void generateCoffeeMachineModel(BlockModelGenerators blockModels, ItemModelGenerators itemModels) {
        Block coffeeMachine = ModBlocks.COFFEE_MACHINE.get();

        TextureMapping common_mapping = new TextureMapping()
                .put(TextureSlot.PARTICLE, TextureMapping.getBlockTexture(ModBlocks.COFFEE_MACHINE.get(), "_front_top"))
                .put(TextureSlot.DOWN, TextureMapping.getBlockTexture(ModBlocks.COFFEE_MACHINE.get(), "_bottom"))
                .put(TextureSlot.SOUTH, TextureMapping.getBlockTexture(ModBlocks.COFFEE_MACHINE.get(), "_side"))
                .put(TextureSlot.EAST, TextureMapping.getBlockTexture(ModBlocks.COFFEE_MACHINE.get(), "_side"))
                .put(TextureSlot.WEST, TextureMapping.getBlockTexture(ModBlocks.COFFEE_MACHINE.get(), "_side"))
                .put(TextureSlot.UP, TextureMapping.getBlockTexture(ModBlocks.COFFEE_MACHINE.get(), "_top"));
        TextureMapping bottom_mapping = common_mapping.copy()
                .put(TextureSlot.NORTH, TextureMapping.getBlockTexture(coffeeMachine, "_front_bottom"));

        Identifier bottomId = ModelTemplates.CUBE.createWithSuffix(coffeeMachine, "_bottom", bottom_mapping, blockModels.modelOutput);

        // The upper half holds the coffee count and shows it as a battery on both sides
        List<Identifier> topIds = new ArrayList<>();
        for (int i = 0; i <= CoffeeMachineBlock.MAX_COFFEES; i++) {
            TextureMapping top_mapping = common_mapping.copy()
                    .put(TextureSlot.NORTH, TextureMapping.getBlockTexture(coffeeMachine, "_front_top"))
                    .put(TextureSlot.EAST, TextureMapping.getBlockTexture(coffeeMachine, "_side_" + i))
                    .put(TextureSlot.WEST, TextureMapping.getBlockTexture(coffeeMachine, "_side_" + i));
            topIds.add(ModelTemplates.CUBE.createWithSuffix(coffeeMachine, "_top_" + i, top_mapping, blockModels.modelOutput));
        }

        blockModels.blockStateOutput.accept(
                MultiVariantGenerator.dispatch(coffeeMachine)
                        .with(PropertyDispatch.initial(CoffeeMachineBlock.HALF, CoffeeMachineBlock.COFFEES_REMAINING)
                                .generate((half, coffees) -> BlockModelGenerators.variant(
                                        new Variant(half == DoubleBlockHalf.UPPER ? topIds.get(coffees) : bottomId))))
                        .with(HORIZONTAL_ROTATOR));
        this.itemModels.generateFlatItem(coffeeMachine.asItem(), ModelTemplates.FLAT_ITEM);
    }

    private void generateComputerModel(@NotNull BlockModelGenerators blockModels) {
        Block computer = ModBlocks.COMPUTER.get();
        MultiPartGenerator generator = MultiPartGenerator.multiPart(computer);

        for (Direction direction : ComputerBlock.FACING.getPossibleValues()) {
            for (boolean onTable : new boolean[]{false, true}) {
                for (boolean hasMonitor : new boolean[]{false, true}) {
                    // Same rule as ComputerBlock: the monitor pushes the tower under the table
                    boolean desk = onTable && hasMonitor;
                    String tower = desk ? "computer_tower_under" : "computer_tower";
                    String suffix = desk ? "_table" : "";
                    UnaryOperator<ConditionBuilder> layout = c -> c.term(ComputerBlock.ON_TABLE, onTable).term(ComputerBlock.MONITOR, hasMonitor);

                    computerPart(generator, direction, layout, tower, c -> c.term(ComputerBlock.CONNECTED_TO_SERVER, false));
                    computerPart(generator, direction, layout, tower + "_lit", c -> c.term(ComputerBlock.CONNECTED_TO_SERVER, true));
                    computerPart(generator, direction, layout, "computer_keyboard" + suffix, c -> c.term(ComputerBlock.KEYBOARD, true));
                    computerPart(generator, direction, layout, "computer_mouse" + suffix, c -> c.term(ComputerBlock.MOUSE, true));

                    if (hasMonitor) {
                        // The screen stays off until there is a keyboard and a mouse
                        String monitor = "computer_monitor" + suffix;
                        computerPart(generator, direction, layout, monitor,
                                c -> c.term(ComputerBlock.KEYBOARD, false));
                        computerPart(generator, direction, layout, monitor,
                                c -> c.term(ComputerBlock.KEYBOARD, true).term(ComputerBlock.MOUSE, false));
                        computerPart(generator, direction, layout, monitor + "_no_network",
                                c -> c.term(ComputerBlock.KEYBOARD, true).term(ComputerBlock.MOUSE, true)
                                        .term(ComputerBlock.CONNECTED_TO_SERVER, false));
                        computerPart(generator, direction, layout, monitor + "_lit",
                                c -> c.term(ComputerBlock.KEYBOARD, true).term(ComputerBlock.MOUSE, true)
                                        .term(ComputerBlock.CONNECTED_TO_SERVER, true));
                    }
                }
            }
        }

        blockModels.blockStateOutput.accept(generator);
        this.itemModels.generateFlatItem(computer.asItem(), ModelTemplates.FLAT_ITEM);
    }

    private void computerPart(MultiPartGenerator generator, Direction direction, UnaryOperator<ConditionBuilder> layout,
                              String model, UnaryOperator<ConditionBuilder> condition) {
        generator.with(
                condition.apply(layout.apply(BlockModelGenerators.condition()
                        .term(BlockStateProperties.HORIZONTAL_FACING, direction))),
                BlockModelGenerators.variant(new Variant(this.modLocation("block/" + model))).with(getRotationMutator(direction))
        );
    }

    private void generateCableModel(BlockModelGenerators blockModels) {
        Block cable = ModBlocks.NETWORK_CABLE.get();
        MultiPartGenerator generator = MultiPartGenerator.multiPart(cable);

        generator.with(tableVariant("network_cable_core"));
        generator.with(BlockModelGenerators.condition().term(BlockStateProperties.UP, true), tableVariant("network_cable_up"));
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            generator.with(
                    BlockModelGenerators.condition().term(NetworkCableBlock.ARMS.get(direction), true),
                    tableVariant("network_cable_arm").with(getRotationMutator(direction)));
        }

        blockModels.blockStateOutput.accept(generator);
        this.itemModels.generateFlatItem(cable.asItem(), ModelTemplates.FLAT_ITEM);
    }

    private void generateTableModels(BlockModelGenerators blockModels) {
        Block table = ModBlocks.GREEN_SEMINAR_TABLE.get();
        MultiPartGenerator generator = MultiPartGenerator.multiPart(table);

        for (Direction direction : TableBlock.FACING.getPossibleValues()) {
            VariantMutator rotation = getRotationMutator(direction);
            generator.with(
                    BlockModelGenerators.condition().term(BlockStateProperties.HORIZONTAL_FACING, direction),
                    tableVariant("green_seminar_table_top").with(rotation));
            generator.with(
                    BlockModelGenerators.condition().term(BlockStateProperties.HORIZONTAL_FACING, direction)
                            .term(TableBlock.JOINED_CW, false),
                    tableVariant("green_seminar_table_legs_cw").with(rotation));
            generator.with(
                    BlockModelGenerators.condition().term(BlockStateProperties.HORIZONTAL_FACING, direction)
                            .term(TableBlock.JOINED_CCW, false),
                    tableVariant("green_seminar_table_legs_ccw").with(rotation));
        }

        blockModels.blockStateOutput.accept(generator);
        generateBlockItem(table, this.modLocation("block/green_seminar_table"));
    }

    private MultiVariant tableVariant(String model) {
        return BlockModelGenerators.variant(new Variant(this.modLocation("block/" + model)));
    }

    public static MultiVariantGenerator createSimpleBlock(Block block, MultiVariant variants) {
        return MultiVariantGenerator.dispatch(block, variants);
    }

    private VariantMutator getRotationMutator(Direction dir) {
        return switch (dir) {
            case EAST -> BlockModelGenerators.Y_ROT_90;
            case SOUTH -> BlockModelGenerators.Y_ROT_180;
            case WEST -> BlockModelGenerators.Y_ROT_270;
            default -> BlockModelGenerators.NOP; // NORTH
        };
    }


    private void generateBlockItem(Block block, Identifier id) {
        this.itemModels.itemModelOutput.accept(
                block.asItem(),
                ItemModelUtils.plainModel(id)
        );
    }
}
