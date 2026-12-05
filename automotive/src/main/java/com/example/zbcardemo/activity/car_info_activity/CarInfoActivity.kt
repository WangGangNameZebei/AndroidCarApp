package com.example.zbcardemo.activity.car_info_activity

import android.car.drivingstate.CarUxRestrictions
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.view.View
import android.widget.TextView
import androidx.core.app.ActivityCompat
import androidx.core.view.isVisible
import com.example.zbcardemo.R
import com.example.zbcardemo.base.BaseActivity
import com.example.zbcardemo.data.di.ChargingDataModule
import com.example.zbcardemo.shared.CarFormat
import com.example.zbcardemo.source.AutomotiveVehicleInfoSource
import com.example.zbcardemo.source.VehicleSnapshot
import com.example.zbcardemo.utils.manager.AppManager

/**
 * @Author W_&&_G
 * @Date 2026/12/4 13:36
 *
 * 车辆信息页：展示手机端完全拿不到的车辆数据（AAOS 平台 API 直读）。
 *
 * 三块数据：
 * 1. 车辆身份（品牌 / 型号 / 年款 / VIN）    —— VHAL INFO_* 属性（CarPropertyManager）
 * 2. 实时状态（车速 / 档位 / 里程 / 续航 / 电量）—— CarPropertyManager 订阅 VHAL
 * 3. 驾驶限制（驻车 / 行驶中受限）            —— CarUxRestrictionsManager
 *
 * 续航 / 电量沿用列表页口径：侧边栏「模拟车辆续航」开启时模拟值优先（页面显示角标）。
 */
class CarInfoActivity : BaseActivity() {

    private val source by lazy { AutomotiveVehicleInfoSource(this) }  // 车辆信息数据源

    private lateinit var tvHint: TextView  // 提示文案
    private lateinit var tvMake: TextView  // 车辆品牌
    private lateinit var tvModel: TextView  // 车辆型号
    private lateinit var tvModelYear: TextView  // 车辆年款
    private lateinit var tvVin: TextView  // 车辆 VIN
    private lateinit var tvSimBadge: TextView  // 模拟车辆数据标志
    private lateinit var tvSpeed: TextView  // 车速
    private lateinit var tvGear: TextView  // 档位
    private lateinit var tvOdometer: TextView  // 里程
    private lateinit var tvRange: TextView  // 续航
    private lateinit var tvBattery: TextView  // 电量
    private lateinit var tvUxStatus: TextView  // 驾驶状态
    private lateinit var tvUxDetail: TextView  // 驾驶状态详情

    override fun layoutId(): Int = R.layout.activity_car_info

    override fun initView() {
        title = getString(R.string.car_info_title)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)  // 启用返回按钮

