package dev.collectionsviz.api.scenario;

import dev.collectionsviz.core.engine.CollectionDefinition;
import dev.collectionsviz.core.protocol.Snapshot;
import dev.collectionsviz.core.protocol.Trace;
import dev.collectionsviz.core.scenario.ScenarioExecutor;

public final class ScenarioFixtures {
    public static final ScenarioCatalog CATALOG = new ScenarioCatalog(ScenarioLoader.discover(false));

    private ScenarioFixtures() {
    }

    public static <S extends Snapshot> Trace<S> trace(CollectionDefinition<S> collection, String id) {
        return ScenarioExecutor.execute(CATALOG.require(collection.type(), id), collection.create(null));
    }
}
