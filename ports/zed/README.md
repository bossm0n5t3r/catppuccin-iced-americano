# Iced Americano for Zed

An unofficial Catppuccin Latte derivative for [Zed](https://zed.dev), based on
[Catppuccin for Zed](https://github.com/catppuccin/zed) and generated from
[`palette/iced-americano.json`](../../palette/iced-americano.json).

This directory is a Zed theme extension: [`extension.toml`](extension.toml) and
[`themes/catppuccin-iced-americano-zed.json`](themes/catppuccin-iced-americano-zed.json), a
single light theme named **Iced Americano**. Both files are generated; do not edit them by hand.

## Install

### From a release (no checkout)

Zed loads local themes from `~/.config/zed/themes/`:

```sh
themes="$HOME/.config/zed/themes"
mkdir -p "$themes"
curl -fsSL -o "$themes/catppuccin-iced-americano-zed.json.tmp" \
  https://github.com/bossm0n5t3r/catppuccin-iced-americano/releases/latest/download/catppuccin-iced-americano-zed.json &&
  mv -f "$themes/catppuccin-iced-americano-zed.json.tmp" "$themes/catppuccin-iced-americano-zed.json"
```

Re-run the `curl` command to update. A failed download keeps the installed theme.

### From a checkout (dev extension)

Run `zed: install dev extension` from the command palette and choose this `ports/zed`
directory. Keep the checkout in place; after regenerating, run `zed: reload extensions`.

### Choose the theme

Run `theme selector: toggle` and choose **Iced Americano**, or set it in `settings.json`.
To use it only in light mode:

```json
{
  "theme": {
    "mode": "system",
    "light": "Iced Americano",
    "dark": "One Dark"
  }
}
```

### Uninstall

Remove `~/.config/zed/themes/catppuccin-iced-americano-zed.json`, or uninstall the dev
extension from `zed: extensions`.

## Regenerate

After changing the shared palette, the generator or the release version:

```sh
./gradlew :tooling:generateZed
./gradlew :tooling:checkZed
```

`extension.toml` carries the shared release version from
[`gradle.properties`](../../gradle.properties).

## Mapping

The theme keeps Catppuccin for Zed's Latte keys and surfaces but expresses Iced Americano's
blue-black identity, in line with the [JetBrains](../jetbrains/README.md) and
[oh-my-pi](../oh-my-pi/README.md) ports:

- **Accent:** Blue replaces Mauve for borders, focus, the active line number, indent guide hover,
  the minimap and Vim's normal mode. List and tree rows use a Blue selection, as in the JetBrains
  port. The local cursor is the dark-roast Rosewater, as in the Ghostty port.
- **Typography:** Text for content, Subtext1 for muted text and Subtext0 for placeholders, rather
  than the fainter Surface and Overlay tokens.
- **Syntax:** follows the JetBrains editor scheme: keywords Mauve, functions, numbers and properties
  Blue, strings Green, comments Subtext0 (italic), types Caramel (`#975C02`), constants and escapes
  Magenta, operators and tags Cyan, fields Rosewater and parameters Text. Other Catppuccin captures
  whose colors fall below 4.5:1 move to the same inks: Yellow and Peach to Caramel, Teal, Sky and
  Sapphire to Cyan, Pink to Magenta, Lavender to Blue, and Maroon and Flamingo to Rosewater.
  Markdown headings use Blue.
- **Status and version control:** modified is Blue and added is the JetBrains added-file green, as in
  the JetBrains port; conflicts are orange. Status inks (Blue, Yellow, Peach, Sky and the added
  green) keep their OKLCH hue and are darkened to 4.5:1 on Crust, the darkest bar surface, so they
  also pass on Base and Mantle.
- **ANSI:** the terminal uses the same 16 colors as the [Ghostty port](../ghostty/README.md),
  including its yellow, pink and teal contrast mixes; bright and dim colors repeat the normal ones.

Tests check that every syntax color except punctuation and predictive text reaches 4.5:1 on Base,
and that text, accent, status and version-control colors reach 4.5:1 on Crust. Borders, guides,
line numbers, disabled states, hidden and ignored files are intentionally faint. See the
[project usage limits](../../README.md#usage-limits).

Only the generated JSON has been checked; Zed renders some of these colors over other surfaces
or with transparency, so review the actual widget when changing a mapping.
