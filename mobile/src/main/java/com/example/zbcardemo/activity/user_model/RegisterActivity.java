package com.example.zbcardemo.activity.user_model;

import android.content.Context;
import android.content.Intent;
import android.view.View;

import androidx.activity.EdgeToEdge;
import androidx.annotation.NonNull;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.lifecycle.ViewModelProvider;

import com.example.zbcardemo.R;
import com.example.zbcardemo.base.BaseActivity;
import com.example.zbcardemo.viewmodel.AuthViewModel;
import com.google.android.material.textfield.TextInputEditText;

/**
 * 注册页（Java 实现）：账号 + 密码 + 确认密码。
 *
 * 注册成功后回到登录页，并通过 {@link #EXTRA_ACCOUNT} 回传账号自动回填。
 */
public class RegisterActivity extends BaseActivity {

    public static final String EXTRA_ACCOUNT = "extra_account";

    private AuthViewModel viewModel;

    private TextInputEditText etAccount;
    private TextInputEditText etPassword;
    private TextInputEditText etConfirmPassword;

    public static Intent intent(Context context) {
        return new Intent(context, RegisterActivity.class);
    }

    private AuthViewModel getViewModel() {
        if (viewModel == null) {
            viewModel = new ViewModelProvider(this).get(AuthViewModel.class);
        }
        return viewModel;
    }

    @Override
    protected int layoutId() {
        return R.layout.activity_register;
    }

    @Override
    protected void initView() {
        EdgeToEdge.enable(this);
        // 内容避让系统栏
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.registerRoot),
                (v, insets) -> applySystemBarInsets(v, insets));

        etAccount = findViewById(R.id.etRegisterAccount);
        etPassword = findViewById(R.id.etRegisterPassword);
        etConfirmPassword = findViewById(R.id.etRegisterConfirmPassword);

        findViewById(R.id.btnRegister).setOnClickListener(v -> register());
        findViewById(R.id.btnGoLogin).setOnClickListener(v -> finish());
    }

    private void register() {
        String account = textOf(etAccount);
        String password = textOf(etPassword);
        String confirmPassword = textOf(etConfirmPassword);

        if (!password.equals(confirmPassword)) {
            showMessage(R.string.auth_password_mismatch);
            return;
        }

        subscribeOnMain(getViewModel().register(account, password), () -> {
            showMessage(R.string.register_success);
            setResult(RESULT_OK, new Intent().putExtra(EXTRA_ACCOUNT, account.trim()));
            finish();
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
