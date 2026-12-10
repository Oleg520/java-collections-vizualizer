package dev.collectionsviz.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class LinkedListApiTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Test void switchAndRestoreUsesSameSessionAndPreservesRevision() throws Exception {
        var response = mvc.perform(post("/api/v1/sessions?snapshotVersion=2").contentType("application/json")
                .content("{\"collection\":\"HASH_MAP\"}")).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        var id = json.readTree(response).get("id").asText();
        var path = "/api/v1/sessions/" + id;
        mvc.perform(post(path + "/reset?snapshotVersion=2").contentType("application/json")
                .content("{\"expectedRevision\":0,\"collection\":\"LINKED_LIST\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id)).andExpect(jsonPath("$.revision").value(1));
        mvc.perform(post(path + "/commands?encoding=compact&snapshotVersion=1").contentType("application/json")
                .content("{\"expectedRevision\":1,\"operation\":{\"type\":\"ADD_FIRST\",\"element\":{\"type\":\"NULL\"}}}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.encoding").value("linked-frames-v1"));
        mvc.perform(get(path + "?snapshotVersion=1")).andExpect(status().isOk())
                .andExpect(jsonPath("$.revision").value(2)).andExpect(jsonPath("$.state.nodes[0].element.type").value("NULL"));
        mvc.perform(post(path + "/commands?encoding=compact&snapshotVersion=1").contentType("application/json")
                .content("{\"expectedRevision\":1,\"operation\":{\"type\":\"CLEAR\"}}"))
                .andExpect(status().isConflict());
        mvc.perform(post(path + "/reset?snapshotVersion=2").contentType("application/json")
                .content("{\"expectedRevision\":2,\"collection\":\"ARRAY_LIST\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id)).andExpect(jsonPath("$.revision").value(3))
                .andExpect(jsonPath("$.state.size").value(0));
    }
}
