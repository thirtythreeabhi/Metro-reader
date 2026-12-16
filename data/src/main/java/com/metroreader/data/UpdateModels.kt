package com.metroreader.data

/** Result of checking one downloaded repo against its remote. */
data class UpdateStatus(
    val kind: Kind,
    val checkedAtMs: Long,
    val newSha: String? = null,
    val message: String? = null
) {
    enum class Kind { UP_TO_DATE, AVAILABLE, UNKNOWN, FAILED }
}

data class RepoChangeFile(
    val path: String,
    val status: String,
    val additions: Int,
    val deletions: Int,
    val previousPath: String? = null
)

data class RepoChangeCommit(val sha: String, val message: String)

data class RepoChanges(
    val commitCount: Int,
    val commits: List<RepoChangeCommit>,
    val files: List<RepoChangeFile>,
    val truncated: Boolean
)

data class UpdateOutcome(
    val displayName: String,
    val kind: Kind,
    val message: String? = null,
    val changes: RepoChanges? = null,
    /** Files whose read mark was cleared because the update changed them. */
    val unmarkedCount: Int = 0
) {
    enum class Kind { UPDATED, UP_TO_DATE, FAILED }
}

/** Remote version lookup; exactly one of [fingerprint] / [error] is set. */
data class RemoteHead(val fingerprint: String?, val error: String?)
