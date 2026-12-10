package dev.collectionsviz.api.scenario;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.json.JsonMapper;
import dev.collectionsviz.api.trace.arraylist.CompactArrayTrace;
import dev.collectionsviz.api.trace.hashmap.CompactTrace;
import dev.collectionsviz.api.trace.linkedlist.CompactLinkedTrace;
import dev.collectionsviz.core.collections.arraylist.ArrayListSnapshot;
import dev.collectionsviz.core.collections.hashmap.HashMapSnapshot;
import dev.collectionsviz.core.collections.linkedlist.LinkedListSnapshot;
import dev.collectionsviz.core.protocol.CollectionType;
import dev.collectionsviz.core.protocol.Snapshot;
import dev.collectionsviz.core.protocol.Trace;
import dev.collectionsviz.core.protocol.command.Operation;
import dev.collectionsviz.core.protocol.command.OperationType;
import dev.collectionsviz.core.protocol.command.Result;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Stream;

import static dev.collectionsviz.api.trace.CompactTraceDecoders.decode;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// One session per definition. Give the contract its own budget for a full 64-file catalog.
@SpringBootTest(properties = {
        "visualizer.max-sessions-per-client=128",
        "visualizer.limits.session-creations=128"
})
@AutoConfigureMockMvc
class PublicScenarioApiTest {
    private static final String API = "/api/v1";

    record PublicCase(ScenarioCatalog.Entry entry) {
        @Override
        public String toString() {
            return entry.definition().collection() + "/" + entry.definition().id();
        }
    }

    @Autowired
    MockMvc mvc;

    private final JsonMapper json = new JsonMapper();

    static Stream<PublicCase> publicCases() throws IOException {
        return PublicScenarioSources.entries().stream().map(PublicCase::new);
    }

