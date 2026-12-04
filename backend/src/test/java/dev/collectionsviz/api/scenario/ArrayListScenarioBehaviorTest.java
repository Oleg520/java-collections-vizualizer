package dev.collectionsviz.api.scenario;

import dev.collectionsviz.core.protocol.Step;
import dev.collectionsviz.core.protocol.command.Element;
import dev.collectionsviz.core.protocol.command.Operation;
import dev.collectionsviz.core.registry.CollectionRegistry;
import org.junit.jupiter.api.Test;

import java.util.List;

import static dev.collectionsviz.core.protocol.command.OperationType.*;
import static org.junit.jupiter.api.Assertions.*;

class ArrayListScenarioBehaviorTest {
    @Test
    void scenarioTracesOnlyContainArgumentsOfTheExecutedOperation() {
        assertScenarioOperations("read-replace", List.of(
                Operation.array(RESET, null, null, null),
                Operation.array(ADD, null, Element.of("A"), null),
                Operation.array(ADD, null, Element.of("B"), null),
                Operation.array(ADD, null, Element.of("C"), null),
                Operation.array(GET_AT, 1, null, null),
                Operation.array(SET_AT, 1, Element.of(42), null)));
        assertScenarioOperations("capacity", List.of(
                Operation.array(RESET, null, null, null),
                Operation.array(ENSURE_CAPACITY, null, null, 10),
                Operation.array(ADD, null, Element.of("A"), null),
                Operation.array(ENSURE_CAPACITY, null, null, 24),
                Operation.array(TRIM_TO_SIZE, null, null, null),
                Operation.array(CLEAR, null, null, null),
                Operation.array(TRIM_TO_SIZE, null, null, null),
                Operation.array(ADD, null, Element.of("B"), null)));
        assertScenarioOperations("nulls", List.of(
                Operation.array(RESET, null, null, null),
                Operation.array(ADD, null, Element.of(null), null),
                Operation.array(ADD, null, Element.of("null"), null),
                Operation.array(ADD, null, Element.of(null), null),
                Operation.array(GET_AT, 0, null, null),
                Operation.array(SET_AT, 2, Element.of(null), null),
                Operation.array(REMOVE_AT, 2, null, null)));
    }

    private static void assertScenarioOperations(String name, List<Operation> expected) {
        var trace = ScenarioFixtures.trace(CollectionRegistry.ARRAY_LIST, name);
        assertEquals(expected,
                trace.steps().stream().filter(s -> s.event().equals("OPERATION_STARTED")).map(Step::operation)
                        .toList());
        for (var step : trace.steps()) assertTrue(expected.contains(step.operation()), step.operation().toString());
    }

}
