package icedamericano.tooling.zed

import icedamericano.tooling.ghostty.ansiPalette
import icedamericano.tooling.ghostty.ansiPaletteTokens
import icedamericano.tooling.jetbrains.Darken
import icedamericano.tooling.jetbrains.Derivation
import icedamericano.tooling.jetbrains.Mix
import java.io.IOException
import java.nio.file.Files
import java.nio.file.NoSuchFileException
import java.nio.file.Path
import kotlin.math.roundToInt
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

const val ZED_THEME_NAME = "Iced Americano"
const val ZED_EXTENSION_ID = "catppuccin-iced-americano"
const val ZED_THEME_FILE = "themes/catppuccin-iced-americano-zed.json"
const val ZED_MANIFEST_FILE = "extension.toml"

// Port-specific colors derived from palette tokens, resolved in order so a derivation can use
// earlier ones. Editor inks match the JetBrains editor scheme. UI inks keep their OKLCH hue and
// darken to 4.5:1 on Crust, the darkest surface they appear on (tab, title and status bars), so
// they also pass on Base and Mantle.
internal val derivedColors: Map<String, Derivation> =
    linkedMapOf(
        "typeName" to Darken("yellow", "base", 4.8),
        "cyan" to Darken("sky", "base", 4.5),
        "magenta" to Darken("pink", "base", 4.5),
        // The JetBrains added-file color passes only on Mantle; tabs and bars use Crust.
        "addedFile" to Mix("green", "yellow", 0.75),
        "addedInk" to Darken("addedFile", "crust", 4.5),
        "blueInk" to Darken("blue", "crust", 4.5),
        "yellowInk" to Darken("yellow", "crust", 4.5),
        "peachInk" to Darken("peach", "crust", 4.5),
        "skyInk" to Darken("sky", "crust", 4.5),
        // Catppuccin for Zed lowers Mantle's lightness for elevated buttons and inactive tabs;
        // mixing toward Surface0 keeps the same steps with palette colors.
        "buttonBackground" to Mix("surface0", "crust", 0.25),
        "inactiveTab" to Mix("surface0", "crust", 0.4),
        "rainbowRed" to Mix("text", "red", 0.6),
        "rainbowYellow" to Mix("text", "yellow", 0.6),
        "rainbowGreen" to Mix("text", "green", 0.6),
        "rainbowBlue" to Mix("text", "blue", 0.6),
        "rainbowMauve" to Mix("text", "mauve", 0.6),
    )

// Bracket and indent-guide colors, matching the JetBrains rainbow.
private val accents =
    listOf("rainbowRed", "rainbowYellow", "rainbowGreen", "rainbowBlue", "rainbowMauve")

// ANSI colors reuse the Ghostty contrast mixes; bright and dim colors repeat the normal ones,
// as in the Ghostty port.
private val ansiNames =
    listOf("black", "red", "green", "yellow", "blue", "magenta", "cyan", "white")

