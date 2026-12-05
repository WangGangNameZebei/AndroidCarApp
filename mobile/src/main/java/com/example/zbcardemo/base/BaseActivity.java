package com.example.zbcardemo.base;

import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ProgressBar;
import android.widget.Toast;

import androidx.annotation.LayoutRes;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.appcompat.app.AppCompatActivity;

import com.example.zbcardemo.R;
import com.example.zbcardemo.utils.manager.AppManager;

import io.reactivex.Completable;
import io.reactivex.Observable;
import io.reactivex.android.schedulers.AndroidSchedulers;
import io.reactivex.disposables.CompositeDisposable;
import io.reactivex.functions.Action;
import io.reactivex.functions.Consumer;
import io.reactivex.plugins.RxJavaPlugins;

/**
 * 手机端所有页面的 Activity 基类（Java 实现）。
 *
 * 子类只需要：
 * 1. 覆写 {@link #layoutId()} 返回布局；
 * 2. 按需覆写 {@link #initView()} / {@link #initData()}。
 *
 * 基类统一提供布局加载、Activity 栈管理（{@link AppManager}）、RxJava 主线程订阅
 * （页面销毁自动释放）与 Toast 提示，保证各页面生命周期处理方式一致。
 */
public abstract class BaseActivity extends AppCompatActivity {

    /** 页面级订阅容器，onDestroy 时统一释放，避免内存泄漏 */
    protected final CompositeDisposable disposables = new CompositeDisposable();

    @LayoutRes
    protected abstract int layoutId();

    /** 视图初始化，在 setContentView 之后调用 */
    protected void initView() {
    }

    /** 数据初始化 / 订阅，在 {@link #initView()} 之后调用 */
    protected void initData() {
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // 入栈：后续可通过 AppManager.getAppManager() 统一管理页面
        AppManager.getAppManager().addActivity(this);
        setContentView(layoutId());
        initView();
        initData();
    }

    /** 订阅 Observable：回调切主线程，页面销毁时自动释放 */
    protected <T> void subscribeOnMain(Observable<T> source, Consumer<T> onNext) {
        subscribeOnMain(source, defaultOnError(), onNext);
    }

    /** 订阅 Observable：可自定义错误处理 */
    protected <T> void subscribeOnMain(
            Observable<T> source,
            Consumer<Throwable> onError,
            Consumer<T> onNext
    ) {
        disposables.add(source
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(onNext, onError));
    }

    /** 订阅 Completable：完成回调切主线程，页面销毁时自动释放 */
    protected void subscribeOnMain(Completable source, Action onComplete) {
        subscribeOnMain(source, defaultOnError(), onComplete);
    }

    /** 订阅 Completable：可自定义错误处理 */
    protected void subscribeOnMain(
            Completable source,
            Consumer<Throwable> onError,
            Action onComplete
    ) {
        disposables.add(source
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(onComplete, onError));
    }

    // ===== 网络请求统一 loading =====

    /** 全屏 loading 遮罩：懒加载，首次显示时挂到页面根布局 */
    private View loadingOverlay;

    /** 显示全屏 loading：所有网络接口发起后调用 */
    public void showLoading() {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        if (loadingOverlay == null) {
            loadingOverlay = buildLoadingOverlay();
            ViewGroup content = findViewById(android.R.id.content);
            content.addView(loadingOverlay, new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        loadingOverlay.setVisibility(View.VISIBLE);
        loadingOverlay.bringToFront();
    }

    /** 隐藏全屏 loading：接口返回（成功/失败）后调用 */
    public void hideLoading() {
        if (loadingOverlay != null) {
            loadingOverlay.setVisibility(View.GONE);
        }
    }

    /** 半透明遮罩 + 居中转圈：拦截点击，避免等待期间重复触发请求 */
    private View buildLoadingOverlay() {
        FrameLayout overlay = new FrameLayout(this);
        overlay.setBackgroundColor(0x66000000);
        overlay.setClickable(true);
        overlay.setFocusable(true);
        ProgressBar bar = new ProgressBar(this);
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.gravity = Gravity.CENTER;
        overlay.addView(bar, params);
        return overlay;
    }

    /** 带 loading 的 Observable 订阅：首个数据/错误返回后自动隐藏 */
    protected <T> void subscribeOnMainLoading(Observable<T> source, Consumer<T> onNext) {
        subscribeOnMainLoading(source, defaultOnError(), onNext);
    }

    protected <T> void subscribeOnMainLoading(
            Observable<T> source,
            Consumer<Throwable> onError,
            Consumer<T> onNext
    ) {
        showLoading();
        disposables.add(source
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(
                        value -> {
                            hideLoading();
                            onNext.accept(value);
                        },
                        error -> {
                            hideLoading();
                            onError.accept(error);
                        }));
    }

    /** 带 loading 的 Completable 订阅：完成/失败后自动隐藏 */
    protected void subscribeOnMainLoading(Completable source, Action onComplete) {
        subscribeOnMainLoading(source, defaultOnError(), onComplete);
    }

    protected void subscribeOnMainLoading(
            Completable source,
            Consumer<Throwable> onError,
            Action onComplete
    ) {
        showLoading();
        disposables.add(source
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(() -> {
                    hideLoading();
                    try {
                        onComplete.run();
                    } catch (Exception e) {
                        RxJavaPlugins.onError(e);
                    }
                }, error -> {
                    hideLoading();
                    onError.accept(error);
                }));
    }

    /** 默认错误处理：优先展示异常自带文案 */
    private Consumer<Throwable> defaultOnError() {
        return error -> {
            String message = error.getMessage();
            showMessage(message != null ? message : getString(R.string.common_request_failed));
        };
    }

    protected void showMessage(CharSequence message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    protected void showMessage(@StringRes int resId) {
        showMessage(getString(resId));
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        // 出栈，防止系统回收重建后重复入栈
        AppManager.getAppManager().removeActivity(this);
        disposables.dispose();
    }
}
