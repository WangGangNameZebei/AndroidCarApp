package com.example.zbcardemo.network.model

/**
 * 登录请求体：POST auth/uc/login 的 JSON 参数
 * {"userName":"13800000000","password":"123456","countryCode":"86"}
 */
data class LoginRequest(
    val userName: String,
    val password: String,
    val countryCode: String
)
