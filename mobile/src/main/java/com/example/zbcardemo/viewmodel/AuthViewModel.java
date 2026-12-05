package com.example.zbcardemo.viewmodel;

import androidx.lifecycle.ViewModel;

import com.example.zbcardemo.data.di.AuthDataModule;
import com.example.zbcardemo.domain.model.AuthSession;
import com.example.zbcardemo.domain.usecase.LoginUseCase;

import io.reactivex.Completable;
import io.reactivex.Observable;

/**
 * 手机端账号相关展示层 ViewModel（Java 实现）：登录 / 注册 / 修改账号密码 / 登出。
 *
 * 只做用例转发，参数校验与会话持久化分别由 domain / data 层负责；
 * 调用方通过 BaseActivity 的 subscribeOnMain 订阅，自动切主线程并随页面释放。
 */
public class AuthViewModel extends ViewModel {

    private final AuthDataModule authDataModule = AuthDataModule.INSTANCE;

    public Completable register(String account, String password) {
        return authDataModule.getRegisterUseCase().invoke(account, password);
    }

    public Observable<AuthSession> login(String account, String password) {
        return login(account, password, LoginUseCase.DEFAULT_COUNTRY_CODE);
    }

    /** 指定国家区号登录（如 "+86" 场景传 "86"） */
    public Observable<AuthSession> login(String account, String password, String countryCode) {
        return authDataModule.getLoginUseCase().invoke(account, password, countryCode);
    }

    public Observable<AuthSession> updateCredentials(String newAccount, String newPassword) {
        return authDataModule.getUpdateCredentialsUseCase().invoke(newAccount, newPassword);
    }

    public Completable logout() {
        return authDataModule.getLogoutUseCase().invoke();
    }

    /** 读取当前登录会话（未登录返回 null） */
    public AuthSession currentSession() {
        return authDataModule.getGetCurrentSessionUseCase().invoke();
    }
}
