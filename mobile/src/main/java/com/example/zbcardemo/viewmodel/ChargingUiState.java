package com.example.zbcardemo.viewmodel;

import com.example.zbcardemo.domain.model.ChargingStationEntity;

import java.util.List;

/**
 * 充电桩页面的单一 UI 状态（ViewModel -> View 的不可变快照）。
 *
 * 对应 Kotlin sealed class 的 Java 写法：私有构造 + 静态内部子类。
 */
public abstract class ChargingUiState {

    private ChargingUiState() {
    }

    /** 加载中（无数据快照） */
    public static final class Loading extends ChargingUiState {

        public static final Loading INSTANCE = new Loading();

        private Loading() {
        }
    }

    /** 加载成功 */
    public static final class Success extends ChargingUiState {

        private final List<ChargingStationEntity> stations;
        private final boolean fromCache;

        public Success(List<ChargingStationEntity> stations) {
            this(stations, false);
        }

        public Success(List<ChargingStationEntity> stations, boolean fromCache) {
            this.stations = stations;
            this.fromCache = fromCache;
        }

        public List<ChargingStationEntity> getStations() {
            return stations;
        }

        public boolean isFromCache() {
            return fromCache;
        }
    }

    /** 加载失败 */
    public static final class Error extends ChargingUiState {

        private final String message;

        public Error(String message) {
            this.message = message;
        }

        public String getMessage() {
            return message;
        }
    }
}
