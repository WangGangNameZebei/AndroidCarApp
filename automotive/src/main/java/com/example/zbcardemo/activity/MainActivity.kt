package com.example.zbcardemo.activity

import android.content.Intent
import android.view.View
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.car.app.activity.CarAppActivity
import androidx.core.view.GravityCompat
import androidx.drawerlayout.widget.DrawerLayout
import androidx.lifecycle.ViewModelProvider
import androidx.core.widget.doAfterTextChanged
import com.example.zbcardemo.R
import com.example.zbcardemo.activity.car_info_activity.CarInfoActivity
import com.example.zbcardemo.activity.home_activity.ChargingStationListFragment
import com.example.zbcardemo.activity.systemui_lab_activity.SystemUiLabActivity
import com.example.zbcardemo.activity.user_model.LoginActivity
import com.example.zbcardemo.base.BaseActivity
import com.example.zbcardemo.data.di.ChargingDataModule
import com.example.zbcardemo.domain.model.AuthSession
import com.example.zbcardemo.shared.TemplateUiSettings
import com.example.zbcardemo.viewmodel.AuthViewModel
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.switchmaterial.SwitchMaterial
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout

/**
 * 车机端首页容器：承载充电桩列表 Fragment，并提供个人中心入口。
 *
 * 与手机端同构：未登录时先跳转登录页；登录后右上角悬浮图标打开右侧边栏，
 * 边栏内展示账号 / 用户ID / Token，可修改账号密码或退出登录。
 */
class MainActivity : BaseActivity() {

    private val authViewModel: AuthViewModel by lazy {
        ViewModelProvider(this)[AuthViewModel::class.java]
    }

    private lateinit var drawerLayout: DrawerLayout
    private lateinit var tvAccount: TextView
    private lateinit var tvUserId: TextView
    private lateinit var tvToken: TextView

    private lateinit var etNewAccount: TextInputEditText
    private lateinit var etNewPassword: TextInputEditText

    private lateinit var switchSimulateRange: SwitchMaterial
    private lateinit var layoutSimulatedRange: TextInputLayout
    private lateinit var etSimulatedRangeKm: TextInputEditText

    private lateinit var switchTemplateMap: SwitchMaterial
    private lateinit var tvTemplateMapHint: TextView

    /** 程序内回填开关状态时不重复落库 / 弹提示 */
    private var bindingTemplateMap = false

    override fun layoutId(): Int = R.layout.activity_main

