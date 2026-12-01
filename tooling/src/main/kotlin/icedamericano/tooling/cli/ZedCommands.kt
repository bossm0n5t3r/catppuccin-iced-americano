package icedamericano.tooling.cli

import icedamericano.tooling.zed.ZedCheckResult
import icedamericano.tooling.zed.checkZed
import icedamericano.tooling.zed.generateZed
import java.io.PrintWriter
import java.nio.file.Path

internal fun runZedGeneration(args: Array<String>, error: PrintWriter): Int {
    var palette = Path.of("palette/iced-americano.json")
    var output = Path.of("ports/zed")
    var release: String? = null
    var check = false
    var index = 1
    while (index < args.size) {
        val argument = args[index]
        when (val option = argument.substringBefore('=')) {
            "--check" -> {
                require(argument == "--check") { "--check does not take a value" }
                check = true
            }
            "--palette",
            "--output-dir",
            "--release" -> {
                val value =
                    if ('=' in argument) argument.substringAfter('=')
                    else {
                        index++
                        require(index < args.size && !args[index].startsWith("--")) {
                            "$option requires a value"
                        }
                        args[index]
                    }
                when (option) {
                    "--palette" -> palette = Path.of(value)
                    "--output-dir" -> output = Path.of(value)
                    else -> release = value
                }
            }
            else -> throw IllegalArgumentException("Unknown generation option: $argument")
        }
        index++
    }
    // The release version lives in gradle.properties; the Gradle tasks pass it in.
    val version = requireNotNull(release) { "--release is required" }
    if (!check) {
        generateZed(palette, output, version)
        return 0
    }
    return when (checkZed(palette, output, version)) {
        ZedCheckResult.CURRENT -> 0
        ZedCheckResult.MISSING -> {
            error.println("Missing generated Zed extension files in: $output")
            1
        }
        ZedCheckResult.STALE -> {
            error.println("Stale generated Zed extension files in: $output")
            1
        }
    }
}
