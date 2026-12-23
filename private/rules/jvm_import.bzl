# Stripped down version of a java_import Starlark rule, without invoking ijar
# to create interface jars.

# Inspired by Square's implementation of `raw_jvm_import` [0] and discussions
# on the GitHub thread [1] about ijar's interaction with Kotlin JARs.
#
# [0]: https://github.com/square/bazel_maven_repository/pull/48
# [1]: https://github.com/bazelbuild/bazel/issues/4549

load("@rules_java//java/common:java_common.bzl", "java_common")
load("@rules_java//java/common:java_info.bzl", "JavaInfo")
load("@rules_license//rules:providers.bzl", "PackageInfo")
load("//private/lib:coordinates.bzl", "to_external_form", "to_purl", "unpack_coordinates")
load("//private/lib:urls.bzl", "scheme_and_host")
load("//settings:stamp_manifest.bzl", "StampManifestProvider")

def _manifest_target_label(ctx):
    if ctx.attr.canonical_name:
        return str(ctx.label).rsplit(":", 1)[0] + ":" + ctx.attr.canonical_name
    return ctx.label

def _resolve_imported_jars(ctx, java_runtime):
    if ctx.attr.raw_import:
        if ctx.attr.jar or ctx.attr.jars:
            fail("Specify either `jar` or `raw_import`, not both.")
        raw_outputs = ctx.attr.raw_import[JavaInfo].java_outputs
        if len(raw_outputs) != 1:
            fail("Expected `raw_import` to provide exactly one Java output, got %d." % len(raw_outputs))
        raw_output = raw_outputs[0]
        source_jars = []
        if raw_output.source_jars:
            source_jars = raw_output.source_jars.to_list() if type(raw_output.source_jars) == "depset" else list(raw_output.source_jars)
        srcjar = source_jars[0] if source_jars else ctx.file.srcjar
        return raw_output.class_jar, raw_output.compile_jar, srcjar

    if not ctx.attr.jar and not ctx.attr.jars:
        fail("The `jar` attribute is mandatory.")

    if ctx.attr.jar and ctx.attr.jars:
        fail("Only specify the `jar` attribute.")

    if len(ctx.files.jars) > 1:
        fail("Please only specify one jar to import in the jars attribute.")

    if not ctx.attr.jar:
        print(ctx.attr.name, "The `jars` attribute is deprecated and will be removed in `rules_jvm_external` 7.0. Please use the `jar` attribute instead.")

    add_jar_manifest_entry = ctx.file._add_jar_manifest_entry
    injar = ctx.file.jar if ctx.attr.jar else ctx.files.jars[0]

    if ctx.attr._stamp_manifest[StampManifestProvider].stamp_enabled:
        outjar = ctx.actions.declare_file("processed_" + injar.basename, sibling = injar)
        args = ctx.actions.args()
        args.add_all(["--source", injar, "--output", outjar])
        args.add("--manifest-entry", _manifest_target_label(ctx), format = "Target-Label:%s")
        java_args = ctx.actions.args()
        java_args.add_all(["-jar", add_jar_manifest_entry])
        ctx.actions.run(
            executable = java_runtime.java_executable_exec_path,
            arguments = [java_args, args],
            inputs = [injar],
            outputs = [outjar],
            env = {"LC_CTYPE": "C.UTF-8"},
            tools = [add_jar_manifest_entry, java_runtime.files],
            mnemonic = "StampJarManifest",
            progress_message = "Stamping the manifest of %{label}",
        )
    else:
        outjar = injar

    compilejar = ctx.actions.declare_file("header_" + injar.basename, sibling = injar)
    args = ctx.actions.args()
    args.add_all(["--source", outjar, "--output", compilejar])

    # We need to remove the `Class-Path` entry since bazel 4.0.0 forces `javac`
    # to run `-Xlint:path` no matter what other flags are passed. Bazel
    # manages the classpath for us, so the `Class-Path` manifest entry isn't
    # needed. Worse, if it's there and the jars listed in it aren't found,
    # the lint check will emit a `bad path element` warning. We get quiet and
    # correct builds if we remove the `Class-Path` manifest entry entirely.
    args.add_all(["--remove-entry", "Class-Path"])

    # Make sure the compile jar is safe to compile with
    args.add("--make-safe")

    java_args = ctx.actions.args()
    java_args.add_all(["-jar", add_jar_manifest_entry])
    ctx.actions.run(
        executable = java_runtime.java_executable_exec_path,
        arguments = [java_args, args],
        inputs = [outjar],
        outputs = [compilejar],
        env = {"LC_CTYPE": "C.UTF-8"},
        tools = [add_jar_manifest_entry, java_runtime.files],
        mnemonic = "CreateCompileJar",
        progress_message = "Creating compile jar for %{label}",
    )

    return outjar, compilejar, ctx.file.srcjar

