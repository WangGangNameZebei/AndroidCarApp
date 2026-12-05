package com.example.zbcardemo.data.di

import com.example.zbcardemo.data.local.AuthLocalDataSource
import com.example.zbcardemo.data.remote.AuthRemoteDataSource
import com.example.zbcardemo.data.repository.AuthRepositoryImpl
import com.example.zbcardemo.domain.repository.AuthRepository
import com.example.zbcardemo.domain.usecase.GetCurrentSessionUseCase
import com.example.zbcardemo.domain.usecase.LoginUseCase
import com.example.zbcardemo.domain.usecase.LogoutUseCase
import com.example.zbcardemo.domain.usecase.RegisterUseCase
import com.example.zbcardemo.domain.usecase.UpdateCredentialsUseCase
import com.example.zbcardemo.network.NetworkManager
import com.example.zbcardemo.network.api.AuthApi

/**
 * 账号体系组装（轻量 ServiceLocator，与 [ChargingDataModule] 同构）。
 * 若后续引入 Hilt/Koin，可用 Module 替换本对象，调用方无需改动。
 */
object AuthDataModule {

    /** 本地账号存储复用 NetworkManager 的 Gson 实例做 JSON 序列化 */
    private val local: AuthLocalDataSource by lazy { AuthLocalDataSource(NetworkManager.gson) }

    /** 远端登录接口（auth/uc/login） */
    private val remote: AuthRemoteDataSource by lazy {
        AuthRemoteDataSource(NetworkManager.createService(AuthApi::class.java))
    }

    val repository: AuthRepository by lazy {
        // 注入 Token provider：每次请求动态读取本地会话中的 Token，登录成功后自动生效
        NetworkManager.installAuth { local.loadSession()?.token }
        AuthRepositoryImpl(remote, local)
    }

    val registerUseCase: RegisterUseCase by lazy { RegisterUseCase(repository) }
    val loginUseCase: LoginUseCase by lazy { LoginUseCase(repository) }
    val updateCredentialsUseCase: UpdateCredentialsUseCase by lazy {
        UpdateCredentialsUseCase(repository)
    }
    val logoutUseCase: LogoutUseCase by lazy { LogoutUseCase(repository) }
    val getCurrentSessionUseCase: GetCurrentSessionUseCase by lazy {
        GetCurrentSessionUseCase(repository)
    }
}
