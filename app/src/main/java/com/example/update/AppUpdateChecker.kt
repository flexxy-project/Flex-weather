package com.example.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.BuildConfig
import com.example.data.remote.NetworkClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class AppReleaseInfo(
  val tagName: String,
  val versionName: String,
  val changelog: String,
  val downloadUrl: String,
  val releasePageUrl: String,
)

sealed interface UpdateCheckResult {
  data class UpdateAvailable(val release: AppReleaseInfo) : UpdateCheckResult

  data class UpToDate(val currentVersion: String) : UpdateCheckResult

  data object NotConfigured : UpdateCheckResult

  data class Error(val message: String) : UpdateCheckResult
}

object AppUpdateChecker {

  private const val PREFS_NAME = "app_update_prefs_v1"
  private const val KEY_LAST_CHECK_MS = "last_check_ms"
  private const val KEY_DISMISSED_TAG = "dismissed_tag"
  private const val AUTO_CHECK_COOLDOWN_MS = 6L * 60 * 60 * 1000L
  private val REPO_SLUG_REGEX = Regex("^[A-Za-z0-9._-]+/[A-Za-z0-9._-]+$")

  fun configuredRepoSlug(): String = BuildConfig.GITHUB_REPO.trim()

  fun currentVersionName(): String = BuildConfig.VERSION_NAME.trim().ifEmpty { "1.0.0" }

  internal fun isValidRepoSlug(repoSlug: String): Boolean = REPO_SLUG_REGEX.matches(repoSlug.trim())

  internal fun parseVersionParts(raw: String): List<Int> {
    val cleaned =
      raw
        .trim()
        .removePrefix("v")
        .removePrefix("V")
        .substringBefore("-")
    if (cleaned.isEmpty()) return emptyList()
    return cleaned
      .split(".", "+")
      .mapNotNull { segment ->
        val digits = segment.takeWhile { it.isDigit() }
        digits.toIntOrNull()
      }
  }

  internal fun isRemoteVersionNewer(
    remoteTagOrVersion: String,
    currentVersion: String,
  ): Boolean {
    val remote = parseVersionParts(remoteTagOrVersion)
    val local = parseVersionParts(currentVersion)
    if (remote.isEmpty() || local.isEmpty()) return false
    val maxLen = maxOf(remote.size, local.size)
    for (i in 0 until maxLen) {
      val r = remote.getOrElse(i) { 0 }
      val l = local.getOrElse(i) { 0 }
      if (r != l) return r > l
    }
    return false
  }

  internal fun parseGitHubReleaseJson(rawJson: String): AppReleaseInfo? =
    runCatching {
      val obj = JSONObject(rawJson)
      if (obj.optBoolean("draft", false) || obj.optBoolean("prerelease", false)) {
        return null
      }
      val tagName = obj.optString("tag_name").trim()
      if (tagName.isEmpty()) return null
      val releasePageUrl = obj.optString("html_url").trim()
      if (!releasePageUrl.startsWith("https://")) return null

      var apkUrl = ""
      val assets = obj.optJSONArray("assets")
      if (assets != null) {
        for (i in 0 until assets.length()) {
          val asset = assets.optJSONObject(i) ?: continue
          val assetName = asset.optString("name").trim()
          val url = asset.optString("browser_download_url").trim()
          if (assetName.endsWith(".apk", ignoreCase = true) && url.startsWith("https://")) {
            apkUrl = url
            break
          }
        }
      }

      val cleanVersion = tagName.removePrefix("v").removePrefix("V")
      val rawBody = obj.optString("body").trim()
      val changelog =
        if (rawBody.isNotBlank()) rawBody
        else "Вышла новая версия с исправлениями и улучшениями стабильности."

      AppReleaseInfo(
        tagName = tagName,
        versionName = cleanVersion,
        changelog = changelog,
        downloadUrl = apkUrl.ifEmpty { releasePageUrl },
        releasePageUrl = releasePageUrl,
      )
    }.getOrNull()

