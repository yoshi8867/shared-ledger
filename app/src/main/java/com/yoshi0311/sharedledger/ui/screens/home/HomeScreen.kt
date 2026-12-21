package com.yoshi0311.sharedledger.ui.screens.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.MarkEmailUnread
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yoshi0311.sharedledger.ui.components.MonthSelectorBar
import java.util.Calendar

private fun formatShortAmount(amount: Long): String = when {
    amount >= 100_000_000 -> "${amount / 100_000_000}억"
    amount >= 10_000 -> "${amount / 10_000}만"
    amount >= 1_000 -> "${amount / 1_000}천"
    else -> "$amount"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onNavigateToTransactionEdit: (id: Long, dateMillis: Long) -> Unit = { _, _ -> },
    onNavigateToSharedLedger: (ledgerId: Long) -> Unit = {},
    onNavigateToSettings: () -> Unit = {},
    onNavigateToAutoFill: () -> Unit = {},
    onForceLogout: () -> Unit = {},
    viewModel: HomeViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val selectedMonth by viewModel.selectedMonth.collectAsStateWithLifecycle()
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val selectedCalendarDay by viewModel.selectedCalendarDay.collectAsStateWithLifecycle()
    val syncState    by viewModel.syncState.collectAsStateWithLifecycle()
    val pendingCount by viewModel.pendingCount.collectAsStateWithLifecycle()
    val searchOpen    by viewModel.searchOpen.collectAsStateWithLifecycle()
    val searchFilter  by viewModel.searchFilter.collectAsStateWithLifecycle()
    val searchResults by viewModel.searchResults.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val activeLedgerId = viewModel.currentLedgerId.collectAsStateWithLifecycle().value

    LaunchedEffect(syncState) {
        when (val s = syncState) {
            is SyncState.Success -> {
                snackbarHostState.showSnackbar("동기화 완료")
                viewModel.resetSyncState()
            }
            is SyncState.Error -> {
                snackbarHostState.showSnackbar("동기화 실패: ${s.message}")
                viewModel.resetSyncState()
            }
            is SyncState.AuthExpired -> {
                viewModel.resetSyncState()
                onForceLogout()
            }
            else -> Unit
        }
    }

    val tabs = listOf("목록", "캘린더", "통계")
    val tabIcons = listOf(
        Icons.Filled.List,
        Icons.Filled.CalendarMonth,
        Icons.Filled.PieChart
    )

    // 오늘 날짜 계산 (캘린더 탭용)
    val today by viewModel.today.collectAsStateWithLifecycle()
    LifecycleResumeEffect(Unit) { viewModel.onResume(); onPauseOrDispose {} } // 자정을 넘겼으면 "오늘"을 옮긴다
    val isCurrentMonth = selectedMonth == today.yearMonth
    val todayDay = if (isCurrentMonth) today.day else -1

    // 캘린더 탭에서 표시할 선택 날짜: ViewModel 값이 없으면 오늘(현재월) 또는 null
    val effectiveCalendarDay = selectedCalendarDay
        ?: if (isCurrentMonth) todayDay else null

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {},
                actions = {
                    // 새 버전이 있을 때만 보이는 받기 단추 + 말풍선
                    UpdateNotice(onResult = { snackbarHostState.showSnackbar(it) })
                    // 검색 모달 열기
                    IconButton(onClick = { viewModel.openSearch() }) {
                        Icon(imageVector = Icons.Filled.Search, contentDescription = "검색")
                    }
                    // 자동입력 배지 아이콘
                    IconButton(onClick = onNavigateToAutoFill) {
                        BadgedBox(
                            badge = {
                                if (pendingCount > 0) {
                                    Badge(containerColor = MaterialTheme.colorScheme.tertiary) {
                                        Text(
                                            text  = if (pendingCount > 9) "9+" else "$pendingCount",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onTertiary
                                        )
                                    }
                                }
                            }
                        ) {
                            Icon(
                                imageVector  = Icons.Filled.MarkEmailUnread,
                                contentDescription = "자동 입력"
                            )
                        }
                    }
                    // 설정 버튼
                    IconButton(onClick = onNavigateToSettings) {
                        Icon(imageVector = Icons.Filled.Settings, contentDescription = "설정")
                    }
                    // 공유 관리 버튼
                    IconButton(onClick = { onNavigateToSharedLedger(activeLedgerId) }) {
                        Icon(imageVector = Icons.Filled.People, contentDescription = "공유 관리")
                    }
                    // 동기화 버튼
                    IconButton(
                        onClick = { viewModel.sync() },
                        enabled = syncState !is SyncState.Loading
                    ) {
                        if (syncState is SyncState.Loading) {
                            CircularProgressIndicator(
                                modifier = Modifier.padding(8.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(imageVector = Icons.Filled.Sync, contentDescription = "동기화")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    val dateMillis = if (selectedTab == 1 && effectiveCalendarDay != null) {
                        Calendar.getInstance().apply {
                            set(selectedMonth.year, selectedMonth.month - 1, effectiveCalendarDay!!)
                            set(Calendar.HOUR_OF_DAY, 0)
                            set(Calendar.MINUTE, 0)
                            set(Calendar.SECOND, 0)
                            set(Calendar.MILLISECOND, 0)
                        }.timeInMillis
                    } else -1L
                    onNavigateToTransactionEdit(-1L, dateMillis)
                },
                containerColor = MaterialTheme.colorScheme.primary
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = "거래 추가",
                    tint = MaterialTheme.colorScheme.onPrimary
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(end = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MonthSelectorBar(
                    currentMonth = selectedMonth,
                    onPrev = { viewModel.prevMonth() },
                    onNext = { viewModel.nextMonth() }
                )
                SummaryCard(
                    totalIncome = uiState.totalIncome,
                    totalExpense = uiState.totalExpense,
                    modifier = Modifier.weight(1f)
                )
            }

            TabRow(selectedTabIndex = selectedTab) {
                tabs.forEachIndexed { index, title ->
                    Tab(
                        selected = selectedTab == index,
                        onClick = { viewModel.selectTab(index) },
                        text = { Text(title, style = MaterialTheme.typography.labelLarge) },
                        icon = { Icon(imageVector = tabIcons[index], contentDescription = title) }
                    )
                }
            }

            when (selectedTab) {
                0 -> ListViewTab(
                    transactions = uiState.transactions,
                    categories = uiState.categories,
                    isLoading = uiState.isLoading,
                    onTransactionClick = { tx -> onNavigateToTransactionEdit(tx.id, -1L) }
                )
                1 -> CalendarViewTab(
                    yearMonth = selectedMonth,
                    transactions = uiState.transactions,
                    categories = uiState.categories,
                    isLoading = uiState.isLoading,
                    selectedDay = effectiveCalendarDay,
                    todayDay = todayDay,
                    onDaySelected = { viewModel.selectCalendarDay(it) },
                    onTransactionClick = { tx -> onNavigateToTransactionEdit(tx.id, -1L) }
                )
                2 -> {
                    val trendSums by viewModel.trendSums.collectAsStateWithLifecycle()
                    val trendOffset by viewModel.trendOffset.collectAsStateWithLifecycle()
                    val trendCheckedExpense by viewModel.trendCheckedExpense.collectAsStateWithLifecycle()
                    val trendCheckedIncome by viewModel.trendCheckedIncome.collectAsStateWithLifecycle()
                    val trendDetail by viewModel.trendDetail.collectAsStateWithLifecycle()

                    StatisticViewTab(
                        transactions = uiState.transactions,
                        categories = uiState.categories,
                        totalIncome = uiState.totalIncome,
                        totalExpense = uiState.totalExpense,
                        isLoading = uiState.isLoading,
                        trendSums = trendSums,
                        trendMonths = viewModel.trendMonths(trendOffset),
                        trendCanGoNewer = trendOffset > 0,
                        onShiftTrendWindow = { viewModel.shiftTrendWindow(it) },
                        trendCheckedExpense = trendCheckedExpense,
                        trendCheckedIncome = trendCheckedIncome,
                        onToggleTrendCategory = { type, name ->
                            viewModel.toggleTrendCategory(type, name)
                        },
                        trendDetail = trendDetail,
                        onOpenTrendDetail = { viewModel.openTrendDetail(it) },
                        onCloseTrendDetail = { viewModel.closeTrendDetail() }
                    )
                }
            }
        }
    }

    if (searchOpen) {
        SearchDialog(
            filter = searchFilter,
            categories = uiState.categories,
            results = searchResults,
            onChange = { viewModel.updateSearch(it) },
            onDismiss = { viewModel.closeSearch() },
            onResultClick = { tx ->
                viewModel.closeSearch()
                onNavigateToTransactionEdit(tx.id, -1L)
            }
        )
    }
}

@Composable
private fun SummaryCard(totalIncome: Long, totalExpense: Long, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.padding(vertical = 4.dp, horizontal = 4.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("수입", style = MaterialTheme.typography.labelSmall)
                Text(
                    text = "+${formatShortAmount(totalIncome)}원",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = Color(0xFFF44336)
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("지출", style = MaterialTheme.typography.labelSmall)
                Text(
                    text = "-${formatShortAmount(totalExpense)}원",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = Color(0xFF2196F3)
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("잔액", style = MaterialTheme.typography.labelSmall)
                val balance = totalIncome - totalExpense
                Text(
                    text = "${if (balance >= 0) "+" else "-"}${formatShortAmount(Math.abs(balance))}원",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = if (balance >= 0) Color(0xFFF44336) else Color(0xFF2196F3)
                )
            }
        }
    }
}
