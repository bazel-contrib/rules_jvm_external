package com.github.bazelbuild.rules_jvm_external.maven;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import com.github.bazelbuild.rules_jvm_external.maven.MavenSigning.SigningMetadata;
import com.sun.net.httpserver.HttpServer;
import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiFunction;
import org.junit.Test;

public class MavenPublisherTest {

  @Test
  public void testPublishLocal() throws Exception {
    File pom = File.createTempFile("pom", ".xml");
    File jar = File.createTempFile("example-project", ".jar");
    final Path root = Paths.get(System.getenv("TEST_TMPDIR"));

    ExecutorService executor = Executors.newSingleThreadExecutor();
    MavenPublisher.run(
        "com.example:example:1.0.0",
        pom.getAbsolutePath(),
        jar.getAbsolutePath(),
        true,
        null,
        root.toUri().toString(),
        null,
        SigningMetadata.noSigner(),
        executor);
    executor.shutdown();

    Path repoRoot = root.resolve("repository/com/example/example/1.0.0");
    assertTrue(Files.exists(repoRoot.resolve("example-1.0.0.pom")));
    assertTrue(Files.exists(repoRoot.resolve("example-1.0.0.pom.md5")));
    assertTrue(Files.exists(repoRoot.resolve("example-1.0.0.pom.sha1")));
    assertTrue(Files.exists(repoRoot.resolve("example-1.0.0.jar")));
    assertTrue(Files.exists(repoRoot.resolve("example-1.0.0.jar.md5")));
    assertTrue(Files.exists(repoRoot.resolve("example-1.0.0.jar.sha1")));
  }

  @Test
  public void testPublishLocalWithoutClassifier() throws Exception {
    File pom = File.createTempFile("pom", ".xml");
    File jar = File.createTempFile("example-project", ".jar");
    File module = File.createTempFile("example-project", ".module");
    final Path root = Files.createTempDirectory(Paths.get(System.getenv("TEST_TMPDIR")), "repo");

    ExecutorService executor = Executors.newSingleThreadExecutor();
    MavenPublisher.run(
        "com.example:example:1.0.0",
        pom.getAbsolutePath(),
        jar.getAbsolutePath(),
        false,
        "=" + module.getAbsolutePath(),
        root.toUri().toString(),
        null,
        SigningMetadata.noSigner(),
        executor);
    executor.shutdown();

    Path repoRoot = root.resolve("com/example/example/1.0.0");
    assertTrue(Files.exists(repoRoot.resolve("example-1.0.0.module")));
    assertTrue(Files.exists(repoRoot.resolve("example-1.0.0.module.sha1")));
  }

  @Test
  public void testPublishLocalPomOnly() throws Exception {
    File pom = File.createTempFile("pom", ".xml");
    final Path root = Paths.get(System.getenv("TEST_TMPDIR"));

    ExecutorService executor = Executors.newSingleThreadExecutor();
    MavenPublisher.run(
        "com.example:example-bom:1.0.0",
        pom.getAbsolutePath(),
        "",
        true,
        null,
        root.toUri().toString(),
        null,
        SigningMetadata.noSigner(),
        executor);
    executor.shutdown();

    Path repoRoot = root.resolve("com/example/example-bom/1.0.0");
    assertTrue(Files.exists(repoRoot.resolve("example-bom-1.0.0.pom")));
    assertTrue(Files.exists(repoRoot.resolve("example-bom-1.0.0.pom.md5")));
    assertTrue(Files.exists(repoRoot.resolve("example-bom-1.0.0.pom.sha1")));
  }

  @Test
  public void testPublishLocalPreservesCompoundArchiveExtensions() throws Exception {
    File pom = File.createTempFile("pom", ".xml");
    File tarGz = File.createTempFile("example-project", ".tar.gz");
    File tarBz2 = File.createTempFile("example-project-sources", ".tar.bz2");
    File tarXz = File.createTempFile("example-project-docs", ".tar.xz");
    final Path root = Files.createTempDirectory(Paths.get(System.getenv("TEST_TMPDIR")), "repo");

    ExecutorService executor = Executors.newSingleThreadExecutor();
    MavenPublisher.run(
        "com.example:example-archives:1.0.0",
        pom.getAbsolutePath(),
        tarGz.getAbsolutePath(),
        true,
        "sources=" + tarBz2.getAbsolutePath() + ",docs=" + tarXz.getAbsolutePath(),
        root.toUri().toString(),
        null,
        SigningMetadata.noSigner(),
        executor);
    executor.shutdown();

    Path repoRoot = root.resolve("com/example/example-archives/1.0.0");
    assertTrue(Files.exists(repoRoot.resolve("example-archives-1.0.0.tar.gz")));
    assertTrue(Files.exists(repoRoot.resolve("example-archives-1.0.0-sources.tar.bz2")));
    assertTrue(Files.exists(repoRoot.resolve("example-archives-1.0.0-docs.tar.xz")));
    assertFalse(Files.exists(repoRoot.resolve("example-archives-1.0.0.gz")));
    assertFalse(Files.exists(repoRoot.resolve("example-archives-1.0.0-sources.bz2")));
    assertFalse(Files.exists(repoRoot.resolve("example-archives-1.0.0-docs.xz")));
  }

