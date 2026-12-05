package com.example.zbcardemo.domain.model

/**
 * 本地登录会话：登录成功后由数据层生成并持久化。
 *
 * @property account 登录账号
 * @property password 登录密码（需求要求本地保存，便于修改账号时复用）
 * @property token 登录成功时按"时间戳 + 随机串"生成的令牌
 * @property userId 随机生成的用户 ID
 * @property degraded 本次登录是否走了"服务不可用降级"：仅用于 UI 提示，不写入本地会话
 */
data class AuthSession(
    val account: String,
    val password: String,
    val token: String,
    val userId: String,
    val degraded: Boolean = false
)
