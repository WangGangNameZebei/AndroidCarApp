package com.example.zbcardemo.base

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.annotation.LayoutRes
import androidx.annotation.StringRes
import androidx.fragment.app.Fragment
import com.example.zbcardemo.R
import com.example.zbcardemo.widget.CarToast
import io.reactivex.Observable
import io.reactivex.android.schedulers.AndroidSchedulers
import io.reactivex.disposables.CompositeDisposable

/**
 * 车机端所有页面的 Fragment 基类。
 *
 * 子类只需要：
 * 1. 覆写 [layoutId] 返回布局；
 * 2. 按需覆写 [initView] / [initData]。
 *
 * 基类统一处理布局 inflate 与订阅释放（onDestroyView 时清空），
 * 并提供布局内控件查找与主线程订阅能力。
 *
 * 这里用"模板方法"模式：父类固定骨架（onViewCreated 中的调用顺序），
 * 子类只填可变步骤（layoutId/initView/initData），保证每个页面的初始化流程一致。
 */
abstract class BaseFragment : Fragment() {

    /**
     * 视图级订阅容器，onDestroyView 时清空，避免 Fragment 复用导致重复订阅。
     * 注意与 ViewModel 的 disposables 区分：它跟随 Fragment 视图生命周期，
     * 而 ViewModel 的订阅跨配置变更存活，直到 onCleared 才释放。
     */
    protected val disposables = CompositeDisposable()

    @LayoutRes
    protected abstract fun layoutId(): Int

    /** 视图初始化，在 [onViewCreated] 中调用 */
    protected open fun initView(view: View) = Unit

    /** 数据初始化 / 订阅，在 [initView] 之后调用 */
    protected open fun initData() = Unit

    final override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = inflater.inflate(layoutId(), container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        initView(view)
        initData()
    }

    /** 在 Fragment 布局内查找控件 */
    protected fun <T : View> findViewById(id: Int): T = requireView().findViewById(id)

    /**
     * 订阅 Observable：回调切主线程，视图销毁时自动释放。
     *
     * 利用"带默认值的错误回调"：常规场景直接用 Toast 兜底提示，
     * 特殊页面可传入自定义 onError 覆盖。
     */
    protected fun <T> Observable<T>.subscribeOnMain(
        onError: (Throwable) -> Unit = {
            showMessage(it.message ?: getString(R.string.common_request_failed))
        },
        onNext: (T) -> Unit
    ) {
        observeOn(AndroidSchedulers.mainThread()) // 保证 UI 操作在主线程
            .subscribe({ onNext(it) }, { onError(it) })
            .let { disposables.add(it) } // 订阅即登记，onDestroyView 统一取消
    }

    /** 网络请求 loading：统一委托给宿主 Activity 的全屏遮罩 */
    protected fun showLoading() {
        (activity as? BaseActivity)?.showLoading()
    }

    protected fun hideLoading() {
        (activity as? BaseActivity)?.hideLoading()
    }

    /** 统一提示：车机端由 [CarToast] 优先投放到副驾屏，无副屏时回落主屏 Toast */
    protected fun showMessage(message: CharSequence) {
        CarToast.show(requireContext(), message)
    }

    protected fun showMessage(@StringRes resId: Int) = showMessage(getString(resId))

    override fun onDestroyView() {
        super.onDestroyView()
        disposables.clear()
    }
}
