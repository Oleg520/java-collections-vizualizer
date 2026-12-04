package dev.collectionsviz.api.session;

import dev.collectionsviz.api.scenario.ScenarioFixtures;

public final class SessionFixtures {
    private static final dev.collectionsviz.api.scenario.ScenarioCatalog CATALOG = ScenarioFixtures.catalog();
    private SessionFixtures() {
    }

    public static SessionStore store(long ttl, int maximum, java.time.Clock clock) {
        return store(ttl, maximum, 0, clock);
    }

    public static SessionStore store(long ttl, int maximum, int perClient, java.time.Clock clock) {
        return new SessionStore(ttl, maximum, perClient, clock, CATALOG);
    }
}
