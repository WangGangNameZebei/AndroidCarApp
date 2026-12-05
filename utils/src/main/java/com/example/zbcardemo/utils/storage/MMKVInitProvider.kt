package com.example.zbcardemo.utils.storage

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import com.tencent.mmkv.MMKV

/**
 * 应用启动时自动初始化 MMKV，业务方无需手动调用 KV.init()。
 * 若需要自定义根目录，可在 Application 中再显式调用 [KV.initialize]。
 */
class MMKVInitProvider : ContentProvider() {

    override fun onCreate(): Boolean {
        context?.applicationContext?.let { MMKV.initialize(it) }
        return true
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor? = null

    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?
    ): Int = 0
}
