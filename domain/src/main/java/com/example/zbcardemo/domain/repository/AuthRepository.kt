package com.example.zbcardemo.domain.repository

import com.example.zbcardemo.domain.model.AuthSession
import io.reactivex.Completable
import io.reactivex.Observable

/**
 * 本地账号体系仓库契约：注册 / 登录 / 修改账号密码 / 登出。
 *
 * 实现方负责会话持久化，Token 与用户 ID 在登录成功时生成；
 * 领域层不感知具体存储实现（MMKV / 网络）。
 */
interface AuthRepository {

    /** 注册新账号，账号已存在时报错 */
    fun register(account: String, password: String): Completable

    /** 登录：调用远端 auth/uc/login 校验，成功后生成本地会话并持久化 */
    fun login(account: String, password: String, countryCode: String): Observable<AuthSession>

    /** 修改账号和密码（空串表示保持原值），成功后更新本地会话 */
    fun updateCredentials(newAccount: String, newPassword: String): Observable<AuthSession>

    /** 退出登录：仅清除本地会话，已注册账号保留 */
    fun logout(): Completable

    /** 读取本地会话，未登录返回 null */
    fun getSession(): AuthSession?
}
