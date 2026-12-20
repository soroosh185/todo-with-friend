package com.example.data.model

import androidx.compose.runtime.Immutable

enum class AppTab(
    val route: String,
    val title: String,
    val shortTitle: String,
    val showInBottomBar: Boolean
) {
    DASHBOARD("dashboard", "داشبورد امروز", "امروز", true),
    TIMER("timer", "ثبت و تایمر", "تایمر", true),
    COMPETE("compete", "رقابت و نمودار", "رقابت", true),
    CHAT("chat", "گروه چت", "چت", true),
    PLAN("plan", "برنامه و روتین", "برنامه", true),
    NOTES("notes", "یادداشت و منابع", "یادداشت", false),
    SETTINGS("settings", "تنظیمات و اعضا", "تنظیمات", false)
}

enum class SegahThemeId(
    val id: String,
    val title: String,
    val mood: String,
    val isDark: Boolean
) {
    BLOOM_GARDEN("bloom_garden", "باغِ شکوفه", "شاد، لطیف و بهاری با طرح شکوفه", false),
    OBSIDIAN_FORGE("obsidian_forge", "شبِ فولادی", "تاریک، جدی و پرانرژی با رگه‌های سرخ", true),
    BOTANICAL_NIGHT("botanical_night", "جنگلِ مهتاب", "آرام، سرسبز و شبانه با درخشش زمردی", true),
    CYBER_IRON("cyber_iron", "آهن و رعد", "صنعتی، دقیق و مدرن با شبکه کهربایی", true),
    CLASSIC_LIGHT("classic_light", "ساده روشن", "مینیمال، تمیز و پرکنتراست روزانه", false),
    CLASSIC_DARK("classic_dark", "ساده تاریک", "مینیمال، آرام و مناسب مطالعه شب", true);

    companion object {
        fun fromId(raw: String?): SegahThemeId =
            entries.firstOrNull { it.id == raw } ?: CLASSIC_LIGHT
    }
}

enum class AvatarFrame(val id: String, val label: String) {
    SIMPLE("simple", "ساده"),
    RING("ring", "حلقه"),
    BLOOM("bloom", "گل"),
    FORGE("forge", "فولاد"),
    GOLD("gold", "طلایی");

    companion object {
        fun fromId(raw: String?): AvatarFrame =
            entries.firstOrNull { it.id == raw } ?: SIMPLE
    }
}

enum class StudyStyle(val id: String, val label: String) {
    MORNING("morning", "سحرخیز (صبح)"),
    AFTERNOON("afternoon", "میان‌روز (عصر)"),
    NIGHT("night", "شب‌زنده‌دار (شب)"),
    FLEXIBLE("flexible", "انعطاف‌پذیر");

    companion object {
        fun fromId(raw: String?): StudyStyle =
            entries.firstOrNull { it.id == raw } ?: FLEXIBLE
    }
}

enum class DayRankStatus(val label: String) {
    WINNER("برنده امروز"),
    TIED_FIRST("مساوی در صدر"),
    CHASING("در تعقیب صدر"),
    BEHIND("نیازمند جبران"),
    TIED_LAST("مساوی در انتها"),
    NOT_STARTED("هنوز شروع نشده")
}

@Immutable
data class AuthUser(
    val id: String = "",
    val username: String = "",
    val memberId: String = "",
    val isAdmin: Boolean = false
)

@Immutable
data class SquadInfo(
    val id: String = "default",
    val name: String = "سه‌گاه",
    val dailyGroupGoalMinutes: Int = 480,
    val weeklyPact: String = "",
    val stateVersion: Long = 1L
)

@Immutable
data class Member(
    val id: String,
    val slot: Int,
    val name: String,
    val username: String = "",
    val hasAccount: Boolean = false,
    val isAdmin: Boolean = false,
    val themeId: SegahThemeId = SegahThemeId.CLASSIC_LIGHT,
    val avatarEmoji: String = "📚",
    val avatarUrl: String = "",
    val avatarBgColor: String = "",
    val avatarFrame: AvatarFrame = AvatarFrame.SIMPLE,
    val statusText: String = "",
    val bio: String = "",
    val favoriteSubjectId: String = "",
    val studyStyle: StudyStyle = StudyStyle.FLEXIBLE,
    val majorGoal: String = "",
    val motto: String = "",
    val dailyGoalMinutes: Int = 180,
    val isStudying: Boolean = false,
    val studyingSubjectId: String = "",
    val studyingStartedAt: Long = 0L
)

@Immutable
data class StudySubject(
    val id: String,
    val name: String,
    val colorHex: String,
    val iconEmoji: String = "📘",
    val isDefault: Boolean = false
)

@Immutable
data class StudyLog(
    val id: String,
    val memberId: String,
    val subjectId: String,
    val minutes: Int,
    val date: String, // yyyy-MM-dd (Gregorian ISO)
    val startedAt: Long = 0L,
    val note: String = "",
    val routineId: String? = null,
    val createdAt: Long = 0L
)

@Immutable
data class RoutineItem(
    val id: String,
    val title: String,
    val scope: String = "group", // "group" or "personal"
    val ownerId: String = "",
    val subjectId: String = "",
    val targetMinutes: Int = 0
)

