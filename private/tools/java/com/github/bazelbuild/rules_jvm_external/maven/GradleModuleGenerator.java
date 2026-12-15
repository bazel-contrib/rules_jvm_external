// Licensed to the Software Freedom Conservancy (SFC) under one
// or more contributor license agreements.  See the NOTICE file
// distributed with this work for additional information
// regarding copyright ownership.  The SFC licenses this file
// to you under the Apache License, Version 2.0 (the
// "License"); you may not use this file except in compliance
// with the License.  You may obtain a copy of the License at
//
//   http://www.apache.org/licenses/LICENSE-2.0
//
// Unless required by applicable law or agreed to in writing,
// software distributed under the License is distributed on an
// "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
// KIND, either express or implied.  See the License for the
// specific language governing permissions and limitations
// under the License.

package com.github.bazelbuild.rules_jvm_external.maven;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Map;
import org.apache.maven.model.Dependency;
import org.apache.maven.model.Exclusion;
import org.apache.maven.model.Model;
import org.apache.maven.model.io.xpp3.MavenXpp3Reader;
import org.codehaus.plexus.util.xml.pull.XmlPullParserException;

/**
 * Writes Gradle module metadata as Gradle's {@code java-library} and {@code java-test-fixtures}
 * plugins publish it.
 *
 * <p>Gradle resolves {@code testFixtures(...)} through the {@code <artifactId>-test-fixtures}
 * capability, which a POM can't express. Each variant's dependencies come from a POM: {@code
 * compile} scope is the API, and {@code compile} plus {@code runtime} is the runtime.
 *
 * <p>Usage: {@code GradleModuleGenerator <coordinates> <pom> <jar> <sources or ""> <javadoc or "">
 * <test fixtures pom or ""> <test fixtures jar or ""> <output>}
 */
public class GradleModuleGenerator {

  /** Maven's standard dependency types whose extension or classifier differs from the type. */
  private static final Map<String, String[]> TYPES =
      Map.of(
          "test-jar", new String[] {"jar", "tests"},
          "ejb-client", new String[] {"jar", "client"},
          "java-source", new String[] {"jar", "sources"},
          "javadoc", new String[] {"jar", "javadoc"},
          "ejb", new String[] {"jar", ""},
          "maven-plugin", new String[] {"jar", ""});

  public static void main(String[] args) throws Exception {
    if (args.length != 8) {
      throw new IllegalArgumentException("Expected 8 arguments, got " + args.length);
    }
    Files.writeString(
        Path.of(args[7]),
        moduleJson(
            args[0],
            readPom(Path.of(args[1])),
            Path.of(args[2]),
            optionalPath(args[3]),
            optionalPath(args[4]),
            args[5].isEmpty() ? null : readPom(Path.of(args[5])),
            optionalPath(args[6])));
  }

  static String moduleJson(
      String coordinates,
      Model pom,
      Path jar,
      Path sources,
      Path javadoc,
      Model testFixturesPom,
      Path testFixturesJar)
      throws IOException {
    String[] parts = coordinates.split(":");
    if (parts.length != 3) {
      throw new IllegalArgumentException("Expected group:artifact:version, got " + coordinates);
    }
    String group = parts[0];
    String module = parts[1];
    String version = parts[2];
    String base = module + "-" + version;

    JsonObject mainJar = file(base + ".jar", jar);
    JsonArray variants = new JsonArray();
    variants.add(variant("apiElements", library("java-api"), dependencies(pom, false), mainJar));
    variants.add(
        variant("runtimeElements", library("java-runtime"), dependencies(pom, true), mainJar));
    if (javadoc != null) {
      variants.add(
          variant(
              "javadocElements",
              documentation("javadoc"),
              new JsonArray(),
              file(base + "-javadoc.jar", javadoc)));
    }
    if (sources != null) {
      variants.add(
          variant(
              "sourcesElements",
              documentation("sources"),
              new JsonArray(),
              file(base + "-sources.jar", sources)));
    }

    if (testFixturesPom != null) {
      // Test fixtures depend on the module they test, as Gradle's java-test-fixtures plugin adds.
      JsonObject main = dependency(group, module, version);
      JsonArray fixturesApi = dependencies(testFixturesPom, false);
      JsonArray fixturesRuntime = dependencies(testFixturesPom, true);
      for (JsonArray dependencies : new JsonArray[] {fixturesApi, fixturesRuntime}) {
        if (!dependencies.contains(main)) {
          dependencies.add(main);
        }
      }
      JsonObject fixturesJar = file(base + "-test-fixtures.jar", testFixturesJar);
      JsonObject fixturesApiVariant =
          variant("testFixturesApiElements", library("java-api"), fixturesApi, fixturesJar);
      JsonObject fixturesRuntimeVariant =
          variant(
              "testFixturesRuntimeElements", library("java-runtime"), fixturesRuntime, fixturesJar);
      JsonArray capabilities = testFixturesCapability(group, module, version);
      fixturesApiVariant.add("capabilities", capabilities);
      fixturesRuntimeVariant.add("capabilities", capabilities);
      variants.add(fixturesApiVariant);
      variants.add(fixturesRuntimeVariant);
    }

    JsonObject component = new JsonObject();
    component.addProperty("group", group);
    component.addProperty("module", module);
    component.addProperty("version", version);
    JsonObject root = new JsonObject();
    root.addProperty("formatVersion", "1.1"); // Must come first.
    root.add("component", component);
    root.add("variants", variants);
    return new GsonBuilder().setPrettyPrinting().create().toJson(root) + "\n";
  }

