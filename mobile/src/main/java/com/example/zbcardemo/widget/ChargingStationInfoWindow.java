package com.example.zbcardemo.widget;

import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.Marker;
import org.osmdroid.views.overlay.infowindow.MarkerInfoWindow;

/**
 * 充电站地图气泡（Java 实现）：展示站点名称与空闲情况，点击气泡进入详情页。
 *
 * osmdroid 核心库的 Marker 只接受 {@link MarkerInfoWindow} 类型的气泡，且不提供点击回调
 * （setOnInfoWindowClickListener 是 bonuspack 扩展的 API）。因此继承 {@link MarkerInfoWindow}，
 * 复用库内置的 bonuspack_bubble 布局（标题/描述由父类 onOpen 填充），
 * 在 onOpen 时给气泡 View 挂点击事件。
 */
public class ChargingStationInfoWindow extends MarkerInfoWindow {

    /** 气泡点击回调：由页面决定点击后跳转哪个详情页 */
    public interface OnBubbleClickListener {
        void onBubbleClick(@NonNull Marker marker);
    }

    private final OnBubbleClickListener onBubbleClick;

    public ChargingStationInfoWindow(
            @NonNull MapView mapView,
            @NonNull OnBubbleClickListener onBubbleClick
    ) {
        super(org.osmdroid.library.R.layout.bonuspack_bubble, mapView);
        this.onBubbleClick = onBubbleClick;
    }

    @Override
    public void onOpen(@Nullable Object item) {
        // 父类负责填充 bubble_title / bubble_description / bubble_image
        super.onOpen(item);

        if (!(item instanceof Marker)) {
            return;
        }
        Marker marker = (Marker) item;
        View bubble = getView();
        if (bubble == null) {
            return;
        }
        // 内置布局右上角"更多"箭头默认隐藏，这里显示出来提示气泡可点击
        View moreInfo = bubble.findViewById(org.osmdroid.library.R.id.bubble_moreinfo);
        if (moreInfo != null) {
            moreInfo.setVisibility(View.VISIBLE);
        }
        bubble.setOnClickListener(v -> {
            close();
            onBubbleClick.onBubbleClick(marker);
        });
    }
}
