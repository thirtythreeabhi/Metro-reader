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
        onProgress: (downloadedBytes: Long, totalBytes: Long?) -> Unit
    ): DownloadedRepoResult = withContext(Dispatchers.IO) {
        val parsed = parseRepoUrl(rawInput)
            ?: throw IllegalArgumentException("Enter a GitHub/GitLab URL, owner/repo, or direct .zip/.tar.gz URL.")

        val candidates = ArrayList<String>()
        if (parsed.githubOwnerRepo != null && parsed.explicitRef == null) {
            val (owner, repo) = parsed.githubOwnerRepo
            val defaultBranch = fetchGithubDefaultBranch(owner, repo)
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
                val fp = fetchRemoteFingerprint(rawInput) ?: headerFp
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

    suspend fun fetchRemoteFingerprint(rawInput: String): String? = withContext(Dispatchers.IO) {
        val parsed = parseRepoUrl(rawInput) ?: return@withContext null
        if (parsed.githubOwnerRepo != null) {
            val (owner, repo) = parsed.githubOwnerRepo
            val branch = parsed.explicitRef ?: fetchGithubDefaultBranch(owner, repo) ?: "main"
            val sha = fetchGithubBranchSha(owner, repo, branch)
            if (!sha.isNullOrBlank()) return@withContext sha
        }
        for (url in parsed.candidateUrls) {
            val fp = fetchHeadFingerprint(url)
            if (!fp.isNullOrBlank()) return@withContext fp
        }
        null
    }

    private fun fetchGithubBranchSha(owner: String, repo: String, branch: String): String? = runCatching {
        val conn = (URL("https://api.github.com/repos/$owner/$repo/commits/$branch").openConnection() as HttpURLConnection).apply {
            connectTimeout = 5000
            readTimeout = 5000
            setRequestProperty("User-Agent", "MetroReader")
            setRequestProperty("Accept", "application/vnd.github.sha")
        }
        try {
            if (conn.responseCode == HttpURLConnection.HTTP_OK) {
                conn.inputStream.bufferedReader().use { it.readText().trim() }.takeIf { it.isNotBlank() }
            } else {
                null
            }
        } finally {
            conn.disconnect()
        }
    }.getOrNull()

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

    private fun fetchGithubDefaultBranch(owner: String, repo: String): String? = runCatching {
        val conn = (URL("https://api.github.com/repos/$owner/$repo").openConnection() as HttpURLConnection).apply {
            connectTimeout = 5000
            readTimeout = 5000
            setRequestProperty("User-Agent", "MetroReader")
            setRequestProperty("Accept", "application/vnd.github+json")
        }
        try {
            if (conn.responseCode == HttpURLConnection.HTTP_OK) {
                val text = conn.inputStream.bufferedReader().use { it.readText() }
                JSONObject(text).optString("default_branch").takeIf { it.isNotBlank() }
            } else {
                null
            }
        } finally {
            conn.disconnect()
        }
    }.getOrNull()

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
