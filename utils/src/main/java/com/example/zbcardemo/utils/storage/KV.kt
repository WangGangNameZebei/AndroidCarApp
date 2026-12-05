package com.example.zbcardemo.utils.storage

import android.content.Context
import android.os.Parcelable
import com.tencent.mmkv.MMKV

/**
 * MMKV 统一封装。默认使用 MMKV 的 default 实例。
 * 复杂对象可通过 [putParcelable]/[getParcelable] 存取。
 *
 * 注意：MMKV 需先初始化，本模块已通过 [MMKVInitProvider] 自动完成，
 * 如需指定自定义目录，可显式调用 [initialize]。
 */
object KV {

    private val default: MMKV
        get() = MMKV.defaultMMKV()

    /** 可选：自定义根目录初始化（返回 MMKV 存储根路径） */
    fun initialize(context: Context, rootDir: String? = null): String =
        MMKV.initialize(context.applicationContext, rootDir)

    /** 获取一个自定义多实例（不同业务隔离） */
    fun mmkv(
        mmapID: String,
        cryptKey: String? = null,
        mode: Int = MMKV.SINGLE_PROCESS_MODE
    ): MMKV = MMKV.mmkvWithID(mmapID, mode, cryptKey)

    // ===== String =====
    fun putString(key: String, value: String?) = default.encode(key, value)
    fun getString(key: String, defaultValue: String? = null): String? =
        default.decodeString(key, defaultValue)

    // ===== Int / Long / Float / Boolean =====
    fun putInt(key: String, value: Int) = default.encode(key, value)
    fun getInt(key: String, defaultValue: Int = 0): Int = default.decodeInt(key, defaultValue)

    fun putLong(key: String, value: Long) = default.encode(key, value)
    fun getLong(key: String, defaultValue: Long = 0L): Long = default.decodeLong(key, defaultValue)

    fun putFloat(key: String, value: Float) = default.encode(key, value)
    fun getFloat(key: String, defaultValue: Float = 0f): Float = default.decodeFloat(key, defaultValue)

    fun putBoolean(key: String, value: Boolean) = default.encode(key, value)
    fun getBoolean(key: String, defaultValue: Boolean = false): Boolean =
        default.decodeBool(key, defaultValue)

    // ===== StringSet / bytes =====
    fun putStringSet(key: String, value: Set<String>) = default.encode(key, value)
    fun getStringSet(key: String): Set<String>? = default.decodeStringSet(key)?.toSet()

    fun putBytes(key: String, value: ByteArray) = default.encode(key, value)
    fun getBytes(key: String): ByteArray? = default.decodeBytes(key)

    // ===== 对象（Parcelable）=====
    fun putParcelable(key: String, value: Parcelable?) = default.encode(key, value)
    fun <T : Parcelable> getParcelable(key: String, clazz: Class<T>): T? =
        default.decodeParcelable(key, clazz)

    // ===== 通用操作 =====
    operator fun contains(key: String): Boolean = default.contains(key)
    fun remove(key: String) = default.removeValueForKey(key)
    fun removeKeys(keys: Array<String>) = default.removeValuesForKeys(keys)
    fun clear() = default.clearAll()

    /** 获取所有 key */
    fun allKeys(): Array<String>? = default.allKeys()
}
