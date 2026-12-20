package com.example.domain

import com.example.data.model.*
import java.util.Calendar

object ScoringEngine {
    const val POINTS_PER_MINUTE = 1
    const val POINTS_PER_ROUTINE = 15
    const val POINTS_PER_TASK = 5
    const val POINTS_PER_RULE = 5
    const val BONUS_DAILY_WIN = 50
    const val MIN_STREAK_MINUTES = 15

    private val levelThresholds = listOf(
        0 to "تازه‌کار",
        300 to "رهجو",
        800 to "پیوسته",
        1500 to "مصمم",
        2600 to "جنگجو",
        4200 to "استاد تمرکز",
        6500 to "اسطوره سه‌گاه"
    )

    fun computeLevel(totalPoints: Int): LevelInfo {
        var idx = 0
        for (i in levelThresholds.indices) {
            if (totalPoints >= levelThresholds[i].first) idx = i
        }
        val (minPts, title) = levelThresholds[idx]
        val nextPts = levelThresholds.getOrNull(idx + 1)?.first
        val progress = if (nextPts == null) {
            1f
        } else {
            ((totalPoints - minPts).toFloat() / (nextPts - minPts).toFloat()).coerceIn(0f, 1f)
        }
        return LevelInfo(idx + 1, title, minPts, nextPts, progress)
    }

    fun computeDayPoints(
        snapshot: SegahSnapshot,
        memberId: String,
        date: String
    ): QuadScore {
        val mins = snapshot.studyLogs
            .filter { it.memberId == memberId && it.date == date }
            .sumOf { it.minutes }
        val routines = snapshot.routineCheckins
            .count { it.memberId == memberId && it.date == date }
        val tasks = snapshot.tasks
            .count { it.memberId == memberId && it.date == date && it.isDone }
        val squadRules = snapshot.ruleCheckins
            .count { it.memberId == memberId && it.date == date && it.status == "kept" }
        val personalRules = snapshot.personalRules
            .count { it.memberId == memberId && (date in it.checkedDates || (date == JalaliCalendar.todayIso() && it.checkedToday)) }
        val rulesTotal = squadRules + personalRules
        val pts = (mins * POINTS_PER_MINUTE) +
            (routines * POINTS_PER_ROUTINE) +
            (tasks * POINTS_PER_TASK) +
            (rulesTotal * POINTS_PER_RULE)
        return QuadScore(mins, routines, tasks, rulesTotal, pts)
    }

    data class QuadScore(
        val studyMinutes: Int,
        val routineCount: Int,
        val taskCount: Int,
        val ruleCount: Int,
        val totalPoints: Int
    )

    fun computeStreak(
        snapshot: SegahSnapshot,
        memberId: String,
        todayIso: String = JalaliCalendar.todayIso()
    ): Int {
        val minsByDate = snapshot.studyLogs
            .filter { it.memberId == memberId }
            .groupBy { it.date }
            .mapValues { entry -> entry.value.sumOf { it.minutes } }

        val todayActive = (minsByDate[todayIso] ?: 0) >= MIN_STREAK_MINUTES
        var cursorOffset = if (todayActive) 0 else -1
        var streak = 0
        for (i in 0 until 365) {
            val d = JalaliCalendar.offsetDaysIso(cursorOffset - i, todayIso)
            if ((minsByDate[d] ?: 0) >= MIN_STREAK_MINUTES) {
                streak++
            } else {
                break
            }
        }
        return streak
    }

