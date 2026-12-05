package com.example.zbcardemo.network.error

import com.google.gson.JsonParseException
import com.google.gson.JsonSyntaxException
import org.json.JSONException
import retrofit2.HttpException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

/**
 * 将各种 Throwable 归一映射为 [ApiException]。
 */
object ExceptionHandle {

    fun handle(throwable: Throwable): ApiException {
        return when (throwable) {
            is ApiException -> throwable
            is HttpException -> {
                val code = throwable.code()
                val msg = when (code) {
                    400 -> "请求参数错误(400)"
                    401 -> "登录已过期，请重新登录(401)"
                    403 -> "没有访问权限(403)"
                    404 -> "请求地址不存在(404)"
                    in 500..599 -> "服务器异常($code)"
                    else -> "HTTP 错误($code)"
                }
                ApiException(ApiException.Code.HTTP, msg)
            }
            is SocketTimeoutException ->
                ApiException(ApiException.Code.NETWORK, "连接超时，请稍后重试")
            is ConnectException ->
                ApiException(ApiException.Code.NETWORK, "无法连接服务器，请检查网络")
            is UnknownHostException ->
                ApiException(ApiException.Code.NETWORK, "网络地址解析失败，请检查网络")
            is SSLException ->
                ApiException(ApiException.Code.SSL, "安全证书验证失败")
            is JsonParseException, is JsonSyntaxException, is JSONException ->
                ApiException(ApiException.Code.PARSE, "数据解析错误")
            else ->
                ApiException(ApiException.Code.UNKNOWN, throwable.message ?: "未知错误")
        }
    }
}
