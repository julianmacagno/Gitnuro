@file:OptIn(ExperimentalComposeUiApi::class, ExperimentalFoundationApi::class)

package com.jetpackduba.gitnuro.ui.log

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.jetpackduba.gitnuro.app.generated.resources.*
import com.jetpackduba.gitnuro.common.printLog
import com.jetpackduba.gitnuro.domain.BranchesConstants.LOCAL_PREFIX_LENGTH
import com.jetpackduba.gitnuro.domain.models.*
import com.jetpackduba.gitnuro.domain.models.ui.SelectedItem
import com.jetpackduba.gitnuro.domain.repositories.CloseableView
import com.jetpackduba.gitnuro.extensions.*
import com.jetpackduba.gitnuro.keybindings.KeybindingOption
import com.jetpackduba.gitnuro.keybindings.matchesBinding
import com.jetpackduba.gitnuro.repositoryopen.LogAction
import com.jetpackduba.gitnuro.repositoryopen.LogSearch
import com.jetpackduba.gitnuro.repositoryopen.LogState
import com.jetpackduba.gitnuro.repositoryopen.RepositoryOpenViewModel
import com.jetpackduba.gitnuro.theme.*
import com.jetpackduba.gitnuro.ui.components.AvatarImage
import com.jetpackduba.gitnuro.ui.components.ScrollableLazyColumn
import com.jetpackduba.gitnuro.ui.components.SearchBar
import com.jetpackduba.gitnuro.ui.components.tooltip.InstantTooltip
import com.jetpackduba.gitnuro.ui.components.tooltip.InstantTooltipPosition
import com.jetpackduba.gitnuro.ui.context_menu.*
import com.jetpackduba.gitnuro.ui.resizePointerIconEast
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.math.max
import org.eclipse.jgit.lib.Constants
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

private const val CANVAS_MIN_WIDTH = 100
private const val MIN_GRAPH_LANES = 2

private const val HORIZONTAL_SCROLL_PIXELS_MULTIPLIER = 10

private const val ARC_DIRECTION_LEFT = -1
private const val ARC_DIRECTION_RIGHT = 1

/**
 * Additional number of lanes to simulate to create a margin at the end of the graph.
 */
private const val MARGIN_GRAPH_LANES = 2
private const val LANE_WIDTH = 30f
private const val DIVIDER_WIDTH = 8

/**
 * The graph column fits the lanes of every commit but the outliers, which scroll horizontally. It ends half a lane
 * after the last lane it fits, between its nodes and those of the next lane, so it never cuts a node in half.
 */
private const val CANVAS_MAX_WIDTH = 300

/**
 * Only the most recent commits, the ones usually looked at, set the widths of the graph and refs areas.
 */
private const val RECENT_COMMITS_FOR_WIDTH = 200
private const val GRAPH_LANES_MIN_SLACK = 1f

/**
 * Width of the branches/tags area at the start of the graph column, when refs are shown in the graph column.
 * It fits the labels of every commit but the outliers, which are ellipsized.
 */
private const val REFS_MIN_WIDTH = 80
private const val REFS_MAX_WIDTH = 360
private const val REFS_MIN_SLACK = 40f

// Space around the label text: chip padding, ref icon and text padding
private const val REFS_CHIP_EXTRA_WIDTH = 46
// The line that joins the labels with the node, once per row
private const val REFS_LINE_WIDTH = 14
private const val REFS_REMOTE_ICON_WIDTH = 26
private const val REFS_CURRENT_BRANCH_ICON_WIDTH = 18
private const val REFS_COUNTER_WIDTH = 32

private const val LOG_BOTTOM_PADDING = 80

private const val MIN_COMMITS_BEFORE_REQUESTING_MORE = 200

private const val TAG = "LogView"

private val LocalLogStyle = staticCompositionLocalOf { LogStyle.NORMAL }

/**
 * Colors of the graph lanes. Every lane color of the log comes from here.
 */
@Composable
private fun laneColors(): List<Color> = MaterialTheme.colors.graphColors.ifEmpty { defaultGraphColors }

private fun List<Color>.forLane(lane: Int) = this[lane % size]

/**
 * Width of the graph lines, in dp.
 */
private val LogStyle.lineWidth get() = if (this == LogStyle.MINIMAL) 1.5f else 2f
private const val MINIMAL_NODE_SIZE = 10

