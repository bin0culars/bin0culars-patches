package app.bin0culars.patches.reddit.layout.tabstyle

import app.bin0culars.patches.reddit.misc.settings.BinocularsModsChoice
import app.bin0culars.patches.reddit.misc.settings.BinocularsModsGroup.TABS_STYLE
import app.bin0culars.patches.reddit.misc.settings.BinocularsModsSection.APPEARANCE_TABS
import app.bin0culars.patches.reddit.misc.settings.BinocularsModsSetting
import app.bin0culars.patches.reddit.misc.settings.addBinocularsModsSetting
import app.bin0culars.patches.reddit.misc.settings.registeredSettings

private const val TAB_STYLE_KEY = "tab_style"
private const val CHOICE_DEFAULT = "app_default"
private const val CHOICE_FILLED = "filled"
private const val CHOICE_GLASS = "glass"
private const val CHOICE_GLASS_FILLED = "glass_filled"

private fun tabStyleChoices(filled: Boolean, glass: Boolean): List<BinocularsModsChoice> = buildList {
    add(BinocularsModsChoice(CHOICE_DEFAULT, "Reddit default"))
    if (filled) {
        add(BinocularsModsChoice(CHOICE_FILLED, "Filled"))
    }
    if (glass) {
        add(BinocularsModsChoice(CHOICE_GLASS, "Glass tabs"))
    }
    if (filled && glass) {
        add(BinocularsModsChoice(CHOICE_GLASS_FILLED, "Glass tabs, filled"))
    }
}

internal fun addTabStyleSetting(filled: Boolean = false, glass: Boolean = false) {
    val index = registeredSettings.indexOfFirst { it.key == TAB_STYLE_KEY }
    if (index >= 0) {
        val existing = registeredSettings[index]
        val values = existing.choices.map { it.value }.toSet()
        val mergedFilled = filled || CHOICE_FILLED in values
        val mergedGlass = glass || CHOICE_GLASS in values
        registeredSettings[index] = existing.copy(choices = tabStyleChoices(mergedFilled, mergedGlass))
        return
    }
    addBinocularsModsSetting(
        BinocularsModsSetting(
            key = TAB_STYLE_KEY,
            section = APPEARANCE_TABS,
            group = TABS_STYLE,
            title = "Tab style",
            summary = "How tabs look, such as on Home, in Inbox and on profiles. Filled puts the selected tab in a solid pill and the others in soft boxes. Glass tabs puts the Home tabs on a glass capsule; it needs Search button and Home tabs, and its glass follows the navigation bar.",
            aiHint = "Underline, solid pill or translucent glass capsule for the selected tab and feed switcher",
            choices = tabStyleChoices(filled, glass),
            defaultChoice = CHOICE_DEFAULT,
        ),
    )
}
