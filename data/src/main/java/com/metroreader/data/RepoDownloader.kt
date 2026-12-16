package com.metroreader.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.zip.ZipFile
import kotlin.coroutines.coroutineContext

data class ParsedRepoInput(
    val displayName: String,
    val canonicalUrl: String,
    val candidateUrls: List<String>,
    val sourceType: RootSourceType,
    val githubOwnerRepo: Pair<String, String>? = null,
    val explicitRef: String? = null
)

data class DownloadedRepoResult(
    val file: File,
    val displayName: String,
    val sourceType: RootSourceType,
    val repoUrl: String,
    val remoteFingerprint: String? = null
)

object RepoDownloader {

    val SHA_REGEX = Regex("^[0-9a-f]{40}$")

    private val ownerRepoRegex = Regex("""^([A-Za-z0-9_.-]+)/([A-Za-z0-9_.-]+)$""")
    private val githubRegex = Regex("""^https?://(?:www\.)?github\.com/([^/]+)/([^/?#]+?)(?:\.git)?(?:/tree/([^/?#]+).*)?/?$""", RegexOption.IGNORE_CASE)
    private val gitlabRegex = Regex("""^https?://(?:www\.)?gitlab\.com/([^/]+)/([^/?#]+?)(?:\.git)?(?:/-/tree/([^/?#]+).*)?/?$""", RegexOption.IGNORE_CASE)

    fun isRecognizableRepoInput(raw: String): Boolean = parseRepoUrl(raw) != null

