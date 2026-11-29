package sh.kettu.android.system

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import sh.kettu.kit.update.AppUpdateHelper
import java.util.concurrent.TimeUnit

/** Latest release metadata fetched for a headless Kettu daemon host. */
data class DaemonReleaseCheck(
    val latestVersion: String,
    val releaseUrl: String,
    val releaseNotes: String? = null,
    val checkedAtMs: Long = System.currentTimeMillis(),
)

/** Per-host state for daemon self-check and one-tap remote `kettu update` execution. */
data class DaemonUpdateState(
    val checking: Boolean = false,
    val latest: DaemonReleaseCheck? = null,
    val updating: Boolean = false,
    val terminalId: String? = null,
    val logLines: List<String> = emptyList(),
    val exitCode: Int? = null,
    val error: String? = null,
) {
    fun hasUpdateFor(currentVersion: String?): Boolean {
        val target = latest?.latestVersion?.takeIf { it.isNotBlank() } ?: return false
        val current = currentVersion?.takeIf { it.isNotBlank() } ?: return false
        return AppUpdateHelper.isNewer(target, current)
    }
}

/**
 * Checks Kettu daemon releases from the same official sources as `kettu update`
 * (`https://download.kettu.sh/latest` + GitHub Releases API fallback) and prepares
 * safe shell commands + ANSI log cleaning for remote daemon upgrades.
 */
object DaemonUpdateHelper {
    const val DOWNLOADS_LATEST_URL = "https://download.kettu.sh/latest"
    const val GITHUB_LATEST_API_URL = "https://api.github.com/repos/KettuAI/Kettu/releases/latest"
    const val GITHUB_RELEASES_BASE_URL = "https://github.com/KettuAI/Kettu/releases/tag/v"
    const val MAX_LOG_LINES = 80
    const val OUTPUT_START_MARKER = "__KETTU_UPDATE_BEGIN__"

    private val LOCATION_VERSION_REGEX = Regex("""/tag/v(\d+\.\d+\.\d+(?:[-+][0-9A-Za-z.-]+)?)/?$""")
    private val ANSI_CSI_OSC_REGEX = Regex("""\u001B(?:\[[0-?]*[ -/]*[@-~]|\][^\u0007\u001B]*(?:\u0007|\u001B\\)|[@-Z\\-_])""")
    private val CONTROL_CHAR_REGEX = Regex("""[\u0000-\u0008\u000B\u000C\u000E-\u001F\u007F]""")

    private val json = Json { ignoreUnknownKeys = true }