// UI colors follow Catppuccin for Zed (Latte) with Blue as the accent. A value is a palette token
// or derived color, optionally followed by /NN for NN% opacity; null leaves the key unset.
// Text roles whose Catppuccin color falls below 4.5:1 use the darkened inks instead.
private val styleRoles: List<Pair<String, String?>> =
    listOf(
        "vim.mode.text" to "base",
        "vim.normal.foreground" to "base",
        "vim.helix_normal.foreground" to "base",
        "vim.visual.foreground" to "base",
        "vim.helix_select.foreground" to "base",
        "vim.insert.foreground" to "base",
        "vim.visual_line.foreground" to "base",
        "vim.visual_block.foreground" to "base",
        "vim.replace.foreground" to "base",
        "vim.normal.background" to "blue",
        "vim.helix_normal.background" to "blue",
        "vim.visual.background" to "mauve",
        "vim.helix_select.background" to "mauve",
        "vim.insert.background" to "green",
        "vim.visual_line.background" to "mauve",
        "vim.visual_block.background" to "mauve",
        "vim.replace.background" to "red",
        "border" to "surface0",
        "border.variant" to "blue/08",
        "border.focused" to "blue",
        "border.selected" to "blue",
        "border.transparent" to "transparent",
        "border.disabled" to "overlay0",
        "elevated_surface.background" to "mantle",
        "surface.background" to "mantle",
        "background" to "buttonBackground",
        "element.background" to "crust",
        "element.hover" to "surface0",
        "element.active" to "surface2/30",
        "element.selected" to "surface0/30",
        "element.disabled" to "overlay0",
        "drop_target.background" to "blue/15",
        "ghost_element.background" to "transparent",
        "ghost_element.hover" to "surface1/30",
        "ghost_element.active" to "surface2/60",
        // Port-specific: list and tree rows use a Blue selection, as in the JetBrains port.
        "ghost_element.selected" to "blue/25",
        "ghost_element.disabled" to "overlay0",
        "text" to "text",
        "text.muted" to "subtext1",
        "text.placeholder" to "subtext0",
        "text.disabled" to "overlay1",
        "text.accent" to "blueInk",
        "icon" to "text",
        "icon.muted" to "subtext0",
        "icon.disabled" to "overlay0",
        "icon.placeholder" to "overlay1",
        "icon.accent" to "blue",
        "status_bar.background" to "crust",
        "title_bar.background" to "crust",
        "title_bar.inactive_background" to "mantle",
        "toolbar.background" to "base",
        "tab_bar.background" to "crust",
        "tab.inactive_background" to "inactiveTab",
        "tab.active_background" to "base",
        "search.match_background" to "blue/30",
        "search.active_match_background" to "red/30",
        "panel.background" to "mantle",
        "panel.focused_border" to "blue",
        "panel.indent_guide" to "surface0/60",
        "panel.indent_guide_active" to "surface2",
        "panel.indent_guide_hover" to "blue",
        "panel.overlay_background" to "mantle",
        "pane.focused_border" to "blue",
        "pane_group.border" to "surface0",
        "scrollbar.thumb.background" to "surface2/50",
        "scrollbar.thumb.hover_background" to "overlay0",
        "scrollbar.thumb.active_background" to null,
        "scrollbar.thumb.border" to null,
        "scrollbar.track.background" to "crust",
        "scrollbar.track.border" to "text/07",
        "minimap.thumb.background" to "blue/20",
        "minimap.thumb.hover_background" to "blue/40",
        "minimap.thumb.active_background" to "blue/60",
        "minimap.thumb.border" to null,
        "editor.foreground" to "text",
        "editor.background" to "base",
        "editor.gutter.background" to "base",
        "editor.subheader.background" to "mantle",
        "editor.active_line.background" to "text/07",
        "editor.highlighted_line.background" to null,
        "editor.line_number" to "overlay1",
        "editor.active_line_number" to "blue",
        "editor.invisible" to "overlay2/40",
        "editor.wrap_guide" to "surface2",
        "editor.active_wrap_guide" to "surface2",
        "editor.document_highlight.bracket_background" to "blue/09",
        "editor.document_highlight.read_background" to "subtext0/16",
        "editor.document_highlight.write_background" to "subtext0/16",
        "editor.indent_guide" to "surface0/60",
        "editor.indent_guide_active" to "surface2",
        "terminal.background" to "base",
        "terminal.ansi.background" to "base",
        "terminal.foreground" to "text",
        "terminal.dim_foreground" to "overlay1",
        "terminal.bright_foreground" to "text",
    ) +
        terminalRoles() +
        listOf(
            "link_text.hover" to "blueInk",
            "conflict" to "peachInk",
            "conflict.border" to "peachInk",
            "conflict.background" to "peach/15",
            "created" to "addedInk",
            "created.border" to "addedInk",
            "created.background" to "green/15",
            "deleted" to "red",
            "deleted.border" to "red",
            "deleted.background" to "red/15",
            "hidden" to "overlay0",
            "hidden.border" to "overlay0",
            "hidden.background" to "mantle",
            "hint" to "subtext0",
            "hint.border" to "surface2",
            "hint.background" to "mantle",
            "ignored" to "overlay0",
            "ignored.border" to "overlay0",
            "ignored.background" to "overlay0/15",
            // Port-specific: modified files are Blue, as in the JetBrains port.
            "modified" to "blueInk",
            "modified.border" to "blue",
            "modified.background" to "blue/15",
            "predictive" to "overlay0",
            "predictive.border" to "blue",
            "predictive.background" to "mantle",
            "renamed" to "skyInk",
            "renamed.border" to "sky",
            "renamed.background" to "sky/15",
            "info" to "blueInk",
            "info.border" to "blue",
            "info.background" to "blue/20",
            "warning" to "yellowInk",
            "warning.border" to "yellow",
            "warning.background" to "yellow/12",
            "error" to "red",
            "error.border" to "red",
            "error.background" to "red/12",
            "success" to "green",
            "success.border" to "green",
            "success.background" to "green/12",
            "unreachable" to "red",
            "unreachable.border" to "red",
            "unreachable.background" to "red/12",
            "version_control.added" to "addedInk",
            "version_control.deleted" to "red",
            "version_control.modified" to "blueInk",
            "version_control.renamed" to "skyInk",
            "version_control.conflict" to "peachInk",
            "version_control.conflict_marker.ours" to "green/20",
            "version_control.conflict_marker.theirs" to "blue/20",
            "version_control.ignored" to "overlay0",
            "debugger.accent" to "red",
            "editor.debugger_active_line.background" to "peach/07",
        )

