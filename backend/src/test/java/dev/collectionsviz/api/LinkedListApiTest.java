package dev.collectionsviz.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.json.JsonMapper;
import dev.collectionsviz.api.trace.linkedlist.CompactLinkedTrace;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static dev.collectionsviz.api.trace.CompactTraceDecoders.decode;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "visualizer.allow-full-trace=true")
@AutoConfigureMockMvc
class LinkedListApiTest {
    private static final String API = "/api/v1/sessions";
    private final JsonMapper json = new JsonMapper();

    @Autowired MockMvc mvc;

    @Test
    void fullAndCompactProduceIdenticalSnapshotsAndMetadata() throws Exception {
        var full = play("full");
        var wire = json.treeToValue(play("compact"), CompactLinkedTrace.class);
        assertEquals("linked-frames-v1", wire.encoding());
        assertEquals(1, wire.schemaVersion());
        var trace = full.path("trace");
        assertEquals(trace.path("before"), tree(decode(wire.trace().before(), wire)));
        assertEquals(trace.path("committed"), tree(decode(wire.trace().committed(), wire)));
        assertEquals(trace.path("result"), json.valueToTree(wire.trace().result()));
        assertEquals(trace.path("steps").size(), wire.trace().steps().size());
        for (var step : wire.trace().steps()) {
            var expected = trace.path("steps").get(step.index());
            assertEquals(expected.path("snapshot"), tree(decode(step.snapshot(), wire)));
            assertEquals(expected.path("event").asText(), step.event());
            assertEquals(expected.path("details"), json.valueToTree(step.details()));
        }
        assertTrue(wire.topologyPool().size() < wire.trace().steps().size());
    }

    @Test
    void switchesCollectionsInTheSameSlotAndRestoresCommittedState() throws Exception {
        String id = create("HASH_MAP");
        String path = API + "/" + id;
        mvc.perform(post(path + "/reset?snapshotVersion=2").contentType("application/json")
                .content("{\"expectedRevision\":0,\"collection\":\"LINKED_LIST\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.schemaVersion").value(1));
        mvc.perform(post(path + "/commands?snapshotVersion=1&encoding=compact").contentType("application/json")
                .content("{\"expectedRevision\":1,\"operation\":{\"type\":\"REMOVE_FIRST\"}}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.reason").value("LINKED_EMPTY"));
        mvc.perform(post(path + "/commands?snapshotVersion=1&encoding=compact").contentType("application/json")
                .content("{\"expectedRevision\":1,\"operation\":{\"type\":\"ADD_LAST\",\"element\":{\"type\":\"NULL\"}}}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.revision").value(2));
        mvc.perform(get(path + "?snapshotVersion=1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.revision").value(2))
                .andExpect(jsonPath("$.state.nodes[0].element.type").value("NULL"));
        mvc.perform(post(path + "/reset?snapshotVersion=2").contentType("application/json")
                .content("{\"expectedRevision\":2,\"collection\":\"ARRAY_LIST\",\"initialCapacity\":5}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.revision").value(3)).andExpect(jsonPath("$.state.capacity").value(5));
    }

    private JsonNode tree(Object value) throws Exception {
        return json.readTree(json.writeValueAsBytes(value));
    }

    private JsonNode play(String encoding) throws Exception {
        String id = create("LINKED_LIST");
        return json.readTree(mvc.perform(post(API + "/" + id
                        + "/scenarios/search-and-duplicates?snapshotVersion=1&encoding=" + encoding)
                        .contentType("application/json").content("{\"expectedRevision\":0}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.revision").value(1))
                .andReturn().getResponse().getContentAsByteArray());
    }

    private String create(String collection) throws Exception {
        return json.readTree(mvc.perform(post(API + "?snapshotVersion=2").contentType("application/json")
                        .content("{\"collection\":\"" + collection + "\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsByteArray()).path("id").asText();
    }
}
