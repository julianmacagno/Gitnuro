package com.jetpackduba.gitnuro.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.jetpackduba.gitnuro.Screen
import com.jetpackduba.gitnuro.app.generated.resources.*
import com.jetpackduba.gitnuro.domain.models.ui.SelectedItem
import com.jetpackduba.gitnuro.extensions.handMouseClickable
import com.jetpackduba.gitnuro.repositoryopen.RepositoryOpenViewModel
import com.jetpackduba.gitnuro.theme.onBackgroundSecondary
import com.jetpackduba.gitnuro.ui.components.ScrollableLazyColumn
import com.jetpackduba.gitnuro.ui.components.tooltip.InstantTooltip
import com.jetpackduba.gitnuro.ui.context_menu.ContextMenu
import com.jetpackduba.gitnuro.ui.context_menu.ContextMenuElement
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * Replaces the [SidePanel] when it is hidden: one select per section, in the toolbar. Each one shows its current value
 * (the current branch, the selected tag...) and its popup reuses the side panel sections, so every item keeps its
 * click behaviour and context menu.
 */
@Composable
fun SidePanelSelectors(
    viewModel: RepositoryOpenViewModel,
    onNavigate: (Screen) -> Unit,
    modifier: Modifier = Modifier,
) {
    val selectedItem by viewModel.selectedItem.collectAsState()
    val branchesState by viewModel.branchesState.collectAsState()
    val remotesState by viewModel.remoteState.collectAsState()
    val tagsState by viewModel.tagsState.collectAsState()
    val stashesState by viewModel.stashesState.collectAsState()
    val submodulesState by viewModel.submodulesState.collectAsState()

    val selectedTag = (selectedItem as? SelectedItem.TagItem)?.tag
    val selectedStash = (selectedItem as? SelectedItem.CommitItem)?.takeIf { it.isStash }?.commit

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Selector(
            modifier = Modifier.weight(2f, fill = false),
            id = "branches",
            icon = Res.drawable.branch,
            label = stringResource(Res.string.side_pane_local_branches_title),
            value = branchesState.currentBranch?.simpleName ?: "-",
            valueIsBold = true,
            isHighlighted = selectedItem is SelectedItem.BranchItem,
            viewModel = viewModel,
            selectedItem = selectedItem,
            width = 140.dp..200.dp,
        ) { close ->
            localBranches(
                branchesState = branchesState,
                selectedItem = selectedItem,
                viewModel = viewModel,
                onChangeDefaultUpstreamBranch = { close(); onNavigate(Screen.BranchChangeUpstream(it)) },
                onRenameBranch = { close(); onNavigate(Screen.BranchRename(it)) },
                inPopup = true,
            )
        }

        Selector(
            modifier = Modifier.weight(1f, fill = false),
            id = "remotes",
            icon = Res.drawable.cloud,
            label = stringResource(Res.string.side_pane_remotes_title),
            value = remotesState.remotes.size.toString(),
            viewModel = viewModel,
            selectedItem = selectedItem,
        ) { close ->
            remotes(
                remotesState = remotesState,
                viewModel = viewModel,
                onShowAddEditRemoteDialog = { close(); onNavigate(Screen.AddEditRemote(it)) },
                inPopup = true,
            )
        }

        Selector(
            modifier = Modifier.weight(1f, fill = false),
            id = "tags",
            icon = Res.drawable.tag,
            label = stringResource(Res.string.side_pane_tags_title),
            value = selectedTag?.simpleName ?: tagsState.tags.size.toString(),
            isHighlighted = selectedTag != null,
            viewModel = viewModel,
            selectedItem = selectedItem,
        ) {
            tags(tagsState = tagsState, viewModel = viewModel, selectedItem = selectedItem, inPopup = true)
        }

        Selector(
            modifier = Modifier.weight(1f, fill = false),
            id = "stashes",
            icon = Res.drawable.stash,
            label = stringResource(Res.string.side_pane_stashes_title),
            value = selectedStash?.shortMessage ?: stashesState.stashes.size.toString(),
            isHighlighted = selectedStash != null,
            viewModel = viewModel,
            selectedItem = selectedItem,
        ) {
            stashes(
                stashesState = stashesState,
                selectedItem = selectedItem,
                onExpandStashes = {},
                onSelectStash = { viewModel.selectStash(it) },
                onApplyStash = { viewModel.applyStash(it) },
                onPopStash = { viewModel.popStash(it) },
                onDeleteStash = { viewModel.deleteStash(it) },
                inPopup = true,
            )
        }

        Selector(
            modifier = Modifier.weight(1f, fill = false),
            id = "submodules",
            icon = Res.drawable.topic,
            label = stringResource(Res.string.side_pane_submodules_title),
            value = submodulesState.submodules.size.toString(),
            viewModel = viewModel,
            selectedItem = selectedItem,
        ) { close ->
            submodules(
                submodulesState = submodulesState,
                viewModel = viewModel,
                onAddSubmodule = { close(); onNavigate(Screen.SubmoduleAdd) },
                inPopup = true,
            )
        }
    }
}

