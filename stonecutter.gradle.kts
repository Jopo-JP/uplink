stonecutter active "1.20.1-forge"

stonecutter parameters {
    val (_, loader) = current.project.split('-', limit = 2)

    properties {
        tags(current.version, loader)
    }

    // Enables `//? if fabric {` / `forge` / `neoforge` conditions in sources.
    constants {
        match(loader, "fabric", "forge", "neoforge")
    }

    swaps["mod_version"] = "\"${properties["mod.version"]}\";"
    swaps["minecraft"] = "\"${current.version}\";"
}
