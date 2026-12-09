package com.jetpackduba.gitnuro.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.*
import androidx.compose.ui.unit.dp
import com.jetpackduba.gitnuro.app.generated.resources.Res
import com.jetpackduba.gitnuro.app.generated.resources.arrow_up
import com.jetpackduba.gitnuro.app.generated.resources.close
import com.jetpackduba.gitnuro.app.generated.resources.expand_more
import com.jetpackduba.gitnuro.extensions.handOnHover
import com.jetpackduba.gitnuro.keybindings.KeybindingOption
import com.jetpackduba.gitnuro.keybindings.matchesBinding
import com.jetpackduba.gitnuro.theme.onBackgroundSecondary
import com.jetpackduba.gitnuro.theme.textFieldColors
import org.jetbrains.compose.resources.painterResource

@Composable
fun SearchBar(
    text: String,
    onTextChange: (String) -> Unit,
    label: String,
    index: Int,
    totalCount: Int,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onClose: () -> Unit,
    onFocused: () -> Unit,
    focusRequestKey: Int = 0,
) {
    val textFieldFocusRequester = remember { FocusRequester() }

    LaunchedEffect(focusRequestKey) {
        textFieldFocusRequester.requestFocus()
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextField(
            value = text,
            onValueChange = onTextChange,
            maxLines = 1,
            modifier = Modifier
                .fillMaxSize()
                .focusRequester(textFieldFocusRequester)
                .onFocusChanged {
                    if (it.isFocused) {
                        onFocused()
                    }
                }
                .onPreviewKeyEvent { keyEvent ->
                    when {
                        keyEvent.matchesBinding(KeybindingOption.SIMPLE_ACCEPT) -> {
                            onNext()
                            true
                        }

                        keyEvent.isShiftPressed && keyEvent.key == Key.Enter && keyEvent.type == KeyEventType.KeyDown -> {
                            onPrevious()
                            true
                        }

                        else -> false
                    }
                },
            label = {
                Text(label)
            },
            colors = textFieldColors(),
            textStyle = MaterialTheme.typography.body1,
            trailingIcon = {
                Row(
                    modifier = Modifier
                        .fillMaxHeight(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (text.isNotEmpty()) {
                        Text(
                            "$index/$totalCount",
                            color = MaterialTheme.colors.onBackgroundSecondary,
                        )
                    }

                    IconButton(
                        modifier = Modifier
                            .handOnHover(),
                        onClick = onPrevious,
                    ) {
                        Icon(painterResource(Res.drawable.arrow_up), contentDescription = "Previous match")
                    }

                    IconButton(
                        modifier = Modifier
                            .handOnHover(),
                        onClick = onNext,
                    ) {
                        Icon(painterResource(Res.drawable.expand_more), contentDescription = "Next match")
                    }

                    IconButton(
                        modifier = Modifier
                            .handOnHover()
                            .padding(end = 4.dp),
                        onClick = onClose,
                    ) {
                        Icon(painterResource(Res.drawable.close), contentDescription = "Close search")
                    }
                }
            }
        )
    }
}
