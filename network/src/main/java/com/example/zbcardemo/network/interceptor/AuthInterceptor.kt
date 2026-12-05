package com.example.zbcardemo.network.interceptor

import okhttp3.Interceptor
import okhttp3.Response

/**
 * 鉴权拦截器。通过 [tokenProvider] 从上层获取当前登录 token，
 * network 模块本身不感知具体存储方式（依赖倒置）。
 */
class AuthInterceptor(
    private val tokenProvider: () -> String?
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        // 登录接口免鉴权：避免本地残留的旧 Token 干扰登录请求
        if (request.url.encodedPath.endsWith("/auth/uc/login")) {
            return chain.proceed(request)
        }
        val token = tokenProvider()
        val authedRequest = if (!token.isNullOrEmpty()) {
            request.newBuilder()
                .header("Authorization", "Bearer $token")
                .build()
        } else {
            request
        }
        return chain.proceed(authedRequest)
    }
}
