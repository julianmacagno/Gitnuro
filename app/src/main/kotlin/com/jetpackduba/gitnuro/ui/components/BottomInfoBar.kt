package com.jetpackduba.gitnuro.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.jetpackduba.gitnuro.common.AppConstants
import com.jetpackduba.gitnuro.app.generated.resources.Res
import com.jetpackduba.gitnuro.app.generated.resources.bottom_info_bar_app_version
import com.jetpackduba.gitnuro.app.generated.resources.bottom_info_bar_update_available
import com.jetpackduba.gitnuro.app.generated.resources.bottom_info_bar_update_done
import com.jetpackduba.gitnuro.app.generated.resources.bottom_info_bar_update_failed
import com.jetpackduba.gitnuro.app.generated.resources.bottom_info_bar_update_installing
import com.jetpackduba.gitnuro.app.generated.resources.whats_new_title
import com.jetpackduba.gitnuro.ui.dialogs.WhatsNew
import com.jetpackduba.gitnuro.updates.UpdateInstaller
import com.jetpackduba.gitnuro.extensions.handMouseClickable
import com.jetpackduba.gitnuro.updates.Update
import org.jetbrains.compose.resources.stringResource

@Composable
fun BottomInfoBar(
    newUpdate: Update?,
    onOpenUrlInBrowser: (String) -> Unit,
    leadingContent: @Composable (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(32.dp)
            .background(MaterialTheme.colors.surface)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leadingContent?.invoke()

        Spacer(Modifier.weight(1f, true))

        if (newUpdate != null) {
            val installState by UpdateInstaller.state.collectAsState()
            LaunchedEffect(newUpdate.appVersion) { UpdateInstaller.prefetch(newUpdate.appVersion) }

            SecondaryButton(
                text = when (installState) {
                    UpdateInstaller.State.IDLE -> stringResource(Res.string.bottom_info_bar_update_available, newUpdate.appVersion)
                    UpdateInstaller.State.INSTALLING -> stringResource(Res.string.bottom_info_bar_update_installing)
                    UpdateInstaller.State.DONE -> stringResource(Res.string.bottom_info_bar_update_done)
                    UpdateInstaller.State.FAILED -> stringResource(Res.string.bottom_info_bar_update_failed)
                },
                onClick = {
                    if (installState == UpdateInstaller.State.DONE) UpdateInstaller.restart()
                    else UpdateInstaller.install(newUpdate.appVersion)
                },
                backgroundButton = MaterialTheme.colors.primary,
                modifier = Modifier.padding(end = 16.dp)
            )
        }

        Text(
            stringResource(Res.string.whats_new_title),
            style = MaterialTheme.typography.body2,
            color = MaterialTheme.colors.primaryVariant,
            maxLines = 1,
            modifier = Modifier
                .padding(end = 16.dp)
                .handMouseClickable { WhatsNew.show() }
        )

        Text(
            stringResource(Res.string.bottom_info_bar_app_version, AppConstants.APP_VERSION),
            style = MaterialTheme.typography.body2,
            maxLines = 1,
            modifier = Modifier.handMouseClickable {
                onOpenUrlInBrowser("${AppConstants.REPOSITORY_URL}/releases")
            }
        )
    }
}
