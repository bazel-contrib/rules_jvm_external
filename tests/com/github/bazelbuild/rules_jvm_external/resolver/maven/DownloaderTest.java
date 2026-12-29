// Copyright 2024 The Bazel Authors. All rights reserved.
//
// Licensed under the Apache License, Version 2.0 (the "License");
// you may not use this file except in compliance with the License.
// You may obtain a copy of the License at
//
//    http://www.apache.org/licenses/LICENSE-2.0
//
// Unless required by applicable law or agreed to in writing, software
// distributed under the License is distributed on an "AS IS" BASIS,
// WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
// See the License for the specific language governing permissions and
// limitations under the License.

package com.github.bazelbuild.rules_jvm_external.resolver.maven;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.github.bazelbuild.rules_jvm_external.Coordinates;
import com.github.bazelbuild.rules_jvm_external.resolver.DependencyMetadata;
import com.github.bazelbuild.rules_jvm_external.resolver.MavenRepo;
import com.github.bazelbuild.rules_jvm_external.resolver.PathHandler;
import com.github.bazelbuild.rules_jvm_external.resolver.netrc.Netrc;
import com.github.bazelbuild.rules_jvm_external.resolver.remote.DownloadResult;
import com.github.bazelbuild.rules_jvm_external.resolver.remote.Downloader;
import com.github.bazelbuild.rules_jvm_external.resolver.remote.LocalMetadataService;
import com.github.bazelbuild.rules_jvm_external.resolver.remote.UriNotFoundException;
import com.github.bazelbuild.rules_jvm_external.resolver.ui.NullListener;
import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.Test;

public class DownloaderTest {
  @Test(expected = UriNotFoundException.class)
  public void missingTgzDoesNotFallBackToJar() throws IOException {
    Coordinates coords = new Coordinates("com.example:archive:tgz:1.0");
    Path repo = MavenRepo.create().add(coords.setExtension("jar")).getPath();

    new Downloader(
            Netrc.fromUserHome(),
            Files.createTempDirectory("local"),
            Set.of(repo.toUri()),
            new NullListener(),
            false,
            Map.of())
        .download(coords);
  }

  @Test
  public void downloaderHandleUndeclaredCharacterEntityInPOM() throws IOException {
    Coordinates coords = new Coordinates("com.example:characterentity:1.0");

    String pomContents =
        "<project>\n"
            + "  <modelVersion>4.0.0</modelVersion>\n"
            + "  <groupId>"
            + coords.getGroupId()
            + "</groupId>\n"
            + "  <artifactId>"
            + coords.getArtifactId()
            + "</artifactId>\n"
            + "  <packaging>pom</packaging>\n"
            + "  <version>"
            + coords.getVersion()
            + "</version>\n"
            + "  <developers>\n"
            + "    <developer>\n"
            + "      <name>First Las&oslash;t</name>\n"
            + "    </developer>\n"
            + "  </developers>\n"
            + "</project>\n";

    Path repo = MavenRepo.create().writePomFile(coords, pomContents).getPath();
    Path localRepo = Files.createTempDirectory("local");

    DownloadResult downloadResult =
        new Downloader(
                Netrc.fromUserHome(),
                localRepo,
                Set.of(repo.toUri()),
                new NullListener(),
                false,
                Map.of())
            .download(coords);

    assertTrue(downloadResult.getPath().isEmpty());
  }

  @Test
  public void cachingDownloadToleratesPreexistingDestination() throws IOException {
    // When the local cache is a directory that other workers (or the Gradle daemon) also write to,
    // a freshly-downloaded artifact's destination can already exist by the time we cache it. Since
    // artifacts are content-addressed, that is success, not a FileAlreadyExistsException failure.
    Coordinates coords = new Coordinates("com.example:already-cached:1.0");

    Path repo = MavenRepo.create().add(coords).getPath();
    Path localRepo = Files.createTempDirectory("local");

    // Simulate a concurrent writer having already materialized the destination.
    Path destination = localRepo.resolve(coords.toRepoPath());
    Files.createDirectories(destination.getParent());
    Files.createFile(destination);

    DownloadResult downloadResult =
        new Downloader(
                Netrc.fromUserHome(),
                localRepo,
                Set.of(repo.toUri()),
                new NullListener(),
                true,
                Map.of())
            .download(coords);

    assertNotNull(downloadResult);
    assertTrue(downloadResult.getPath().isPresent());
    assertTrue(Files.exists(destination));
  }

  @Test
  public void missingSourceJarReturnsNullRatherThanThrowing() throws IOException {
    // Some artifacts (for example, the empty
    // com.google.guava:listenablefuture:9999.0-empty-to-avoid-conflict-with-guava jar pulled in by
    // Guava) publish a main jar but no sources jar. Requesting the missing sources jar should
    // signal absence by returning null, not fail the whole resolution.
    Coordinates coords = new Coordinates("com.example:no-sources:1.0");

    Path repo = MavenRepo.create().add(coords).getPath();
    Path localRepo = Files.createTempDirectory("local");

    Coordinates sourceCoords = coords.setClassifier("sources").setExtension("jar");

    DownloadResult downloadResult =
        new Downloader(
                Netrc.fromUserHome(),
                localRepo,
                Set.of(repo.toUri()),
                new NullListener(),
                false,
                Map.of())
            .download(sourceCoords);

    assertNull(downloadResult);
  }

  @Test
  public void aarDownloadedOverHttpIsIndexedAsAnAar() throws IOException {
    Coordinates coords = new Coordinates("com.example:library:aar:1.0");
    Path repo = MavenRepo.create().add(coords).getPath();

    ByteArrayOutputStream classesJar = new ByteArrayOutputStream();
    try (ZipOutputStream jar = new ZipOutputStream(classesJar)) {
      jar.putNextEntry(new ZipEntry("com/example/library/Library.class"));
    }
    try (ZipOutputStream aar =
        new ZipOutputStream(Files.newOutputStream(repo.resolve(coords.toRepoPath())))) {
      aar.putNextEntry(new ZipEntry("classes.jar"));
      aar.write(classesJar.toByteArray());
    }

    HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
    server.createContext("/", new PathHandler(repo));
    server.start();
    try {
      Set<URI> repos = Set.of(URI.create("http://localhost:" + server.getAddress().getPort()));
      Downloader downloader =
          new Downloader(
              Netrc.fromUserHome(),
              Files.createTempDirectory("local"),
              repos,
              new NullListener(),
              false,
              Map.of());

      DependencyMetadata metadata = new LocalMetadataService(downloader).getMetadata(coords, repos);

      assertEquals(Set.of("com.example.library"), metadata.getPackages());
    } finally {
      server.stop(0);
    }
  }
}