  @Test
  public void testPublishHttp() throws Exception {
    final Path root = Paths.get(System.getenv("TEST_TMPDIR"));
    HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
    server.createContext(
        "/",
        ex -> {
          String method = ex.getRequestMethod();
          Path target = root.resolve("." + ex.getRequestURI().getPath()).normalize();

          if ("PUT".equals(method)) {
            Files.createDirectories(target.getParent());
            try (InputStream in = ex.getRequestBody();
                OutputStream out = Files.newOutputStream(target)) {
              in.transferTo(out);
            }
            ex.sendResponseHeaders(201, 0);
          } else if ("GET".equals(method) && Files.exists(target)) {
            byte[] data = Files.readAllBytes(target);
            ex.sendResponseHeaders(200, data.length);
            try (OutputStream out = ex.getResponseBody()) {
              out.write(data);
            }
          } else {
            ex.sendResponseHeaders(404, -1);
          }
          ex.close();
        });
    server.start();

    File pom = File.createTempFile("pom", ".xml");
    File jar = File.createTempFile("example-project", ".jar");

    File testJar = File.createTempFile("example-project-test", ".jar");
    File docsJar = File.createTempFile("example-project-docs", ".jar");

    ExecutorService executor = Executors.newSingleThreadExecutor();
    MavenPublisher.run(
        "com.example:example:1.0.0",
        pom.getAbsolutePath(),
        jar.getAbsolutePath(),
        true,
        "test=" + testJar.getAbsolutePath() + ",javadoc=" + docsJar.getAbsolutePath(),
        "http://localhost:" + server.getAddress().getPort() + "/repository",
        null,
        SigningMetadata.noSigner(),
        executor);
    executor.shutdown();
    server.stop(0);

    Path repoRoot = root.resolve("repository/com/example/example/1.0.0");
    assertTrue(Files.exists(repoRoot.resolve("example-1.0.0.pom")));
    assertTrue(Files.exists(repoRoot.resolve("example-1.0.0.pom.md5")));
    assertTrue(Files.exists(repoRoot.resolve("example-1.0.0.pom.sha1")));
    assertTrue(Files.exists(repoRoot.resolve("example-1.0.0.jar")));
    assertTrue(Files.exists(repoRoot.resolve("example-1.0.0.jar.md5")));
    assertTrue(Files.exists(repoRoot.resolve("example-1.0.0.jar.sha1")));
  }

  private static final String POM_PATH = "/repository/com/example/example/1.0.0/example-1.0.0.pom";

  @Test
  public void testPublishHttpRetriesServerErrors() throws Exception {
    Map<String, AtomicInteger> puts = new ConcurrentHashMap<>();
    // Every file fails once, as a proxy in front of the repository might.
    publishPomOnly(puts, false, (path, attempt) -> attempt == 1 ? 503 : 201);

    assertEquals(2, puts.get(POM_PATH).get());
  }

  @Test
  public void testPublishHttpDoesNotRetryClientErrors() throws Exception {
    Map<String, AtomicInteger> puts = new ConcurrentHashMap<>();
    try {
      publishPomOnly(puts, false, (path, attempt) -> 403);
      fail("Expected the upload to fail");
    } catch (ExecutionException expected) {
      assertTrue(expected.getMessage(), expected.getMessage().contains("(403)"));
    }

    assertEquals(1, puts.get(POM_PATH).get());
  }

  @Test
  public void testPublishHttpDoesNotRetryMavenMetadata() throws Exception {
    Map<String, AtomicInteger> puts = new ConcurrentHashMap<>();
    try {
      publishPomOnly(
          puts, true, (path, attempt) -> path.endsWith("/maven-metadata.xml") ? 503 : 201);
      fail("Expected the maven-metadata.xml upload to fail");
    } catch (ExecutionException expected) {
      assertTrue(expected.getMessage(), expected.getMessage().contains("(503)"));
    }

    assertEquals(1, puts.get("/repository/com/example/example/maven-metadata.xml").get());
  }

  /**
   * Publishes a POM to a server that answers each PUT with {@code status.apply(path, attempt)},
   * counting the PUTs to each path in {@code puts}.
   */
  private static void publishPomOnly(
      Map<String, AtomicInteger> puts,
      boolean publishMavenMetadata,
      BiFunction<String, Integer, Integer> status)
      throws Exception {
    HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
    server.createContext(
        "/",
        ex -> {
          String path = ex.getRequestURI().getPath();
          ex.getRequestBody().readAllBytes();
          if ("PUT".equals(ex.getRequestMethod())) {
            int attempt = puts.computeIfAbsent(path, p -> new AtomicInteger()).incrementAndGet();
            ex.sendResponseHeaders(status.apply(path, attempt), -1);
          } else {
            ex.sendResponseHeaders(404, -1);
          }
          ex.close();
        });
    server.start();

    File pom = File.createTempFile("pom", ".xml");
    ExecutorService executor = Executors.newSingleThreadExecutor();
    try {
      MavenPublisher.run(
          "com.example:example:1.0.0",
          pom.getAbsolutePath(),
          "",
          publishMavenMetadata,
          null,
          "http://localhost:" + server.getAddress().getPort() + "/repository",
          null,
          SigningMetadata.noSigner(),
          executor);
    } finally {
      executor.shutdown();
      server.stop(0);
    }
  }
}
