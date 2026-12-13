package com.phigros.query

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.phigros.query.data.AppSettings
import com.phigros.query.data.PhigrosClient
import com.phigros.query.data.QueryResult
import com.phigros.query.data.RksPoint
import com.phigros.query.data.SettingsStore
import com.phigros.query.data.TapTapLoginClient
import com.phigros.query.data.TapTapLoginClient.TapTapAuthException
import com.phigros.query.data.UpdateChecker
import com.phigros.query.data.UpdateState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

class AppViewModel(application: Application) : AndroidViewModel(application) {

    val store = SettingsStore(application)
    private val client = PhigrosClient(application)
    private val loginClient = TapTapLoginClient()
    private var loginJob: Job? = null

    var settings by mutableStateOf(store.load())
        private set

    var agreementAccepted by mutableStateOf(store.agreementAccepted)
        private set

    fun acceptAgreement() {
        store.agreementAccepted = true
        agreementAccepted = true
    }

    var tokenInput by mutableStateOf(settings.sessionToken)
        private set

    var querying by mutableStateOf(false)
        private set

    var result by mutableStateOf<QueryResult?>(null)
        private set

    var errorMessage by mutableStateOf<String?>(null)
        private set

    var loginDialogVisible by mutableStateOf(false)
        private set

    var loginQrUrl by mutableStateOf<String?>(null)
        private set

    var loginUserCode by mutableStateOf("")
        private set

    var loginStatus by mutableStateOf("正在获取二维码…")
        private set

    var loginScanned by mutableStateOf(false)
        private set

    var loginFailed by mutableStateOf(false)
        private set

    var loginLoading by mutableStateOf(false)
        private set

    var updateState by mutableStateOf<UpdateState>(UpdateState.Hidden)
        private set

    private var updateJob: Job? = null

    init {
        viewModelScope.launch(Dispatchers.IO) {
            UpdateChecker.clearInstalledDownloads(getApplication())
        }
        if (settings.autoQuery && settings.sessionToken.isNotBlank()) {
            query()
        }
    }

    fun updateToken(value: String) {
        tokenInput = value
    }

    fun setThemeMode(mode: String) = update { it.copy(themeMode = mode) }

    fun setFontColorMode(mode: String) = update { it.copy(fontColorMode = mode) }

    fun setGlassEnabled(enabled: Boolean) = update {
        // The glass effect follows the reference app: it locks the night theme.
        if (enabled) it.copy(glassEnabled = true, themeMode = "dark") else it.copy(glassEnabled = false)
    }

    fun setGlobalServer(global: Boolean) = update { it.copy(globalServer = global) }

    fun setAutoQuery(enabled: Boolean) = update { it.copy(autoQuery = enabled) }

    fun clearToken() {
        update { it.copy(sessionToken = "") }
        tokenInput = ""
        result = null
        errorMessage = null
    }

    fun openTapTapLogin() {
        if (loginDialogVisible) return
        loginDialogVisible = true
        startTapTapLogin()
    }

    fun closeTapTapLogin() {
        loginJob?.cancel()
        loginJob = null
        loginDialogVisible = false
        loginLoading = false
    }

