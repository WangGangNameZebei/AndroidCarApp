package com.example.zbcardemo.network.rx

import com.example.zbcardemo.network.error.ApiException
import com.example.zbcardemo.network.error.ExceptionHandle
import com.example.zbcardemo.network.response.BaseResponse
import io.reactivex.Observable
import io.reactivex.disposables.CompositeDisposable
import io.reactivex.disposables.Disposable

/**
 * 拆解统一信封 [BaseResponse]：
 * 1) 业务成功则取出 data（为空视为 EMPTY_DATA）
 * 2) 业务失败或异常统一经 [ExceptionHandle] 归一为 [ApiException]
 *
 * 两个 Rx 关键点：
 * - map 里 throw 的异常会被 RxJava 自动转成 onError 事件，不会真的抛给调用线程；
 * - onErrorResumeNext 拦截流中任何 onError（含 Retrofit 的 HttpException/IO 异常），
 *   统一翻译成 ApiException 后再抛，保证上层只需处理一种错误类型。
 */
fun <T> Observable<BaseResponse<T>>.unwrap(): Observable<T> {
    return this.map { response ->
        if (response.isSuccess) {
            response.data ?: throw ApiException(
                ApiException.Code.EMPTY_DATA,
                "请求成功但数据为空"
            )
        } else {
            throw ApiException(
                ApiException.Code.BUSINESS,
                response.message ?: "业务请求失败(code=${response.code})"
            )
        }
    }.onErrorResumeNext { throwable: Throwable ->
        Observable.error(ExceptionHandle.handle(throwable))
    }
}

/** 应用线程调度：IO 线程执行请求，主线程回调结果（见 [SchedulerTransformer]） */
fun <T> Observable<T>.applyScheduler(): Observable<T> = compose(SchedulerTransformer<T>())

/** 将 Disposable 加入组合管理，配合 ViewModel onCleared 统一释放 */
fun Disposable.addTo(composite: CompositeDisposable) {
    composite.add(this)
}
