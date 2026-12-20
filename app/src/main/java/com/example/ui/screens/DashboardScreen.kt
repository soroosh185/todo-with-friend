package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Member
import com.example.data.model.SegahSnapshot
import com.example.domain.JalaliCalendar
import com.example.domain.ScoringEngine
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.MemberAvatar
import com.example.ui.components.SectionHeader
import com.example.ui.components.ThemedCard
import com.example.ui.theme.LocalSegahPalette
import com.example.ui.theme.TabularNumberStyle
import com.example.ui.theme.memberSlotColor
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

private fun daysUntilIso(targetIso: String): Int? {
    if (targetIso.isBlank()) return null
    return runCatching {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
        val target = sdf.parse(targetIso) ?: return null
        val today = sdf.parse(JalaliCalendar.todayIso()) ?: return null
        val diffMs = target.time - today.time
        (diffMs / 86_400_000L).toInt()
    }.getOrNull()
}

@Composable
fun DashboardScreen(
    snapshot: SegahSnapshot,
    examTitle: String,
    examTargetIso: String,
    onSaveExamCountdown: (String, String) -> Unit,
    onClearExamCountdown: () -> Unit,
    onQuickStartFocus: (Int) -> Unit,
    onQuickLog: () -> Unit,
    onGoTimer: () -> Unit,
    onNudge: (Member) -> Unit,
    onOpenProfile: (Member) -> Unit,
    onToggleRoutine: (String) -> Unit,
    onReactActivity: (String, String) -> Unit
) {
    val p = LocalSegahPalette.current
    val today = JalaliCalendar.todayIso()
    val meId = snapshot.user.memberId
    var showCountdownDialog by remember { mutableStateOf(false) }

    val rankings = remember(snapshot, today) { ScoringEngine.rankForDate(snapshot, today) }
    val meScore = remember(rankings, meId) { rankings.firstOrNull { it.member.id == meId } }
    val totalGroupMinutes = remember(snapshot, today) {
        snapshot.studyLogs.filter { it.date == today }.sumOf { it.minutes }
    }
    val groupGoal = snapshot.squad.dailyGroupGoalMinutes.coerceAtLeast(60)
    val myGoal = (meScore?.member?.dailyGoalMinutes ?: 180).coerceAtLeast(15)
    val myMinutes = meScore?.studyMinutes ?: 0
    val myProgress = (myMinutes.toFloat() / myGoal).coerceIn(0f, 1f)
    val groupProgress = (totalGroupMinutes.toFloat() / groupGoal).coerceIn(0f, 1f)

    val visibleRoutines = remember(snapshot, meId) {
        snapshot.routines.filter { it.scope == "group" || it.ownerId == meId }
    }
    val recentLogs = remember(snapshot) { snapshot.studyLogs.take(5) }
    val membersById = remember(snapshot.members) { snapshot.members.associateBy { it.id } }
    val subjectsById = remember(snapshot.subjects) { snapshot.subjects.associateBy { it.id } }
    val reactionsByActivity = remember(snapshot.reactions) {
        snapshot.reactions.filter { it.targetType == "activity" }.groupBy { it.targetId }
    }
    val daysLeft = remember(examTargetIso, today) { daysUntilIso(examTargetIso) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 88.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 0. Exam / Goal Countdown Strip
        item {
            ThemedCard(
                onClick = { showCountdownDialog = true },
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(p.primarySoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Event,
                            contentDescription = null,
                            tint = p.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = examTitle.ifBlank { "شمارش معکوس هدف یا آزمون" },
                            style = MaterialTheme.typography.titleSmall,
                            color = p.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = when {
                                daysLeft == null -> "برای تنظیم تاریخ ضربه بزنید"
                                daysLeft > 0 -> JalaliCalendar.formatShortPersianDate(examTargetIso)
                                daysLeft == 0 -> "موعد هدف امروز است"
                                else -> "تاریخ هدف گذشته است"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = p.textSecondary
                        )
                    }
                    if (daysLeft != null && daysLeft >= 0) {
                        Surface(
                            color = p.primarySoft,
                            shape = RoundedCornerShape(99.dp)
                        ) {
                            Text(
                                text = if (daysLeft == 0) "امروز" else "${JalaliCalendar.toPersianDigits(daysLeft)} روز",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = p.primary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.ChevronLeft,
                            contentDescription = "تنظیم",
                            tint = p.textSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        // 1. Clean Hero Summary Card (My Progress + Group Goal + Focus Shortcuts)
        item {
            ThemedCard(contentPadding = PaddingValues(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = "مطالعه امروز شما",
                            style = MaterialTheme.typography.bodySmall,
                            color = p.textSecondary
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = JalaliCalendar.formatDurationPersian(myMinutes),
                            style = TabularNumberStyle.copy(
                                fontSize = 26.sp,
                                fontWeight = FontWeight.Bold,
                                color = p.textPrimary
                            )
                        )
                    }
                    Surface(
                        color = p.primarySoft,
                        shape = RoundedCornerShape(99.dp)
                    ) {
                        Text(
                            text = "${JalaliCalendar.toPersianDigits(meScore?.totalPoints ?: 0)} امتیاز",
                            style = MaterialTheme.typography.labelLarge,
                            color = p.primary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                LinearProgressIndicator(
                    progress = { myProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(99.dp)),
                    color = p.primary,
                    trackColor = p.surfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        "${JalaliCalendar.toPersianDigits((myProgress * 100).toInt())}٪ از هدف شخصی (${JalaliCalendar.formatDurationCompact(myGoal)})",
                        style = MaterialTheme.typography.labelSmall,
                        color = p.textSecondary
                    )
                    if ((meScore?.streak ?: 0) > 0) {
                        Text(
                            "زنجیره ${JalaliCalendar.toPersianDigits(meScore?.streak ?: 0)} روز",
                            style = MaterialTheme.typography.labelSmall,
                            color = p.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider(thickness = 0.5.dp, color = p.border)
                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("هدف گروه امروز", style = MaterialTheme.typography.labelMedium, color = p.textSecondary)
                    Text(
                        "${JalaliCalendar.formatDurationCompact(totalGroupMinutes)} از ${JalaliCalendar.formatDurationCompact(groupGoal)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = p.textPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { groupProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(99.dp)),
                    color = p.primary.copy(alpha = 0.7f),
                    trackColor = p.surfaceVariant
                )

                if (snapshot.squad.weeklyPact.isNotBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        "قرار هفته: ${snapshot.squad.weeklyPact}",
                        style = MaterialTheme.typography.bodySmall,
                        color = p.textSecondary
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = onQuickLog,
                        modifier = Modifier.weight(1f).height(48.dp).testTag("dashboard_quick_log_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = p.primary)
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("ثبت مطالعه")
                    }
                    OutlinedButton(
                        onClick = onGoTimer,
                        modifier = Modifier.weight(1f).height(48.dp).testTag("dashboard_timer_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Outlined.Timer, contentDescription = null, tint = p.textPrimary, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("تایمر زنده", color = p.textPrimary)
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(25 to "شروع ۲۵ دقیقه", 50 to "شروع ۵۰ دقیقه").forEach { (mins, label) ->
                        Surface(
                            onClick = { onQuickStartFocus(mins) },
                            shape = RoundedCornerShape(10.dp),
                            color = p.surfaceVariant,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("quick_focus_${mins}")
                        ) {
                            Row(
                                modifier = Modifier.fillMaxSize(),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Outlined.PlayCircleOutline,
                                    contentDescription = null,
                                    tint = p.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = p.textPrimary
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. Single Clean Grouped Ranking Surface
        item {
            SectionHeader(title = "وضعیت امروز گروه")
            ThemedCard(contentPadding = PaddingValues(vertical = 4.dp)) {
                rankings.forEachIndexed { idx, score ->
                    val m = score.member
                    val isMe = m.id == meId
                    val slotColor = memberSlotColor(m.slot)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenProfile(m) }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = JalaliCalendar.toPersianDigits(score.rank),
                            style = MaterialTheme.typography.titleSmall,
                            color = if (score.rank == 1 && score.totalPoints > 0) p.primary else p.textSecondary,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.width(20.dp)
                        )
                        MemberAvatar(member = m, size = 40.dp)
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = m.name + if (isMe) " (شما)" else "",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = p.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (m.isStudying) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(p.success)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("در مطالعه", style = MaterialTheme.typography.labelSmall, color = p.success)
                                }
                            }
                            Text(
                                text = "${JalaliCalendar.formatDurationCompact(score.studyMinutes)} · ${score.status.label}",
                                style = MaterialTheme.typography.bodySmall,
                                color = p.textSecondary
                            )
                        }
                        if (!isMe && score.totalPoints == 0) {
                            TextButton(
                                onClick = { onNudge(m) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Text("تلنگر", color = p.primary, style = MaterialTheme.typography.labelLarge)
                            }
                        } else {
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = JalaliCalendar.toPersianDigits(score.totalPoints),
                                    style = TabularNumberStyle.copy(
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = slotColor
                                    )
                                )
                                Text("امتیاز", style = MaterialTheme.typography.labelSmall, color = p.textSecondary)
                            }
                        }
                    }
                    if (idx < rankings.lastIndex) {
                        HorizontalDivider(
                            thickness = 0.5.dp,
                            color = p.border,
                            modifier = Modifier.padding(horizontal = 14.dp)
                        )
                    }
                }
            }
        }

        // 3. Today's Routines
        if (visibleRoutines.isNotEmpty()) {
            item {
                SectionHeader(title = "روتین‌های امروز")
                ThemedCard(contentPadding = PaddingValues(vertical = 4.dp)) {
                    visibleRoutines.forEachIndexed { idx, routine ->
                        val checked = snapshot.routineCheckins.any {
                            it.routineId == routine.id && it.memberId == meId && it.date == today
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onToggleRoutine(routine.id) }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { onToggleRoutine(routine.id) },
                                colors = CheckboxDefaults.colors(checkedColor = p.primary)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(routine.title, style = MaterialTheme.typography.bodyMedium, color = p.textPrimary)
                                if (routine.targetMinutes > 0) {
                                    Text(
                                        JalaliCalendar.formatDurationCompact(routine.targetMinutes),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = p.textSecondary
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.padding(end = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                snapshot.members.forEach { mem ->
                                    val done = snapshot.routineCheckins.any {
                                        it.routineId == routine.id && it.memberId == mem.id && it.date == today
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(if (done) memberSlotColor(mem.slot) else p.surfaceVariant)
                                    )
                                }
                            }
                        }
                        if (idx < visibleRoutines.lastIndex) {
                            HorizontalDivider(
                                thickness = 0.5.dp,
                                color = p.border,
                                modifier = Modifier.padding(horizontal = 14.dp)
                            )
                        }
                    }
                }
            }
        }

        // 4. Compact Recent Activity
        item {
            SectionHeader(title = "آخرین فعالیت‌ها")
            if (recentLogs.isEmpty()) {
                ThemedCard {
                    EmptyStateCard(
                        icon = Icons.Outlined.MenuBook,
                        title = "هنوز مطالعه‌ای ثبت نشده",
                        subtitle = "با دکمه «ثبت مطالعه» شروع کنید."
                    )
                }
            } else {
                ThemedCard(contentPadding = PaddingValues(vertical = 4.dp)) {
                    recentLogs.forEachIndexed { idx, log ->
                        val actor = membersById[log.memberId]
                        val subj = subjectsById[log.subjectId]
                        val logReactions = reactionsByActivity[log.id].orEmpty()
                        val cheeredByMe = logReactions.any { it.emoji == "👏" && it.memberId == meId }
                        val cheerCount = logReactions.count { it.emoji == "👏" }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (actor != null) {
                                MemberAvatar(member = actor, size = 34.dp, showLivePulse = false)
                                Spacer(modifier = Modifier.width(10.dp))
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "${actor?.name ?: "عضو"} · ${JalaliCalendar.formatDurationPersian(log.minutes)}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = p.textPrimary
                                )
                                Text(
                                    "${subj?.name ?: "مطالعه"} · ${JalaliCalendar.formatShortPersianDate(log.date)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = p.textSecondary
                                )
                            }
                            Surface(
                                onClick = { onReactActivity(log.id, "👏") },
                                shape = RoundedCornerShape(99.dp),
                                color = if (cheeredByMe) p.primarySoft else p.surfaceVariant,
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = if (cheeredByMe) Icons.Filled.ThumbUp else Icons.Outlined.ThumbUp,
                                        contentDescription = "تشویق",
                                        tint = if (cheeredByMe) p.primary else p.textSecondary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    if (cheerCount > 0) {
                                        Text(
                                            text = JalaliCalendar.toPersianDigits(cheerCount),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (cheeredByMe) p.primary else p.textSecondary
                                        )
                                    }
                                }
                            }
                        }
                        if (idx < recentLogs.lastIndex) {
                            HorizontalDivider(
                                thickness = 0.5.dp,
                                color = p.border,
                                modifier = Modifier.padding(horizontal = 14.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCountdownDialog) {
        var titleInput by remember(examTitle) { mutableStateOf(examTitle) }
        var daysInput by remember(daysLeft) {
            mutableStateOf(daysLeft?.coerceAtLeast(1)?.toString().orEmpty())
        }
        AlertDialog(
            onDismissRequest = { showCountdownDialog = false },
            containerColor = p.surface,
            title = { Text("تنظیم شمارش معکوس") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = titleInput,
                        onValueChange = { titleInput = it },
                        label = { Text("عنوان هدف (مثلاً آزمون پایان‌ترم)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = daysInput,
                        onValueChange = { daysInput = it.filter(Char::isDigit).take(4) },
                        label = { Text("تعداد روز باقی‌مانده") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val days = daysInput.toIntOrNull()
                        if (titleInput.isNotBlank() && days != null && days >= 0) {
                            val cal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, days) }
                            val iso = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
                            onSaveExamCountdown(titleInput, iso)
                            showCountdownDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = p.primary)
                ) { Text("ذخیره") }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (examTargetIso.isNotBlank()) {
                        TextButton(onClick = {
                            onClearExamCountdown()
                            showCountdownDialog = false
                        }) { Text("پاک کردن", color = p.danger) }
                    }
                    TextButton(onClick = { showCountdownDialog = false }) { Text("انصراف") }
                }
            }
        )
    }
}
