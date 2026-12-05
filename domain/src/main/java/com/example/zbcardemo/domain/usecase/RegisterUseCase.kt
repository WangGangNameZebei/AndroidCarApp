package com.example.zbcardemo.domain.usecase

import com.example.zbcardemo.domain.repository.AuthRepository
import io.reactivex.Completable

/**
 * 用例：注册账号（账号 + 密码）。
 * 先做非空校验，再交给仓库检查账号是否已存在。
 */
class RegisterUseCase(
    private val repository: AuthRepository
) {

    /**
     * 执行用例。
     *
     * @param account 账号
     * @param password 密码
     * @return 注册结果
     */
    operator fun invoke(account: String, password: String): Completable {
        val trimmedAccount = account.trim()
        return when {
            trimmedAccount.isEmpty() ->
                Completable.error(IllegalArgumentException("账号不能为空"))

            password.isEmpty() ->
                Completable.error(IllegalArgumentException("密码不能为空"))

            else -> repository.register(trimmedAccount, password)
        }
    }
}
