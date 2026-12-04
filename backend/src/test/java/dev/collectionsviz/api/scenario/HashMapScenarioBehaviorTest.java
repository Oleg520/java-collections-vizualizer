package dev.collectionsviz.api.scenario;

import dev.collectionsviz.core.collections.hashmap.HashMapEngine;
import dev.collectionsviz.core.collections.hashmap.HashMapSnapshot;
import dev.collectionsviz.core.protocol.CollectionType;
import dev.collectionsviz.core.protocol.Step;
import dev.collectionsviz.core.scenario.ScenarioExecutor;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class HashMapScenarioBehaviorTest {
    @Test
    void bucketLifecycleTeachesGrowthTreeificationAndRemovalBackToAList() {
        var definition = new ScenarioCatalog().require(CollectionType.HASH_MAP, "bucket-lifecycle");
        var trace = ScenarioExecutor.execute(definition, new HashMapEngine());
        var steps = trace.steps();
        assertEquals(List.of(32, 64), steps.stream().filter(step -> step.event().equals("RESIZE_COMPLETED"))
                .map(step -> step.snapshot().capacity()).toList());
        var checkpoints = steps.stream().filter(step -> step.event().equals("OPERATION_COMPLETED")).toList();
        var tree = checkpoints.stream().filter(step -> hasBucket(step, "TREE")).findFirst().orElseThrow();
        assertTrue(checkpoints.stream().anyMatch(step -> step.index() < tree.index() && hasBucket(step, "LIST")));
        var untreeify = steps.stream().filter(step -> step.event().equals("UNTREEIFIED")
                && "REMOVAL_SHAPE".equals(step.details().get("reason"))).findFirst().orElseThrow();
        assertTrue(untreeify.index() > tree.index());
        int bucketIndex = (int) untreeify.details().get("bucketIndex");
        var before = checkpoints.reversed().stream().filter(step -> step.index() < untreeify.index())
                .findFirst().orElseThrow().snapshot();
        var after = checkpoints.stream().filter(step -> step.index() > untreeify.index())
                .findFirst().orElseThrow().snapshot();
        var smallTree = before.buckets().stream().filter(bucket -> bucket.index() == bucketIndex).findFirst().orElseThrow();
        var list = after.buckets().stream().filter(bucket -> bucket.index() == bucketIndex).findFirst().orElseThrow();
        assertEquals("TREE", smallTree.kind());
        assertEquals(3, smallTree.nodes().size());
        var root = smallTree.nodes().stream().filter(node -> smallTree.rootId().equals(node.objectId()))
                .findFirst().orElseThrow();
        assertNotNull(root.left());
        assertNotNull(root.right());
        assertEquals("LIST", list.kind());
        assertEquals(2, list.nodes().size());
        assertEquals(list.nodes().getFirst().objectId(), list.headId());
        assertEquals(list.nodes().getLast().objectId(), list.nodes().getFirst().next());
        assertNull(list.nodes().getLast().next());
        assertTrue(trace.result().found());
        assertEquals(0, trace.committed().size());
        assertTrue(trace.committed().buckets().isEmpty());
    }

    private static boolean hasBucket(Step<HashMapSnapshot> step, String kind) {
        return step.snapshot().buckets().stream().anyMatch(bucket -> bucket.kind().equals(kind));
    }
}
