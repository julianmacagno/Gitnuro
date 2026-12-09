package com.jetpackduba.gitnuro.ui.dialogs

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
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
import com.jetpackduba.gitnuro.accounts.GitHostingApi
import com.jetpackduba.gitnuro.accounts.GitProvider
import com.jetpackduba.gitnuro.accounts.RemoteRepo
import com.jetpackduba.gitnuro.app.generated.resources.*
import com.jetpackduba.gitnuro.extensions.handMouseClickable
import com.jetpackduba.gitnuro.extensions.setClipboardText
import com.jetpackduba.gitnuro.theme.outlinedTextFieldColors
import com.jetpackduba.gitnuro.ui.components.AdjustableOutlinedTextField
import com.jetpackduba.gitnuro.ui.components.PrimaryButton
import com.jetpackduba.gitnuro.ui.components.ScrollableLazyColumn
import com.jetpackduba.gitnuro.viewmodels.AddAccountState
import com.jetpackduba.gitnuro.viewmodels.GitAccountsViewModel
import com.jetpackduba.gitnuro.viewmodels.ReposState
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

@Composable
fun CloneAccountsPane(viewModel: GitAccountsViewModel, onPick: (RemoteRepo) -> Unit) {
    val accounts by viewModel.accounts.collectAsState()
    val selected by viewModel.selected.collectAsState()
    var adding by remember { mutableStateOf(false) }
    var reconnecting by remember { mutableStateOf<GitAccount?>(null) }

    Column(modifier = Modifier.fillMaxWidth().padding(top = 16.dp)) {
        Text(stringResource(Res.string.clone_accounts_or_choose), modifier = Modifier.padding(bottom = 8.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            accounts.forEach { account ->
                Chip(
                    text = "${account.provider.label}: ${account.username}" +
                            if (account.host != account.provider.defaultHost) " (${account.host})" else "",
                    isSelected = !adding && account == selected,
                    onClick = {
                        adding = false
                        reconnecting = null
                        viewModel.select(account)
                    },
                )
            }
            Chip(stringResource(Res.string.clone_accounts_add_account), isSelected = adding, onClick = {
                reconnecting = null
                adding = !adding
            })
        }

        if (adding) {
            AddAccountForm(
                viewModel = viewModel,
                reconnect = reconnecting,
                onDone = { adding = false },
                onCancel = { adding = false },
            )
        } else if (selected != null) {
            RepoSelect(viewModel, selected!!, onPick, onReconnect = {
                reconnecting = it
                viewModel.remove(it)
                adding = true
            })
        }
    }
}

@Composable
private fun AddAccountForm(viewModel: GitAccountsViewModel, reconnect: GitAccount?, onDone: () -> Unit, onCancel: () -> Unit) {
    val state by viewModel.addState.collectAsState()
    var provider by remember { mutableStateOf(reconnect?.provider ?: GitProvider.GITHUB) }
    var host by remember { mutableStateOf(reconnect?.takeIf { it.provider == GitProvider.GITLAB }?.host ?: GitProvider.GITLAB.defaultHost) }
    var token by remember { mutableStateOf("") }
    val effectiveHost = if (provider == GitProvider.GITLAB) host else provider.defaultHost
    val canUseBrowser = GitHostingApi.oauthClientId(provider, effectiveHost) != null

    LaunchedEffect(reconnect) {
        if (reconnect != null && canUseBrowser) viewModel.addWithBrowser(provider, effectiveHost)
    }

    Column(modifier = Modifier.padding(top = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            GitProvider.entries.forEach { Chip(it.label, isSelected = provider == it, onClick = { provider = it }) }
        }

        if (provider == GitProvider.GITLAB) {
            Text(stringResource(Res.string.clone_accounts_host), modifier = Modifier.padding(top = 16.dp, bottom = 8.dp))
            AdjustableOutlinedTextField(
                value = host,
                onValueChange = { host = it },
                singleLine = true,
                colors = outlinedTextFieldColors(),
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Text(stringResource(Res.string.clone_accounts_token), modifier = Modifier.padding(top = 16.dp, bottom = 8.dp))
        AdjustableOutlinedTextField(
            value = token,
            onValueChange = { token = it },
            singleLine = true,
            colors = outlinedTextFieldColors(),
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            stringResource(
                if (provider == GitProvider.GITHUB) Res.string.clone_accounts_token_hint_github
                else Res.string.clone_accounts_token_hint_gitlab
            ),
            style = MaterialTheme.typography.body2,
            modifier = Modifier.padding(top = 4.dp),
        )
        Text(
            stringResource(Res.string.clone_accounts_prefer_token),
            style = MaterialTheme.typography.body2,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(top = 8.dp),
        )

        when (val s = state) {
            is AddAccountState.Error -> Text(s.message, color = MaterialTheme.colors.error, modifier = Modifier.padding(top = 8.dp))
            is AddAccountState.WaitingForBrowser -> {
                val clipboard = LocalClipboard.current
                var copyTick by remember(s.code.userCode) { mutableStateOf(0) }
                var copied by remember(s.code.userCode) { mutableStateOf(false) }
                val copyColor by animateColorAsState(if (copied) Color(0xFF2E7D32) else MaterialTheme.colors.primary)

                LaunchedEffect(s.code.userCode, copyTick) {
                    clipboard.setClipboardText(s.code.userCode)
                    copied = true
                    delay(2000)
                    copied = false
                }

                Column(modifier = Modifier.padding(top = 8.dp)) {
                    Text(stringResource(Res.string.clone_accounts_enter_code, s.code.verificationUri))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SelectionContainer {
                            Text(s.code.userCode, style = MaterialTheme.typography.h4, fontWeight = FontWeight.Bold)
                        }
                        PrimaryButton(
                            text = stringResource(if (copied) Res.string.clone_accounts_copied else Res.string.clone_accounts_copy_code),
                            modifier = Modifier.padding(start = 16.dp),
                            backgroundColor = copyColor,
                            onClick = { copyTick++ },
                        )
                        PrimaryButton(
                            text = stringResource(Res.string.clone_accounts_open_browser),
                            modifier = Modifier.padding(start = 8.dp),
                            onClick = { viewModel.openVerificationPage(s.code) },
                        )
                    }
                    Text(
                        stringResource(Res.string.clone_accounts_code_copied),
                        style = MaterialTheme.typography.body2,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }

            is AddAccountState.Done -> {
                if (!s.persisted) {
                    Text(
                        stringResource(Res.string.clone_accounts_not_persisted),
                        color = MaterialTheme.colors.error,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                LaunchedEffect(s) {
                    if (s.persisted) {
                        viewModel.onAccountAdded()
                        onDone()
                    }
                }
            }

            else -> {}
        }

        Row(modifier = Modifier.padding(top = 16.dp).align(Alignment.End), verticalAlignment = Alignment.CenterVertically) {
            val busy = state is AddAccountState.Working || state is AddAccountState.WaitingForBrowser

            if (busy) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp).padding(end = 8.dp), strokeWidth = 2.dp)
            }

            PrimaryButton(
                text = stringResource(Res.string.generic_button_cancel),
                modifier = Modifier.padding(end = 8.dp),
                backgroundColor = androidx.compose.ui.graphics.Color.Transparent,
                textColor = MaterialTheme.colors.onBackground,
                onClick = {
                    if (busy) viewModel.cancelAdd() else onCancel()
                },
            )

            if (state is AddAccountState.Done) {
                PrimaryButton(
                    text = stringResource(Res.string.clone_accounts_continue),
                    onClick = {
                        viewModel.onAccountAdded()
                        onDone()
                    },
                )
            } else {
                if (canUseBrowser) {
                    PrimaryButton(
                        text = stringResource(Res.string.clone_accounts_sign_in_browser),
                        enabled = !busy,
                        modifier = Modifier.padding(end = 8.dp),
                        onClick = { viewModel.addWithBrowser(provider, effectiveHost) },
                    )
                }
                PrimaryButton(
                    text = stringResource(Res.string.clone_accounts_connect),
                    enabled = !busy && token.isNotBlank(),
                    onClick = { viewModel.addWithToken(provider, effectiveHost, token) },
                )
            }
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
private fun RepoSelect(viewModel: GitAccountsViewModel, account: GitAccount, onPick: (RemoteRepo) -> Unit, onReconnect: (GitAccount) -> Unit) {
    val state by viewModel.repos.collectAsState()
    var open by remember { mutableStateOf(false) }
    var filter by remember(account) { mutableStateOf("") }
    var picked by remember(account) { mutableStateOf<String?>(null) }
    val filterFocusRequester = remember { FocusRequester() }

    Row(modifier = Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.weight(1f)) {
            OutlinedButton(
                onClick = {
                    open = true
                    if (state is ReposState.Idle) viewModel.select(account)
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
                                            text = stringResource(Res.string.clone_accounts_reconnect),
                                            modifier = Modifier.padding(top = 8.dp),
                                            onClick = {
                                                open = false
                                                onReconnect(account)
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

        Text(
            stringResource(Res.string.clone_accounts_remove),
            color = MaterialTheme.colors.error,
            modifier = Modifier.padding(start = 16.dp).handMouseClickable { viewModel.remove(account) },
        )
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
