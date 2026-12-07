package com.example.zbcardemo.activity.systemui_lab_activity

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.example.zbcardemo.R
import com.example.zbcardemo.base.BaseActivity
import com.example.zbcardemo.systemui.SystemUiDependency
import com.example.zbcardemo.systemui.overlay.OverlayPanelService
import com.example.zbcardemo.systemui.overlay.OverlayPanelStartable
import com.example.zbcardemo.systemui.qs.EnergyTileService
import com.example.zbcardemo.systemui.statusbar.EnergyNotifierStartable
import com.example.zbcardemo.systemui.statusbar.EnergyStatusService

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
        renderLessons()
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

            lessonContainer.addView(item)
        }
        dumpText.text = SystemUiDependency.dump()
    }

    private fun lessons(): List<LessonUi> = listOf(
        LessonUi(
            title = getString(R.string.sysui_lesson_tile_title),
            desc = getString(R.string.sysui_lesson_tile_desc),
            status = getString(R.string.sysui_lesson_tile_status),
            primaryLabel = getString(R.string.sysui_lesson_tile_copy),
            primaryAction = ::copyTileCommand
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
        LessonUi(
            title = getString(R.string.sysui_lesson_overlay_title),
            desc = getString(R.string.sysui_lesson_overlay_desc),
            status = getString(
                when {
                    !Settings.canDrawOverlays(this) -> R.string.sysui_status_overlay_denied
                    OverlayPanelService.isVisible -> R.string.sysui_status_visible
                    else -> R.string.sysui_status_hidden
                }
            ),
            primaryLabel = getString(R.string.sysui_lesson_overlay_show),
            primaryAction = ::showOverlayPanel,
            secondaryLabel = getString(R.string.sysui_lesson_overlay_hide),
            secondaryAction = ::hideOverlayPanel
        )
    )

    /** ① 磁贴不能由 App 自己添加，复制 adb 命令到终端执行 */
    private fun copyTileCommand() {
        val command = "adb shell cmd statusbar add-tile " +
            "$packageName/${EnergyTileService::class.java.name}"
        getSystemService(ClipboardManager::class.java)
            ?.setPrimaryClip(ClipData.newPlainText("sysui_tile", command))
        showMessage(R.string.sysui_tile_command_copied)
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

    /** ③ 悬浮面板：SYSTEM_ALERT_WINDOW 是特殊权限，需跳设置授权 */
    private fun showOverlayPanel() {
        if (!Settings.canDrawOverlays(this)) {
            showMessage(R.string.sysui_overlay_permission_needed)
            runCatching {
                startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:$packageName")
                    )
                )
            }
            return
        }
        SystemUiDependency.start(OverlayPanelStartable.NAME)
        renderLessonsSoon()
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
        val secondaryAction: (() -> Unit)? = null
    )

    companion object {
        /** 统一入口：侧边栏 / 通知 / QS 磁贴长按都落到这里 */
        fun intent(context: Context): Intent =
            Intent(context, SystemUiLabActivity::class.java)
    }
}
