package com.meatproxy.filemanager.data.shizuku

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import androidx.compose.runtime.Immutable
import com.meatproxy.filemanager.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import rikka.shizuku.Shizuku
import java.io.File
import java.util.Locale

enum class ShizukuStatus {
    NOT_RUNNING,
    NEEDS_PERMISSION,
    CONNECTING,
    CONNECTED
}

@Immutable
data class ShizukuAppDir(
    val id: String,
    val title: String,
    val subtitle: String,
    val path: String,
    val packageName: String,
    val isRootSection: Boolean
)

@Immutable
data class ShizukuFileEntry(
    val name: String,
    val path: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val lastModifiedMs: Long,
    val childCount: Int
)

/**
 * Singleton coordinator for Shizuku API v13:
 * - Detects Shizuku availability without crashing if Shizuku is not installed
 * - Requests permission with one tap
 * - Binds [ShizukuFileService] and automatically discovers accessible app directories
 */
object ShizukuManager {

    private const val REQUEST_CODE_SHIZUKU = 4201

    private val _status = MutableStateFlow(ShizukuStatus.NOT_RUNNING)
    val status: StateFlow<ShizukuStatus> = _status.asStateFlow()

    private val _uid = MutableStateFlow(-1)
    val uid: StateFlow<Int> = _uid.asStateFlow()

    private val _appDirs = MutableStateFlow<List<ShizukuAppDir>>(emptyList())
    val appDirs: StateFlow<List<ShizukuAppDir>> = _appDirs.asStateFlow()

    @Volatile
    private var service: IShizukuFileService? = null
    private var appContext: Context? = null
    private var listenersRegistered = false

    private val userServiceArgs by lazy {
        Shizuku.UserServiceArgs(
            ComponentName(BuildConfig.APPLICATION_ID, ShizukuFileService::class.java.name)
        )
            .daemon(false)
            .processNameSuffix("shizuku_fs")
            .debuggable(BuildConfig.DEBUG)
            .version(BuildConfig.VERSION_CODE)
    }

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            if (binder != null && binder.pingBinder()) {
                val svc = IShizukuFileService.Stub.asInterface(binder)
                service = svc
                _uid.value = runCatching { svc.uid }.getOrDefault(-1)
                _status.value = ShizukuStatus.CONNECTED
                refreshDiscoveredDirsAsync()
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            service = null
            _uid.value = -1
            if (_status.value == ShizukuStatus.CONNECTED) {
                _status.value = ShizukuStatus.NOT_RUNNING
            }
        }
    }

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        refreshStatus()
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        service = null
        _uid.value = -1
        _appDirs.value = emptyList()
        _status.value = ShizukuStatus.NOT_RUNNING
    }

    private val permissionResultListener =
        Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
            if (requestCode == REQUEST_CODE_SHIZUKU) {
                if (grantResult == PackageManager.PERMISSION_GRANTED) {
                    bindServiceIfReady()
                } else {
                    _status.value = ShizukuStatus.NEEDS_PERMISSION
                }
            }
        }

    fun init(context: Context) {
        appContext = context.applicationContext
        if (!listenersRegistered) {
            listenersRegistered = true
            runCatching {
                Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
                Shizuku.addBinderDeadListener(binderDeadListener)
                Shizuku.addRequestPermissionResultListener(permissionResultListener)
            }
        }
        refreshStatus()
    }

    fun refreshStatus() {
        val alive = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        if (!alive) {
            service = null
            _appDirs.value = emptyList()
            _status.value = ShizukuStatus.NOT_RUNNING
            return
        }
        val granted = runCatching {
            !Shizuku.isPreV11() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)

        if (!granted) {
            _status.value = ShizukuStatus.NEEDS_PERMISSION
            return
        }

        if (service?.asBinder()?.pingBinder() == true) {
            _status.value = ShizukuStatus.CONNECTED
            refreshDiscoveredDirsAsync()
        } else {
            bindServiceIfReady()
        }
    }

    fun requestPermission(): Boolean {
        val alive = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        if (!alive) {
            _status.value = ShizukuStatus.NOT_RUNNING
            return false
        }
        return runCatching {
            if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                bindServiceIfReady()
            } else {
                Shizuku.requestPermission(REQUEST_CODE_SHIZUKU)
            }
            true
        }.getOrDefault(false)
    }

    private fun bindServiceIfReady() {
        _status.value = ShizukuStatus.CONNECTING
        runCatching {
            Shizuku.bindUserService(userServiceArgs, serviceConnection)
        }.onFailure {
            _status.value = ShizukuStatus.NEEDS_PERMISSION
        }
    }

    private fun refreshDiscoveredDirsAsync() {
        val svc = service ?: return
        val ctx = appContext ?: return
        Thread {
            val raw = runCatching { svc.discoverAppDirectories() }.getOrNull() ?: return@Thread
            val pm = ctx.packageManager
            val parsed = mutableListOf<ShizukuAppDir>()
            runCatching {
                val arr = JSONArray(raw)
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val pkg = obj.optString("packageName", "")
                    val rawTitle = obj.optString("title", "")
                    val resolvedTitle = if (pkg.isNotBlank() && rawTitle == pkg) {
                        runCatching {
                            val appInfo = pm.getApplicationInfo(pkg, 0)
                            pm.getApplicationLabel(appInfo).toString()
                        }.getOrDefault(rawTitle)
                    } else {
                        rawTitle
                    }
                    parsed += ShizukuAppDir(
                        id = obj.optString("id"),
                        title = resolvedTitle,
                        subtitle = obj.optString("subtitle"),
                        path = obj.optString("path"),
                        packageName = pkg,
                        isRootSection = obj.optBoolean("isRootSection", false)
                    )
                }
            }
            _appDirs.value = parsed
        }.start()
    }

    suspend fun listDirectory(path: String): List<ShizukuFileEntry> = withContext(Dispatchers.IO) {
        val svc = service ?: return@withContext emptyList()
        val raw = runCatching { svc.listDirectory(path) }.getOrNull() ?: return@withContext emptyList()
        val out = mutableListOf<ShizukuFileEntry>()
        runCatching {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                out += ShizukuFileEntry(
                    name = obj.optString("name"),
                    path = obj.optString("path"),
                    isDirectory = obj.optBoolean("isDir", false),
                    sizeBytes = obj.optLong("size", 0L),
                    lastModifiedMs = obj.optLong("lastModified", 0L),
                    childCount = obj.optInt("childCount", 0)
                )
            }
        }
        out.sortedWith(
            compareByDescending<ShizukuFileEntry> { it.isDirectory }
                .thenBy { it.name.lowercase(Locale.US) }
        )
    }

    suspend fun createDirectory(path: String): Boolean = withContext(Dispatchers.IO) {
        runCatching { service?.createDirectory(path) == true }.getOrDefault(false)
    }

    suspend fun deletePath(path: String): Boolean = withContext(Dispatchers.IO) {
        runCatching { service?.deletePath(path) == true }.getOrDefault(false)
    }

    suspend fun renamePath(src: String, dst: String): Boolean = withContext(Dispatchers.IO) {
        runCatching { service?.renamePath(src, dst) == true }.getOrDefault(false)
    }

    suspend fun copyFileToLocal(srcPath: String, destFile: File): Boolean = withContext(Dispatchers.IO) {
        runCatching { service?.copyFile(srcPath, destFile.absolutePath) == true }.getOrDefault(false)
    }
}
