package com.yoshi0311.sharedledger.ui.screens.settings

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yoshi0311.sharedledger.data.db.dao.CategoryDao
import com.yoshi0311.sharedledger.data.db.dao.TransactionDao
import com.yoshi0311.sharedledger.data.db.entity.CategoryEntity
import com.yoshi0311.sharedledger.data.db.entity.TransactionEntity
import com.yoshi0311.sharedledger.data.export.ExportFilter
import com.yoshi0311.sharedledger.data.export.LedgerExport
import com.yoshi0311.sharedledger.data.export.Xlsx
import com.yoshi0311.sharedledger.data.repository.AuthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class ExportUiState(
    val loading: Boolean = true,
    val filter: ExportFilter = ExportFilter(),
    val categories: List<CategoryEntity> = emptyList(), // 지우지 않은 구분(고르는 용)
    val count: Int = 0,        // 지금 조건에 맞는 거래 수
    val busy: Boolean = false,
    val message: String? = null,
)

/** 설정의 「데이터 내보내기」: 조건에 맞는 거래를 xlsx 로 쓴다 */
@HiltViewModel
class ExportViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val transactionDao: TransactionDao,
    private val categoryDao: CategoryDao,
    private val authRepository: AuthRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(ExportUiState())
    val state: StateFlow<ExportUiState> = _state.asStateFlow()

    private var all: List<TransactionEntity> = emptyList()
    private var allCategories: List<CategoryEntity> = emptyList()

    /** 창을 열 때마다 장부를 새로 읽고 조건은 "전부"로 되돌린다 */
    fun open() {
        _state.value = ExportUiState()
        viewModelScope.launch {
            val ledgerId = authRepository.resolveLedgerId()
            all = transactionDao.getAllForExport(ledgerId)
            allCategories = categoryDao.getAllForExport(ledgerId)
            _state.update { it.copy(loading = false, categories = allCategories.filter { c -> !c.isDeleted }, count = count(it.filter)) }
        }
    }

    fun setFilter(filter: ExportFilter) = _state.update { it.copy(filter = filter, count = count(filter)) }

    fun messageShown() = _state.update { it.copy(message = null) }

    private fun count(filter: ExportFilter) = LedgerExport.rows(all, allCategories, filter).size

    fun export(uri: Uri) {
        val filter = _state.value.filter
        _state.update { it.copy(busy = true) }
        viewModelScope.launch {
            val message = try {
                val rows = LedgerExport.rows(all, allCategories, filter)
                withContext(Dispatchers.IO) {
                    val out = context.contentResolver.openOutputStream(uri, "wt") ?: error("파일을 열 수 없습니다")
                    Xlsx.write(out, "가계부", LedgerExport.HEADER, rows, LedgerExport.WIDTHS)
                }
                "${rows.size}건을 내보냈습니다"
            } catch (e: Exception) {
                "내보내지 못했습니다: ${e.message ?: e.javaClass.simpleName}"
            }
            _state.update { it.copy(busy = false, message = message) }
        }
    }
}