  private static JsonObject variant(
      String name, JsonObject attributes, JsonArray dependencies, JsonObject file) {
    JsonObject variant = new JsonObject();
    variant.addProperty("name", name);
    variant.add("attributes", attributes);
    if (!dependencies.isEmpty()) {
      variant.add("dependencies", dependencies);
    }
    JsonArray files = new JsonArray();
    files.add(file);
    variant.add("files", files);
    return variant;
  }

  private static JsonObject library(String usage) {
    JsonObject attributes = new JsonObject();
    attributes.addProperty("org.gradle.category", "library");
    attributes.addProperty("org.gradle.dependency.bundling", "external");
    attributes.addProperty("org.gradle.libraryelements", "jar");
    attributes.addProperty("org.gradle.usage", usage);
    return attributes;
  }

  private static JsonObject documentation(String docsType) {
    JsonObject attributes = new JsonObject();
    attributes.addProperty("org.gradle.category", "documentation");
    attributes.addProperty("org.gradle.dependency.bundling", "external");
    attributes.addProperty("org.gradle.docstype", docsType);
    attributes.addProperty("org.gradle.usage", "java-runtime");
    return attributes;
  }

  /** The POM's {@code compile} dependencies, plus its {@code runtime} ones if {@code runtime}. */
  static JsonArray dependencies(Model pom, boolean runtime) {
    JsonArray dependencies = new JsonArray();
    for (Dependency dep : pom.getDependencies()) {
      String scope = dep.getScope() == null ? "compile" : dep.getScope();
      if (dep.isOptional() || !(scope.equals("compile") || (runtime && scope.equals("runtime")))) {
        continue;
      }
      JsonObject entry = dependency(dep.getGroupId(), dep.getArtifactId(), dep.getVersion());
      if (!dep.getExclusions().isEmpty()) {
        JsonArray excludes = new JsonArray();
        for (Exclusion exclusion : dep.getExclusions()) {
          JsonObject exclude = new JsonObject();
          exclude.addProperty("group", exclusion.getGroupId());
          exclude.addProperty("module", exclusion.getArtifactId());
          excludes.add(exclude);
        }
        entry.add("excludes", excludes);
      }
      // Maven's standard types name an extension and a default classifier, e.g. test-jar is
      // jar with classifier tests.
      String[] type = TYPES.getOrDefault(dep.getType(), new String[] {dep.getType(), ""});
      String extension = type[0];
      String classifier =
          dep.getClassifier() == null || dep.getClassifier().isEmpty()
              ? type[1]
              : dep.getClassifier();
      if (classifier.equals("test-fixtures")) {
        // Another module's test fixtures, as Gradle publishes testFixtures(...).
        entry.add(
            "requestedCapabilities",
            testFixturesCapability(dep.getGroupId(), dep.getArtifactId(), null));
      } else if (!classifier.isEmpty() || !extension.equals("jar")) {
        // One artifact of a module without Gradle metadata, as Gradle publishes it.
        JsonObject selector = new JsonObject();
        selector.addProperty("name", dep.getArtifactId());
        selector.addProperty("type", extension);
        selector.addProperty("extension", extension);
        if (!classifier.isEmpty()) {
          selector.addProperty("classifier", classifier);
        }
        JsonObject compatibility = new JsonObject();
        compatibility.add("artifactSelector", selector);
        entry.add("thirdPartyCompatibility", compatibility);
      }
      dependencies.add(entry);
    }
    return dependencies;
  }

  /** The capability Gradle's java-test-fixtures plugin gives a module's test fixtures. */
  private static JsonArray testFixturesCapability(String group, String module, String version) {
    JsonObject capability = new JsonObject();
    capability.addProperty("group", group);
    capability.addProperty("name", module + "-test-fixtures");
    if (version != null) {
      capability.addProperty("version", version);
    }
    JsonArray capabilities = new JsonArray();
    capabilities.add(capability);
    return capabilities;
  }

  private static JsonObject dependency(String group, String module, String version) {
    JsonObject requires = new JsonObject();
    requires.addProperty("requires", version);
    JsonObject entry = new JsonObject();
    entry.addProperty("group", group);
    entry.addProperty("module", module);
    entry.add("version", requires);
    return entry;
  }

  private static JsonObject file(String name, Path path) throws IOException {
    byte[] bytes = Files.readAllBytes(path);
    JsonObject file = new JsonObject();
    file.addProperty("name", name);
    file.addProperty("url", name);
    file.addProperty("size", bytes.length);
    for (String algorithm : new String[] {"SHA-512", "SHA-256", "SHA-1", "MD5"}) {
      file.addProperty(algorithm.replace("-", "").toLowerCase(), digest(algorithm, bytes));
    }
    return file;
  }

  private static String digest(String algorithm, byte[] bytes) {
    try {
      byte[] digest = MessageDigest.getInstance(algorithm).digest(bytes);
      StringBuilder hex = new StringBuilder(digest.length * 2);
      for (byte b : digest) {
        hex.append(String.format("%02x", b));
      }
      return hex.toString();
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }

  private static Model readPom(Path path) throws IOException {
    try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
      return new MavenXpp3Reader().read(reader);
    } catch (XmlPullParserException e) {
      throw new IOException("Can't parse " + path, e);
    }
  }

  private static Path optionalPath(String path) {
    return path.isEmpty() ? null : Path.of(path);
  }
}
