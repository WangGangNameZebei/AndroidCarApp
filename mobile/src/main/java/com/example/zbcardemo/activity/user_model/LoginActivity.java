package com.example.zbcardemo.activity.user_model;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.view.View;

import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.lifecycle.ViewModelProvider;

import com.example.zbcardemo.R;
import com.example.zbcardemo.activity.MainActivity;
import com.example.zbcardemo.base.BaseActivity;
import com.example.zbcardemo.viewmodel.AuthViewModel;
import com.google.android.material.textfield.TextInputEditText;

/**
 * 登录页（Java 实现）：账号 + 密码。
 *
 * 登录成功后由数据层按"时间戳 + 随机串"生成 Token / 用户 ID 并写入本地会话，
 * 随后清空任务栈进入首页；未注册可跳转 {@link RegisterActivity}，注册成功自动回填账号。
 */
public class LoginActivity extends BaseActivity {

    private AuthViewModel viewModel;

    private TextInputEditText etAccount;
    private TextInputEditText etPassword;

    /** 注册页回传账号，自动回填到登录表单 */
    private final ActivityResultLauncher<Intent> registerLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                if (result.getResultCode() != Activity.RESULT_OK || result.getData() == null) {
                    return;
                }
                String account = result.getData().getStringExtra(RegisterActivity.EXTRA_ACCOUNT);
                if (account != null) {
                    etAccount.setText(account);
                    etPassword.setText("");
                    etPassword.requestFocus();
                }
            });

    public static Intent intent(Context context) {
        return new Intent(context, LoginActivity.class);
    }

    private AuthViewModel getViewModel() {
        if (viewModel == null) {
            viewModel = new ViewModelProvider(this).get(AuthViewModel.class);
        }
        return viewModel;
    }

    @Override
    protected int layoutId() {
        return R.layout.activity_login;
    }

    @Override
    protected void initView() {
        EdgeToEdge.enable(this); // 启用边缘到边缘布局
        // 内容避让系统栏
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.loginRoot),
                (v, insets) -> applySystemBarInsets(v, insets));

        etAccount = findViewById(R.id.etLoginAccount);
        etPassword = findViewById(R.id.etLoginPassword);

        findViewById(R.id.btnLogin).setOnClickListener(v -> login());
        findViewById(R.id.btnGoRegister).setOnClickListener(
                v -> registerLauncher.launch(RegisterActivity.intent(this)));
    }

    private void login() {
        // 参数校验由 LoginUseCase 统一负责（账号/密码为空会以 onError 返回）
        // 登录接口为网络请求：等待期间显示全屏 loading，成功/失败后自动关闭
        subscribeOnMainLoading(
                getViewModel().login(textOf(etAccount), textOf(etPassword)),
                error -> {
                    if (error instanceof IllegalArgumentException) {
                        // LoginUseCase 参数校验失败（如"账号不能为空"）：直接提示，停留登录页
                        showMessage(error.getMessage() != null
                                ? error.getMessage()
                                : getString(R.string.common_request_failed));
                    } else {
                        // 其它异常：结果不重要，继续进入首页
                        showMessage("接口调用失败, 示例使用");
                        startActivity(new Intent(this, MainActivity.class)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                        | Intent.FLAG_ACTIVITY_CLEAR_TASK));
                    }
                },
                session -> {
                    // 服务不可用时数据层已降级为本地登录，用不同文案提示
                    showMessage(session.getDegraded()
                            ? R.string.login_degraded : R.string.login_success);
                    // 清空任务栈进入首页，避免登录页残留在返回栈
                    startActivity(new Intent(this, MainActivity.class)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                    | Intent.FLAG_ACTIVITY_CLEAR_TASK));
                });
    }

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
