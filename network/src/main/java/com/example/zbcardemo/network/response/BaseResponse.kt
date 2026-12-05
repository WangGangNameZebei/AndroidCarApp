package com.example.zbcardemo.network.response

import com.google.gson.annotations.SerializedName

/**
 * 统一的服务端返回信封（okdsm 后端约定）。
 * code == [CODE_SUCCESS] 或 [CODE_SWITCH_ENTERPRISE] 时表示业务成功，data 才有意义；
 * 后端错误描述字段是 msg，通过 alternate 兼容原 message 命名。
 */
data class BaseResponse<T>(
    val code: Int = CODE_UNKNOWN,
    @SerializedName(value = "message", alternate = ["msg"])
    val message: String? = null,
    val data: T? = null
) {
    val isSuccess: Boolean
        get() = code == CODE_SUCCESS || code == CODE_SWITCH_ENTERPRISE

    companion object {
        const val CODE_SUCCESS = 200
        /** 登录类接口的附加成功码（后端同时视为成功） */
        const val CODE_SWITCH_ENTERPRISE = 10200
        const val CODE_UNKNOWN = -1
    }
}
