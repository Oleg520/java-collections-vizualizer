package dev.collectionsviz.api;

import com.fasterxml.jackson.databind.MapperFeature;
import dev.collectionsviz.api.scenario.ScenarioFixtures;
import dev.collectionsviz.core.scenario.ScenarioExecutor;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
import dev.collectionsviz.core.protocol.CollectionType;
import dev.collectionsviz.core.protocol.command.Element;
import dev.collectionsviz.core.protocol.command.KeySpec;
import dev.collectionsviz.core.protocol.command.Operation;
import dev.collectionsviz.core.protocol.command.OperationType;
import dev.collectionsviz.core.registry.CollectionRegistry;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class ScenarioBaselineTest {
    private final JsonMapper json = JsonMapper.builder()
            .enable(MapperFeature.SORT_PROPERTIES_ALPHABETICALLY)
            .enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS)
            .build();

    @Test
    void allBuiltInsMatchPreMigrationTraces() throws Exception {
        var rows = new ArrayList<String>();
        for (var type : CollectionType.values()) {
            var definition = CollectionRegistry.STANDARD.require(type);
            var variants = type == CollectionType.HASH_MAP ? Arrays.asList(null, 16, 32, 64)
                    : Arrays.asList(null, 0, 5, 256);
            var seed = type == CollectionType.HASH_MAP
                    ? new Operation(OperationType.PUT, KeySpec.string("baseline"), "seed")
                    : Operation.array(OperationType.ADD, null, Element.of("seed"), null);
            var reset = new Operation(OperationType.RESET, null, null);
            for (var scenario : ScenarioFixtures.CATALOG.list(type)) {
                for (Integer capacity : variants) {
                    var engine = definition.create(capacity);
                    for (boolean seeded : List.of(false, true)) {
                        if (seeded) engine.execute(seed);
                        var trace = ScenarioExecutor.execute(ScenarioFixtures.CATALOG.require(type, scenario.id()), engine);
                        var resetTrace = engine.execute(reset);
                        var next = engine.execute(seed);
                        var bytes = json.writeValueAsBytes(List.of(trace, resetTrace, next));
                        var digest = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
                        rows.add(type + "/" + scenario.id() + "/" + capacity + "/" + seeded + " " + digest);
                    }
                }
            }
        }
        var actual = String.join("\n", rows) + "\n";
        try (var source = getClass().getResourceAsStream("/contracts/scenario-baseline.sha256")) {
            assertNotNull(source);
            assertEquals(new String(source.readAllBytes(), StandardCharsets.UTF_8), actual);
        }
    }
}
