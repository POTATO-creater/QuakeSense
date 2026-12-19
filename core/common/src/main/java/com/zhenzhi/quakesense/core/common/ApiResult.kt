package com.zhenzhi.quakesense.core.common

/**
 * 统一的接口结果类型。
 *
 * 为什么不用 Kotlin 自带的 [kotlin.Result]？
 * 因为它不能携带业务错误码，而且 UI 层需要区分「网络失败」「解析失败」「数据源不支持」
 * 三种情况给出不同提示。这里用 sealed class 显式建模，when 分支强制穷尽。
 */
sealed interface ApiResult<out T> {

    data class Success<T>(val data: T) : ApiResult<T>

    /**
     * @param code 机器可读的错误码，见 [ApiError]
     * @param message 人类可读的描述，可直接展示给用户
     * @param cause 原始异常，用于日志
     */
    data class Failure(
        val code: ApiError,
        val message: String,
        val cause: Throwable? = null,
    ) : ApiResult<Nothing>

    val isSuccess: Boolean get() = this is Success

    fun getOrNull(): T? = (this as? Success)?.data
}

enum class ApiError {
    /** 无网络 / 连接超时 */
    NETWORK,

    /** HTTP 4xx / 5xx */
    HTTP,

    /** JSON 结构与预期不符 */
    PARSE,

    /** 数据源本身返回了空内容或未初始化状态 */
    EMPTY,

    /** 定位权限被拒绝（用于区分"没授权"与"定位失败"，UI 可据此弹授权引导） */
    PERMISSION_DENIED,

    /** 系统定位开关关闭 / 没有任何可用 provider */
    LOCATION_DISABLED,

    /** 未知 */
    UNKNOWN,
}

inline fun <T, R> ApiResult<T>.map(transform: (T) -> R): ApiResult<R> = when (this) {
    is ApiResult.Success -> ApiResult.Success(transform(data))
    is ApiResult.Failure -> this
}

inline fun <T> ApiResult<T>.onSuccess(action: (T) -> Unit): ApiResult<T> {
    if (this is ApiResult.Success) action(data)
    return this
}

inline fun <T> ApiResult<T>.onFailure(action: (ApiResult.Failure) -> Unit): ApiResult<T> {
    if (this is ApiResult.Failure) action(this)
    return this
}