    override fun initView() {
        title = getString(R.string.station_list_title)

        drawerLayout = findViewById(R.id.drawerLayout)
        tvAccount = findViewById(R.id.tvDrawerAccount)
        tvUserId = findViewById(R.id.tvDrawerUserId)
        tvToken = findViewById(R.id.tvDrawerToken)
        etNewAccount = findViewById(R.id.etDrawerAccount)
        etNewPassword = findViewById(R.id.etDrawerPassword)
        switchSimulateRange = findViewById(R.id.switchSimulateRange)
        layoutSimulatedRange = findViewById(R.id.layoutSimulatedRange)
        etSimulatedRangeKm = findViewById(R.id.etSimulatedRangeKm)
        switchTemplateMap = findViewById(R.id.switchTemplateMap)
        tvTemplateMapHint = findViewById(R.id.tvTemplateMapHint)

        // 悬浮个人中心图标：打开右侧边栏
        findViewById<View>(R.id.fabUserCenter).setOnClickListener {
            drawerLayout.openDrawer(GravityCompat.END)
        }
        findViewById<View>(R.id.btnCloseDrawer).setOnClickListener {
            drawerLayout.closeDrawer(GravityCompat.END)
        }
        findViewById<TextView>(R.id.buOpenCarInfo).setOnClickListener { goToCarInfoActivity() }
        findViewById<View>(R.id.btnOpenSystemUiLab).setOnClickListener { openSystemUiLab() }
        findViewById<MaterialButton>(R.id.btnSaveCredentials).setOnClickListener { saveCredentials() }
        findViewById<MaterialButton>(R.id.btnLogout).setOnClickListener { confirmLogout() }
        // 模板页不会被桌面图标拉起（桌面只命中带 LAUNCHER 的 MainActivity），单独给个入口
        findViewById<MaterialButton>(R.id.btnOpenCarTemplate).setOnClickListener { openCarTemplateEntry() }
        bindSimulatedRange()
        bindTemplateMap()

        // 侧边栏打开时，返回键优先关闭侧边栏
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (drawerLayout.isDrawerOpen(GravityCompat.END)) {
                    drawerLayout.closeDrawer(GravityCompat.END)
                } else {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                }
            }
        })
    }

    override fun initData() {
        // 未登录先进入登录页
        val session = authViewModel.currentSession()
        if (session == null) {
            goToLogin()
            return
        }
        bindSession(session)

        // 重建时 FragmentManager 会自动恢复已添加的 Fragment，避免重复创建
        if (supportFragmentManager.findFragmentById(R.id.fragmentContainer) == null) {
            supportFragmentManager.beginTransaction()
                .replace(R.id.fragmentContainer, ChargingStationListFragment()).commit()
        }
    }

    /**
     * 车机端其实有两套 UI，而桌面图标只会命中其中一个：
     * - MainActivity：原生页（osmdroid 地图 + RecyclerView 列表）；
     * - CarAppActivity：Car App Library 模板页（:shared 的 StationListScreen / StationDetailScreen）。
     * 模板页不会被桌面图标直接拉起，所以这里补一个显式入口，方便在车机上对比两套 UI。
     */
    private fun openCarTemplateEntry() {
        runCatching { startActivity(Intent(this, CarAppActivity::class.java)) }.onFailure {
                showMessage("无法打开车机模板页：${it.message ?: "当前环境不支持模板宿主"}")
            }
    }

    /**
     * 调试：模拟车辆续航。
     *
     * 模拟器 / Android Auto 拿不到真实续航（VHAL 无 EV_RANGE_REMAINING_METERS，
     * Android Auto 没有硬件 API），打开后模板页才能演示「可达 X km + 过滤」。
     */
    private fun bindSimulatedRange() {
        val simulator = ChargingDataModule.vehicleStateSimulator

        switchSimulateRange.isChecked = simulator.enabled
        layoutSimulatedRange.visibility = if (simulator.enabled) View.VISIBLE else View.GONE
        etSimulatedRangeKm.setText(formatKmInput(simulator.rangeKm))

        switchSimulateRange.setOnCheckedChangeListener { _, checked ->
            simulator.setEnabled(checked)
            layoutSimulatedRange.visibility = if (checked) View.VISIBLE else View.GONE
            showMessage(
                if (checked) R.string.debug_simulate_range_on else R.string.debug_simulate_range_off
            )
            refreshListReachability()
        }

        // 输入即保存：原生列表与模板页都立即按新续航重算
        etSimulatedRangeKm.doAfterTextChanged { editable ->
            val km = editable?.toString()?.toFloatOrNull() ?: return@doAfterTextChanged
            simulator.setRangeKm(km)
            refreshListReachability()
        }
    }

    /** 侧边栏改了模拟续航后，让原生列表立即重算（与模板页同一套 CarEnergyMonitor + 过滤用例） */
    private fun refreshListReachability() {
        val fragment = supportFragmentManager.findFragmentById(R.id.fragmentContainer)
        if (fragment is ChargingStationListFragment) fragment.refreshReachability()
    }

    /** 4.0 -> "4"、3.5 -> "3.5"，避免输入框一打开就是 "4.0" */
    private fun formatKmInput(km: Float): String =
        if (km == km.toInt().toFloat()) km.toInt().toString() else km.toString()

    /**
     * 模板页地图开关。
     *
     * PlaceListMapTemplate 的地图由宿主绘制，宿主拿不到瓦片时页面只剩一块空白底图，
     * 所以模板页默认用列表版；只有在宿主确实能渲染地图时才在这里打开地图版。
     */
    private fun bindTemplateMap() {
        applyTemplateMapSwitch(TemplateUiSettings.mapEnabled)
        renderTemplateMapHint()

        switchTemplateMap.setOnCheckedChangeListener { _, checked ->
            if (bindingTemplateMap) return@setOnCheckedChangeListener
            TemplateUiSettings.mapEnabled = checked
            renderTemplateMapHint()
            showMessage(
                if (checked) R.string.template_map_on else R.string.template_map_off
            )
        }
    }

    private fun applyTemplateMapSwitch(enabled: Boolean) {
        bindingTemplateMap = true
        switchTemplateMap.isChecked = enabled
        bindingTemplateMap = false
    }

    private fun renderTemplateMapHint() {
        tvTemplateMapHint.setText(
            if (TemplateUiSettings.mapEnabled) {
                R.string.template_map_hint_on
            } else {
                R.string.template_map_hint_off
            }
        )
    }

    /** 渲染当前登录信息，并把账号回填到修改表单 */
    private fun bindSession(session: AuthSession) {
        tvAccount.text = getString(R.string.user_center_account_format, session.account)
        tvUserId.text = getString(R.string.user_center_user_id_format, session.userId)
        tvToken.text = getString(R.string.user_center_token_format, session.token)
        etNewAccount.setText(session.account)
    }

    /** 保存修改：改账号 / 改密码，密码留空保持原密码 */
    private fun saveCredentials() {
        authViewModel.updateCredentials(
            newAccount = etNewAccount.text?.toString().orEmpty(),
            newPassword = etNewPassword.text?.toString().orEmpty()
        ).subscribeOnMain(onNext = { updated ->
            bindSession(updated)
            etNewPassword.setText("")
            showMessage(R.string.auth_update_success)
            drawerLayout.closeDrawer(GravityCompat.END)
        })
    }

    private fun confirmLogout() {
        MaterialAlertDialogBuilder(this).setTitle(R.string.auth_logout_title)
            .setMessage(R.string.auth_logout_confirm)
            .setNegativeButton(R.string.common_cancel, null)
            .setPositiveButton(R.string.common_confirm) { _, _ -> logout() }.show()
    }

    /** 退出登录：登出接口成功与否（500 / 断网）都必须完成本地登出并回到登录页 */
    private fun logout() {
        // 等待登出接口返回期间显示 loading（本地会话清除后 Completable 才 complete）
        authViewModel.logout().subscribeOnMainLoading(
            // 兜底：登出链异常（极端情况）也直接离开首页，不展示服务端错误干扰
            onError = { goToLogin() }, onComplete = {
                showMessage(R.string.auth_logout_success)
                drawerLayout.closeDrawer(GravityCompat.END)
                goToLogin()
            })
    }

    /** 清空任务栈跳转登录页 */
    private fun goToLogin() {
        startActivity(
            LoginActivity.intent(this)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        )
        finish()
    }

    private fun goToCarInfoActivity() {
        startActivity(CarInfoActivity.intent(this))
    }

    /** SystemUI 实验室：QS 磁贴 / 常驻通知 / 悬浮面板练习页 */
    private fun openSystemUiLab() {
        drawerLayout.closeDrawer(GravityCompat.END)
        startActivity(SystemUiLabActivity.intent(this))
    }
}
