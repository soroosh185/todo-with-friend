package com.example.ui.viewmodel

import android.app.Application
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.SegahPreferences
import com.example.data.model.*
import com.example.data.network.SegahApiClient
import com.example.data.repository.SegahRepository
import com.example.domain.JalaliCalendar
import com.example.domain.ScoringEngine
import com.example.notifications.SegahNotificationHelper
import com.example.notifications.SegahNotificationScheduler
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface AuthPhase {
    data object Checking : AuthPhase
    data object NeedsServerConfig : AuthPhase
    data class ConfigMissing(val message: String) : AuthPhase
    data class NeedsAdminSetup(val defaultUsername: String) : AuthPhase
    data object NeedsLogin : AuthPhase
    data class Error(val message: String) : AuthPhase
    data object Authenticated : AuthPhase
}

data class SegahUiState(
    val authPhase: AuthPhase = AuthPhase.Checking,
    val serverUrlInput: String = "",
    val currentTab: AppTab = AppTab.DASHBOARD,
    val snapshot: SegahSnapshot = SegahSnapshot(),
    val activeThemeId: SegahThemeId = SegahThemeId.CLASSIC_LIGHT,
    val isBusy: Boolean = false,
    val authError: String? = null,
    val toastMessage: String? = null,
    val showQuickLogModal: Boolean = false,
    val editingLog: StudyLog? = null,
    val showNotificationsDrawer: Boolean = false,
    val showThemePickerModal: Boolean = false,
    val viewingProfileMember: Member? = null,
    val timer: ActiveTimerState = ActiveTimerState(),
    val lastSyncedAtMs: Long = 0L,
    val notificationsEnabled: Boolean = true,
    val lastCredentialCopyNotice: String? = null,
    val examTitle: String = "",
    val examTargetIso: String = ""
) {
    val me: Member? get() = snapshot.members.firstOrNull { it.id == snapshot.user.memberId }
    val unreadCount: Int get() = snapshot.notifications.count { !it.isRead }
    val studyingMembers: List<Member> get() = snapshot.members.filter { it.isStudying }
    val lastUsername: String get() = snapshot.user.username
}

class SegahViewModel(application: Application) : AndroidViewModel(application) {
    val preferences = SegahPreferences(application)
    private val apiClient = SegahApiClient(application, preferences)
    private val repository = SegahRepository(apiClient, preferences)

    private val _uiState = MutableStateFlow(
        SegahUiState(
            serverUrlInput = preferences.serverBaseUrl,
            activeThemeId = preferences.lastThemeId,
            notificationsEnabled = preferences.notificationsEnabled,
            examTitle = preferences.examTitle,
            examTargetIso = preferences.examTargetIso
        )
    )
    val uiState: StateFlow<SegahUiState> = _uiState.asStateFlow()

    private var pollJob: Job? = null
    private var timerJob: Job? = null
    private var isAppForeground = true
    private var timerStartRealtimeMs = 0L
    private var timerAccumulatedSeconds = 0L

    init {
        SegahNotificationHelper.ensureChannel(application)
        checkConnectionAndAuth()
    }

    fun setAppForeground(foreground: Boolean) {
        isAppForeground = foreground
        val appCtx = getApplication<Application>()
        if (foreground) {
            if (_uiState.value.authPhase == AuthPhase.Authenticated) {
                startPollingLoop()
            }
        } else {
            pollJob?.cancel()
            if (_uiState.value.authPhase == AuthPhase.Authenticated && preferences.notificationsEnabled) {
                SegahNotificationScheduler.schedule(appCtx)
                SegahNotificationScheduler.scheduleQuickCheck(appCtx)
            }
        }
    }

    fun updateServerUrlInput(url: String) {
        _uiState.update { it.copy(serverUrlInput = url, authError = null) }
    }

    fun connectToServer() {
        val raw = _uiState.value.serverUrlInput.trim()
        if (raw.isEmpty()) {
            _uiState.update { it.copy(authError = "لطفاً آدرس وب‌سایت سه‌گاه را وارد کنید.") }
            return
        }
        repository.setServerUrl(raw)
        _uiState.update { it.copy(serverUrlInput = preferences.serverBaseUrl, authError = null) }
        checkConnectionAndAuth()
    }

