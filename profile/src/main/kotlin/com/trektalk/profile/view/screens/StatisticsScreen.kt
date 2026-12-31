package com.trektalk.profile.view.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.trektalk.design.components.*
import com.trektalk.design.theme.TrekTalkTheme
import com.trektalk.profile.R
import com.trektalk.profile.view.components.*
import com.trektalk.shared.domain.trek.*
import com.trektalk.shared.presentation.profile.ProfileViewModel

@Composable
internal fun StatisticsRoute(viewModel: ProfileViewModel, ways: ProfileWays) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    StatisticsScreen(state.totals, ways)
}

/** The numbers behind the totals of Profile. [totals] is null until the treks are loaded. */
@Composable
fun StatisticsScreen(
    totals: TrekTotals?, ways: ProfileWays = ProfileWays(), list: LazyListState = rememberLazyListState(),
) = CardPage(stringResource(R.string.profile_statistics), hasBack = true, list = list) {
    if (totals?.count == 0) {
        card(list, "empty") { NoTreksCard(ways.onStart, hasDrawing = true) }
    } else {
        card(list, "time", padding = PaddingValues(18.dp)) {
            Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { }) {
                QuietText(stringResource(R.string.profile_total_time), style = MaterialTheme.typography.bodyMedium)
                Figure(
                    totals?.let { hoursText(it.durationMillis) },
                    spoken = totals?.let { spokenHours(it.durationMillis) },
                    style = MaterialTheme.typography.headlineLarge,
                )
            }
        }
        card(list, "year", padding = PaddingValues(start = 14.dp, top = 18.dp, end = 14.dp, bottom = 12.dp)) {
            YearCard(totals?.sums?.calendar)
        }
        card(list, "records", padding = RowPadding) { RecordsCard(totals?.sums, ways.onTrek) }
    }
}

@ScreenPreviews
@Composable
private fun StatisticsPreview() = TrekTalkTheme {
    val day = TrekRecord(18_400.0, 1_791_700_000_000, trekId = 1)
    val year = TrekYear(2026, List(12) { month -> List(30) { month * 7 % 12 * 97.0 } })
    val calendar = TrekCalendar(listOf(year), month = 11, day = 24)
    val sums = TrekSums(214_300.0, 8_420.0, day, day.copy(value = 1_140.0), day.copy(value = 2_875.0), calendar)
    StatisticsScreen(TrekTotals(23, 222_000_000, sums))
}
