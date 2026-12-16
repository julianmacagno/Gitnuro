package com.jetpackduba.gitnuro.ui.dialogs

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.material.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.jetpackduba.gitnuro.common.AppConstants
import com.jetpackduba.gitnuro.app.generated.resources.*
import com.jetpackduba.gitnuro.extensions.handOnHover
import com.jetpackduba.gitnuro.theme.onBackgroundSecondary
import com.jetpackduba.gitnuro.theme.textButtonColors
import com.jetpackduba.gitnuro.ui.components.ScrollableLazyColumn
import com.jetpackduba.gitnuro.ui.dialogs.base.MaterialDialog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.jetbrains.compose.resources.StringArrayResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringArrayResource
import org.jetbrains.compose.resources.stringResource

object WhatsNew {
    val isVisible: StateFlow<Boolean>
        field = MutableStateFlow(false)

    fun show() {
        isVisible.value = true
    }

    fun hide() {
        isVisible.value = false
    }
}

class WhatsNewSection(val title: StringResource, val items: StringArrayResource)

class WhatsNewVersion(val version: String, val sections: List<WhatsNewSection>)

// Newest first. On a release, add its version on top with its own string arrays
val whatsNewVersions = listOf(
    WhatsNewVersion(
        AppConstants.APP_VERSION,
        listOf(
            WhatsNewSection(Res.string.whats_new_section_improved, Res.array.whats_new_2_4_1_improved),
            WhatsNewSection(Res.string.whats_new_section_fixed, Res.array.whats_new_2_4_1_fixed),
        ),
    ),
    WhatsNewVersion(
        "2.4",
        listOf(
            WhatsNewSection(Res.string.whats_new_section_new, Res.array.whats_new_2_4_new),
            WhatsNewSection(Res.string.whats_new_section_improved, Res.array.whats_new_2_4_improved),
            WhatsNewSection(Res.string.whats_new_section_fixed, Res.array.whats_new_2_4_fixed),
        ),
    ),
    WhatsNewVersion(
        "2.3",
        listOf(
            WhatsNewSection(Res.string.whats_new_section_new, Res.array.whats_new_2_3_new),
            WhatsNewSection(Res.string.whats_new_section_improved, Res.array.whats_new_2_3_improved),
            WhatsNewSection(Res.string.whats_new_section_fixed, Res.array.whats_new_2_3_fixed),
        ),
    ),
)

@Composable
fun WhatsNewDialog(
    onDismiss: () -> Unit,
) {
    MaterialDialog(onCloseRequested = onDismiss) {
        Column(
            modifier = Modifier
                .width(600.dp)
                .height(600.dp)
        ) {
            ScrollableLazyColumn(
                modifier = Modifier
                    .weight(1f)
            ) {
                item {
                    Text(
                        stringResource(Res.string.whats_new_title),
                        style = MaterialTheme.typography.h2,
                        modifier = Modifier.padding(16.dp),
                    )
                }

                for (version in whatsNewVersions) {
                    item {
                        Text(
                            stringResource(Res.string.whats_new_version, version.version),
                            style = MaterialTheme.typography.h4,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = if (version == whatsNewVersions.first()) 0.dp else 24.dp),
                        )
                    }

                    items(version.sections) { section ->
                        Section(section)
                    }
                }
            }

            TextButton(
                modifier = Modifier
                    .padding(top = 16.dp, end = 8.dp)
                    .align(Alignment.End)
                    .handOnHover(),
                onClick = onDismiss,
                colors = textButtonColors(),
            ) {
                Text(stringResource(Res.string.generic_button_close))
            }
        }
    }
}

@Composable
private fun Section(section: WhatsNewSection) {
    Column(modifier = Modifier.padding(horizontal = 16.dp)) {
        Text(
            stringResource(section.title),
            style = MaterialTheme.typography.body1,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colors.onBackgroundSecondary,
            modifier = Modifier.padding(top = 16.dp, bottom = 4.dp),
        )

        for (item in stringArrayResource(section.items)) {
            Row(modifier = Modifier.padding(vertical = 4.dp)) {
                Text("•", style = MaterialTheme.typography.body1, modifier = Modifier.padding(end = 8.dp))
                Text(item, style = MaterialTheme.typography.body1)
            }
        }
    }
}
