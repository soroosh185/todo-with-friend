package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.example.data.model.Member
import com.example.data.model.SegahSnapshot
import com.example.data.model.StudySubject
import com.example.domain.JalaliCalendar
import com.example.ui.theme.LocalSegahPalette
import com.example.ui.theme.memberSlotColor

@Composable
fun MemberLegendRow(members: List<Member>, modifier: Modifier = Modifier) {
    val p = LocalSegahPalette.current
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        members.forEach { member ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(memberSlotColor(member.slot))
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(member.name, style = MaterialTheme.typography.labelSmall, color = p.textSecondary)
            }
        }
    }
}

@Composable
fun DailyOrCumulativeChart(
    snapshot: SegahSnapshot,
    days: Int,
    cumulative: Boolean,
    modifier: Modifier = Modifier
) {
    val p = LocalSegahPalette.current
    val dates = remember(days) {
        val today = JalaliCalendar.todayIso()
        (days - 1 downTo 0).map { JalaliCalendar.offsetDaysIso(-it, today) }
    }

    val memberSeries = remember(snapshot.members, snapshot.studyLogs, dates, cumulative) {
        val logSumByMemberDate = snapshot.studyLogs
            .groupBy { it.memberId to it.date }
            .mapValues { e -> e.value.sumOf { it.minutes } }
        snapshot.members.map { m ->
            var running = 0
            val vals = dates.map { d ->
                val mins = logSumByMemberDate[m.id to d] ?: 0
                if (cumulative) {
                    running += mins
                    running
                } else {
                    mins
                }
            }
            m to vals
        }
    }

    val maxVal = remember(memberSeries) {
        (memberSeries.flatMap { it.second }.maxOrNull() ?: 60).coerceAtLeast(60)
    }

    Column(modifier = modifier.fillMaxWidth()) {
        MemberLegendRow(snapshot.members)
        Spacer(modifier = Modifier.height(10.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(180.dp)
        ) {
            val leftPad = 12f
            val rightPad = 12f
            val topPad = 12f
            val bottomPad = 18f
            val w = size.width - leftPad - rightPad
            val h = size.height - topPad - bottomPad

            // Grid lines
            for (g in 0..3) {
                val y = topPad + (h / 3f) * g
                drawLine(
                    color = p.border.copy(alpha = 0.6f),
                    start = Offset(leftPad, y),
                    end = Offset(size.width - rightPad, y),
                    strokeWidth = 1f
                )
            }

            if (dates.isEmpty() || memberSeries.isEmpty()) return@Canvas

            if (cumulative) {
                memberSeries.forEach { (member, values) ->
                    val path = Path()
                    val stepX = if (values.size > 1) w / (values.size - 1) else w
                    values.forEachIndexed { idx, v ->
                        val x = leftPad + idx * stepX
                        val y = topPad + h - (v.toFloat() / maxVal) * h
                        if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    drawPath(
                        path = path,
                        color = memberSlotColor(member.slot),
                        style = Stroke(width = 4f, cap = StrokeCap.Round)
                    )
                    values.lastOrNull()?.let { lastV ->
                        val x = leftPad + (values.size - 1) * stepX
                        val y = topPad + h - (lastV.toFloat() / maxVal) * h
                        drawCircle(memberSlotColor(member.slot), radius = 6f, center = Offset(x, y))
                    }
                }
            } else {
                val groupW = w / dates.size
                val barCount = memberSeries.size.coerceAtLeast(1)
                val barW = ((groupW * 0.78f) / barCount).coerceIn(3f, 22f)
                dates.forEachIndexed { dayIdx, _ ->
                    val startX = leftPad + dayIdx * groupW + (groupW - barW * barCount) / 2f
                    memberSeries.forEachIndexed { mIdx, (member, values) ->
                        val v = values[dayIdx]
                        val barH = ((v.toFloat() / maxVal) * h).coerceAtLeast(if (v > 0) 4f else 0f)
                        if (barH > 0f) {
                            drawRoundRect(
                                color = memberSlotColor(member.slot),
                                topLeft = Offset(startX + mIdx * barW, topPad + h - barH),
                                size = Size((barW - 1.5f).coerceAtLeast(2f), barH),
                                cornerRadius = CornerRadius(4f, 4f)
                            )
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                JalaliCalendar.formatCompactNumeric(dates.first()),
                style = MaterialTheme.typography.labelSmall,
                color = p.textSecondary
            )
            Text(
                "سقف: ${JalaliCalendar.formatDurationCompact(maxVal)}",
                style = MaterialTheme.typography.labelSmall,
                color = p.textSecondary
            )
            Text(
                JalaliCalendar.formatCompactNumeric(dates.last()),
                style = MaterialTheme.typography.labelSmall,
                color = p.textSecondary
            )
        }
    }
}

@Composable
fun SubjectComparisonChart(
    snapshot: SegahSnapshot,
    subjects: List<StudySubject>,
    days: Int
) {
    val p = LocalSegahPalette.current
    val rows = remember(snapshot.members, snapshot.studyLogs, subjects, days) {
        val today = JalaliCalendar.todayIso()
        val allowedDates = (0 until days).map { JalaliCalendar.offsetDaysIso(-it, today) }.toSet()
        val sumBySubjMember = snapshot.studyLogs
            .filter { it.date in allowedDates }
            .groupBy { it.subjectId to it.memberId }
            .mapValues { e -> e.value.sumOf { it.minutes } }
        subjects.map { subject ->
            val perMember = snapshot.members.map { m ->
                m to (sumBySubjMember[subject.id to m.id] ?: 0)
            }
            subject to perMember
        }.filter { pair -> pair.second.sumOf { it.second } > 0 }
    }

    if (rows.isEmpty()) {
        Text(
            "هنوز در این بازه مطالعه‌ای ثبت نشده است.",
            style = MaterialTheme.typography.bodySmall,
            color = p.textSecondary
        )
        return
    }

    val maxMins = rows.flatMap { it.second }.maxOfOrNull { it.second }?.coerceAtLeast(30) ?: 30

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        rows.forEach { (subject, perMember) ->
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SubjectDot(colorHex = subject.colorHex, size = 8.dp)
                    Text(
                        subject.name,
                        style = MaterialTheme.typography.titleSmall,
                        color = p.textPrimary
                    )
                }
                perMember.forEach { (member, mins) ->
                    val frac = (mins.toFloat() / maxMins).coerceIn(0f, 1f)
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                member.name,
                                style = MaterialTheme.typography.labelSmall,
                                color = p.textSecondary
                            )
                            Text(
                                JalaliCalendar.formatDurationPersian(mins),
                                style = MaterialTheme.typography.labelSmall,
                                color = p.textPrimary
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(99.dp))
                                .background(p.surfaceVariant)
                        ) {
                            if (frac > 0f) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .fillMaxWidth(frac)
                                        .clip(RoundedCornerShape(99.dp))
                                        .background(memberSlotColor(member.slot))
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun BucketBarChart(buckets: Map<String, Int>) {
    val p = LocalSegahPalette.current
    val maxV = (buckets.values.maxOrNull() ?: 30).coerceAtLeast(30)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(130.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.Bottom
    ) {
        buckets.forEach { (label, mins) ->
            val frac = (mins.toFloat() / maxV).coerceIn(0.05f, 1f)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Bottom,
                modifier = Modifier.weight(1f).padding(horizontal = 2.dp)
            ) {
                Text(
                    if (mins <= 0) "۰" else "${JalaliCalendar.toPersianDigits(mins)} دقیقه",
                    style = MaterialTheme.typography.labelSmall,
                    color = p.textSecondary,
                    maxLines = 1
                )
                Spacer(modifier = Modifier.height(6.dp))
                Box(
                    modifier = Modifier
                        .width(26.dp)
                        .height((80 * frac).dp)
                        .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                        .background(p.primary.copy(alpha = if (mins > 0) 0.9f else 0.18f))
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(label, style = MaterialTheme.typography.labelSmall, color = p.textPrimary)
            }
        }
    }
}

@Composable
fun ConsistencyHeatmap28(
    snapshot: SegahSnapshot,
    member: Member
) {
    val p = LocalSegahPalette.current
    val dates = remember {
        val today = JalaliCalendar.todayIso()
        (27 downTo 0).map { JalaliCalendar.offsetDaysIso(-it, today) }
    }
    val minsByDate = remember(snapshot.studyLogs, member.id) {
        snapshot.studyLogs
            .filter { it.memberId == member.id }
            .groupBy { it.date }
            .mapValues { e -> e.value.sumOf { it.minutes } }
    }
    val slotColor = memberSlotColor(member.slot)

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(member.name, style = MaterialTheme.typography.labelLarge, color = p.textPrimary)
            Spacer(modifier = Modifier.weight(1f))
            val activeCount = dates.count { (minsByDate[it] ?: 0) >= 15 }
            Text(
                "${JalaliCalendar.toPersianDigits(activeCount)} از ۲۸ روز فعال",
                style = MaterialTheme.typography.labelSmall,
                color = p.textSecondary
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            dates.chunked(7).forEach { week ->
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                    week.forEach { d ->
                        val mins = minsByDate[d] ?: 0
                        val alpha = when {
                            mins == 0 -> 0.08f
                            mins < 45 -> 0.30f
                            mins < 90 -> 0.58f
                            mins < 150 -> 0.80f
                            else -> 1f
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(22.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(if (mins > 0) slotColor.copy(alpha = alpha) else p.surfaceVariant)
                        )
                    }
                }
            }
        }
    }
}