    fun clearServerUrl() {
        pollJob?.cancel()
        repository.setServerUrl("")
        _uiState.update {
            it.copy(
                authPhase = AuthPhase.NeedsServerConfig,
                serverUrlInput = "",
                authError = null
            )
        }
    }

    fun checkConnectionAndAuth() {
        viewModelScope.launch {
            _uiState.update { it.copy(authPhase = AuthPhase.Checking, authError = null, isBusy = true) }
            when (val res = repository.checkAuthStatus()) {
                AuthCheckResult.NeedsServerConfig -> {
                    _uiState.update { it.copy(authPhase = AuthPhase.NeedsServerConfig, isBusy = false) }
                }
                is AuthCheckResult.ConfigMissing -> {
                    _uiState.update {
                        it.copy(authPhase = AuthPhase.ConfigMissing(res.message), isBusy = false)
                    }
                }
                is AuthCheckResult.NeedsAdminSetup -> {
                    _uiState.update {
                        it.copy(
                            authPhase = AuthPhase.NeedsAdminSetup(res.defaultUsername),
                            isBusy = false
                        )
                    }
                }
                AuthCheckResult.NeedsLogin -> {
                    _uiState.update { it.copy(authPhase = AuthPhase.NeedsLogin, isBusy = false) }
                }
                is AuthCheckResult.Authenticated -> {
                    loadInitialState()
                }
                is AuthCheckResult.Error -> {
                    _uiState.update {
                        it.copy(
                            authPhase = AuthPhase.Error(res.message),
                            authError = res.message,
                            isBusy = false
                        )
                    }
                }
            }
        }
    }

