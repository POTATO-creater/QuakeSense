package com.zhenzhi.quakesense.feature.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zhenzhi.quakesense.core.common.ApiResult
import com.zhenzhi.quakesense.core.network.GlobalQuakeRemoteDataSource
import com.zhenzhi.quakesense.core.network.model.Earthquake
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

/** 历史查询表单（纯数据，便于单测） */
data class HistoryForm(
    val startText: String = "",
    val endText: String = "",
    val minMagnitudeText: String = "4.5",
)

data class HistoryUiState(
    val form: HistoryForm = HistoryForm(),
    val items: List<Earthquake> = emptyList(),
    val isLoading: Boolean = false,
    val searched: Boolean = false,
    val errorMessage: String? = null,
    val resultNote: String = "",
) {
    val hasError: Boolean get() = errorMessage != null
}

/**
 * 历史查询页 ViewModel。
 *
 * 与实时列表的区别：历史查询是**一次性只读请求**，结果直接展示、不写 Room，
 * 因此不污染「离线优先」的实时列表缓存。走 USGS FDSN 的时间窗查询。
 */
class HistoryViewModel(
    private val remote: GlobalQuakeRemoteDataSource,
) : ViewModel() {

    private val _uiState = MutableStateFlow(HistoryUiState())
    val uiState: StateFlow<HistoryUiState> = _uiState.asStateFlow()

    init {
        // 默认时间窗：近 30 天（含今天）
        val today = LocalDate.now(ZoneOffset.UTC)
        val formatter = DateTimeFormatter.ISO_LOCAL_DATE
        _uiState.update {
            it.copy(
                form = it.form.copy(
                    startText = today.minusDays(30).format(formatter),
                    endText = today.format(formatter),
                ),
            )
        }
    }

    fun onStartChange(value: String) = _uiState.update { it.copy(form = it.form.copy(startText = value)) }

    fun onEndChange(value: String) = _uiState.update { it.copy(form = it.form.copy(endText = value)) }

    fun onMinMagnitudeChange(value: String) =
        _uiState.update { it.copy(form = it.form.copy(minMagnitudeText = value)) }

    /** 应用预设时间窗（近 N 天） */
    fun applyRecentDays(days: Long) {
        val today = LocalDate.now(ZoneOffset.UTC)
        val formatter = DateTimeFormatter.ISO_LOCAL_DATE
        _uiState.update {
            it.copy(
                form = it.form.copy(
                    startText = today.minusDays(days).format(formatter),
                    endText = today.format(formatter),
                ),
            )
        }
    }

    fun search() {
        val form = _uiState.value.form
        // 表单校验放纯函数，便于测试与复用
        val parsed = parseForm(form)
        if (parsed is FormParse.Error) {
            _uiState.update { it.copy(errorMessage = parsed.message, searched = true) }
            return
        }
        val valid = parsed as FormParse.Valid
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null, searched = true) }
            when (val result = remote.queryHistory(valid.startMs, valid.endMs, valid.minMagnitude)) {
                is ApiResult.Success -> _uiState.update {
                    it.copy(
                        isLoading = false,
                        items = result.data.sortedByDescending { q -> q.originTime },
                        resultNote = "查到 ${result.data.size} 条 · ${form.startText} 至 ${form.endText} · M${valid.minMagnitude}+",
                        errorMessage = null,
                    )
                }
                is ApiResult.Failure -> _uiState.update {
                    it.copy(isLoading = false, errorMessage = result.message, items = emptyList())
                }
            }
        }
    }

    fun dismissError() = _uiState.update { it.copy(errorMessage = null) }

    sealed interface FormParse {
        data class Valid(val startMs: Long, val endMs: Long, val minMagnitude: Double) : FormParse
        data class Error(val message: String) : FormParse
    }

    companion object {
        private val DATE_FORMATTER = DateTimeFormatter.ISO_LOCAL_DATE

        /** 解析表单：日期 yyyy-MM-dd，结束日含当天 23:59:59；校验起止顺序与震级范围。 */
        fun parseForm(form: HistoryForm): FormParse {
            val startMs = parseDateStart(form.startText)
                ?: return FormParse.Error("开始日期格式应为 yyyy-MM-dd")
            val endMs = parseDateEnd(form.endText)
                ?: return FormParse.Error("结束日期格式应为 yyyy-MM-dd")
            if (startMs > endMs) return FormParse.Error("开始日期不能晚于结束日期")
            val mag = form.minMagnitudeText.trim().toDoubleOrNull()
                ?: return FormParse.Error("最小震级应为数字")
            if (mag < 0.0 || mag > 9.9) return FormParse.Error("最小震级应在 0.0 ~ 9.9 之间")
            return FormParse.Valid(startMs, endMs, mag)
        }

        private fun parseDateStart(text: String): Long? = runCatching {
            LocalDate.parse(text.trim(), DATE_FORMATTER)
                .atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
        }.getOrNull()

        private fun parseDateEnd(text: String): Long? = runCatching {
            LocalDate.parse(text.trim(), DATE_FORMATTER)
                .atTime(23, 59, 59).toInstant(ZoneOffset.UTC).toEpochMilli()
        }.getOrNull()
    }
}