    @ParameterizedTest
    @EnumSource(CollectionType.class)
    void listsExactlyTheSourceDefinitionsInDisplayOrder(CollectionType collection) throws Exception {
        var expected = PublicScenarioSources.entries().stream().filter(entry -> entry.definition().collection() == collection)
                .map(ScenarioCatalog.Entry::metadata).toList();
        assertFalse(expected.isEmpty());
        var listed = mvc.perform(get(API + "/scenarios").param("collection", collection.name()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        var rows = json.readTree(listed);
        assertEquals(expected.size(), rows.size());
        for (int i = 0; i < expected.size(); i++) {
            var metadata = expected.get(i);
            var row = rows.get(i);
            assertEquals(metadata.id(), row.path("id").asText());
            assertEquals(json.valueToTree(metadata.ru()), row.path("ru"));
            assertEquals(json.valueToTree(metadata.en()), row.path("en"));
            assertEquals(metadata.ru().title(), row.path("title").asText());
            assertEquals(metadata.ru().description(), row.path("description").asText());
        }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("publicCases")
    void runsOneRevisionAndDecodesToTheSessionState(PublicCase test) throws Exception {
        var definition = test.entry().definition();
        boolean map = definition.collection() == CollectionType.HASH_MAP;
        boolean linked = definition.collection() == CollectionType.LINKED_LIST;
        int version = version(definition.collection());
        Integer sessionCapacity = linked ? null : map ? (Objects.equals(definition.initialCapacity(), 32) ? 64 : 32)
                : (Objects.equals(definition.initialCapacity(), 5) ? 7 : 5);
        var create = json.createObjectNode().put("collection", definition.collection().name());
        if (sessionCapacity != null) create.put("initialCapacity", sessionCapacity);
        var created = mvc.perform(post(API + "/sessions").param("snapshotVersion", Integer.toString(version)).contentType("application/json")
                        .content(create.toString()))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsByteArray();
        String id = json.readTree(created).path("id").asText();
        String path = API + "/sessions/" + id;
        String seed = map ? "{\"type\":\"PUT\",\"key\":{\"type\":\"STRING\",\"value\":\"seed\"},\"value\":\"seed\"}"
                : "{\"type\":\"ADD\",\"element\":{\"type\":\"STRING\",\"value\":\"seed\"}}";
        command(path, 0, seed, 1, definition.collection());
        var before = state(path, definition.collection());
        assertEquals(1, before.at("/state/size").asInt());

        var url = path + "/scenarios/" + definition.id();
        byte[] body = mvc.perform(post(url).param("snapshotVersion", Integer.toString(version)).param("encoding", "compact")
                        .contentType("application/json").content("{\"expectedRevision\":1}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.sessionId").value(id))
                .andExpect(jsonPath("$.revision").value(2))
                .andExpect(jsonPath("$.encoding").value(map ? "node-table-v2" : linked ? "linked-nodes-v1" : "array-frames-v1"))
                .andReturn().getResponse().getContentAsByteArray();
        var committed = state(path, definition.collection());
        assertEquals(2, committed.path("revision").asInt());

        var operations = new ArrayList<Operation>();
        operations.add(new Operation(OperationType.RESET, null, null));
        operations.addAll(definition.operations());
        Snapshot reset;
        if (map) {
            var wire = json.readValue(body, CompactTrace.class);
            reset = checkTrace(wire.trace(), frame -> decode(frame, wire.nodePool()), operations, before, committed, test);
            var mapReset = assertInstanceOf(HashMapSnapshot.class, reset);
            assertEquals(0, mapReset.capacity());
            assertEquals(Objects.requireNonNullElse(definition.initialCapacity(), 0), mapReset.threshold());
        } else if (!linked) {
            var wire = json.readValue(body, CompactArrayTrace.class);
            reset = checkTrace(wire.trace(), frame -> decode(frame, wire), operations, before, committed, test);
            var arrayReset = assertInstanceOf(ArrayListSnapshot.class, reset);
            assertEquals(Objects.requireNonNullElse(definition.initialCapacity(), 0), arrayReset.capacity());
            assertEquals(definition.initialCapacity() == null ? "DEFAULT_EMPTY"
                    : definition.initialCapacity() == 0 ? "EXPLICIT_EMPTY" : "ALLOCATED", arrayReset.emptyMode());
        } else {
            var wire = json.readValue(body, CompactLinkedTrace.class);
            reset = checkTrace(wire.trace(), frame -> dev.collectionsviz.api.trace.CompactTraceDecoders.decode(
                    wire.framePool().get(frame), wire.nodePool()), operations, before, committed, test);
            assertInstanceOf(LinkedListSnapshot.class, reset);
        }

        mvc.perform(post(url).param("snapshotVersion", Integer.toString(version)).param("encoding", "compact").contentType("application/json")
                        .content("{\"expectedRevision\":1}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("REVISION_CONFLICT"));
        assertEquals(committed, state(path, definition.collection()));
        command(path, 2, "{\"type\":\"RESET\"}", 3, definition.collection());
        var userReset = state(path, definition.collection()).path("state");
        assertEquals(0, userReset.path("size").asInt());
        if (linked) assertEquals(128, userReset.path("capacity").asInt());
        else assertEquals(sessionCapacity, userReset.path(map ? "threshold" : "capacity").asInt());
    }

    private <F> Snapshot checkTrace(Trace<F> trace, Function<F, Snapshot> decodeFrame, List<Operation> operations,
                                    JsonNode before, JsonNode committed, PublicCase test) throws IOException {
        assertEquals(test.entry().definition().collection().name(), trace.collection());
        assertEquals(new Operation(OperationType.SCENARIO, null, test.entry().definition().id()), trace.operation());
        var finalFrame = decodeFrame.apply(trace.committed());
        assertEquals(json.treeToValue(before.path("state"), finalFrame.getClass()), decodeFrame.apply(trace.before()));
        assertEquals(json.treeToValue(committed.path("state"), finalFrame.getClass()), finalFrame);
        int command = 0;
        Snapshot reset = null;
        for (int i = 0; i < trace.steps().size(); i++) {
            var step = trace.steps().get(i);
            assertEquals(i, step.index());
            assertTrue(command < operations.size(), "frame after final operation");
            assertEquals(operations.get(command), step.operation(), "operation at frame " + i);
            var snapshot = decodeFrame.apply(step.snapshot());
            boolean complete = step.event().equals("OPERATION_COMPLETED");
            assertEquals(complete ? "COMMITTED" : "WORKING", snapshot.phase(), "phase at frame " + i);
            if (complete) {
                if (command == 0) reset = snapshot;
                command++;
            }
        }
        assertEquals(operations.size(), command);
        var last = trace.steps().getLast();
        assertEquals(finalFrame, decodeFrame.apply(last.snapshot()));
        assertNotNull(trace.result());
        if (finalFrame instanceof ArrayListSnapshot || finalFrame instanceof LinkedListSnapshot) {
            assertEquals(trace.result(), json.convertValue(last.details().get("result"), Result.class));
        } else {
            assertHashMapResult(trace, last.operation());
        }
        assertNotNull(reset);
        assertEquals(0, reset.size());
        return reset;
    }

    private static void assertHashMapResult(Trace<?> trace, Operation operation) {
        var result = trace.result();
        switch (operation.type()) {
            case PUT -> assertEquals(operation.value(), result.value());
            case GET, REMOVE -> {
                boolean get = operation.type() == OperationType.GET;
                var event = get ? "LOOKUP_RESULT" : "REMOVE_RESULT";
                var details = trace.steps().reversed().stream()
                        .takeWhile(step -> !step.event().equals("OPERATION_STARTED"))
                        .filter(step -> step.event().equals(event))
                        .findFirst().orElseThrow().details();
                assertEquals(details.get("found"), result.found());
                assertEquals(details.get(get ? "value" : "previousValue"), get ? result.value() : result.previousValue());
            }
            case CLEAR, RESET -> assertEquals(new Result(false, null, null), result);
            default -> fail("Unsupported HashMap operation in trace: " + operation.type());
        }
    }

    private JsonNode state(String path, CollectionType collection) throws Exception {
        return json.readTree(mvc.perform(get(path).param("snapshotVersion", Integer.toString(version(collection))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray());
    }

    private void command(String path, int expected, String operation, int revision, CollectionType collection) throws Exception {
        mvc.perform(post(path + "/commands").param("snapshotVersion", Integer.toString(version(collection))).param("encoding", "compact")
                        .contentType("application/json")
                        .content("{\"expectedRevision\":" + expected + ",\"operation\":" + operation + "}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.revision").value(revision));
    }
    private static int version(CollectionType collection) { return switch (collection) { case HASH_MAP -> 2; case ARRAY_LIST -> 1; case LINKED_LIST -> 3; }; }
}
