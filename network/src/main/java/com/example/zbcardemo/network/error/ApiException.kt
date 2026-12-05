package com.example.zbcardemo.network.error

/**
 * 网络层统一异常。所有错误最终都会归一为该异常向上抛出，
 * ViewModel 只需处理一种错误类型即可。
 */
class ApiException(
    val errorCode: Int,
    override val message: String? = "请求失败"
) : RuntimeException(message) {

    object Code {
        const val HTTP = 1000        // HTTP 状态码错误
        const val NETWORK = 1001     // 网络连接失败/超时
        const val PARSE = 1002       // JSON 解析错误
        const val SSL = 1003         // 证书/SSL 错误
        const val BUSINESS = 1004    // 业务 code 非成功
        const val EMPTY_DATA = 1005  // 成功但 data 为空
        const val UNKNOWN = 10000    // 未知错误
    }
}
