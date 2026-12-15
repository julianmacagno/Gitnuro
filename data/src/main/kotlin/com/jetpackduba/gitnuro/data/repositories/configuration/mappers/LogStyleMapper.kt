package com.jetpackduba.gitnuro.data.repositories.configuration.mappers

import com.jetpackduba.gitnuro.data.mappers.DataMapper
import com.jetpackduba.gitnuro.domain.models.LogStyle
import javax.inject.Inject

/**
 * Stored by enum name. An unknown name (e.g. a removed style) maps to null, so the default style applies.
 */
class LogStyleMapper @Inject constructor() : DataMapper<LogStyle?, String?> {
    override fun toData(value: LogStyle?): String? = value?.name

    override fun toDomain(value: String?): LogStyle? = LogStyle.entries.firstOrNull { it.name == value }
}
