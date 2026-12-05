package com.example.zbcardemo.activity;

import android.content.Intent;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.Insets;
import androidx.core.view.GravityCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.drawerlayout.widget.DrawerLayout;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.example.zbcardemo.R;
import com.example.zbcardemo.activity.home_activity.ChargingStationListFragment;
import com.example.zbcardemo.activity.user_model.LoginActivity;
import com.example.zbcardemo.base.BaseActivity;
import com.example.zbcardemo.data.debug.VehicleStateSimulator;
import com.example.zbcardemo.data.di.ChargingDataModule;
import com.example.zbcardemo.domain.model.AuthSession;
import com.example.zbcardemo.shared.TemplateUiSettings;
import com.example.zbcardemo.viewmodel.AuthViewModel;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.switchmaterial.SwitchMaterial;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

/**
 * 手机端首页容器（Java 实现）：承载充电桩列表 Fragment，并提供个人中心入口。
 *
 * 未登录时先跳转登录页；登录后右上角悬浮图标打开右侧边栏，
 * 边栏内展示账号 / 用户ID / Token，可修改账号密码或退出登录。
 */
public class MainActivity extends BaseActivity {

    private AuthViewModel authViewModel;

    private DrawerLayout drawerLayout;
    private TextView tvAccount;
    private TextView tvUserId;
    private TextView tvToken;
    private TextInputEditText etNewAccount;
    private TextInputEditText etNewPassword;

    private SwitchMaterial switchSimulateRange;
    private TextInputLayout layoutSimulatedRange;
    private TextInputEditText etSimulatedRangeKm;

    private SwitchMaterial switchTemplateMap;
    private TextView tvTemplateMapHint;

    private AuthViewModel getAuthViewModel() {
        if (authViewModel == null) {
            authViewModel = new ViewModelProvider(this).get(AuthViewModel.class);
        }
        return authViewModel;
    }

    @Override
    protected int layoutId() {
        return R.layout.activity_main;
    }

