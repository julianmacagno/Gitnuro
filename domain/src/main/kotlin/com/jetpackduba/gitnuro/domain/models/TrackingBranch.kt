package com.jetpackduba.gitnuro.domain.models

/** [behindCount]: commits in the remote branch that are not in the local one (pending to pull). */
data class TrackingBranch(val remote: String, val branch: String, val behindCount: Int = 0)