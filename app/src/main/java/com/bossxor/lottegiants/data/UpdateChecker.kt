package com.bossxor.lottegiants.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.content.FileProvider
import com.bossxor.lottegiants.BuildConfig
import com.bossxor.lottegiants.update.ApkInstaller
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.regex.Pattern

data class UpdateInfo(
    val versionCode: Int,
    val tagName: String,
    val apkUrl: String,
    val releaseNotes: String = "",
)

sealed class UpdateCheckResult {
    data class Available(val info: UpdateInfo) : UpdateCheckResult()
    data object UpToDate : UpdateCheckResult()
    data class Failed(val message: String) : UpdateCheckResult()
}

sealed class InstallResult {
    data object Launched : InstallResult()
    data object DuplicateSuppressed : InstallResult()
    data object NeedsPermission : InstallResult()
    data class DownloadFailed(val message: String) : InstallResult()
}

/**
 * 앱 업데이트 검사·다운로드·설치.
 *
 * 우선순위:
 * 1. 고정 채널 `latest` 릴리스의 `update.json` (+ APK)
 *    → main 푸시마다 CI/스크립트가 덮어쓰므로 수동 버전 릴리스가 필요 없다.
 * 2. GitHub `/releases/latest` (본문에 `versionCode: N`)
 *
 * public 저장소는 토큰 없이 동작한다.
 * private 이면 local.properties / env 의 `GITHUB_TOKEN` 을 BuildConfig 로 주입한다.
 *
 * Android는 Play 스토어 밖에서 완전히 무확인 설치를 허용하지 않는다.
 * 대신 앱이 PackageInstaller 세션으로 자기 자신을 갱신한다. 이 앱이
 * installer of record 이면 확인 없이 끝날 수 있고, 아니면 시스템 확인만 한 번 뜬다.
 */
object UpdateChecker {

    private const val TAG = "SajikUpdate"
    private const val OWNER = "bossxor"
    private const val REPO = "INV_LotteGiants"
    private const val LATEST_CHANNEL_TAG = "latest"
    private const val LATEST_CHANNEL_URL =
        "https://api.github.com/repos/$OWNER/$REPO/releases/tags/$LATEST_CHANNEL_TAG"
    private const val LATEST_URL =
        "https://api.github.com/repos/$OWNER/$REPO/releases/latest"
    private const val LIST_URL =
        "https://api.github.com/repos/$OWNER/$REPO/releases?per_page=10"
    private const val MANIFEST_NAME = "update.json"

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val checkClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()
    private val downloadClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()
    private val autoMutex = Mutex()
    private val installLaunchGate = InstallLaunchGate()
    private val pendingArchiveMutex = Mutex()
    @Volatile private var lastAutoAt = 0L
    private const val AUTO_RECHECK_MS = 45_000L

    private val versionCodePattern = Pattern.compile(
        """versionCode\s*:\s*(\d+)""",
        Pattern.CASE_INSENSITIVE,
    )