    @Override
    protected void initView() {
        EdgeToEdge.enable(this);
        // 内容避让系统栏，避免列表与悬浮按钮顶到状态栏下方
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.rootContainer),
                (v, insets) -> applySystemBarInsets(v, insets));
        // 侧边栏同样避让系统栏，避免头部内容被状态栏遮挡
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.drawerUserCenter),
                (v, insets) -> applySystemBarInsets(v, insets));

        drawerLayout = findViewById(R.id.drawerLayout);
        tvAccount = findViewById(R.id.tvDrawerAccount);
        tvUserId = findViewById(R.id.tvDrawerUserId);
        tvToken = findViewById(R.id.tvDrawerToken);
        etNewAccount = findViewById(R.id.etDrawerAccount);
        etNewPassword = findViewById(R.id.etDrawerPassword);
        switchSimulateRange = findViewById(R.id.switchSimulateRange);
        layoutSimulatedRange = findViewById(R.id.layoutSimulatedRange);
        etSimulatedRangeKm = findViewById(R.id.etSimulatedRangeKm);
        switchTemplateMap = findViewById(R.id.switchTemplateMap);
        tvTemplateMapHint = findViewById(R.id.tvTemplateMapHint);

        // 悬浮个人中心图标：打开右侧边栏
        findViewById(R.id.fabUserCenter).setOnClickListener(
                v -> drawerLayout.openDrawer(GravityCompat.END));
        findViewById(R.id.btnCloseDrawer).setOnClickListener(
                v -> drawerLayout.closeDrawer(GravityCompat.END));
        findViewById(R.id.btnSaveCredentials).setOnClickListener(v -> saveCredentials());
        findViewById(R.id.btnLogout).setOnClickListener(v -> confirmLogout());
        bindSimulatedRange();
        bindTemplateMap();

        // 侧边栏打开时，返回键优先关闭侧边栏
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (drawerLayout.isDrawerOpen(GravityCompat.END)) {
                    drawerLayout.closeDrawer(GravityCompat.END);
                } else {
                    setEnabled(false);
                    getOnBackPressedDispatcher().onBackPressed();
                }
            }
        });
    }

    @Override
    protected void initData() {
        // 未登录先进入登录页
        AuthSession session = getAuthViewModel().currentSession();
        if (session == null) {
            goToLogin();
            return;
        }
        bindSession(session);

        // 重建时 FragmentManager 会自动恢复已添加的 Fragment，避免重复创建
        if (getSupportFragmentManager().findFragmentById(R.id.fragmentContainer) == null) {
            getSupportFragmentManager().beginTransaction()
                    .replace(R.id.fragmentContainer, new ChargingStationListFragment())
                    .commit();
        }
    }

    /**
     * 调试：模拟车辆续航。
     *
     * 手机端没有车辆硬件 API（CarHardwareManager 只能由 AAOS 宿主提供），
     * 因此列表的续航过滤完全靠这个开关造数，与车机端共用同一份 MMKV 开关值。
     */
    private void bindSimulatedRange() {
        VehicleStateSimulator simulator = ChargingDataModule.INSTANCE.getVehicleStateSimulator();

        switchSimulateRange.setChecked(simulator.getEnabled());
        layoutSimulatedRange.setVisibility(simulator.getEnabled() ? View.VISIBLE : View.GONE);
        etSimulatedRangeKm.setText(formatKmInput(simulator.getRangeKm()));

        switchSimulateRange.setOnCheckedChangeListener((buttonView, isChecked) -> {
            simulator.setEnabled(isChecked);
            layoutSimulatedRange.setVisibility(isChecked ? View.VISIBLE : View.GONE);
            showMessage(isChecked
                    ? R.string.debug_simulate_range_on
                    : R.string.debug_simulate_range_off);
            refreshListReachability();
        });

        // 先 setText 再监听，避免初始化时把默认值当成用户输入写回
        etSimulatedRangeKm.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable editable) {
                Float km = parseFloat(editable);
                if (km == null) {
                    return;
                }
                simulator.setRangeKm(km);
                if (simulator.getEnabled()) {
                    refreshListReachability();
                }
            }
        });
    }

    /** 开关/输入框改动后立即让列表重算（不依赖重建 Activity） */
    private void refreshListReachability() {
        Fragment fragment = getSupportFragmentManager().findFragmentById(R.id.fragmentContainer);
        if (fragment instanceof ChargingStationListFragment) {
            ((ChargingStationListFragment) fragment).applyReachability();
        }
    }

    /**
     * 模板页地图开关（与车机端共用同一份 MMKV）。
     *
     * 模板页的地图由 Car App Library 宿主绘制，宿主拿不到瓦片时只剩空白底图，
     * 所以默认用列表模板；只有确认宿主能渲染地图时才打开。
     */
    private void bindTemplateMap() {
        switchTemplateMap.setChecked(TemplateUiSettings.INSTANCE.getMapEnabled());
        renderTemplateMapHint();

        switchTemplateMap.setOnCheckedChangeListener((buttonView, isChecked) -> {
            TemplateUiSettings.INSTANCE.setMapEnabled(isChecked);
            renderTemplateMapHint();
            showMessage(isChecked
                    ? R.string.template_map_on
                    : R.string.template_map_off);
        });
    }

    private void renderTemplateMapHint() {
        tvTemplateMapHint.setText(TemplateUiSettings.INSTANCE.getMapEnabled()
                ? R.string.template_map_hint_on
                : R.string.template_map_hint_off);
    }

    /** 4.0 -> "4"、3.5 -> "3.5"，避免输入框一打开就是 "4.0" */
    private static String formatKmInput(float km) {
        return km == (int) km ? String.valueOf((int) km) : String.valueOf(km);
    }

    @Nullable
    private static Float parseFloat(@Nullable CharSequence text) {
        if (text == null) {
            return null;
        }
        try {
            return Float.parseFloat(text.toString().trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** 渲染当前登录信息，并把账号回填到修改表单 */
    private void bindSession(AuthSession session) {
        tvAccount.setText(getString(R.string.user_center_account_format, session.getAccount()));
        tvUserId.setText(getString(R.string.user_center_user_id_format, session.getUserId()));
        tvToken.setText(getString(R.string.user_center_token_format, session.getToken()));
        etNewAccount.setText(session.getAccount());
    }

    /** 保存修改：改账号 / 改密码，密码留空保持原密码 */
    private void saveCredentials() {
        subscribeOnMain(
                getAuthViewModel().updateCredentials(textOf(etNewAccount), textOf(etNewPassword)),
                updated -> {
                    bindSession(updated);
                    etNewPassword.setText("");
                    showMessage(R.string.auth_update_success);
                    drawerLayout.closeDrawer(GravityCompat.END);
                });
    }

    private void confirmLogout() {
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.auth_logout_title)
                .setMessage(R.string.auth_logout_confirm)
                .setNegativeButton(R.string.common_cancel, null)
                .setPositiveButton(R.string.common_confirm, (dialog, which) -> logout())
                .show();
    }

    /** 退出登录：登出接口成功与否（500 / 断网）都必须完成本地登出并回到登录页 */
    private void logout() {
        // 等待登出接口返回期间显示 loading（本地会话清除后 Completable 才 complete）
        subscribeOnMainLoading(getAuthViewModel().logout(),
                error -> goToLogin(),
                () -> {
                    showMessage(R.string.auth_logout_success);
                    drawerLayout.closeDrawer(GravityCompat.END);
                    goToLogin();
                });
    }

    /** 清空任务栈跳转登录页 */
    private void goToLogin() {
        startActivity(LoginActivity.intent(this)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        finish();
    }

    /** 内容 / 侧边栏统一避让系统栏 */
    private static WindowInsetsCompat applySystemBarInsets(
            @NonNull View view,
            @NonNull WindowInsetsCompat insets
    ) {
        Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
        view.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
        return insets;
    }

    private static String textOf(TextInputEditText editText) {
        return editText.getText() != null ? editText.getText().toString() : "";
    }
}
