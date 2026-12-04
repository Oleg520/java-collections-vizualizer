package dev.collectionsviz.api.scenario;

import dev.collectionsviz.core.engine.CollectionDefinition;
import dev.collectionsviz.core.protocol.CollectionType;
import dev.collectionsviz.core.protocol.Snapshot;
import dev.collectionsviz.core.protocol.Trace;
import dev.collectionsviz.core.scenario.ScenarioExecutor;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

public final class ScenarioFixtures {
    public static final ScenarioCatalog CATALOG = new ScenarioCatalog(ScenarioLoader.discover(false));

    private ScenarioFixtures() {
    }

    public static List<String> baselineRows() throws IOException {
        try (var source = ScenarioFixtures.class.getResourceAsStream("/contracts/scenario-baseline.sha256")) {
            if (source == null) throw new IOException("Missing pre-migration scenario fixture");
            return new String(source.readAllBytes(), StandardCharsets.UTF_8).lines().toList();
        }
    }

    public static List<String> baselineIds(CollectionType type) throws IOException {
        return baselineRows().stream().filter(row -> row.startsWith(type + "/"))
                .map(row -> row.split("/", 3)[1]).distinct().toList();
    }

    public static <S extends Snapshot> Trace<S> trace(CollectionDefinition<S> collection, String id) {
        return ScenarioExecutor.execute(CATALOG.require(collection.type(), id), collection.create(null));
    }
}
