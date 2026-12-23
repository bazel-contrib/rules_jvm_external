"""Tests for generated dependency tree BUILD target declarations."""

load("@bazel_skylib//lib:unittest.bzl", "asserts", "unittest")
load("//private:dependency_tree_parser.bzl", "parser")

def _repo_ctx(maven_install_json = False):
    return struct(
        attr = struct(
            fetch_javadoc = False,
            fetch_sources = False,
            generate_compat_repositories = False,
            maven_install_json = maven_install_json,
            repositories = ["{ \"repo_url\": \"https://repo1.maven.org/maven2/\" }"],
            strict_visibility = False,
            strict_visibility_value = ["//visibility:public"],
        ),
    )

def _generate_imports(
        dependencies,
        exclusions,
        override_targets = {},
        maven_install_json = False,
        neverlink_artifacts = {},
        testonly_artifacts = {}):
    result = parser.generate_imports(
        repository_ctx = _repo_ctx(maven_install_json = maven_install_json),
        dependencies = dependencies,
        explicit_artifacts = {},
        neverlink_artifacts = neverlink_artifacts,
        testonly_artifacts = testonly_artifacts,
        exclusions = exclusions,
        override_targets = override_targets,
        override_target_visibilities = {},
        skip_maven_local_dependencies = False,
    )
    return result[0]

def _artifact(group_artifact, version, deps = []):
    group, artifact = group_artifact.split(":")
    return {
        "coordinates": "%s:%s" % (group_artifact, version),
        "deps": deps,
        "file": "v1/https/repo1.maven.org/maven2/%s/%s/%s/%s-%s.jar" % (
            group.replace(".", "/"),
            artifact,
            version,
            artifact,
            version,
        ),
        "urls": [
            "https://repo1.maven.org/maven2/%s/%s/%s/%s-%s.jar" % (
                group.replace(".", "/"),
                artifact,
                version,
                artifact,
                version,
            ),
        ],
    }

def _exclusion_removes_generated_dep_impl(ctx):
    env = unittest.begin(ctx)

    generated_imports = _generate_imports(
        dependencies = [
            _artifact(
                "com.example:parent",
                "1.0",
                deps = [
                    "com.example:excluded:1.0",
                    "com.example:kept:1.0",
                ],
            ),
            _artifact("com.example:excluded", "1.0"),
            _artifact("com.example:kept", "1.0"),
        ],
        exclusions = {
            "com.example:parent": [
                "com.example:not-it",
                "com.example:excluded",
            ],
        },
    )

    asserts.true(env, "\"maven_exclusion=com.example:not-it\"," in generated_imports)
    asserts.true(env, "\"maven_exclusion=com.example:excluded\"," in generated_imports)
    asserts.false(env, "\t\t\":com_example_excluded\",\n" in generated_imports)
    asserts.true(env, "\t\t\":com_example_kept\",\n" in generated_imports)

    return unittest.end(env)

exclusion_removes_generated_dep_test = unittest.make(_exclusion_removes_generated_dep_impl)

def _wildcard_exclusion_removes_all_generated_deps_impl(ctx):
    env = unittest.begin(ctx)

    generated_imports = _generate_imports(
        dependencies = [
            _artifact(
                "com.example:parent",
                "1.0",
                deps = [
                    "com.example:first:1.0",
                    "com.example:second:1.0",
                ],
            ),
            _artifact("com.example:first", "1.0"),
            _artifact("com.example:second", "1.0"),
        ],
        exclusions = {
            "com.example:parent": ["*:*"],
        },
    )

    asserts.true(env, "\"maven_exclusion=*:*\"," in generated_imports)
    asserts.false(env, "\t\t\":com_example_first\",\n" in generated_imports)
    asserts.false(env, "\t\t\":com_example_second\",\n" in generated_imports)

    return unittest.end(env)

wildcard_exclusion_removes_all_generated_deps_test = unittest.make(_wildcard_exclusion_removes_all_generated_deps_impl)

def _pom_only_exclusion_removes_generated_export_impl(ctx):
    env = unittest.begin(ctx)

    generated_imports = _generate_imports(
        dependencies = [
            {
                "coordinates": "com.example:parent-pom:1.0@pom",
                "deps": [
                    "com.example:excluded:1.0",
                    "com.example:kept:1.0",
                ],
                "file": None,
                "urls": [],
            },
            _artifact("com.example:excluded", "1.0"),
            _artifact("com.example:kept", "1.0"),
        ],
        exclusions = {
            "com.example:parent-pom": ["com.example:excluded"],
        },
    )

    asserts.false(env, "\t\t\":com_example_excluded\",\n" in generated_imports)
    asserts.true(env, "\t\t\":com_example_kept\",\n" in generated_imports)

    return unittest.end(env)

