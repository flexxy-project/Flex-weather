package com.example.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.BuildConfig
import com.example.data.remote.NetworkClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class AppReleaseInfo(
  val tagName: String,
  val versionName: String,
  val changelog: String,
  val downloadUrl: String,
  val releasePageUrl: String,
  val versionCode: Int? = null,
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
  private val REPO_SLUG_REGEX = Regex("^[A-Za-z0-9._-]+/[A-Za-z0-9._-]+$")
  private val VERSION_NUMBER_REGEX = Regex("""(\d+(?:[.+]\d+)*)""")

  fun configuredRepoSlug(): String = BuildConfig.GITHUB_REPO.trim()

  fun currentVersionName(): String = BuildConfig.VERSION_NAME.trim().ifEmpty { "1.0.0" }

  fun currentVersionCode(): Int = BuildConfig.VERSION_CODE

  internal fun isValidRepoSlug(repoSlug: String): Boolean = REPO_SLUG_REGEX.matches(repoSlug.trim())

  internal fun parseVersionParts(raw: String): List<Int> {
    val match = VERSION_NUMBER_REGEX.find(raw.trim()) ?: return emptyList()
    return match.groupValues[1]
      .split(".", "+")
      .mapNotNull { it.toIntOrNull() }
  }

  internal fun isRemoteVersionNewer(
    remoteTagOrVersion: String,
    currentVersion: String,
    remoteVersionCode: Int? = null,
    currentVersionCode: Int? = null,
  ): Boolean {
    val remote = parseVersionParts(remoteTagOrVersion)
    val local = parseVersionParts(currentVersion)
    if (remote.isNotEmpty() && local.isNotEmpty()) {
      val maxLen = maxOf(remote.size, local.size)
      for (i in 0 until maxLen) {
        val r = remote.getOrElse(i) { 0 }
        val l = local.getOrElse(i) { 0 }
        if (r != l) return r > l
      }
      if (remoteVersionCode != null && currentVersionCode != null && remoteVersionCode > currentVersionCode) {
        return true
      }
      return false
    }
    if (remoteVersionCode != null && currentVersionCode != null) {
      return remoteVersionCode > currentVersionCode
    }
    return false
  }

  private fun isRemoteNewer(
    candidate: AppReleaseInfo,
    currentVersion: String,
    currentVersionCode: Int? = null,
  ): Boolean =
    isRemoteVersionNewer(
      remoteTagOrVersion = candidate.versionName.ifBlank { candidate.tagName },
      currentVersion = currentVersion,
      remoteVersionCode = candidate.versionCode,
      currentVersionCode = currentVersionCode,
    )

  private fun stripBom(raw: String): String = raw.trim().removePrefix("\uFEFF")

  private fun parseReleaseObject(obj: JSONObject, allowPrerelease: Boolean): AppReleaseInfo? {
    if (obj.optBoolean("draft", false)) return null
    if (!allowPrerelease && obj.optBoolean("prerelease", false)) return null
    val rawTag = obj.optString("tag_name").trim()
    val rawTitle = obj.optString("name").trim()
    val versionSource =
      when {
        parseVersionParts(rawTag).isNotEmpty() -> rawTag
        parseVersionParts(rawTitle).isNotEmpty() -> rawTitle
        else -> return null
      }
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

    val tagName = rawTag.ifEmpty { versionSource }
    val cleanVersion =
      parseVersionParts(versionSource).joinToString(".").ifEmpty {
        versionSource.removePrefix("v").removePrefix("V")
      }
    val rawBody = obj.optString("body").trim()
    val changelog =
      if (rawBody.isNotBlank()) rawBody
      else "Вышла новая версия с исправлениями и улучшениями стабильности."

    return AppReleaseInfo(
      tagName = tagName,
      versionName = cleanVersion,
      changelog = changelog,
      downloadUrl = apkUrl.ifEmpty { releasePageUrl },
      releasePageUrl = releasePageUrl,
    )
  }

  internal fun parseGitHubReleaseJson(
    rawJson: String,
    allowPrerelease: Boolean = false,
  ): AppReleaseInfo? =
    runCatching {
      parseReleaseObject(JSONObject(stripBom(rawJson)), allowPrerelease = allowPrerelease)
    }.getOrNull()

  internal fun parseGitHubReleasesArrayJson(rawJson: String): AppReleaseInfo? =
    runCatching {
      val arr = JSONArray(stripBom(rawJson))
      var best: AppReleaseInfo? = null
      for (i in 0 until arr.length()) {
        val obj = arr.optJSONObject(i) ?: continue
        val parsed = parseReleaseObject(obj, allowPrerelease = true) ?: continue
        if (best == null || isRemoteNewer(parsed, best.versionName, best.versionCode)) {
          best = parsed
        }
      }
      best
    }.getOrNull()

  internal fun parseGitHubTagsArrayJson(rawJson: String, repoSlug: String): AppReleaseInfo? =
    runCatching {
      val arr = JSONArray(stripBom(rawJson))
      val cleanRepo = repoSlug.trim()
      var best: AppReleaseInfo? = null
      for (i in 0 until arr.length()) {
        val obj = arr.optJSONObject(i) ?: continue
        val tagName = obj.optString("name").trim()
        val parts = parseVersionParts(tagName)
        if (parts.isEmpty()) continue
        val cleanVersion = parts.joinToString(".")
        val tagUrl = "https://github.com/$cleanRepo/releases/tag/$tagName"
        val candidate =
          AppReleaseInfo(
            tagName = tagName,
            versionName = cleanVersion,
            changelog = "Опубликована новая версия ($tagName). Откройте репозиторий или релизы для загрузки.",
            downloadUrl = tagUrl,
            releasePageUrl = tagUrl,
          )
        if (best == null || isRemoteNewer(candidate, best.versionName, best.versionCode)) {
          best = candidate
        }
      }
      best
    }.getOrNull()

  internal fun parseReleaseRedirectUrl(finalUrl: String, repoSlug: String): AppReleaseInfo? {
    val cleanUrl = finalUrl.trim()
    val marker = "/releases/tag/"
    val idx = cleanUrl.indexOf(marker)
    if (idx < 0) return null
    val rawTag = cleanUrl.substring(idx + marker.length).substringBefore("?").substringBefore("#").trim()
    val parts = parseVersionParts(rawTag)
    if (parts.isEmpty()) return null
    val cleanVersion = parts.joinToString(".")
    val cleanRepo = repoSlug.trim()
    val pageUrl =
      if (cleanUrl.startsWith("https://github.com/")) cleanUrl
      else "https://github.com/$cleanRepo/releases/tag/$rawTag"
    return AppReleaseInfo(
      tagName = rawTag,
      versionName = cleanVersion,
      changelog = "Вышла новая версия $rawTag. Перейдите в репозиторий, чтобы скачать обновление.",
      downloadUrl = pageUrl,
      releasePageUrl = pageUrl,
    )
  }

  internal fun parseVersionJson(rawJson: String, repoSlug: String): AppReleaseInfo? =
    runCatching {
      val obj = JSONObject(stripBom(rawJson))
      val rawVersion =
        obj.optString("versionName").trim()
          .ifEmpty { obj.optString("version").trim() }
          .ifEmpty { obj.optString("latestVersion").trim() }
          .ifEmpty { obj.optString("tag").trim() }
      val remoteCode = obj.optInt("versionCode", 0).takeIf { it > 0 }
      val parts = parseVersionParts(rawVersion)
      if (parts.isEmpty() && remoteCode == null) return null

      val cleanVersion =
        if (parts.isNotEmpty()) parts.joinToString(".")
        else currentVersionName()
      val tagName =
        if (rawVersion.isNotEmpty()) {
          if (rawVersion.startsWith("v", ignoreCase = true)) rawVersion else "v$cleanVersion"
        } else {
          "build-$remoteCode"
        }

      val repoPageUrl = "https://github.com/${repoSlug.trim()}"
      val customUrl =
        obj.optString("url").trim().takeIf { it.startsWith("https://") }
          ?: obj.optString("releaseUrl").trim().takeIf { it.startsWith("https://") }
      val releasePageUrl = customUrl ?: repoPageUrl
      val downloadUrl =
        obj.optString("downloadUrl").trim().takeIf { it.startsWith("https://") }
          ?: obj.optString("apkUrl").trim().takeIf { it.startsWith("https://") }
          ?: releasePageUrl
      val rawBody =
        obj.optString("changelog").trim()
          .ifEmpty { obj.optString("notes").trim() }
          .ifEmpty { obj.optString("body").trim() }
      val changelog =
        if (rawBody.isNotBlank()) rawBody
        else "Вышла новая версия с исправлениями и улучшениями стабильности."

      AppReleaseInfo(
        tagName = tagName,
        versionName = cleanVersion,
        changelog = changelog,
        downloadUrl = downloadUrl,
        releasePageUrl = releasePageUrl,
        versionCode = remoteCode,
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

  internal fun pickBestCandidate(candidates: List<AppReleaseInfo>): AppReleaseInfo? {
    if (candidates.isEmpty()) return null
    var best = candidates.first()
    for (i in 1 until candidates.size) {
      val c = candidates[i]
      val strictlyNewer = isRemoteNewer(c, best.versionName, best.versionCode)
      val bestStrictlyNewer = isRemoteNewer(best, c.versionName, c.versionCode)
      if (strictlyNewer) {
        best = c
      } else if (!bestStrictlyNewer) {
        // Same version: prefer richer release metadata (APK / GitHub Release page / longer changelog)
        val cScore =
          (if (c.downloadUrl.endsWith(".apk", ignoreCase = true)) 4 else 0) +
            (if ("/releases/" in c.releasePageUrl) 2 else 0) +
            (if (c.versionCode != null) 1 else 0)
        val bScore =
          (if (best.downloadUrl.endsWith(".apk", ignoreCase = true)) 4 else 0) +
            (if ("/releases/" in best.releasePageUrl) 2 else 0) +
            (if (best.versionCode != null) 1 else 0)
        if (cScore > bScore || (cScore == bScore && c.changelog.length > best.changelog.length)) {
          best = c
        }
      }
    }
    return best
  }

  suspend fun checkLatestRelease(
    context: Context,
    manual: Boolean,
    repoSlug: String = configuredRepoSlug(),
    currentVersion: String = currentVersionName(),
    currentVersionCode: Int = currentVersionCode(),
  ): UpdateCheckResult =
    withContext(Dispatchers.IO) {
      val trimmedRepo = repoSlug.trim()
      if (!isValidRepoSlug(trimmedRepo)) {
        return@withContext UpdateCheckResult.NotConfigured
      }

      val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      val nowMs = System.currentTimeMillis()

      // Query all update sources concurrently so one blocked/rate-limited endpoint never stalls the others
      val results =
        coroutineScope {
          val latestReleaseDeferred =
            async {
              runCatching {
                NetworkClient.rawJsonApi
                  .getGitHubJson("https://api.github.com/repos/$trimmedRepo/releases/latest")
                  .string()
              }.map { parseGitHubReleaseJson(it, allowPrerelease = false) }
            }

          val releasesListDeferred =
            async {
              runCatching {
                NetworkClient.rawJsonApi
                  .getGitHubJson("https://api.github.com/repos/$trimmedRepo/releases?per_page=8")
                  .string()
              }.map { parseGitHubReleasesArrayJson(it) }
            }

          val redirectDeferred =
            async {
              runCatching {
                val resp =
                  NetworkClient.rawJsonApi.headRedirect("https://github.com/$trimmedRepo/releases/latest")
                val finalUrl = resp.raw().request.url.toString()
                parseReleaseRedirectUrl(finalUrl, trimmedRepo)
              }
            }

          val apiVersionFileDeferred =
            async {
              runCatching {
                NetworkClient.rawJsonApi
                  .getGitHubRawFile("https://api.github.com/repos/$trimmedRepo/contents/version.json?ref=HEAD")
                  .string()
              }.map { parseVersionJson(it, trimmedRepo) }
            }

          val rawHeadVersionFileDeferred =
            async {
              runCatching {
                NetworkClient.rawJsonApi
                  .getRaw("https://raw.githubusercontent.com/$trimmedRepo/HEAD/version.json?t=$nowMs")
                  .string()
              }.map { parseVersionJson(it, trimmedRepo) }
            }

          val tagsDeferred =
            async {
              runCatching {
                NetworkClient.rawJsonApi
                  .getGitHubJson("https://api.github.com/repos/$trimmedRepo/tags?per_page=10")
                  .string()
              }.map { parseGitHubTagsArrayJson(it, trimmedRepo) }
            }

          listOf(
            latestReleaseDeferred.await(),
            releasesListDeferred.await(),
            redirectDeferred.await(),
            apiVersionFileDeferred.await(),
            rawHeadVersionFileDeferred.await(),
            tagsDeferred.await(),
          )
        }

      if (results.all { it.isFailure }) {
        return@withContext UpdateCheckResult.Error("Не удалось проверить обновления")
      }

      prefs.edit().putLong(KEY_LAST_CHECK_MS, nowMs).apply()

      val candidates = results.mapNotNull { it.getOrNull() }
      val latestRelease =
        pickBestCandidate(candidates) ?: return@withContext UpdateCheckResult.UpToDate(currentVersion)

      if (!isRemoteNewer(latestRelease, currentVersion, currentVersionCode)) {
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
