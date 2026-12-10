package dev.collectionsviz.api.session;

import dev.collectionsviz.api.error.ApiException;
import dev.collectionsviz.api.scenario.ScenarioCatalog;
import dev.collectionsviz.core.protocol.CollectionType;
import dev.collectionsviz.core.protocol.command.Element;
import dev.collectionsviz.core.protocol.InputException;
import dev.collectionsviz.core.scenario.ScenarioDefinition;
import java.util.List;
import dev.collectionsviz.api.support.MutableClock;
import dev.collectionsviz.core.protocol.command.KeySpec;
import dev.collectionsviz.core.protocol.command.Operation;
import dev.collectionsviz.core.protocol.command.OperationType;

import java.time.*;
import java.util.concurrent.*;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SessionStoreTest {
    @ParameterizedTest
    @CsvSource({"1, 1", "3, 1", "4, 1", "32, 8", "128, 32", "256, 32"})
    void zeroPerClientLimitUsesBoundedQuarterOfGlobalQuota(int maximum, int expected) {
        var store = SessionFixtures.store(60, maximum, 0, new MutableClock());
        for (int i = 0; i < expected; i++) store.create(0, "owner");
        var error = assertThrows(ApiException.class, () -> store.create(0, "owner"));
        assertEquals(maximum == expected ? "SESSION_LIMIT" : "CLIENT_SESSION_LIMIT", error.code);
        assertEquals(expected, store.storedSessions());
    }

    @Test
    void positivePerClientLimitOverridesAutomaticQuotaAndNegativeIsInvalid() {
        var store = SessionFixtures.store(60, 128, 2, new MutableClock());
        store.create(0, "owner");
        store.create(0, "owner");
        assertEquals("CLIENT_SESSION_LIMIT", assertThrows(ApiException.class, () -> store.create(0, "owner")).code);
        assertNotNull(store.create(0, "another"));
        assertThrows(IllegalArgumentException.class, () -> SessionFixtures.store(60, 128, -1, new MutableClock()));
    }

    @Test
    void expiresInactiveSessionsAndEnforcesCapacity() {
        var clock = new MutableClock();
        var store = SessionFixtures.store(10, 1, clock);
        var first = store.create(0);
        assertEquals(503, assertThrows(ApiException.class, () -> store.create(0)).status);
        clock.millis = 9000;
        store.get(first.id());
        clock.millis = 18000;
        store.cleanup();
        assertNotNull(store.get(first.id()));
        clock.millis = 28000;
        store.cleanup();
        assertEquals(404, assertThrows(ApiException.class, () -> store.get(first.id())).status);
        assertNotEquals(first.id(), store.create(0).id());
    }

    @Test
    void unknownScenariosLeaveTheSessionIntact() {
        var store = SessionFixtures.store(60, 1, new MutableClock());
        var session = store.create(0);
        var error = assertThrows(InputException.class, () -> store.scenario(session.id(), 0, "missing"));
        assertEquals("UNKNOWN_SCENARIO", error.reason());
        assertEquals(session, store.get(session.id()));
    }

    @Test
    void resetSwitchesCollectionProtocolsAndRestoresTheSelectedEngine() {
        var store = SessionFixtures.store(60, 2, new MutableClock());
        var initial = store.create(CollectionType.HASH_MAP, null, "switch-test");

        var linked = store.reset(initial.id(), 0, CollectionType.LINKED_LIST, null, "switch-test", 3);
        assertEquals("LINKED_LIST", linked.collection());
        assertEquals(3, linked.schemaVersion());
        var added = store.execute(linked.id(), linked.revision(),
                Operation.array(OperationType.ADD, null, Element.of("node"), null), 3);
        assertEquals(1, added.trace().committed().size());

        var array = store.reset(linked.id(), added.revision(), CollectionType.ARRAY_LIST, null, "switch-test", 1);
        assertEquals("ARRAY_LIST", array.collection());
        assertEquals(1, array.schemaVersion());
        assertEquals(0, array.state().size());

        var restored = store.reset(array.id(), array.revision(), CollectionType.LINKED_LIST, null, "switch-test", 3);
        assertEquals("LINKED_LIST", restored.collection());
        assertEquals(3, restored.schemaVersion());
        assertEquals(0, restored.state().size());
    }

    @Test
    void aScenarioFailureAfterMutationInvalidatesTheSession() {
        var catalog = mock(ScenarioCatalog.class);
        var failing = new ScenarioDefinition(CollectionType.HASH_MAP, "broken", null,
                List.of(new Operation(OperationType.PUT, KeySpec.string("partial"), "state"),
                        new Operation(OperationType.GET, null, null)));
        when(catalog.require(CollectionType.HASH_MAP, "broken")).thenReturn(failing);
        var store = new SessionStore(60, 1, 0, new MutableClock(), catalog);
        var session = store.create(0);
        assertEquals("REVISION_CONFLICT", assertThrows(ApiException.class,
                () -> store.scenario(session.id(), 1, "broken")).code);
        assertEquals(session, store.get(session.id()));
        assertTrue(assertThrows(IllegalStateException.class, () -> store.scenario(session.id(), 0, "broken"))
                .getMessage().contains("Operation 2 (GET)"));
        assertEquals("SESSION_NOT_FOUND", assertThrows(ApiException.class, () -> store.get(session.id())).code);
        assertEquals(0, store.storedSessions());
        assertNotEquals(session.id(), store.create(0).id());
    }

    @Test
    void simultaneousCommandsCommitExactlyOnce() throws Exception {
        var store = SessionFixtures.store(1800, 4, Clock.systemUTC());
        var session = store.create(0);
        var start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            Callable<Integer> action = () -> {
                start.await();
                try {
                    store.execute(session.id(), 0, new Operation(OperationType.PUT, KeySpec.string("A"), "value"));
                    return 200;
                } catch (ApiException e) {
                    return e.status;
                }
            };
            var a = executor.submit(action);
            var b = executor.submit(action);
            start.countDown();
            assertEquals(java.util.Set.of(200, 409),
                    java.util.Set.of(a.get(5, TimeUnit.SECONDS), b.get(5, TimeUnit.SECONDS)));
            assertEquals(1, store.get(session.id()).revision());
            assertEquals(1, store.get(session.id()).state().size());
        }
    }
}