    fun rankForDate(
        snapshot: SegahSnapshot,
        date: String = JalaliCalendar.todayIso()
    ): List<DailyMemberScore> {
        val todayIso = JalaliCalendar.todayIso()
        val raw = snapshot.members.map { member ->
            val q = computeDayPoints(snapshot, member.id, date)
            val streak = computeStreak(snapshot, member.id, todayIso)
            Triple(member, q, streak)
        }.sortedWith(
            compareByDescending<Triple<Member, QuadScore, Int>> { it.second.totalPoints }
                .thenByDescending { it.second.studyMinutes }
                .thenByDescending { it.third }
        )

        val maxPts = raw.maxOfOrNull { it.second.totalPoints } ?: 0
        val minPts = raw.minOfOrNull { it.second.totalPoints } ?: 0
        val activeMembers = raw.count { it.second.totalPoints > 0 }
        val tiedFirstCount = raw.count { it.second.totalPoints == maxPts && maxPts > 0 }
        val tiedLastCount = raw.count { it.second.totalPoints == minPts && minPts > 0 }

        return raw.mapIndexed { index, (member, q, streak) ->
            val status = when {
                q.totalPoints == 0 -> DayRankStatus.NOT_STARTED
                tiedFirstCount > 1 && q.totalPoints == maxPts -> DayRankStatus.TIED_FIRST
                q.totalPoints == maxPts -> DayRankStatus.WINNER
                activeMembers > 1 && q.totalPoints == minPts && tiedLastCount > 1 -> DayRankStatus.TIED_LAST
                activeMembers > 1 && q.totalPoints == minPts -> DayRankStatus.BEHIND
                else -> DayRankStatus.CHASING
            }
            DailyMemberScore(
                member = member,
                studyMinutes = q.studyMinutes,
                routineCount = q.routineCount,
                taskCount = q.taskCount,
                ruleCount = q.ruleCount,
                totalPoints = q.totalPoints,
                streak = streak,
                rank = index + 1,
                status = status
            )
        }
    }

    fun computeAllTimeWins(snapshot: SegahSnapshot, todayIso: String = JalaliCalendar.todayIso()): Map<String, Int> {
        val studyByMemberDate = snapshot.studyLogs
            .filter { it.date < todayIso }
            .groupBy { it.memberId to it.date }
            .mapValues { e -> e.value.sumOf { it.minutes } }
        val routineByMemberDate = snapshot.routineCheckins
            .filter { it.date < todayIso }
            .groupingBy { it.memberId to it.date }
            .eachCount()
        val taskByMemberDate = snapshot.tasks
            .filter { it.date < todayIso && it.isDone }
            .groupingBy { it.memberId to it.date }
            .eachCount()
        val ruleByMemberDate = snapshot.ruleCheckins
            .filter { it.date < todayIso && it.status == "kept" }
            .groupingBy { it.memberId to it.date }
            .eachCount()

        val pastDates = buildSet {
            studyByMemberDate.keys.forEach { add(it.second) }
            routineByMemberDate.keys.forEach { add(it.second) }
            taskByMemberDate.keys.forEach { add(it.second) }
            ruleByMemberDate.keys.forEach { add(it.second) }
        }
        val wins = mutableMapOf<String, Int>()
        snapshot.members.forEach { wins[it.id] = 0 }

        for (d in pastDates) {
            var bestPts = 0
            var bestMins = 0
            var bestId: String? = null
            var tied = false
            for (m in snapshot.members) {
                val key = m.id to d
                val mins = studyByMemberDate[key] ?: 0
                val pts = (mins * POINTS_PER_MINUTE) +
                    ((routineByMemberDate[key] ?: 0) * POINTS_PER_ROUTINE) +
                    ((taskByMemberDate[key] ?: 0) * POINTS_PER_TASK) +
                    ((ruleByMemberDate[key] ?: 0) * POINTS_PER_RULE)
                if (pts <= 0) continue
                when {
                    pts > bestPts || (pts == bestPts && mins > bestMins) -> {
                        bestPts = pts
                        bestMins = mins
                        bestId = m.id
                        tied = false
                    }
                    pts == bestPts && mins == bestMins -> {
                        tied = true
                    }
                }
            }
            if (!tied && bestId != null) {
                wins[bestId] = (wins[bestId] ?: 0) + 1
            }
        }
        return wins
    }

