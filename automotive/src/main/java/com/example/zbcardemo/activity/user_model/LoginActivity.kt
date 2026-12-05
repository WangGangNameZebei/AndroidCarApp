package com.example.zbcardemo.activity.user_model

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.ViewModelProvider
import com.example.zbcardemo.R
import com.example.zbcardemo.activity.MainActivity
import com.example.zbcardemo.base.BaseActivity
import com.example.zbcardemo.viewmodel.AuthViewModel
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText

/**
 * 车机端登录页：账号 + 密码。
 *
 * 登录成功后由数据层按"时间戳 + 随机串"生成 Token / 用户 ID 并写入本地会话，
 * 随后清空任务栈进入首页；未注册可跳转 [RegisterActivity]，注册成功自动回填账号。
 */
class LoginActivity : BaseActivity() {

    private val viewModel: AuthViewModel by lazy {
        ViewModelProvider(this)[AuthViewModel::class.java]
    }

    private lateinit var etAccount: TextInputEditText
    private lateinit var etPassword: TextInputEditText

    /** 注册页回传账号，自动回填到登录表单 */
    private val registerLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            result.data?.getStringExtra(RegisterActivity.EXTRA_ACCOUNT)?.let { account ->
                etAccount.setText(account)
                etPassword.setText("")
                etPassword.requestFocus()
            }
        }
    }

    override fun layoutId(): Int = R.layout.activity_login

    override fun initView() {
        title = getString(R.string.login_title)

        etAccount = findViewById(R.id.etLoginAccount)
        etPassword = findViewById(R.id.etLoginPassword)

        findViewById<MaterialButton>(R.id.btnLogin).setOnClickListener { login() }
        findViewById<MaterialButton>(R.id.btnGoRegister).setOnClickListener {
            registerLauncher.launch(RegisterActivity.intent(this))
        }
    }

    private fun login() {
        // 参数校验由 LoginUseCase 统一负责（账号/密码为空会以 onError 返回）
        // 登录接口为网络请求：等待期间显示全屏 loading，成功/失败后自动关闭
        viewModel.login(
            account = etAccount.text?.toString().orEmpty(),
            password = etPassword.text?.toString().orEmpty()
        ).subscribeOnMainLoading(onNext = {
            Log.e("LoginActivity", "登录成功")
            // 服务不可用时数据层已降级为本地登录，用不同文案提示
            showMessage(if (it.degraded) R.string.login_degraded else R.string.login_success)
            // 清空任务栈进入首页，避免登录页残留在返回栈
            startActivity(
                Intent(this, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            )
        }, onError = { error ->
            if (error is IllegalArgumentException) {
                Log.e("LoginActivity", "登录失败：${error.message}")
                // LoginUseCase 参数校验失败（如"账号不能为空"）：直接提示，停留登录页
                showMessage(error.message ?: getString(R.string.common_request_failed))
            } else {
                Log.e("LoginActivity", "接口调用失败, 示例使用：${error.message}")
                // 其它异常：结果不重要，继续进入首页
                showMessage("接口调用失败, 示例使用")
                startActivity(
                    Intent(this, MainActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                )
            }
        })
    }

    companion object {
        fun intent(context: Context): Intent = Intent(context, LoginActivity::class.java)
    }
}
