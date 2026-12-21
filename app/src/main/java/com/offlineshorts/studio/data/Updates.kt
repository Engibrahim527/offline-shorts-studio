package com.offlineshorts.studio.data

import com.offlineshorts.studio.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Asks the project website which version is the newest (version.json is written by CI on every push). */
object Updates {
    data class Latest(val version: String, val page: String) {
        val apk get() = page + "app-release.apk?v=$version"
    }

    suspend fun check(): Latest? = withContext(Dispatchers.IO) {
        runCatching {
            val c = URL(BuildConfig.UPDATE_URL + "version.json?t=" + System.currentTimeMillis()).openConnection() as HttpURLConnection
            c.connectTimeout = 8000
            c.readTimeout = 8000
            c.useCaches = false
            val v = c.inputStream.use { JSONObject(String(it.readBytes())) }.optString("version")
            c.disconnect()
            if (newer(v, BuildConfig.VERSION_NAME)) Latest(v, BuildConfig.UPDATE_URL) else null
        }.getOrNull()
    }

    /** "1.10.0" > "1.9.2" */
    fun newer(a: String, b: String): Boolean {
        val x = a.split(".").map { it.toIntOrNull() ?: 0 }
        val y = b.split(".").map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(x.size, y.size)) {
            val d = x.getOrElse(i) { 0 } - y.getOrElse(i) { 0 }
            if (d != 0) return d > 0
        }
        return false
    }
}
