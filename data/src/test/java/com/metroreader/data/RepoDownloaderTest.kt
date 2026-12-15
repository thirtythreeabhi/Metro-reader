package com.metroreader.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class RepoDownloaderTest {

    @Test
    fun `parses GitHub URLs with git suffix and branch`() {
        val basic = RepoDownloader.parseRepoUrl("https://github.com/square/okhttp")
        assertNotNull(basic)
        assertEquals("square/okhttp", basic!!.displayName)
        assertEquals("https://github.com/square/okhttp", basic.canonicalUrl)
        assertEquals("square" to "okhttp", basic.githubOwnerRepo)

        val withGit = RepoDownloader.parseRepoUrl("https://github.com/square/okhttp.git")
        assertEquals("square/okhttp", withGit?.displayName)

        val withTree = RepoDownloader.parseRepoUrl("https://github.com/square/okhttp/tree/master")
        assertEquals("master", withTree?.explicitRef)
        assertEquals(
            "https://github.com/square/okhttp/archive/refs/heads/master.zip",
            withTree?.candidateUrls?.first()
        )
    }

    @Test
    fun `parses owner-repo shorthand and GitLab URLs`() {
        val shorthand = RepoDownloader.parseRepoUrl("jetbrains/kotlin")
        assertEquals("jetbrains/kotlin", shorthand?.displayName)
        assertEquals("https://github.com/jetbrains/kotlin", shorthand?.canonicalUrl)

        val gitlab = RepoDownloader.parseRepoUrl("https://gitlab.com/fdroid/fdroidclient")
        assertEquals("fdroid/fdroidclient", gitlab?.displayName)
        assertEquals(
            "https://gitlab.com/fdroid/fdroidclient/-/archive/main/fdroidclient-main.zip",
            gitlab?.candidateUrls?.first()
        )
    }

    @Test
    fun `parses direct archive URLs and rejects invalid input`() {
        val zip = RepoDownloader.parseRepoUrl("https://example.com/releases/app-v1.zip?download=1")
        assertEquals(RootSourceType.ZIP, zip?.sourceType)
        assertEquals("app-v1.zip", zip?.displayName)

        val tgz = RepoDownloader.parseRepoUrl("https://example.com/src.tar.gz")
        assertEquals(RootSourceType.TAR_GZ, tgz?.sourceType)

        assertNull(RepoDownloader.parseRepoUrl("not a valid url"))
        assertNull(RepoDownloader.parseRepoUrl(""))
    }
}