    fun computeProfileStats(
        snapshot: SegahSnapshot,
        member: Member,
        todayIso: String = JalaliCalendar.todayIso(),
        precomputedWins: Map<String, Int>? = null
    ): MemberProfileStats {
        val logs = snapshot.studyLogs.filter { it.memberId == member.id }
        val totalMinutes = logs.sumOf { it.minutes }
        val totalSessions = logs.size
        val activeDates = logs.map { it.date }.toSet()
        val longestSession = logs.maxOfOrNull { it.minutes } ?: 0
        val routinesDone = snapshot.routineCheckins.count { it.memberId == member.id }
        val tasksDone = snapshot.tasks.count { it.memberId == member.id && it.isDone }
        val rulesDone = snapshot.ruleCheckins.count { it.memberId == member.id && it.status == "kept" } +
            snapshot.personalRules.filter { it.memberId == member.id }.sumOf { it.checkedDates.size.coerceAtLeast(if (it.checkedToday) 1 else 0) }

        val winsMap = precomputedWins ?: computeAllTimeWins(snapshot, todayIso)
        val wins = winsMap[member.id] ?: 0
        val basePts = (totalMinutes * POINTS_PER_MINUTE) +
            (routinesDone * POINTS_PER_ROUTINE) +
            (tasksDone * POINTS_PER_TASK) +
            (rulesDone * POINTS_PER_RULE)
        val bonusPts = wins * BONUS_DAILY_WIN
        val totalPts = basePts + bonusPts
        val streak = computeStreak(snapshot, member.id, todayIso)
        val level = computeLevel(totalPts)

        val badges = listOf(
            HonorBadge(
                id = "first_win",
                title = "اولین پیروزی روزانه",
                description = "کسب حداقل یک برد روزانه",
                emoji = "🥇",
                unlocked = wins >= 1
            ),
            HonorBadge(
                id = "star_compete",
                title = "ستاره رقابت",
                description = "کسب ۳ برد روزانه",
                emoji = "🌟",
                unlocked = wins >= 3
            ),
            HonorBadge(
                id = "five_day_streak",
                title = "پنج روز بی‌وقفه",
                description = "زنجیره حداقل ۵ روز پیاپی",
                emoji = "🔥",
                unlocked = streak >= 5
            ),
            HonorBadge(
                id = "ten_golden_hours",
                title = "ده ساعت طلایی",
                description = "مجموع ۶۰۰ دقیقه مطالعه",
                emoji = "⏳",
                unlocked = totalMinutes >= 600
            ),
            HonorBadge(
                id = "deep_focus",
                title = "تمرکز عمیق",
                description = "ثبت یک جلسه حداقل ۹۰ دقیقه‌ای",
                emoji = "🧠",
                unlocked = longestSession >= 90
            ),
            HonorBadge(
                id = "plan_keeper",
                title = "پایبند به برنامه",
                description = "تکمیل ۵ روتین یا کار روزانه",
                emoji = "✅",
                unlocked = (routinesDone + tasksDone) >= 5
            )
        )

        return MemberProfileStats(
            member = member,
            totalMinutes = totalMinutes,
            totalSessions = totalSessions,
            totalDaysActive = activeDates.size,
            winCount = wins,
            basePoints = basePts,
            bonusPoints = bonusPts,
            totalPoints = totalPts,
            streak = streak,
            longestSession = longestSession,
            level = level,
            badges = badges
        )
    }

    fun computeRangeLeaderboard(
        snapshot: SegahSnapshot,
        days: Int,
        todayIso: String = JalaliCalendar.todayIso()
    ): List<DailyMemberScore> {
        val dates = (0 until days).map { JalaliCalendar.offsetDaysIso(-it, todayIso) }.toSet()
        val studyByMember = snapshot.studyLogs
            .filter { it.date in dates }
            .groupBy { it.memberId }
            .mapValues { e -> e.value.sumOf { it.minutes } }
        val routinesByMember = snapshot.routineCheckins
            .filter { it.date in dates }
            .groupingBy { it.memberId }
            .eachCount()
        val tasksByMember = snapshot.tasks
            .filter { it.date in dates && it.isDone }
            .groupingBy { it.memberId }
            .eachCount()
        val rulesByMember = snapshot.ruleCheckins
            .filter { it.date in dates && it.status == "kept" }
            .groupingBy { it.memberId }
            .eachCount()

        return snapshot.members.map { member ->
            val mins = studyByMember[member.id] ?: 0
            val routines = routinesByMember[member.id] ?: 0
            val tasks = tasksByMember[member.id] ?: 0
            val rules = rulesByMember[member.id] ?: 0
            val pts = (mins * POINTS_PER_MINUTE) +
                (routines * POINTS_PER_ROUTINE) +
                (tasks * POINTS_PER_TASK) +
                (rules * POINTS_PER_RULE)
            val streak = computeStreak(snapshot, member.id, todayIso)
            DailyMemberScore(
                member = member,
                studyMinutes = mins,
                routineCount = routines,
                taskCount = tasks,
                ruleCount = rules,
                totalPoints = pts,
                streak = streak,
                rank = 1,
                status = if (pts > 0) DayRankStatus.CHASING else DayRankStatus.NOT_STARTED
            )
        }.sortedWith(
            compareByDescending<DailyMemberScore> { it.totalPoints }
                .thenByDescending { it.studyMinutes }
        ).mapIndexed { index, item ->
            item.copy(
                rank = index + 1,
                status = when {
                    item.totalPoints == 0 -> DayRankStatus.NOT_STARTED
                    index == 0 -> DayRankStatus.WINNER
                    else -> DayRankStatus.CHASING
                }
            )
        }
    }

