package icedamericano.tooling.zed

import icedamericano.tooling.color.contrast
import icedamericano.tooling.ghostty.renderGhosttyTheme
import icedamericano.tooling.jetbrains.editorSchemeDerivations
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

class ZedGeneratorTest {
    @org.junit.jupiter.api.io.TempDir lateinit var directory: Path

    private fun fixture(): JsonObject =
        Json.parseToJsonElement(
            checkNotNull(javaClass.getResourceAsStream("/iced-americano.json"))
                .bufferedReader()
                .use { it.readText() }
        ) as JsonObject

    private fun palette(root: JsonObject = fixture()): Map<String, String> =
        (root.getValue("colors") as JsonObject).mapValues {
            (it.value as JsonPrimitive).content.uppercase()
        }

    private fun withColor(root: JsonObject, token: String, value: JsonElement?): JsonObject {
        val colors = (root.getValue("colors") as JsonObject).toMutableMap()
        if (value == null) colors.remove(token) else colors[token] = value
        return JsonObject(root + ("colors" to JsonObject(colors)))
    }

    private fun style(root: JsonObject = fixture()): JsonObject {
        val theme = Json.parseToJsonElement(renderZedTheme(root)) as JsonObject
        val themes = theme.getValue("themes") as JsonArray
        assertEquals(1, themes.size)
        return (themes.single() as JsonObject).getValue("style") as JsonObject
    }

    private fun JsonObject.color(key: String): String = (getValue(key) as JsonPrimitive).content

    @Test
    fun themeIsASingleLightTheme() {
        val theme = Json.parseToJsonElement(renderZedTheme(fixture())) as JsonObject
        assertEquals(ZED_THEME_NAME, (theme.getValue("name") as JsonPrimitive).content)
        val entry = (theme.getValue("themes") as JsonArray).single() as JsonObject
        assertEquals(ZED_THEME_NAME, (entry.getValue("name") as JsonPrimitive).content)
        assertEquals("light", (entry.getValue("appearance") as JsonPrimitive).content)
    }

    @Test
    fun editorInksMatchJetBrains() {
        val colors = resolveZedColors(palette())
        for ((name, attribute) in
            listOf(
                "typeName" to "DEFAULT_CLASS_NAME",
                "cyan" to "DEFAULT_OPERATION_SIGN",
                "magenta" to "DEFAULT_CONSTANT",
            )) {
            val jetbrains =
                editorSchemeDerivations
                    .getValue("attributes.$attribute.FOREGROUND")
                    .resolve(palette())
            assertEquals(jetbrains.uppercase(), colors[name], name)
        }
    }

    @Test
    fun syntaxColorsReachAaContrastOnBase() {
        val style = style()
        val base = palette().getValue("base")
        // Punctuation and predictive (ghost) text are intentionally faint.
        val decorative =
            setOf("punctuation", "punctuation.delimiter", "punctuation.bracket", "predictive")
        val syntax = style.getValue("syntax") as JsonObject
        for ((capture, value) in syntax) {
            if (capture in decorative) continue
            val color = (value as JsonObject).color("color")
            val ratio = contrast(color, base)
            assertTrue(ratio >= 4.5, "$capture ($color) on base: $ratio")
        }
    }

    @Test
    fun uiTextRolesReachAaContrastOnCrust() {
        val style = style()
        val crust = palette().getValue("crust")
        val roles =
            listOf(
                "text",
                "text.muted",
                "text.accent",
                "icon",
                "link_text.hover",
                "conflict",
                "created",
                "deleted",
                "modified",
                "renamed",
                "info",
                "warning",
                "error",
                "success",
                "version_control.added",
                "version_control.deleted",
                "version_control.modified",
                "version_control.renamed",
                "version_control.conflict",
            )
        for (role in roles) {
            val ratio = contrast(style.color(role), crust)
            assertTrue(ratio >= 4.5, "$role (${style.color(role)}) on crust: $ratio")
        }
        // Placeholders sit on Base and Mantle inputs.
        val placeholder = style.color("text.placeholder")
        assertTrue(contrast(placeholder, palette().getValue("base")) >= 4.5)
        for (vim in listOf("normal", "insert", "visual", "replace")) {
            val ratio =
                contrast(style.color("vim.$vim.foreground"), style.color("vim.$vim.background"))
            assertTrue(ratio >= 4.5, "vim.$vim: $ratio")
        }
    }

    @Test
    fun opacitySuffixMatchesWhiskers() {
        val colors = mapOf("blue" to "#1D62ED")
        assertEquals("#1D62ED", resolveZedColor("blue", colors))
        assertEquals("#1D62ED4D", resolveZedColor("blue/30", colors))
        assertEquals("#1D62ED14", resolveZedColor("blue/08", colors))
        assertFailsWith<IllegalArgumentException> { resolveZedColor("missing", colors) }
    }

