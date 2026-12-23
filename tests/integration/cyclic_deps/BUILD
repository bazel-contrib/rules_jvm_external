load("@aspect_bazel_lib//lib:diff_test.bzl", "diff_test")
load("@bazel_skylib//rules:build_test.bzl", "build_test")
load("@rules_java//java:java_test.bzl", "java_test")
load("//:defs.bzl", "artifact")

# https://github.com/bazel-contrib/rules_jvm_external/issues/966
# io.grpc:grpc-services:1.58.0 brings in io.grpc:grpc-protobuf (and com.google.protobuf:protobuf-java)
# alongside the real-world io.grpc:grpc-core:1.58.0 <-> io.grpc:grpc-util:1.58.0 cycle.
build_test(
    name = "cyclic_deps_build_test",
    targets = [
        "@cyclic_deps_testing//:com_google_protobuf_protobuf_java",
        "@cyclic_deps_testing//:io_grpc_grpc_core",
        "@cyclic_deps_testing//:io_grpc_grpc_protobuf",
        "@cyclic_deps_testing//:io_grpc_grpc_services",
        "@cyclic_deps_testing//:io_grpc_grpc_util",
    ],
)

java_test(
    name = "CyclicDepsTest",
    size = "small",
    srcs = ["CyclicDepsTest.java"],
    test_class = "com.jvm.external.cyclic.CyclicDepsTest",
    deps = [
        artifact(
            "com.google.protobuf:protobuf-java",
            repository_name = "cyclic_deps_testing",
        ),
        artifact(
            "io.grpc:grpc-api",
            repository_name = "cyclic_deps_testing",
        ),
        artifact(
            "io.grpc:grpc-core",
            repository_name = "cyclic_deps_testing",
        ),
        artifact(
            "io.grpc:grpc-services",
            repository_name = "cyclic_deps_testing",
        ),
        artifact(
            "io.grpc:grpc-util",
            repository_name = "cyclic_deps_testing",
        ),
        artifact(
            "junit:junit",
            repository_name = "regression_testing_coursier",
        ),
    ],
)

# Verify that the real-world grpc-core <-> grpc-util cycle is collapsed via a
# shared private SCC aggregator while preserving both public coordinate targets.
genquery(
    name = "grpc_cycle_deps",
    expression = "deps(@cyclic_deps_testing//:io_grpc_grpc_util, 2)",
    opts = [
        "--nohost_deps",
        "--noimplicit_deps",
    ],
    scope = ["@cyclic_deps_testing//:io_grpc_grpc_util"],
)

genrule(
    name = "grpc_cycle_deps_sorted",
    testonly = 1,
    srcs = [":grpc_cycle_deps"],
    outs = ["grpc_cycle_deps_sorted.txt"],
    cmd = "cat $< | grep '_cycle' | sed -e 's|^@@|@|g; s|\r||g' | sed -e 's|^@[^/]*[+~]|@|g; s|\r||g' | sort > $@",
)

diff_test(
    name = "grpc_cycle_deps_test",
    file1 = "grpc-cycle-deps.golden.unix",
    file2 = ":grpc_cycle_deps_sorted",
)
