package com.meatproxy.filemanager.data.shizuku

import android.os.Process
import androidx.annotation.Keep
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

/**
 * Shizuku UserService running in the privileged Shizuku process (UID 2000 shell or UID 0 root).
 * Provides fast, native java.io.File access to /Android/data, /Android/obb, and (on root)
 * /data/data/<package> directories such as Termux.
 */
@Keep
class ShizukuFileService : IShizukuFileService.Stub() {

    override fun destroy() {
        System.exit(0)
    }

    override fun getUid(): Int = Process.myUid()

    override fun listDirectory(path: String): String {
        val dir = File(path)
        val arr = JSONArray()
        val children = dir.listFiles() ?: return arr.toString()
        for (child in children) {
            val obj = JSONObject()
            obj.put("name", child.name)
            obj.put("path", child.absolutePath)
            obj.put("isDir", child.isDirectory)
            obj.put("size", if (child.isDirectory) 0L else child.length())
            obj.put("lastModified", child.lastModified())
            obj.put("childCount", if (child.isDirectory) (child.list()?.size ?: 0) else 0)
            arr.put(obj)
        }
        return arr.toString()
    }

    /**
     * Automatically detects accessible app directories:
     * - /storage/emulated/0/Android/data (and non-empty app folders inside)
     * - /storage/emulated/0/Android/obb
     * - On root (UID 0): Termux home (/data/data/com.termux/files/home) and other readable app homes.
     */
    override fun discoverAppDirectories(): String {
        val arr = JSONArray()
        val uid = Process.myUid()

        // 1. Always expose /Android/data and /Android/obb roots if readable
        val androidData = File("/storage/emulated/0/Android/data")
        if (androidData.exists() && androidData.canRead()) {
            val count = androidData.listFiles()?.size ?: 0
            arr.put(
                JSONObject().apply {
                    put("id", "shizuku:android_data")
                    put("title", "Android / data")
                    put("subtitle", "$count app folders")
                    put("path", androidData.absolutePath)
                    put("packageName", "")
                    put("isRootSection", true)
                }
            )
        }

        val androidObb = File("/storage/emulated/0/Android/obb")
        if (androidObb.exists() && androidObb.canRead()) {
            val count = androidObb.listFiles()?.size ?: 0
            arr.put(
                JSONObject().apply {
                    put("id", "shizuku:android_obb")
                    put("title", "Android / obb")
                    put("subtitle", "$count app folders")
                    put("path", androidObb.absolutePath)
                    put("packageName", "")
                    put("isRootSection", true)
                }
            )
        }

        // 2. If running with root Shizuku (UID 0), automatically detect Termux & popular dev/IDE homes
        if (uid == 0) {
            val termuxHome = File("/data/data/com.termux/files/home")
            if (termuxHome.exists() && termuxHome.canRead()) {
                arr.put(
                    JSONObject().apply {
                        put("id", "shizuku:termux_home")
                        put("title", "Termux")
                        put("subtitle", "/data/data/com.termux/files/home")
                        put("path", termuxHome.absolutePath)
                        put("packageName", "com.termux")
                        put("isRootSection", false)
                    }
                )
            }
        }

        // 3. Automatically surface notable non-empty app folders inside /Android/data/<pkg>/files
        val dataEntries = androidData.listFiles() ?: emptyArray()
        val notablePackages = mutableListOf<File>()
        for (pkgDir in dataEntries) {
            if (!pkgDir.isDirectory || pkgDir.name.startsWith(".")) continue
            val filesSub = File(pkgDir, "files")
            val hasContent = (filesSub.exists() && (filesSub.list()?.isNotEmpty() == true))
            if (hasContent) {
                notablePackages += pkgDir
            }
        }
        notablePackages.sortByDescending { it.lastModified() }
        for (pkgDir in notablePackages.take(12)) {
            val filesSub = File(pkgDir, "files")
            val target = if (filesSub.exists() && filesSub.canRead()) filesSub else pkgDir
            arr.put(
                JSONObject().apply {
                    put("id", "shizuku:pkg:${pkgDir.name}")
                    put("title", pkgDir.name)
                    put("subtitle", "Android/data/${pkgDir.name}")
                    put("path", target.absolutePath)
                    put("packageName", pkgDir.name)
                    put("isRootSection", false)
                }
            )
        }

        return arr.toString()
    }

    override fun createDirectory(path: String): Boolean {
        return runCatching { File(path).mkdirs() }.getOrDefault(false)
    }

    override fun deletePath(path: String): Boolean {
        return runCatching { File(path).deleteRecursively() }.getOrDefault(false)
    }

    override fun renamePath(srcPath: String, dstPath: String): Boolean {
        return runCatching { File(srcPath).renameTo(File(dstPath)) }.getOrDefault(false)
    }

    override fun copyFile(srcPath: String, dstPath: String): Boolean {
        return runCatching {
            val src = File(srcPath)
            val dst = File(dstPath)
            dst.parentFile?.mkdirs()
            FileInputStream(src).use { input ->
                FileOutputStream(dst).use { output ->
                    input.copyTo(output, bufferSize = 64 * 1024)
                }
            }
            true
        }.getOrDefault(false)
    }
}
