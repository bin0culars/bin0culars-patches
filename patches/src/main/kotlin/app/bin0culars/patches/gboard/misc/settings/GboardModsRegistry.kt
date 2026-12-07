package app.bin0culars.patches.gboard.misc.settings

import app.morphe.patcher.patch.PatchException

enum class GboardModsSection(val id: String, val title: String, val summary: String) {
    VOICE("voice", "Voice typing", "Rambler and voice typing"),
    TYPING("typing", "Typing", "Keys, correction and gestures"),
    LAYOUT("layout", "Layout", "Keyboard size and position"),
    PRIVACY("privacy", "Privacy", "Telemetry and data Gboard keeps"),
    APPEARANCE("appearance", "Appearance", "How the keyboard looks"),
    MISC("misc", "Other", "Everything else"),
}

data class GboardFlagOverride(
    val name: String,
    val value: Any,
)

data class GboardModsSetting(
    val key: String,
    val section: GboardModsSection,
    val title: String,
    val summary: String,
    val aiHint: String = "",
    val default: Boolean = false,
    val order: Int = 100,
    val textPref: String? = null,
    val textTitle: String = "",
    val textHint: String = "",
    val flags: List<GboardFlagOverride>,
)

private val identifierRegex = Regex("^[a-z0-9_]+$")
private val forbiddenStringChars = charArrayOf('|', ';', '=', '\n', '\r')
internal val registeredSettings = mutableListOf<GboardModsSetting>()

private fun flagError(flag: GboardFlagOverride): String? = when {
    !identifierRegex.matches(flag.name) ->
        "Flag name '${flag.name}' must match [a-z0-9_]+"

    flag.value !is Boolean && flag.value !is Long && flag.value !is Double && flag.value !is String ->
        "Flag '${flag.name}' has unsupported value type ${flag.value::class.simpleName}"

    flag.value is String && flag.value.any { it in forbiddenStringChars } ->
        "String flag '${flag.name}' cannot contain '|', ';', '=' or newline"

    else -> null
}

private fun settingError(setting: GboardModsSetting): String? = when {
    !identifierRegex.matches(setting.key) ->
        "Setting key '${setting.key}' must match [a-z0-9_]+"

    registeredSettings.any { it.key == setting.key } ->
        "Duplicate setting key: '${setting.key}'"

    setting.textPref != null && !identifierRegex.matches(setting.textPref) ->
        "Text pref '${setting.textPref}' must match [a-z0-9_]+"

    setting.aiHint.isNotEmpty() && setting.aiHint.any { it == '\n' || it == '\r' } ->
        "AI hint for '${setting.key}' cannot contain newline characters"

    setting.flags.isEmpty() ->
        "Setting '${setting.key}' must declare at least one flag override"

    else -> setting.flags.firstNotNullOfOrNull(::flagError)
}

fun addGboardModsSetting(setting: GboardModsSetting) {
    settingError(setting)?.let { throw PatchException(it) }
    registeredSettings.add(setting)
}
