package com.jetpackduba.gitnuro.ui.context_menu

import com.jetpackduba.gitnuro.app.generated.resources.*
import com.jetpackduba.gitnuro.domain.models.Branch
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

fun branchContextMenuItems(
    branch: Branch,
    isCurrentBranch: Boolean,
    currentBranch: Branch?,
    isLocal: Boolean,
    onCheckoutBranch: (Branch) -> Unit,
    onMergeBranch: (Branch) -> Unit,
    onMergeCurrentInto: (Branch) -> Unit,
    onFetchBranch: (Branch) -> Unit,
    onPullBranch: (Branch) -> Unit,
    onRebaseBranch: (Branch) -> Unit,
    onDeleteBranch: (Branch) -> Unit,
    onDeleteRemoteBranch: (Branch) -> Unit = {},
    onPushToRemoteBranch: (Branch) -> Unit,
    onPullFromRemoteBranch: (Branch) -> Unit,
    onChangeDefaultUpstreamBranch: (Branch) -> Unit,
    onRenameBranch: (Branch) -> Unit,
    onCopyBranchNameToClipboard: (Branch) -> Unit,
): List<ContextMenuElement> {

    return mutableListOf<ContextMenuElement>().apply {
        if (!isCurrentBranch) {
            addContextMenu(
                composableLabel = { stringResource(Res.string.branch_context_menu_checkout_branch) },
                icon = { painterResource(Res.drawable.start) },
                onClick = { onCheckoutBranch(branch) }
            )
            if (currentBranch != null && !currentBranch.isHead) {
                addContextMenu(
                    composableLabel = {
                        stringResource(
                            Res.string.branch_context_menu_merge_into,
                            branch.simpleNameWithRemote,
                            currentBranch.simpleName,
                        )
                    },
                    onClick = { onMergeBranch(branch) }
                )
                if (isLocal) {
                    addContextMenu(
                        composableLabel = {
                            stringResource(
                                Res.string.branch_context_menu_merge_into,
                                currentBranch.simpleName,
                                branch.simpleName,
                            )
                        },
                        onClick = { onMergeCurrentInto(branch) }
                    )
                }
                addContextMenu(
                    composableLabel = { stringResource(Res.string.branch_context_menu_rebase_branch) },
                    onClick = { onRebaseBranch(branch) }
                )

                add(ContextMenuElement.ContextSeparator)
            }
        }
        // Local branches can only be fetched/pulled through their upstream
        val sizeBeforeFetchPull = size
        if (!isLocal || branch.trackingBranch != null) {
            addContextMenu(
                composableLabel = { stringResource(Res.string.branch_context_menu_fetch_branch) },
                icon = { painterResource(Res.drawable.fetch) },
                onClick = { onFetchBranch(branch) },
            )
        }
        if (isLocal && branch.trackingBranch != null) {
            addContextMenu(
                composableLabel = { stringResource(Res.string.branch_context_menu_pull_branch) },
                icon = { painterResource(Res.drawable.download) },
                onClick = { onPullBranch(branch) },
            )
        }
        if (size > sizeBeforeFetchPull) add(ContextMenuElement.ContextSeparator)

        if (!isLocal && currentBranch != null && !currentBranch.isHead) {
            addContextMenu(
                composableLabel = {
                    stringResource(
                        Res.string.branch_context_menu_push_current_to_target,
                        currentBranch.simpleName,
                        branch.simpleNameWithRemote,
                    )
                },
                onClick = { onPushToRemoteBranch(branch) }
            )
            addContextMenu(
                composableLabel = {
                    stringResource(
                        Res.string.branch_context_menu_pull_target_to_current,
                        branch.simpleNameWithRemote,
                        currentBranch.simpleName,
                    )
                },
                onClick = { onPullFromRemoteBranch(branch) },
            )

            add(ContextMenuElement.ContextSeparator)
        }

        if (isLocal) {
            addContextMenu(
                composableLabel = { stringResource(Res.string.branch_context_menu_rename_branch) },
                icon = { painterResource(Res.drawable.edit) },
                onClick = { onRenameBranch(branch) },
            )

            addContextMenu(
                composableLabel = { stringResource(Res.string.branch_context_menu_change_default_upstream_branch) },
                onClick = { onChangeDefaultUpstreamBranch(branch) }
            )

            add(ContextMenuElement.ContextSeparator)
        }

        if (!isLocal) {
            addContextMenu(
                composableLabel = { stringResource(Res.string.branch_context_menu_delete_remote_branch) },
                icon = { painterResource(Res.drawable.delete) },
                onClick = { onDeleteRemoteBranch(branch) },
            )

            add(ContextMenuElement.ContextSeparator)
        }

        if (isLocal && !isCurrentBranch) {
            addContextMenu(
                composableLabel = { stringResource(Res.string.branch_context_menu_delete_branch) },
                icon = { painterResource(Res.drawable.delete) },
                onClick = { onDeleteBranch(branch) },
            )

            add(ContextMenuElement.ContextSeparator)
        }

        addContextMenu(
            composableLabel = { stringResource(Res.string.branch_context_menu_copy_branch_name) },
            icon = { painterResource(Res.drawable.copy) },
            onClick = {
                onCopyBranchNameToClipboard(branch)
            }
        )
    }
}
