package com.lagradost.cloudstream3.utils

import android.content.Context
import android.content.SharedPreferences
import com.lagradost.cloudstream3.utils.AppUtils.parseJson
import com.lagradost.cloudstream3.utils.AppUtils.toJson

/**
 * Key/value storage for CloudStream extensions (logins, chosen domains, settings).
 * Same members as CloudStream's DataStore, because extensions inline calls to it.
 */
@OptIn(com.lagradost.cloudstream3.InternalAPI::class)
object DataStore {
    private const val PREFERENCES_NAME = "cloudstream_extensions"

    fun Context.getSharedPrefs(): SharedPreferences = getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    fun Context.getDefaultSharedPrefs(): SharedPreferences = getSharedPrefs()

    fun getFolderName(folder: String, path: String): String = "$folder/$path"

    fun Context.getKeys(folder: String): List<String> {
        val prefix = folder.trimEnd('/') + "/"
        return getSharedPrefs().all.keys.filter { it.startsWith(prefix) }
    }

    fun Context.containsKey(path: String): Boolean = getSharedPrefs().contains(path)

    fun Context.containsKey(folder: String, path: String): Boolean = containsKey(getFolderName(folder, path))

    fun Context.removeKey(path: String) {
        getSharedPrefs().edit().remove(path).apply()
    }

    fun Context.removeKey(folder: String, path: String) = removeKey(getFolderName(folder, path))

    fun Context.removeKeys(folder: String): Int {
        val keys = getKeys(folder)
        val editor = getSharedPrefs().edit()
        keys.forEach { editor.remove(it) }
        editor.apply()
        return keys.size
    }

    fun <T> Context.setKey(path: String, value: T) {
        runCatching { getSharedPrefs().edit().putString(path, value?.toJson()).apply() }
    }

    fun <T> Context.setKey(folder: String, path: String, value: T) = setKey(getFolderName(folder, path), value)

    fun <T : Any> Context.getKey(path: String, valueType: Class<T>): T? = try {
        getSharedPrefs().getString(path, null)?.let { parseJson(it, valueType.kotlin) }
    } catch (_: Exception) {
        null
    }

    inline fun <reified T : Any> Context.getKey(path: String, defVal: T?): T? = try {
        val json = getSharedPrefs().getString(path, null)
        if (json == null) defVal else parseJson<T>(json)
    } catch (_: Exception) {
        null
    }

    inline fun <reified T : Any> Context.getKey(path: String): T? = getKey(path, null)

    inline fun <reified T : Any> Context.getKey(folder: String, path: String): T? =
        getKey(getFolderName(folder, path), null)

    inline fun <reified T : Any> Context.getKey(folder: String, path: String, defVal: T?): T? =
        getKey(getFolderName(folder, path), defVal) ?: defVal
}
