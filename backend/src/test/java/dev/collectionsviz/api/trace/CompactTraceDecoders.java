package dev.collectionsviz.api.trace;

import dev.collectionsviz.api.trace.arraylist.CompactArrayTrace;
import dev.collectionsviz.api.trace.hashmap.CompactTrace;
import dev.collectionsviz.core.collections.arraylist.ArrayListSnapshot;
import dev.collectionsviz.core.collections.arraylist.Buffer;
import dev.collectionsviz.core.collections.hashmap.Bucket;
import dev.collectionsviz.core.collections.hashmap.HashMapSnapshot;
import dev.collectionsviz.core.collections.hashmap.NodeView;

import dev.collectionsviz.api.trace.linkedlist.CompactLinkedTrace;
import dev.collectionsviz.core.collections.linkedlist.LinkedListSnapshot;

import java.util.List;

public final class CompactTraceDecoders {
    private CompactTraceDecoders() {
    }

    public static HashMapSnapshot decode(CompactTrace.Frame frame, List<NodeView> pool) {
        return new HashMapSnapshot(frame.phase(), frame.size(), frame.capacity(), frame.threshold(), frame.loadFactor(),
                frame.pendingCapacity(), decodeBuckets(frame.buckets(), pool),
                decodeBuckets(frame.pendingBuckets(), pool));
    }

    private static List<Bucket> decodeBuckets(List<CompactTrace.BucketRefs> buckets, List<NodeView> pool) {
        return buckets.stream().map(b -> new Bucket(b.index(), b.kind(), b.headId(), b.rootId(),
                b.nodeRefs().stream().map(pool::get).toList())).toList();
    }

    private static Buffer decodeBuffer(int ref, CompactArrayTrace trace) {
        var b = trace.bufferPool().get(ref);
        return new Buffer(b.id(), b.capacity(),
                b.cellRefs().stream().map(i -> i == null ? null : trace.cellPool().get(i)).toList());
    }

    public static ArrayListSnapshot decode(CompactArrayTrace.Frame f, CompactArrayTrace t) {
        return new ArrayListSnapshot(f.collection(), f.phase(), f.size(), f.capacity(), f.emptyMode(),
                f.initialCapacity(), decodeBuffer(f.bufferRef(), t),
                f.pendingBufferRef() == null ? null : decodeBuffer(f.pendingBufferRef(), t));
    }

    public static LinkedListSnapshot decode(CompactLinkedTrace.Frame frame, CompactLinkedTrace trace) {
        var topology = trace.topologyPool().get(frame.topologyRef());
        return new LinkedListSnapshot(frame.collection(), frame.phase(), topology.size(), topology.first(),
                topology.last(), topology.nodeRefs().stream().map(trace.nodePool()::get).toList());
    }
}