        tvHint = findViewById(R.id.tvCarInfoHint)  // 提示文案
        tvMake = findViewById(R.id.tvMake)  // 车辆品牌
        tvModel = findViewById(R.id.tvModel)  // 车辆型号
        tvModelYear = findViewById(R.id.tvModelYear)  // 车辆年款
        tvVin = findViewById(R.id.tvVin)  // 车辆 VIN
        tvSimBadge = findViewById(R.id.tvSimBadge)  // 模拟车辆数据标志
        tvSpeed = findViewById(R.id.tvSpeed)  // 车速
        tvGear = findViewById(R.id.tvGear)  // 档位
        tvOdometer = findViewById(R.id.tvOdometer)  // 里程
        tvRange = findViewById(R.id.tvRange)  // 续航
        tvBattery = findViewById(R.id.tvBattery)  // 电量
        tvUxStatus = findViewById(R.id.tvUxStatus)  // 驾驶状态
        tvUxDetail = findViewById(R.id.tvUxDetail)  // 驾驶状态详情
    }

    override fun initData() {
        tvHint.text = getString(R.string.car_info_hint_loading)
        if (!startReading()) {
            // 非 AAOS：Car.createCar 失败，页面整体降级
            tvHint.visibility = View.VISIBLE
            tvHint.text = getString(R.string.car_info_hint_unsupported)
            return
        }
        ensureVehiclePermissions()
    }

    /** 订阅车辆数据；回调已由 Source 切到主线程 */
    private fun startReading(): Boolean {
        val started = source.start(mainExecutor) { snapshot -> render(snapshot) }
        if (started) tvHint.visibility = View.GONE
        return started
    }

    /**
     * 车机危险权限的运行期申请。
     * SDK 36 的公开 API 已移除 Car.requestPermissions，改走标准 ActivityCompat 流程，
     * 授予结果在 onRequestPermissionsResult 里处理。
     */
    private fun ensureVehiclePermissions() {
        val missing = VEHICLE_PERMISSIONS.filter {
            checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isEmpty()) return

        ActivityCompat.requestPermissions(
            this, missing.toTypedArray(), REQUEST_CODE_VEHICLE_PERMISSIONS
        )
    }

    /**
     * 处理车机危险权限的运行期申请结果。
     * SDK 36 的公开 API 已移除 Car.requestPermissions，改走标准 ActivityCompat 流程，
     * 授权结果在这里处理。
     */
    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != REQUEST_CODE_VEHICLE_PERMISSIONS) return
        val granted = grantResults.isNotEmpty() &&
                grantResults.all { it == PackageManager.PERMISSION_GRANTED }
        if (granted) {
            // 授权后重新订阅：之前被 SecurityException 挡掉的属性这次能读到
            source.stop()
            startReading()
        } else {
            showMessage(R.string.car_info_permission_denied)
        }
    }

    private fun render(snapshot: VehicleSnapshot) {
        if (isFinishing || isDestroyed) return  // 页面已销毁，不再更新 UI
        tvHint.visibility = View.GONE  // 隐藏提示文案
        bindIdentity(snapshot)  // 绑定车辆信息
        bindStatus(snapshot)  // 绑定车辆状态
        bindDrivingState(snapshot)  // 绑定驾驶状态
    }

    private fun bindIdentity(snapshot: VehicleSnapshot) {
        val identity = snapshot.identity
        tvMake.text = getString(R.string.car_info_make, identity.make.orUnavailable())
        tvModel.text = getString(R.string.car_info_model, identity.model.orUnavailable())
        tvModelYear.text = getString(
            R.string.car_info_model_year,
            identity.modelYear?.takeIf { it > 0 }?.toString().orUnavailable()
        )
        // VIN 需要 CAR_IDENTIFICATION（系统权限），第三方应用恒为 null，这里给出明确说明
        tvVin.text = getString(
            R.string.car_info_vin,
            identity.vin ?: getString(R.string.car_info_vin_privileged)
        )
    }

    private fun bindStatus(snapshot: VehicleSnapshot) {
        val status = snapshot.status
        tvSpeed.text = getString(
            R.string.car_info_speed,
            status.speedKmh?.let { "%.0f km/h".format(it) }.orUnavailable()
        )
        tvGear.text = getString(R.string.car_info_gear, status.gear.orUnavailable())
        tvOdometer.text = getString(
            R.string.car_info_odometer,
            status.odometerKm?.let { CarFormat.km(it.toDouble()) }.orUnavailable()
        )

        // 续航 / 电量：与列表页同一口径 —— 侧边栏模拟开关打开时模拟值优先
        val simulator = ChargingDataModule.vehicleStateSimulator
        val rangeKm = (simulator.rangeMeters ?: status.rangeMeters)?.div(1000f)
        val battery = simulator.batteryPercent ?: status.batteryPercent
        tvRange.text = getString(
            R.string.car_info_range,
            rangeKm?.let { CarFormat.km(it.toDouble()) }.orUnavailable()
        )
        tvBattery.text = getString(
            R.string.car_info_battery,
            battery?.let { "${it.toInt()}%" }.orUnavailable()
        )
        tvSimBadge.isVisible = simulator.enabled
    }

    private fun bindDrivingState(snapshot: VehicleSnapshot) {
        val ux = snapshot.ux
        when (ux.requiresDistractionOptimization) {
            null -> {
                tvUxStatus.text = getString(R.string.car_info_ux_unknown)
                tvUxDetail.isVisible = false
            }

            true -> {
                tvUxStatus.text = getString(R.string.car_info_ux_restricted)
                tvUxDetail.isVisible = true
                tvUxDetail.text = getString(
                    R.string.car_info_ux_detail,
                    describeRestrictions(ux.activeRestrictions)
                )
            }

            false -> {
                tvUxStatus.text = getString(R.string.car_info_ux_parked)
                tvUxDetail.isVisible = false
            }
        }
    }

    /** 把限制位掩码翻译成人类能看懂的文案（这是行驶中 UI 该收敛什么的依据） */
    private fun describeRestrictions(mask: Int): String {
        val labels = buildList {
            if (mask and CarUxRestrictions.UX_RESTRICTIONS_NO_KEYBOARD != 0) {
                add(getString(R.string.car_info_ux_no_keyboard))
            }
            if (mask and CarUxRestrictions.UX_RESTRICTIONS_NO_VIDEO != 0) {
                add(getString(R.string.car_info_ux_no_video))
            }
            if (mask and CarUxRestrictions.UX_RESTRICTIONS_LIMIT_CONTENT != 0) {
                add(getString(R.string.car_info_ux_limit_content))
            }
            if (mask and CarUxRestrictions.UX_RESTRICTIONS_NO_TEXT_MESSAGE != 0) {
                add(getString(R.string.car_info_ux_no_text))
            }
        }
        return if (labels.isEmpty()) {
            getString(R.string.car_info_ux_no_detail, mask.toString(16))
        } else {
            labels.joinToString("、")
        }
    }

    /**
     * 如果字符串不为空且不为空白，则返回原字符串；否则返回「暂不可用」。
     */
    private fun String?.orUnavailable(): String =
        this?.takeIf { it.isNotBlank() } ?: getString(R.string.car_info_unavailable)

    /**
     * 处理返回按钮。
     */
    override fun onSupportNavigateUp(): Boolean {
        AppManager.getAppManager().finishCurrentActivity()
        return true
    }

    override fun onDestroy() {
        super.onDestroy()
        // 跨进程订阅不释放，CarService 会继续向已销毁的页面推数据
        source.stop()
    }

    companion object {
        private const val REQUEST_CODE_VEHICLE_PERMISSIONS = 1001

        /** 车机 dangerous 权限：车速 / 总里程（第三方版）/ 电量续航（清单里需先声明） */
        private val VEHICLE_PERMISSIONS = arrayOf(
            "android.car.permission.CAR_SPEED",
            "android.car.permission.CAR_MILEAGE_3P",
            "android.car.permission.CAR_ENERGY"
        )

        fun intent(context: Context): Intent = Intent(context, CarInfoActivity::class.java)
    }
}
