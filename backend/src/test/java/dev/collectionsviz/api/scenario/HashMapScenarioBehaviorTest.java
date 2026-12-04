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
        assertTrue(checkpoints.stream().anyMatch(step -> step.index() > tree.index() && hasBucket(step, "LIST")));
        assertTrue(steps.stream().anyMatch(step -> step.event().equals("UNTREEIFIED")
                && "REMOVAL_SHAPE".equals(step.details().get("reason"))));
        assertTrue(trace.result().found());
        assertEquals(0, trace.committed().size());
        assertTrue(trace.committed().buckets().isEmpty());
    }

    private static boolean hasBucket(Step<HashMapSnapshot> step, String kind) {
        return step.snapshot().buckets().stream().anyMatch(bucket -> bucket.kind().equals(kind));
    }
}
