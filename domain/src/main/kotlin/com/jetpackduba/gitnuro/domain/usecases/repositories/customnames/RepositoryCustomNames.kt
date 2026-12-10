package com.jetpackduba.gitnuro.domain.usecases.repositories.customnames

import com.jetpackduba.gitnuro.domain.extensions.dirName
import com.jetpackduba.gitnuro.domain.extensions.removeGitSuffix

/**
 * Key under which a repository's custom name is stored. The open tab knows the repository by its ".git" directory and
 * the recent repositories list by its worktree, so both must end up as the same key.
 */
fun String.toCustomNameKey(): String = this.trim().removeGitSuffix()

/**
 * Custom name of the repository at [repositoryPath], or null if it has none.
 */
fun Map<String, String>.customNameFor(repositoryPath: String): String? = this[repositoryPath.toCustomNameKey()]

/**
 * Name to show for the repository at [repositoryPath]: its custom name if it has one, otherwise its directory name.
 */
fun Map<String, String>.displayNameFor(repositoryPath: String): String =
    customNameFor(repositoryPath) ?: repositoryPath.toCustomNameKey().dirName
