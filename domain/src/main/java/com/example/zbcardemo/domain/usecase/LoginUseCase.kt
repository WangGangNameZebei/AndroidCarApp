package com.example.zbcardemo.domain.usecase

import com.example.zbcardemo.domain.model.AuthSession
import com.example.zbcardemo.domain.repository.AuthRepository
import io.reactivex.Observable

/**
 * 用例：账号密码登录。
 * 校验通过后调用远端登录接口，countryCode 默认 86（中国大陆）。
 */
class LoginUseCase(
    private val repository: AuthRepository
) {

    /** @JvmOverloads 保证 Java 侧（mobile 的 AuthViewModel）仍可只传账号密码 */
    @JvmOverloads
    operator fun invoke(
        account: String,
        password: String,
        countryCode: String = DEFAULT_COUNTRY_CODE
    ): Observable<AuthSession> {
        val trimmedAccount = account.trim()
        return when {
            trimmedAccount.isEmpty() ->
                Observable.error(IllegalArgumentException("账号不能为空"))

            password.isEmpty() ->
                Observable.error(IllegalArgumentException("密码不能为空"))

            else -> repository.login(trimmedAccount, password, countryCode)
        }
    }

    companion object {
        /** 默认国家区号：中国大陆 */
        const val DEFAULT_COUNTRY_CODE = "86"
    }
}
