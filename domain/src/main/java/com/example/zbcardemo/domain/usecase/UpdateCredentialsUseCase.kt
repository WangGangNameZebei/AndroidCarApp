package com.example.zbcardemo.domain.usecase

import com.example.zbcardemo.domain.model.AuthSession
import com.example.zbcardemo.domain.repository.AuthRepository
import io.reactivex.Observable

/**
 * 用例：修改当前登录账号的账号 / 密码。
 * 空串表示该字段保持不变；两项都为空则视为无效操作。
 */
class UpdateCredentialsUseCase(
    private val repository: AuthRepository
) {

    operator fun invoke(newAccount: String, newPassword: String): Observable<AuthSession> {
        val trimmedAccount = newAccount.trim()
        return when {
            trimmedAccount.isEmpty() && newPassword.isEmpty() ->
                Observable.error(IllegalArgumentException("请输入新的账号或密码"))

            else -> repository.updateCredentials(trimmedAccount, newPassword)
        }
    }
}
