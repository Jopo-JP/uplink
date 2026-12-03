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

    swaps["minecraft"] = "\"${current.version}\";"
}

// Web UI: built once with pnpm and bundled into every target's jar under `uplink-web/`, with a
// file list the mod reads at runtime. `-Puplink.skipWeb=true` builds jars without the UI (the API
// still works); CI and releases always include it.
val skipWeb = providers.gradleProperty("uplink.skipWeb").map { it.toBoolean() }.orElse(false)

val buildWeb by tasks.registering(Exec::class) {
    group = "build"
    description = "Builds the web UI with pnpm (needs `pnpm install` once)."
    val skip = skipWeb
    onlyIf { !skip.get() }
    workingDir = rootDir
    commandLine("pnpm", "--filter", "@uplink/web", "build")
    inputs.dir("web/src")
    inputs.files(
        "web/package.json",
        "web/index.html",
        "web/vite.config.ts",
        "web/tsconfig.json",
        "pnpm-lock.yaml",
    )
    outputs.dir("web/dist")
}

val webBundle by tasks.registering(Sync::class) {
    group = "build"
    description = "Copies the built web UI into build/web-bundle/uplink-web with a file list."
    val dist = layout.projectDirectory.dir("web/dist")
    val bundle = layout.buildDirectory.dir("web-bundle/uplink-web")
    dependsOn(buildWeb)
    from(dist)
    into(bundle)
    val skip = skipWeb
    onlyIf { !skip.get() }
    doLast {
        val root = bundle.get().asFile
        val files = root.walkTopDown()
            .filter { it.isFile && it.name != "files.txt" }
            .map { it.relativeTo(root).invariantSeparatorsPath }
            .sorted()
            .toList()
        check("index.html" in files) { "web/dist has no index.html; did the web build run?" }
        root.resolve("files.txt").writeText(files.joinToString("\n", postfix = "\n"))
    }
}
