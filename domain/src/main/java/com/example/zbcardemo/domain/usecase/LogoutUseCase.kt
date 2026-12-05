package com.example.zbcardemo.domain.usecase

import com.example.zbcardemo.domain.repository.AuthRepository
import io.reactivex.Completable

/**
 * 用例：退出登录（清除本地会话，保留已注册账号）。
 */
class LogoutUseCase(
    private val repository: AuthRepository
) {

    operator fun invoke(): Completable = repository.logout()
}
