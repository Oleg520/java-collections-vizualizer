package dev.collectionsviz.api.scenario;

import dev.collectionsviz.core.protocol.CollectionType;
import dev.collectionsviz.core.protocol.command.Element;
import dev.collectionsviz.core.protocol.command.KeySpec;
import dev.collectionsviz.core.protocol.command.Operation;
import dev.collectionsviz.core.protocol.command.OperationType;
import dev.collectionsviz.core.scenario.ScenarioDefinition;

import java.util.List;

public final class ScenarioFixtures {
    private ScenarioFixtures() {
    }

    public static ScenarioCatalog catalog() {
        var text = new ScenarioCatalog.Text("Fixture", "One operation");
        var map = new ScenarioDefinition(CollectionType.HASH_MAP, "test-map", null,
                List.of(new Operation(OperationType.PUT, KeySpec.string("seed"), "value")));
        var array = new ScenarioDefinition(CollectionType.ARRAY_LIST, "test-list", 0,
                List.of(Operation.array(OperationType.ADD, null, Element.of(null), null)));
        return new ScenarioCatalog(List.of(
                new ScenarioCatalog.Entry(map, 1, new ScenarioCatalog.Metadata(map.id(), text, text), "map fixture"),
                new ScenarioCatalog.Entry(array, 1, new ScenarioCatalog.Metadata(array.id(), text, text), "array fixture")));
    }
}
