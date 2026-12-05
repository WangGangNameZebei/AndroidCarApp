package com.example.zbcardemo.navigation;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;

import com.example.zbcardemo.domain.model.ChargingStationEntity;

import java.util.Arrays;
import java.util.List;

/**
 * 充电站导航调起器（Java 实现）：不依赖任何地图 SDK，通过标准/厂商 URI 调起设备上已安装的导航应用。
 *
 * 优先级：高德 > 百度 > 通用 geo（系统导航 / Google Maps 等）。
 * 返回 false 表示设备上没有可处理导航 Intent 的应用。
 */
public final class ChargingStationNavigator {

    private ChargingStationNavigator() {
    }

    public static boolean navigate(Context context, ChargingStationEntity station) {
        for (Intent intent : buildCandidates(context, station)) {
            if (intent.resolveActivity(context.getPackageManager()) != null) {
                context.startActivity(intent);
                return true;
            }
        }
        return false;
    }

    private static List<Intent> buildCandidates(Context context, ChargingStationEntity station) {
        double lat = station.getLatitude();
        double lng = station.getLongitude();
        String name = Uri.encode(station.getName());
        String pkg = context.getPackageName();
        return Arrays.asList(
                // 高德地图导航
                new Intent(
                        Intent.ACTION_VIEW,
                        Uri.parse("androidamap://navi?sourceApplication=" + pkg
                                + "&poiname=" + name + "&lat=" + lat + "&lon=" + lng
                                + "&dev=0&style=2")
                ),
                // 百度地图
                new Intent(
                        Intent.ACTION_VIEW,
                        Uri.parse("baidumap://map/direction?destination=latlng:" + lat + "," + lng
                                + "|name:" + name + "&coord_type=gcj02&mode=driving&src=" + pkg)
                ),
                // 通用地理 URI（系统导航 / Google Maps）
                new Intent(
                        Intent.ACTION_VIEW,
                        Uri.parse("geo:" + lat + "," + lng + "?q=" + lat + "," + lng + "(" + name + ")")
                )
        );
    }
}
