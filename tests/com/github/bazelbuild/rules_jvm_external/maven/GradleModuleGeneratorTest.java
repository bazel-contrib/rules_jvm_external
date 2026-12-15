package com.github.bazelbuild.rules_jvm_external.maven;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.apache.maven.model.Model;
import org.apache.maven.model.io.xpp3.MavenXpp3Reader;
import org.junit.Test;

public class GradleModuleGeneratorTest {

  private static final String POM =
      "<project>\n"
          + "    <modelVersion>4.0.0</modelVersion>\n"
          + "    <dependencies>\n"
          + "%s"
          + "    </dependencies>\n"
          + "</project>\n";

  @Test
  public void testFixturesCarryTheirCapabilityAndDependOnTheModule() throws Exception {
    JsonObject module = generate(pom(""), pom(dependency("com.example", "lib", "", "runtime")));

    JsonObject fixtures = variant(module, "testFixturesRuntimeElements");
    assertEquals(
        "lib-test-fixtures",
        fixtures.getAsJsonArray("capabilities").get(0).getAsJsonObject().get("name").getAsString());
    JsonArray dependencies = fixtures.getAsJsonArray("dependencies");
    assertEquals(1, dependencies.size());
    assertEquals("lib", dependencies.get(0).getAsJsonObject().get("module").getAsString());
  }

  @Test
  public void withoutTestFixturesOnlyTheLibraryIsPublished() throws Exception {
    Path jar = Files.createTempFile("lib", ".jar");
    JsonObject module =
        JsonParser.parseString(
                GradleModuleGenerator.moduleJson(
                    "com.example:lib:1.0.0", pom(""), jar, null, null, null, null))
            .getAsJsonObject();

    assertEquals(2, module.getAsJsonArray("variants").size());
  }

  @Test
  public void runtimeScopeIsLeftOutOfTheApi() throws Exception {
    JsonObject module = generate(pom(dependency("com.example", "impl", "", "runtime")), pom(""));

    assertFalse(variant(module, "apiElements").has("dependencies"));
    assertEquals(1, variant(module, "runtimeElements").getAsJsonArray("dependencies").size());
  }

  @Test
  public void optionalDependenciesAreLeftOut() throws Exception {
    JsonObject module =
        generate(
            pom(
                dependency("com.example", "optional", "", "compile")
                    .replace("</scope>", "</scope><optional>true</optional>")),
            pom(""));

    assertFalse(variant(module, "runtimeElements").has("dependencies"));
  }

  @Test
  public void testJarsSelectTheTestsClassifier() throws Exception {
    JsonObject module =
        generate(
            pom(
                dependency("com.example", "other", "", "compile")
                    .replace("<classifier></classifier>", "<type>test-jar</type>")),
            pom(""));

    JsonObject selector =
        variant(module, "apiElements")
            .getAsJsonArray("dependencies")
            .get(0)
            .getAsJsonObject()
            .getAsJsonObject("thirdPartyCompatibility")
            .getAsJsonObject("artifactSelector");
    assertEquals("jar", selector.get("extension").getAsString());
    assertEquals("tests", selector.get("classifier").getAsString());
  }

  @Test
  public void otherModulesTestFixturesAreRequestedByCapability() throws Exception {
    JsonObject module =
        generate(pom(dependency("com.example", "other", "test-fixtures", "compile")), pom(""));

    JsonObject dependency =
        variant(module, "apiElements").getAsJsonArray("dependencies").get(0).getAsJsonObject();
    assertEquals(
        "other-test-fixtures",
        dependency
            .getAsJsonArray("requestedCapabilities")
            .get(0)
            .getAsJsonObject()
            .get("name")
            .getAsString());
  }

  @Test
  public void checksumsAreLowercaseHexOfTheFileDigests() throws Exception {
    Path jar = Files.createTempFile("lib", ".jar");
    Files.write(jar, "rules_jvm_external\n".getBytes(StandardCharsets.UTF_8));

    JsonObject module =
        JsonParser.parseString(
                GradleModuleGenerator.moduleJson(
                    "com.example:lib:1.0.0", pom(""), jar, null, null, null, null))
            .getAsJsonObject();

    JsonObject file =
        module.getAsJsonArray("variants").get(0).getAsJsonObject().getAsJsonArray("files").get(0).getAsJsonObject();
    assertEquals(
        "51566d93f845be4989353069a868d7137b96d2d4db4f2dc1f00781ad5246f830",
        file.get("sha256").getAsString());
  }

  private static JsonObject generate(Model pom, Model fixturesPom) throws Exception {
    Path jar = Files.createTempFile("lib", ".jar");
    return JsonParser.parseString(
            GradleModuleGenerator.moduleJson(
                "com.example:lib:1.0.0", pom, jar, null, null, fixturesPom, jar))
        .getAsJsonObject();
  }

  private static JsonObject variant(JsonObject module, String name) {
    for (var variant : module.getAsJsonArray("variants")) {
      if (variant.getAsJsonObject().get("name").getAsString().equals(name)) {
        return variant.getAsJsonObject();
      }
    }
    throw new AssertionError("No variant " + name);
  }

  private static Model pom(String dependencies) throws Exception {
    return new MavenXpp3Reader().read(new StringReader(String.format(POM, dependencies)));
  }

  private static String dependency(String group, String artifact, String classifier, String scope) {
    return String.format(
        "<dependency><groupId>%s</groupId><artifactId>%s</artifactId><version>1.0.0</version>"
            + "<classifier>%s</classifier><scope>%s</scope></dependency>\n",
        group, artifact, classifier, scope);
  }
}
