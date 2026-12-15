package com.jetpackduba.gitnuro.data.repositories.configuration.mappers

import com.jetpackduba.gitnuro.data.mappers.DataMapper
import com.jetpackduba.gitnuro.domain.models.ui.Theme
import javax.inject.Inject

// Persisted values: never rename one, or users lose their selection
private val storedNames = mapOf(
    Theme.SYSTEM_DEFAULT to "system_default",
    Theme.LIGHT to "light",
    Theme.DARK to "dark",
    Theme.NORD to "nord",
    Theme.DRACULA to "dracula",
    Theme.GRUVBOX_DARK to "gruvbox_dark",
    Theme.SOLARIZED_DARK to "solarized_dark",
    Theme.SOLARIZED_LIGHT to "solarized_light",
    Theme.CATPPUCCIN_MOCHA to "catppuccin_mocha",
    Theme.CATPPUCCIN_LATTE to "catppuccin_latte",
    Theme.TOKYO_NIGHT to "tokyo_night",
    Theme.MONOKAI to "monokai",
    Theme.CUSTOM to "custom",
)

class ThemeMapper @Inject constructor() : DataMapper<Theme?, String?> {
    override fun toData(value: Theme?): String? = value?.let { storedNames.getValue(it) }

    // Unknown values (e.g. from a newer version) map to null, which falls back to the default theme
    override fun toDomain(value: String?): Theme? = storedNames.entries.firstOrNull { it.value == value }?.key
}
