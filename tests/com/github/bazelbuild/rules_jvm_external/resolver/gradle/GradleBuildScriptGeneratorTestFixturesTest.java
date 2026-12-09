// Copyright 2026 The Bazel Authors. All rights reserved.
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

package com.github.bazelbuild.rules_jvm_external.resolver.gradle;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.github.bazelbuild.rules_jvm_external.Coordinates;
import com.github.bazelbuild.rules_jvm_external.resolver.Artifact;
import com.github.bazelbuild.rules_jvm_external.resolver.gradle.models.GradleDependency;
import com.github.bazelbuild.rules_jvm_external.resolver.gradle.models.GradleDependencyImpl;
import com.google.devtools.build.runfiles.AutoBazelRepository;
import com.google.devtools.build.runfiles.Runfiles;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Set;
import org.junit.Test;

@AutoBazelRepository
public class GradleBuildScriptGeneratorTestFixturesTest {

  @Test
  public void testFixturesClassifierUsesGradleTestFixturesNotation() throws Exception {
    String script =
        renderBuildScript(
            List.of(
                new GradleDependencyImpl(
                    "com.example", "sample", "1.0", List.of(), "test-fixtures", "jar")));

    assertTrue(script.contains("implementation(testFixtures(\"com.example:sample:1.0\"))"));
    assertFalse(script.contains("com.example:sample:1.0:test-fixtures@jar"));
  }

  @Test
  public void nonTestFixturesClassifierUsesClassifierNotation() throws Exception {
    String script =
        renderBuildScript(
            List.of(
                new GradleDependencyImpl(
                    "com.example", "sample", "1.0", List.of(), "sources", "jar")));

    assertTrue(script.contains("implementation(\"com.example:sample:1.0:sources@jar\")"));
  }

  @Test
  public void explicitExtensionWithoutClassifierUsesExtensionNotation() throws Exception {
    String script =
        renderBuildScript(
            List.of(createDependency(new Artifact(coordinates(), Set.of(), false, true))));

    assertTrue(script.contains("implementation(\"com.example:sample:1.0@jar\")"));
  }

  @Test
  public void defaultExtensionWithoutClassifierUsesDefaultNotation() throws Exception {
    String script = renderBuildScript(List.of(createDependency(new Artifact(coordinates()))));

    assertTrue(script.contains("implementation(\"com.example:sample:1.0\")"));
    assertFalse(script.contains("com.example:sample:1.0@jar"));
  }

  private GradleDependency createDependency(Artifact artifact) {
    return new GradleResolver(null, 1, event -> {}).createDependency(artifact);
  }

  private Coordinates coordinates() {
    return new Coordinates("com.example", "sample", "jar", null, "1.0");
  }

  @Test
  public void classifierWithoutVersionLeavesVersionSlotEmpty() throws Exception {
    assertRenders("", "linux-aarch_64", "jar", "\"com.example:sample::linux-aarch_64@jar\"");
  }

  @Test
  public void classifierWithNullVersionLeavesVersionSlotEmpty() throws Exception {
    assertRenders(null, "linux-aarch_64", "jar", "\"com.example:sample::linux-aarch_64@jar\"");
  }

  @Test
  public void versionlessClassifierWithoutExtensionOmitsExtension() throws Exception {
    assertRenders("", "linux-aarch_64", null, "\"com.example:sample::linux-aarch_64\"");
  }

  @Test
  public void versionlessTestFixturesUsesTestFixturesNotation() throws Exception {
    assertRenders("", "test-fixtures", "jar", "testFixtures(\"com.example:sample\")");
  }

  @Test
  public void versionlessWithoutClassifierOmitsVersionSlot() throws Exception {
    assertRenders("", null, null, "\"com.example:sample\"");
  }

  private void assertRenders(String version, String classifier, String extension, String expected)
      throws Exception {
    String script =
        renderBuildScript(
            List.of(
                new GradleDependencyImpl(
                    "com.example", "sample", version, List.of(), classifier, extension)));

    assertTrue(script, script.contains("implementation(" + expected + ")"));
  }

  private String renderBuildScript(List<GradleDependency> dependencies) throws Exception {
    Runfiles runfiles =
        Runfiles.preload()
            .withSourceRepository(
                AutoBazelRepository_GradleBuildScriptGeneratorTestFixturesTest.NAME);
    Path template =
        Paths.get(
            runfiles.rlocation(
                "rules_jvm_external/private/tools/java/com/github/bazelbuild/rules_jvm_external/resolver/gradle/data/build.gradle.hbs"));
    Path output = Files.createTempFile("rje-build-script", ".gradle");

    GradleBuildScriptGenerator.generateBuildScript(
        template,
        output,
        List.of(new Repository(URI.create("https://repo1.maven.org/maven2"))),
        dependencies,
        List.of(),
        List.of(),
        false);

    return Files.readString(output);
  }
}
