package com.example.zbcardemo.data.remote

import com.example.zbcardemo.network.api.AuthApi
import com.example.zbcardemo.network.model.LoginRequest
import com.example.zbcardemo.network.response.BaseResponse
import io.reactivex.Observable

/**
 * 账号远端数据源：薄封装 Retrofit API，返回统一信封 [BaseResponse]。
 * 拆信封/异常归一在 Repository 中通过 network 的 Rx 扩展完成。
 */
class AuthRemoteDataSource(
    private val api: AuthApi
) {

    /**
     * 登录：POST auth/uc/login，JSON body 携带 userName / password / countryCode。
     * 返回信封中的 data 结构尚未定型，统一用 Any 接收，Repository 只消费业务 code。
     */
    fun login(
        userName: String,
        password: String,
        countryCode: String
    ): Observable<BaseResponse<Any>> =
        api.login(LoginRequest(userName, password, countryCode))

    /**
     * 登出：POST auth/uc/logout。
     * 鉴权头由调用方显式传入（Bearer xxx）：发起登出前本地会话已清除，
     * AuthInterceptor 已取不到 Token。
     */
    fun logout(authorization: String?): Observable<BaseResponse<Any>> =
        api.logout(authorization)
}