private fun terminalRoles(): List<Pair<String, String?>> =
    ansiNames.indices.flatMap { index ->
        val name = ansiNames[index]
        listOf(
            "terminal.ansi.$name" to "ansi$index",
            "terminal.ansi.bright_$name" to "ansi${index + 8}",
            "terminal.ansi.dim_$name" to "ansi$index",
        )
    }

// Player 0 is the local cursor: the dark-roast Rosewater, as in the Ghostty port.
private val players =
    listOf(
        Triple("rosewater", "overlay2/30", "rosewater"),
        Triple("blue", "blue/30", "blue"),
        Triple("mauve", "mauve/30", "mauve"),
        Triple("sapphire", "sapphire/30", "sapphire"),
        Triple("green", "green/30", "green"),
        Triple("yellow", "yellow/30", "yellow"),
        Triple("peach", "peach/30", "peach"),
        Triple("red", "red/30", "red"),
    )

internal data class SyntaxStyle(
    val color: String,
    val italic: Boolean = false,
    val weight: Int? = null,
)

private fun style(color: String, italic: Boolean = false, weight: Int? = null) =
    SyntaxStyle(color, italic, weight)

// Captures follow Catppuccin for Zed. Roles shared with the JetBrains editor scheme take its
// colors: keywords Mauve, functions and numbers Blue, strings Green, comments Subtext0, types
// Caramel (darkened Yellow), constants Magenta (darkened Pink), operators and tags Cyan (darkened
// Sky), fields Rosewater and parameters Text. Other Catppuccin colors below 4.5:1 move to the
// JetBrains inks: Yellow and Peach to Caramel, Teal, Sky and Sapphire to Cyan, Pink to Magenta,
// Lavender to Blue, and Maroon and Flamingo to Rosewater. Headings use Blue, the accent.
internal val syntaxStyles: Map<String, SyntaxStyle> =
    linkedMapOf(
        "variable" to style("text"),
        "variable.builtin" to style("red"),
        "variable.parameter" to style("text"),
        "variable.member" to style("rosewater"),
        "variable.special" to style("red", italic = true),
        "constant" to style("magenta"),
        "constant.builtin" to style("magenta"),
        "constant.macro" to style("rosewater"),
        "module" to style("typeName", italic = true),
        "label" to style("cyan"),
        "string" to style("green"),
        "string.documentation" to style("cyan"),
        "string.regexp" to style("magenta"),
        "string.escape" to style("magenta"),
        "string.special" to style("magenta"),
        "string.special.path" to style("magenta"),
        "string.special.symbol" to style("rosewater"),
        "string.special.url" to style("rosewater", italic = true),
        "character" to style("cyan"),
        "character.special" to style("magenta"),
        "boolean" to style("typeName"),
        "number" to style("blue"),
        "number.float" to style("blue"),
        "tag" to style("cyan"),
        "tag.attribute" to style("typeName", italic = true),
        "tag.delimiter" to style("cyan"),
        "type" to style("typeName"),
        "type.builtin" to style("mauve", italic = true),
        "type.definition" to style("typeName"),
        "type.interface" to style("typeName", italic = true),
        "type.super" to style("typeName", italic = true),
        "attribute" to style("typeName"),
        "selector.pseudo" to style("typeName"),
        "property" to style("blue"),
        "function" to style("blue"),
        "function.builtin" to style("red"),
        "function.call" to style("blue"),
        "function.macro" to style("rosewater"),
        "function.method" to style("blue"),
        "function.method.call" to style("blue"),
        "constructor" to style("typeName"),
        "operator" to style("cyan"),
        "keyword" to style("mauve"),
        "keyword.modifier" to style("mauve"),
        "keyword.type" to style("mauve"),
        "keyword.coroutine" to style("mauve"),
        "keyword.function" to style("mauve"),
        "keyword.operator" to style("mauve"),
        "keyword.import" to style("mauve"),
        "keyword.repeat" to style("mauve"),
        "keyword.return" to style("mauve"),
        "keyword.debug" to style("mauve"),
        "keyword.exception" to style("mauve"),
        "keyword.conditional" to style("mauve"),
        "keyword.conditional.ternary" to style("mauve"),
        "keyword.directive" to style("magenta"),
        "keyword.directive.define" to style("magenta"),
        "keyword.export" to style("mauve"),
        "punctuation" to style("overlay2"),
        "punctuation.delimiter" to style("overlay2"),
        "punctuation.bracket" to style("overlay2"),
        "punctuation.special" to style("magenta"),
        "punctuation.special.symbol" to style("rosewater"),
        "punctuation.list_marker" to style("cyan"),
        "comment" to style("subtext0", italic = true),
        "comment.doc" to style("subtext0", italic = true),
        "comment.documentation" to style("subtext0", italic = true),
        "comment.info" to style("blue", italic = true),
        "comment.error" to style("red", italic = true),
        "comment.warning" to style("typeName", italic = true),
        "comment.warn" to style("typeName", italic = true),
        "comment.hint" to style("blue", italic = true),
        "comment.todo" to style("rosewater", italic = true),
        "comment.note" to style("rosewater", italic = true),
        "diff.plus" to style("green"),
        "diff.minus" to style("red"),
        "parameter" to style("text"),
        "field" to style("rosewater"),
        "namespace" to style("typeName", italic = true),
        "float" to style("blue"),
        "symbol" to style("rosewater"),
        "string.regex" to style("magenta"),
        "emphasis.strong" to style("rosewater", weight = 700),
        "emphasis" to style("rosewater", italic = true),
        "embedded" to style("rosewater"),
        "text.literal" to style("green"),
        "concept" to style("cyan"),
        "enum" to style("cyan", weight = 700),
        "function.decorator" to style("typeName"),
        "type.class.definition" to style("typeName", weight = 700),
        "hint" to style("subtext0", italic = true),
        "link_text" to style("blue"),
        "link_uri" to style("blue", italic = true),
        "parent" to style("typeName"),
        "predictive" to style("overlay0"),
        "predoc" to style("red"),
        "preproc" to style("magenta"),
        "primary" to style("rosewater"),
        "tag.doctype" to style("mauve"),
        "string.doc" to style("cyan", italic = true),
        "title" to style("blue", weight = 800),
        "variant" to style("magenta"),
    )

