package com.jetpackduba.gitnuro.ui.dialogs

import androidx.compose.material.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.jetpackduba.gitnuro.app.generated.resources.*
import com.jetpackduba.gitnuro.domain.extensions.dirName
import com.jetpackduba.gitnuro.domain.usecases.repositories.customnames.displayNameFor
import com.jetpackduba.gitnuro.domain.usecases.repositories.customnames.toCustomNameKey
import com.jetpackduba.gitnuro.theme.dialogOverlay
import com.jetpackduba.gitnuro.ui.dialogs.base.SingleTextFieldDialog
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * Asks for the name shown for [repositoryPath]. Saving it empty, or with the directory name, removes the custom name.
 */
@Composable
fun RepositoryCustomNameDialog(
    repositoryPath: String,
    customNames: Map<String, String>,
    onSave: (name: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val directoryName = remember(repositoryPath) { repositoryPath.toCustomNameKey().dirName }
    var field by remember(repositoryPath) {
        val currentName = customNames.displayNameFor(repositoryPath)
        // Everything selected, so typing replaces the current name
        mutableStateOf(TextFieldValue(currentName, TextRange(0, currentName.length)))
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            scrimColor = MaterialTheme.colors.dialogOverlay,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
        ),
    ) {
        SingleTextFieldDialog(
            icon = painterResource(Res.drawable.edit),
            title = stringResource(Res.string.repository_custom_name_dialog_title),
            subtitle = stringResource(Res.string.repository_custom_name_dialog_subtitle, directoryName),
            value = field,
            onValueChange = { field = it },
            primaryActionText = stringResource(Res.string.repository_custom_name_dialog_action),
            isPrimaryActionEnabled = true,
            onDismiss = onDismiss,
            onPrimaryActionClicked = {
                onSave(field.text)
                onDismiss()
            },
        )
    }
}