pom_only_exclusion_removes_generated_export_test = unittest.make(_pom_only_exclusion_removes_generated_export_impl)

def _overridden_aar_original_artifact_uses_real_http_file_repo_impl(ctx):
    env = unittest.begin(ctx)

    generated_imports = _generate_imports(
        dependencies = [
            {
                "coordinates": "com.google.android.gms:play-services-tasks:18.1.0@aar",
                "deps": [],
                "file": "v1/https/maven.google.com/com/google/android/gms/play-services-tasks/18.1.0/play-services-tasks-18.1.0.aar",
                "urls": [
                    "https://maven.google.com/com/google/android/gms/play-services-tasks/18.1.0/play-services-tasks-18.1.0.aar",
                ],
            },
        ],
        exclusions = {},
        override_targets = {
            "com.google.android.gms:play-services-tasks": "//third_party:play_services_tasks",
        },
        maven_install_json = True,
    )

    asserts.true(env, "name = \"original_com_google_android_gms_play_services_tasks_aar_18_1_0_extension\"," in generated_imports)
    asserts.true(env, "src = \"@com_google_android_gms_play_services_tasks_aar_18_1_0//file\"," in generated_imports)
    asserts.false(env, "src = \"@original_com_google_android_gms_play_services_tasks_aar_18_1_0//file\"," in generated_imports)

    return unittest.end(env)

overridden_aar_original_artifact_uses_real_http_file_repo_test = unittest.make(_overridden_aar_original_artifact_uses_real_http_file_repo_impl)

def _overridden_fileless_artifact_has_no_original_target_impl(ctx):
    env = unittest.begin(ctx)

    generated_imports = _generate_imports(
        dependencies = [
            {
                "coordinates": "com.example:metadata:1.0",
                "deps": [],
                "file": None,
                "urls": [],
            },
        ],
        exclusions = {},
        override_targets = {
            "com.example:metadata": "//third_party:metadata",
        },
        maven_install_json = True,
    )

    asserts.true(env, "name = \"com_example_metadata\"," in generated_imports)
    asserts.false(env, "original_com_example_metadata" in generated_imports)

    return unittest.end(env)

overridden_fileless_artifact_has_no_original_target_test = unittest.make(_overridden_fileless_artifact_has_no_original_target_impl)

def _extract_rule(generated_imports, name):
    """Returns the rule block whose `name = "<name>",` matches."""
    marker = "\tname = \"%s\"," % name
    for block in generated_imports.split("\n)\n"):
        if marker in block:
            return block + "\n)"
    return ""

def _cyclic_jar_dependencies_are_collapsed_impl(ctx):
    env = unittest.begin(ctx)

    generated_imports, jar_labels = parser.generate_imports(
        repository_ctx = _repo_ctx(),
        dependencies = [
            _artifact("com.example:a", "1.0", deps = ["com.example:b:1.0", "com.example:ext-a:1.0"]),
            _artifact("com.example:b", "1.0", deps = ["com.example:a:1.0", "com.example:ext-b:1.0"]),
            _artifact("com.example:ext-a", "1.0"),
            _artifact("com.example:ext-b", "1.0"),
            _artifact("com.example:consumer", "1.0", deps = ["com.example:a:1.0"]),
        ],
        explicit_artifacts = {},
        neverlink_artifacts = {},
        testonly_artifacts = {},
        exclusions = {},
        override_targets = {},
        override_target_visibilities = {},
        skip_maven_local_dependencies = False,
    )

    raw_a = _extract_rule(generated_imports, "_cycle_jar__com_example_a")
    pub_a = _extract_rule(generated_imports, "com_example_a")
    raw_b = _extract_rule(generated_imports, "_cycle_jar__com_example_b")
    pub_b = _extract_rule(generated_imports, "com_example_b")
    agg = _extract_rule(generated_imports, "_cycle__com_example_a")
    consumer = _extract_rule(generated_imports, "com_example_consumer")

    asserts.true(env, "\tjar = \"" in raw_a)
    asserts.true(env, "\tcanonical_name = \"com_example_a\"," in raw_a)
    asserts.true(env, "\t\t\":com_example_ext_a\"," in raw_a)
    asserts.false(env, ":com_example_b" in raw_a)
    asserts.true(env, "\tvisibility = [\"//visibility:private\"]," in raw_a)

    asserts.true(env, "\traw_import = \":_cycle_jar__com_example_a\"," in pub_a)
    asserts.false(env, "\tjar = " in pub_a)
    asserts.true(env, "\t\t\":_cycle__com_example_a\"," in pub_a)
    asserts.true(env, "\tmaven_coordinates = \"com.example:a:1.0\"," in pub_a)
    asserts.true(env, "\tvisibility = [\"//visibility:public\"]," in pub_a)

    asserts.true(env, "\tcanonical_name = \"com_example_b\"," in raw_b)
    asserts.true(env, "\t\t\":com_example_ext_b\"," in raw_b)
    asserts.false(env, ":com_example_a" in raw_b)

    asserts.true(env, "\traw_import = \":_cycle_jar__com_example_b\"," in pub_b)
    asserts.true(env, "\t\t\":_cycle__com_example_a\"," in pub_b)

    asserts.true(env, "java_library(" in agg)
    asserts.true(env, "\t\t\":_cycle_jar__com_example_a\"," in agg)
    asserts.true(env, "\t\t\":_cycle_jar__com_example_b\"," in agg)
    asserts.true(env, "\tvisibility = [\"//visibility:private\"]," in agg)

    asserts.false(env, "raw_import" in consumer)
    asserts.true(env, "\t\t\":com_example_a\"," in consumer)

    asserts.true(env, "com_example_a" in jar_labels)
    asserts.true(env, "com_example_b" in jar_labels)
    asserts.false(env, "_cycle_jar__com_example_a" in jar_labels)

    return unittest.end(env)

