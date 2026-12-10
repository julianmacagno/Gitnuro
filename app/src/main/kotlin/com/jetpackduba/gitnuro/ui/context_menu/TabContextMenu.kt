package com.jetpackduba.gitnuro.ui.context_menu

import com.jetpackduba.gitnuro.app.generated.resources.Res
import com.jetpackduba.gitnuro.app.generated.resources.edit
import com.jetpackduba.gitnuro.app.generated.resources.repository_custom_name_edit
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

fun tabContextMenu(
    onEditName: () -> Unit,
): List<ContextMenuElement> = listOf(
    ContextMenuElement.ContextTextEntry(
        composableLabel = { stringResource(Res.string.repository_custom_name_edit) },
        icon = { painterResource(Res.drawable.edit) },
        onClick = onEditName,
    ),
)
