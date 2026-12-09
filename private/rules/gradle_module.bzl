"""Gradle module metadata for `java_export`."""

def _gradle_module_impl(ctx):
    module = ctx.actions.declare_file(ctx.label.name + ".module")
    optional = [ctx.file.sources, ctx.file.javadoc, ctx.file.test_fixtures_pom, ctx.file.test_fixtures_artifact]
    ctx.actions.run(
        executable = ctx.executable._generator,
        arguments = [
            ctx.expand_make_variables("coordinates", ctx.attr.coordinates, ctx.var),
            ctx.file.pom.path,
            ctx.file.artifact.path,
        ] + [f.path if f else "" for f in optional] + [module.path],
        inputs = [ctx.file.pom, ctx.file.artifact] + [f for f in optional if f],
        outputs = [module],
        mnemonic = "GradleModule",
        progress_message = "Writing Gradle module metadata for %{label}",
    )
    return [DefaultInfo(files = depset([module]))]

gradle_module = rule(
    _gradle_module_impl,
    doc = "Writes `<name>.module`, the Gradle module metadata for a `java_export`.",
    attrs = {
        "coordinates": attr.string(mandatory = True),
        "pom": attr.label(allow_single_file = True, mandatory = True),
        "artifact": attr.label(allow_single_file = True, mandatory = True),
        "sources": attr.label(allow_single_file = True),
        "javadoc": attr.label(allow_single_file = True),
        "test_fixtures_pom": attr.label(allow_single_file = True),
        "test_fixtures_artifact": attr.label(allow_single_file = True),
        "_generator": attr.label(
            executable = True,
            cfg = "exec",
            default = "//private/tools/java/com/github/bazelbuild/rules_jvm_external/maven:GradleModuleGenerator",
        ),
    },
)