cyclic_jar_dependencies_are_collapsed_test = unittest.make(_cyclic_jar_dependencies_are_collapsed_impl)

def _cycle_broken_by_override_target_is_not_collapsed_impl(ctx):
    env = unittest.begin(ctx)

    generated_imports = _generate_imports(
        dependencies = [
            _artifact("com.example:a", "1.0", deps = ["com.example:b:1.0"]),
            _artifact("com.example:b", "1.0", deps = ["com.example:a:1.0"]),
        ],
        exclusions = {},
        override_targets = {
            "com.example:a": "//local:a",
        },
    )

    asserts.false(env, "_cycle__" in generated_imports)
    asserts.false(env, "_cycle_jar__" in generated_imports)
    asserts.false(env, "raw_import" in generated_imports)
    pub_b = _extract_rule(generated_imports, "com_example_b")
    asserts.true(env, "\t\t\"//local:a\"," in pub_b)

    return unittest.end(env)

cycle_broken_by_override_target_is_not_collapsed_test = unittest.make(_cycle_broken_by_override_target_is_not_collapsed_impl)

def _cycle_shrunk_by_override_target_collapses_remaining_scc_impl(ctx):
    env = unittest.begin(ctx)

    generated_imports = _generate_imports(
        dependencies = [
            _artifact("com.example:a", "1.0", deps = ["com.example:b:1.0"]),
            _artifact("com.example:b", "1.0", deps = ["com.example:c:1.0"]),
            _artifact("com.example:c", "1.0", deps = ["com.example:b:1.0", "com.example:a:1.0"]),
        ],
        exclusions = {},
        override_targets = {
            "com.example:a": "//local:a",
        },
    )

    agg = _extract_rule(generated_imports, "_cycle__com_example_b")
    raw_c = _extract_rule(generated_imports, "_cycle_jar__com_example_c")
    asserts.true(env, "\t\t\":_cycle_jar__com_example_b\"," in agg)
    asserts.true(env, "\t\t\":_cycle_jar__com_example_c\"," in agg)
    asserts.false(env, "_cycle_jar__com_example_a" in generated_imports)
    asserts.true(env, "\t\t\"//local:a\"," in raw_c)
    asserts.true(env, "actual = \"//local:a\"," in generated_imports)

    return unittest.end(env)

cycle_shrunk_by_override_target_collapses_remaining_scc_test = unittest.make(_cycle_shrunk_by_override_target_collapses_remaining_scc_impl)

def _cycle_broken_by_exclusion_is_not_collapsed_impl(ctx):
    env = unittest.begin(ctx)

    generated_imports = _generate_imports(
        dependencies = [
            _artifact("com.example:a", "1.0", deps = ["com.example:b:1.0"]),
            _artifact("com.example:b", "1.0", deps = ["com.example:a:1.0"]),
        ],
        exclusions = {
            "com.example:b": ["com.example:a"],
        },
    )

    asserts.false(env, "_cycle__" in generated_imports)
    asserts.false(env, "_cycle_jar__" in generated_imports)

    return unittest.end(env)

cycle_broken_by_exclusion_is_not_collapsed_test = unittest.make(_cycle_broken_by_exclusion_is_not_collapsed_impl)

