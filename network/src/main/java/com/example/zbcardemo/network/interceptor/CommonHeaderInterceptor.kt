package com.example.zbcardemo.network.interceptor

import okhttp3.Interceptor
import okhttp3.Response

/**
 * 公共请求头：设备信息、客户端版本、内容协商等，所有请求统一携带。
 */
class CommonHeaderInterceptor(
    private val extraHeaders: Map<String, String> = emptyMap()
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request().newBuilder()
            .header("Accept", "application/json")
            .header("Client-Platform", "android")
            .header("Client-Version", "1.0.0")
        extraHeaders.forEach { (key, value) -> request.header(key, value) }
        return chain.proceed(request.build())
    }
}