def _write_compile_jdeps(ctx, java_runtime, deps):
    if not deps:
        return None

    # Scoped to the rule to not collide with the `lib<name>.jdeps` output
    # of a `java_library` in the same package.
    compile_jdeps = ctx.actions.declare_file("_jvm_import/%s.jdeps" % ctx.label.name)
    jdeps_args = ctx.actions.args()

    # Imports with large dependency trees exceed the command line length
    # limit on Windows.
    jdeps_args.use_param_file("@%s", use_always = True)
    jdeps_args.set_param_file_format("multiline")
    jdeps_args.add_all(["--output", compile_jdeps])
    jdeps_args.add("--label", ctx.label)
    jdeps_args.add_all(
        depset(transitive = [dep.transitive_compile_time_jars for dep in deps]),
        before_each = "--dependency",
    )
    java_args = ctx.actions.args()
    java_args.add_all(["-jar", ctx.file._write_jdeps])
    ctx.actions.run(
        executable = java_runtime.java_executable_exec_path,
        arguments = [java_args, jdeps_args],
        outputs = [compile_jdeps],
        env = {"LC_CTYPE": "C.UTF-8"},
        tools = [ctx.file._write_jdeps, java_runtime.files],
        mnemonic = "JvmImportJdeps",
        progress_message = "Writing compile-time dependencies of %{label}",
    )
    return compile_jdeps

def _jvm_import_impl(ctx):
    java_runtime = ctx.attr._java_runtime[java_common.JavaRuntimeInfo]
    outjar, compilejar, srcjar = _resolve_imported_jars(ctx, java_runtime)

    additional_providers = []
    if ctx.attr.maven_coordinates:
        unpacked = unpack_coordinates(ctx.attr.maven_coordinates)

        additional_providers.append(
            PackageInfo(
                type = "jvm_import",
                label = ctx.label,
                package_url = ctx.attr.maven_url,
                package_version = unpacked.version,
                package_name = to_external_form(ctx.attr.maven_coordinates),
                purl = to_purl(ctx.attr.maven_coordinates, scheme_and_host(ctx.attr.maven_url)),
            ),
        )

    deps = [
        dep[JavaInfo]
        for dep in ctx.attr.deps
        if JavaInfo in dep
    ]

    # Bazel computes the reduced compile-time classpath of a Java target from
    # the `.jdeps` files of its direct dependencies (see
    # `--experimental_java_classpath`). Without one, javac falls back to the
    # full classpath whenever the API of an imported jar exposes types from its
    # dependencies, e.g. as supertypes of its public classes.
    #
    # List the transitive closure rather than the direct dependencies only, as
    # these types often come from further down the dependency tree, e.g. the
    # messages of `io.grpc:grpc-services` extend `GeneratedMessageV3` from
    # `com.google.protobuf:protobuf-java`, a dependency of `io.grpc:grpc-protobuf`.
    # The tradeoff is that a direct dependency on an imported jar keeps its
    # whole closure on the reduced classpath, even the jars that are not needed
    # to compile against it. Narrowing it down would require inspecting the
    # class files of the jar and its dependencies.
    compile_jdeps = _write_compile_jdeps(ctx, java_runtime, deps)

    return [
        DefaultInfo(
            files = depset([outjar]),
        ),
        JavaInfo(
            compile_jar = compilejar,
            output_jar = outjar,
            source_jar = srcjar,
            deps = deps,
            neverlink = ctx.attr.neverlink,
            compile_jdeps = compile_jdeps,
        ),
    ] + additional_providers

jvm_import = rule(
    attrs = {
        "jars": attr.label_list(
            doc = "Deprecated. Scheduled for removal in `@rules_jvm_external` 7.0.",
            allow_files = True,
            cfg = "target",
        ),
        "jar": attr.label(
            allow_single_file = True,
            cfg = "target",
        ),
        "raw_import": attr.label(
            doc = "Internal: reuse an already-processed jvm_import target's jars to break Maven dependency cycles.",
            providers = [JavaInfo],
        ),
        "canonical_name": attr.string(
            doc = "Internal: target name in the same package to stamp into Target-Label when backing a cyclic public target.",
        ),
        "srcjar": attr.label(
            allow_single_file = True,
            cfg = "target",
        ),
        "deps": attr.label_list(
            default = [],
            providers = [JavaInfo],
        ),
        "neverlink": attr.bool(
            default = False,
        ),
        "maven_coordinates": attr.string(
            doc = "The maven coordinates that the `jar` can be downloaded from.",
        ),
        "maven_url": attr.string(
            doc = "URL from where `jar` will be downloaded from.",
        ),
        "_add_jar_manifest_entry": attr.label(
            allow_single_file = True,
            cfg = "exec",
            default = "//private/tools/java/com/github/bazelbuild/rules_jvm_external/jar:AddJarManifestEntry_deploy.jar",
        ),
        "_java_runtime": attr.label(
            default = "@rules_java//toolchains:current_java_runtime",
            providers = [java_common.JavaRuntimeInfo],
            cfg = "exec",
        ),
        "_write_jdeps": attr.label(
            allow_single_file = True,
            cfg = "exec",
            default = "//private/tools/java/com/github/bazelbuild/rules_jvm_external/jar:WriteJdeps_deploy.jar",
        ),
        "_stamp_manifest": attr.label(
            default = "@rules_jvm_external//settings:stamp_manifest",
        ),
    },
    implementation = _jvm_import_impl,
    provides = [JavaInfo],
)
