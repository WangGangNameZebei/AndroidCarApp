package com.example.zbcardemo.network.interceptor

import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException

/**
 * 简单重试拦截器：仅对幂等的 GET 请求，在遇到 IOException 时按 [maxRetry] 重试。
 * 写操作不自动重试，避免重复提交副作用。
 */
class RetryInterceptor(
    private val maxRetry: Int,
    private val retryDelayMillis: Long = 500L
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        var attempt = 0
        var lastException: IOException? = null

        while (attempt <= maxRetry) {
            try {
                return chain.proceed(request)
            } catch (e: IOException) {
                lastException = e
                if (!request.method.equals("GET", ignoreCase = true) || attempt >= maxRetry) {
                    throw e
                }
                attempt++
                try {
                    Thread.sleep(retryDelayMillis)
                } catch (interrupted: InterruptedException) {
                    Thread.currentThread().interrupt()
                    throw e
                }
            }
        }
        throw lastException ?: IOException("Retry exhausted")
    }
}
