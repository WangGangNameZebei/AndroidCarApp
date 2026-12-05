package com.example.zbcardemo.network.rx

import io.reactivex.Observable
import io.reactivex.ObservableSource
import io.reactivex.ObservableTransformer
import io.reactivex.android.schedulers.AndroidSchedulers
import io.reactivex.schedulers.Schedulers

/**
 * 线程调度：上游在 IO 线程执行请求，结果切回主线程给 UI。
 * ViewModel/Repository 统一通过 [applyScheduler] 使用。
 *
 * 记忆口诀：
 * - subscribeOn：决定"订阅动作"发生的线程，即数据从哪开始生产（只有第一次生效）；
 * - observeOn：决定"下游回调"发生的线程，每调用一次就切换一次，可多次使用；
 * - unsubscribeOn：决定"取消订阅"执行的线程，避免在主线程做阻塞式资源释放。
 */
class SchedulerTransformer<T> : ObservableTransformer<T, T> {
    override fun apply(upstream: Observable<T>): ObservableSource<T> {
        return upstream
            .subscribeOn(Schedulers.io())
            .unsubscribeOn(Schedulers.io())
            .observeOn(AndroidSchedulers.mainThread())
    }
}
