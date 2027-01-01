package com.github.uocraftteam.uocraft.gametest;

import com.github.uocraftteam.uocraft.Uocraft;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Rotation;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.RegisterEvent;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Registers every game test of the mod. To add one, write a method that takes a {@link GameTestHelper},
 * ends with {@code helper.succeed()}, and add it in the {@code addTests} of its class.
 */
@EventBusSubscriber(modid = Uocraft.MODID)
public final class ModGameTests {
    private static final int MAX_TICKS = 20;

    private record Test(Consumer<GameTestHelper> body, boolean required, int maxTicks) {
    }

    private static final Map<String, Test> TESTS = new LinkedHashMap<>();

    static {
        CoffeeMachineTests.addTests();
        ComputerTests.addTests();
        ContentTests.addTests();
        DeskTests.addTests();
        NetworkTests.addTests();
        ProgramTests.addTests();
        ShellTests.addTests();
    }

    static void add(String name, Consumer<GameTestHelper> body) {
        add(name, MAX_TICKS, body);
    }

    /** For tests that need more time than the rest. */
    static void add(String name, int maxTicks, Consumer<GameTestHelper> body) {
        TESTS.put(name, new Test(body, true, maxTicks));
    }

    /** A test for a bug that is not fixed yet: it is reported but does not fail the run. */
    static void addKnownBug(String name, Consumer<GameTestHelper> body) {
        TESTS.put(name, new Test(body, false, MAX_TICKS));
    }

    private static Identifier id(String name) {
        return Identifier.fromNamespaceAndPath(Uocraft.MODID, name);
    }

    @SubscribeEvent
    static void registerFunctions(RegisterEvent event) {
        TESTS.forEach((name, test) -> event.register(Registries.TEST_FUNCTION, id(name), test::body));
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        Holder<TestEnvironmentDefinition<?>> environment =
                event.registerEnvironment(id("default"), new TestEnvironmentDefinition.AllOf(List.of()));

        TESTS.forEach((name, test) -> event.registerTest(id(name), new FunctionGameTestInstance(
                ResourceKey.create(Registries.TEST_FUNCTION, id(name)),
                // The padding keeps the blocks of one test away from the next one
                new TestData<>(environment, Level.OVERWORLD, Identifier.withDefaultNamespace("empty"),
                        test.maxTicks(), 0, test.required(), Rotation.NONE, false, 1, 1, false, 8))));
    }
}