    private fun authRequest(url: String): Request {
        val b = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "sajik-score-android/${BuildConfig.VERSION_NAME}")
            .header("X-GitHub-Api-Version", "2022-11-28")
        val token = BuildConfig.GITHUB_TOKEN.trim()
        if (token.isNotEmpty()) {
            b.header("Authorization", "Bearer $token")
        }
        return b.build()
    }

    private fun needsAuth(url: String): Boolean {
        val u = url.lowercase()
        return u.contains("api.github.com") ||
            u.contains("github.com/$OWNER/$REPO".lowercase())
    }

    private fun downloadRequest(url: String, assetApi: Boolean = false): Request {
        val b = Request.Builder()
            .url(url)
            .header("User-Agent", "sajik-score-android/${BuildConfig.VERSION_NAME}")
        val token = BuildConfig.GITHUB_TOKEN.trim()
        if (assetApi || url.contains("/releases/assets/", ignoreCase = true)) {
            b.header("Accept", "application/octet-stream")
        } else if (needsAuth(url)) {
            b.header("Accept", "application/vnd.github+json")
        } else {
            b.header("Accept", "application/octet-stream")
        }
        if (token.isNotEmpty() && needsAuth(url)) {
            b.header("Authorization", "Bearer $token")
        }
        return b.build()
    }

    private fun apkDownloadUrl(asset: GithubAsset): String {
        if (asset.id > 0L) {
            return "https://api.github.com/repos/$OWNER/$REPO/releases/assets/${asset.id}"
        }
        return asset.apiUrl.ifBlank { asset.browserDownloadUrl }
    }

    suspend fun checkForUpdate(currentVersionCode: Int): UpdateInfo? =
        when (val r = check(currentVersionCode)) {
            is UpdateCheckResult.Available -> r.info
            else -> null
        }

    suspend fun check(currentVersionCode: Int): UpdateCheckResult = withContext(Dispatchers.IO) {
        try {
            val fromChannel = checkLatestChannel(currentVersionCode)
            if (fromChannel !is UpdateCheckResult.Failed) {
                return@withContext fromChannel
            }
            Log.i(TAG, "latest channel unavailable: ${(fromChannel as UpdateCheckResult.Failed).message}")
            checkTaggedReleases(currentVersionCode)
        } catch (e: Exception) {
            Log.e(TAG, "check failed", e)
            UpdateCheckResult.Failed(e.message ?: "업데이트 확인 실패")
        }
    }

    /** 고정 `latest` 채널. 본문 versionCode로 최신 여부를 먼저 보고, 같으면 update.json을 받지 않는다. */
    private fun checkLatestChannel(currentVersionCode: Int): UpdateCheckResult {
        val release = fetchRelease(LATEST_CHANNEL_URL).getOrElse {
            return UpdateCheckResult.Failed(it.message ?: "latest 채널 없음")
        }
        val bodyCode = parseVersionCode(release.body)
        val apk = release.assets.firstOrNull {
            it.name.endsWith(".apk", ignoreCase = true) &&
                (it.id > 0L || it.browserDownloadUrl.isNotBlank() || it.apiUrl.isNotBlank())
        }
        if (bodyCode > 0) {
            if (bodyCode <= currentVersionCode) {
                Log.i(TAG, "result=UpToDate channel current=$currentVersionCode remote=$bodyCode")
                return UpdateCheckResult.UpToDate
            }
            if (apk != null) {
                Log.i(TAG, "result=Available channel current=$currentVersionCode remote=$bodyCode")
                return UpdateCheckResult.Available(
                    UpdateInfo(
                        versionCode = bodyCode,
                        tagName = release.tagName.orEmpty().ifBlank { LATEST_CHANNEL_TAG },
                        apkUrl = apkDownloadUrl(apk),
                        releaseNotes = release.body.orEmpty().take(400),
                    ),
                )
            }
        }
        val manifestAsset = release.assets.firstOrNull {
            it.name.equals(MANIFEST_NAME, ignoreCase = true)
        }
        if (manifestAsset != null) {
            val manifestUrl = apkDownloadUrl(manifestAsset).ifBlank { manifestAsset.browserDownloadUrl }
            val manifest = downloadManifest(manifestUrl)
                ?: return UpdateCheckResult.Failed("update.json을 읽지 못했습니다.")
            if (manifest.versionCode <= 0) {
                return UpdateCheckResult.Failed("update.json에 versionCode가 없습니다.")
            }
            if (manifest.versionCode <= currentVersionCode) {
                Log.i(TAG, "result=UpToDate channel current=$currentVersionCode remote=${manifest.versionCode}")
                return UpdateCheckResult.UpToDate
            }
            val apkName = manifest.apkFileName.ifBlank { "LotteGiants.apk" }
            val found = release.assets.firstOrNull {
                it.name.equals(apkName, ignoreCase = true)
            } ?: apk ?: return UpdateCheckResult.Failed("latest 채널에 APK가 없습니다.")
            Log.i(
                TAG,
                "result=Available channel current=$currentVersionCode remote=${manifest.versionCode}",
            )
            return UpdateCheckResult.Available(
                UpdateInfo(
                    versionCode = manifest.versionCode,
                    tagName = manifest.versionName.ifBlank { LATEST_CHANNEL_TAG },
                    apkUrl = apkDownloadUrl(found),
                    releaseNotes = manifest.notes.take(400),
                ),
            )
        }
        return releaseToResult(release, currentVersionCode)
    }

    private fun checkTaggedReleases(currentVersionCode: Int): UpdateCheckResult {
        val latest = fetchRelease(LATEST_URL)
        val release = latest.getOrElse { err ->
            val errMsg = err.message ?: "릴리즈 조회 실패"
            Log.w(TAG, "latest failed: $errMsg")
            val listed = fetchReleaseList(LIST_URL).getOrElse {
                return UpdateCheckResult.Failed(errMsg)
            }
            listed.maxByOrNull { parseVersionCode(it.body) }
                ?: return UpdateCheckResult.Failed(errMsg)
        }
        return releaseToResult(release, currentVersionCode)
    }

    private fun releaseToResult(release: GithubRelease, currentVersionCode: Int): UpdateCheckResult {
        val remoteCode = parseVersionCode(release.body)
        if (remoteCode <= 0) {
            val msg = "릴리즈 본문에 versionCode: N 이 없습니다."
            Log.i(TAG, "result=Failed current=$currentVersionCode msg=$msg")
            return UpdateCheckResult.Failed(msg)
        }
        if (remoteCode <= currentVersionCode) {
            Log.i(TAG, "result=UpToDate current=$currentVersionCode remote=$remoteCode")
            return UpdateCheckResult.UpToDate
        }
        val apk = release.assets.firstOrNull {
            it.name.endsWith(".apk", ignoreCase = true) &&
                (it.id > 0L || it.browserDownloadUrl.isNotBlank() || it.apiUrl.isNotBlank())
        } ?: return UpdateCheckResult.Failed("릴리즈에 APK가 없습니다.")
        Log.i(
            TAG,
            "result=Available current=$currentVersionCode remote=$remoteCode tag=${release.tagName}",
        )
        return UpdateCheckResult.Available(
            UpdateInfo(
                versionCode = remoteCode,
                tagName = release.tagName.orEmpty(),
                apkUrl = apkDownloadUrl(apk),
                releaseNotes = release.body.orEmpty().take(400),
            ),
        )
    }

    private fun downloadManifest(url: String): UpdateManifest? {
        checkClient.newCall(downloadRequest(url, assetApi = url.contains("/releases/assets/"))).execute().use { resp ->
            if (!resp.isSuccessful) {
                Log.w(TAG, "manifest http=${resp.code}")
                return null
            }
            val body = resp.body?.string().orEmpty()
            if (body.isBlank()) return null
            return runCatching {
                json.decodeFromString(UpdateManifest.serializer(), body)
            }.getOrNull()
        }
    }

    private fun fetchRelease(url: String): Result<GithubRelease> {
        checkClient.newCall(authRequest(url)).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (resp.code == 404) {
                return Result.failure(
                    IllegalStateException(
                        if (BuildConfig.GITHUB_TOKEN.isBlank()) {
                            "저장소에 접근할 수 없습니다(private일 수 있음). GITHUB_TOKEN 을 설정하세요."
                        } else {
                            "릴리즈를 찾을 수 없습니다."
                        },
                    ),
                )
            }
            if (resp.code == 401 || resp.code == 403) {
                return Result.failure(
                    IllegalStateException("GitHub 인증 실패(${resp.code}). 토큰 권한을 확인하세요."),
                )
            }
            if (!resp.isSuccessful) {
                return Result.failure(IllegalStateException("GitHub API 오류 ${resp.code}"))
            }
            if (body.isBlank()) {
                return Result.failure(IllegalStateException("빈 응답"))
            }
            return Result.success(json.decodeFromString(GithubRelease.serializer(), body))
        }
    }

    private fun fetchReleaseList(url: String): Result<List<GithubRelease>> {
        checkClient.newCall(authRequest(url)).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful || body.isBlank()) {
                return Result.failure(IllegalStateException("릴리즈 목록 오류 ${resp.code}"))
            }
            val list = json.decodeFromString(
                kotlinx.serialization.builtins.ListSerializer(GithubRelease.serializer()),
                body,
            ).filter { it.draft != true && it.prerelease != true && it.tagName != LATEST_CHANNEL_TAG }
            return Result.success(list)
        }
    }

    fun parseVersionCode(body: String?): Int {
        if (body.isNullOrBlank()) return 0
        val m = versionCodePattern.matcher(body)
        return if (m.find()) m.group(1)?.toIntOrNull() ?: 0 else 0
    }

    private data class PendingArchive(val path: String, val code: Int)

    private suspend fun readPendingArchive(store: SnapshotStore): PendingArchive =
        pendingArchiveMutex.withLock {
            PendingArchive(store.pendingUpdateApkPath(), store.pendingUpdateVersionCode())
        }

    private suspend fun clearPendingArchiveIfCurrent(store: SnapshotStore, expected: PendingArchive) =
        pendingArchiveMutex.withLock {
            if (store.pendingUpdateApkPath() == expected.path &&
                store.pendingUpdateVersionCode() == expected.code
            ) {
                store.clearPendingUpdate()
            }
        }

    /** Forget invalid/installed pending metadata, but never unlink a file an installer could be holding. */
    suspend fun syncPendingUpdateState(context: Context, store: SnapshotStore) {
        val pending = readPendingArchive(store)
        if (pending.path.isBlank()) return
        val file = UpdateApkFiles(context.cacheDir).pendingFile(pending.path)
        if ((pending.code > 0 && BuildConfig.VERSION_CODE >= pending.code) ||
            file == null || !file.isFile || file.length() < 1024L
        ) {
            clearPendingArchiveIfCurrent(store, pending)
        }
    }

    /**
     * 앱 프로세스 시작 직후 호출. 화면보다 먼저 GitHub를 본다.
     */
    fun prefetch(context: Context) {
        val app = context.applicationContext
        kotlinx.coroutines.CoroutineScope(
            kotlinx.coroutines.SupervisorJob() + Dispatchers.IO,
        ).launch {
            val store = GiantsRepository.get(app).store
            runCatching { runAutoUpdate(app, store) }
        }
    }

    /**
     * 자동 업데이트: pending APK가 있으면 재설치 시도, 없으면 latest 확인 후 다운로드.
     * [force]가 아니면 45초 안 재검사는 건너뛴다. 동시에 두 번 나가지 않는다.
     */
    suspend fun runAutoUpdate(
        context: Context,
        store: SnapshotStore,
        force: Boolean = false,
        onProgress: ((downloaded: Long, total: Long) -> Unit)? = null,
    ): InstallResult? = withContext(Dispatchers.IO) {
        autoMutex.withLock {
            val now = System.currentTimeMillis()
            if (!force && lastAutoAt > 0L && now - lastAutoAt < AUTO_RECHECK_MS) {
                Log.i(TAG, "skip auto-check, last=${now - lastAutoAt}ms")
                return@withContext null
            }
            lastAutoAt = now
            syncPendingUpdateState(context, store)
            val pending = readPendingArchive(store)
            val pendingFile = UpdateApkFiles(context.cacheDir).pendingFile(pending.path)
            if (pending.code > BuildConfig.VERSION_CODE && pendingFile?.isFile == true) {
                Log.i(TAG, "resume pending update code=${pending.code}")
                return@withContext resumePendingInstall(context, store)
            }
            when (val check = check(BuildConfig.VERSION_CODE)) {
                is UpdateCheckResult.Available ->
                    downloadAndInstall(context, check.info, store, onProgress = onProgress)
                else -> null
            }
        }
    }

    private fun signingMismatchMessage(): String =
        "현재 앱과 업데이트 파일의 서명이 다릅니다. 저장 데이터를 지우지 말고, " +
            "설치한 앱과 같은 채널의 공식 업데이트인지 먼저 확인해 주세요."

    private fun updateArchiveError(context: Context, apk: File, expectedVersionCode: Int): String? {
        if (!apk.exists() || apk.length() < 1024L) return "다운로드된 APK가 없거나 손상됐습니다."
        val pm = context.packageManager
        val archiveFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            @Suppress("DEPRECATION")
            PackageManager.GET_SIGNATURES
        }
        val archive = pm.getPackageArchiveInfo(apk.absolutePath, archiveFlags)
            ?: return "다운로드한 APK 정보를 읽을 수 없습니다."
        when (
            updateArchiveProblem(
                context.packageName,
                BuildConfig.VERSION_CODE.toLong(),
                archive.packageName,
                archive.longVersionCode,
                expectedVersionCode.toLong(),
            )
        ) {
            UpdateArchiveProblem.DifferentPackage -> return "다운로드한 APK가 현재 앱용이 아닙니다."
            UpdateArchiveProblem.NotANewerVersion -> return "다운로드한 APK가 현재 앱보다 새 버전이 아닙니다."
            UpdateArchiveProblem.VersionMismatch -> return "릴리스 정보와 APK 버전이 다릅니다. 잠시 후 다시 확인해 주세요."
            null -> Unit
        }
        archive.applicationInfo?.let { appInfo ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                appInfo.sourceDir = apk.absolutePath
                appInfo.publicSourceDir = apk.absolutePath
            } else {
                @Suppress("DEPRECATION")
                appInfo.sourceDir = apk.absolutePath
                @Suppress("DEPRECATION")
                appInfo.publicSourceDir = apk.absolutePath
            }
        }
        val installed = runCatching {
            pm.getPackageInfo(context.packageName, archiveFlags)
        }.getOrNull() ?: return "현재 설치된 앱의 정보를 확인할 수 없습니다."
        val installedSigs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            installed.signingInfo?.apkContentsSigners?.map { it.toCharsString() }.orEmpty()
        } else {
            @Suppress("DEPRECATION")
            installed.signatures?.map { it.toCharsString() }.orEmpty()
        }
        val archiveSigs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            archive.signingInfo?.apkContentsSigners?.map { it.toCharsString() }.orEmpty()
        } else {
            @Suppress("DEPRECATION")
            archive.signatures?.map { it.toCharsString() }.orEmpty()
        }
        if (installedSigs.isEmpty() || archiveSigs.isEmpty()) return signingMismatchMessage()
        return if (installedSigs.any { it in archiveSigs }) null else signingMismatchMessage()
    }

    fun canInstallPackages(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
            context.packageManager.canRequestPackageInstalls()

    fun openInstallPermissionSettings(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        context.startActivity(
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            },
        )
    }

    /**
     * APK 다운로드 후 앱 내부 PackageInstaller 세션으로 설치.
     * 권한이 없으면 APK를 먼저 받은 뒤 설정 화면을 열고 [InstallResult.NeedsPermission]을 반환한다.
     */
    suspend fun downloadAndInstall(
        context: Context,
        info: UpdateInfo,
        store: SnapshotStore? = null,
        allowRepeatAfterHandoff: Boolean = false,
        onProgress: ((downloaded: Long, total: Long) -> Unit)? = null,
    ): InstallResult = withContext(Dispatchers.IO) {
        val files = UpdateApkFiles(context.cacheDir)
        var candidate: File? = null
        var retained = false
        try {
            val out = downloadApk(context, info.apkUrl, onProgress)
                ?: return@withContext InstallResult.DownloadFailed("APK 다운로드에 실패했습니다.")
            candidate = out
            val archiveError = updateArchiveError(context, out, info.versionCode)
            if (archiveError != null) return@withContext InstallResult.DownloadFailed(archiveError)
            if (store != null) {
                // Once published, this path can be handed to Android by a resume.
                // Even if the DataStore call is interrupted after committing, keep the archive.
                retained = true
                pendingArchiveMutex.withLock { store.setPendingUpdate(out.absolutePath, info.versionCode) }
            }
            if (!canInstallPackages(context)) {
                withContext(Dispatchers.Main) {
                    openInstallPermissionSettings(context)
                }
                return@withContext InstallResult.NeedsPermission
            }
            retained = true
            launchInstallOnce(context, out, info.versionCode, allowRepeatAfterHandoff)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "downloadAndInstall failed", e)
            InstallResult.DownloadFailed(e.message ?: "설치 준비 실패")
        } finally {
            if (!retained) candidate?.let(files::discardDownload)
        }
    }

    /** 권한 승인 후 대기 중인 APK를 이어서 설치. */
    suspend fun resumePendingInstall(
        context: Context,
        store: SnapshotStore,
        allowRepeatAfterHandoff: Boolean = false,
    ): InstallResult = withContext(Dispatchers.IO) {
        val pending = readPendingArchive(store)
        if (pending.path.isBlank()) {
            return@withContext InstallResult.DownloadFailed("대기 중인 업데이트가 없습니다.")
        }
        val file = UpdateApkFiles(context.cacheDir).pendingFile(pending.path)
        if (file == null || !file.isFile || file.length() < 1024L) {
            clearPendingArchiveIfCurrent(store, pending)
            return@withContext InstallResult.DownloadFailed("다운로드된 APK를 찾을 수 없습니다.")
        }
        val archiveError = updateArchiveError(context, file, pending.code)
        if (archiveError != null) {
            clearPendingArchiveIfCurrent(store, pending)
            return@withContext InstallResult.DownloadFailed(archiveError)
        }
        if (!canInstallPackages(context)) {
            withContext(Dispatchers.Main) {
                openInstallPermissionSettings(context)
            }
            return@withContext InstallResult.NeedsPermission
        }
        launchInstallOnce(context, file, pending.code, allowRepeatAfterHandoff)
    }

    private fun downloadApk(
        context: Context,
        apkUrl: String,
        onProgress: ((downloaded: Long, total: Long) -> Unit)?,
    ): File? {
        downloadClient.newCall(
            downloadRequest(apkUrl, assetApi = apkUrl.contains("/releases/assets/")),
        ).execute().use { resp ->
            if (!resp.isSuccessful) {
                Log.w(TAG, "download failed http=${resp.code}")
                return null
            }
            val body = resp.body ?: return null
            val total = body.contentLength()
            val files = UpdateApkFiles(context.cacheDir)
            val out = files.createDownload()
            var complete = false
            try {
                val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
                body.byteStream().use { input ->
                    out.outputStream().use { output ->
                        val buf = ByteArray(DEFAULT_BUFFER_SIZE)
                        var read: Int
                        var downloaded = 0L
                        var lastPct = -1
                        while (input.read(buf).also { read = it } != -1) {
                            output.write(buf, 0, read)
                            downloaded += read
                            if (onProgress != null && total > 0L) {
                                val pct = ((downloaded * 100) / total).toInt()
                                if (pct != lastPct && (pct == 100 || pct - lastPct >= 2)) {
                                    lastPct = pct
                                    val d = downloaded
                                    mainHandler.post { onProgress(d, total) }
                                }
                            }
                        }
                    }
                }
                complete = files.isCompleteDownload(out, total)
                return if (complete) out else null
            } finally {
                if (!complete) files.discardDownload(out)
            }
        }
    }

    private suspend fun launchInstallOnce(
        context: Context,
        apk: File,
        checkedExpectedVersion: Int,
        allowRepeatAfterHandoff: Boolean,
    ): InstallResult {
        val key = InstallLaunchKey.checked(context.packageName, checkedExpectedVersion, apk.canonicalPath)
        val ticket = installLaunchGate.claim(key, allowRepeatAfterHandoff)
            ?: return InstallResult.DuplicateSuppressed
        return try {
            launchInstall(context, apk) { installLaunchGate.markHandedOff(ticket) }
            InstallResult.Launched
        } finally {
            installLaunchGate.releaseIfNotHandedOff(ticket)
        }
    }

    private suspend fun launchInstall(context: Context, apk: File, handedOff: () -> Unit) {
        try {
            withContext(Dispatchers.IO) {
                ApkInstaller.install(context, apk)
                // Mark inside the dispatcher block: host cancellation can discard its return value
                // even though Android already accepted the package-install session.
                handedOff()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "PackageInstaller failed, falling back to view intent", e)
            withContext(Dispatchers.Main) {
                launchLegacyInstall(context, apk)
                handedOff()
            }
        }
    }

    private fun launchLegacyInstall(context: Context, apk: File) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apk,
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val handlers = context.packageManager.queryIntentActivities(
            intent,
            PackageManager.MATCH_DEFAULT_ONLY,
        )
        if (handlers.isEmpty()) {
            throw IllegalStateException("설치 화면을 열 수 없습니다.")
        }
        for (resolve in handlers) {
            context.grantUriPermission(
                resolve.activityInfo.packageName,
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }
        val preferred = handlers.firstOrNull { resolve ->
            val pkg = resolve.activityInfo.packageName
            pkg.contains("packageinstaller", ignoreCase = true) ||
                pkg == "com.google.android.packageinstaller" ||
                pkg == "com.samsung.android.packageinstaller"
        }?.activityInfo?.packageName
        if (preferred != null) {
            intent.setPackage(preferred)
        }
        context.startActivity(intent)
    }

    /** 하위 호환: 성공 여부만 필요할 때 */
    suspend fun downloadAndInstall(context: Context, apkUrl: String): Boolean =
        when (
            downloadAndInstall(
                context,
                UpdateInfo(versionCode = 0, tagName = "", apkUrl = apkUrl),
                store = null,
            )
        ) {
            is InstallResult.Launched -> true
            else -> false
        }
}

@Serializable
data class UpdateManifest(
    val versionCode: Int = 0,
    val versionName: String = "",
    val apkFileName: String = "LotteGiants.apk",
    val notes: String = "",
)

@Serializable
private data class GithubRelease(
    @SerialName("tag_name") val tagName: String? = null,
    val body: String? = null,
    val draft: Boolean? = false,
    val prerelease: Boolean? = false,
    val assets: List<GithubAsset> = emptyList(),
)

@Serializable
private data class GithubAsset(
    val name: String = "",
    val id: Long = 0,
    @SerialName("url") val apiUrl: String = "",
    @SerialName("browser_download_url") val browserDownloadUrl: String = "",
)