// TODO Min size for message column
@Composable
fun Log(
    modifier: Modifier,
    viewModel: RepositoryOpenViewModel,
    selectedItem: SelectedItem,
    repositoryState: RepositoryState,
    onCreateBranch: (Commit) -> Unit,
    onResetBranch: (Commit) -> Unit,
    onCreateTag: (Commit) -> Unit,
    onChangeUpstreamBranch: (Branch) -> Unit,
    onRenameBranch: (Branch) -> Unit,
) {
    val logStatusState = viewModel.logState.collectAsState()
    val logStatus = logStatusState.value
    val verticalScrollState by viewModel.verticalListState.collectAsState()
    var graphPadding by remember(viewModel) { mutableStateOf(viewModel.graphPadding) }
    var refsPadding by remember(viewModel) { mutableStateOf(viewModel.refsPadding) }
    var searchFocusRequestKey by remember { mutableStateOf(0) }

    LaunchedEffect(viewModel) {
        viewModel.openSearchFlow.collect {
            if (it == CloseableView.LOG_SEARCH) {
                if (viewModel.logSearchFilterResults.value is LogSearch.NotSearching) {
                    viewModel.onAction(LogAction.SearchValueChange(""))
                }

                searchFocusRequestKey++
            }
        }
    }

    LaunchedEffect(verticalScrollState, logStatus.commitList) {
        launch {
            viewModel.focusCommit.collect { commit ->
                scrollToCommit(verticalScrollState, logStatus.commitList, commit.commit)
            }
        }
        launch {
            viewModel.scrollToUncommittedChanges.collect {
                scrollToUncommittedChanges(verticalScrollState, logStatus.commitList)
            }
        }
    }

    LaunchedEffect(selectedItem) {
        if (
            (selectedItem is SelectedItem.CommitBasedItem && selectedItem !is SelectedItem.CommitItem) ||
            (selectedItem is SelectedItem.CommitItem && selectedItem.scrollToItem)
        ) {
            scrollToCommit(verticalScrollState, logStatus.commitList, selectedItem.commit)
        }
    }

    Box(modifier) {
        LogView(
            logState = logStatus,
            verticalScrollState = verticalScrollState,
            selectedItem = selectedItem,
            repositoryState = repositoryState,
            graphPadding = graphPadding,
            refsPadding = refsPadding,
            onRequestMoreLogItems = { firstVisibleItemIndex -> viewModel.loadMoreLogItems(firstVisibleItemIndex) },
            onCreateBranch = onCreateBranch,
            onResetBranch = onResetBranch,
            onCreateTag = onCreateTag,
            onChangeUpstreamBranch = onChangeUpstreamBranch,
            onRenameBranch = onRenameBranch,
            onGraphPaddingChange = { newGraphPadding ->
                graphPadding += newGraphPadding
                viewModel.graphPadding = graphPadding
            },
            onRefsPaddingChange = { delta, minRefsPadding ->
                refsPadding = (refsPadding + delta).coerceAtLeast(minRefsPadding)
                viewModel.refsPadding = refsPadding
            },
            onAction = { viewModel.onAction(it) },
            searchView = {
                SearchFilter(
                    logViewModel = viewModel,
                    searchFilterResults = it,
                    searchFocused = { viewModel.addSearchToCloseableView() },
                    focusRequestKey = searchFocusRequestKey,
                )
            }
        )

        AnimatedVisibility(visible = logStatus.isLoading) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun LogView(
    logState: LogState,
    verticalScrollState: LazyListState,
    selectedItem: SelectedItem,
    repositoryState: RepositoryState,
    graphPadding: Float,
    refsPadding: Float,
    onRequestMoreLogItems: (Int) -> Unit,
    onCreateBranch: (Commit) -> Unit,
    onResetBranch: (Commit) -> Unit,
    onCreateTag: (Commit) -> Unit,
    onChangeUpstreamBranch: (Branch) -> Unit,
    onRenameBranch: (Branch) -> Unit,
    onGraphPaddingChange: (Float) -> Unit,
    onRefsPaddingChange: (delta: Float, min: Float) -> Unit,
    onAction: (LogAction) -> Unit,
    searchView: @Composable (LogSearch.SearchResults) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val hasUncommittedChanges = logState.hasUncommittedChanges
    val commitList = logState.commitList

    val horizontalScrollState = logState.horizontalScrollState
    val searchFilterValue = logState.searchFilter

    LaunchedEffect(verticalScrollState, logState) {
        snapshotFlow { verticalScrollState.firstVisibleItemIndex }
            .distinctUntilChanged()
            .collect {
                val commitsList = logState.commitList

                // TODO Check what would happen with a repo with multiple starting commits
                if (
                    commitsList.commits.isNotEmpty() &&
                    commitsList.commits.count() - it < MIN_COMMITS_BEFORE_REQUESTING_MORE &&
                    commitsList.commits.entries.last().value.commit.parentCount > 0
                ) {
                    printLog(TAG, "Requesting more items")
                    onRequestMoreLogItems(verticalScrollState.firstVisibleItemIndex)
                }
            }
    }

    val selectedCommit = if (selectedItem is SelectedItem.CommitBasedItem) {
        selectedItem.commit
    } else {
        null
    }

    Column(
        modifier = Modifier
            .background(MaterialTheme.colors.background)
            .fillMaxSize()
    ) {
        val fittedRefsWidth = rememberRefsWidth(logState)
        val refsWidth = if (fittedRefsWidth > 0f) max(fittedRefsWidth + refsPadding, REFS_MIN_WIDTH.toFloat()) else 0f
        // Dragging the refs divider offsets the fitted width, never below the minimum so dragging back responds at once
        val onRefsDrag: (Float) -> Unit = { delta -> onRefsPaddingChange(delta, REFS_MIN_WIDTH - fittedRefsWidth) }
        val lanesWidth = remember(commitList) {
            val lanes = commitList.values.take(RECENT_COMMITS_FOR_WIDTH).map { (it.passingLanes + it.mergingLanes + it.forkingOffLanes + it.lane).max().toFloat() }
            // Lane n is centered at (n + 1) lanes
            ((lanes.maxWithoutOutliers(GRAPH_LANES_MIN_SLACK) ?: MIN_GRAPH_LANES.toFloat()) + 1.5f) * LANE_WIDTH
        }.coerceIn(CANVAS_MIN_WIDTH.toFloat(), CANVAS_MAX_WIDTH.toFloat())

        var graphWidth = (lanesWidth + refsWidth + graphPadding).dp

        if (graphWidth.value < CANVAS_MIN_WIDTH + refsWidth) graphWidth = (CANVAS_MIN_WIDTH + refsWidth).dp

        val maxLinePosition = if (commitList.isNotEmpty())
            commitList.maxLane
        else
            MIN_GRAPH_LANES

        var graphRealWidth = ((maxLinePosition + MARGIN_GRAPH_LANES) * LANE_WIDTH + refsWidth).dp

        // Using remember(graphRealWidth, graphWidth) makes the selected background color glitch when changing tabs
        if (graphRealWidth < graphWidth) {
            graphRealWidth = graphWidth
        }


        if (searchFilterValue is LogSearch.SearchResults) {
            searchView(searchFilterValue)
        }

        GraphHeader(
            graphWidth = graphWidth,
            refsWidth = refsWidth.dp,
            onRefsWidthChange = onRefsDrag,
            onPaddingChange = {
                onGraphPaddingChange(it)
            },
            onShowSearch = {
                onAction(LogAction.SearchValueChange(""))
            }
        )

        Box {

            // This Box is only used to get a scroll state. With this scroll state we will manually add an offset in
            // the messages list
            Box(
                Modifier
                    .width(graphWidth)
                    .fillMaxHeight()
                    .horizontalScroll(horizontalScrollState)
                    .padding(bottom = 8.dp)
            ) {
                // The content has to be bigger in order to show the scroll bar in the parent component
                Box(
                    modifier = Modifier.width(graphRealWidth)
                )
            }

            CompositionLocalProvider(LocalLogStyle provides logState.logStyle) {
                CommitsList(
                    scrollState = verticalScrollState,
                    horizontalScrollState = horizontalScrollState,
                    hasUncommittedChanges = hasUncommittedChanges,
                    searchFilter = if (searchFilterValue is LogSearch.SearchResults) searchFilterValue.commits else null,
                    selectedCommit = selectedCommit,
                    logState = logState,
                    repositoryState = repositoryState,
                    selectedItem = selectedItem,
                    commitList = commitList,
                    branches = logState.branches,
                    tags = logState.tags,
                    stashes = logState.stashes,
                    graphWidth = graphWidth,
                    refsWidth = refsWidth.dp,
                    onCreateBranch = onCreateBranch,
                    onResetBranch = onResetBranch,
                    onCreateTag = onCreateTag,
                    onChangeUpstreamBranch = onChangeUpstreamBranch,
                    onRenameBranch = onRenameBranch,
                    onAction = onAction,
                )
            }

            val density = LocalDensity.current.density
            DividerLog(
                modifier = Modifier.draggable(
                    rememberDraggableState {
                        onGraphPaddingChange(it / density)
                    }, Orientation.Horizontal
                ),
                graphWidth = graphWidth,
            )


            // Scrollbar used to scroll horizontally the graph nodes
            // Added after every component to have the highest priority when clicking
            HorizontalScrollbar(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .width(graphWidth)
                    .padding(start = 4.dp, bottom = 4.dp), style = LocalScrollbarStyle.current.copy(
                    unhoverColor = MaterialTheme.colors.scrollbarNormal,
                    hoverColor = MaterialTheme.colors.scrollbarHover,
                ),
                adapter = rememberScrollbarAdapter(horizontalScrollState)
            )

            val isFirstItemVisible by remember(verticalScrollState) {
                derivedStateOf { verticalScrollState.firstVisibleItemIndex > 0 }
            }

            if (isFirstItemVisible) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 16.dp)
                        .clip(RoundedCornerShape(50))
                        .handMouseClickable {
                            scope.launch {
                                verticalScrollState.scrollToItem(0)
                            }
                        }
                        .background(MaterialTheme.colors.primary)
                        .padding(vertical = 4.dp, horizontal = 8.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            painterResource(Res.drawable.align_top),
                            contentDescription = null,
                            tint = MaterialTheme.colors.onPrimary,
                            modifier = Modifier.size(20.dp),
                        )

                        Text(
                            text = "Scroll to top",
                            modifier = Modifier.padding(start = 8.dp),
                            color = MaterialTheme.colors.onPrimary,
                            maxLines = 1,
                            style = MaterialTheme.typography.body2,
                        )
                    }
                }
            }
        }
    }
}

suspend fun scrollToCommit(
    verticalScrollState: LazyListState,
    commitList: GraphCommits,
    commit: Commit,
) {
    val index = commitList.commits.entries.indexOfFirst { it.value.hash == commit?.hash }
    // TODO Show a message informing the user why we aren't scrolling
    // Index can be -1 if the ref points to a commit that is not shown in the graph due to the limited
    // number of displayed commits.
    val isCommitAlreadyVisible = verticalScrollState.layoutInfo.visibleItemsInfo.any {
        (it.key as? String).orEmpty().contains(commit.message)
    }

    if (!isCommitAlreadyVisible) {
        if (index >= 0) verticalScrollState.scrollToItem(index)
    }
}

suspend fun scrollToUncommittedChanges(
    verticalScrollState: LazyListState,
    commitList: GraphCommits,
) {
    if (commitList.isNotEmpty())
        verticalScrollState.scrollToItem(0)
}

