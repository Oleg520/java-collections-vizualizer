package dev.collectionsviz.api.scenario;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.json.JsonMapper;
import dev.collectionsviz.core.protocol.CollectionType;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.stream.StreamSupport;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local-scenarios")
class LocalScenarioApiTest {
    @Autowired
    MockMvc mvc;

    private final JsonMapper json = new JsonMapper();

    @ParameterizedTest
    @CsvSource({"6,89,RIGHT", "2,87,LEFT"})
    void runsTheFocusedSplitAsOneRevision(int low, int frames, String direction) throws Exception {
        var id = "local-split-" + low + "-7";
        int builtIns = ScenarioFixtures.CATALOG.list(CollectionType.HASH_MAP).size();
        var list = mvc.perform(get("/api/v1/scenarios")).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(builtIns + 2)).andReturn().getResponse();
        var catalog = json.readTree(list.getContentAsByteArray());
        var metadata = StreamSupport.stream(catalog.spliterator(), false)
                .filter(row -> row.path("id").asText().equals(id)).findFirst().orElseThrow();

        var created = mvc.perform(post("/api/v1/sessions?snapshotVersion=2").contentType("application/json")
                        .content("{\"initialCapacity\":32}")).andExpect(status().isCreated())
                .andReturn().getResponse();
        var uuid = json.readTree(created.getContentAsByteArray()).get("id").asText();
        var session = "/api/v1/sessions/" + uuid;
        var scenario = session + "/scenarios/" + id + "?encoding=compact&snapshotVersion=2";
        var result = mvc.perform(post(scenario).contentType("application/json").content("{\"expectedRevision\":0}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.sessionId").value(uuid))
                .andExpect(jsonPath("$.revision").value(1)).andExpect(jsonPath("$.encoding").value("node-table-v2"))
                .andExpect(jsonPath("$.trace.operation.value").value(id))
                .andExpect(jsonPath("$.trace.before.size").value(48))
                .andExpect(jsonPath("$.trace.before.capacity").value(64))
                .andExpect(jsonPath("$.trace.committed.size").value(49))
                .andExpect(jsonPath("$.trace.committed.capacity").value(128)).andReturn().getResponse();
        assertTrue(result.getContentAsByteArray().length < 280 * 1024);
        var steps = json.readTree(result.getContentAsByteArray()).path("trace").path("steps");
        assertEquals(frames, steps.size());
        for (int i = 0; i < frames; i++) assertEquals(i, steps.get(i).path("index").asInt());
        var focus = StreamSupport.stream(steps.spliterator(), false)
                .filter(step -> step.path("event").equals(metadata.path("focus").path("event"))
                        && step.path("details").path("context").equals(metadata.path("focus").path("context")))
                .findFirst().orElseThrow();
        assertEquals(direction, focus.path("details").path("direction").asText());
        assertTrue(StreamSupport.stream(steps.spliterator(), false).anyMatch(step -> isLowSplit(step, low)));

        mvc.perform(post(scenario).contentType("application/json").content("{\"expectedRevision\":0}"))
                .andExpect(status().isConflict());
        mvc.perform(get(session + "?snapshotVersion=2")).andExpect(jsonPath("$.revision").value(1))
                .andExpect(jsonPath("$.state.size").value(49));
        mvc.perform(post(session + "/commands?encoding=compact&snapshotVersion=2").contentType("application/json")
                        .content("{\"expectedRevision\":1,\"operation\":{\"type\":\"RESET\"}}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.revision").value(2))
                .andExpect(jsonPath("$.trace.committed.threshold").value(32));
    }

    private static boolean isLowSplit(JsonNode step, int count) {
        var details = step.path("details");
        return step.path("event").asText().equals("UNTREEIFIED")
                && details.path("partition").asText().equals("LOW")
                && details.path("count").asInt() == count;
    }
}
