package com.jetpackduba.gitnuro.ui.dialogs.settings

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.CircularProgressIndicator
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.jetpackduba.gitnuro.accounts.GitAccount
import com.jetpackduba.gitnuro.accounts.GitHostingApi
import com.jetpackduba.gitnuro.accounts.GitProvider
import com.jetpackduba.gitnuro.app.generated.resources.*
import com.jetpackduba.gitnuro.domain.models.GlobalConfig
import com.jetpackduba.gitnuro.extensions.handMouseClickable
import com.jetpackduba.gitnuro.extensions.setClipboardText
import com.jetpackduba.gitnuro.theme.onBackgroundSecondary
import com.jetpackduba.gitnuro.theme.outlinedTextFieldColors
import com.jetpackduba.gitnuro.ui.components.AdjustableOutlinedTextField
import com.jetpackduba.gitnuro.ui.components.PrimaryButton
import com.jetpackduba.gitnuro.ui.dialogs.Chip
import com.jetpackduba.gitnuro.viewmodels.AddAccountState
import com.jetpackduba.gitnuro.viewmodels.GitAccountsViewModel
import com.jetpackduba.gitnuro.viewmodels.SettingsAction
import com.jetpackduba.gitnuro.viewmodels.SettingsViewState
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

internal val LocalGitAccounts = staticCompositionLocalOf<GitAccountsViewModel> { error("GitAccountsViewModel not provided") }

private sealed interface AccountForm {
    data object New : AccountForm
    data class Reconnect(val account: GitAccount) : AccountForm
}

@Composable
internal fun Accounts(settingsViewState: SettingsViewState, onAction: (SettingsAction) -> Unit) {
    val viewModel = LocalGitAccounts.current
    val accounts by viewModel.accounts.collectAsState()
    var form by remember { mutableStateOf<AccountForm?>(null) }

    Column {
        FieldTitles(
            stringResource(Res.string.settings_accounts_title),
            stringResource(Res.string.settings_accounts_description),
        )

        Column(modifier = Modifier.padding(vertical = 8.dp)) {
            if (accounts.isEmpty()) {
                Text(
                    stringResource(Res.string.settings_accounts_empty),
                    style = MaterialTheme.typography.body2,
                    color = MaterialTheme.colors.onBackgroundSecondary,
                    modifier = Modifier.padding(vertical = 4.dp),
                )
            }

            accounts.forEach { account ->
                Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        account.displayName,
                        style = MaterialTheme.typography.body2,
                        color = MaterialTheme.colors.onBackground,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        stringResource(Res.string.clone_accounts_reconnect),
                        style = MaterialTheme.typography.body2,
                        color = MaterialTheme.colors.primary,
                        modifier = Modifier.handMouseClickable { form = AccountForm.Reconnect(account) },
                    )
                    Text(
                        stringResource(Res.string.clone_accounts_remove),
                        style = MaterialTheme.typography.body2,
                        color = MaterialTheme.colors.error,
                        modifier = Modifier.padding(start = 16.dp).handMouseClickable {
                            if ((form as? AccountForm.Reconnect)?.account == account) form = null
                            viewModel.remove(account)
                        },
                    )
                }
            }

            when (val current = form) {
                null -> Row(modifier = Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    val detecting by viewModel.detecting.collectAsState()
                    val detected by viewModel.detected.collectAsState()

                    PrimaryButton(
                        text = stringResource(Res.string.clone_accounts_add_account),
                        onClick = { form = AccountForm.New },
                    )
                    PrimaryButton(
                        text = stringResource(Res.string.settings_accounts_detect),
                        enabled = !detecting,
                        modifier = Modifier.padding(start = 8.dp),
                        onClick = { viewModel.detect() },
                    )

                    if (detecting) {
                        CircularProgressIndicator(modifier = Modifier.padding(start = 8.dp).size(20.dp), strokeWidth = 2.dp)
                    } else detected?.let { count ->
                        Text(
                            if (count == 0) stringResource(Res.string.settings_accounts_detect_none)
                            else stringResource(Res.string.settings_accounts_detect_found, count),
                            style = MaterialTheme.typography.body2,
                            color = MaterialTheme.colors.onBackgroundSecondary,
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                }

                else -> key(current) {
                    AddAccountForm(
                        viewModel = viewModel,
                        reconnect = (current as? AccountForm.Reconnect)?.account,
                        onClose = {
                            viewModel.cancelAdd()
                            form = null
                        },
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        FieldTitles(
            stringResource(Res.string.settings_credentials_title),
            stringResource(Res.string.settings_credentials_description),
        )

        SettingToggle(
            title = stringResource(Res.string.settings_authentication_cache_http_title),
            subtitle = stringResource(Res.string.settings_authentication_cache_http_description),
            value = settingsViewState.cacheCredentialsInMemory,
            onValueChanged = { value ->
                onAction(SettingsAction.SetConfig(GlobalConfig.CacheCredentialsInMemory(value)))
            }
        )
    }
}

@Composable
private fun AddAccountForm(viewModel: GitAccountsViewModel, reconnect: GitAccount?, onClose: () -> Unit) {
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
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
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
                        onClose()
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
                backgroundColor = Color.Transparent,
                textColor = MaterialTheme.colors.onBackground,
                onClick = {
                    if (busy) viewModel.cancelAdd() else onClose()
                },
            )

            if (state is AddAccountState.Done) {
                PrimaryButton(
                    text = stringResource(Res.string.clone_accounts_continue),
                    onClick = {
                        viewModel.onAccountAdded()
                        onClose()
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