    private val noRedirectClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
    }

    private val apiClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    /** Extracts `X.Y.Z` from a release redirect location such as `.../releases/tag/v0.1.37`. */
    fun extractReleaseVersionFromLocation(location: String?): String? {
        if (location.isNullOrBlank()) return null
        return LOCATION_VERSION_REGEX.find(location.trim())?.groupValues?.getOrNull(1)
    }

    /** Strips ANSI CSI/OSC escape codes and control chars for clean terminal log display. */
    fun stripAnsi(raw: String): String {
        if (raw.isEmpty()) return ""
        return raw
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .replace(ANSI_CSI_OSC_REGEX, "")
            .replace(CONTROL_CHAR_REGEX, "")
    }

    /** Appends raw terminal output chunk into a capped list of readable log lines. */
    fun appendTerminalLog(existing: List<String>, rawChunk: String, maxLines: Int = MAX_LOG_LINES): List<String> {
        val cleaned = stripAnsi(rawChunk)
        if (cleaned.isEmpty()) return existing
        val incoming = cleaned.split('\n').map { it.trimEnd() }.filter { it.isNotBlank() }
        if (incoming.isEmpty()) return existing
        val merged = (existing + incoming)
        return if (merged.size > maxLines) merged.takeLast(maxLines) else merged
    }

    /**
     * Extracts clean `kettu update` output lines after [OUTPUT_START_MARKER] appears on its own line,
     * hiding login shell startup banners (`fastfetch`, MOTD, Starship/Powerline prompt glyphs) and
     * echoed command input. Returns `(markerSeen, lines)`.
     */
    fun extractCleanUpdateLines(rawBuffer: String, maxLines: Int = MAX_LOG_LINES): Pair<Boolean, List<String>> {
        val cleaned = stripAnsi(rawBuffer)
        if (cleaned.isEmpty()) return false to emptyList()
        val allLines = cleaned.split('\n').map { it.trimEnd() }.filter { it.isNotBlank() }
        if (allLines.isEmpty()) return false to emptyList()
        val markerIdx = allLines.indexOfLast { it.trim() == OUTPUT_START_MARKER }
        return if (markerIdx >= 0) {
            val after = allLines.subList(markerIdx + 1, allLines.size)
            true to if (after.size > maxLines) after.takeLast(maxLines) else after
        } else {
            false to if (allLines.size > maxLines) allLines.takeLast(maxLines) else allLines
        }
    }

    /** POSIX-safe shell command that emits [OUTPUT_START_MARKER] then invokes `kettu update`. */
    fun buildUpdateShellCommand(): String =
        "printf '%s\\n' '$OUTPUT_START_MARKER'; " +
            "if command -v kettu >/dev/null 2>&1; then kettu update; rc=\$?; " +
            "elif [ -x \"\$HOME/.local/bin/kettu\" ]; then \"\$HOME/.local/bin/kettu\" update; rc=\$?; " +
            "else echo \"kettu binary not found in PATH or ~/.local/bin\"; rc=127; fi; exit \$rc"

    /** Fetches the latest Kettu daemon release metadata from download.kettu.sh and/or GitHub API. */
    fun fetchLatestRelease(nowMs: Long = System.currentTimeMillis()): DaemonReleaseCheck {
        var redirectVersion: String? = null
        var firstError: Throwable? = null

        runCatching {
            val req = Request.Builder()
                .url(DOWNLOADS_LATEST_URL)
                .header("User-Agent", "Kettu-Android/daemon-update-check")
                .build()
            noRedirectClient.newCall(req).execute().use { resp ->
                redirectVersion = extractReleaseVersionFromLocation(resp.header("Location"))
            }
        }.onFailure { firstError = it }

        val ghRelease = runCatching {
            val req = Request.Builder()
                .url(GITHUB_LATEST_API_URL)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "Kettu-Android/daemon-update-check")
                .build()
            apiClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code}")
                val body = resp.body?.string().orEmpty()
                parseGitHubReleaseJson(body, nowMs)
            }
        }.onFailure { if (firstError == null) firstError = it }.getOrNull()

        if (redirectVersion != null) {
            val ver = redirectVersion!!
            val matchingNotes = if (ghRelease?.latestVersion == ver) ghRelease.releaseNotes else null
            val url = if (ghRelease?.latestVersion == ver) ghRelease.releaseUrl else "$GITHUB_RELEASES_BASE_URL$ver"
            return DaemonReleaseCheck(
                latestVersion = ver,
                releaseUrl = url,
                releaseNotes = matchingNotes,
                checkedAtMs = nowMs,
            )
        }

        if (ghRelease != null) return ghRelease
        throw IllegalStateException(firstError?.message ?: "Could not check latest Kettu daemon release")
    }

    internal fun parseGitHubReleaseJson(body: String, nowMs: Long = System.currentTimeMillis()): DaemonReleaseCheck? {
        val obj = runCatching { json.parseToJsonElement(body) as? JsonObject }.getOrNull() ?: return null
        val tag = obj["tag_name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val version = tag.removePrefix("v").removePrefix("V")
        if (version.isBlank()) return null
        val htmlUrl = obj["html_url"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: "$GITHUB_RELEASES_BASE_URL$version"
        val notes = obj["body"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
        return DaemonReleaseCheck(
            latestVersion = version,
            releaseUrl = htmlUrl,
            releaseNotes = notes,
            checkedAtMs = nowMs,
        )
    }
}
