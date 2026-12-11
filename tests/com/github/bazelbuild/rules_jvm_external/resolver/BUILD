load("@rules_java//java:java_library.bzl", "java_library")
load("@rules_java//java:java_test.bzl", "java_test")
load("//:defs.bzl", "artifact")

java_test(
    name = "ArtifactTest",
    srcs = ["ArtifactTest.java"],
    test_class = "com.github.bazelbuild.rules_jvm_external.resolver.ArtifactTest",
    deps = [
        "//resolver",
        artifact(
            "junit:junit",
            repository_name = "regression_testing_coursier",
        ),
    ],
)

java_test(
    name = "ResolutionRequestTest",
    srcs = ["ResolutionRequestTest.java"],
    test_class = "com.github.bazelbuild.rules_jvm_external.resolver.ResolutionRequestTest",
    deps = [
        "//resolver",
        artifact(
            "junit:junit",
            repository_name = "regression_testing_coursier",
        ),
    ],
)

java_library(
    name = "resolver",
    testonly = True,
    srcs = glob(
        ["*.java"],
        exclude = [
            "ArtifactTest.java",
            "ResolutionRequestTest.java",
        ],
    ),
    visibility = [
        "//tests/com/github/bazelbuild/rules_jvm_external:__subpackages__",
    ],
    deps = [
        "//private/tools/java/com/github/bazelbuild/rules_jvm_external",
        "//private/tools/java/com/github/bazelbuild/rules_jvm_external/resolver",
        "//private/tools/java/com/github/bazelbuild/rules_jvm_external/resolver/cmd",
        "//private/tools/java/com/github/bazelbuild/rules_jvm_external/resolver/events",
        "//private/tools/java/com/github/bazelbuild/rules_jvm_external/resolver/lockfile",
        "//private/tools/java/com/github/bazelbuild/rules_jvm_external/resolver/netrc",
        "//private/tools/java/com/github/bazelbuild/rules_jvm_external/resolver/remote",
        "//private/tools/java/com/github/bazelbuild/rules_jvm_external/resolver/ui",
        "//resolver",
        artifact(
            "com.google.code.gson:gson",
            repository_name = "rules_jvm_external_deps",
        ),
        artifact(
            "com.google.guava:guava",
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
        artifact(
            "org.apache.maven:maven-repository-metadata",
            repository_name = "rules_jvm_external_deps",
        ),
    ],
)
