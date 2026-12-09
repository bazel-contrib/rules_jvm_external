load("@rules_java//java:java_test.bzl", "java_test")
load("//:defs.bzl", "artifact")

java_test(
    name = "OutdatedTest",
    srcs = ["OutdatedTest.java"],
    data = [
        "//tests/com/github/bazelbuild/rules_jvm_external/maven/resources",
    ],
    resources = [
        "//tests/com/github/bazelbuild/rules_jvm_external/maven/resources",
    ],
    test_class = "com.github.bazelbuild.rules_jvm_external.maven.OutdatedTest",
    deps = [
        "//private/tools/java/com/github/bazelbuild/rules_jvm_external/maven:outdated",
        "//tests/com/github/bazelbuild/rules_jvm_external/resolver",
        artifact("com.google.guava:guava"),
        artifact(
            "junit:junit",
            repository_name = "regression_testing_coursier",
        ),
        artifact(
            "org.apache.maven:maven-artifact",
            repository_name = "rules_jvm_external_deps",
        ),
        artifact("org.hamcrest:hamcrest"),
    ],
)

java_test(
    name = "GradleModuleGeneratorTest",
    srcs = ["GradleModuleGeneratorTest.java"],
    test_class = "com.github.bazelbuild.rules_jvm_external.maven.GradleModuleGeneratorTest",
    deps = [
        "//private/tools/java/com/github/bazelbuild/rules_jvm_external/maven:gradle-module-generator-lib",
        artifact(
            "com.google.code.gson:gson",
            repository_name = "rules_jvm_external_deps",
        ),
        artifact(
            "junit:junit",
            repository_name = "regression_testing_coursier",
        ),
        artifact(
            "org.apache.maven:maven-model",
            repository_name = "rules_jvm_external_deps",
        ),
    ],
)

java_test(
    name = "MavenPublisherTest",
    srcs = ["MavenPublisherTest.java"],
    env = {
    },
    test_class = "com.github.bazelbuild.rules_jvm_external.maven.MavenPublisherTest",
    deps = [
        "//private/tools/java/com/github/bazelbuild/rules_jvm_external/maven:maven-publisher-lib",
        artifact(
            "junit:junit",
            repository_name = "regression_testing_coursier",
        ),
    ],
)
