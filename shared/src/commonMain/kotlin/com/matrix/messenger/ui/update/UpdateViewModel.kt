package com.matrix.messenger.ui.update

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.matrix.messenger.data.update.AppRelease
import com.matrix.messenger.data.update.UpdateChecker
import com.matrix.messenger.i18n.currentStrings
import com.matrix.messenger.platform.appVersionName
import com.matrix.messenger.platform.downloadReleaseAsset
import com.matrix.messenger.platform.openInstaller
import com.matrix.messenger.platform.openUrl
import com.matrix.messenger.platform.supportsDirectInstall
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class UpdateUiState(
    /** The version of the app that is running. */
    val currentVersion: String = appVersionName(),
    /** True while GitHub is asked for the latest release. */
    val isChecking: Boolean = false,
    /** The newer release of GitHub; null when there is none. */
    val release: AppRelease? = null,
    /** True when the running version is the latest one. */
    val isUpToDate: Boolean = false,
    /** True while the file of the release is downloaded. */
    val isDownloading: Boolean = false,
    /** The bytes that are already downloaded. */
    val downloadedBytes: Long = 0L,
    /** The size of the file of the release. */
    val totalBytes: Long = 0L,
    /** The path of the downloaded file. */
    val downloadedPath: String? = null,
    /** The message of the last failure. */
    val error: String? = null,
) {
    /** The progress of the download (0..1). */
    val progress: Float
        get() = if (totalBytes > 0) (downloadedBytes.toFloat() / totalBytes).coerceIn(0f, 1f) else 0f
}

/**
 * The updates of the app: it asks GitHub for the latest release and downloads it.
 *
 * The release notes and the files come from the public release API of GitHub;
 * the credentials of the account never leave the device.
 */
class UpdateViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(UpdateUiState())
    val uiState: StateFlow<UpdateUiState> = _uiState.asStateFlow()

    private val checker = UpdateChecker(appVersionName())

    /** Asks GitHub for the latest release of the app. */
    fun check() {
        if (_uiState.value.isChecking) return
        _uiState.value = _uiState.value.copy(isChecking = true, error = null)
        viewModelScope.launch {
            val release = runCatching { checker.latestRelease() }.getOrNull()
            _uiState.value = when {
                release == null -> _uiState.value.copy(
                    isChecking = false,
                    error = currentStrings.updateCheckFailed,
                )
                checker.isNewer(release) -> _uiState.value.copy(
                    isChecking = false,
                    release = release,
                    isUpToDate = false,
                )
                else -> _uiState.value.copy(
                    isChecking = false,
                    release = null,
                    isUpToDate = true,
                )
            }
        }
    }

    /** Downloads the file of the release for this platform. */
    fun download() {
        val release = _uiState.value.release ?: return
        if (_uiState.value.isDownloading) return
        val asset = release.assetFor(listOf(".apk")) ?: return
        _uiState.value = _uiState.value.copy(
            isDownloading = true,
            downloadedBytes = 0L,
            totalBytes = asset.size,
            error = null,
        )
        viewModelScope.launch {
            val path = runCatching {
                downloadReleaseAsset(asset.url, asset.name) { downloaded, total ->
                    _uiState.value = _uiState.value.copy(
                        downloadedBytes = downloaded,
                        totalBytes = if (total > 0) total else asset.size,
                    )
                }
            }.getOrNull()
            _uiState.value = _uiState.value.copy(
                isDownloading = false,
                downloadedPath = path,
                error = if (path == null) currentStrings.updateDownloadFailed else null,
            )
        }
    }

    /** Opens the installer of the downloaded file (or the page of the release). */
    fun install() {
        val path = _uiState.value.downloadedPath
        if (path != null && openInstaller(path, mimeTypeOf(path))) return
        openReleasePage()
    }

    /** Opens the page of the release in the browser. */
    fun openReleasePage() {
        _uiState.value.release?.url?.takeIf { it.isNotBlank() }?.let { openUrl(it) }
    }

    /** Whether the platform installs a downloaded package itself. */
    fun canInstallDirectly(): Boolean = supportsDirectInstall

    /** The mime type of the downloaded package. */
    private fun mimeTypeOf(path: String): String =
        if (path.endsWith(".apk", ignoreCase = true)) {
            "application/vnd.android.package-archive"
        } else {
            "application/octet-stream"
        }
}