private val hexPattern = Regex("#[0-9a-fA-F]{6}")
private val paletteTokens =
    (styleRoles.mapNotNull { it.second } +
            players.flatMap { it.toList() } +
            syntaxStyles.values.map { it.color } +
            derivedColors.values.flatMap { derivation ->
                when (derivation) {
                    is Mix -> listOf(derivation.color, derivation.with)
                    is Darken -> listOf(derivation.color, derivation.on)
                    else -> emptyList()
                }
            })
        .map { it.substringBefore('/') }
        .filter { it != "transparent" && it !in derivedColors && !it.startsWith("ansi") }
        .plus(ansiPaletteTokens)
        .distinct()

@OptIn(ExperimentalSerializationApi::class)
private val prettyJson = Json {
    prettyPrint = true
    prettyPrintIndent = "  "
}

private fun validatedColors(document: JsonElement): Map<String, String> {
    val palette =
        document as? JsonObject ?: throw IllegalArgumentException("palette must be an object")
    val colors =
        palette["colors"] as? JsonObject
            ?: throw IllegalArgumentException("palette.colors must be an object")
    return paletteTokens.associateWith { token ->
        val field = "palette.colors.$token"
        val element = colors[token] ?: throw IllegalArgumentException("$field is required")
        val value = element as? JsonPrimitive
        require(value != null && value.isString) { "$field must be a #RRGGBB string" }
        require(hexPattern.matches(value.content)) { "$field must be #RRGGBB" }
        value.content.uppercase()
    }
}

// Palette colors plus derived colors, ANSI colors (ansi0 to ansi15) and transparency.
internal fun resolveZedColors(palette: Map<String, String>): Map<String, String> {
    val known = palette.toMutableMap()
    for ((name, derivation) in derivedColors) {
        known[name] = derivation.resolve(known).uppercase()
    }
    ansiPalette(palette).forEachIndexed { index, color -> known["ansi$index"] = color }
    known["transparent"] = "#00000000"
    return known
}

// Resolves "token" or "token/NN" (NN% opacity, as Whiskers' mod(opacity=0.NN)).
internal fun resolveZedColor(value: String, colors: Map<String, String>): String {
    val token = value.substringBefore('/')
    val color = colors[token] ?: throw IllegalArgumentException("unknown color: $token")
    if ('/' !in value) return color
    val percent = value.substringAfter('/').toInt()
    require(percent in 0..100 && color.length == 7) { "invalid opacity: $value" }
    return color + "%02X".format((percent / 100f * 255f).roundToInt())
}

