package com.melody.player.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI

/** 从 GitHub Releases 解析出的最新版本信息。 */
data class UpdateInfo(
    val latestVersion: String,
    val tagName: String,
    val releaseUrl: String,
    /** Release 正文（Markdown）；通过 API 解析时取 `body`，跳转页兜底与缺失时为空字符串。 */
    val releaseNotes: String = "",
)

/** 基于 GitHub Releases 的版本检查：版本比较、自动检查节流与接口请求。 */
object UpdateChecker {

    /** 自动检查更新的最小间隔：24 小时。 */
    const val CHECK_INTERVAL_MS = 24L * 60L * 60L * 1000L

    /** GitHub 最新 Release 接口。 */
    const val LATEST_RELEASE_URL =
        "https://api.github.com/repos/Sanye223/Melody-Player/releases/latest"

    /** GitHub 最新 Release 跳转页：API 被匿名限流时的兜底来源。 */
    const val LATEST_RELEASE_PAGE_URL =
        "https://github.com/Sanye223/Melody-Player/releases/latest"

    private const val RELEASE_TAG_BASE =
        "https://github.com/Sanye223/Melody-Player/releases/tag/"

    private const val FALLBACK_RELEASE_URL =
        "https://github.com/Sanye223/Melody-Player/releases"

    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 10_000

    /**
     * 判断 [remote] 是否比 [local] 更新。
     *
     * 忽略前导 `v`/`V`，按 `.` 分段取每段前导数字比较，缺失段补 0；
     * 任一方无法解析时，remote 视为无效返回 false，local 视为 `0.0.0`。
     */
    fun isNewerVersion(local: String, remote: String): Boolean {
        val remoteParts = parseVersion(remote) ?: return false
        val localParts = parseVersion(local) ?: listOf(0)
        val size = maxOf(localParts.size, remoteParts.size)
        for (index in 0 until size) {
            val localPart = localParts.getOrElse(index) { 0 }
            val remotePart = remoteParts.getOrElse(index) { 0 }
            if (remotePart != localPart) return remotePart > localPart
        }
        return false
    }

    /**
     * 判断当前是否应该自动检查更新。
     *
     * 从未检查、系统时间被回拨或距离上次检查已满 [intervalMs] 时返回 true。
     */
    fun shouldAutoCheck(
        lastCheckedAtMs: Long,
        nowMs: Long,
        intervalMs: Long = CHECK_INTERVAL_MS,
    ): Boolean {
        if (lastCheckedAtMs <= 0L) return true
        if (nowMs < lastCheckedAtMs) return true
        return nowMs - lastCheckedAtMs >= intervalMs
    }

    /**
     * 解析 GitHub `releases/latest` 返回的 JSON。
     *
     * 缺少有效的 `tag_name` 或 JSON 非法时返回 null；`html_url` 缺失时回退到 Releases 页面。
     */
    fun parseLatestRelease(json: String): UpdateInfo? {
        return try {
            val root = JSONObject(json)
            val tagName = (root.opt("tag_name") as? String)?.trim() ?: return null
            if (tagName.isEmpty() || parseVersion(tagName) == null) return null
            val version = tagName.removePrefix("v").removePrefix("V")
            val releaseUrl = (root.opt("html_url") as? String)
                ?.trim()
                .takeUnless { it.isNullOrEmpty() }
                ?: FALLBACK_RELEASE_URL
            val releaseNotes = (root.opt("body") as? String)?.trim().orEmpty()
            UpdateInfo(
                latestVersion = version,
                tagName = tagName,
                releaseUrl = releaseUrl,
                releaseNotes = releaseNotes,
            )
        } catch (exception: Exception) {
            null
        }
    }

    /**
     * 解析 GitHub Release 跳转后的页面地址（`/releases/tag/vX.Y.Z`）。
     *
     * 用于 API 被匿名限流时从 `releases/latest` 的 302 跳转地址取版本号；
     * 地址里没有合法 tag 或 tag 不含数字时返回 null。
     */
    fun parseReleasePageUrl(url: String): UpdateInfo? {
        return try {
            val path = URI(url.trim()).path ?: return null
            val marker = "/releases/tag/"
            val index = path.indexOf(marker)
            if (index < 0) return null
            val rawTag = path.substring(index + marker.length).trim('/')
            if (rawTag.isEmpty()) return null
            val tag = java.net.URLDecoder.decode(rawTag, "UTF-8").trim()
            if (tag.isEmpty() || parseVersion(tag) == null) return null
            UpdateInfo(
                latestVersion = tag.removePrefix("v").removePrefix("V"),
                tagName = tag,
                releaseUrl = "$RELEASE_TAG_BASE$rawTag",
            )
        } catch (exception: Exception) {
            null
        }
    }

    /**
     * 请求 GitHub 最新 Release；任何失败都封装为 [Result.failure]，不向上抛异常。
     *
     * 先请求 API（能拿到 `html_url`），失败时回退到 `releases/latest` 跳转页，
     * 避免匿名 API 限流（HTTP 403）导致检查更新直接失败。
     */
    suspend fun fetchLatestRelease(): Result<UpdateInfo> = withContext(Dispatchers.IO) {
        val apiResult = fetchLatestReleaseFromApi()
        if (apiResult.isSuccess) return@withContext apiResult
        fetchLatestReleaseFromPage()
    }

    private fun fetchLatestReleaseFromApi(): Result<UpdateInfo> {
        var connection: HttpURLConnection? = null
        return try {
            connection = openConnection(LATEST_RELEASE_URL, "application/vnd.github+json")
            val code = connection.responseCode
            if (code != HttpURLConnection.HTTP_OK) {
                Result.failure(IOException("更新检查失败（HTTP $code）"))
            } else {
                val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                val info = parseLatestRelease(body)
                if (info != null) {
                    Result.success(info)
                } else {
                    Result.failure(IOException("无法解析最新版本信息"))
                }
            }
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            Result.failure(exception)
        } finally {
            runCatching { connection?.disconnect() }
        }
    }

    private fun fetchLatestReleaseFromPage(): Result<UpdateInfo> {
        var connection: HttpURLConnection? = null
        return try {
            connection = openConnection(LATEST_RELEASE_PAGE_URL, "*/*")
            val code = connection.responseCode
            if (code != HttpURLConnection.HTTP_OK) {
                Result.failure(IOException("更新检查失败（HTTP $code）"))
            } else {
                val info = parseReleasePageUrl(connection.url.toString())
                if (info != null) {
                    Result.success(info)
                } else {
                    Result.failure(IOException("无法解析最新版本信息"))
                }
            }
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            Result.failure(exception)
        } finally {
            runCatching { connection?.disconnect() }
        }
    }

    private fun openConnection(url: String, accept: String): HttpURLConnection =
        (URI.create(url).toURL().openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Melody-Player")
            setRequestProperty("Accept", accept)
        }

    /** 把版本字符串拆成数字段；完全不包含前导数字时返回 null。 */
    private fun parseVersion(raw: String): List<Int>? {
        val normalized = raw.trim().removePrefix("v").removePrefix("V")
        if (normalized.isEmpty()) return null
        var hasDigits = false
        val parts = normalized.split('.').map { segment ->
            val digits = segment.trim().takeWhile { it.isDigit() }
            if (digits.isEmpty()) {
                0
            } else {
                hasDigits = true
                digits.toIntOrNull() ?: Int.MAX_VALUE
            }
        }
        return if (hasDigits) parts else null
    }
}
