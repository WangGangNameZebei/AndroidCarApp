package com.example.zbcardemo.network.api

import com.example.zbcardemo.network.model.LoginRequest
import com.example.zbcardemo.network.response.BaseResponse
import io.reactivex.Observable
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.POST

/**
 * 账号鉴权接口。
 * 后端要求 JSON body（对应 dsmserve 中 RequestBody.create(application/json, JSONObject) 的写法），
 * 因此用 @Body 而不是 @FormUrlEncoded/@Field。
 */
interface AuthApi {

    /**
     * 用户登录（免鉴权接口，不携带 Token）。
     * 当前仅用于联调测试：只关心业务 code，data 结构尚未定型，用 Any 宽松接收，
     * 避免后端字段变化导致反序列化失败。
     */
    @POST("auth/uc/login")
    fun login(@Body body: LoginRequest): Observable<BaseResponse<Any>>

    /**
     * 用户登出（鉴权接口）。
     * 显式传入 Authorization：登出前本地会话会先被清除，
     * AuthInterceptor 的 tokenProvider 已读不到 Token，
     * 需要调用方用"退出前"的旧 Token 拼好 Bearer 头传进来。
     */
    @POST("auth/uc/logout")
    fun logout(@Header("Authorization") authorization: String?): Observable<BaseResponse<Any>>
}
