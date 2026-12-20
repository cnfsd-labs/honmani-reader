import groovy.json.JsonSlurper
import java.io.File
import javax.inject.Inject
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.FileSystemOperations
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.process.ExecOperations

/**
 * Builds ッツ Ebook Reader from the submodule (needs Node.js and pnpm, versions as in ttu's CI)
 * and copies it into generated assets under `ttu/`.
 *
 * The build runs in a copy of the submodule with the patches in
 * `third_party/patches/ttu-ebook-reader` applied, so the submodule itself stays pristine. ttu's bundled web fonts (~150 MB) are left
 * out; ttu-defaults.js points ttu at the system's CJK fonts instead. The service worker is left
 * out because the app serves every file locally.
 *
 * For the app's licences screen it also writes `licenses/ttu.txt` (ttu's own licence) and
 * `licenses/ttu-libraries.txt`: the libraries that end up in ttu's bundle, found through source
 * maps of the build (which are not shipped), with their licence texts.
 */
abstract class BuildTtuTask : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val sources: ConfigurableFileCollection

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.NAME_ONLY)
    abstract val patches: ConfigurableFileCollection

    @get:Internal
    abstract val ttuDir: DirectoryProperty

    @get:Internal
    abstract val workDir: DirectoryProperty

    @get:Input
    abstract val basePath: Property<String>

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @get:Inject
    abstract val execOperations: ExecOperations

    @get:Inject
    abstract val fileSystemOperations: FileSystemOperations

    @TaskAction
    fun build() {
        val root = ttuDir.get().asFile
        check(root.resolve("package.json").isFile) {
            "ッツ Ebook Reader sources not found in $root. Run: git submodule update --init"
        }
        val work = workDir.get().asFile

        // Fresh sources each run; installed dependencies are kept to make reinstalls fast.
        fileSystemOperations.sync {
            from(root) {
                exclude("**/node_modules/**", "apps/web/build/**", "**/.svelte-kit/**", ".git")
            }
            into(work)
            preserve { include("**/node_modules/**") }
        }

        for (patch in patches.files.sortedBy { it.name }) {
            execOperations.exec {
                workingDir = work
                // Without a ceiling, git would treat the work dir as part of this repository
                // and silently skip every path in the patch.
                environment("GIT_CEILING_DIRECTORIES", work.parentFile.absolutePath)
                commandLine("git", "apply", "--whitespace=nowarn", patch.absolutePath)
            }
        }

        val pnpm = if (System.getProperty("os.name").startsWith("Windows")) "pnpm.cmd" else "pnpm"
        try {
            execOperations.exec {
                workingDir = work
                commandLine(pnpm, "install", "--frozen-lockfile")
            }
        } catch (e: Exception) {
            throw GradleException(
                "Building ッツ Ebook Reader needs pnpm and Node.js on PATH (see README).",
                e,
            )
        }
        execOperations.exec {
            workingDir = work.resolve("apps/web")
            environment("VITE_BASE_PATH", basePath.get())
            // Hidden source maps: the bundle doesn't point to them; they only name the libraries.
            commandLine(pnpm, "build", "--sourcemap", "hidden")
        }

        val build = work.resolve("apps/web/build")
        fileSystemOperations.sync {
            from(build)
            into(outputDir.dir("ttu"))
            exclude("**/*.woff", "**/*.woff2", "service-worker.js", "**/*.map")
        }
        val licenses = outputDir.dir("licenses").get().asFile.apply { mkdirs() }
        root.resolve("LICENSE").copyTo(licenses.resolve("ttu.txt"), overwrite = true)
        licenses.resolve("ttu-libraries.txt").writeText(bundledLibraries(build, work))
    }

    /**
     * The libraries in the bundle at [build], each with its licence, from the bundle's source maps.
     * Their paths are relative to SvelteKit's intermediate output, so they are read from their
     * `node_modules/` part, which pnpm keeps at the root of [work].
     */
    private fun bundledLibraries(build: File, work: File): String {
        val packageRoot = Regex("node_modules/.*node_modules/(?:@[^/]+/)?[^/]+/|node_modules/(?:@[^/]+/)?[^/]+/")
        val roots = sortedSetOf<String>()
        build.walkTopDown().filter { it.name.endsWith(".map") }.forEach { map ->
            val sources = (JsonSlurper().parse(map) as Map<*, *>)["sources"] as? List<*> ?: return@forEach
            for (source in sources.filterIsInstance<String>()) {
                val modules = source.indexOf("node_modules/").takeIf { it >= 0 } ?: continue
                packageRoot.find(source.substring(modules))?.let { roots += it.value }
            }
        }
        check(roots.isNotEmpty()) { "No libraries found in the source maps of $build" }
        val entries = roots.map { root ->
            listOf(work, work.resolve("apps/web")).map { it.resolve(root) }.firstOrNull { it.resolve("package.json").isFile }
                ?: throw GradleException("No package.json for $root in $work")
        }.map { root ->
            val manifest = JsonSlurper().parse(root.resolve("package.json")) as Map<*, *>
            val name = manifest["name"].toString()
            val author = when (val value = manifest["author"]) {
                is Map<*, *> -> value["name"]?.toString()
                null -> null
                else -> value.toString()
            }
            val licenseFile = root.listFiles().orEmpty()
                .filter { it.isFile }
                .firstOrNull { file -> listOf("license", "licence", "copying").any { file.name.lowercase().startsWith(it) } }
            // zip.js has no licence file; its notice heads its source.
            val text = licenseFile?.readText()
                ?: root.resolve("index.js").takeIf { it.isFile }?.readText()
                    ?.let { Regex("""/\*([\s\S]*?Copyright[\s\S]*?)\*/""").find(it)?.groupValues?.get(1)?.trimIndent() }
                ?: listOfNotNull("${manifest["license"]} licence", author?.let { "Copyright: $it" }).joinToString("\n")
            Library(name, manifest["version"].toString(), manifest["license"].toString().removeSurrounding("(", ")"), text.trim())
        }.distinctBy { it.name to it.version }
        val separator = "\n\n" + "-".repeat(40) + "\n\n"
        return entries.joinToString(separator) { "${it.name} ${it.version} (${it.license})\n\n${it.text}" } + "\n"
    }

    private data class Library(val name: String, val version: String, val license: String, val text: String)
}
