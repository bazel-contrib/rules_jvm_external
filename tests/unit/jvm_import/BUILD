# Copyright 2021 The Bazel Authors. All rights reserved.
#
# Licensed under the Apache License, Version 2.0 (the "License");
# you may not use this file except in compliance with the License.
# You may obtain a copy of the License at
#
#    http://www.apache.org/licenses/LICENSE-2.0
#
# Unless required by applicable law or agreed to in writing, software
# distributed under the License is distributed on an "AS IS" BASIS,
# WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
# See the License for the specific language governing permissions and
# limitations under the License.

load("@bazel_skylib//rules:build_test.bzl", "build_test")
load("@rules_java//java:java_import.bzl", "java_import")
load("@rules_java//java:java_library.bzl", "java_library")
load("//:defs.bzl", "artifact")
load("//private/rules:jvm_import.bzl", "jvm_import")
load(":jvm_import_test.bzl", "jvm_import_test_suite")

platform(
    name = "android_s390x_target_platform",
    constraint_values = [
        "@platforms//cpu:s390x",
        "@platforms//os:android",
    ],
)

java_import(
    name = "java_import_that_consumes_the_downloaded_file_directly",
    # Will produce an error if the downloaded file does not have the `.jar` file extension
    jars = ["@com_google_guava_guava_27_0_jre//file"],
)

build_test(
    name = "test_does_jar_artifact_have_the_correct_file_extension",
    targets = [
        ":java_import_that_consumes_the_downloaded_file_directly",
    ],
)

# Uses a method inherited from a class in a dependency of the imported jar. This
# only compiles with a reduced classpath if `jvm_import` lists the dependencies
# of the jar in its `.jdeps`; see `test_jvm_import_reduced_classpath` in
# `tests/bazel_run_tests.sh`.
java_library(
    name = "uses_inherited_api_of_imported_jar",
    srcs = ["reduced_classpath/UsesInheritedApi.java"],
    deps = [
        artifact(
            "com.google.auth:google-auth-library-oauth2-http",
            repository_name = "rules_jvm_external_deps",
        ),
    ],
)

java_library(
    name = "jdeps_collision_imported",
    srcs = ["jdeps_collision/Imported.java"],
)

java_library(
    name = "jdeps_collision_dep",
    srcs = ["jdeps_collision/Dep.java"],
)

# The `.jdeps` output of this import must not collide with the `libfoo.jdeps`
# output of `:foo`.
jvm_import(
    name = "libfoo",
    jar = ":libjdeps_collision_imported.jar",
    deps = [":jdeps_collision_dep"],
)

java_library(
    name = "foo",
    srcs = ["jdeps_collision/Foo.java"],
)

build_test(
    name = "test_jvm_import_jdeps_does_not_collide_with_java_library_outputs",
    targets = [
        ":foo",
        ":libfoo",
    ],
)

java_library(
    name = "cyclic_ext_jar",
    srcs = ["cyclic/Ext.java"],
)

java_library(
    name = "cyclic_beta_jar",
    srcs = ["cyclic/Beta.java"],
    deps = [":cyclic_ext_jar"],
)

java_library(
    name = "cyclic_alpha_jar",
    srcs = ["cyclic/Alpha.java"],
    deps = [":cyclic_beta_jar"],
)

jvm_import(
    name = "cyclic_ext",
    jar = ":libcyclic_ext_jar.jar",
    maven_coordinates = "com.example:ext:1.0",
    maven_url = "https://repo1.maven.org/maven2/com/example/ext/1.0/ext-1.0.jar",
    tags = ["maven_coordinates=com.example:ext:1.0"],
)

jvm_import(
    name = "_cycle_jar__cyclic_alpha",
    canonical_name = "cyclic_alpha",
    jar = ":libcyclic_alpha_jar.jar",
    maven_coordinates = "com.example:alpha:1.0",
    maven_url = "https://repo1.maven.org/maven2/com/example/alpha/1.0/alpha-1.0.jar",
    srcjar = ":libcyclic_alpha_jar-src.jar",
    tags = ["maven_coordinates=com.example:alpha:1.0"],
)

jvm_import(
    name = "_cycle_jar__cyclic_beta",
    canonical_name = "cyclic_beta",
    jar = ":libcyclic_beta_jar.jar",
    maven_coordinates = "com.example:beta:1.0",
    maven_url = "https://repo1.maven.org/maven2/com/example/beta/1.0/beta-1.0.jar",
    tags = ["maven_coordinates=com.example:beta:1.0"],
    deps = [":cyclic_ext"],
)

java_library(
    name = "_cycle__cyclic_alpha",
    exports = [
        ":_cycle_jar__cyclic_alpha",
        ":_cycle_jar__cyclic_beta",
    ],
)

jvm_import(
    name = "cyclic_alpha",
    maven_coordinates = "com.example:alpha:1.0",
    maven_url = "https://repo1.maven.org/maven2/com/example/alpha/1.0/alpha-1.0.jar",
    raw_import = ":_cycle_jar__cyclic_alpha",
    tags = ["maven_coordinates=com.example:alpha:1.0"],
    deps = [":_cycle__cyclic_alpha"],
)

jvm_import(
    name = "cyclic_beta",
    maven_coordinates = "com.example:beta:1.0",
    maven_url = "https://repo1.maven.org/maven2/com/example/beta/1.0/beta-1.0.jar",
    raw_import = ":_cycle_jar__cyclic_beta",
    tags = ["maven_coordinates=com.example:beta:1.0"],
    deps = [":_cycle__cyclic_alpha"],
)

java_library(
    name = "cyclic_consumer",
    srcs = ["cyclic/Consumer.java"],
    deps = [":cyclic_alpha"],
)

build_test(
    name = "test_cyclic_jvm_import_builds",
    targets = [
        ":cyclic_alpha",
        ":cyclic_beta",
        ":cyclic_consumer",
    ],
)

jvm_import_test_suite(name = "jvm_import_tests")