    private suspend fun loadInitialState() {
        when (val stateRes = repository.fetchState()) {
            is ApiOutcome.Success -> {
                applySnapshot(stateRes.data)
                _uiState.update {
                    it.copy(
                        authPhase = AuthPhase.Authenticated,
                        isBusy = false,
                        authError = null
                    )
                }
                startPollingLoop()
            }
            is ApiOutcome.Failure -> {
                if (stateRes.httpCode == 401) {
                    _uiState.update {
                        it.copy(authPhase = AuthPhase.NeedsLogin, isBusy = false, authError = null)
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            authPhase = AuthPhase.Error(stateRes.message),
                            authError = stateRes.message,
                            isBusy = false
                        )
                    }
                }
            }
        }
    }

    fun setupAdmin(password: String) {
        if (password.length < 6) {
            _uiState.update { it.copy(authError = "رمز عبور باید حداقل ۶ کاراکتر باشد.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, authError = null) }
            when (val res = repository.setupAdmin(password)) {
                is ApiOutcome.Success -> {
                    applySnapshot(res.data)
                    _uiState.update {
                        it.copy(authPhase = AuthPhase.Authenticated, isBusy = false)
                    }
                    showToast("حساب مدیر سروش با موفقیت ساخته شد.")
                    startPollingLoop()
                }
                is ApiOutcome.Failure -> {
                    _uiState.update { it.copy(isBusy = false, authError = res.message) }
                }
            }
        }
    }

    fun login(username: String, password: String) {
        if (username.isBlank() || password.isEmpty()) {
            _uiState.update { it.copy(authError = "نام کاربری و رمز عبور را وارد کنید.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, authError = null) }
            when (val res = repository.login(username, password)) {
                is ApiOutcome.Success -> {
                    applySnapshot(res.data)
                    _uiState.update {
                        it.copy(authPhase = AuthPhase.Authenticated, isBusy = false)
                    }
                    showToast("خوش آمدی ${res.data.members.firstOrNull { m -> m.id == res.data.user.memberId }?.name.orEmpty()}")
                    startPollingLoop()
                }
                is ApiOutcome.Failure -> {
                    _uiState.update { it.copy(isBusy = false, authError = res.message) }
                }
            }
        }
    }

    fun logout() {
        pollJob?.cancel()
        timerJob?.cancel()
        SegahNotificationScheduler.cancel(getApplication())
        preferences.lastNotifiedAtMs = 0L
        preferences.lastNotifiedId = ""
        preferences.lastSnapshotVersion = 0L
        viewModelScope.launch {
            repository.logout()
            _uiState.update {
                SegahUiState(
                    authPhase = AuthPhase.NeedsLogin,
                    serverUrlInput = preferences.serverBaseUrl,
                    activeThemeId = preferences.lastThemeId,
                    notificationsEnabled = preferences.notificationsEnabled,
                    examTitle = preferences.examTitle,
                    examTargetIso = preferences.examTargetIso
                )
            }
        }
    }

    private fun startPollingLoop() {
        pollJob?.cancel()
        pollJob = viewModelScope.launch {
            while (isAppForeground && _uiState.value.authPhase == AuthPhase.Authenticated) {
                val tab = _uiState.value.currentTab
                val delayMs = if (tab == AppTab.CHAT || tab == AppTab.TIMER) 4000L else 10000L
                delay(delayMs)
                if (!isAppForeground || _uiState.value.authPhase != AuthPhase.Authenticated) break
                val currentVersion = _uiState.value.snapshot.version
                when (val res = repository.poll(currentVersion)) {
                    is ApiOutcome.Success -> {
                        val updated = res.data
                        if (updated != null) {
                            applySnapshot(updated)
                        }
                    }
                    is ApiOutcome.Failure -> {
                        if (res.httpCode == 401) {
                            pollJob?.cancel()
                            _uiState.update {
                                it.copy(
                                    authPhase = AuthPhase.NeedsLogin,
                                    authError = "نشست شما منقضی شده است. دوباره وارد شوید."
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    fun selectTab(tab: AppTab) {
        _uiState.update { it.copy(currentTab = tab) }
        if (_uiState.value.authPhase == AuthPhase.Authenticated) {
            startPollingLoop()
        }
    }

    fun refreshNow() {
        viewModelScope.launch {
            when (val res = repository.fetchState()) {
                is ApiOutcome.Success -> applySnapshot(res.data)
                is ApiOutcome.Failure -> showToast(res.message)
            }
        }
    }

    private fun applySnapshot(newSnap: SegahSnapshot) {
        val me = newSnap.members.firstOrNull { it.id == newSnap.user.memberId }
        val theme = me?.themeId ?: _uiState.value.activeThemeId
        val appCtx = getApplication<Application>()
        preferences.lastSnapshotVersion = newSnap.version
        if (preferences.notificationsEnabled) {
            SegahNotificationScheduler.schedule(appCtx)
        }
        val dispatchedSummary = SegahNotificationHelper.dispatchNewNotifications(
            context = appCtx,
            preferences = preferences,
            notifications = newSnap.notifications,
            myMemberId = newSnap.user.memberId,
            postSystemNotification = true
        )
        val autoToast = if (isAppForeground && !dispatchedSummary.isNullOrBlank()) {
            dispatchedSummary
        } else {
            _uiState.value.toastMessage
        }

        _uiState.update {
            it.copy(
                snapshot = newSnap,
                activeThemeId = theme,
                lastSyncedAtMs = System.currentTimeMillis(),
                toastMessage = autoToast,
                viewingProfileMember = it.viewingProfileMember?.let { oldM ->
                    newSnap.members.firstOrNull { m -> m.id == oldM.id }
                },
                timer = if (it.timer.subjectId.isEmpty() && newSnap.subjects.isNotEmpty()) {
                    it.timer.copy(subjectId = newSnap.subjects.first().id)
                } else it.timer
            )
        }
    }

    fun dismissToast() = _uiState.update { it.copy(toastMessage = null) }
    fun showToast(msg: String) = _uiState.update { it.copy(toastMessage = msg) }

    // Modal visibility
    fun openQuickLog(editLog: StudyLog? = null) = _uiState.update {
        it.copy(showQuickLogModal = true, editingLog = editLog)
    }
    fun closeQuickLog() = _uiState.update {
        it.copy(showQuickLogModal = false, editingLog = null)
    }
    fun setNotificationsDrawer(open: Boolean) = _uiState.update { it.copy(showNotificationsDrawer = open) }
    fun setThemePicker(open: Boolean) = _uiState.update { it.copy(showThemePickerModal = open) }
    fun openMemberProfile(member: Member) = _uiState.update { it.copy(viewingProfileMember = member) }
    fun closeMemberProfile() = _uiState.update { it.copy(viewingProfileMember = null) }

    // Timer controls
    fun setTimerMode(isPomodoro: Boolean, pomodoroMinutes: Int = _uiState.value.timer.pomodoroMinutes) {
        _uiState.update {
            it.copy(timer = it.timer.copy(isPomodoro = isPomodoro, pomodoroMinutes = pomodoroMinutes.coerceIn(5, 180)))
        }
    }

    fun setTimerSubject(subjectId: String) {
        _uiState.update { it.copy(timer = it.timer.copy(subjectId = subjectId)) }
    }

    fun startTimer() {
        val t = _uiState.value.timer
        val subjectId = t.subjectId.ifBlank { _uiState.value.snapshot.subjects.firstOrNull()?.id.orEmpty() }
        if (subjectId.isBlank()) {
            showToast("ابتدا یک موضوع مطالعه انتخاب کنید.")
            return
        }
        timerStartRealtimeMs = SystemClock.elapsedRealtime()
        timerAccumulatedSeconds = if (t.isPaused) t.elapsedSeconds else 0L
        _uiState.update {
            it.copy(
                timer = t.copy(
                    isRunning = true,
                    isPaused = false,
                    subjectId = subjectId,
                    startedWallClockMs = if (t.isPaused) t.startedWallClockMs else System.currentTimeMillis()
                )
            )
        }
        runAction(null) { repository.startTimer(subjectId) }
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (_uiState.value.timer.isRunning && !_uiState.value.timer.isPaused) {
                delay(500L)
                val delta = (SystemClock.elapsedRealtime() - timerStartRealtimeMs) / 1000L
                val total = timerAccumulatedSeconds + delta
                _uiState.update { it.copy(timer = it.timer.copy(elapsedSeconds = total)) }
                val cur = _uiState.value.timer
                if (cur.isPomodoro && total >= cur.pomodoroMinutes * 60L) {
                    requestStopTimer()
                    break
                }
            }
        }
    }

    fun pauseTimer() {
        timerJob?.cancel()
        _uiState.update { it.copy(timer = it.timer.copy(isPaused = true)) }
    }

    fun openSaveTimerDialog() {
        timerJob?.cancel()
        val elapsed = _uiState.value.timer.elapsedSeconds
        if (elapsed < 1L) {
            showToast("هنوز زمانی برای ثبت وجود ندارد.")
            return
        }
        _uiState.update {
            it.copy(
                timer = it.timer.copy(
                    isRunning = false,
                    isPaused = true,
                    pendingSaveSeconds = elapsed,
                    showSaveDialog = true
                )
            )
        }
    }

    fun dismissSaveTimerDialog() {
        _uiState.update {
            it.copy(timer = it.timer.copy(showSaveDialog = false))
        }
    }

    fun quickStartPomodoro(minutes: Int) {
        val clamped = minutes.coerceIn(5, 180)
        val curTimer = _uiState.value.timer
        val subjectId = curTimer.subjectId.ifBlank { _uiState.value.snapshot.subjects.firstOrNull()?.id.orEmpty() }
        if (!curTimer.isRunning) {
            _uiState.update {
                it.copy(
                    currentTab = AppTab.TIMER,
                    timer = it.timer.copy(
                        isPomodoro = true,
                        pomodoroMinutes = clamped,
                        subjectId = subjectId,
                        isPaused = false,
                        elapsedSeconds = 0L
                    )
                )
            }
            if (subjectId.isNotBlank()) {
                startTimer()
            } else {
                showToast("یک موضوع انتخاب کنید و شروع بزنید.")
            }
        } else {
            _uiState.update { it.copy(currentTab = AppTab.TIMER) }
        }
        startPollingLoop()
    }

    fun requestStopTimer() {
        timerJob?.cancel()
        val elapsed = _uiState.value.timer.elapsedSeconds
        if (elapsed < 1L) {
            discardTimerAndStopServer()
            return
        }
        _uiState.update {
            it.copy(
                timer = it.timer.copy(
                    isRunning = false,
                    isPaused = false,
                    pendingSaveSeconds = elapsed,
                    showSaveDialog = true
                )
            )
        }
    }

    fun saveTimerSession(note: String) {
        val t = _uiState.value.timer
        val minutes = ((t.pendingSaveSeconds + 30) / 60).toInt().coerceAtLeast(1)
        _uiState.update {
            it.copy(
                timer = t.copy(
                    isRunning = false,
                    isPaused = false,
                    elapsedSeconds = 0L,
                    pendingSaveSeconds = 0L,
                    showSaveDialog = false
                )
            )
        }
        runAction("جلسه مطالعه با موفقیت ذخیره شد.") {
            repository.stopTimer(
                save = true,
                subjectId = t.subjectId,
                minutes = minutes,
                date = JalaliCalendar.todayIso(),
                note = note
            )
        }
    }

    fun discardTimerAndStopServer() {
        val t = _uiState.value.timer
        timerJob?.cancel()
        _uiState.update {
            it.copy(
                timer = t.copy(
                    isRunning = false,
                    isPaused = false,
                    elapsedSeconds = 0L,
                    pendingSaveSeconds = 0L,
                    showSaveDialog = false
                )
            )
        }
        runAction("تایمر بدون ثبت بسته شد.") {
            repository.stopTimer(false, t.subjectId, 0, JalaliCalendar.todayIso(), "")
        }
    }

    // Mutations helper
    private fun runAction(
        successToast: String?,
        block: suspend () -> ApiOutcome<SegahSnapshot>
    ) {
        viewModelScope.launch {
            when (val res = block()) {
                is ApiOutcome.Success -> {
                    applySnapshot(res.data)
                    if (!successToast.isNullOrBlank()) showToast(successToast)
                }
                is ApiOutcome.Failure -> showToast(res.message)
            }
        }
    }

    fun logOrEditStudy(editId: String?, subjectId: String, minutes: Int, date: String, note: String) {
        if (minutes <= 0) {
            showToast("مدت مطالعه باید بیشتر از صفر دقیقه باشد.")
            return
        }
        closeQuickLog()
        if (editId == null) {
            runAction("مطالعه با موفقیت ثبت شد!") {
                repository.logStudy(subjectId, minutes, date, note)
            }
        } else {
            runAction("گزارش مطالعه ویرایش شد.") {
                repository.editStudy(editId, subjectId, minutes, date, note)
            }
        }
    }

    fun deleteStudyLog(id: String) = runAction("گزارش مطالعه حذف شد.") { repository.deleteStudy(id) }
    fun sendNudge(memberId: String, name: String) =
        runAction("تلنگر دوستانه برای $name ارسال شد!") { repository.sendNudge(memberId) }

    fun toggleRoutine(routineId: String, date: String = JalaliCalendar.todayIso()) =
        runAction(null) { repository.toggleRoutine(routineId, date) }

    fun saveRoutine(title: String, scope: String, subjectId: String, targetMinutes: Int) =
        runAction("روتین ذخیره شد.") { repository.saveRoutine(null, title, scope, subjectId, targetMinutes) }

    fun deleteRoutine(id: String) = runAction("روتین حذف شد.") { repository.deleteRoutine(id) }

    fun saveTask(title: String, date: String, subjectId: String, plannedMinutes: Int) =
        runAction("کار روزانه اضافه شد.") { repository.saveTask(title, date, subjectId, plannedMinutes) }

    fun toggleTask(id: String) = runAction(null) { repository.toggleTask(id) }
    fun deleteTask(id: String) = runAction("کار حذف شد.") { repository.deleteTask(id) }

    fun saveSquadRule(title: String, type: String, targetMemberId: String?) =
        runAction("قانون گروهی ثبت شد.") { repository.saveSquadRule(title, type, targetMemberId) }

    fun checkinSquadRule(ruleId: String, status: String, date: String = JalaliCalendar.todayIso()) =
        runAction(null) { repository.checkinSquadRule(ruleId, date, status) }

    fun deleteSquadRule(id: String) = runAction("قانون حذف شد.") { repository.deleteSquadRule(id) }

    fun savePersonalRule(title: String, type: String) =
        runAction("قانون شخصی ذخیره شد.") { repository.savePersonalRule(title, type) }

    fun togglePersonalRule(id: String, date: String = JalaliCalendar.todayIso()) =
        runAction(null) { repository.togglePersonalRule(id, date) }

    fun deletePersonalRule(id: String) = runAction("قانون شخصی حذف شد.") { repository.deletePersonalRule(id) }

    fun saveNote(title: String, content: String, subjectId: String, linkUrl: String) {
        if (linkUrl.isNotBlank() && !ScoringEngine.isSafeWebUrl(linkUrl)) {
            showToast("لینک باید با http:// یا https:// شروع شود.")
            return
        }
        runAction("یادداشت منتشر شد.") { repository.saveNote(title, content, subjectId, linkUrl) }
    }

    fun editNote(id: String, title: String, content: String, subjectId: String, linkUrl: String) {
        if (linkUrl.isNotBlank() && !ScoringEngine.isSafeWebUrl(linkUrl)) {
            showToast("لینک باید با http:// یا https:// شروع شود.")
            return
        }
        runAction("یادداشت ویرایش شد.") { repository.editNote(id, title, content, subjectId, linkUrl) }
    }

    fun pinNote(id: String) = runAction(null) { repository.pinNote(id) }
    fun starNote(id: String) = runAction(null) { repository.starNote(id) }
    fun deleteNote(id: String) = runAction("یادداشت حذف شد.") { repository.deleteNote(id) }

    fun sendChatMessage(
        text: String,
        replyToId: String? = null,
        linkUrl: String = "",
        linkTitle: String = "",
        messageType: String = "text"
    ) {
        if (text.isBlank() && linkUrl.isBlank()) return
        if (linkUrl.isNotBlank() && !ScoringEngine.isSafeWebUrl(linkUrl)) {
            showToast("لینک فقط می‌تواند با http یا https شروع شود.")
            return
        }
        runAction(null) { repository.sendMessage(text, replyToId, linkUrl, linkTitle, messageType) }
    }

    fun editChatMessage(id: String, text: String) {
        if (text.isBlank()) {
            showToast("متن پیام نمی‌تواند خالی باشد.")
            return
        }
        runAction(null) { repository.editMessage(id, text) }
    }

    fun shareTodayStatsInChat() {
        val snap = _uiState.value.snapshot
        val meId = snap.user.memberId
        val text = ScoringEngine.buildTodayStatsShareText(snap, meId)
        if (text.isNotBlank()) {
            sendChatMessage(text = text, messageType = "stats")
            showToast("آمار امروزت در چت گروهی ارسال شد.")
        }
    }

    fun deleteChatMessage(id: String) = runAction("پیام حذف شد.") { repository.deleteMessage(id) }

    fun toggleReaction(targetType: String, targetId: String, emoji: String) =
        runAction(null) { repository.toggleReaction(targetType, targetId, emoji) }

    fun updateTheme(themeId: SegahThemeId) {
        _uiState.update { it.copy(activeThemeId = themeId, showThemePickerModal = false) }
        runAction(null) { repository.updateTheme(themeId) }
    }

    fun toggleLightDark() {
        val next = if (_uiState.value.activeThemeId.isDark) SegahThemeId.CLASSIC_LIGHT else SegahThemeId.CLASSIC_DARK
        updateTheme(next)
    }

    fun updateProfile(
        name: String,
        avatarEmoji: String,
        avatarUrl: String,
        avatarBgColor: String,
        avatarFrame: AvatarFrame,
        statusText: String,
        bio: String,
        favoriteSubjectId: String,
        studyStyle: StudyStyle,
        majorGoal: String,
        motto: String,
        dailyGoalMinutes: Int
    ) {
        if (avatarUrl.isNotBlank() && !avatarUrl.startsWith("data:image/") &&
            !ScoringEngine.isSafeHttpsImageUrl(avatarUrl)
        ) {
            showToast("لینک عکس پروفایل باید با https:// شروع شود.")
            return
        }
        runAction("پروفایل ذخیره شد.") {
            repository.updateProfile(
                name, avatarEmoji, avatarUrl, avatarBgColor, avatarFrame,
                statusText, bio, favoriteSubjectId, studyStyle, majorGoal, motto, dailyGoalMinutes
            )
        }
    }

    fun uploadAvatarBase64(dataUri: String) =
        runAction("عکس پروفایل آپلود شد.") { repository.uploadAvatarBase64(dataUri) }

    fun changePassword(current: String, next: String) {
        if (next.length < 6) {
            showToast("رمز جدید باید حداقل ۶ کاراکتر باشد.")
            return
        }
        runAction("رمز عبور با موفقیت تغییر کرد.") { repository.changePassword(current, next) }
    }

    fun updateSquadGoal(goalMinutes: Int, weeklyPact: String) =
        runAction("هدف گروهی به‌روز شد.") { repository.updateSquadGoal(goalMinutes, weeklyPact) }

    fun saveSubject(name: String, colorHex: String, emoji: String) =
        runAction("موضوع جدید اضافه شد.") { repository.saveSubject(name, colorHex, emoji) }

    fun deleteSubject(id: String) = runAction("موضوع حذف شد.") { repository.deleteSubject(id) }

    fun manageMember(memberId: String, name: String, username: String, password: String) =
        runAction("اطلاعات عضو ذخیره شد.") { repository.manageMember(memberId, name, username, password) }

    fun addMemberSlot(name: String) = runAction("جایگاه عضو جدید اضافه شد.") { repository.addMemberSlot(name) }
    fun deleteMemberSlot(memberId: String) = runAction("جایگاه خالی حذف شد.") { repository.deleteMemberSlot(memberId) }

    fun markNotificationRead(id: String) = runAction(null) { repository.markNotificationRead(id) }
    fun markAllNotificationsRead() = runAction("همه اعلان‌ها خوانده شد.") { repository.markAllNotificationsRead() }
    fun deleteNotification(id: String) = runAction(null) { repository.deleteNotification(id) }
    fun clearAllNotifications() {
        val ids = _uiState.value.snapshot.notifications.map { it.id }
        if (ids.isEmpty()) return
        runAction("همه اعلان‌ها پاک شدند.") { repository.clearAllNotifications(ids) }
    }

    fun toggleNotificationsPreference(enabled: Boolean) {
        preferences.notificationsEnabled = enabled
        _uiState.update { it.copy(notificationsEnabled = enabled) }
        val appCtx = getApplication<Application>()
        if (enabled && _uiState.value.authPhase == AuthPhase.Authenticated) {
            SegahNotificationScheduler.schedule(appCtx)
        } else {
            SegahNotificationScheduler.cancel(appCtx)
        }
    }

    fun sendTestNotification() {
        val sent = SegahNotificationHelper.sendTestNotification(getApplication())
        if (sent) {
            showToast("اعلان آزمایشی ارسال شد.")
        } else {
            showToast("دسترسی اعلان گوشی غیرفعال است؛ از تنظیمات اندروید فعالش کنید.")
        }
    }

    fun saveExamCountdown(title: String, targetIso: String) {
        preferences.examTitle = title
        preferences.examTargetIso = targetIso
        _uiState.update { it.copy(examTitle = title.trim(), examTargetIso = targetIso.trim()) }
        showToast("شمارش معکوس ذخیره شد.")
    }

    fun clearExamCountdown() {
        preferences.examTitle = ""
        preferences.examTargetIso = ""
        _uiState.update { it.copy(examTitle = "", examTargetIso = "") }
    }
}
