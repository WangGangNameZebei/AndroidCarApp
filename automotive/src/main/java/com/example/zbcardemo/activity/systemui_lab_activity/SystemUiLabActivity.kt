package com.example.zbcardemo.activity.systemui_lab_activity

import android.Manifest
import android.app.StatusBarManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Process
import android.provider.Settings
import android.service.quicksettings.TileService
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.example.zbcardemo.R
import com.example.zbcardemo.base.BaseActivity
import com.example.zbcardemo.shared.CarEnergyMonitor
import com.example.zbcardemo.source.AutomotiveEnergySource
import com.example.zbcardemo.systemui.EnergyText
import com.example.zbcardemo.systemui.SystemUiDependency
import com.example.zbcardemo.systemui.overlay.OverlayPanelService
import com.example.zbcardemo.systemui.overlay.OverlayPanelStartable
import com.example.zbcardemo.systemui.qs.EnergyTileService
import com.example.zbcardemo.systemui.statusbar.EnergyNotifierStartable
import com.example.zbcardemo.systemui.statusbar.EnergyStatusService
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/**
 * SystemUI 实验室入口页（与 CarLauncherActivity 同级的练手页）。
 *
 * 结构对应 SystemUI 的操作台：
 * - 三张练习卡片：QS 磁贴 / 常驻通知 / 悬浮面板；
 * - 底部 dump 区：对应 adb shell dumpsys ... SystemUIService 的诊断输出；
 * - 所有启停都经 SystemUiDependency（迷你 Dependency），不直接碰 Service。
 */
class SystemUiLabActivity : BaseActivity() {

    private lateinit var lessonContainer: LinearLayout
    private lateinit var dumpText: TextView