internal fun renderZedTheme(document: JsonElement): String {
    val colors = resolveZedColors(validatedColors(document))
    fun color(value: String?): JsonElement =
        value?.let { JsonPrimitive(resolveZedColor(it, colors)) } ?: JsonNull
    val style = buildMap {
        put("accents", JsonArray(accents.map(::color)))
        for ((key, value) in styleRoles) put(key, color(value))
        put(
            "players",
            JsonArray(
                players.map { (cursor, selection, background) ->
                    JsonObject(
                        mapOf(
                            "cursor" to color(cursor),
                            "selection" to color(selection),
                            "background" to color(background),
                        )
                    )
                }
            ),
        )
        put(
            "syntax",
            JsonObject(
                syntaxStyles.mapValues { (_, syntax) ->
                    JsonObject(
                        mapOf(
                            "color" to color(syntax.color),
                            "font_style" to
                                if (syntax.italic) JsonPrimitive("italic") else JsonNull,
                            "font_weight" to (syntax.weight?.let(::JsonPrimitive) ?: JsonNull),
                        )
                    )
                }
            ),
        )
    }
    val theme =
        JsonObject(
            mapOf(
                "\$schema" to JsonPrimitive("https://zed.dev/schema/themes/v0.2.0.json"),
                "name" to JsonPrimitive(ZED_THEME_NAME),
                "author" to JsonPrimitive("bossm0n5t3r"),
                "themes" to
                    JsonArray(
                        listOf(
                            JsonObject(
                                mapOf(
                                    "name" to JsonPrimitive(ZED_THEME_NAME),
                                    "appearance" to JsonPrimitive("light"),
                                    "style" to JsonObject(style),
                                )
                            )
                        )
                    ),
            )
        )
    return prettyJson.encodeToString(JsonObject.serializer(), theme) + "\n"
}

internal fun renderZedManifest(release: String): String {
    require(Regex("""\d+\.\d+\.\d+""").matches(release)) { "release must be MAJOR.MINOR.PATCH" }
    return """
        |# Generated by ./gradlew :tooling:generateZed; do not edit.
        |id = "$ZED_EXTENSION_ID"
        |name = "Catppuccin Iced Americano"
        |version = "$release"
        |schema_version = 1
        |authors = ["bossm0n5t3r"]
        |description = "Unofficial Catppuccin Latte derivative with blue-black typography (experimental)"
        |repository = "https://github.com/bossm0n5t3r/catppuccin-iced-americano"
        |"""
        .trimMargin()
}

private fun expectedFiles(
    palettePath: Path,
    outputDirectory: Path,
    release: String,
): Map<Path, ByteArray> {
    val document = Json.parseToJsonElement(Files.readString(palettePath))
    val files =
        mapOf(
            outputDirectory.resolve(ZED_THEME_FILE) to renderZedTheme(document),
            outputDirectory.resolve(ZED_MANIFEST_FILE) to renderZedManifest(release),
        )
    for (output in files.keys) {
        val sameNormalizedPath =
            palettePath.toAbsolutePath().normalize() == output.toAbsolutePath().normalize()
        val sameExistingFile = Files.exists(output) && Files.isSameFile(palettePath, output)
        require(!sameNormalizedPath && !sameExistingFile) {
            "output must not overwrite input palette: $output"
        }
        if (Files.isDirectory(output)) throw IOException("output is a directory: $output")
    }
    return files.mapValues { it.value.toByteArray(Charsets.UTF_8) }
}

fun generateZed(palettePath: Path, outputDirectory: Path, release: String) {
    for ((output, content) in expectedFiles(palettePath, outputDirectory, release)) {
        output.toAbsolutePath().parent?.let { Files.createDirectories(it) }
        Files.write(output, content)
    }
}

fun checkZed(palettePath: Path, outputDirectory: Path, release: String): ZedCheckResult {
    val expected = expectedFiles(palettePath, outputDirectory, release)
    var result = ZedCheckResult.CURRENT
    for ((output, content) in expected) {
        val actual =
            try {
                Files.readAllBytes(output)
            } catch (_: NoSuchFileException) {
                return ZedCheckResult.MISSING
            }
        if (!actual.contentEquals(content)) result = ZedCheckResult.STALE
    }
    return result
}

enum class ZedCheckResult {
    CURRENT,
    MISSING,
    STALE,
}
