package com.example.zbcardemo.activity.user_model

import android.content.Context
import android.content.Intent
import androidx.lifecycle.ViewModelProvider
import com.example.zbcardemo.R
import com.example.zbcardemo.base.BaseActivity
import com.example.zbcardemo.viewmodel.AuthViewModel
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText

/**
 * 车机端注册页：账号 + 密码 + 确认密码。
 *
 * 注册成功后回到登录页，并通过 [EXTRA_ACCOUNT] 回传账号自动回填。
 */
class RegisterActivity : BaseActivity() {

    private val viewModel: AuthViewModel by lazy {
        ViewModelProvider(this)[AuthViewModel::class.java]
    }

    private lateinit var etAccount: TextInputEditText
    private lateinit var etPassword: TextInputEditText
    private lateinit var etConfirmPassword: TextInputEditText

    override fun layoutId(): Int = R.layout.activity_register

    override fun initView() {
        title = getString(R.string.register_title)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)

        etAccount = findViewById(R.id.etRegisterAccount)
        etPassword = findViewById(R.id.etRegisterPassword)
        etConfirmPassword = findViewById(R.id.etRegisterConfirmPassword)

        findViewById<MaterialButton>(R.id.btnRegister).setOnClickListener { register() }
        findViewById<MaterialButton>(R.id.btnGoLogin).setOnClickListener { finish() }
    }

    private fun register() {
        val account = etAccount.text?.toString().orEmpty()
        val password = etPassword.text?.toString().orEmpty()
        val confirmPassword = etConfirmPassword.text?.toString().orEmpty()

        if (password != confirmPassword) {
            showMessage(R.string.auth_password_mismatch)
            return
        }

        viewModel.register(account, password).subscribeOnMain(onComplete = {
            showMessage(R.string.register_success)
            setResult(RESULT_OK, Intent().putExtra(EXTRA_ACCOUNT, account.trim()))
            finish()
        })
    }

    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }

    companion object {
        const val EXTRA_ACCOUNT = "extra_account"

        fun intent(context: Context): Intent = Intent(context, RegisterActivity::class.java)
    }
}