  internal fun parseVersionJson(rawJson: String, repoSlug: String): AppReleaseInfo? =
    runCatching {
      val obj = JSONObject(rawJson)
      val rawVersion =
        obj.optString("versionName").trim()
          .ifEmpty { obj.optString("version").trim() }
          .ifEmpty { obj.optString("tag").trim() }
      if (rawVersion.isEmpty() || parseVersionParts(rawVersion).isEmpty()) return null
      val cleanVersion = rawVersion.removePrefix("v").removePrefix("V")
      val tagName = if (rawVersion.startsWith("v", ignoreCase = true)) rawVersion else "v$cleanVersion"
      val repoPageUrl = "https://github.com/${repoSlug.trim()}"
      val customUrl = obj.optString("url").trim().takeIf { it.startsWith("https://") }
      val releasePageUrl = customUrl ?: repoPageUrl
      val downloadUrl =
        obj.optString("downloadUrl").trim().takeIf { it.startsWith("https://") } ?: releasePageUrl
      val rawBody = obj.optString("changelog").trim().ifEmpty { obj.optString("notes").trim() }
      val changelog =
        if (rawBody.isNotBlank()) rawBody
        else "Вышла новая версия с исправлениями и улучшениями стабильности."

      AppReleaseInfo(
        tagName = tagName,
        versionName = cleanVersion,
        changelog = changelog,
        downloadUrl = downloadUrl,
        releasePageUrl = releasePageUrl,
      )
    }.getOrNull()

  fun shouldRunAutoCheck(context: Context, nowMs: Long = System.currentTimeMillis()): Boolean =
    isValidRepoSlug(configuredRepoSlug())

  fun markDismissed(context: Context, tagName: String) {
    context.applicationContext
      .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .putString(KEY_DISMISSED_TAG, tagName)
      .apply()
  }

  fun isDismissed(context: Context, tagName: String): Boolean =
    context.applicationContext
      .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .getString(KEY_DISMISSED_TAG, null) == tagName

  suspend fun checkLatestRelease(
    context: Context,
    manual: Boolean,
    repoSlug: String = configuredRepoSlug(),
    currentVersion: String = currentVersionName(),
  ): UpdateCheckResult =
    withContext(Dispatchers.IO) {
      val trimmedRepo = repoSlug.trim()
      if (!isValidRepoSlug(trimmedRepo)) {
        return@withContext UpdateCheckResult.NotConfigured
      }

      val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      val nowMs = System.currentTimeMillis()

      val releaseAttempt =
        runCatching {
          NetworkClient.rawJsonApi
            .getGitHubJson("https://api.github.com/repos/$trimmedRepo/releases/latest")
            .string()
        }
      val versionFileAttempt =
        runCatching {
          NetworkClient.rawJsonApi
            .getRaw("https://raw.githubusercontent.com/$trimmedRepo/main/version.json?t=$nowMs")
            .string()
        }

      if (releaseAttempt.isFailure && versionFileAttempt.isFailure) {
        return@withContext UpdateCheckResult.Error("Не удалось проверить обновления")
      }

      prefs.edit().putLong(KEY_LAST_CHECK_MS, nowMs).apply()

      val fromRelease = releaseAttempt.getOrNull()?.let { parseGitHubReleaseJson(it) }
      val fromVersionFile =
        versionFileAttempt.getOrNull()?.let { parseVersionJson(it, trimmedRepo) }

      val latestRelease =
        when {
          fromRelease != null && fromVersionFile != null ->
            if (isRemoteVersionNewer(fromVersionFile.tagName, fromRelease.versionName)) {
              fromVersionFile
            } else {
              fromRelease
            }
          fromRelease != null -> fromRelease
          else -> fromVersionFile
        } ?: return@withContext UpdateCheckResult.UpToDate(currentVersion)

      if (!isRemoteVersionNewer(latestRelease.tagName, currentVersion)) {
        return@withContext UpdateCheckResult.UpToDate(currentVersion)
      }

      UpdateCheckResult.UpdateAvailable(latestRelease)
    }

  fun openDownloadUrl(context: Context, url: String): Boolean {
    val cleanUrl = url.trim()
    if (!cleanUrl.startsWith("https://")) return false
    return runCatching {
      val intent =
        Intent(Intent.ACTION_VIEW, Uri.parse(cleanUrl)).apply {
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
      context.startActivity(intent)
      true
    }.getOrDefault(false)
  }
}