    @Test
    fun ansiMatchesGhostty() {
        val root = withColor(fixture(), "blue", JsonPrimitive("#aabbcc"))
        val ghostty =
            renderGhosttyTheme(root, "1.0.0")
                .lineSequence()
                .filter { it.startsWith("palette = ") }
                .map { it.substringAfterLast('=') }
                .toList()
        val style = style(root)
        val names = listOf("black", "red", "green", "yellow", "blue", "magenta", "cyan", "white")
        assertEquals(ghostty.take(8), names.map { style.color("terminal.ansi.$it") })
        assertEquals(ghostty.drop(8), names.map { style.color("terminal.ansi.bright_$it") })
        assertEquals(ghostty.take(8), names.map { style.color("terminal.ansi.dim_$it") })
        assertEquals("#AABBCC", style.color("terminal.ansi.blue"))
    }

    @Test
    fun nullKeysStayNull() {
        val style = style()
        assertEquals(JsonNull, style.getValue("scrollbar.thumb.border"))
        val comment = (style.getValue("syntax") as JsonObject).getValue("comment") as JsonObject
        assertEquals("italic", (comment.getValue("font_style") as JsonPrimitive).content)
        assertEquals(JsonNull, comment.getValue("font_weight"))
    }

    @Test
    fun manifestCarriesReleaseVersion() {
        val manifest = renderZedManifest("1.2.3")
        assertTrue("id = \"$ZED_EXTENSION_ID\"\n" in manifest, manifest)
        assertTrue("version = \"1.2.3\"\n" in manifest, manifest)
        assertTrue(manifest.endsWith("\n"))
        for (release in listOf("", "1.2", "1.2.3\nid = \"x\"")) {
            assertFailsWith<IllegalArgumentException> { renderZedManifest(release) }
        }
    }

    @Test
    fun outputIsStablePrettyJson() {
        val output = renderZedTheme(fixture())
        assertTrue(output.startsWith("{\n  \"\$schema\": "), output.take(40))
        assertTrue(output.endsWith("}\n"))
        assertEquals(output, renderZedTheme(fixture()))
    }

    @Test
    fun missingCurrentAndStaleChecksDoNotWrite() {
        val source = directory.resolve("palette.json")
        val output = directory.resolve("nested/zed")
        val root = fixture()
        Files.writeString(source, root.toString())
        assertEquals(ZedCheckResult.MISSING, checkZed(source, output, "1.0.0"))
        assertFalse(Files.exists(output))
        generateZed(source, output, "1.0.0")
        assertTrue(Files.exists(output.resolve(ZED_THEME_FILE)))
        assertEquals(ZedCheckResult.CURRENT, checkZed(source, output, "1.0.0"))
        assertEquals(ZedCheckResult.STALE, checkZed(source, output, "1.0.1"))
        val previous = Files.readAllBytes(output.resolve(ZED_THEME_FILE))
        Files.writeString(source, withColor(root, "blue", JsonPrimitive("#112233")).toString())
        assertEquals(ZedCheckResult.STALE, checkZed(source, output, "1.0.0"))
        assertContentEquals(previous, Files.readAllBytes(output.resolve(ZED_THEME_FILE)))
        Files.delete(output.resolve(ZED_MANIFEST_FILE))
        assertEquals(ZedCheckResult.MISSING, checkZed(source, output, "1.0.0"))
    }

    @Test
    fun invalidPalettePreservesOutput() {
        val root = fixture()
        val source = directory.resolve("palette.json")
        val theme = directory.resolve(ZED_THEME_FILE)
        Files.createDirectories(theme.parent)
        val original = "existing output\n".toByteArray()
        Files.write(theme, original)
        val invalid = mutableListOf(JsonNull, JsonObject(emptyMap()))
        for (token in listOf("blue", "crust", "rosewater")) {
            for (value in listOf(null, JsonNull, JsonPrimitive(42), JsonPrimitive("#123"))) {
                invalid.add(withColor(root, token, value))
            }
        }
        for (content in invalid.map { it.toString() } + "{") {
            Files.writeString(source, content)
            assertFailsWith<IllegalArgumentException> { generateZed(source, directory, "1.0.0") }
            assertFailsWith<IllegalArgumentException> { checkZed(source, directory, "1.0.0") }
            assertContentEquals(original, Files.readAllBytes(theme))
        }
        Files.delete(source)
        assertFailsWith<IOException> { generateZed(source, directory, "1.0.0") }
    }

    @Test
    fun directoryOutputsAreRejected() {
        val source = directory.resolve("palette.json")
        Files.writeString(source, fixture().toString())
        Files.createDirectories(directory.resolve(ZED_MANIFEST_FILE))
        assertFailsWith<IOException> { generateZed(source, directory, "1.0.0") }
    }
}
