package com.example.zbcardemo.network

import android.util.Log
import com.example.zbcardemo.network.interceptor.AuthInterceptor
import com.example.zbcardemo.network.interceptor.CommonHeaderInterceptor
import com.example.zbcardemo.network.interceptor.RetryInterceptor
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.adapter.rxjava2.RxJava2CallAdapterFactory
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

/**
 * 网络层入口。持有单例 OkHttpClient / Retrofit，负责创建 API Service。
 *
 * 使用方式（在 Repository 中）：
 *   val api = NetworkManager.createService(ChargingStationApi::class.java)
 *
 * OkHttpClient 必须全局单例：它内部维护连接池与线程池，
 * 每次 new 一个会浪费资源且无法复用 keep-alive 连接。
 */
object NetworkManager {

    /**
     * 全局共享的 Gson，配置容错策略。
     * setLenient() 放宽解析（容忍不规范 JSON）；serializeNulls() 序列化时保留 null 字段。
     * 与 Retrofit 的 Converter 共用同一实例，保证前后端行为一致。
     */
    val gson: Gson by lazy {
        GsonBuilder()
            .setLenient()
            .serializeNulls()
            .create()
    }

    /**
     * 鉴权 Token 提供者，由上层（data 层结合 :utils 的 KV）注入，避免 network 反向依赖存储实现。
     * 保存的是 provider 函数而不是拦截器实例：okHttpClient 是 lazy 单例，
     * 拦截器必须在构建时一次性添加，provider 每次请求时动态取值，installAuth 可在任意时机调用。
     */
    @Volatile
    private var tokenProvider: (() -> String?)? = null

    /**
     * 网络日志拦截器：BODY 级别打印完整请求与响应
     * （请求行 / 请求头 / 请求体，响应状态 / 响应头 / 响应体）。
     * 自定义 Logger 统一输出到 [LOG_TAG]，并按 logcat 单条上限分段，避免长 JSON 被截断。
     * 位于拦截器链最内层（见 okHttpClient 添加顺序），能打印到鉴权头等最终请求内容。
     */
    private val loggingInterceptor: HttpLoggingInterceptor by lazy {
        HttpLoggingInterceptor(object : HttpLoggingInterceptor.Logger {
            override fun log(message: String) {
                if (message.length <= LOG_CHUNK_SIZE) {
                    Log.d(LOG_TAG, message)
                } else {
                    message.chunked(LOG_CHUNK_SIZE).forEach { Log.d(LOG_TAG, it) }
                }
            }
        }).apply {
            level = if (NetworkConfig.isLogEnable) {
                HttpLoggingInterceptor.Level.BODY
            } else {
                HttpLoggingInterceptor.Level.NONE // release 可关闭，避免密码等敏感数据泄露
            }
        }
    }

    /**
     * 拦截器按添加顺序"由外到内"执行（请求顺序 = 添加顺序，响应顺序相反）：
     * CommonHeader -> Auth -> Retry -> Logging -> 真正发请求。
     */
    val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(NetworkConfig.CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(NetworkConfig.READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .writeTimeout(NetworkConfig.WRITE_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true) // 连接层失败自动重试（非 HTTP 状态码级重试）
            .addInterceptor(CommonHeaderInterceptor()) // 公共头：版本、渠道、设备信息等
            .addInterceptor(AuthInterceptor { tokenProvider?.invoke() }) // 每次请求动态读取最新 Token
            .addInterceptor(RetryInterceptor(NetworkConfig.MAX_RETRY)) // 业务级重试
            .addInterceptor(loggingInterceptor) // 请求/响应日志，release 关闭
            .build()
    }

    /**
     * 设置 Token 提供者（登录后调用；provider 内部读取本地会话即可）。
     * 传入的是"provider 函数"而不是 Token 字符串：
     * 每次请求时才取最新 Token，且 network 模块不需要知道 Token 存在哪（解耦存储实现）。
     */
    fun installAuth(provider: () -> String?) {
        tokenProvider = provider
    }

    /** 创建 API Service，默认使用 [NetworkConfig.BASE_URL]。Retrofit 通过动态代理生成接口实现 */
    fun <T> createService(serviceClass: Class<T>, baseUrl: String = NetworkConfig.BASE_URL): T {
        return buildRetrofit(baseUrl).create(serviceClass)
    }

    fun buildRetrofit(baseUrl: String): Retrofit {
        return Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(okHttpClient) // 复用全局单例，共享连接池/线程池
            .addConverterFactory(GsonConverterFactory.create(gson)) // JSON <-> 对象
            .addCallAdapterFactory(RxJava2CallAdapterFactory.create()) // 让接口能返回 Observable
            .build()
    }

    /** 日志统一 tag：Logcat 过滤 HttpLog 即可查看全部网络交互 */
    private const val LOG_TAG = "HttpLog"

    /** logcat 单条日志上限约 4KB，超长内容按该长度分段输出，避免长 JSON 被截断 */
    private const val LOG_CHUNK_SIZE = 3500
}