@Composable
fun SearchFilter(
    logViewModel: RepositoryOpenViewModel,
    searchFilterResults: LogSearch.SearchResults,
    searchFocused: () -> Unit,
    focusRequestKey: Int,
) {
    val scope = rememberCoroutineScope()
    var searchFilterText by remember { mutableStateOf(logViewModel.savedSearchFilter) }

    SearchBar(
        text = searchFilterText,
        onTextChange = {
            searchFilterText = it
            logViewModel.onSearchValueChanged(it)
        },
        label = "Search by message, author name or commit ID",
        index = searchFilterResults.index,
        totalCount = searchFilterResults.totalCount,
        onPrevious = { scope.launch { logViewModel.selectPreviousFilterCommit() } },
        onNext = { scope.launch { logViewModel.selectNextFilterCommit() } },
        onClose = { logViewModel.closeSearch() },
        onFocused = searchFocused,
        focusRequestKey = focusRequestKey,
    )
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun CommitsList(
    scrollState: LazyListState,
    hasUncommittedChanges: Boolean,
    searchFilter: List<GraphCommit>?,
    selectedCommit: Commit?,
    logState: LogState,
    repositoryState: RepositoryState,
    selectedItem: SelectedItem,
    commitList: GraphCommits,
    branches: Map<String, List<Branch>>,
    tags: Map<String, List<Tag>>,
    stashes: HashSet<String>,
    onAction: (LogAction) -> Unit,
    onCreateBranch: (Commit) -> Unit,
    onResetBranch: (Commit) -> Unit,
    onCreateTag: (Commit) -> Unit,
    onChangeUpstreamBranch: (Branch) -> Unit,
    onRenameBranch: (Branch) -> Unit,
    graphWidth: Dp,
    refsWidth: Dp,
    horizontalScrollState: ScrollState,
) {
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboard.current

    scrollOnUncommittedChangesAppear(scrollState, hasUncommittedChanges)
    scrollOnNewCommitAdded(scrollState, commitList.commits)

    ScrollableLazyColumn(
        state = scrollState,
        modifier = Modifier
            .fillMaxSize()
            // The underlying composable assigned to the horizontal scroll bar won't be receiving the scroll events
            // because the commits list will consume the events, so this code tries to scroll manually when it detects
            // horizontal scrolling
            .onPointerEvent(PointerEventType.Scroll) { pointerEvent ->
                scope.launch {
                    val xScroll = pointerEvent.changes.map { it.scrollDelta.x }.sum()
                    horizontalScrollState.scrollBy(xScroll * HORIZONTAL_SCROLL_PIXELS_MULTIPLIER)
                }
            },
    ) {
        if (
            hasUncommittedChanges ||
            repositoryState.isMerging ||
            repositoryState.isRebasing ||
            repositoryState.isCherryPicking
        ) {
            item {
                Box(
                    modifier = Modifier.height(MaterialTheme.linesHeight.logCommitHeight)
                        .clipToBounds()
                        .fillMaxWidth()
                        .handMouseClickable { onAction(LogAction.UncommittedChangesSelected) }
                ) {
                    Box(
                        modifier = Modifier
                            .padding(start = refsWidth)
                            .clipToBounds()
                    ) {
                        UncommittedChangesGraphNode(
                            hasPreviousCommits = commitList.commits.isNotEmpty(),
                            isSelected = selectedItem is SelectedItem.UncommittedChanges,
                            modifier = Modifier.offset(-horizontalScrollState.value.dp)
                        )
                    }

                    UncommittedChangesLine(
                        graphWidth = graphWidth,
                        isSelected = selectedItem == SelectedItem.UncommittedChanges,
                        statusSummary = logState.statusSummary,
                        repositoryState = repositoryState,
                    )
                }
            }
        }

        // Setting a key makes the graph preserve the scroll position when a new line has been added on top (uncommitted changes)
        // Therefore, after popping a stash, the uncommitted changes wouldn't be visible and requires the user scrolling.
        // TODO This should be improved in case it's a dangling branch, shouldn't happen often but could be a thing
        items(
            items = commitList.values.toList(),
            key = { commit ->
                commit.hash + commit.lane + branches[commit.hash].orEmpty().joinToString() + tags[commit.hash].orEmpty()
                    .joinToString()
            },
        )
        { graphNode ->
            val isStash = stashes.contains(graphNode.hash)
            CommitLine(
                graphWidth = graphWidth,
                refsWidth = refsWidth,
                graphNode = graphNode,
                isSelected = selectedCommit?.hash == graphNode.hash,
                showInAmend = logState.currentBranch?.hash == graphNode.hash && !hasUncommittedChanges,
                showAuthor = logState.showAuthor,
                showAuthorWithEmail = logState.showAuthorWithEmail,
                isStash = isStash,
                branches = branches[graphNode.hash].orEmpty(),
                tags = tags[graphNode.hash].orEmpty(),
                refsInGraphColumn = logState.refsInGraphColumn,
                tintRow = logState.tintRows,
                currentBranch = logState.currentBranch,
                matchesSearchFilter = searchFilter?.contains(graphNode),
                horizontalScrollState = horizontalScrollState,
                showCreateNewBranch = { onCreateBranch(graphNode.commit) },
                showCreateNewTag = { onCreateTag(graphNode.commit) },
                resetBranch = { onResetBranch(graphNode.commit) },
                groupBranchesWithRemotes = logState.groupBranchesWithRemotes,
                onMergeBranch = { onAction(LogAction.Merge(it)) },
                onMergeCurrentInto = { onAction(LogAction.MergeCurrentInto(it)) },
                onFetchBranch = { onAction(LogAction.FetchBranch(it)) },
                onPullBranch = { onAction(LogAction.PullBranch(it)) },
                onDeleteBranch = { onAction(LogAction.DeleteBranch(it)) },
                onDeleteRemoteBranch = { onAction(LogAction.DeleteRemoteBranch(it)) },
                onCheckoutTag = { onAction(LogAction.CheckoutTag(it)) },
                onDeleteTag = { onAction(LogAction.DeleteTag(it)) },
                onPushToRemoteBranch = { onAction(LogAction.PushToRemoteBranch(it)) },
                onPullFromRemoteBranch = { onAction(LogAction.PullFromRemoteBranch(it)) },
                onRebaseBranch = { onAction(LogAction.Rebase(it)) },
                onRebaseInteractive = { onAction(LogAction.RebaseInteractive(graphNode.commit)) },
                onRevCommitSelected = { onAction(LogAction.CommitSelected(graphNode.commit, isStash)) },
                onChangeDefaultUpstreamBranch = { onChangeUpstreamBranch(it) },
                onRenameBranch = { onRenameBranch(it) },
                onDeleteStash = { onAction(LogAction.DeleteStash(graphNode.commit)) },
                onApplyStash = { onAction(LogAction.ApplyStash(graphNode.commit)) },
                onPopStash = { onAction(LogAction.PopStash(graphNode.commit)) },
                onShowStatusAmending = { onAction(LogAction.ShowStatusAmending) },
                onCheckoutCommit = { onAction(LogAction.CheckoutCommit(graphNode.commit)) },
                onRevertCommit = { onAction(LogAction.RevertCommit(graphNode.commit)) },
                onCherryPickCommit = { onAction(LogAction.CherryPickCommit(graphNode.commit)) },
                onCheckoutRemoteBranch = { onAction(LogAction.CheckoutRemoteBranch(it)) },
                onCheckoutBranch = { onAction(LogAction.CheckoutBranch(it)) },
                onCopyBranchNameToClipboard = {
                    scope.launch {
                        clipboard.setClipboardText(it.simpleName)
                    }
                },
            )
        }

        item {
            Box(modifier = Modifier.height(LOG_BOTTOM_PADDING.dp))
        }
    }
}

@Composable
private fun scrollOnUncommittedChangesAppear(
    scrollState: LazyListState,
    hasUncommittedChanges: Boolean
) {
    // On scrollstate/tab change this is reset to prevent triggering a scroll in other tabs
    val isFirst = remember(scrollState) { booleanArrayOf(true) }

    LaunchedEffect(scrollState, hasUncommittedChanges) {
        if (isFirst[0]) {
            isFirst[0] = false
            return@LaunchedEffect
        }

        if (hasUncommittedChanges && scrollState.firstVisibleItemIndex == 1) {
            scrollState.scrollToItem(0)
        }
    }
}

@Composable
private fun scrollOnNewCommitAdded(
    scrollState: LazyListState,
    commits: LinkedHashMap<String, GraphCommit>,
) {
    // On scrollstate/tab change this is reset to prevent triggering a scroll in other tabs
    val isFirst = remember(scrollState) { booleanArrayOf(true) }

    LaunchedEffect(scrollState, commits.keys.firstOrNull()) {
        if (isFirst[0]) {
            isFirst[0] = false
            return@LaunchedEffect
        }

        scrollState.scrollToItem(0)
    }
}


@Composable
fun GraphHeader(
    graphWidth: Dp,
    refsWidth: Dp,
    onRefsWidthChange: (Float) -> Unit,
    onPaddingChange: (Float) -> Unit,
    onShowSearch: () -> Unit,
) {
    Box(
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .background(MaterialTheme.colors.tertiarySurface),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val density = LocalDensity.current.density

            // Branches beside the graph get their own header, whose divider sets their width
            if (refsWidth > 0.dp) {
                Text(
                    modifier = Modifier
                        .width(refsWidth - (DIVIDER_WIDTH / 2).dp)
                        .padding(start = 16.dp),
                    text = stringResource(Res.string.settings_entry_branches),
                    color = MaterialTheme.colors.onBackground,
                    style = MaterialTheme.typography.body2,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                SimpleDividerLog(
                    modifier = Modifier.draggable(
                        rememberDraggableState { onRefsWidthChange(it / density) },
                        Orientation.Horizontal,
                    ),
                )
            }

            Text(
                modifier = Modifier
                    .width(if (refsWidth > 0.dp) graphWidth - refsWidth - (DIVIDER_WIDTH / 2).dp else graphWidth)
                    .padding(start = 16.dp),
                text = "Graph",
                color = MaterialTheme.colors.onBackground,
                style = MaterialTheme.typography.body2,
                maxLines = 1,
            )

            SimpleDividerLog(
                modifier = Modifier.draggable(
                    rememberDraggableState {
                        onPaddingChange(it / density) // Divide by density for screens with scaling > 1
                    }, Orientation.Horizontal
                ),
            )

            Text(
                modifier = Modifier
                    .padding(start = 16.dp)
                    .weight(1f),
                text = "Message",
                color = MaterialTheme.colors.onBackground,
                style = MaterialTheme.typography.body2,
                maxLines = 1,
            )

            IconButton(
                modifier = Modifier
                    .padding(end = 8.dp)
                    .handOnHover(),
                onClick = onShowSearch
            ) {
                Icon(
                    painterResource(Res.drawable.search),
                    modifier = Modifier.size(18.dp),
                    contentDescription = null,
                    tint = MaterialTheme.colors.onBackground,
                )
            }
        }
    }
}

@Composable
fun UncommittedChangesLine(
    graphWidth: Dp,
    isSelected: Boolean,
    repositoryState: RepositoryState,
    statusSummary: StatusSummary,
) {
    Row(
        modifier = Modifier
            .height(MaterialTheme.linesHeight.logCommitHeight)
            .padding(start = graphWidth)
            .backgroundIf(isSelected, MaterialTheme.colors.backgroundSelected)
            .padding(DIVIDER_WIDTH.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val text = when {
            repositoryState.isRebasing -> "Pending changes to rebase"
            repositoryState.isMerging -> "Pending changes to merge"
            repositoryState.isCherryPicking -> "Pending changes to cherry-pick"
            repositoryState.isReverting -> "Pending changes to revert"
            else -> "Uncommitted changes"
        }

        Text(
            text = text,
            fontStyle = FontStyle.Italic,
            modifier = Modifier.padding(start = 16.dp),
            style = MaterialTheme.typography.body2,
            maxLines = 1,
            color = MaterialTheme.colors.onBackground,
        )

        Spacer(modifier = Modifier.weight(1f))

        LogStatusSummary(
            statusSummary = statusSummary,
            modifier = Modifier.padding(horizontal = 8.dp),
        )
    }
}

@Composable
fun LogStatusSummary(statusSummary: StatusSummary, modifier: Modifier) {
    Row(
        modifier = modifier,
    ) {
        if (statusSummary.modifiedCount > 0) {
            SummaryEntry(
                count = statusSummary.modifiedCount,
                icon = Res.drawable.edit_filled,
                color = MaterialTheme.colors.modifyFile,
            )
        }

        if (statusSummary.addedCount > 0) {
            SummaryEntry(
                count = statusSummary.addedCount,
                icon = Res.drawable.add,
                color = MaterialTheme.colors.addFile,
            )
        }

        if (statusSummary.deletedCount > 0) {
            SummaryEntry(
                count = statusSummary.deletedCount,
                icon = Res.drawable.delete_filled,
                color = MaterialTheme.colors.deleteFile,
            )
        }

        if (statusSummary.conflictingCount > 0) {
            SummaryEntry(
                count = statusSummary.conflictingCount,
                icon = Res.drawable.warning,
                color = MaterialTheme.colors.conflictFile,
            )
        }
    }
}

@Composable
fun SummaryEntry(
    count: Int, icon: DrawableResource, color: Color,
) {
    Row(
        modifier = Modifier.padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.body2,
            color = MaterialTheme.colors.onBackground,
        )

        Icon(
            painter = painterResource(icon), tint = color, contentDescription = null, modifier = Modifier.size(14.dp)
        )
    }
}

@Composable
private fun CommitLine(
    graphWidth: Dp,
    refsWidth: Dp,
    graphNode: GraphCommit,
    isSelected: Boolean,
    currentBranch: Branch?,
    showAuthor: Boolean,
    showAuthorWithEmail: Boolean,
    isStash: Boolean,
    showInAmend: Boolean,
    matchesSearchFilter: Boolean?,
    showCreateNewBranch: () -> Unit,
    showCreateNewTag: () -> Unit,
    resetBranch: () -> Unit,
    groupBranchesWithRemotes: Boolean,
    onApplyStash: () -> Unit,
    onPopStash: () -> Unit,
    onDeleteStash: () -> Unit,
    onMergeBranch: (Branch) -> Unit,
    onMergeCurrentInto: (Branch) -> Unit,
    onFetchBranch: (Branch) -> Unit,
    onPullBranch: (Branch) -> Unit,
    onDeleteBranch: (Branch) -> Unit,
    onDeleteRemoteBranch: (Branch) -> Unit,
    onCheckoutTag: (Tag) -> Unit,
    onDeleteTag: (Tag) -> Unit,
    onPushToRemoteBranch: (Branch) -> Unit,
    onPullFromRemoteBranch: (Branch) -> Unit,
    onRebaseBranch: (Branch) -> Unit,
    onRevCommitSelected: () -> Unit,
    onRebaseInteractive: () -> Unit,
    onShowStatusAmending: () -> Unit,
    onCheckoutCommit: () -> Unit,
    onRevertCommit: () -> Unit,
    onCherryPickCommit: () -> Unit,
    onCheckoutRemoteBranch: (Branch) -> Unit,
    onCheckoutBranch: (Branch) -> Unit,
    onChangeDefaultUpstreamBranch: (Branch) -> Unit,
    onRenameBranch: (Branch) -> Unit,
    onCopyBranchNameToClipboard: (Branch) -> Unit,
    horizontalScrollState: ScrollState,
    branches: List<Branch>,
    tags: List<Tag>,
    refsInGraphColumn: Boolean,
    tintRow: Boolean,
) {
    val logStyle = LocalLogStyle.current
    val isLastCommitOfCurrentBranch = currentBranch?.hash == graphNode.hash

    ContextMenu(
        items = {
            if (isStash) {
                stashesContextMenuItems(
                    onApply = onApplyStash,
                    onPop = onPopStash,
                    onDelete = onDeleteStash,
                )
            } else {
                logContextMenu(
                    onShowStatusAmending = onShowStatusAmending,
                    onCheckoutCommit = onCheckoutCommit,
                    onCreateNewBranch = showCreateNewBranch,
                    onCreateNewTag = showCreateNewTag,
                    onRevertCommit = onRevertCommit,
                    onCherryPickCommit = onCherryPickCommit,
                    onRebaseInteractive = onRebaseInteractive,
                    onResetBranch = { resetBranch() },
                    isLastCommit = isLastCommitOfCurrentBranch,
                    showInAmend = showInAmend,
                )
            }
        },
    ) {
        Box(
            modifier = Modifier
                .height(MaterialTheme.linesHeight.logCommitHeight)
                .handMouseClickable { onRevCommitSelected() }
        ) {
            val nodeColor = laneColors().forLane(graphNode.lane)

            val hasRefs = !isStash && (tags.isNotEmpty() || branches.isNotEmpty())

            val refs: @Composable () -> Unit = {
                if (!isStash) {
                    CommitRefs(
                        compact = refsInGraphColumn,
                        currentBranch = currentBranch,
                        tags = tags,
                        branches = branches,
                        color = nodeColor,
                        groupBranchesWithRemotes = groupBranchesWithRemotes,
                        onCheckoutBranch = { ref ->
                            if (ref.isRemote) {
                                onCheckoutRemoteBranch(ref)
                            } else {
                                onCheckoutBranch(ref)
                            }
                        },
                        onMergeBranch = onMergeBranch,
                        onMergeCurrentInto = onMergeCurrentInto,
                        onFetchBranch = onFetchBranch,
                        onPullBranch = onPullBranch,
                        onDeleteBranch = onDeleteBranch,
                        onDeleteRemoteBranch = onDeleteRemoteBranch,
                        onCheckoutTag = onCheckoutTag,
                        onDeleteTag = onDeleteTag,
                        onRebaseBranch = onRebaseBranch,
                        onPushRemoteBranch = onPushToRemoteBranch,
                        onPullRemoteBranch = onPullFromRemoteBranch,
                        onChangeDefaultUpstreamBranch = onChangeDefaultUpstreamBranch,
                        onRenameBranch = onRenameBranch,
                        onCopyBranchNameToClipboard = onCopyBranchNameToClipboard,
                    )
                }
            }

            // Clipped to its column, so the row doesn't need a background to hide what overflows
            Row(modifier = Modifier.width(graphWidth).fillMaxHeight()) {
                if (refsInGraphColumn) {
                    Box(
                        modifier = Modifier
                            .width(refsWidth)
                            .fillMaxHeight()
                            .backgroundIf(isSelected, MaterialTheme.colors.backgroundSelected),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            refs()

                            // Connects the label with the node, continued by CommitsGraph
                            if (hasRefs) {
                                Box(modifier = Modifier.weight(1f).height(logStyle.lineWidth.dp).background(nodeColor))
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .clipToBounds()
                        .fillMaxHeight()
                        .fillMaxWidth()
                        .offset(-horizontalScrollState.value.dp)
                ) {
                    CommitsGraph(
                        modifier = Modifier
                            .fillMaxHeight(),
                        plotCommit = graphNode,
                        isStash = isStash,
                        nodeColor = nodeColor,
                        isSelected = isSelected,
                        smallNode = refsInGraphColumn,
                        drawRefLine = refsInGraphColumn && hasRefs,
                    )
                }
            }

            Box(
                modifier = Modifier
                    .padding(start = graphWidth)
                    .fillMaxHeight()
                    .backgroundIf(isSelected, MaterialTheme.colors.backgroundSelected)
                    .backgroundIf(tintRow && !isSelected, nodeColor.copy(alpha = 0.08f))
            ) {

                if (matchesSearchFilter == true) {
                    Box(
                        modifier = Modifier
                            .padding(start = DIVIDER_WIDTH.dp)
                            .background(MaterialTheme.colors.secondary)
                            .fillMaxHeight()
                            .width(4.dp)
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(end = 4.dp),
                ) {
                    CommitMessage(
                        graphCommit = graphNode,
                        nodeColor = nodeColor,
                        matchesSearchFilter = matchesSearchFilter,
                        showAuthor = showAuthor,
                        showAuthorWithEmail = showAuthorWithEmail,
                        refs = if (refsInGraphColumn) null else refs,
                    )
                }
            }
        }
    }
}

@Composable
fun CommitMessage(
    graphCommit: GraphCommit,
    nodeColor: Color,
    matchesSearchFilter: Boolean?,
    showAuthor: Boolean,
    showAuthorWithEmail: Boolean,
    refs: (@Composable () -> Unit)?,
) {
    Row(
        modifier = Modifier.fillMaxSize()
            .hoverable(
                // This modifier is added just to prevent committer tooltip is shown then it is underneath this message
                remember { MutableInteractionSource() },
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (refs != null) {
            Row(modifier = Modifier.padding(start = 16.dp)) { refs() }
        }

        val message = remember(graphCommit.hash) {
            graphCommit.commit.shortMessage
        }

        Text(
            text = message,
            modifier = Modifier
                .padding(start = 8.dp)
                .weight(1f),
            style = MaterialTheme.typography.body2,
            color = if (matchesSearchFilter == false) MaterialTheme.colors.onBackgroundSecondary else MaterialTheme.colors.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        val tooltipTime = graphCommit.date.toSmartSystemString(allowRelative = false, showTime = true)

        InstantTooltip(
            text = "$tooltipTime - ${graphCommit.author.formatted(true)}",
            modifier = Modifier.padding(horizontal = 16.dp),
            position = InstantTooltipPosition.LEFT,
        ) {
            Column(
                horizontalAlignment = Alignment.End,
            ) {
                Text(
                    text = graphCommit.date.toSmartSystemString(),
                    style = MaterialTheme.typography.caption,
                    color = MaterialTheme.colors.onBackgroundSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                if (showAuthor) {
                    Text(
                        text = graphCommit.author.formatted(showEmail = showAuthorWithEmail),
                        style = MaterialTheme.typography.caption,
                        color = MaterialTheme.colors.onBackgroundSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/**
 * Tags and branches of a commit. [compact] shows the refs that fit the refs area of the graph column (the current
 * branch first, then the other branches, then tags) plus a "+N" counter for the rest. [flat] uses colored labels instead of bordered chips.
 */
@Composable
fun CommitRefs(
    compact: Boolean,
    currentBranch: Branch?,
    tags: List<Tag>,
    branches: List<Branch>,
    color: Color,
    groupBranchesWithRemotes: Boolean,
    onCheckoutBranch: (ref: Branch) -> Unit,
    onMergeBranch: (ref: Branch) -> Unit,
    onMergeCurrentInto: (ref: Branch) -> Unit,
    onFetchBranch: (ref: Branch) -> Unit,
    onPullBranch: (ref: Branch) -> Unit,
    onDeleteBranch: (ref: Branch) -> Unit,
    onDeleteRemoteBranch: (ref: Branch) -> Unit,
    onRebaseBranch: (ref: Branch) -> Unit,
    onCheckoutTag: (tag: Tag) -> Unit,
    onDeleteTag: (tag: Tag) -> Unit,
    onPushRemoteBranch: (ref: Branch) -> Unit,
    onPullRemoteBranch: (ref: Branch) -> Unit,
    onChangeDefaultUpstreamBranch: (ref: Branch) -> Unit,
    onRenameBranch: (ref: Branch) -> Unit,
    onCopyBranchNameToClipboard: (ref: Branch) -> Unit,
) {
    val flat = LocalLogStyle.current == LogStyle.FLAT
    val branchesGrouped = remember(groupBranchesWithRemotes) {
        getBranchesGrouped(groupBranchesWithRemotes, branches)
    }

    val textMeasurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.body2
    val density = LocalDensity.current.density

    BoxWithConstraints {
        val sortedBranches = remember(branchesGrouped, currentBranch) {
            branchesGrouped.sortedByDescending { it.first.isSameBranch(currentBranch) }
        }
        // Compact: the refs that fit, so widening the column shows more of them
        val fittingRefs = if (compact) {
            val widths = remember(sortedBranches, tags, currentBranch, style, density) {
                sortedBranches.map { (branch, trackingRemoteBranch) ->
                    textMeasurer.refLabelWidth(branch.logName, style, density, trackingRemoteBranch != null, branch.isSameBranch(currentBranch))
                } + tags.map { textMeasurer.refLabelWidth(it.simpleName, style, density) }
            }
            fittingRefsCount(widths, maxWidth.value - REFS_LINE_WIDTH)
        } else {
            Int.MAX_VALUE
        }
        val shownBranches = if (compact) sortedBranches.take(fittingRefs) else branchesGrouped
        val shownTags = if (compact) tags.take((fittingRefs - sortedBranches.size).coerceAtLeast(0)) else tags
        val hiddenRefs = tags.filterNot { it in shownTags }.map { it.simpleName } +
                branchesGrouped.filterNot { it in shownBranches }.map { it.first.logName }

        Row(verticalAlignment = Alignment.CenterVertically) {
            // Compact: the refs before the last one fit whole, so only the last one shrinks. Equal weights would cap
            // every label to an equal share of the row, cutting a long name beside a short one.
            val shrink = Modifier.weight(1f, fill = false)
            val tagChips: @Composable () -> Unit = {
                for ((i, tag) in shownTags.withIndex()) {
                    Box(modifier = if (!compact || i == shownTags.lastIndex) shrink else Modifier) {
                        TagChip(
                            tag = tag,
                            color = color,
                            onCheckoutTag = { onCheckoutTag(tag) },
                            onDeleteTag = { onDeleteTag(tag) },
                        )
                    }
                }
            }

            // Compact: branches first, as they come first when fitting
            if (!compact) tagChips()

            for ((i, branchPair) in shownBranches.withIndex()) {
                val (branch, trackingRemoteBranch) = branchPair
                val isLast = i == shownBranches.lastIndex && shownTags.isEmpty()
                Box(modifier = if (!compact || isLast) shrink else Modifier) {
                    BranchChip(
                        branch = branch,
                        trackingRemoteBranch = trackingRemoteBranch,
                        color = color,
                        currentBranch = currentBranch,
                        isCurrentBranch = branch.isSameBranch(currentBranch),
                        onCheckoutBranch = { onCheckoutBranch(it) },
                        onMergeBranch = { onMergeBranch(it) },
                        onMergeCurrentInto = { onMergeCurrentInto(it) },
                        onFetchBranch = { onFetchBranch(it) },
                        onPullBranch = { onPullBranch(it) },
                        onDeleteBranch = { onDeleteBranch(it) },
                        onDeleteRemoteBranch = { onDeleteRemoteBranch(it) },
                        onRebaseBranch = { onRebaseBranch(it) },
                        onPullRemoteBranch = { onPullRemoteBranch(it) },
                        onPushRemoteBranch = { onPushRemoteBranch(it) },
                        onChangeDefaultUpstreamBranch = { onChangeDefaultUpstreamBranch(it) },
                        onRenameBranch = { onRenameBranch(it) },
                        onCopyBranchNameToClipboard = { onCopyBranchNameToClipboard(it) },
                    )
                }
            }

            if (compact) tagChips()

            if (hiddenRefs.isNotEmpty()) {
                InstantTooltip(
                    text = hiddenRefs.joinToString("\n"),
                    position = InstantTooltipPosition.RIGHT,
                ) {
                    Text(
                        text = "+${hiddenRefs.size}",
                        style = MaterialTheme.typography.caption,
                        color = if (flat) MaterialTheme.colors.onBackground else MaterialTheme.colors.background,
                        maxLines = 1,
                        modifier = Modifier
                            .padding(end = 4.dp)
                            .clip(RoundedCornerShape(if (flat) 3.dp else 16.dp))
                            .background(if (flat) flatChipBackground(color) else color)
                            .padding(horizontal = 6.dp, vertical = 3.dp),
                    )
                }
            }
        }
    }
}

/**
 * Width of the refs area beside the graph, in dp: fits the label [CommitRefs] shows in compact mode for most commits.
 * Only the refs of the last [RECENT_COMMITS_FOR_WIDTH] commits count, and only branch labels when there are any:
 * tags are usually many short versions, which would make every branch name look like an outlier.
 */
@Composable
private fun rememberRefsWidth(logState: LogState): Float {
    if (!logState.refsInGraphColumn) return 0f

    val textMeasurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.body2
    val density = LocalDensity.current.density

    return remember(logState.commitList, logState.branches, logState.tags, logState.currentBranch, logState.groupBranchesWithRemotes, style, density) {
        val recentHashes = logState.commitList.keys.take(RECENT_COMMITS_FOR_WIDTH)
        val (branchWidths, tagWidths) = recentHashes.mapNotNull { hash ->
            val tags = logState.tags[hash].orEmpty()
            val branches = getBranchesGrouped(logState.groupBranchesWithRemotes, logState.branches[hash].orEmpty())
            val shownBranch = branches.firstOrNull { it.first.isSameBranch(logState.currentBranch) } ?: branches.firstOrNull()
            val label = shownBranch?.first?.logName ?: tags.firstOrNull()?.simpleName ?: return@mapNotNull null

            val width = textMeasurer.refLabelWidth(
                label = label,
                style = style,
                density = density,
                trackingRemote = shownBranch?.second != null,
                isCurrentBranch = shownBranch?.first?.isSameBranch(logState.currentBranch) == true,
            ) + REFS_LINE_WIDTH + (if (branches.size + tags.size > 1) REFS_COUNTER_WIDTH else 0)

            (shownBranch != null) to width
        }.partition { it.first }

        (branchWidths.ifEmpty { tagWidths }.map { it.second }.maxWithoutOutliers(REFS_MIN_SLACK) ?: 0f).coerceIn(REFS_MIN_WIDTH.toFloat(), REFS_MAX_WIDTH.toFloat())
    }
}

/**
 * Width in dp of a ref label of [CommitRefs] in compact mode, with its icons.
 */
private fun TextMeasurer.refLabelWidth(
    label: String,
    style: TextStyle,
    density: Float,
    trackingRemote: Boolean = false,
    isCurrentBranch: Boolean = false,
): Float = measure(label, style, maxLines = 1).size.width / density +
        REFS_CHIP_EXTRA_WIDTH +
        (if (trackingRemote) REFS_REMOTE_ICON_WIDTH else 0) +
        (if (isCurrentBranch) REFS_CURRENT_BRANCH_ICON_WIDTH else 0)

/**
 * How many labels of [widths] fit one after another in [available] dp, leaving room for the "+N" counter when some
 * are left out. The first one is always shown, ellipsized if needed.
 */
internal fun fittingRefsCount(widths: List<Float>, available: Float): Int {
    var used = 0f
    for (i in widths.indices) {
        used += widths[i]
        val hidden = widths.size - i - 1
        if (i > 0 && used + (if (hidden > 0) REFS_COUNTER_WIDTH else 0) > available) return i
    }
    return widths.size
}

/**
 * Largest value that isn't an outlier, so a few extreme rows don't set the size of everything else, while values
 * only a bit above the rest still fit. Outliers are above Q3 + 1.5 × IQR (Tukey's fence), and at least [minSlack]
 * above Q3, for when most values are equal and the IQR is 0.
 */
internal fun List<Float>.maxWithoutOutliers(minSlack: Float): Float? {
    if (isEmpty()) return null

    val sorted = sorted()
    val q1 = sorted[(sorted.size - 1) / 4]
    val q3 = sorted[(sorted.size * 3 - 1) / 4]
    val fence = q3 + max(1.5f * (q3 - q1), minSlack)

    return sorted.last { it <= fence }
}

fun getBranchesGrouped(groupBranches: Boolean, branches: List<Branch>): List<Pair<Branch, Branch?>> {
    return if (groupBranches) {
        val branchesToSkip = mutableListOf<Branch>()

        branches.mapNotNull { branch ->
            if (branchesToSkip.contains(branch)) {
                return@mapNotNull null
            }

            val trackingBranch = branch.trackingBranch
            val trackingRemoteBranch = if (branch.matchesTrackingBranchName && trackingBranch != null) {
                val remoteBranchInSameCommit = branches.firstOrNull {
                    it.isRemote && it.remoteName == trackingBranch.remote &&
                            it.simpleName == trackingBranch.branch
                }

                if (remoteBranchInSameCommit != null) {
                    branchesToSkip.add(remoteBranchInSameCommit)
                    remoteBranchInSameCommit
                } else {
                    null
                }
            } else {
                null
            }

            branch to trackingRemoteBranch
        }
    } else {
        branches.map { it to (null as Branch?) }
    }
}

@Composable
fun DividerLog(modifier: Modifier, graphWidth: Dp) {
    Box(
        modifier = Modifier
            .padding(start = graphWidth)
            .width(DIVIDER_WIDTH.dp)
            .then(modifier)
            .pointerHoverIcon(resizePointerIconEast)
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .width(2.dp)
                .background(color = MaterialTheme.colors.onBackground.copy(alpha = 0.2F))
                .align(Alignment.Center)
        )
    }
}

@Composable
fun SimpleDividerLog(modifier: Modifier) {
    DividerLog(modifier, graphWidth = 0.dp)
}


@Composable
fun CommitsGraph(
    modifier: Modifier = Modifier,
    plotCommit: GraphCommit,
    isStash: Boolean,
    nodeColor: Color,
    isSelected: Boolean,
    smallNode: Boolean,
    drawRefLine: Boolean,
) {
    val passingLanes = plotCommit.passingLanes
    val forkingOffLanes = plotCommit.forkingOffLanes
    val mergingLanes = plotCommit.mergingLanes
    val density = LocalDensity.current.density
    val laneWidthWithDensity = remember(density) {
        LANE_WIDTH * density
    }
    val logStyle = LocalLogStyle.current
    val lineWidth = logStyle.lineWidth * density
    val laneColors = laneColors()

    Box(
        modifier = modifier
            .backgroundIf(isSelected, MaterialTheme.colors.backgroundSelected)
            .fillMaxHeight(),
        contentAlignment = Alignment.CenterStart,
    ) {

        val itemPosition = plotCommit.lane
        val arcsAngleMultiplier = 0.50F

        val hasMergeAndForkOff = forkingOffLanes.isNotEmpty() && mergingLanes.isNotEmpty()

        val laneHeightModifier = if (hasMergeAndForkOff) {
            2f
        } else {
            0f
        }

        Canvas(
            modifier = Modifier.fillMaxSize()
        ) {
            clipRect {
                if (drawRefLine) {
                    drawLine(
                        color = nodeColor,
                        start = Offset(0f, this.center.y),
                        end = Offset(laneWidthWithDensity * (itemPosition + 1), this.center.y),
                        strokeWidth = lineWidth,
                    )
                }

                if (plotCommit.childCount > 0) {
                    drawLine(
                        color = laneColors.forLane(itemPosition),
                        start = Offset(laneWidthWithDensity * (itemPosition + 1), this.center.y),
                        end = Offset(laneWidthWithDensity * (itemPosition + 1), 0f),
                        strokeWidth = lineWidth,
                    )
                }

                forkingOffLanes.forEach { plotLane ->

                    val x1 = laneWidthWithDensity * (itemPosition + 1)
                    val x2 = laneWidthWithDensity * (plotLane + 1) - (laneWidthWithDensity * arcsAngleMultiplier)
                    val x3 = laneWidthWithDensity * (plotLane + 1)
                    val y1 = this@clipRect.center.y - (laneHeightModifier * density)
                    val y2 = this@clipRect.center.y - (laneWidthWithDensity * arcsAngleMultiplier)
                    val y3 = 0F
                    val startAngle = 90F
                    val sweepAngleDegrees = -90F

                    val arcRect = Rect(x2, y2, x3, y1)

                    graphArc(logStyle, x1, y1, x2, y2, arcRect, startAngle, sweepAngleDegrees, x3, y3, laneColors.forLane(plotLane), lineWidth)
                }

                mergingLanes.forEach { plotLane ->
                    val direction = if (plotLane < itemPosition) {
                        ARC_DIRECTION_LEFT
                    } else {
                        ARC_DIRECTION_RIGHT
                    }

                    val x1 = laneWidthWithDensity * (itemPosition + 1)
                    val x2 =
                        laneWidthWithDensity * (plotLane + 1) + (laneWidthWithDensity * arcsAngleMultiplier * direction * -1)
                    val x3 = laneWidthWithDensity * (plotLane + 1)
                    val y1 = this@clipRect.center.y + (laneHeightModifier * density)
                    val y2 = this@clipRect.center.y + (laneWidthWithDensity * arcsAngleMultiplier)
                    val y3 = this@clipRect.size.height
                    val startAngle = 270F
                    val sweepAngleDegrees = 90F * direction

                    val arcRect = if (plotLane < itemPosition) {
                        Rect(x3, y1, x2, y2)
                    } else {
                        Rect(x2, y1, x3, y2)
                    }

                    graphArc(logStyle, x1, y1, x2, y2, arcRect, startAngle, sweepAngleDegrees, x3, y3, laneColors.forLane(plotLane), lineWidth)
                }

                if (plotCommit.commit.parentCount > 0) {
                    drawLine(
                        color = laneColors.forLane(itemPosition),
                        start = Offset(laneWidthWithDensity * (itemPosition + 1), this.center.y),
                        end = Offset(laneWidthWithDensity * (itemPosition + 1), this.size.height),
                        strokeWidth = lineWidth,
                    )
                }

                passingLanes.forEach { plotLane ->
                    drawLine(
                        color = laneColors.forLane(plotLane),
                        start = Offset(laneWidthWithDensity * (plotLane + 1), 0f),
                        end = Offset(laneWidthWithDensity * (plotLane + 1), this.size.height),
                        strokeWidth = lineWidth,
                    )
                }
            }
        }

        // Small nodes: smaller avatars and merges as plain dots, like GitKraken. Minimal style: dots, merges as rings
        val isMerge = plotCommit.commit.parentCount > 1
        val isMinimal = logStyle == LogStyle.MINIMAL
        val nodeSize = when {
            isStash -> 30
            isMinimal -> MINIMAL_NODE_SIZE
            !smallNode -> 30
            isMerge -> 12
            else -> 24
        }

        CommitNode(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = ((itemPosition + 1) * LANE_WIDTH.toInt() - nodeSize / 2).dp),
            author = plotCommit.author,
            isMerge = isMerge,
            isStash = isStash,
            color = nodeColor,
            size = nodeSize.dp,
            showAvatar = !isMinimal && !(smallNode && isMerge),
        )
    }
}

/**
 * Joins the node at ([x1], [y1]) with the lane at [x3]. Rows are drawn one by one, so the join ends going vertically
 * at the row edge [y3], where the lane goes on in the next row. The corner turns from ([x2], [y1]) to ([x3], [y2]).
 */
private fun DrawScope.graphArc(
    style: LogStyle,
    x1: Float,
    y1: Float,
    x2: Float,
    y2: Float,
    arcRect: Rect,
    startAngle: Float,
    sweepAngleDegrees: Float,
    x3: Float,
    y3: Float,
    color: Color,
    strokeWidth: Float,
) {
    val path = Path().apply {
        moveTo(x1, y1)

        when (style) {
            // An S that leaves the node and reaches the edge vertically, bending over the whole half row
            LogStyle.CURVED -> {
                val yMid = (y1 + y3) / 2
                cubicTo(x1, yMid, x3, yMid, x3, y3)
            }

            LogStyle.METRO -> {
                lineTo(x2, y1)
                lineTo(x3, y2)
                lineTo(x3, y3)
            }

            else -> {
                lineTo(x2, y1)
                arcTo(
                    rect = arcRect,
                    startAngleDegrees = startAngle,
                    sweepAngleDegrees = sweepAngleDegrees,
                    forceMoveTo = false
                )
                lineTo(x3, y3)
            }
        }
    }

    drawPath(
        path = path,
        color = color,
        style = Stroke(width = strokeWidth)
    )
}

@Composable
fun CommitNode(
    modifier: Modifier = Modifier,
    author: Identity,
    isMerge: Boolean,
    isStash: Boolean,
    color: Color,
    size: Dp,
    showAvatar: Boolean,
) {
    if (isStash) {
        Box(
            modifier = modifier
                .size(30.dp)
                .border(2.dp, color, shape = CircleShape)
                .clip(CircleShape)
                .background(MaterialTheme.colors.background),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painterResource(Res.drawable.stash),
                modifier = Modifier.size(20.dp),
                contentDescription = null,
                colorFilter = ColorFilter.tint(color),
            )
        }
    } else {
        val logStyle = LocalLogStyle.current
        val isMinimal = logStyle == LogStyle.MINIMAL
        val shape = if (isMerge && !isMinimal) {
            RoundedCornerShape(4.dp)
        } else {
            CircleShape
        }

        InstantTooltip(
            author.toString(),
            position = InstantTooltipPosition.RIGHT,
        ) {
            Box(
                modifier = modifier
                    .size(size)
                    .border(logStyle.lineWidth.dp, color, shape = shape)
                    .clip(shape)
                    // Without avatar, a dot. Minimal style draws merges as rings
                    .backgroundIf(!showAvatar, if (isMinimal && isMerge) MaterialTheme.colors.background else color)
            ) {
                if (showAvatar) {
                    AvatarImage(
                        modifier = Modifier.fillMaxSize(),
                        personIdent = author,
                        shape = shape,
                        color = color,
                    )
                }
            }
        }
    }
}

@Composable
fun UncommittedChangesGraphNode(
    modifier: Modifier = Modifier,
    hasPreviousCommits: Boolean,
    isSelected: Boolean,
) {
    val density = LocalDensity.current.density

    val laneWidthWithDensity = remember(density) {
        LANE_WIDTH * density
    }
    val logStyle = LocalLogStyle.current
    val lineWidth = logStyle.lineWidth * density
    val nodeRadius = if (logStyle == LogStyle.MINIMAL) MINIMAL_NODE_SIZE / 2f else 15f
    val color = laneColors().forLane(0)

    Box(
        modifier = modifier
            .backgroundIf(isSelected, MaterialTheme.colors.backgroundSelected)
    ) {
        Canvas(
            modifier = Modifier.fillMaxSize()
        ) {
            clipRect {
                if (hasPreviousCommits) drawLine(
                    color = color,
                    start = Offset(laneWidthWithDensity, this.center.y),
                    end = Offset(laneWidthWithDensity, this.size.height),
                    strokeWidth = lineWidth,
                )

                drawCircle(
                    color = color,
                    radius = nodeRadius * density,
                    center = Offset(laneWidthWithDensity, this.center.y),
                )
            }
        }
    }
}

@Composable
fun BranchChip(
    modifier: Modifier = Modifier,
    trackingRemoteBranch: Branch?,
    isCurrentBranch: Boolean = false,
    branch: Branch,
    currentBranch: Branch?,
    onCheckoutBranch: (Branch) -> Unit,
    onMergeBranch: (Branch) -> Unit,
    onMergeCurrentInto: (Branch) -> Unit,
    onFetchBranch: (Branch) -> Unit,
    onPullBranch: (Branch) -> Unit,
    onDeleteBranch: (Branch) -> Unit,
    onDeleteRemoteBranch: (Branch) -> Unit,
    onRebaseBranch: (Branch) -> Unit,
    onPushRemoteBranch: (Branch) -> Unit,
    onPullRemoteBranch: (Branch) -> Unit,
    onChangeDefaultUpstreamBranch: (Branch) -> Unit,
    onCopyBranchNameToClipboard: (Branch) -> Unit,
    onRenameBranch: (Branch) -> Unit,
    color: Color,
) {
    val flat = LocalLogStyle.current == LogStyle.FLAT
    val remoteBranchIconColor = Color(0xFFbd9b46)
    val contextMenuItemsList = {
        branchContextMenuItems(
            branch = branch,
            currentBranch = currentBranch,
            isCurrentBranch = isCurrentBranch,
            isLocal = branch.isLocal,
            onCheckoutBranch = onCheckoutBranch,
            onMergeBranch = onMergeBranch,
            onMergeCurrentInto = onMergeCurrentInto,
            onFetchBranch = onFetchBranch,
            onPullBranch = onPullBranch,
            onDeleteBranch = onDeleteBranch,
            onDeleteRemoteBranch = onDeleteRemoteBranch,
            onRebaseBranch = onRebaseBranch,
            onPushToRemoteBranch = onPushRemoteBranch,
            onPullFromRemoteBranch = onPullRemoteBranch,
            onChangeDefaultUpstreamBranch = onChangeDefaultUpstreamBranch,
            onRenameBranch = onRenameBranch,
            onCopyBranchNameToClipboard = onCopyBranchNameToClipboard,
        )
    }
    val remoteContextMenuItemsList = {
        if (trackingRemoteBranch != null) {
            branchContextMenuItems(
                branch = trackingRemoteBranch,
                currentBranch = currentBranch,
                isCurrentBranch = isCurrentBranch,
                isLocal = false,
                onCheckoutBranch = onCheckoutBranch,
                onMergeBranch = onMergeBranch,
                onMergeCurrentInto = onMergeCurrentInto,
                onFetchBranch = onFetchBranch,
                onPullBranch = onPullBranch,
                onDeleteBranch = onDeleteBranch,
                onDeleteRemoteBranch = onDeleteRemoteBranch,
                onRebaseBranch = onRebaseBranch,
                onPushToRemoteBranch = onPushRemoteBranch,
                onPullFromRemoteBranch = onPullRemoteBranch,
                onChangeDefaultUpstreamBranch = onChangeDefaultUpstreamBranch,
                onRenameBranch = onRenameBranch,
                onCopyBranchNameToClipboard = onCopyBranchNameToClipboard,
            )
        } else {
            emptyList()
        }
    }

    val endingContent: @Composable RowScope.() -> Unit = {
        val sizeMultiplierCurrentBranch by animateFloatAsState(if (isCurrentBranch) 1f else 0f)
        val sizeMultiplierTrackingRemoteBranch by animateFloatAsState(if (trackingRemoteBranch != null) 1f else 0f)

        Icon(
            painter = painterResource(Res.drawable.location),
            contentDescription = null,
            modifier = Modifier
                .size((18 * sizeMultiplierCurrentBranch).dp)
                .padding(end = (6 * sizeMultiplierCurrentBranch).dp),
            tint = MaterialTheme.colors.primaryVariant,
        )

        if (trackingRemoteBranch != null) {
            val tooltipText = buildAnnotatedString {
                val branchNameStyle = SpanStyle(fontWeight = FontWeight.SemiBold)
                val defaultStyle = SpanStyle(fontWeight = FontWeight.Normal)

                this.pushStyle(style = defaultStyle)
                this.append("Local branch ")

                this.pushStyle(style = branchNameStyle)
                this.append(branch.simpleName)

                this.pushStyle(style = SpanStyle(fontWeight = FontWeight.Normal))
                this.append(" is up to date with remote branch ")

                this.pushStyle(style = branchNameStyle)
                this.append(trackingRemoteBranch.simpleNameWithRemote)
            }

            InstantTooltip(
                text = tooltipText,
                position = InstantTooltipPosition.RIGHT,
            ) {
                ContextMenu(
                    items = remoteContextMenuItemsList,
                ) {
                    if (flat) {
                        Icon(
                            modifier = Modifier
                                .padding(end = 6.dp)
                                .size((12 * sizeMultiplierTrackingRemoteBranch).dp),
                            painter = painterResource(Res.drawable.cloud),
                            contentDescription = null,
                            tint = remoteBranchIconColor,
                        )
                    } else {
                        Box(modifier = Modifier.background(color = remoteBranchIconColor)) {
                            Icon(
                                modifier = Modifier
                                    .padding((6 * sizeMultiplierTrackingRemoteBranch).dp)
                                    .size((14 * sizeMultiplierTrackingRemoteBranch).dp),
                                painter = painterResource(Res.drawable.cloud),
                                contentDescription = null,
                                tint = MaterialTheme.colors.background,
                            )
                        }
                    }
                }
            }
        }
    }

    Chip(
        modifier = modifier.draggable(
            rememberDraggableState {

            },
            orientation = Orientation.Vertical,
        ),
        color = color,
        iconBackgroundColor = if (branch.isLocal) color else remoteBranchIconColor,
        text = branch.logName,
        icon = if (branch.isLocal) Res.drawable.branch else Res.drawable.cloud,
        onCheckoutRef = { onCheckoutBranch(branch) },
        contextMenuItemsList = contextMenuItemsList,
        endingContent = endingContent,
    )
}

val Branch.logName: String
    get() = when {
        this.name == Constants.HEAD -> {
            this.name
        }

        this.isRemote -> {
            name.replace("refs/remotes/", "")
        }

        else -> {
            val split = this.name.split("/")
            split.takeLast(split.size - LOCAL_PREFIX_LENGTH).joinToString("/")
        }
    }

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TagChip(
    modifier: Modifier = Modifier,
    tag: Tag,
    onCheckoutTag: () -> Unit,
    onDeleteTag: () -> Unit,
    color: Color,
) {
    val contextMenuItemsList = {
        tagContextMenuItems(
            onCheckoutTag = onCheckoutTag,
            onDeleteTag = onDeleteTag,
        )
    }

    Chip(
        modifier,
        tag.simpleName,
        Res.drawable.tag,
        onCheckoutRef = onCheckoutTag,
        contextMenuItemsList = contextMenuItemsList,
        color = color,
    )
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class)
@Composable
fun Chip(
    modifier: Modifier = Modifier,
    text: String,
    icon: DrawableResource,
    color: Color,
    iconBackgroundColor: Color = color,
    onCheckoutRef: () -> Unit,
    contextMenuItemsList: () -> List<ContextMenuElement>,
    endingContent: @Composable RowScope.() -> Unit = {},
) {
    val flat = LocalLogStyle.current == LogStyle.FLAT
    val shape = RoundedCornerShape(if (flat) 3.dp else 16.dp)
    val background = flatChipBackground(color)

    Box(
        modifier = Modifier
            .padding(horizontal = 4.dp)
            .clip(shape)
            .then(
                if (flat) Modifier.background(background)
                else Modifier.border(width = 2.dp, color = color, shape = shape)
            )
            .combinedClickable(onDoubleClick = onCheckoutRef, onClick = {})
            .handOnHover()
    ) {
        ContextMenu(
            items = contextMenuItemsList
        ) {
            Row(
                modifier = modifier,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (flat) {
                    Icon(
                        modifier = Modifier
                            .padding(start = 6.dp)
                            .size(12.dp),
                        painter = painterResource(icon),
                        contentDescription = null,
                        tint = MaterialTheme.colors.onBackground,
                    )
                } else {
                    Box(modifier = Modifier.background(color = iconBackgroundColor)) {
                        Icon(
                            modifier = Modifier
                                .padding(6.dp)
                                .size(14.dp),
                            painter = painterResource(icon),
                            contentDescription = null,
                            tint = MaterialTheme.colors.background,
                        )
                    }
                }
                InstantTooltip(text = text, modifier = Modifier.weight(1f, fill = false)) {
                    Text(
                        text = text,
                        style = MaterialTheme.typography.body2,
                        color = MaterialTheme.colors.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = if (flat) 3.dp else 0.dp)
                    )
                }

                endingContent()
            }
        }
    }
}

/**
 * Lane color muted over the background, as used by the flat ref labels of the graph column.
 */
@Composable
private fun flatChipBackground(color: Color) = color.copy(alpha = 0.35f).compositeOver(MaterialTheme.colors.background)