def _cycle_with_pom_only_member_is_collapsed_impl(ctx):
    env = unittest.begin(ctx)

    generated_imports = _generate_imports(
        dependencies = [
            _artifact("com.example:a", "1.0", deps = ["com.example:p:1.0@pom"]),
            {
                "coordinates": "com.example:p:1.0@pom",
                "deps": ["com.example:a:1.0", "com.example:ext:1.0"],
                "file": None,
                "urls": [],
            },
            _artifact("com.example:ext", "1.0"),
        ],
        exclusions = {},
    )

    agg = _extract_rule(generated_imports, "_cycle__com_example_a")
    pom = _extract_rule(generated_imports, "com_example_p")
    pub_a = _extract_rule(generated_imports, "com_example_a")

    asserts.true(env, "\t\t\":_cycle_jar__com_example_a\"," in agg)
    asserts.true(env, "\t\t\":com_example_ext\"," in agg)
    asserts.true(env, "\t\t\":_cycle__com_example_a\"," in pom)
    asserts.false(env, ":com_example_a" in pom)
    asserts.true(env, "\traw_import = \":_cycle_jar__com_example_a\"," in pub_a)
    asserts.true(env, "\t\t\":_cycle__com_example_a\"," in pub_a)

    return unittest.end(env)

cycle_with_pom_only_member_is_collapsed_test = unittest.make(_cycle_with_pom_only_member_is_collapsed_impl)

def _cycle_preserves_neverlink_and_testonly_impl(ctx):
    env = unittest.begin(ctx)

    generated_imports = _generate_imports(
        dependencies = [
            _artifact("com.example:a", "1.0", deps = ["com.example:b:1.0"]),
            _artifact("com.example:b", "1.0", deps = ["com.example:a:1.0"]),
        ],
        exclusions = {},
        neverlink_artifacts = {"com.example:a": True},
        testonly_artifacts = {"com.example:a": True, "com.example:b": True},
    )

    raw_a = _extract_rule(generated_imports, "_cycle_jar__com_example_a")
    pub_a = _extract_rule(generated_imports, "com_example_a")
    raw_b = _extract_rule(generated_imports, "_cycle_jar__com_example_b")
    pub_b = _extract_rule(generated_imports, "com_example_b")
    agg = _extract_rule(generated_imports, "_cycle__com_example_a")

    asserts.true(env, "\ttestonly = True," in agg)
    asserts.true(env, "\tneverlink = True," in raw_a)
    asserts.true(env, "\ttestonly = True," in raw_a)
    asserts.true(env, "\tneverlink = True," in pub_a)
    asserts.true(env, "\ttestonly = True," in pub_a)
    asserts.false(env, "\tneverlink = True," in raw_b)
    asserts.false(env, "\tneverlink = True," in pub_b)
    asserts.true(env, "\ttestonly = True," in raw_b)
    asserts.true(env, "\ttestonly = True," in pub_b)

    return unittest.end(env)

cycle_preserves_neverlink_and_testonly_test = unittest.make(_cycle_preserves_neverlink_and_testonly_impl)

def _chained_sccs_collapse_independently_impl(ctx):
    env = unittest.begin(ctx)

    generated_imports = _generate_imports(
        dependencies = [
            _artifact("com.example:a", "1.0", deps = ["com.example:b:1.0"]),
            _artifact("com.example:b", "1.0", deps = ["com.example:a:1.0", "com.example:c:1.0"]),
            _artifact("com.example:c", "1.0", deps = ["com.example:d:1.0"]),
            _artifact("com.example:d", "1.0", deps = ["com.example:c:1.0"]),
        ],
        exclusions = {},
    )

    agg_ab = _extract_rule(generated_imports, "_cycle__com_example_a")
    agg_cd = _extract_rule(generated_imports, "_cycle__com_example_c")
    raw_b = _extract_rule(generated_imports, "_cycle_jar__com_example_b")

    asserts.true(env, "\t\t\":_cycle_jar__com_example_a\"," in agg_ab)
    asserts.true(env, "\t\t\":_cycle_jar__com_example_b\"," in agg_ab)
    asserts.false(env, "_cycle_jar__com_example_c" in agg_ab)
    asserts.true(env, "\t\t\":_cycle_jar__com_example_c\"," in agg_cd)
    asserts.true(env, "\t\t\":_cycle_jar__com_example_d\"," in agg_cd)
    asserts.true(env, "\t\t\":com_example_c\"," in raw_b)

    return unittest.end(env)

chained_sccs_collapse_independently_test = unittest.make(_chained_sccs_collapse_independently_impl)

def dependency_tree_parser_test_suite():
    unittest.suite(
        "dependency_tree_parser_tests",
        exclusion_removes_generated_dep_test,
        wildcard_exclusion_removes_all_generated_deps_test,
        pom_only_exclusion_removes_generated_export_test,
        overridden_aar_original_artifact_uses_real_http_file_repo_test,
        overridden_fileless_artifact_has_no_original_target_test,
        cyclic_jar_dependencies_are_collapsed_test,
        cycle_broken_by_override_target_is_not_collapsed_test,
        cycle_shrunk_by_override_target_collapses_remaining_scc_test,
        cycle_broken_by_exclusion_is_not_collapsed_test,
        cycle_with_pom_only_member_is_collapsed_test,
        cycle_preserves_neverlink_and_testonly_test,
        chained_sccs_collapse_independently_test,
    )
