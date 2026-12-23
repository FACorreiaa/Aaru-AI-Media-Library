// For update-dependencies.sh.
allprojects {
    // Everything any configuration could ask for, so that each file gets a checksum.
    tasks.register("resolveEverything") {
        notCompatibleWithConfigurationCache("runs once, by hand")
        doLast {
            configurations.filter { it.isCanBeResolved }.forEach {
                runCatching { it.incoming.artifactView { lenient(true) }.artifacts.artifactFiles.files }
            }
        }
    }
    // The one tool with a build per system: CI is Linux, a developer's machine may not be.
    tasks.register("resolveAapt2") {
        notCompatibleWithConfigurationCache("runs once, by hand")
        doLast {
            val version = providers.gradleProperty("aapt2").get()
            listOf("linux", "osx", "windows").forEach {
                val tool = dependencies.create("com.android.tools.build:aapt2:$version:$it")
                configurations.detachedConfiguration(tool).files
            }
        }
    }
}
