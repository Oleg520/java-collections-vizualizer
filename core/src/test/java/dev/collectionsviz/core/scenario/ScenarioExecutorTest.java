package dev.collectionsviz.core.scenario;

import dev.collectionsviz.core.collections.arraylist.ArrayListEngine;
import dev.collectionsviz.core.collections.hashmap.HashMapEngine;
import dev.collectionsviz.core.protocol.CollectionType;
import dev.collectionsviz.core.protocol.Step;
import dev.collectionsviz.core.protocol.command.Element;
import dev.collectionsviz.core.protocol.command.KeySpec;
import dev.collectionsviz.core.protocol.command.Operation;
import dev.collectionsviz.core.protocol.command.Result;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

import static dev.collectionsviz.core.protocol.command.OperationType.*;
import static org.junit.jupiter.api.Assertions.*;

class ScenarioExecutorTest {
    @Test
    void explicitZeroAndTypedNullUseRealArrayListOperationsAndKeepSessionCapacity() {
        var engine = new ArrayListEngine(5);
        var add = Operation.array(ADD, null, Element.of(null), null);
        var set = Operation.array(SET_AT, 0, Element.of("null"), null);
        var get = Operation.array(GET_AT, 0, null, null);
        var reset = new Operation(RESET, null, null);
        var seeded = engine.execute(add).committed();
        var scenario = new ScenarioDefinition(CollectionType.ARRAY_LIST, "sample", 0, List.of(add, set, get));

        var trace = ScenarioExecutor.execute(scenario, engine);
        assertEquals(seeded, trace.before());
        var completions = trace.steps().stream().filter(step -> step.event().equals("OPERATION_COMPLETED")).toList();
        assertEquals(List.of(reset, add, set, get), completions.stream().map(Step::operation).toList());
        assertEquals("EXPLICIT_EMPTY", completions.getFirst().snapshot().emptyMode());
        assertEquals(1, completions.get(1).snapshot().capacity());
        assertTrue(completions.get(1).snapshot().buffer().id() > seeded.buffer().id());
        assertTrue(completions.get(1).snapshot().buffer().cells().getFirst().id() > seeded.buffer().cells().getFirst().id());
        var reference = new ArrayList<>(0);
        reference.add(null);
        assertEquals(Element.of(reference.set(0, "null")), ((Result) completions.get(2).details().get("result")).element());
        assertEquals(Element.of(reference.getFirst()), trace.result().element());
        assertEquals(5, engine.execute(reset).committed().capacity());
    }

    @Test
    void scenarioResetsPreserveHashMapIdsAndTheSessionConstructor() {
        var engine = new HashMapEngine(32);
        var key = KeySpec.string("key");
        var insert = new Operation(PUT, key, "first");
        var update = new Operation(PUT, key, "second");
        var reset = new Operation(RESET, null, null);
        var old = engine.execute(insert).committed().buckets().getFirst().nodes().getFirst();
        var trace = ScenarioExecutor.execute(new ScenarioDefinition(CollectionType.HASH_MAP,
                "sample", 64, List.of(insert, reset, insert, update)), engine);
        var newNode = trace.committed().buckets().getFirst().nodes().getFirst();
        var reference = new HashMap<String, String>();
        reference.put("key", "first");
        assertEquals(reference.put("key", "second"), trace.result().previousValue());
        assertEquals(reference.get("key"), newNode.value());
        assertTrue(newNode.id() > old.id());
        assertTrue(newNode.objectId() > old.objectId());
        assertEquals(64, trace.committed().capacity());
        assertEquals(32, engine.execute(reset).committed().threshold());
    }

    @Test
    void traceBudgetStopsLongSequencesOfExpensiveOperations() {
        var operations = new ArrayList<Operation>();
        for (int i = 0; i < 32; i++) operations.add(Operation.array(ADD, null, Element.of(i), null));
        for (int i = 0; i < 32; i++) operations.add(Operation.array(INDEX_OF, null, Element.of(-1), null));
        var scenario = new ScenarioDefinition(CollectionType.ARRAY_LIST, "over-budget", null, operations);
        var failure = assertThrows(IllegalStateException.class, () -> ScenarioExecutor.execute(scenario, new ArrayListEngine()));
        assertTrue(failure.getMessage().contains("Scenario trace exceeds 1024 steps"));
    }
}