    fun computeAllHeadToHead(
        snapshot: SegahSnapshot,
        todayIso: String = JalaliCalendar.todayIso()
    ): List<HeadToHeadResult> {
        if (snapshot.members.size < 2) return emptyList()
        val dates = (1..30).map { JalaliCalendar.offsetDaysIso(-it, todayIso) }.toSet()
        val studyByMD = snapshot.studyLogs
            .filter { it.date in dates }
            .groupBy { it.memberId to it.date }
            .mapValues { e -> e.value.sumOf { it.minutes } }
        val routineByMD = snapshot.routineCheckins
            .filter { it.date in dates }
            .groupingBy { it.memberId to it.date }
            .eachCount()
        val taskByMD = snapshot.tasks
            .filter { it.date in dates && it.isDone }
            .groupingBy { it.memberId to it.date }
            .eachCount()
        val ruleByMD = snapshot.ruleCheckins
            .filter { it.date in dates && it.status == "kept" }
            .groupingBy { it.memberId to it.date }
            .eachCount()

        val ptsByMD = mutableMapOf<Pair<String, String>, Int>()
        for (m in snapshot.members) {
            for (d in dates) {
                val key = m.id to d
                val pts = ((studyByMD[key] ?: 0) * POINTS_PER_MINUTE) +
                    ((routineByMD[key] ?: 0) * POINTS_PER_ROUTINE) +
                    ((taskByMD[key] ?: 0) * POINTS_PER_TASK) +
                    ((ruleByMD[key] ?: 0) * POINTS_PER_RULE)
                if (pts > 0) ptsByMD[key] = pts
            }
        }

        val out = mutableListOf<HeadToHeadResult>()
        for (i in snapshot.members.indices) {
            for (j in i + 1 until snapshot.members.size) {
                val a = snapshot.members[i]
                val b = snapshot.members[j]
                var aw = 0
                var bw = 0
                var ties = 0
                for (d in dates) {
                    val ap = ptsByMD[a.id to d] ?: 0
                    val bp = ptsByMD[b.id to d] ?: 0
                    if (ap == 0 && bp == 0) continue
                    when {
                        ap > bp -> aw++
                        bp > ap -> bw++
                        else -> ties++
                    }
                }
                out.add(HeadToHeadResult(a, b, aw, bw, ties))
            }
        }
        return out
    }

    data class HeadToHeadResult(
        val first: Member,
        val second: Member,
        val firstWins: Int,
        val secondWins: Int,
        val ties: Int
    )

    fun computeHeadToHead(
        snapshot: SegahSnapshot,
        aId: String,
        bId: String,
        todayIso: String = JalaliCalendar.todayIso()
    ): Triple<Int, Int, Int> {
        val dates = (1..30).map { JalaliCalendar.offsetDaysIso(-it, todayIso) }
        var aWins = 0
        var bWins = 0
        var ties = 0
        for (d in dates) {
            val aPts = computeDayPoints(snapshot, aId, d).totalPoints
            val bPts = computeDayPoints(snapshot, bId, d).totalPoints
            if (aPts == 0 && bPts == 0) continue
            when {
                aPts > bPts -> aWins++
                bPts > aPts -> bWins++
                else -> ties++
            }
        }
        return Triple(aWins, bWins, ties)
    }

