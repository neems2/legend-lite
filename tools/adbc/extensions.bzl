"""The ADBC drivers' repositories: one a driver and platform, fetched only where it is used, and the hub."""

load(":drivers.bzl", "DRIVERS", "adbc_driver", "adbc_drivers_hub")

def _adbc_drivers_impl(module_ctx):
    for driver, pin in DRIVERS.items():
        for platform, (url, integrity) in pin.archives.items():
            adbc_driver(
                name = "adbc_driver_%s_%s" % (driver, platform),
                driver = driver,
                integrity = integrity,
                library = pin.library,
                licences = pin.licences,
                platform = platform,
                url = url,
                version = pin.version,
            )
    adbc_drivers_hub(
        name = "adbc_drivers",
        drivers = {driver: pin.archives.keys() for driver, pin in DRIVERS.items()},
    )
    return module_ctx.extension_metadata(reproducible = True)

adbc_drivers = module_extension(implementation = _adbc_drivers_impl)
