package com.example.zbcardemo.domain.usecase

import com.example.zbcardemo.domain.model.AuthSession
import com.example.zbcardemo.domain.repository.AuthRepository

/**
 * 用例：读取当前登录会话（未登录返回 null）。
 * 本地 MMKV 读取是内存映射操作，可直接同步调用。
 */
class GetCurrentSessionUseCase(
    private val repository: AuthRepository
) {

    operator fun invoke(): AuthSession? = repository.getSession()
}