@Immutable
data class RoutineCheckin(
    val id: String,
    val routineId: String,
    val memberId: String,
    val date: String,
    val autoLogId: String? = null
)

@Immutable
data class TaskItem(
    val id: String,
    val memberId: String,
    val title: String,
    val date: String,
    val subjectId: String = "",
    val plannedMinutes: Int = 0,
    val isDone: Boolean = false,
    val createdAt: Long = 0L
)

@Immutable
data class SquadRule(
    val id: String,
    val title: String,
    val type: String = "do", // "do" or "dont"
    val targetMemberId: String? = null, // null = everyone
    val createdBy: String = ""
)

@Immutable
data class RuleCheckin(
    val id: String,
    val ruleId: String,
    val memberId: String,
    val date: String,
    val status: String // "kept" or "violated"
)

@Immutable
data class PersonalRule(
    val id: String,
    val memberId: String,
    val title: String,
    val type: String = "do",
    val checkedToday: Boolean = false,
    val checkedDates: List<String> = emptyList()
)

@Immutable
data class NoteItem(
    val id: String,
    val authorId: String,
    val subjectId: String = "",
    val title: String,
    val content: String,
    val linkUrl: String = "",
    val isPinned: Boolean = false,
    val starredBy: List<String> = emptyList(),
    val createdAt: Long = 0L
)

@Immutable
data class ReactionItem(
    val id: String,
    val targetType: String, // "message" or "activity"
    val targetId: String,
    val memberId: String,
    val emoji: String
)

@Immutable
data class ChatMessage(
    val id: String,
    val senderId: String,
    val text: String,
    val replyToId: String? = null,
    val replyPreviewText: String = "",
    val replySenderName: String = "",
    val linkUrl: String = "",
    val linkTitle: String = "",
    val messageType: String = "text", // "text" or "stats"
    val isEdited: Boolean = false,
    val createdAt: Long = 0L
)

@Immutable
data class AppNotification(
    val id: String,
    val type: String,
    val title: String,
    val body: String,
    val actorId: String = "",
    val isRead: Boolean = false,
    val createdAt: Long = 0L
)

@Immutable
data class SegahSnapshot(
    val version: Long = 0L,
    val user: AuthUser = AuthUser(),
    val squad: SquadInfo = SquadInfo(),
    val members: List<Member> = emptyList(),
    val subjects: List<StudySubject> = emptyList(),
    val studyLogs: List<StudyLog> = emptyList(),
    val routines: List<RoutineItem> = emptyList(),
    val routineCheckins: List<RoutineCheckin> = emptyList(),
    val tasks: List<TaskItem> = emptyList(),
    val squadRules: List<SquadRule> = emptyList(),
    val ruleCheckins: List<RuleCheckin> = emptyList(),
    val personalRules: List<PersonalRule> = emptyList(),
    val notes: List<NoteItem> = emptyList(),
    val messages: List<ChatMessage> = emptyList(),
    val reactions: List<ReactionItem> = emptyList(),
    val notifications: List<AppNotification> = emptyList()
)

sealed interface AuthCheckResult {
    data object NeedsServerConfig : AuthCheckResult
    data class ConfigMissing(val message: String) : AuthCheckResult
    data class NeedsAdminSetup(val defaultUsername: String = "soroosh") : AuthCheckResult
    data object NeedsLogin : AuthCheckResult
    data class Authenticated(val user: AuthUser) : AuthCheckResult
    data class Error(val message: String) : AuthCheckResult
}

data class DailyMemberScore(
    val member: Member,
    val studyMinutes: Int,
    val routineCount: Int,
    val taskCount: Int,
    val ruleCount: Int,
    val totalPoints: Int,
    val streak: Int,
    val rank: Int,
    val status: DayRankStatus
)

data class LevelInfo(
    val index: Int,
    val title: String,
    val minPoints: Int,
    val nextLevelPoints: Int?,
    val progress: Float
)

data class HonorBadge(
    val id: String,
    val title: String,
    val description: String,
    val emoji: String,
    val unlocked: Boolean
)

data class MemberProfileStats(
    val member: Member,
    val totalMinutes: Int,
    val totalSessions: Int,
    val totalDaysActive: Int,
    val winCount: Int,
    val basePoints: Int,
    val bonusPoints: Int,
    val totalPoints: Int,
    val streak: Int,
    val longestSession: Int,
    val level: LevelInfo,
    val badges: List<HonorBadge>
)

data class ActiveTimerState(
    val isRunning: Boolean = false,
    val isPaused: Boolean = false,
    val isPomodoro: Boolean = false,
    val pomodoroMinutes: Int = 25,
    val subjectId: String = "",
    val startedWallClockMs: Long = 0L,
    val elapsedSeconds: Long = 0L,
    val pendingSaveSeconds: Long = 0L,
    val showSaveDialog: Boolean = false
)

sealed interface ApiOutcome<out T> {
    data class Success<T>(val data: T) : ApiOutcome<T>
    data class Failure(
        val message: String,
        val httpCode: Int = 0,
        val errorCode: String = ""
    ) : ApiOutcome<Nothing>
}
