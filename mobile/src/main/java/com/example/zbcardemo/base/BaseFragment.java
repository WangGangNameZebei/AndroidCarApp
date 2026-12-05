package com.example.zbcardemo.base;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.IdRes;
import androidx.annotation.LayoutRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.fragment.app.Fragment;

import com.example.zbcardemo.R;

import io.reactivex.Completable;
import io.reactivex.Observable;
import io.reactivex.android.schedulers.AndroidSchedulers;
import io.reactivex.disposables.CompositeDisposable;
import io.reactivex.functions.Action;
import io.reactivex.functions.Consumer;

/**
 * 手机端所有页面的 Fragment 基类（Java 实现）。
 *
 * 子类只需要：
 * 1. 覆写 {@link #layoutId()} 返回布局；
 * 2. 按需覆写 {@link #initView(View)} / {@link #initData()}。
 *
 * 基类统一处理布局 inflate 与订阅释放（onDestroyView 时清空），
 * 并提供布局内控件查找与主线程订阅能力。
 */
public abstract class BaseFragment extends Fragment {

    /** 视图级订阅容器，onDestroyView 时清空，避免 Fragment 复用导致重复订阅 */
    protected final CompositeDisposable disposables = new CompositeDisposable();

    @LayoutRes
    protected abstract int layoutId();

    /** 视图初始化，在 onViewCreated 中调用 */
    protected void initView(@NonNull View view) {
    }

    /** 数据初始化 / 订阅，在 {@link #initView(View)} 之后调用 */
    protected void initData() {
    }

    @Nullable
    @Override
    public final View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {
        return inflater.inflate(layoutId(), container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        initView(view);
        initData();
    }

    /** 在 Fragment 布局内查找控件 */
    protected <T extends View> T findViewById(@IdRes int id) {
        return requireView().findViewById(id);
    }

    /** 订阅 Observable：回调切主线程，视图销毁时自动释放 */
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

    /** 订阅 Completable：完成回调切主线程，视图销毁时自动释放 */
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

    /** 网络请求 loading：统一委托给宿主 Activity 的全屏遮罩 */
    protected void showLoading() {
        if (getActivity() instanceof BaseActivity) {
            ((BaseActivity) getActivity()).showLoading();
        }
    }

    protected void hideLoading() {
        if (getActivity() instanceof BaseActivity) {
            ((BaseActivity) getActivity()).hideLoading();
        }
    }

    /** 默认错误处理：优先展示异常自带文案 */
    private Consumer<Throwable> defaultOnError() {
        return error -> {
            String message = error.getMessage();
            showMessage(message != null ? message : getString(R.string.common_request_failed));
        };
    }

    protected void showMessage(CharSequence message) {
        if (getContext() != null) {
            Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show();
        }
    }

    protected void showMessage(@StringRes int resId) {
        showMessage(getString(resId));
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        disposables.clear();
    }
}
