package dev.collectionsviz.api.scenario;

import dev.collectionsviz.core.collections.hashmap.Bucket;
import dev.collectionsviz.core.collections.hashmap.HashMapSnapshot;
import dev.collectionsviz.core.collections.hashmap.NodeView;
import dev.collectionsviz.core.protocol.Step;
import dev.collectionsviz.core.protocol.Trace;
import dev.collectionsviz.core.protocol.command.KeySpec;
import dev.collectionsviz.core.protocol.command.Operation;
import dev.collectionsviz.core.protocol.command.OperationType;
import dev.collectionsviz.core.registry.CollectionRegistry;
import dev.collectionsviz.core.scenario.ScenarioExecutor;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class HashMapScenarioBehaviorTest {
    @Test
    void bucketLifecyclePreservesEducationalCheckpoints() {
        var definition = ScenarioFixtures.CATALOG.require(CollectionRegistry.HASH_MAP.type(), "bucket-lifecycle");
        for (int capacity : List.of(0, 16, 32, 64)) {
            var engine = CollectionRegistry.HASH_MAP.create(capacity);
            assertBucketLifecycle(ScenarioExecutor.execute(definition, engine), capacity);
        }
    }

    private static void assertBucketLifecycle(Trace<HashMapSnapshot> trace, int sessionCapacity) {
        var checkpoints = trace.steps().stream().filter(step -> step.event().equals("OPERATION_COMPLETED")).toList();
        assertEquals(23, checkpoints.size());
        var reset = checkpoints.getFirst();
        assertEquals(OperationType.RESET, reset.operation().type());
        assertEquals(0, reset.snapshot().size());
        assertEquals(0, reset.snapshot().capacity());
        assertEquals(0, reset.snapshot().threshold());
        var configured = trace.steps().subList(0, reset.index()).stream()
                .filter(step -> step.event().equals("CONFIGURED")).findFirst().orElseThrow();
        assertEquals(0, configured.details().get("initialCapacity"));
        assertEquals(sessionCapacity, configured.details().get("sessionInitialCapacity"));

        List<String> transitionEvents = List.of("TABLE_INITIALIZED", "TREEIFY_DEFERRED", "RESIZE_STARTED",
                "TABLE_EXPANDED", "RESIZE_COMPLETED", "TREEIFY_STARTED", "TREEIFY_COMPLETED", "UNTREEIFIED");
        List<String> inserted = new ArrayList<>();
        for (int i = 1; i <= 11; i++) {
            var end = checkpoints.get(i);
            String key = "K" + i;
            inserted.add(key);
            assertEquals(new Operation(OperationType.PUT, KeySpec.collision(key, 42), "v" + i), end.operation());
            var state = end.snapshot();
            assertEquals(i, state.size());
            assertEquals(i <= 8 ? 16 : i == 9 ? 32 : 64, state.capacity());
            var bucket = state.buckets().getFirst();
            assertEquals(1, state.buckets().size());
            assertEquals(i <= 9 ? 10 : 42, bucket.index());
            assertEquals(i <= 10 ? "LIST" : "TREE", bucket.kind());
            var keys = bucket.nodes().stream().map(n -> n.key().value()).toList();
            if (i <= 10) assertEquals(inserted, keys);
            else assertEquals(new HashSet<>(inserted), new HashSet<>(keys));

            var steps = trace.steps().subList(checkpoints.get(i - 1).index() + 1, end.index());
            var transitions = steps.stream().filter(step -> transitionEvents.contains(step.event())).toList();
            var expected = switch (i) {
                case 1 -> List.of("TABLE_INITIALIZED");
                case 9, 10 -> List.of("TREEIFY_DEFERRED", "RESIZE_STARTED", "TABLE_EXPANDED", "RESIZE_COMPLETED");
                case 11 -> List.of("TREEIFY_STARTED", "TREEIFY_COMPLETED");
                default -> List.of();
            };
            assertEquals(expected, transitions.stream().map(Step::event).toList(), key);
            if (i == 9 || i == 10) {
                int oldCapacity = i == 9 ? 16 : 32;
                assertEquals(oldCapacity, transitions.getFirst().details().get("capacity"));
                assertEquals(oldCapacity, transitions.get(1).details().get("oldCapacity"));
                assertEquals(oldCapacity * 2, transitions.get(1).details().get("newCapacity"));
            }
        }

        int checkpoint = 11;
        for (int i : List.of(11, 10, 9, 8, 7, 6, 3, 5, 4, 2, 1)) {
            var start = checkpoints.get(checkpoint++);
            var end = checkpoints.get(checkpoint);
            String key = "K" + i;
            assertEquals(new Operation(OperationType.REMOVE, KeySpec.collision(key, 42), null), end.operation());
            assertTrue(inserted.remove(key));
            assertEquals(inserted.size(), end.snapshot().size());
            assertEquals(64, end.snapshot().capacity());
            assertEquals(48, end.snapshot().threshold());
            assertEquals(new HashSet<>(inserted),
                    new HashSet<>(end.snapshot().buckets().stream().flatMap(bucket -> bucket.nodes().stream()).map(n -> n.key().value()).toList()));
            var steps = trace.steps().subList(start.index() + 1, end.index());
            var results = steps.stream().filter(step -> step.event().equals("REMOVE_RESULT")).toList();
            assertEquals(1, results.size());
            assertEquals(Map.of("found", true, "previousValue", "v" + i), results.getFirst().details());
            var transitions = steps.stream().filter(step -> transitionEvents.contains(step.event())).toList();
            if (i == 4) {
                assertEquals(List.of("UNTREEIFIED"), transitions.stream().map(Step::event).toList());
                assertEquals("REMOVAL_SHAPE", transitions.getFirst().details().get("reason"));
                assertEquals(42, transitions.getFirst().details().get("bucketIndex"));
                assertTrue(transitions.getFirst().index() < results.getFirst().index());
            } else assertTrue(transitions.isEmpty(), key);

            var buckets = end.snapshot().buckets();
            if (i == 1) {
                assertTrue(buckets.isEmpty());
            } else {
                assertEquals(1, buckets.size());
                var bucket = buckets.getFirst();
                assertEquals(42, bucket.index());
                assertEquals(inserted.size() >= 3 ? "TREE" : "LIST", bucket.kind());
                if (i == 5) assertThreeNodeTree(bucket);
                if (i == 4) {
                    assertEquals(List.of("K2", "K1"), bucket.nodes().stream().map(n -> n.key().value()).toList());
                    assertEquals(bucket.headId(), bucket.nodes().getFirst().objectId());
                    assertEquals(bucket.nodes().getLast().objectId(), bucket.nodes().getFirst().next());
                    assertNull(bucket.nodes().getLast().next());
                }
            }
        }
        assertTrue(trace.result().found());
        assertEquals("v1", trace.result().previousValue());
    }

    private static void assertThreeNodeTree(Bucket bucket) {
        var byKey = new HashMap<String, NodeView>();
        bucket.nodes().forEach(node -> byKey.put(node.key().value(), node));
        var root = byKey.get("K2");
        assertEquals(bucket.rootId(), root.objectId());
        var left = byKey.get("K1");
        var right = byKey.get("K4");
        assertEquals(left.objectId(), root.left());
        assertEquals(right.objectId(), root.right());
        for (var leaf : List.of(left, right)) {
            assertNull(leaf.left());
            assertNull(leaf.right());
        }
    }

}