    fun computeTimeOfDayBuckets(snapshot: SegahSnapshot, days: Int = 30): Map<String, Int> {
        val today = JalaliCalendar.todayIso()
        val allowed = (0 until days).map { JalaliCalendar.offsetDaysIso(-it, today) }.toSet()
        val buckets = linkedMapOf(
            "صبح" to 0,
            "ظهر" to 0,
            "عصر" to 0,
            "شب" to 0
        )
        snapshot.studyLogs.filter { it.date in allowed }.forEach { log ->
            val ts = if (log.startedAt > 0) log.startedAt else log.createdAt
            if (ts <= 0L) {
                buckets["عصر"] = (buckets["عصر"] ?: 0) + log.minutes
                return@forEach
            }
            val cal = Calendar.getInstance().apply { timeInMillis = ts }
            val hour = cal.get(Calendar.HOUR_OF_DAY)
            val key = when (hour) {
                in 5..11 -> "صبح"
                in 12..15 -> "ظهر"
                in 16..20 -> "عصر"
                else -> "شب"
            }
            buckets[key] = (buckets[key] ?: 0) + log.minutes
        }
        return buckets
    }

    fun buildDailyMotivation(
        snapshot: SegahSnapshot,
        meId: String,
        todayIso: String = JalaliCalendar.todayIso()
    ): Pair<String, String> {
        val ranked = rankForDate(snapshot, todayIso)
        val meRank = ranked.firstOrNull { it.member.id == meId }
        val leader = ranked.firstOrNull()
        val second = ranked.getOrNull(1)
        if (meRank == null || leader == null) {
            return "امروز فرصتی تازه برای تمرکز است" to "اولین جلسه مطالعه‌ات را ثبت کن تا رقابت دوستانه شروع شود."
        }
        return when {
            meRank.totalPoints == 0 ->
                "شروع آرام، بهترین شروع است" to "حتی یک جلسه کوتاه ۱۵ دقیقه‌ای زنجیره امروزت را روشن می‌کند."
            meRank.rank == 1 && second != null && second.totalPoints > 0 -> {
                val gap = meRank.totalPoints - second.totalPoints
                "صدر جدول در دست توست" to "با ${JalaliCalendar.toPersianDigits(gap)} امتیاز فاصله نسبت به ${second.member.name} پیشتاز هستی."
            }
            meRank.rank == 1 ->
                "پیشتاز امروز" to "تا الان ${JalaliCalendar.toPersianDigits(meRank.totalPoints)} امتیاز گرفته‌ای. همین ریتم را حفظ کن."
            else -> {
                val gap = leader.totalPoints - meRank.totalPoints
                "فاصله تا صدر فقط ${JalaliCalendar.toPersianDigits(gap)} امتیاز" to "یک جلسه متمرکز می‌تواند جایگاهت را به رتبه اول برساند."
            }
        }
    }

    fun buildTodayStatsShareText(snapshot: SegahSnapshot, memberId: String): String {
        val today = JalaliCalendar.todayIso()
        val ranked = rankForDate(snapshot, today)
        val mine = ranked.firstOrNull { it.member.id == memberId } ?: return ""
        return buildString {
            append("گزارش امروز من (${JalaliCalendar.formatShortPersianDate(today)})\n")
            append("مطالعه: ${JalaliCalendar.formatDurationPersian(mine.studyMinutes)}\n")
            append("امتیاز امروز: ${JalaliCalendar.toPersianDigits(mine.totalPoints)}\n")
            append("روتین: ${JalaliCalendar.toPersianDigits(mine.routineCount)} | کارها: ${JalaliCalendar.toPersianDigits(mine.taskCount)}\n")
            append("زنجیره: ${JalaliCalendar.toPersianDigits(mine.streak)} روز | رتبه: ${JalaliCalendar.toPersianDigits(mine.rank)} (${mine.status.label})")
        }
    }

    fun isSafeWebUrl(url: String): Boolean {
        val lower = url.trim().lowercase()
        return lower.startsWith("http://") || lower.startsWith("https://")
    }

    fun isSafeHttpsImageUrl(url: String): Boolean {
        val lower = url.trim().lowercase()
        return lower.startsWith("https://")
    }
}