    fun parseRepoUrl(raw: String): ParsedRepoInput? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || '\n' in trimmed) return null

        // Direct archive URL
        val lower = trimmed.lowercase().substringBefore('?')
        if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) {
            if (lower.endsWith(".zip")) {
                val name = lower.substringAfterLast('/').ifEmpty { "archive.zip" }
                return ParsedRepoInput(
                    displayName = trimmed.substringBefore('?').substringAfterLast('/').ifEmpty { "archive.zip" },
                    canonicalUrl = trimmed,
                    candidateUrls = listOf(trimmed),
                    sourceType = RootSourceType.ZIP
                )
            }
            if (lower.endsWith(".tar.gz") || lower.endsWith(".tgz")) {
                return ParsedRepoInput(
                    displayName = trimmed.substringBefore('?').substringAfterLast('/').ifEmpty { "archive.tar.gz" },
                    canonicalUrl = trimmed,
                    candidateUrls = listOf(trimmed),
                    sourceType = RootSourceType.TAR_GZ
                )
            }
        }

        // GitHub URL
        githubRegex.matchEntire(trimmed)?.let { m ->
            val owner = m.groupValues[1]
            val repo = m.groupValues[2]
            val ref = m.groupValues[3].ifBlank { null }
            val candidates = if (ref != null) {
                listOf(
                    "https://github.com/$owner/$repo/archive/refs/heads/$ref.zip",
                    "https://github.com/$owner/$repo/archive/refs/tags/$ref.zip"
                )
            } else {
                listOf(
                    "https://github.com/$owner/$repo/archive/refs/heads/main.zip",
                    "https://github.com/$owner/$repo/archive/refs/heads/master.zip"
                )
            }
            return ParsedRepoInput(
                displayName = "$owner/$repo",
                canonicalUrl = "https://github.com/$owner/$repo",
                candidateUrls = candidates,
                sourceType = RootSourceType.ZIP,
                githubOwnerRepo = owner to repo,
                explicitRef = ref
            )
        }

        // GitLab URL
        gitlabRegex.matchEntire(trimmed)?.let { m ->
            val owner = m.groupValues[1]
            val repo = m.groupValues[2]
            val ref = m.groupValues[3].ifBlank { null }
            val candidates = if (ref != null) {
                listOf("https://gitlab.com/$owner/$repo/-/archive/$ref/$repo-$ref.zip")
            } else {
                listOf(
                    "https://gitlab.com/$owner/$repo/-/archive/main/$repo-main.zip",
                    "https://gitlab.com/$owner/$repo/-/archive/master/$repo-master.zip"
                )
            }
            return ParsedRepoInput(
                displayName = "$owner/$repo",
                canonicalUrl = "https://gitlab.com/$owner/$repo",
                candidateUrls = candidates,
                sourceType = RootSourceType.ZIP
            )
        }

        // owner/repo shorthand (defaults to GitHub)
        ownerRepoRegex.matchEntire(trimmed)?.let { m ->
            val owner = m.groupValues[1]
            val repo = m.groupValues[2].removeSuffix(".git")
            return ParsedRepoInput(
                displayName = "$owner/$repo",
                canonicalUrl = "https://github.com/$owner/$repo",
                candidateUrls = listOf(
                    "https://github.com/$owner/$repo/archive/refs/heads/main.zip",
                    "https://github.com/$owner/$repo/archive/refs/heads/master.zip"
                ),
                sourceType = RootSourceType.ZIP,
                githubOwnerRepo = owner to repo
            )
        }

        return null
    }

    suspend fun download(
        context: Context,
        rawInput: String,
        token: String? = null,
        onProgress: (downloadedBytes: Long, totalBytes: Long?) -> Unit
    ): DownloadedRepoResult = withContext(Dispatchers.IO) {
        val parsed = parseRepoUrl(rawInput)
            ?: throw IllegalArgumentException("Enter a GitHub/GitLab URL, owner/repo, or direct .zip/.tar.gz URL.")

        val candidates = ArrayList<String>()
        if (parsed.githubOwnerRepo != null && parsed.explicitRef == null) {
            val (owner, repo) = parsed.githubOwnerRepo
            val defaultBranch = fetchGithubDefaultBranch(owner, repo, token)
            if (!defaultBranch.isNullOrBlank()) {
                candidates.add("https://github.com/$owner/$repo/archive/refs/heads/$defaultBranch.zip")
            }
        }
        parsed.candidateUrls.forEach { if (it !in candidates) candidates.add(it) }

        val reposDir = File(context.filesDir, "repos").apply { mkdirs() }
        val ext = if (parsed.sourceType == RootSourceType.TAR_GZ) "tar.gz" else "zip"
        val targetFile = File(reposDir, "${sha256(parsed.canonicalUrl)}.$ext")
        val partFile = File(reposDir, "${targetFile.name}.part")

        var lastError: Exception? = null
        for (urlStr in candidates) {
            coroutineContext.ensureActive()
            try {
                val headerFp = downloadUrlWithRedirects(urlStr, partFile, onProgress)
                if (!partFile.renameTo(targetFile)) {
                    throw IOException("Could not replace downloaded archive")
                }
                // The zip comment of a GitHub archive is the exact commit that was downloaded,
                // so it is a race-free baseline for later update checks.
                val fp = zipCommitSha(targetFile)
                    ?: fetchRemoteFingerprint(rawInput, token).fingerprint
                    ?: headerFp?.let { "etag:$it" }
                return@withContext DownloadedRepoResult(
                    file = targetFile,
                    displayName = parsed.displayName,
                    sourceType = parsed.sourceType,
                    repoUrl = parsed.canonicalUrl,
                    remoteFingerprint = fp
                )
            } catch (e: Exception) {
                partFile.delete()
                lastError = e
            }
        }
        throw lastError ?: IOException("Failed to download ${parsed.displayName}")
    }

    /** Commit SHA stored in the comment of a `git archive` zip (GitHub branch archives), or null. */
    fun zipCommitSha(file: File): String? = runCatching {
        if (!file.isFile) return@runCatching null
        ZipFile(file).use { it.comment }?.trim()?.takeIf { SHA_REGEX.matches(it) }
    }.getOrNull()

    suspend fun fetchRemoteFingerprint(rawInput: String, token: String? = null): RemoteHead = withContext(Dispatchers.IO) {
        val parsed = parseRepoUrl(rawInput)
            ?: return@withContext RemoteHead(null, "Not a recognizable repo URL")
        if (parsed.githubOwnerRepo != null) {
            val (owner, repo) = parsed.githubOwnerRepo
            val branch = parsed.explicitRef ?: fetchGithubDefaultBranch(owner, repo, token) ?: "HEAD"
            val r = githubGet(
                "https://api.github.com/repos/$owner/$repo/commits/$branch",
                "application/vnd.github.sha", token
            )
            val sha = r.body?.trim()
            return@withContext if (r.code == HttpURLConnection.HTTP_OK && sha != null && SHA_REGEX.matches(sha)) {
                RemoteHead(sha, null)
            } else {
                RemoteHead(null, describeGithubError(r, !token.isNullOrBlank()))
            }
        }
        for (url in parsed.candidateUrls) {
            val fp = fetchHeadFingerprint(url)
            if (!fp.isNullOrBlank()) return@withContext RemoteHead("etag:$fp", null)
        }
        RemoteHead(null, "Couldn't read the remote version")
    }

    /** Commits and files that changed between [base] and [head] (GitHub compare API). */
    suspend fun fetchChanges(
        owner: String,
        repo: String,
        base: String,
        head: String,
        token: String? = null
    ): Result<RepoChanges> = withContext(Dispatchers.IO) {
        runCatching {
            val files = ArrayList<RepoChangeFile>()
            var commitCount = 0
            var commits: List<RepoChangeCommit> = emptyList()
            var truncated = false
            for (page in 1..3) {
                val r = githubGet(
                    "https://api.github.com/repos/$owner/$repo/compare/$base...$head?per_page=100&page=$page",
                    "application/vnd.github+json", token
                )
                if (r.code != HttpURLConnection.HTTP_OK || r.body == null) {
                    throw IOException(describeGithubError(r, !token.isNullOrBlank()))
                }
                val json = JSONObject(r.body)
                if (page == 1) {
                    commitCount = json.optInt("total_commits", 0)
                    val arr = json.optJSONArray("commits")
                    commits = buildList {
                        if (arr != null) for (i in 0 until arr.length()) {
                            val c = arr.getJSONObject(i)
                            add(
                                RepoChangeCommit(
                                    sha = c.optString("sha").take(7),
                                    message = c.optJSONObject("commit")?.optString("message").orEmpty().lineSequence().firstOrNull().orEmpty()
                                )
                            )
                        }
                    }
                }
                val arr = json.optJSONArray("files")
                val n = arr?.length() ?: 0
                for (i in 0 until n) {
                    val f = arr!!.getJSONObject(i)
                    files.add(
                        RepoChangeFile(
                            path = f.optString("filename"),
                            status = f.optString("status"),
                            additions = f.optInt("additions"),
                            deletions = f.optInt("deletions"),
                            previousPath = f.optString("previous_filename").takeIf { it.isNotBlank() }
                        )
                    )
                }
                if (n < 100) break
                if (page == 3) truncated = true
            }
            RepoChanges(commitCount, commits, files, truncated)
        }
    }

    private class GhResponse(val code: Int, val body: String?, val ioError: String?)

    private fun githubGet(url: String, accept: String, token: String?): GhResponse {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8000
            readTimeout = 8000
            setRequestProperty("User-Agent", "MetroReader")
            setRequestProperty("Accept", accept)
            if (!token.isNullOrBlank()) setRequestProperty("Authorization", "Bearer ${token.trim()}")
        }
        return try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            GhResponse(code, stream?.bufferedReader()?.use { it.readText() }, null)
        } catch (e: IOException) {
            GhResponse(-1, null, e.message ?: "network error")
        } finally {
            conn.disconnect()
        }
    }

    private fun describeGithubError(r: GhResponse, hasToken: Boolean): String {
        val hint = if (hasToken) "" else " (a GitHub token in Settings helps)"
        return when {
            r.code == -1 -> "No network: ${r.ioError}"
            r.code == 401 -> "GitHub token was rejected"
            (r.code == 403 || r.code == 429) && r.body?.contains("rate limit", ignoreCase = true) == true ->
                "GitHub rate limit reached$hint"
            r.code == 404 -> "Repo not found, or it is private$hint"
            else -> "GitHub returned HTTP ${r.code}"
        }
    }

    private fun fetchHeadFingerprint(startUrl: String): String? = runCatching {
        var currentUrl = startUrl
        var redirects = 0
        while (redirects < 6) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "HEAD"
                instanceFollowRedirects = false
                connectTimeout = 5000
                readTimeout = 5000
                setRequestProperty("User-Agent", "MetroReader")
            }
            try {
                val code = conn.responseCode
                if (code in listOf(301, 302, 303, 307, 308)) {
                    val loc = conn.getHeaderField("Location") ?: return@runCatching null
                    currentUrl = URL(URL(currentUrl), loc).toString()
                    redirects++
                    continue
                }
                if (code in 200..299) {
                    val etag = conn.getHeaderField("ETag")?.trim()?.takeIf { it.isNotBlank() }
                    val lastMod = conn.getHeaderField("Last-Modified")?.trim()?.takeIf { it.isNotBlank() }
                    return@runCatching etag ?: lastMod
                }
                return@runCatching null
            } finally {
                conn.disconnect()
            }
        }
        null
    }.getOrNull()

    private fun fetchGithubDefaultBranch(owner: String, repo: String, token: String?): String? {
        val r = githubGet("https://api.github.com/repos/$owner/$repo", "application/vnd.github+json", token)
        if (r.code != HttpURLConnection.HTTP_OK || r.body == null) return null
        return runCatching { JSONObject(r.body).optString("default_branch").takeIf { it.isNotBlank() } }.getOrNull()
    }

    private suspend fun downloadUrlWithRedirects(
        startUrl: String,
        dest: File,
        onProgress: (Long, Long?) -> Unit
    ): String? {
        var currentUrl = startUrl
        var redirects = 0
        while (redirects < 6) {
            coroutineContext.ensureActive()
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 15_000
                readTimeout = 30_000
                setRequestProperty("User-Agent", "MetroReader")
            }
            try {
                val code = conn.responseCode
                if (code in listOf(301, 302, 303, 307, 308)) {
                    val loc = conn.getHeaderField("Location")
                        ?: throw IOException("Redirect without Location header")
                    currentUrl = URL(URL(currentUrl), loc).toString()
                    redirects++
                    continue
                }
                if (code !in 200..299) {
                    throw IOException("HTTP $code from $currentUrl")
                }
                val etag = conn.getHeaderField("ETag")?.trim()?.takeIf { it.isNotBlank() }
                val lastMod = conn.getHeaderField("Last-Modified")?.trim()?.takeIf { it.isNotBlank() }
                val total = conn.contentLengthLong.takeIf { it > 0L }
                var copied = 0L
                val buf = ByteArray(64 * 1024)
                onProgress(0L, total)
                conn.inputStream.use { input ->
                    dest.outputStream().use { out ->
                        while (true) {
                            coroutineContext.ensureActive()
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            copied += n
                            onProgress(copied, total)
                        }
                    }
                }
                return etag ?: lastMod
            } finally {
                conn.disconnect()
            }
        }
        throw IOException("Too many redirects")
    }

    private fun sha256(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }.take(24)
    }
}
