package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.Member
import com.example.data.model.SegahSnapshot
import com.example.domain.JalaliCalendar
import com.example.domain.ScoringEngine
import com.example.ui.components.*
import com.example.ui.theme.LocalSegahPalette
import com.example.ui.theme.TabularNumberStyle
import com.example.ui.theme.memberSlotColor

private data class PeriodSummary(
    val currentMinutes: Int,
    val avgMinutes: Int,
    val longestMinutes: Int,
    val growthLabel: String
)

@Composable
fun CompeteScreen(
    snapshot: SegahSnapshot,
    onOpenProfile: (Member) -> Unit
) {
    val p = LocalSegahPalette.current
    var rangeDays by remember { mutableIntStateOf(7) }
    var leaderboardDays by remember { mutableIntStateOf(1) }
    var cumulativeChart by remember { mutableStateOf(false) }

    val todayIso = remember(snapshot.version) { JalaliCalendar.todayIso() }

    val profileStats = remember(snapshot.members, snapshot.studyLogs, snapshot.routineCheckins, snapshot.tasks, snapshot.ruleCheckins, snapshot.personalRules, todayIso) {
        val wins = ScoringEngine.computeAllTimeWins(snapshot, todayIso)
        snapshot.members.map { ScoringEngine.computeProfileStats(snapshot, it, todayIso, wins) }
            .sortedByDescending { it.totalPoints }
    }

    val leaderboard = remember(snapshot.members, snapshot.studyLogs, snapshot.routineCheckins, snapshot.tasks, snapshot.ruleCheckins, leaderboardDays, todayIso) {
        if (leaderboardDays == 1) ScoringEngine.rankForDate(snapshot, todayIso)
        else ScoringEngine.computeRangeLeaderboard(snapshot, leaderboardDays, todayIso)
    }

    val summary = remember(snapshot.studyLogs, rangeDays, todayIso) {
        val curDates = (0 until rangeDays).map { JalaliCalendar.offsetDaysIso(-it, todayIso) }.toSet()
        val prevDates = (rangeDays until rangeDays * 2).map { JalaliCalendar.offsetDaysIso(-it, todayIso) }.toSet()
        var curMins = 0
        var prevMins = 0
        var longest = 0
        var count = 0
        for (log in snapshot.studyLogs) {
            if (log.date in curDates) {
                curMins += log.minutes
                count++
                if (log.minutes > longest) longest = log.minutes
            } else if (log.date in prevDates) {
                prevMins += log.minutes
            }
        }
        val avg = if (count > 0) curMins / count else 0
        val growth = when {
            prevMins == 0 && curMins > 0 -> "شروع عالی"
            prevMins == 0 -> "بدون تغییر"
            else -> {
                val pct = (((curMins - prevMins).toFloat() / prevMins) * 100).toInt()
                if (pct >= 0) "+${JalaliCalendar.toPersianDigits(pct)} درصد"
                else "${JalaliCalendar.toPersianDigits(pct)} درصد"
            }
        }
        PeriodSummary(curMins, avg, longest, growth)
    }

    val timeBuckets = remember(snapshot.studyLogs, rangeDays) {
        ScoringEngine.computeTimeOfDayBuckets(snapshot, rangeDays)
    }

    val headToHeadRows = remember(snapshot.members, snapshot.studyLogs, snapshot.routineCheckins, snapshot.tasks, snapshot.ruleCheckins, todayIso) {
        ScoringEngine.computeAllHeadToHead(snapshot, todayIso)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 88.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "profile_totals_header") {
            SectionHeader(title = "امتیاز کل اعضا")
        }

        item(key = "profile_totals_row") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                profileStats.forEach { st ->
                    ThemedCard(
                        onClick = { onOpenProfile(st.member) },
                        modifier = Modifier.width(172.dp),
                        contentPadding = PaddingValues(14.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            MemberAvatar(member = st.member, size = 34.dp, showLivePulse = false)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                st.member.name,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            "${JalaliCalendar.toPersianDigits(st.totalPoints)} امتیاز",
                            style = TabularNumberStyle.copy(
                                fontSize = MaterialTheme.typography.titleLarge.fontSize,
                                fontWeight = FontWeight.Bold,
                                color = memberSlotColor(st.member.slot)
                            ),
                            maxLines = 1
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            "سطح ${JalaliCalendar.toPersianDigits(st.level.index)} · ${JalaliCalendar.toPersianDigits(st.winCount)} برد روزانه",
                            style = MaterialTheme.typography.labelSmall,
                            color = p.textSecondary,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        item(key = "analytics_summary") {
            ThemedCard {
                Text("خلاصه تحلیلی گروه", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(7, 14, 30).forEach { d ->
                        FilterChip(
                            selected = rangeDays == d,
                            onClick = { rangeDays = d },
                            label = { Text("${JalaliCalendar.toPersianDigits(d)} روز اخیر") },
                            modifier = Modifier.height(48.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MiniStatBox("مجموع مطالعه", JalaliCalendar.formatDurationPersian(summary.currentMinutes), Modifier.weight(1f))
                        MiniStatBox("رشد نسبت به دوره قبل", summary.growthLabel, Modifier.weight(1f))
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MiniStatBox("میانگین هر جلسه", JalaliCalendar.formatDurationPersian(summary.avgMinutes), Modifier.weight(1f))
                        MiniStatBox("طولانی‌ترین جلسه", JalaliCalendar.formatDurationPersian(summary.longestMinutes), Modifier.weight(1f))
                    }
                }
            }
        }

        item(key = "leaderboard") {
            ThemedCard {
                Text("جدول رقابت", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(1 to "امروز", 7 to "۷ روز اخیر", 30 to "۳۰ روز اخیر").forEach { (days, lbl) ->
                        FilterChip(
                            selected = leaderboardDays == days,
                            onClick = { leaderboardDays = days },
                            label = { Text(lbl) },
                            modifier = Modifier.height(48.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                leaderboard.forEachIndexed { idx, row ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            JalaliCalendar.toPersianDigits(row.rank),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = memberSlotColor(row.member.slot),
                            modifier = Modifier.width(24.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(row.member.name, style = MaterialTheme.typography.titleSmall, color = p.textPrimary)
                            Text(
                                JalaliCalendar.formatDurationPersian(row.studyMinutes),
                                style = MaterialTheme.typography.bodySmall,
                                color = p.textSecondary
                            )
                        }
                        Text(
                            "${JalaliCalendar.toPersianDigits(row.totalPoints)} امتیاز",
                            style = TabularNumberStyle.copy(
                                fontSize = MaterialTheme.typography.titleSmall.fontSize,
                                fontWeight = FontWeight.Bold,
                                color = p.primary
                            )
                        )
                    }
                    if (idx < leaderboard.lastIndex) {
                        HorizontalDivider(thickness = 0.5.dp, color = p.border)
                    }
                }
            }
        }

        item(key = "daily_chart") {
            ThemedCard {
                Text("مقایسه ساعات مطالعه", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = !cumulativeChart,
                        onClick = { cumulativeChart = false },
                        label = { Text("روزانه") },
                        modifier = Modifier.height(48.dp)
                    )
                    FilterChip(
                        selected = cumulativeChart,
                        onClick = { cumulativeChart = true },
                        label = { Text("تجمعی") },
                        modifier = Modifier.height(48.dp)
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                DailyOrCumulativeChart(
                    snapshot = snapshot,
                    days = rangeDays.coerceAtMost(14),
                    cumulative = cumulativeChart
                )
            }
        }

        item(key = "subject_chart") {
            ThemedCard {
                Text("مقایسه در موضوع‌های مطالعه", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(12.dp))
                SubjectComparisonChart(snapshot = snapshot, subjects = snapshot.subjects, days = rangeDays)
            }
        }

        item(key = "time_buckets") {
            ThemedCard {
                Text("الگوی زمانی مطالعه", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(12.dp))
                BucketBarChart(buckets = timeBuckets)
            }
        }

        if (headToHeadRows.isNotEmpty()) {
            item(key = "head_to_head") {
                ThemedCard {
                    Text("تقابل رودررو در ۳۰ روز اخیر", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(8.dp))
                    headToHeadRows.forEachIndexed { idx, row ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                row.first.name,
                                style = MaterialTheme.typography.titleSmall,
                                color = memberSlotColor(row.first.slot)
                            )
                            Surface(color = p.surfaceVariant, shape = RoundedCornerShape(99.dp)) {
                                Text(
                                    "${JalaliCalendar.toPersianDigits(row.firstWins)} به ${JalaliCalendar.toPersianDigits(row.secondWins)} · مساوی ${JalaliCalendar.toPersianDigits(row.ties)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = p.textPrimary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                )
                            }
                            Text(
                                row.second.name,
                                style = MaterialTheme.typography.titleSmall,
                                color = memberSlotColor(row.second.slot)
                            )
                        }
                        if (idx < headToHeadRows.lastIndex) {
                            HorizontalDivider(thickness = 0.5.dp, color = p.border)
                        }
                    }
                }
            }
        }

        item(key = "heatmaps") {
            ThemedCard {
                Text("ثبات مطالعه در ۲۸ روز اخیر", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(12.dp))
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    snapshot.members.forEach { member ->
                        ConsistencyHeatmap28(snapshot = snapshot, member = member)
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniStatBox(label: String, value: String, modifier: Modifier = Modifier) {
    val p = LocalSegahPalette.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(p.surfaceVariant)
            .padding(vertical = 10.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            color = p.primary,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = p.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
