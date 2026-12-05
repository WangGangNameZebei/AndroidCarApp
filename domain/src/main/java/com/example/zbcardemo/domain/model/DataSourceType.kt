package com.example.zbcardemo.domain.model

/**
 * 数据来源标记，供 UI 区分"实时/缓存"展示。
 */
enum class DataSourceType {
    /** 来自网络的实时数据 */
    NETWORK,

    /** 来自本地缓存的数据 */
    CACHE
}
