package dev.collectionsviz.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.json.JsonMapper;
import dev.collectionsviz.core.collections.arraylist.ArrayListEngine;
import dev.collectionsviz.core.collections.hashmap.HashMapEngine;
import dev.collectionsviz.core.protocol.Step;
import dev.collectionsviz.core.collections.linkedlist.LinkedListEngine;
import dev.collectionsviz.core.protocol.command.KeySpec;
import dev.collectionsviz.core.protocol.command.Element;
import dev.collectionsviz.core.protocol.command.KeyType;
import dev.collectionsviz.core.protocol.command.Operation;
import dev.collectionsviz.core.protocol.command.OperationType;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static dev.collectionsviz.core.protocol.command.OperationType.*;

/**
 * Real Java emission variants shared with frontend localization tests, without snapshots.
 */
class LocalizationEventContractTest {
    private final JsonMapper json = new JsonMapper();
    private final Set<JsonNode> examples = new LinkedHashSet<>();

    private void collect(List<? extends Step<?>> steps) {
        for (var step : steps) {
            var details = new LinkedHashMap<String, Object>();
            for (String field : List.of("reason", "context", "partition", "direction", "found", "equal",
                    "initialCapacity", "constructor", "minimumCapacity")) {
                if (step.details().containsKey(field)) details.put(field, step.details().get(field));
            }
            if (step.event().startsWith("LINKED_"))
                for (String field : List.of("endpoint", "fromNodeId", "nodeId", "field",
                        "previousTargetId", "targetId", "previousSize", "size", "successorId"))
                    if (step.details().containsKey(field)) details.put(field, step.details().get(field));
            var row = new LinkedHashMap<String, Object>();
            row.put("event", step.event());
            if (step.stage().equals("constructor")) row.put("stage", step.stage());
            // Operation type selects semantics; arbitrary user data is tested separately in frontend.
            row.put("operation", new Operation(step.operation().type(), null, null));
            row.put("details", details);
            examples.add(json.valueToTree(row));
        }
    }

    @Test
    void realJavaEventVariantsMatchTheSharedFixture() throws Exception {
        var map = new HashMapEngine(16);
        map(map, RESET, null, null);
        map(map, GET, KeySpec.string("missing"), null);
        map(map, REMOVE, KeySpec.string("missing"), null);
        var nullKey = new KeySpec(KeyType.NULL, null, null);
        map(map, GET, nullKey, null);
        map(map, PUT, nullKey, "value");
        map(map, PUT, nullKey, "updated");
        map(map, GET, nullKey, null);
        map(map, REMOVE, nullKey, null);
        map(map, CLEAR, null, null);

        // Start small to observe deferred treeification and both growth transitions.
        var tree = new HashMapEngine();
        map(tree, RESET, null, null);
        for (int i = 0; i < 12; i++) map(tree, PUT, KeySpec.collision("node-" + (char) ('a' + i), 3), "value");
        for (var key : List.of("node-a", "node-f", "node-z"))
            map(tree, GET, KeySpec.collision(key, 3), null);
        for (int i = 11; i >= 0; i--) map(tree, REMOVE, KeySpec.collision("node-" + (char) ('a' + i), 3), null);
        map(new HashMapEngine(64), RESET, null, null);
        // Asymmetric tree split exercises both Java partition reasons and in-flight treeification.
        for (int low : List.of(6, 2)) {
            var split = new HashMapEngine(64);
            for (int i = 0; i < low; i++)
                collect(split.execute(new Operation(OperationType.PUT,
                        KeySpec.collision("L" + i, 1), "low")).steps());
            for (int i = 0; i < 7; i++)
                collect(split.execute(new Operation(OperationType.PUT,
                        KeySpec.collision("H" + i, 65), "high")).steps());
            for (int i = low + 7; i < 49; i++)
                collect(split.execute(new Operation(OperationType.PUT,
                        KeySpec.collision("F" + i, 2 + (i % 30)), "filler")).steps());
        }
        // High partition untreeifies too; it is not interchangeable with the low partition.
        var high = new HashMapEngine(64);
        for (int i = 0; i < 7; i++)
            collect(high.execute(new Operation(OperationType.PUT, KeySpec.collision("L" + i, 1), "L")).steps());
        for (int i = 0; i < 2; i++)
            collect(high.execute(new Operation(OperationType.PUT, KeySpec.collision("H" + i, 65), "H")).steps());
        for (int i = 9; i < 49; i++)
            collect(high.execute(new Operation(OperationType.PUT, KeySpec.collision("F" + i, 2 + i % 30), "F"))
                    .steps());
        var array = new ArrayListEngine();
        array(array, RESET, null, null, null);
        array(array, TRIM_TO_SIZE, null, null, null);
        array(array, ENSURE_CAPACITY, null, null, -1);
        array(array, ENSURE_CAPACITY, null, null, 10);
        array(array, ADD, null, Element.of(null), null);
        array(array, ADD, null, Element.of(17), null);
        array(array, ADD_AT, 0, Element.of("value"), null);
        array(array, GET_AT, 1, null, null);
        array(array, SET_AT, 1, Element.of(17), null);
        array(array, INDEX_OF, null, Element.of(17), null);
        array(array, INDEX_OF, null, Element.of("missing"), null);
        array(array, REMOVE_AT, 0, null, null);
        array(array, ENSURE_CAPACITY, null, null, 24);
        array(array, TRIM_TO_SIZE, null, null, null);
        array(array, CLEAR, null, null, null);
        array(new ArrayListEngine(0), RESET, null, null, null);
        var linked = new LinkedListEngine();
        for (var operation : List.of(
                Operation.array(ADD, null, Element.of(null), null),
                Operation.array(ADD_LAST, null, Element.of("x"), null),
                Operation.array(ADD_AT, 1, Element.of("middle"), null),
                Operation.array(INDEX_OF, null, Element.of("x"), null),
                Operation.array(LAST_INDEX_OF, null, Element.of(null), null),
                Operation.array(GET_AT, 0, null, null),
                Operation.array(SET_AT, 0, Element.of(17), null),
                Operation.array(REMOVE_FIRST, null, null, null),
                Operation.array(CLEAR, null, null, null),
                Operation.array(RESET, null, null, null)))
            collect(linked.execute(operation).steps());
        var actual = json.readTree(json.writeValueAsBytes(examples));
        Path fixture = Path.of("src/test/resources/contracts/localization-events.json");
        if (Boolean.getBoolean("updateLocalizationFixtures"))
            Files.writeString(fixture, json.writerWithDefaultPrettyPrinter().writeValueAsString(actual) + "\n");
        try (var source = getClass().getResourceAsStream("/contracts/localization-events.json")) {
            if (Boolean.getBoolean("updateLocalizationFixtures"))
                assertEquals(actual, json.readTree(Files.readString(fixture)));
            else {
                assertNotNull(source);
                assertEquals(json.readTree(source), actual);
            }
        }
    }

    private void map(HashMapEngine engine, OperationType type, KeySpec key, String value) {
        collect(engine.execute(new Operation(type, key, value)).steps());
    }

    private void array(ArrayListEngine engine, OperationType type, Integer index, Element element, Integer capacity) {
        collect(engine.execute(Operation.array(type, index, element, capacity)).steps());
    }
}