    /** 磁贴预览的能量订阅：与 TileService 一样跟随页面生命周期 */
    private var tilePreviewMonitor: CarEnergyMonitor? = null
    private var tilePreviewSnapshot: CarEnergyMonitor.EvSnapshot? = null

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) startEnergyNotifier()
            else showMessage(R.string.sysui_notification_permission_denied)
        }

    override fun layoutId(): Int = R.layout.activity_systemui_lab

    override fun initView() {
        lessonContainer = findViewById(R.id.llSysuiLessonContainer)
        dumpText = findViewById(R.id.tvSysuiDump)
        supportActionBar?.title = getString(R.string.sysui_lab_title)
    }

    override fun onResume() {
        super.onResume()
        startTilePreviewMonitor()
        renderLessons()
    }

    override fun onPause() {
        super.onPause()
        stopTilePreviewMonitor()
    }

    /** 每次进入/操作后重建卡片，保证状态（权限/服务运行）实时刷新 */
    private fun renderLessons() {
        lessonContainer.removeAllViews()
        lessons().forEach { lesson ->
            val item = layoutInflater.inflate(R.layout.item_sysui_lesson, lessonContainer, false)
            item.findViewById<TextView>(R.id.tvSysuiLessonTitle).text = lesson.title
            item.findViewById<TextView>(R.id.tvSysuiLessonDesc).text = lesson.desc
            item.findViewById<TextView>(R.id.tvSysuiLessonStatus).text = lesson.status

            item.findViewById<Button>(R.id.btnSysuiLessonPrimary).apply {
                text = lesson.primaryLabel
                setOnClickListener { lesson.primaryAction() }
            }
            item.findViewById<Button>(R.id.btnSysuiLessonSecondary).apply {
                val label = lesson.secondaryLabel
                val action = lesson.secondaryAction
                if (label != null && action != null) {
                    text = label
                    setOnClickListener { action() }
                } else {
                    visibility = View.GONE
                }
            }

            val preview = item.findViewById<View>(R.id.llSysuiTilePreview)
            if (lesson.showTilePreview) {
                preview.visibility = View.VISIBLE
                bindTilePreview(preview)
            } else {
                preview.visibility = View.GONE
            }

            lessonContainer.addView(item)
        }
        dumpText.text = SystemUiDependency.dump()
    }

    private fun lessons(): List<LessonUi> = listOf(
        LessonUi(
            title = getString(R.string.sysui_lesson_tile_title),
            desc = getString(R.string.sysui_lesson_tile_desc),
            status = tileStatus(),
            primaryLabel = getString(R.string.sysui_lesson_tile_add),
            primaryAction = ::requestAddTile,
            secondaryLabel = getString(R.string.sysui_lesson_tile_copy),
            secondaryAction = ::copyTileCommand,
            showTilePreview = true
        ),
        LessonUi(
            title = getString(R.string.sysui_lesson_notification_title),
            desc = getString(R.string.sysui_lesson_notification_desc),
            status = getString(
                if (EnergyStatusService.isRunning) R.string.sysui_status_running
                else R.string.sysui_status_stopped
            ),
            primaryLabel = getString(R.string.sysui_lesson_notification_start),
            primaryAction = ::startEnergyNotifier,
            secondaryLabel = getString(R.string.sysui_lesson_notification_stop),
            secondaryAction = ::stopEnergyNotifier
        ),
        overlayLesson()
    )

    /** 磁贴状态：已添加时同时展示开关状态，未添加时引导一键添加 */
    private fun tileStatus(): String = if (EnergyTileService.isTileAdded(this)) {
        val guardState = getString(
            if (EnergyTileService.isGuardEnabled(this)) R.string.launcher_state_on
            else R.string.launcher_state_off
        )
        getString(R.string.sysui_lesson_tile_status_added, guardState)
    } else {
        getString(R.string.sysui_lesson_tile_status_missing)
    }

    /**
     * 磁贴预览：与真实磁贴共用同一份开关状态；
     * AAOS 原生 SystemUI 没有下拉 QS 面板，用它在页内演示磁贴的视觉效果。
     */
    private fun bindTilePreview(preview: View) {
        val enabled = EnergyTileService.isGuardEnabled(this)
        preview.findViewById<View>(R.id.llSysuiTilePreviewRow)
            .setOnClickListener { toggleTilePreview() }
        preview.findViewById<TextView>(R.id.tvSysuiTilePreviewState).text = getString(
            if (enabled) R.string.launcher_state_on else R.string.launcher_state_off
        )
        preview.findViewById<TextView>(R.id.tvSysuiTilePreviewSubtitle).text =
            tilePreviewSnapshot?.let { EnergyText.format(this, it) }
                ?: getString(R.string.launcher_energy_placeholder)
        // 只调透明度不换图：与磁贴 active/inactive 的视觉差异一致
        preview.findViewById<ImageView>(R.id.ivSysuiTilePreviewIcon).alpha =
            if (enabled) 1f else 0.45f
    }

    /** 与 TileService.onClick 同一套状态驱动模型：改状态 -> 重绘 -> 让系统刷新真实磁贴 */
    private fun toggleTilePreview() {
        EnergyTileService.setGuardEnabled(this, !EnergyTileService.isGuardEnabled(this))
        if (EnergyTileService.isTileAdded(this)) {
            runCatching {
                TileService.requestListeningState(
                    this, ComponentName(this, EnergyTileService::class.java)
                )
            }
        }
        renderLessons()
    }

    private fun startTilePreviewMonitor() {
        if (tilePreviewMonitor != null) return
        val monitor = CarEnergyMonitor(AutomotiveEnergySource(this))
        tilePreviewMonitor = monitor
        monitor.start(ContextCompat.getMainExecutor(this)) { snapshot ->
            tilePreviewSnapshot = snapshot
            // 只刷新预览副标题，避免每个能量回调都重建整页卡片
            lessonContainer.findViewById<TextView>(R.id.tvSysuiTilePreviewSubtitle)
                ?.text = EnergyText.format(this, snapshot)
        }
    }

    private fun stopTilePreviewMonitor() {
        tilePreviewMonitor?.stop()
        tilePreviewMonitor = null
    }

    private fun overlayLesson(): LessonUi {
        val granted = Settings.canDrawOverlays(this)
        return LessonUi(
            title = getString(R.string.sysui_lesson_overlay_title),
            desc = getString(R.string.sysui_lesson_overlay_desc),
            status = getString(
                when {
                    !granted -> R.string.sysui_lesson_overlay_status_denied
                    OverlayPanelService.isVisible -> R.string.sysui_status_visible
                    else -> R.string.sysui_status_hidden
                }
            ),
            primaryLabel = getString(R.string.sysui_lesson_overlay_show),
            primaryAction = ::showOverlayPanel,
            // 未授权时把副按钮腾给"复制授权命令"，否则保持"隐藏面板"
            secondaryLabel = getString(
                if (granted) R.string.sysui_lesson_overlay_hide
                else R.string.sysui_lesson_overlay_copy
            ),
            secondaryAction = if (granted) {
                { hideOverlayPanel() }
            } else {
                { showOverlayAdbDialog() }
            }
        )
    }

    /**
     * ① 通过系统 QS Placement API（Android 13+）请求把磁贴加入面板：
     * 由系统弹出确认框，添加成功后打开通知/快捷设置面板即可看到。
     */
    private fun requestAddTile() {
        val manager = getSystemService(StatusBarManager::class.java)
        val requested = manager != null && runCatching {
            manager.requestAddTileService(
                ComponentName(this, EnergyTileService::class.java),
                getString(R.string.sysui_tile_label),
                Icon.createWithResource(this, R.drawable.ic_energy),
                mainExecutor
            ) { result -> onAddTileResult(result) }
        }.isSuccess
        // 没有 SystemUI 实现或调用直接失败时，退回 adb 命令
        if (!requested) showTileAdbDialog()
    }

    private fun onAddTileResult(result: Int) {
        when {
            result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED ||
                result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED -> {
                EnergyTileService.setTileAdded(this, true)
                showMessage(
                    if (result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED)
                        R.string.sysui_tile_added else R.string.sysui_tile_already_added
                )
            }
            // 1000 起是系统错误码（包名不匹配/非前台/无 SystemUI 等）
            result >= StatusBarManager.TILE_ADD_REQUEST_ERROR_MISMATCHED_PACKAGE ->
                showTileAdbDialog()
            else -> showMessage(R.string.sysui_tile_add_cancelled)
        }
        renderLessonsSoon()
    }

    /** ① 备选：磁贴也可以交给 adb 添加（部分车机 SystemUI 不实现 Placement API） */
    private fun copyTileCommand() {
        copyAdbCommand(tileAdbCommand())
    }

    private fun tileAdbCommand(): String =
        "adb shell cmd statusbar add-tile $packageName/${EnergyTileService::class.java.name}"

    private fun showTileAdbDialog() {
        // 系统弹窗期间用户可能已经离开本页，避免用已销毁的 Activity 弹窗
        if (isFinishing || isDestroyed) return
        val command = tileAdbCommand()
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.sysui_tile_adb_title)
            .setMessage(getString(R.string.sysui_tile_adb_message, command))
            .setPositiveButton(R.string.sysui_adb_copy) { _, _ -> copyAdbCommand(command) }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    /** ② 通知：Android 13+ 需要 POST_NOTIFICATIONS 运行时权限 */
    private fun startEnergyNotifier() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            return
        }
        SystemUiDependency.start(EnergyNotifierStartable.NAME)
        showMessage(R.string.sysui_notification_started)
        renderLessonsSoon()
    }

    private fun stopEnergyNotifier() {
        SystemUiDependency.stop(EnergyNotifierStartable.NAME)
        renderLessonsSoon()
    }

    /** ③ 悬浮面板：SYSTEM_ALERT_WINDOW 是特殊权限，车机设置通常没有授权入口 */
    private fun showOverlayPanel() {
        if (!Settings.canDrawOverlays(this)) {
            showOverlayAdbDialog()
            return
        }
        SystemUiDependency.start(OverlayPanelStartable.NAME)
        renderLessonsSoon()
    }

    /** 弹窗给出可直接复制的 appops 命令（车机最可靠的授权方式） */
    private fun showOverlayAdbDialog() {
        if (isFinishing || isDestroyed) return
        val command = overlayAdbCommand()
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.sysui_overlay_adb_title)
            .setMessage(getString(R.string.sysui_overlay_adb_message, command))
            .setPositiveButton(R.string.sysui_adb_copy) { _, _ -> copyAdbCommand(command) }
            .setNeutralButton(R.string.sysui_overlay_open_settings) { _, _ ->
                openOverlaySettings()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    /** 手机/部分车机有系统设置入口时优先跳转，无入口时提示改用 adb */
    private fun openOverlaySettings() {
        val opened = runCatching {
            startActivity(
                Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                )
            )
        }.isSuccess
        if (!opened) showMessage(R.string.sysui_overlay_settings_unavailable)
        else showMessage(R.string.sysui_overlay_permission_needed)
    }

    /**
     * appops 按 user 隔离：AAOS 的 UI 用户通常是 10（user 0 是无 UI 的系统用户），
     * 不指定 --user 会把权限授给错误用户。
     */
    private fun overlayAdbCommand(): String =
        "adb shell appops set --user ${currentUserId()} $packageName SYSTEM_ALERT_WINDOW allow"

    /**
     * UserHandle.getIdentifier() 是 @SystemApi，公开 API 下没有直接取 userId 的方法；
     * AOSP 中 UserHandle.hashCode() 返回的就是 mHandle（即 userId），这里据此取当前进程用户。
     */
    private fun currentUserId(): Int = Process.myUserHandle().hashCode()

    private fun copyAdbCommand(command: String) {
        getSystemService(ClipboardManager::class.java)
            ?.setPrimaryClip(ClipData.newPlainText("sysui_adb_command", command))
        showMessage(R.string.sysui_adb_copied)
    }

    private fun hideOverlayPanel() {
        SystemUiDependency.stop(OverlayPanelStartable.NAME)
        renderLessonsSoon()
    }

    /** Service 状态在 startService 后异步生效，稍等再刷新一次卡片 */
    private fun renderLessonsSoon() {
        window.decorView.postDelayed({
            if (!isFinishing && !isDestroyed) renderLessons()
        }, 200L)
    }

    private data class LessonUi(
        val title: String,
        val desc: String,
        val status: String,
        val primaryLabel: String,
        val primaryAction: () -> Unit,
        val secondaryLabel: String? = null,
        val secondaryAction: (() -> Unit)? = null,
        /** 第 1 张卡片：展示磁贴效果预览 */
        val showTilePreview: Boolean = false
    )

    companion object {
        /** 统一入口：侧边栏 / 通知 / QS 磁贴长按都落到这里 */
        fun intent(context: Context): Intent =
            Intent(context, SystemUiLabActivity::class.java)
    }
}
