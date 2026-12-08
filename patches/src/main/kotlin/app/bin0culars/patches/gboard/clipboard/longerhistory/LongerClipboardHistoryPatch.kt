package app.bin0culars.patches.gboard.clipboard.longerhistory

import app.bin0culars.patches.gboard.misc.settings.GboardFlagOverride
import app.bin0culars.patches.gboard.misc.settings.GboardModsSection
import app.bin0culars.patches.gboard.misc.settings.GboardModsSetting
import app.bin0culars.patches.gboard.misc.settings.addGboardModsSetting
import app.bin0culars.patches.gboard.misc.settings.gboardModsSettingsPatch
import app.bin0culars.patches.gboard.shared.Constants.COMPATIBILITY_GBOARD
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.patch
import app.morphe.patcher.patch.resourceXml

private val EXPECTED_RETENTION_HOURS = listOf("1", "2", "3", "6", "12", "18", "24")
private val EXTRA_RETENTION_HOURS = listOf("48", "72", "168")

@Suppress("unused")
val longerClipboardHistoryPatch =
    patch(
        name = "Longer clipboard history",
        description = "Lets Gboard keep clipboard history for up to a week.",
        default = true,
    ) {
        compatibleWith(COMPATIBILITY_GBOARD)
        dependsOn(gboardModsSettingsPatch)

        execute {
            val strings = resourceXml("res/values/strings.xml").use { xml ->
                xml.root.children
                    .filter { it.tag == "string" }
                    .mapNotNull { element ->
                        val name = element.attribute("name") ?: return@mapNotNull null
                        name to element.text?.trim()
                    }
                    .toMap()
            }

            resourceXml("res/values/arrays.xml").use { arrays ->
                val retentionArray = arrays.root.children.firstOrNull { element ->
                    element.tag.endsWith("array") &&
                        element.children
                            .filter { it.tag == "item" }
                            .map { resolveItem(it.text, strings) } == EXPECTED_RETENTION_HOURS
                } ?: throw PatchException("Clipboard retention array not found")

                for (hours in EXTRA_RETENTION_HOURS) {
                    retentionArray.appendChild("item") {
                        text = "@string/bin0culars_gboard_clipboard_hours_$hours"
                    }
                }
            }

            resourceXml("res/values/strings.xml").use { xml ->
                for (hours in EXTRA_RETENTION_HOURS) {
                    xml.root.appendChild("string") {
                        setAttribute("name", "bin0culars_gboard_clipboard_hours_$hours")
                        text = hours
                    }
                }
            }

            addGboardModsSetting(
                GboardModsSetting(
                    key = "longer_clipboard_history",
                    section = GboardModsSection.CLIPBOARD,
                    title = "Longer clipboard history",
                    summary = "Adds 2 days, 3 days and a week to Gboard's own \"Keep clipboard history for\" setting",
                    aiHint = "copy, paste, clips, keep longer, retention, expire, history",
                    default = false,
                    order = 10,
                    flags = listOf(
                        GboardFlagOverride("enable_extended_clipboard_history", true),
                    ),
                ),
            )
        }
    }

private fun resolveItem(text: String?, strings: Map<String, String?>): String? {
    val trimmed = text?.trim() ?: return null
    val resolved = if (trimmed.startsWith("@string/")) {
        strings[trimmed.removePrefix("@string/")]
    } else {
        trimmed
    }
    return resolved?.removePrefix("\\")
}
