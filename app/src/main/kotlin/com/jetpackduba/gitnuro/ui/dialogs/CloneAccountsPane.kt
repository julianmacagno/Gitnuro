package com.jetpackduba.gitnuro.ui.dialogs

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.ButtonDefaults
import androidx.compose.material.CircularProgressIndicator
import androidx.compose.material.Icon
import androidx.compose.material.MaterialTheme
import androidx.compose.material.OutlinedButton
import androidx.compose.material.Surface
import androidx.compose.material.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.jetpackduba.gitnuro.accounts.GitAccount
import com.jetpackduba.gitnuro.accounts.RemoteRepo
import com.jetpackduba.gitnuro.app.generated.resources.*
import com.jetpackduba.gitnuro.extensions.handMouseClickable
import com.jetpackduba.gitnuro.theme.outlinedTextFieldColors
import com.jetpackduba.gitnuro.ui.components.AdjustableOutlinedTextField
import com.jetpackduba.gitnuro.ui.components.PrimaryButton
import com.jetpackduba.gitnuro.ui.components.ScrollableLazyColumn
import com.jetpackduba.gitnuro.viewmodels.GitAccountsViewModel
import com.jetpackduba.gitnuro.viewmodels.ReposState
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

@Composable
fun CloneAccountsPane(viewModel: GitAccountsViewModel, onPick: (RemoteRepo) -> Unit, onManageAccounts: () -> Unit) {
    val accounts by viewModel.accounts.collectAsState()
    val selected by viewModel.selected.collectAsState()
    val current = selected?.takeIf { it in accounts } ?: accounts.firstOrNull()

    Column(modifier = Modifier.fillMaxWidth().padding(top = 16.dp)) {
        Row(modifier = Modifier.padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(if (current == null) Res.string.clone_accounts_none else Res.string.clone_accounts_or_choose),
                modifier = Modifier.weight(1f),
            )
            Text(
                stringResource(Res.string.clone_accounts_manage),
                color = MaterialTheme.colors.primary,
                modifier = Modifier.handMouseClickable { onManageAccounts() },
            )
        }

        if (current != null) {
            if (accounts.size > 1) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    accounts.forEach { account ->
                        Chip(account.displayName, isSelected = account == current, onClick = { viewModel.select(account) })
                    }
                }
            }

            RepoSelect(viewModel, current, onPick, onManageAccounts)
        }
    }
}

private object BelowAnchorPositionProvider : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ) = IntOffset(anchorBounds.left, anchorBounds.bottom)
}

@Composable
private fun RepoSelect(viewModel: GitAccountsViewModel, account: GitAccount, onPick: (RemoteRepo) -> Unit, onManageAccounts: () -> Unit) {
    val state by viewModel.repos.collectAsState()
    val selected by viewModel.selected.collectAsState()
    var open by remember { mutableStateOf(false) }
    var filter by remember(account) { mutableStateOf("") }
    var picked by remember(account) { mutableStateOf<String?>(null) }
    val filterFocusRequester = remember { FocusRequester() }

    Row(modifier = Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.weight(1f)) {
            OutlinedButton(
                onClick = {
                    open = true
                    if (state is ReposState.Idle || selected != account) viewModel.select(account)
                },
                colors = ButtonDefaults.outlinedButtonColors(backgroundColor = MaterialTheme.colors.background),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = picked ?: stringResource(Res.string.clone_accounts_select_repository),
                    style = MaterialTheme.typography.body1,
                    color = MaterialTheme.colors.onBackground,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                )
                Icon(
                    painter = painterResource(Res.drawable.dropdown),
                    contentDescription = null,
                    tint = MaterialTheme.colors.onBackground,
                )
            }

            if (open) Popup(
                popupPositionProvider = BelowAnchorPositionProvider,
                onDismissRequest = { open = false },
                properties = PopupProperties(focusable = true),
            ) {
                Surface(elevation = 8.dp, shape = RoundedCornerShape(4.dp), modifier = Modifier.width(560.dp)) {
                    Column {
                        AdjustableOutlinedTextField(
                            value = filter,
                            hint = stringResource(Res.string.generic_search),
                            onValueChange = { filter = it },
                            singleLine = true,
                            colors = outlinedTextFieldColors(),
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp).focusRequester(filterFocusRequester),
                        )
                        LaunchedEffect(open) {
                            if (open) filterFocusRequester.requestFocus()
                        }

                        Box(modifier = Modifier.fillMaxWidth().height(240.dp).padding(top = 8.dp), contentAlignment = Alignment.Center) {
                            when (val s = state) {
                                is ReposState.Loading, ReposState.Idle -> CircularProgressIndicator()
                                is ReposState.Error -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(s.message, color = MaterialTheme.colors.error)
                                    if (s.unauthorized) {
                                        PrimaryButton(
                                            text = stringResource(Res.string.clone_accounts_manage),
                                            modifier = Modifier.padding(top = 8.dp),
                                            onClick = {
                                                open = false
                                                onManageAccounts()
                                            },
                                        )
                                    } else {
                                        PrimaryButton(
                                            text = stringResource(Res.string.clone_accounts_retry),
                                            modifier = Modifier.padding(top = 8.dp),
                                            onClick = { viewModel.select(account) },
                                        )
                                    }
                                }

                                is ReposState.Loaded -> {
                                    val shown = remember(s, filter) {
                                        s.repos.filter { it.fullName.contains(filter.trim(), ignoreCase = true) }
                                    }
                                    ScrollableLazyColumn(modifier = Modifier.fillMaxSize()) {
                                        items(shown, key = { it.cloneUrl }) { repo ->
                                            Column(
                                                modifier = Modifier
                                                .fillMaxWidth()
                                                .handMouseClickable {
                                                    picked = repo.fullName
                                                    open = false
                                                    onPick(repo)
                                                }
                                                .padding(horizontal = 12.dp, vertical = 6.dp),
                                            ) {
                                                Text(
                                                    repo.fullName + if (repo.isPrivate) "  \uD83D\uDD12" else "",
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                if (repo.description.isNotBlank()) {
                                                    Text(
                                                        repo.description,
                                                        style = MaterialTheme.typography.body2,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun Chip(text: String, isSelected: Boolean, onClick: () -> Unit) {
    Text(
        text,
        style = MaterialTheme.typography.body2,
        color = if (isSelected) MaterialTheme.colors.onPrimary else MaterialTheme.colors.onBackground,
        modifier = Modifier
            .padding(end = 8.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(if (isSelected) MaterialTheme.colors.primary else MaterialTheme.colors.background)
            .handMouseClickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 6.dp),
    )
}
