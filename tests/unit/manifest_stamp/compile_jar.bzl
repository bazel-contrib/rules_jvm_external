"""Exposes the compile jar of a Java target, which is where `jvm_import` stamps `Target-Label`."""

load("@rules_java//java/common:java_info.bzl", "JavaInfo")

def _compile_jar_impl(ctx):
    return DefaultInfo(
        files = depset([output.compile_jar for output in ctx.attr.dep[JavaInfo].java_outputs]),
    )

compile_jar = rule(
    implementation = _compile_jar_impl,
    attrs = {
        "dep": attr.label(
            mandatory = True,
            providers = [JavaInfo],
        ),
    },
)
