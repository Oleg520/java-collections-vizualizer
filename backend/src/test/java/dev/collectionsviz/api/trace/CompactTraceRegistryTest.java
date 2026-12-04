package dev.collectionsviz.api.trace;

import dev.collectionsviz.core.protocol.command.Element;
import dev.collectionsviz.core.protocol.command.KeySpec;
import dev.collectionsviz.core.protocol.command.Operation;

import static dev.collectionsviz.core.protocol.command.OperationType.*;
import dev.collectionsviz.api.dto.SessionTrace;
import dev.collectionsviz.api.trace.hashmap.CompactTrace;
import dev.collectionsviz.api.trace.arraylist.CompactArrayTrace;
import dev.collectionsviz.core.registry.CollectionRegistry;
import dev.collectionsviz.core.protocol.Snapshot;
import dev.collectionsviz.core.protocol.Step;
import dev.collectionsviz.core.protocol.Trace;

import java.util.*;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CompactTraceRegistryTest {
    @Test
    void requestEncodingSelectorsAreExactAndDistinctFromWireEncodingNames() {
        assertFalse(CompactTraceRegistry.requested("full"));
        assertTrue(CompactTraceRegistry.requested("compact"));
        for (String invalid : List.of("", "FULL", " compact", "node-table-v2", "array-frames-v1"))
            assertThrows(IllegalArgumentException.class, () -> CompactTraceRegistry.requested(invalid));
    }

    @Test
    void dispatchesEachCollectionToItsRegisteredEncoding() {
        var map = CollectionRegistry.HASH_MAP.create(null)
                .execute(new Operation(PUT, KeySpec.string("key"), "value"));
        var mapResponse = CompactTraceRegistry.STANDARD.encode(new SessionTrace<>(2, UUID.randomUUID(), 7, map));
        assertEquals("node-table-v2", assertInstanceOf(CompactTrace.class, mapResponse).encoding());

        var arrayResponse = CompactTraceRegistry.STANDARD.encode(new SessionTrace<>(1, UUID.randomUUID(), 7, arrayAdd()));
        assertEquals("array-frames-v1", assertInstanceOf(CompactArrayTrace.class, arrayResponse).encoding());
    }

    private static Trace<dev.collectionsviz.core.collections.arraylist.ArrayListSnapshot> arrayAdd() {
        return CollectionRegistry.ARRAY_LIST.create(0).execute(Operation.array(ADD, null, Element.of(null), null));
    }

    @Test
    void passesValidatedTraceDirectlyToEncoder() {
        var source = new SessionTrace<>(2, UUID.randomUUID(), 7,
                CollectionRegistry.HASH_MAP.create(null).execute(new Operation(RESET, null, null)));
        var registry = new CompactTraceRegistry(List.of(
                new CompactTraceRegistry.Registration<>(CollectionRegistry.HASH_MAP, response -> {
                    assertSame(source, response);
                    assertSame(source.trace(), response.trace());
                    return response;
                })));
        assertSame(source, registry.encode(source));
    }

    @Test
    void rejectsDuplicatesMissingEncodersAndUnknownTraceIds() {
        var binding = new CompactTraceRegistry.Registration<>(CollectionRegistry.HASH_MAP, CompactTrace::encode);
        assertThrows(IllegalArgumentException.class, () -> new CompactTraceRegistry(List.of(binding, binding)));
        var source = new SessionTrace<>(1, UUID.randomUUID(), 1,
                arrayAdd());
        assertThrows(IllegalArgumentException.class, () -> new CompactTraceRegistry(List.of(binding)).encode(source));
        var trace = source.trace();
        var unknown = new Trace<>(trace.schemaVersion(), "BOGUS", trace.operation(), trace.result(),
                trace.before(), trace.steps(), trace.committed());
        assertEquals("Unsupported compact collection: BOGUS", assertThrows(IllegalArgumentException.class,
                () -> CompactTraceRegistry.STANDARD.encode(
                        new SessionTrace<>(1, source.sessionId(), 1, unknown))).getMessage());
    }

    @Test
    void checksAllSnapshotTypesAtTheEncodingBoundary() {
        var trace = arrayAdd();
        var map = CollectionRegistry.HASH_MAP.create(null).snapshot();
        assertWrongSnapshots(map, trace.steps(), trace.committed(), trace);
        assertWrongSnapshots(trace.before(), trace.steps(), map, trace);
        var step = trace.steps().getFirst();
        List<Step<Snapshot>> wrongSteps = List.of(new Step<>(step.index(), step.operation(), step.event(),
                step.stage(), step.message(), step.details(), map));
        assertWrongSnapshots(trace.before(), wrongSteps, trace.committed(), trace);
    }

    private void assertWrongSnapshots(Snapshot before, List<? extends Step<? extends Snapshot>> steps,
                                      Snapshot committed, Trace<?> original) {
        List<Step<Snapshot>> frames = steps.stream().map(step -> new Step<Snapshot>(step.index(), step.operation(),
                step.event(), step.stage(), step.message(), step.details(), step.snapshot())).toList();
        var wrong = new Trace<>(1, "ARRAY_LIST", original.operation(), original.result(), before, frames, committed);
        assertThrows(ClassCastException.class, () -> CompactTraceRegistry.STANDARD.encode(
                new SessionTrace<>(1, UUID.randomUUID(), 1, wrong)));
    }
}
