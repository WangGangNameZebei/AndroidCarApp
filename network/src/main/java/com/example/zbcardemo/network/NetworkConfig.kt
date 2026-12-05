package com.example.zbcardemo.network

/**
 * 网络层全局配置。
 * 域名、超时、开关等集中管理，方便多环境切换。
 */
object NetworkConfig {

    /** TODO 替换为真实充电桩服务域名 */
    const val BASE_URL = "http://xxxxx:9000/"

    /** TODO 根据实际情况配置超时时间 */
    const val CONNECT_TIMEOUT_SECONDS = 15L
    const val READ_TIMEOUT_SECONDS = 20L
    const val WRITE_TIMEOUT_SECONDS = 20L

    /** 失败自动重试次数（仅对幂等 GET 生效，见 RetryInterceptor） */
    const val MAX_RETRY = 2

    /** 是否打印请求日志，Release 应关闭 */
    var isLogEnable: Boolean = true
}
