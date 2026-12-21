"""ADBC drivers' native libraries, pinned (2026-12-21, the user: "Yes, add it", of PostgreSQL's;
docs/designs/2026-12-20-any-database-through-adbc.md): each driver as its vendor publishes it, an archive a platform, by
content. A driver more is an entry of DRIVERS more. A test names one by @adbc_drivers//:<driver> and gives it its path as
-Dlegend.adbc.<database>.rlocation (tools/junit/JUnitMain.java); nothing lite ships carries one yet.
"""

_PYPI = "https://files.pythonhosted.org/packages/"

DRIVERS = {
    # Apache Arrow ADBC's, of its release 25: a wheel is the one form it is published in for every platform, and its
    # Python is not read. Apache-2.0; libpq and OpenSSL are linked into it, their licences in its LICENSE.txt. Linux's
    # names no symbol past glibc 2.25 (measured 2026-12-21); Windows' asks for Microsoft's C++ runtime. Windows on Arm's is
    # used by no test yet: no embedded Postgres is pinned for it (tools/postgres/postgres.bzl).
    "postgresql": struct(
        version = "1.13.0",
        library = "adbc_driver_postgresql/libadbc_driver_postgresql.so",
        licences = [
            "adbc_driver_postgresql-1.13.0.dist-info/licenses/LICENSE.txt",
            "adbc_driver_postgresql-1.13.0.dist-info/licenses/NOTICE.txt",
        ],
        archives = {
            "linux_aarch64": (
                _PYPI + "a8/07/3c6c59a60fb423df8e5912f6442c1c2a0a966d5a0b8dc82de0807b8256d2/adbc_driver_postgresql-1.13.0-py3-none-manylinux_2_26_aarch64.manylinux_2_28_aarch64.whl",
                "sha256-8vPFEHb8J7p2i60txMw4iGVaxxlHOqfZM7KBOGBJEBQ=",
            ),
            "linux_x86_64": (
                _PYPI + "37/6b/dd22c016305e84b8b9959784e77bbd20c454bd82463dc8de5a839abde206/adbc_driver_postgresql-1.13.0-py3-none-manylinux_2_26_x86_64.manylinux_2_28_x86_64.whl",
                "sha256-qGgZunx5sdBnxKU0Q1i000a6tY6IjXh57Ssl2XzFm6E=",
            ),
            "macos_arm64": (
                _PYPI + "04/2f/79e0e9b471293320a79805a6dd77199ceaf8d73789dce35af5959b2db778/adbc_driver_postgresql-1.13.0-py3-none-macosx_11_0_arm64.whl",
                "sha256-eYGufF7Ne6TGSc0AqW6Bzw45R10/pHKQHF/Rm06d5Kg=",
            ),
            "macos_x86_64": (
                _PYPI + "25/3c/9f62b28e0a61e0af885e5e7271a78fc899dac3e9641c42aab01f7fe716bb/adbc_driver_postgresql-1.13.0-py3-none-macosx_10_15_x86_64.whl",
                "sha256-Ev1kv27BZwXTDSbDisLMR/6McAasKQLEMjTWHLauikM=",
            ),
            "windows_aarch64": (
                _PYPI + "21/d6/7e0176a984252e22f1428b8e9d5cce9b201ad521f424be40f2ac048fb37c/adbc_driver_postgresql-1.13.0-py3-none-win_arm64.whl",
                "sha256-7XcP3fi1/t+Y42tygiTxpd88Dh2q6hq8b+tBp2XHqnk=",
            ),
            "windows_x86_64": (
                _PYPI + "82/8f/519def2e78e435139de9de645933cfcfe38ca997193d5d23365406d228b8/adbc_driver_postgresql-1.13.0-py3-none-win_amd64.whl",
                "sha256-yXoLcecgW3qsf4vNhaQSgO9W4teIEQ0lcsUqw9RH4l0=",
            ),
        },
    ),
}

def _adbc_driver_impl(rctx):
    rctx.download_and_extract(url = rctx.attr.url, integrity = rctx.attr.integrity, type = "zip")
    rctx.file("BUILD.bazel", """\
# {driver}'s ADBC driver {version} for {platform} (tools/adbc/drivers.bzl): its library alone, and its licences.
package(default_visibility = ["//visibility:public"])

filegroup(
    name = "library",
    srcs = ["{library}"],
)

filegroup(
    name = "licences",
    srcs = {licences},
)
""".format(
        driver = rctx.attr.driver,
        library = rctx.attr.library,
        licences = rctx.attr.licences,
        platform = rctx.attr.platform,
        version = rctx.attr.version,
    ))

adbc_driver = repository_rule(
    implementation = _adbc_driver_impl,
    doc = "One driver's archive for one platform, unpacked (the platform is an attribute, never the host's).",
    attrs = {
        "driver": attr.string(mandatory = True),
        "integrity": attr.string(mandatory = True),
        "library": attr.string(mandatory = True),
        "licences": attr.string_list(mandatory = True),
        "platform": attr.string(mandatory = True),
        "url": attr.string(mandatory = True),
        "version": attr.string(mandatory = True),
    },
)

def _adbc_drivers_hub_impl(rctx):
    build = """\
# This platform's build of each ADBC driver (tools/adbc/drivers.bzl), chosen through //tools/platforms; skipped as
# incompatible where its vendor publishes none.
package(default_visibility = ["//visibility:public"])
"""
    for driver, platforms in sorted(rctx.attr.drivers.items()):
        chosen = "".join([
            '        "@@//tools/platforms:{p}": "@adbc_driver_{d}_{p}//:library",\n'.format(d = driver, p = p)
            for p in sorted(platforms)
        ])
        compatible = "".join(['        "@@//tools/platforms:{p}": [],\n'.format(p = p) for p in sorted(platforms)])
        build += """
alias(
    name = "{driver}",
    actual = select({{
{chosen}    }}, no_match_error = "no {driver} ADBC driver is pinned for this platform (tools/adbc/drivers.bzl)"),
    target_compatible_with = select({{
{compatible}        "//conditions:default": ["@platforms//:incompatible"],
    }}),
)
""".format(driver = driver, chosen = chosen, compatible = compatible)
    rctx.file("BUILD.bazel", build)

adbc_drivers_hub = repository_rule(
    implementation = _adbc_drivers_hub_impl,
    doc = "@adbc_drivers: an alias a driver to its platform repositories, by //tools/platforms.",
    attrs = {"drivers": attr.string_list_dict(mandatory = True)},
)
