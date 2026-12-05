package com.example.zbcardemo.viewmodel

import com.example.zbcardemo.domain.model.ChargingStationEntity

/**
 * 充电桩页面的单一 UI 状态（ViewModel -> View 的不可变快照）。
 */
sealed class ChargingUiState {

    object Loading : ChargingUiState()

    data class Success(
        val stations: List<ChargingStationEntity>,
        val fromCache: Boolean = false
    ) : ChargingUiState()

    data class Error(val message: String) : ChargingUiState()
}
