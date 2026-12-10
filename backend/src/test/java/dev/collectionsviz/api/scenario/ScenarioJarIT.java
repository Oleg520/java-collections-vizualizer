package dev.collectionsviz.api.scenario;

import com.fasterxml.jackson.databind.json.JsonMapper;
import dev.collectionsviz.core.protocol.CollectionType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import java.util.zip.ZipFile;

import static org.junit.jupiter.api.Assertions.*;

class ScenarioJarIT {
    @TempDir
    Path temporary;

    @Test
    void releaseJarIncludesTheSourceDefinitionsAndRunsBothCollections() throws Exception {
        var jar = Path.of(System.getProperty("scenario.jar"));
        var sourcePaths = PublicScenarioSources.files().stream().map(PublicScenarioSources.RESOURCES::relativize)
                .map(path -> "BOOT-INF/classes/" + path.toString().replace(java.io.File.separatorChar, '/'))
                .sorted().toList();
        assertFalse(sourcePaths.isEmpty());
        try (var zip = new ZipFile(jar.toFile())) {
            var archivePaths = zip.stream().filter(entry -> !entry.isDirectory()).map(entry -> entry.getName())
                    .filter(name -> name.startsWith("BOOT-INF/classes/scenarios/")).sorted().toList();
            assertEquals(sourcePaths, archivePaths);
            assertTrue(zip.stream().noneMatch(entry -> entry.getName().contains("local-scenarios")
                    || entry.getName().matches(".*/local-split-(6-7|2-7)\\.ya?ml")));
            var tests = Path.of("src/test/resources");
            try (var paths = Files.walk(tests)) {
                for (var path : paths.filter(Files::isRegularFile).toList()) {
                    var name = tests.relativize(path).toString().replace(java.io.File.separatorChar, '/');
                    assertNull(zip.getEntry("BOOT-INF/classes/" + name), "test resource in artifact: " + name);
                }
            }
        }
        var entries = PublicScenarioSources.entries();
        var log = temporary.resolve("jar.log");
        var java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        var process = new ProcessBuilder(java, "-jar", jar.toString(), "--server.address=127.0.0.1",
                "--server.port=0", "--management.server.port=-1")
                .redirectErrorStream(true).redirectOutput(log.toFile()).start();
        try (var client = HttpClient.newHttpClient()) {
            var base = "http://127.0.0.1:" + awaitPort(process, log) + "/api/v1";
            var json = new JsonMapper();
            for (var collection : CollectionType.values()) {
                var response = send(client, base + "/scenarios?collection=" + collection, null);
                assertEquals(200, response.statusCode());
                var expected = entries.stream().filter(entry -> entry.definition().collection() == collection)
                        .map(ScenarioCatalog.Entry::metadata).toList();
                assertFalse(expected.isEmpty());
                assertEquals(json.valueToTree(expected), json.readTree(response.body()));

                var version = version(collection);
                var create = send(client, base + "/sessions?snapshotVersion=" + version,
                        json.createObjectNode().put("collection", collection.name()).toString());
                assertEquals(201, create.statusCode());
                var session = base + "/sessions/" + json.readTree(create.body()).get("id").asText();
                for (var id : List.of("_unknown", "local-split-6-7", "local-split-2-7")) {
                    var hidden = send(client, scenario(session, id, version), "{\"expectedRevision\":0}");
                    assertEquals(400, hidden.statusCode());
                    assertEquals("UNKNOWN_SCENARIO", json.readTree(hidden.body()).path("reason").asText());
                }

                var builtIn = send(client, scenario(session, expected.getFirst().id(), version), "{\"expectedRevision\":0}");
                assertEquals(200, builtIn.statusCode());
                assertEquals(1, json.readTree(builtIn.body()).path("revision").asInt());
            }
        } finally {
            process.destroy();
            if (!process.waitFor(5, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                process.waitFor(5, TimeUnit.SECONDS);
            }
        }
    }

    private static int version(CollectionType collection) {
        return switch (collection) {
            case HASH_MAP -> 2;
            case ARRAY_LIST -> 2;
            case LINKED_LIST -> 3;
        };
    }

    private static String scenario(String session, String id, int version) {
        return session + "/scenarios/" + id + "?encoding=compact&snapshotVersion=" + version;
    }

    private static HttpResponse<String> send(HttpClient client, String url, String body) throws Exception {
        var request = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(5));
        if (body != null) request.header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body));
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static String awaitPort(Process process, Path log) throws IOException, InterruptedException {
        var pattern = Pattern.compile("Tomcat started on port (\\d+)");
        long deadline = System.nanoTime() + Duration.ofSeconds(30).toNanos();
        while (process.isAlive() && System.nanoTime() < deadline) {
            var match = pattern.matcher(Files.readString(log));
            if (match.find()) return match.group(1);
            Thread.sleep(100);
        }
        throw new AssertionError("Packaged application did not start:\n" + Files.readString(log));
    }
}
