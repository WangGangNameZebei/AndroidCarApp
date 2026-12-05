package com.example.zbcardemo.data.local

import com.example.zbcardemo.domain.model.AuthSession
import com.example.zbcardemo.utils.storage.KV
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

/**
 * 本地账号存储：已注册账号表 + 当前登录会话（账号 / 密码 / Token / 用户 ID）。
 *
 * 全部通过 MMKV（[KV]）持久化：
 * - 账号表以 JSON 字符串保存 account -> password 映射，支持注册多个账号；
 * - 会话按四个独立 key 保存，与需求"账号、密码、Token、ID 都本地保存"一一对应。
 */
class AuthLocalDataSource(private val gson: Gson) {

    /** 读取已注册账号表（account -> password） */
    fun loadAccounts(): MutableMap<String, String> {
        val json = KV.getString(KEY_ACCOUNTS) ?: return mutableMapOf()
        return runCatching {
            gson.fromJson<Map<String, String>>(json, ACCOUNTS_TYPE).toMutableMap()
        }.getOrElse { mutableMapOf() }
    }

    fun saveAccounts(accounts: Map<String, String>) {
        KV.putString(KEY_ACCOUNTS, gson.toJson(accounts))
    }

    /** 读取当前会话；四项缺一即视为未登录 */
    fun loadSession(): AuthSession? {
        val account = KV.getString(KEY_ACCOUNT) ?: return null
        val password = KV.getString(KEY_PASSWORD) ?: return null
        val token = KV.getString(KEY_TOKEN) ?: return null
        val userId = KV.getString(KEY_USER_ID) ?: return null
        return AuthSession(account, password, token, userId)
    }

    fun saveSession(session: AuthSession) {
        KV.putString(KEY_ACCOUNT, session.account)
        KV.putString(KEY_PASSWORD, session.password)
        KV.putString(KEY_TOKEN, session.token)
        KV.putString(KEY_USER_ID, session.userId)
    }

    /** 退出登录：只清除会话，不动已注册账号表 */
    fun clearSession() {
        KV.removeKeys(arrayOf(KEY_ACCOUNT, KEY_PASSWORD, KEY_TOKEN, KEY_USER_ID))
    }

    private companion object {
        const val KEY_ACCOUNTS = "auth_accounts"
        const val KEY_ACCOUNT = "auth_account"
        const val KEY_PASSWORD = "auth_password"
        const val KEY_TOKEN = "auth_token"
        const val KEY_USER_ID = "auth_user_id"

        val ACCOUNTS_TYPE = object : TypeToken<Map<String, String>>() {}.type
    }
}
