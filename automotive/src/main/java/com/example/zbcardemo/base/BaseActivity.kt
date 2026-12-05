package com.example.zbcardemo.base

import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ProgressBar
import androidx.annotation.LayoutRes
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatActivity
import com.example.zbcardemo.R
import com.example.zbcardemo.utils.manager.AppManager
import com.example.zbcardemo.widget.CarToast
import io.reactivex.Completable
import io.reactivex.Observable
import io.reactivex.android.schedulers.AndroidSchedulers
import io.reactivex.disposables.CompositeDisposable

/**
 * 车机端所有页面的 Activity 基类。
 *
 * 子类只需要：
 * 1. 覆写 [layoutId] 返回布局；
 * 2. 按需覆写 [initView] / [initData]。
 *
 * 基类统一提供布局加载、Activity 栈管理（[AppManager]）、RxJava 主线程订阅
 * （页面销毁自动释放）与 Toast 提示（[CarToast]，优先显示在副驾屏），
 * 保证各页面生命周期处理方式一致。
 */
abstract class BaseActivity : AppCompatActivity() {

    /** 页面级订阅容器，onDestroy 时统一释放，避免内存泄漏 */
    protected val disposables = CompositeDisposable()

    @LayoutRes
    protected abstract fun layoutId(): Int

    /** 视图初始化，在 setContentView 之后调用 */
    protected open fun initView() = Unit

    /** 数据初始化 / 订阅，在 [initView] 之后调用 */
    protected open fun initData() = Unit

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 入栈：后续可通过 AppManager.getAppManager() 统一管理页面
        AppManager.getAppManager().addActivity(this)
        setContentView(layoutId())
        initView()
        initData()
    }

    /** 订阅 Observable：回调切主线程，页面销毁时自动释放 */
    protected fun <T> Observable<T>.subscribeOnMain(
        onError: (Throwable) -> Unit = {
            showMessage(it.message ?: getString(R.string.common_request_failed))
        },
        onNext: (T) -> Unit
    ) {
        observeOn(AndroidSchedulers.mainThread())
            .subscribe({ onNext(it) }, { onError(it) })
            .let { disposables.add(it) }
    }

    /** 订阅 Completable：完成回调切主线程，页面销毁时自动释放 */
    protected fun Completable.subscribeOnMain(
        onError: (Throwable) -> Unit = {
            showMessage(it.message ?: getString(R.string.common_request_failed))
        },
        onComplete: () -> Unit
    ) {
        observeOn(AndroidSchedulers.mainThread())
            .subscribe({ onComplete() }, { onError(it) })
            .let { disposables.add(it) }
    }

    // ===== 网络请求统一 loading =====

    /** 全屏 loading 遮罩：懒加载，首次显示时挂到页面根布局 */
    private var loadingOverlay: View? = null

    /** 显示全屏 loading：所有网络接口发起后调用 */
    open fun showLoading() {
        if (isFinishing || isDestroyed) return
        val overlay = loadingOverlay ?: buildLoadingOverlay().also {
            loadingOverlay = it
            findViewById<ViewGroup>(android.R.id.content).addView(
                it,
                ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            )
        }
        overlay.visibility = View.VISIBLE
        overlay.bringToFront()
    }

    /** 隐藏全屏 loading：接口返回（成功/失败）后调用 */
    open fun hideLoading() {
        loadingOverlay?.visibility = View.GONE
    }

    /** 半透明遮罩 + 居中转圈：拦截点击，避免等待期间重复触发请求 */
    private fun buildLoadingOverlay(): View {
        val overlay = FrameLayout(this)
        overlay.setBackgroundColor(0x66000000)
        overlay.isClickable = true
        overlay.isFocusable = true
        val params = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        params.gravity = Gravity.CENTER
        overlay.addView(ProgressBar(this), params)
        return overlay
    }

    /** 带 loading 的 Observable 订阅：首个数据/错误返回后自动隐藏 */
    protected fun <T> Observable<T>.subscribeOnMainLoading(
        onError: (Throwable) -> Unit = {
            showMessage(it.message ?: getString(R.string.common_request_failed))
        },
        onNext: (T) -> Unit
    ) {
        showLoading()
        observeOn(AndroidSchedulers.mainThread())
            .subscribe(
                {
                    hideLoading()
                    onNext(it)
                },
                {
                    hideLoading()
                    onError(it)
                }
            ).let { disposables.add(it) }
    }

    /** 带 loading 的 Completable 订阅：完成/失败后自动隐藏 */
    protected fun Completable.subscribeOnMainLoading(
        onError: (Throwable) -> Unit = {
            showMessage(it.message ?: getString(R.string.common_request_failed))
        },
        onComplete: () -> Unit
    ) {
        showLoading()
        observeOn(AndroidSchedulers.mainThread())
            .subscribe(
                {
                    hideLoading()
                    onComplete()
                },
                {
                    hideLoading()
                    onError(it)
                }
            ).let { disposables.add(it) }
    }

    /** 统一提示：车机端由 [CarToast] 优先投放到副驾屏，无副屏时回落主屏 Toast */
    protected fun showMessage(message: CharSequence) {
        CarToast.show(this, message)
    }

    protected fun showMessage(@StringRes resId: Int) = showMessage(getString(resId))

    override fun onDestroy() {
        super.onDestroy()
        // 出栈，防止系统回收重建后重复入栈
        AppManager.getAppManager().removeActivity(this)
        disposables.dispose()
    }
}
