// JCV original code is GPL-2.0-only with the linking permission in
// licenses/JCV_LINKING_EXCEPTION.txt.

package dev.collectionsviz.api.web;

import dev.collectionsviz.api.dto.CreateRequest;
import dev.collectionsviz.core.collections.hashmap.HashMapSnapshot;
import dev.collectionsviz.core.collections.linkedlist.LinkedListSnapshot;
import dev.collectionsviz.api.dto.SnapshotProtocol;
import dev.collectionsviz.api.dto.ResetRequest;
import dev.collectionsviz.api.dto.CommandRequest;
import dev.collectionsviz.api.dto.ScenarioRequest;
import dev.collectionsviz.api.dto.SessionState;
import dev.collectionsviz.api.session.SessionStore;
import dev.collectionsviz.api.error.ApiException;
import dev.collectionsviz.api.trace.CompactTraceRegistry;
import dev.collectionsviz.api.scenario.ScenarioCatalog;
import dev.collectionsviz.core.protocol.CollectionType;

import java.util.*;

import jakarta.validation.Valid;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.info.BuildProperties;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class ApiController {
    private final SessionStore sessions;
    private final BuildProperties build;
    private final ScenarioCatalog scenarios;
    private final boolean allowFullTrace;

    public ApiController(SessionStore sessions, BuildProperties build, ScenarioCatalog scenarios,
                         @Value("${visualizer.allow-full-trace}") boolean allowFullTrace) {
        this.sessions = sessions;
        this.build = build;
        this.scenarios = scenarios;
        this.allowFullTrace = allowFullTrace;
    }

    private boolean compactEncoding(String encoding) {
        boolean compact = CompactTraceRegistry.requested(encoding);
        if (!compact && !allowFullTrace)
            throw new ApiException(403, "FULL_TRACE_DISABLED",
                    "Полный trace отключён. Используйте encoding=compact.");
        return compact;
    }

    @GetMapping("/health")
    public Map<String, String> health() {
        return Map.of("status", "UP", "version", build.getVersion(), "java", Runtime.version().feature() + "",
                "hashMapSnapshotVersion", Integer.toString(HashMapSnapshot.SCHEMA_VERSION),
                "linkedListSnapshotVersion", Integer.toString(LinkedListSnapshot.SCHEMA_VERSION));
    }

    @GetMapping("/scenarios")
    public List<ScenarioCatalog.Metadata> scenarios(@RequestParam(defaultValue = "HASH_MAP") CollectionType collection) {
        return scenarios.list(collection);
    }

    @PostMapping("/sessions")
    @ResponseStatus(org.springframework.http.HttpStatus.CREATED)
    public SessionState create(@RequestBody(required = false) CreateRequest request, HttpServletRequest httpRequest,
                               @RequestParam(defaultValue = SnapshotProtocol.DEFAULT_REQUEST_VERSION) int snapshotVersion) {
        SnapshotProtocol.require(snapshotVersion,
                (request == null || request.collection() == null ? CollectionType.HASH_MAP :
                        request.collection()).name());
        return sessions.create(request == null ? CollectionType.HASH_MAP : request.collection(),
                request == null ? null : request.initialCapacity(),
                (String) httpRequest.getAttribute(ApiLimitFilter.CLIENT_ATTRIBUTE));
    }

    @GetMapping("/sessions/{id}")
    public SessionState get(@PathVariable UUID id,
                            @RequestParam(defaultValue = SnapshotProtocol.DEFAULT_REQUEST_VERSION) int snapshotVersion) {
        return sessions.get(id, snapshotVersion);
    }

    @PostMapping("/sessions/{id}/reset")
    public SessionState reset(@PathVariable UUID id, @Valid @RequestBody ResetRequest request,
                              HttpServletRequest httpRequest,
                              @RequestParam(defaultValue = SnapshotProtocol.DEFAULT_REQUEST_VERSION) int snapshotVersion) {
        SnapshotProtocol.require(snapshotVersion, request.collection().name());
        return sessions.reset(id, request.expectedRevision(), request.collection(), request.initialCapacity(),
                (String) httpRequest.getAttribute(ApiLimitFilter.CLIENT_ATTRIBUTE), snapshotVersion);
    }

    @PostMapping("/sessions/{id}/commands")
    public Object command(@PathVariable UUID id, @Valid @RequestBody CommandRequest request,
                          @RequestParam(defaultValue = CompactTraceRegistry.FULL_ENCODING) String encoding,
                          @RequestParam(defaultValue = SnapshotProtocol.DEFAULT_REQUEST_VERSION) int snapshotVersion) {
        boolean compact = compactEncoding(encoding); // Validate before committing a command.
        var response = sessions.execute(id, request.expectedRevision(), request.operation(), snapshotVersion);
        return compact ? CompactTraceRegistry.STANDARD.encode(response) : response;
    }

    @PostMapping("/sessions/{id}/scenarios/{name}")
    public Object scenario(@PathVariable UUID id, @PathVariable String name,
                           @Valid @RequestBody ScenarioRequest request,
                           @RequestParam(defaultValue = CompactTraceRegistry.FULL_ENCODING) String encoding,
                           @RequestParam(defaultValue = SnapshotProtocol.DEFAULT_REQUEST_VERSION) int snapshotVersion) {
        boolean compact = compactEncoding(encoding);
        var response = sessions.scenario(id, request.expectedRevision(), name, snapshotVersion);
        return compact ? CompactTraceRegistry.STANDARD.encode(response) : response;
    }
}
