package com.example.zbcardemo.data.repository

import android.util.Log
import com.example.zbcardemo.data.local.AuthLocalDataSource
import com.example.zbcardemo.data.remote.AuthRemoteDataSource
import com.example.zbcardemo.domain.model.AuthSession
import com.example.zbcardemo.domain.repository.AuthRepository
import com.example.zbcardemo.network.error.ExceptionHandle
import com.example.zbcardemo.network.rx.applyScheduler
import io.reactivex.Completable
import io.reactivex.Observable
import io.reactivex.schedulers.Schedulers
import java.util.UUID

/**
 * [AuthRepository] 实现：登录调用远端 auth/uc/login 做校验，注册/改密/登出作用于本地会话。
 *
 * 登录接口当前仅用于测试联调且结果不参与判断：业务成功（code 200/10200）、
 * 业务失败（如 code=500）、断网/超时/HTTP 5xx 一律直接本地登录，
 * degraded = true 仅用于 UI 提示"已使用本地登录"。
 * 本地会话仍按原本地方式生成 Token（时间戳 + 随机串）与用户 ID 并写入 MMKV（见 [AuthLocalDataSource]）。
 * 后续请求的 Authorization 头由 NetworkManager 注入（provider 动态读取本地会话）。
 */
class AuthRepositoryImpl(
    private val remote: AuthRemoteDataSource, private val local: AuthLocalDataSource
) : AuthRepository {

    override fun register(account: String, password: String): Completable = Completable.fromAction {
        val accounts = local.loadAccounts()
        if (accounts.containsKey(account)) {
            throw IllegalStateException("账号已存在，请直接登录")
        }
        accounts[account] = password
        local.saveAccounts(accounts)
    }.subscribeOn(Schedulers.io())

    override fun login(
        account: String, password: String, countryCode: String
    ): Observable<AuthSession> = remote.login(account, password, countryCode)
        // 登录接口仅用于联调：业务成功直接用本地会话；业务失败（如 code=500）也直接本地登录
        .map { response ->
            if (response.isSuccess) {
                newSession(account, password).also { local.saveSession(it) }
            } else {
                Log.w(
                    TAG,
                    "登录接口返回失败 code=${response.code}, msg=${response.message}，直接本地登录"
                )
                newSession(account, password).copy(degraded = true)
                    .also { local.saveSession(it) }
            }
        }
        // 网络异常（断网/超时/HTTP 5xx）：结果如何都不重要，一律直接本地登录
        .onErrorResumeNext { throwable: Throwable ->
            val error = ExceptionHandle.handle(throwable)
            Log.w(TAG, "登录接口不可用，直接本地登录：${error.message}", error)
            Observable.just(
                newSession(account, password).copy(degraded = true)
                    .also { local.saveSession(it) })
        }.applyScheduler() // io 线程发请求，主线程回调结果

    override fun updateCredentials(
        newAccount: String, newPassword: String
    ): Observable<AuthSession> = Observable.fromCallable {
        val current =
            local.loadSession() ?: throw IllegalStateException("登录状态已失效，请重新登录")
        val account = newAccount.ifEmpty { current.account }
        val password = newPassword.ifEmpty { current.password }

        // 同步维护账号表：换账号时移除旧账号，保证退出后可用新凭据重新登录
        val accounts = local.loadAccounts()
        if (account != current.account) {
            if (accounts.containsKey(account)) {
                throw IllegalStateException("该账号已被使用")
            }
            accounts.remove(current.account)
        }
        accounts[account] = password
        local.saveAccounts(accounts)

        current.copy(account = account, password = password).also { local.saveSession(it) }
    }.subscribeOn(Schedulers.io())

    /**
     * 退出登录：先调用登出接口并等待其返回（成功 / 500 / 断网超时都算"有返回"），
     * 返回后再统一清除本地会话——接口成功了清，失败了也清，保证一定能退出。
     * 远端结果只影响日志，不影响本地登出。
     */
    override fun logout(): Completable = Completable.defer {
        // 订阅时才读取 Token：此时本地会话仍在，登出请求可携带鉴权头
        val authorization = local.loadSession()?.token?.let { "Bearer $it" }
        remote.logout(authorization)
            .doOnNext { response ->
                if (response.isSuccess) {
                    Log.i(TAG, "远端登出成功")
                } else {
                    Log.w(
                        TAG,
                        "远端登出失败 code=${response.code}, msg=${response.message}，继续清除本地会话"
                    )
                }
            }
            // 接口异常（HTTP 500 / 断网 / 超时）：记录后继续走清除本地会话，不中断登出
            .onErrorResumeNext { throwable: Throwable ->
                val error = ExceptionHandle.handle(throwable)
                Log.w(TAG, "远端登出接口不可用：${error.message}，继续清除本地会话")
                Observable.empty()
            }
            .ignoreElements()
            // 等待接口返回后（无论成功失败）统一清本地会话
            .andThen(Completable.fromAction { local.clearSession() })
    }
        // 极端异常（如本地存储故障）也只记录日志，仍按已登出处理
        .doOnError { Log.e(TAG, "本地登出流程异常，仍按已登出处理：${it.message}", it) }
        .onErrorComplete()
        .subscribeOn(Schedulers.io())

    override fun getSession(): AuthSession? = local.loadSession()

    /** 登录成功生成本地会话：Token = 时间戳 + 随机串；用户 ID 随机（远端登录当前只做校验） */
    private fun newSession(account: String, password: String): AuthSession {
        val timestamp = System.currentTimeMillis()
        val random = UUID.randomUUID().toString().replace("-", "")
        return AuthSession(
            account = account,
            password = password,
            token = "${timestamp}_$random",
            userId = "U${random.take(10).uppercase()}"
        )
    }

    companion object {
        private const val TAG = "AuthRepository"
    }
}
