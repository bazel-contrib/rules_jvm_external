load("@bazel_skylib//rules:build_test.bzl", "build_test")

# Fails to analyse if the export's library isn't visible from another package.
build_test(
    name = "lib-is-visible",
    targets = ["//tests/integration/kt_jvm_export:test-lib"],
)
