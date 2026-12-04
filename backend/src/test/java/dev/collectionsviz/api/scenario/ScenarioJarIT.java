package dev.collectionsviz.api.scenario;

import com.fasterxml.jackson.databind.json.JsonMapper;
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
    void releaseJarDiscoversBuiltInsAndCannotListOrRunLocalScenarios() throws Exception {
        var jar = Path.of(System.getProperty("scenario.jar"));
        List<String> yamlPaths;
        try (var zip = new ZipFile(jar.toFile())) {
            yamlPaths = zip.stream().map(entry -> entry.getName())
                    .filter(name -> name.matches("BOOT-INF/classes/scenarios/(hashmap|arraylist)/[^/]+\\.ya?ml"))
                    .toList();
            assertTrue(zip.stream().noneMatch(entry -> entry.getName().contains("local-scenarios")
                    || entry.getName().matches(".*/local-split-(6-7|2-7)\\.ya?ml")));
        }

        var log = temporary.resolve("jar.log");
        var java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        var process = new ProcessBuilder(java, "-jar", jar.toString(), "--server.address=127.0.0.1",
                "--server.port=0", "--management.server.port=-1", "--spring.profiles.active=local-scenarios")
                .redirectErrorStream(true).redirectOutput(log.toFile()).start();
        try (var client = HttpClient.newHttpClient()) {
            var base = "http://127.0.0.1:" + awaitPort(process, log) + "/api/v1";
            var json = new JsonMapper();
            for (var collection : new String[]{"HASH_MAP", "ARRAY_LIST"}) {
                var response = send(client, base + "/scenarios?collection=" + collection, null);
                assertEquals(200, response.statusCode());
                var items = json.readTree(response.body());
                var group = collection.equals("HASH_MAP") ? "hashmap" : "arraylist";
                var expectedIds = yamlPaths.stream()
                        .filter(path -> path.startsWith("BOOT-INF/classes/scenarios/" + group + "/"))
                        .map(path -> path.substring(path.lastIndexOf('/') + 1, path.lastIndexOf('.')))
                        .sorted().toList();
                var actualIds = new java.util.ArrayList<String>();
                for (var item : items) actualIds.add(item.path("id").asText());
                actualIds.sort(String::compareTo);
                assertFalse(expectedIds.isEmpty());
                assertEquals(expectedIds, actualIds);
                for (var item : items) {
                    assertEquals(item.path("ru").path("title"), item.path("title"));
                    assertFalse(item.path("en").path("title").asText().isBlank());
                }
            }

            var create = send(client, base + "/sessions?snapshotVersion=2", "{}");
            assertEquals(201, create.statusCode());
            var session = base + "/sessions/" + json.readTree(create.body()).get("id").asText();
            for (var id : new String[]{"local-split-6-7", "local-split-2-7"}) {
                var hidden = send(client, scenario(session, id), "{\"expectedRevision\":0}");
                assertEquals(400, hidden.statusCode());
                assertEquals("UNKNOWN_SCENARIO", json.readTree(hidden.body()).path("reason").asText());
            }
            var builtIn = send(client, scenario(session, "insert"), "{\"expectedRevision\":0}");
            assertEquals(200, builtIn.statusCode());
            assertEquals(1, json.readTree(builtIn.body()).path("revision").asInt());
        } finally {
            process.destroy();
            if (!process.waitFor(5, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                process.waitFor(5, TimeUnit.SECONDS);
            }
        }
    }

    private static String scenario(String session, String id) {
        return session + "/scenarios/" + id + "?encoding=compact&snapshotVersion=2";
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