@Composable
private fun Selector(
    modifier: Modifier,
    id: String,
    icon: DrawableResource,
    label: String,
    value: String,
    viewModel: RepositoryOpenViewModel,
    selectedItem: SelectedItem,
    valueIsBold: Boolean = false,
    isHighlighted: Boolean = false,
    width: ClosedRange<Dp> = 80.dp..120.dp,
    content: LazyListScope.(close: () -> Unit) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val close = { expanded = false }
    val shape = RoundedCornerShape(4.dp)

    val minimizedIds by viewModel.minimizedSidePanelSelectors.collectAsState()
    BoxWithConstraints(modifier) {
        val isMinimizedByUser = id in minimizedIds
        val isMinimized = isMinimizedByUser || maxWidth < width.start

        ContextMenu(
            items = {
                listOf(
                    ContextMenuElement.ContextTextEntry(
                        composableLabel = {
                            stringResource(
                                if (isMinimizedByUser) Res.string.side_pane_selector_expand else Res.string.side_pane_selector_minimize
                            )
                        },
                        icon = null,
                        onClick = { viewModel.toggleSidePanelSelectorMinimized(id) },
                    )
                )
            }
        ) {
            // Minimized selectors only show their icon, so the tooltip is what tells which one it is and its value
            InstantTooltip(text = if (isMinimized) "$label: $value" else null) {
                Row(
                    modifier = Modifier
                        .height(56.dp)
                        .then(
                            if (isMinimized) Modifier.width(48.dp) else Modifier.widthIn(min = width.start, max = width.endInclusive)
                        )
                        .clip(shape)
                        .background(MaterialTheme.colors.surface)
                        .then(
                            if (isHighlighted) Modifier.border(2.dp, MaterialTheme.colors.primary, shape) else Modifier
                        )
                        .handMouseClickable { expanded = !expanded }
                        .padding(start = if (isMinimized) 0.dp else 12.dp, end = if (isMinimized) 0.dp else 8.dp),
                    horizontalArrangement = if (isMinimized) Arrangement.Center else Arrangement.Start,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (isMinimized) {
                        Icon(
                            painter = painterResource(icon),
                            contentDescription = label,
                            modifier = Modifier.size(24.dp),
                            tint = MaterialTheme.colors.onBackground,
                        )
                    } else {
                        Column(modifier = Modifier.weight(1f, fill = false)) {
                            Text(
                                text = label,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.caption,
                                color = MaterialTheme.colors.onBackgroundSecondary,
                            )
                            Text(
                                text = value,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.body2,
                                fontWeight = if (valueIsBold) FontWeight.Bold else FontWeight.Medium,
                                color = MaterialTheme.colors.onBackground,
                            )
                        }
                        Icon(
                            painter = painterResource(Res.drawable.expand_more),
                            contentDescription = null,
                            modifier = Modifier.padding(start = 4.dp).size(16.dp),
                            tint = MaterialTheme.colors.onBackground,
                        )
                    }
                }
            }
        }

        if (expanded) {
            Popup(
                alignment = Alignment.BottomStart,
                onDismissRequest = close,
                properties = PopupProperties(focusable = true),
            ) {
                // Picking something (a branch, a tag...) closes the select, like a regular select would
                val openedWith = remember { selectedItem }
                LaunchedEffect(selectedItem) { if (selectedItem != openedWith) close() }

                // The filter is global, so don't leave the lists silently filtered once the select is closed
                DisposableEffect(Unit) { onDispose { viewModel.newFilter("") } }

                val filterFocusRequester = remember { FocusRequester() }
                LaunchedEffect(Unit) { filterFocusRequester.requestFocus() }

                Column(
                    modifier = Modifier
                        .width(320.dp)
                        .heightIn(max = 480.dp)
                        .background(MaterialTheme.colors.surface)
                        .border(2.dp, MaterialTheme.colors.onBackground.copy(alpha = 0.2f), RoundedCornerShape(8.dp))
                        .padding(vertical = 4.dp)
                ) {
                    SidePanelFilter(
                        viewModel = viewModel,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        searchFocusRequester = filterFocusRequester,
                    )

                    ScrollableLazyColumn(modifier = Modifier.weight(1f, fill = false).fillMaxWidth()) {
                        content(close)
                    }
                }
            }
        }
    }
}