    fun startTapTapLogin() {
        loginJob?.cancel()
        loginQrUrl = null
        loginUserCode = ""
        loginScanned = false
        loginFailed = false
        loginStatus = "正在获取二维码…"
        loginLoading = true
        val global = settings.globalServer

        loginJob = viewModelScope.launch {
            try {
                var session: TapTapLoginClient.QrSession? = null
                var lastError: IOException? = null
                for (attempt in 0 until 3) {
                    try {
                        session = loginClient.createSession(global)
                        break
                    } catch (e: IOException) {
                        lastError = e
                        if (attempt < 2) {
                            loginStatus = "网络波动，正在重试…"
                            delay(1000L * (attempt + 1))
                        }
                    }
                }
                val ready = session ?: throw (lastError ?: IOException("TapTap 二维码获取失败"))
                loginQrUrl = ready.qrCodeUrl
                loginUserCode = ready.userCode
                loginStatus = "打开 TapTap App 扫码并确认授权"
                loginLoading = false

                var networkFailed = false
                var pollIntervalSeconds = ready.intervalSeconds
                val deadline = System.currentTimeMillis() + ready.expiresInSeconds * 1000L
                while (System.currentTimeMillis() < deadline) {
                    delay(pollIntervalSeconds * 1000L)
                    val result = try {
                        loginClient.poll(global, ready)
                    } catch (e: TapTapAuthException) {
                        loginFailed = true
                        loginStatus = e.message ?: "TapTap 授权失败"
                        break
                    } catch (e: IOException) {
                        networkFailed = true
                        loginStatus = if (loginScanned) {
                            "已扫码，网络波动，正在重试…"
                        } else {
                            "网络波动，正在重试…"
                        }
                        continue
                    }

                    when (result) {
                        is TapTapLoginClient.PollResult.Pending -> {
                            networkFailed = false
                            if (result.slowDown) {
                                pollIntervalSeconds = (pollIntervalSeconds + 5).coerceAtMost(30)
                            }
                            if (result.scanned) {
                                loginScanned = true
                                loginStatus = "已扫码，请在手机上确认"
                            }
                        }

                        is TapTapLoginClient.PollResult.Success -> {
                            completeTapTapLogin(result.sessionToken)
                            return@launch
                        }

                        is TapTapLoginClient.PollResult.Failure -> {
                            loginFailed = true
                            loginStatus = result.message
                            break
                        }
                    }
                }
                if (!loginFailed) {
                    loginFailed = true
                    loginStatus = if (networkFailed) {
                        "网络连接失败，请检查网络或 DNS 后刷新"
                    } else {
                        "二维码已过期，请刷新"
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (throwable: Throwable) {
                loginFailed = true
                loginStatus = friendlyNetworkMessage(throwable)
            } finally {
                loginLoading = false
            }
        }
    }

    private fun friendlyNetworkMessage(throwable: Throwable): String = when (throwable) {
        is UnknownHostException -> "无法解析 TapTap 域名，请检查网络或 DNS 后重试"
        is SocketTimeoutException -> "连接 TapTap 超时，请检查网络后重试"
        is SSLException -> "TapTap 安全连接失败，请稍后重试"
        is ConnectException -> "无法连接 TapTap 服务器，请检查网络后重试"
        else -> throwable.message ?: "登录失败，请检查网络后重试"
    }

    private fun completeTapTapLogin(token: String) {
        update { it.copy(sessionToken = token) }
        tokenInput = token
        loginScanned = true
        loginFailed = false
        loginStatus = "登录成功，正在查分…"
        viewModelScope.launch {
            delay(700)
            loginDialogVisible = false
            query()
        }
    }

    fun query() {
        val token = tokenInput.trim().ifBlank { settings.sessionToken }
        if (token.isBlank()) {
            errorMessage = "请先填写 TapTap Session Token"
            return
        }
        if (querying) return
        if (token != settings.sessionToken) {
            update { it.copy(sessionToken = token) }
        }
        querying = true
        errorMessage = null
        viewModelScope.launch {
            try {
                val fetched = client.query(token, settings.globalServer)
                result = recordLocalHistory(fetched)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (exception: Exception) {
                errorMessage = exception.message ?: "查分失败，请稍后重试"
            } finally {
                querying = false
            }
        }
    }

    /**
     * Appends this query's RKS to the local history and merges it with the
     * cloud-save history. TapTap only exposes the latest save, so without this
     * the home trend card would always show a single cloud save.
     */
    private fun recordLocalHistory(fetched: QueryResult): QueryResult {
        val rks = fetched.rankingScore.takeIf { it > 0.0 } ?: fetched.computedRks
        if (rks <= 0.0) return fetched

        val now = System.currentTimeMillis()
        val local = store.localRksHistory.toMutableList()
        val last = local.lastOrNull()
        if (last == null || now - last.timestamp > 2_000L) {
            local += RksPoint(now, rks)
            store.localRksHistory = local
        }
        val merged = (fetched.rksHistory + local.takeLast(500))
            .sortedBy { it.timestamp }
            .distinctBy { it.timestamp }
        return fetched.copy(rksHistory = merged)
    }

    fun checkForUpdate() {
        updateJob?.cancel()
        updateState = UpdateState.Checking
        updateJob = viewModelScope.launch {
            updateState = try {
                val info = UpdateChecker.fetchLatest()
                if (UpdateChecker.isNewer(info, BuildConfig.VERSION_CODE, BuildConfig.VERSION_NAME)) {
                    UpdateState.Available(info)
                } else {
                    UpdateState.UpToDate
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (throwable: Throwable) {
                UpdateState.Failed(throwable.message ?: "检查更新失败，请稍后重试")
            }
        }
    }

    /**
     * Silent startup check: only opens the dialog when a newer release exists
     * and the user has not ignored that exact version.
     */
    fun autoCheckForUpdate() {
        if (updateState !is UpdateState.Hidden) return
        updateJob?.cancel()
        updateJob = viewModelScope.launch {
            val info = try {
                UpdateChecker.fetchLatest()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Throwable) {
                return@launch
            }
            if (!UpdateChecker.isNewer(info, BuildConfig.VERSION_CODE, BuildConfig.VERSION_NAME)) {
                return@launch
            }
            if (info.tag == store.ignoredUpdateTag) return@launch
            updateState = UpdateState.Available(info)
        }
    }

    /** Remembers this release so the startup check stays quiet for it. */
    fun ignoreUpdate() {
        val info = (updateState as? UpdateState.Available)?.info
        if (info != null) store.ignoredUpdateTag = info.tag
        dismissUpdate()
    }

    fun dismissUpdate() {
        if (updateState is UpdateState.Downloading) {
            updateJob?.cancel()
            updateJob = null
        }
        updateState = UpdateState.Hidden
    }

    fun downloadUpdate() {
        val info = (updateState as? UpdateState.Available)?.info ?: return
        updateJob?.cancel()
        updateJob = viewModelScope.launch {
            updateState = UpdateState.Downloading(info, 0f)
            try {
                val file = UpdateChecker.download(getApplication(), info) { progress ->
                    updateState = UpdateState.Downloading(info, progress)
                }
                val valid = withContext(Dispatchers.IO) {
                    UpdateChecker.verifySignature(getApplication(), file)
                }
                updateState = if (valid) {
                    UpdateState.Ready(info, file)
                } else {
                    file.delete()
                    UpdateState.Failed("安装包签名与当前应用不一致，已阻止安装")
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (throwable: Throwable) {
                updateState = UpdateState.Failed(throwable.message ?: "下载失败，请检查网络后重试")
            }
        }
    }

    fun installUpdate() {
        val ready = updateState as? UpdateState.Ready ?: return
        runCatching { UpdateChecker.install(getApplication(), ready.file) }
            .onSuccess { updateState = UpdateState.Hidden }
            .onFailure {
                updateState = UpdateState.Failed("无法启动安装器：${it.message ?: "未知错误"}")
            }
    }

    private fun update(transform: (AppSettings) -> AppSettings) {
        val next = transform(settings)
        if (next == settings) return
        settings = next
        store.save(next)
    }
}
