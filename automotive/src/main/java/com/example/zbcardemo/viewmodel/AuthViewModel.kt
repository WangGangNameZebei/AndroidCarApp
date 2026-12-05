package com.example.zbcardemo.viewmodel

import androidx.lifecycle.ViewModel
import com.example.zbcardemo.data.di.AuthDataModule
import com.example.zbcardemo.domain.model.AuthSession
import com.example.zbcardemo.domain.usecase.LoginUseCase
import io.reactivex.Completable
import io.reactivex.Observable

/**
 * 车机端账号相关展示层 ViewModel：登录 / 注册 / 修改账号密码 / 登出。
 *
 * 与手机端同构，只做用例转发，参数校验与会话持久化分别由 domain / data 层负责；
 * 调用方通过 BaseActivity 的 subscribeOnMain 订阅，自动切主线程并随页面释放。
 */
class AuthViewModel : ViewModel() {

    private val registerUseCase = AuthDataModule.registerUseCase
    private val loginUseCase = AuthDataModule.loginUseCase
    private val updateCredentialsUseCase = AuthDataModule.updateCredentialsUseCase
    private val logoutUseCase = AuthDataModule.logoutUseCase
    private val getCurrentSessionUseCase = AuthDataModule.getCurrentSessionUseCase

    fun register(account: String, password: String): Completable =
        registerUseCase(account, password)

    fun login(
        account: String,
        password: String,
        countryCode: String = LoginUseCase.DEFAULT_COUNTRY_CODE
    ): Observable<AuthSession> =
        loginUseCase(account, password, countryCode)

    fun updateCredentials(newAccount: String, newPassword: String): Observable<AuthSession> =
        updateCredentialsUseCase(newAccount, newPassword)

    fun logout(): Completable = logoutUseCase()

    /** 读取当前登录会话（未登录返回 null） */
    fun currentSession(): AuthSession? = getCurrentSessionUseCase()
}
