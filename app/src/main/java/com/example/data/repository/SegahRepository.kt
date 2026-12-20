package com.example.data.repository

import com.example.data.local.SegahPreferences
import com.example.data.model.*
import com.example.data.network.SegahApiClient
import org.json.JSONArray
import org.json.JSONObject

class SegahRepository(
    private val api: SegahApiClient,
    val preferences: SegahPreferences
) {
    fun setServerUrl(url: String) {
        preferences.serverBaseUrl = url
        api.cookieJar.clearAll()
    }

    suspend fun checkAuthStatus(): AuthCheckResult {
        if (preferences.serverBaseUrl.isBlank()) {
            return AuthCheckResult.NeedsServerConfig
        }
        return when (val result = api.get("status")) {
            is ApiOutcome.Success -> {
                val json = result.data
                val configMissing = json.optBoolean("config_missing", false) ||
                    json.optString("status") == "config_missing"
                if (configMissing) {
                    return AuthCheckResult.ConfigMissing(
                        json.optString("message", "فایل config.php هنوز ساخته نشده است.")
                    )
                }
                val needsSetup = json.optBoolean("needs_setup", false) ||
                    json.optBoolean("setup_required", false)
                if (needsSetup) {
                    return AuthCheckResult.NeedsAdminSetup(
                        json.optString("admin_username", "soroosh").ifBlank { "soroosh" }
                    )
                }
                val authenticated = json.optBoolean("authenticated", false)
                val userObj = json.optJSONObject("user")
                if (authenticated && userObj != null) {
                    AuthCheckResult.Authenticated(parseUser(userObj))
                } else {
                    AuthCheckResult.NeedsLogin
                }
            }
            is ApiOutcome.Failure -> {
                if (result.errorCode == "config_missing" || result.httpCode == 503) {
                    AuthCheckResult.ConfigMissing(result.message)
                } else if (result.errorCode == "no_server") {
                    AuthCheckResult.NeedsServerConfig
                } else {
                    AuthCheckResult.Error(result.message)
                }
            }
        }
    }

    suspend fun setupAdmin(password: String): ApiOutcome<SegahSnapshot> {
        val payload = JSONObject().apply {
            put("username", "soroosh")
            put("password", password)
        }
        return when (val res = api.post("setup_admin", payload)) {
            is ApiOutcome.Success -> fetchState()
            is ApiOutcome.Failure -> res
        }
    }

    suspend fun login(username: String, password: String): ApiOutcome<SegahSnapshot> {
        val payload = JSONObject().apply {
            put("username", username.trim())
            put("password", password)
        }
        return when (val res = api.post("login", payload)) {
            is ApiOutcome.Success -> {
                preferences.lastUsername = username.trim()
                fetchState()
            }
            is ApiOutcome.Failure -> res
        }
    }

    suspend fun logout(): ApiOutcome<Unit> {
        val res = api.post("logout")
        api.cookieJar.clearAll()
        return when (res) {
            is ApiOutcome.Success -> ApiOutcome.Success(Unit)
            is ApiOutcome.Failure -> ApiOutcome.Success(Unit)
        }
    }

    suspend fun fetchState(): ApiOutcome<SegahSnapshot> {
        return when (val res = api.get("state")) {
            is ApiOutcome.Success -> ApiOutcome.Success(parseSnapshot(res.data))
            is ApiOutcome.Failure -> res
        }
    }

    /**
     * Lightweight state_version polling.
     * Returns null when nothing changed; full SegahSnapshot when version bumped.
     */
    suspend fun poll(currentVersion: Long): ApiOutcome<SegahSnapshot?> {
        return when (val res = api.get("poll", mapOf("version" to currentVersion.toString()))) {
            is ApiOutcome.Success -> {
                val json = res.data
                val changed = json.optBoolean("changed", false)
                if (!changed) {
                    ApiOutcome.Success(null)
                } else {
                    val stateObj = json.optJSONObject("state") ?: json
                    ApiOutcome.Success(parseSnapshot(stateObj))
                }
            }
            is ApiOutcome.Failure -> res
        }
    }

    private suspend fun mutateAndRefresh(action: String, payload: JSONObject): ApiOutcome<SegahSnapshot> {
        return when (val res = api.post(action, payload)) {
            is ApiOutcome.Success -> {
                val embeddedState = res.data.optJSONObject("state")
                if (embeddedState != null) {
                    ApiOutcome.Success(parseSnapshot(embeddedState))
                } else {
                    fetchState()
                }
            }
            is ApiOutcome.Failure -> res
        }
    }

    suspend fun logStudy(
        subjectId: String,
        minutes: Int,
        date: String,
        note: String
    ): ApiOutcome<SegahSnapshot> = mutateAndRefresh(
        "log_study",
        JSONObject().apply {
            put("subject_id", subjectId)
            put("minutes", minutes)
            put("date", date)
            put("note", note.trim())
        }
    )

    suspend fun editStudy(
        id: String,
        subjectId: String,
        minutes: Int,
        date: String,
        note: String
    ): ApiOutcome<SegahSnapshot> = mutateAndRefresh(
        "edit_study",
        JSONObject().apply {
            put("id", id)
            put("subject_id", subjectId)
            put("minutes", minutes)
            put("date", date)
            put("note", note.trim())
        }
    )

    suspend fun deleteStudy(id: String): ApiOutcome<SegahSnapshot> = mutateAndRefresh(
        "delete_study",
        JSONObject().put("id", id)
    )

    suspend fun startTimer(subjectId: String): ApiOutcome<SegahSnapshot> = mutateAndRefresh(
        "timer_start",
        JSONObject().put("subject_id", subjectId)
    )

    suspend fun stopTimer(
        save: Boolean,
        subjectId: String,
        minutes: Int,
        date: String,
        note: String
    ): ApiOutcome<SegahSnapshot> = mutateAndRefresh(
        "timer_stop",
        JSONObject().apply {
            put("save", save)
            put("subject_id", subjectId)
            put("minutes", minutes)
            put("date", date)
            put("note", note.trim())
        }
    )

    suspend fun sendNudge(targetMemberId: String): ApiOutcome<SegahSnapshot> = mutateAndRefresh(
        "nudge",
        JSONObject().put("target_member_id", targetMemberId)
    )

    suspend fun toggleRoutine(routineId: String, date: String): ApiOutcome<SegahSnapshot> =
        mutateAndRefresh(
            "toggle_routine",
            JSONObject().apply {
                put("routine_id", routineId)
                put("date", date)
            }
        )

    suspend fun saveRoutine(
        id: String?,
        title: String,
        scope: String,
        subjectId: String,
        targetMinutes: Int
    ): ApiOutcome<SegahSnapshot> = mutateAndRefresh(
        "save_routine",
        JSONObject().apply {
            if (!id.isNullOrBlank()) put("id", id)
            put("title", title.trim())
            put("scope", scope)
            put("subject_id", subjectId)
            put("target_minutes", targetMinutes)
        }
    )

    suspend fun deleteRoutine(id: String): ApiOutcome<SegahSnapshot> = mutateAndRefresh(
        "delete_routine",
        JSONObject().put("id", id)
    )

    suspend fun saveTask(
        title: String,
        date: String,
        subjectId: String,
        plannedMinutes: Int
    ): ApiOutcome<SegahSnapshot> = mutateAndRefresh(
        "save_task",
        JSONObject().apply {
            put("title", title.trim())
            put("date", date)
            put("subject_id", subjectId)
            put("planned_minutes", plannedMinutes)
        }
    )

    suspend fun toggleTask(id: String): ApiOutcome<SegahSnapshot> = mutateAndRefresh(
        "toggle_task",
        JSONObject().put("id", id)
    )

    suspend fun deleteTask(id: String): ApiOutcome<SegahSnapshot> = mutateAndRefresh(
        "delete_task",
        JSONObject().put("id", id)
    )

    suspend fun saveSquadRule(
        title: String,
        type: String,
        targetMemberId: String?
    ): ApiOutcome<SegahSnapshot> = mutateAndRefresh(
        "save_rule",
        JSONObject().apply {
            put("title", title.trim())
            put("type", type)
            if (!targetMemberId.isNullOrBlank()) put("target_member_id", targetMemberId)
        }
    )

    suspend fun checkinSquadRule(
        ruleId: String,
        date: String,
        status: String
    ): ApiOutcome<SegahSnapshot> = mutateAndRefresh(
        "checkin_rule",
        JSONObject().apply {
            put("rule_id", ruleId)
            put("date", date)
            put("status", status)
        }
    )

    suspend fun deleteSquadRule(id: String): ApiOutcome<SegahSnapshot> = mutateAndRefresh(
        "delete_rule",
        JSONObject().put("id", id)
    )

    suspend fun savePersonalRule(title: String, type: String): ApiOutcome<SegahSnapshot> =
        mutateAndRefresh(
            "save_personal_rule",
            JSONObject().apply {
                put("title", title.trim())
                put("type", type)
            }
        )

    suspend fun togglePersonalRule(id: String, date: String): ApiOutcome<SegahSnapshot> =
        mutateAndRefresh(
            "toggle_personal_rule",
            JSONObject().apply {
                put("id", id)
                put("date", date)
            }
        )

    suspend fun deletePersonalRule(id: String): ApiOutcome<SegahSnapshot> = mutateAndRefresh(
        "delete_personal_rule",
        JSONObject().put("id", id)
    )

    suspend fun saveNote(
        title: String,
        content: String,
        subjectId: String,
        linkUrl: String
    ): ApiOutcome<SegahSnapshot> = mutateAndRefresh(
        "save_note",
        JSONObject().apply {
            put("title", title.trim())
            put("content", content.trim())
            put("subject_id", subjectId)
            put("link_url", linkUrl.trim())
        }
    )

    suspend fun editNote(
        id: String,
        title: String,
        content: String,
        subjectId: String,
        linkUrl: String
    ): ApiOutcome<SegahSnapshot> = mutateAndRefresh(
        "edit_note",
        JSONObject().apply {
            put("id", id)
            put("title", title.trim())
            put("content", content.trim())
            put("subject_id", subjectId)
            put("link_url", linkUrl.trim())
        }
    )

    suspend fun pinNote(id: String): ApiOutcome<SegahSnapshot> = mutateAndRefresh(
        "pin_note",
        JSONObject().put("id", id)
    )

    suspend fun starNote(id: String): ApiOutcome<SegahSnapshot> = mutateAndRefresh(
        "star_note",
        JSONObject().put("id", id)
    )

    suspend fun deleteNote(id: String): ApiOutcome<SegahSnapshot> = mutateAndRefresh(
        "delete_note",
        JSONObject().put("id", id)
    )

    suspend fun sendMessage(
        text: String,
        replyToId: String? = null,
        linkUrl: String = "",
        linkTitle: String = "",
        messageType: String = "text"
    ): ApiOutcome<SegahSnapshot> = mutateAndRefresh(
        "send_message",
        JSONObject().apply {
            put("text", text.trim())
            if (!replyToId.isNullOrBlank()) put("reply_to_id", replyToId)
            put("link_url", linkUrl.trim())
            put("link_title", linkTitle.trim())
            put("message_type", messageType)
        }
    )

    suspend fun deleteMessage(id: String): ApiOutcome<SegahSnapshot> = mutateAndRefresh(
        "delete_message",
        JSONObject().put("id", id)
    )

    suspend fun editMessage(id: String, text: String): ApiOutcome<SegahSnapshot> = mutateAndRefresh(
        "edit_message",
        JSONObject().apply {
            put("id", id)
            put("text", text.trim())
        }
    )

    suspend fun toggleReaction(
        targetType: String,
        targetId: String,
        emoji: String
    ): ApiOutcome<SegahSnapshot> = mutateAndRefresh(
        "react",
        JSONObject().apply {
            put("target_type", targetType)
            put("target_id", targetId)
            put("emoji", emoji)
        }
    )

    suspend fun updateTheme(themeId: SegahThemeId): ApiOutcome<SegahSnapshot> {
        preferences.lastThemeId = themeId
        return mutateAndRefresh(
            "update_theme",
            JSONObject().put("theme_id", themeId.id)
        )
    }

    suspend fun updateProfile(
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
    ): ApiOutcome<SegahSnapshot> = mutateAndRefresh(
        "update_profile",
        JSONObject().apply {
            put("name", name.trim())
            put("avatar_emoji", avatarEmoji)
            put("avatar_url", avatarUrl.trim())
            put("avatar_bg_color", avatarBgColor)
            put("avatar_frame", avatarFrame.id)
            put("status_text", statusText.trim())
            put("bio", bio.trim())
            put("favorite_subject_id", favoriteSubjectId)
            put("study_style", studyStyle.id)
            put("major_goal", majorGoal.trim())
            put("motto", motto.trim())
            put("daily_goal_minutes", dailyGoalMinutes)
        }
    )

    suspend fun uploadAvatarBase64(dataUri: String): ApiOutcome<SegahSnapshot> = mutateAndRefresh(
        "upload_avatar",
        JSONObject().put("image_data", dataUri)
    )

    suspend fun changePassword(
        currentPassword: String,
        newPassword: String
    ): ApiOutcome<SegahSnapshot> = mutateAndRefresh(
        "change_password",
        JSONObject().apply {
            put("current_password", currentPassword)
            put("new_password", newPassword)
        }
    )

    suspend fun updateSquadGoal(
        dailyGroupGoalMinutes: Int,
        weeklyPact: String
    ): ApiOutcome<SegahSnapshot> = mutateAndRefresh(
        "update_squad_goal",
        JSONObject().apply {
            put("daily_group_goal_minutes", dailyGroupGoalMinutes)
            put("weekly_pact", weeklyPact.trim())
        }
    )

    suspend fun saveSubject(
        name: String,
        colorHex: String,
        iconEmoji: String
    ): ApiOutcome<SegahSnapshot> = mutateAndRefresh(
        "save_subject",
        JSONObject().apply {
            put("name", name.trim())
            put("color_hex", colorHex)
            put("icon_emoji", iconEmoji)
        }
    )

    suspend fun deleteSubject(id: String): ApiOutcome<SegahSnapshot> = mutateAndRefresh(
        "delete_subject",
        JSONObject().put("id", id)
    )

    suspend fun manageMember(
        memberId: String,
        name: String,
        username: String,
        password: String
    ): ApiOutcome<SegahSnapshot> = mutateAndRefresh(
        "manage_member",
        JSONObject().apply {
            put("member_id", memberId)
            put("name", name.trim())
            put("username", username.trim())
            if (password.isNotEmpty()) put("password", password)
        }
    )

    suspend fun addMemberSlot(name: String): ApiOutcome<SegahSnapshot> = mutateAndRefresh(
        "add_member_slot",
        JSONObject().put("name", name.trim())
    )

    suspend fun deleteMemberSlot(memberId: String): ApiOutcome<SegahSnapshot> = mutateAndRefresh(
        "delete_member_slot",
        JSONObject().put("member_id", memberId)
    )

    suspend fun markNotificationRead(id: String): ApiOutcome<SegahSnapshot> = mutateAndRefresh(
        "mark_notification_read",
        JSONObject().put("id", id)
    )

    suspend fun markAllNotificationsRead(): ApiOutcome<SegahSnapshot> = mutateAndRefresh(
        "mark_all_notifications_read",
        JSONObject()
    )

    suspend fun deleteNotification(id: String): ApiOutcome<SegahSnapshot> = mutateAndRefresh(
        "delete_notification",
        JSONObject().put("id", id)
    )

    suspend fun clearAllNotifications(existingIds: List<String>): ApiOutcome<SegahSnapshot> {
        val direct = mutateAndRefresh("clear_notifications", JSONObject())
        if (direct is ApiOutcome.Success) return direct
        if (direct is ApiOutcome.Failure && direct.httpCode == 404 && existingIds.isNotEmpty()) {
            // Fallback for older index.php that doesn't yet have clear_notifications
            var last: ApiOutcome<SegahSnapshot> = direct
            for (nid in existingIds) {
                val r = api.post("delete_notification", JSONObject().put("id", nid))
                if (r is ApiOutcome.Success) {
                    val stateObj = r.data.optJSONObject("state")
                    if (stateObj != null) {
                        last = ApiOutcome.Success(parseSnapshot(stateObj))
                    }
                }
            }
            return if (last is ApiOutcome.Success) fetchState() else last
        }
        return direct
    }

    // --- JSON Parsers ---

    private fun parseSnapshot(root: JSONObject): SegahSnapshot {
        val data = root.optJSONObject("data") ?: root
        val user = data.optJSONObject("user")?.let(::parseUser) ?: AuthUser()
        val squadObj = data.optJSONObject("squad")
        val version = data.optLong("version", squadObj?.optLong("state_version", 1L) ?: 1L)
        val squad = SquadInfo(
            id = squadObj?.optString("id", "default") ?: "default",
            name = squadObj?.optString("name", "سه‌گاه") ?: "سه‌گاه",
            dailyGroupGoalMinutes = squadObj?.optInt("daily_group_goal_minutes", 480) ?: 480,
            weeklyPact = squadObj?.optString("weekly_pact", "") ?: "",
            stateVersion = version
        )

        val members = data.optJSONArray("members").mapObjects { obj ->
            Member(
                id = obj.optString("id"),
                slot = obj.optInt("slot", 1),
                name = obj.optString("name"),
                username = obj.optString("username", ""),
                hasAccount = obj.optBoolean("has_account", false),
                isAdmin = obj.optBoolean("is_admin", obj.optInt("slot", 0) == 1),
                themeId = SegahThemeId.fromId(obj.optString("theme_id")),
                avatarEmoji = obj.optString("avatar_emoji", "📚").ifBlank { "📚" },
                avatarUrl = obj.optString("avatar_url", ""),
                avatarBgColor = obj.optString("avatar_bg_color", ""),
                avatarFrame = AvatarFrame.fromId(obj.optString("avatar_frame")),
                statusText = obj.optString("status_text", ""),
                bio = obj.optString("bio", ""),
                favoriteSubjectId = obj.optString("favorite_subject_id", ""),
                studyStyle = StudyStyle.fromId(obj.optString("study_style")),
                majorGoal = obj.optString("major_goal", ""),
                motto = obj.optString("motto", ""),
                dailyGoalMinutes = obj.optInt("daily_goal_minutes", 180).coerceAtLeast(15),
                isStudying = obj.optBoolean("is_studying", false),
                studyingSubjectId = obj.optString("studying_subject_id", ""),
                studyingStartedAt = obj.optLong("studying_started_at", 0L)
            )
        }.sortedBy { it.slot }

        val me = members.firstOrNull { it.id == user.memberId }
        if (me != null) {
            preferences.lastThemeId = me.themeId
        }

        val subjects = data.optJSONArray("subjects").mapObjects { obj ->
            StudySubject(
                id = obj.optString("id"),
                name = obj.optString("name"),
                colorHex = obj.optString("color_hex", "#0F766E"),
                iconEmoji = obj.optString("icon_emoji", "📘").ifBlank { "📘" },
                isDefault = obj.optBoolean("is_default", false)
            )
        }

        val logs = data.optJSONArray("study_logs").mapObjects { obj ->
            StudyLog(
                id = obj.optString("id"),
                memberId = obj.optString("member_id"),
                subjectId = obj.optString("subject_id"),
                minutes = obj.optInt("minutes", 0),
                date = obj.optString("date"),
                startedAt = obj.optLong("started_at", 0L),
                note = obj.optString("note", ""),
                routineId = obj.optString("routine_id", "").ifBlank { null },
                createdAt = obj.optLong("created_at", 0L)
            )
        }.sortedByDescending { it.createdAt }

        val routines = data.optJSONArray("routines").mapObjects { obj ->
            RoutineItem(
                id = obj.optString("id"),
                title = obj.optString("title"),
                scope = obj.optString("scope", "group"),
                ownerId = obj.optString("owner_id", ""),
                subjectId = obj.optString("subject_id", ""),
                targetMinutes = obj.optInt("target_minutes", 0)
            )
        }

        val routineCheckins = data.optJSONArray("routine_checkins").mapObjects { obj ->
            RoutineCheckin(
                id = obj.optString("id"),
                routineId = obj.optString("routine_id"),
                memberId = obj.optString("member_id"),
                date = obj.optString("date"),
                autoLogId = obj.optString("auto_log_id", "").ifBlank { null }
            )
        }

        val tasks = data.optJSONArray("tasks").mapObjects { obj ->
            TaskItem(
                id = obj.optString("id"),
                memberId = obj.optString("member_id"),
                title = obj.optString("title"),
                date = obj.optString("date"),
                subjectId = obj.optString("subject_id", ""),
                plannedMinutes = obj.optInt("planned_minutes", 0),
                isDone = obj.optBoolean("is_done", false),
                createdAt = obj.optLong("created_at", 0L)
            )
        }

        val squadRules = data.optJSONArray("squad_rules").mapObjects { obj ->
            SquadRule(
                id = obj.optString("id"),
                title = obj.optString("title"),
                type = obj.optString("type", "do"),
                targetMemberId = obj.optString("target_member_id", "").ifBlank { null },
                createdBy = obj.optString("created_by", "")
            )
        }

        val ruleCheckins = data.optJSONArray("rule_checkins").mapObjects { obj ->
            RuleCheckin(
                id = obj.optString("id"),
                ruleId = obj.optString("rule_id"),
                memberId = obj.optString("member_id"),
                date = obj.optString("date"),
                status = obj.optString("status", "kept")
            )
        }

        val personalRules = data.optJSONArray("personal_rules").mapObjects { obj ->
            val datesArr = obj.optJSONArray("checked_dates")
            val dates = mutableListOf<String>()
            if (datesArr != null) {
                for (i in 0 until datesArr.length()) {
                    val d = datesArr.optString(i)
                    if (d.isNotBlank()) dates.add(d)
                }
            }
            PersonalRule(
                id = obj.optString("id"),
                memberId = obj.optString("member_id"),
                title = obj.optString("title"),
                type = obj.optString("type", "do"),
                checkedToday = obj.optBoolean("checked_today", false),
                checkedDates = dates
            )
        }

        val notes = data.optJSONArray("notes").mapObjects { obj ->
            val starsArr = obj.optJSONArray("starred_by")
            val stars = mutableListOf<String>()
            if (starsArr != null) {
                for (i in 0 until starsArr.length()) {
                    val s = starsArr.optString(i)
                    if (s.isNotBlank()) stars.add(s)
                }
            }
            NoteItem(
                id = obj.optString("id"),
                authorId = obj.optString("author_id"),
                subjectId = obj.optString("subject_id", ""),
                title = obj.optString("title"),
                content = obj.optString("content"),
                linkUrl = obj.optString("link_url", ""),
                isPinned = obj.optBoolean("is_pinned", false),
                starredBy = stars,
                createdAt = obj.optLong("created_at", 0L)
            )
        }.sortedWith(compareByDescending<NoteItem> { it.isPinned }.thenByDescending { it.createdAt })

        val messages = data.optJSONArray("messages").mapObjects { obj ->
            ChatMessage(
                id = obj.optString("id"),
                senderId = obj.optString("sender_id"),
                text = obj.optString("text"),
                replyToId = obj.optString("reply_to_id", "").ifBlank { null },
                replyPreviewText = obj.optString("reply_preview_text", ""),
                replySenderName = obj.optString("reply_sender_name", ""),
                linkUrl = obj.optString("link_url", ""),
                linkTitle = obj.optString("link_title", ""),
                messageType = obj.optString("message_type", "text"),
                isEdited = obj.optBoolean("is_edited", false),
                createdAt = obj.optLong("created_at", 0L)
            )
        }.sortedBy { it.createdAt }

        val reactions = data.optJSONArray("reactions").mapObjects { obj ->
            ReactionItem(
                id = obj.optString("id"),
                targetType = obj.optString("target_type"),
                targetId = obj.optString("target_id"),
                memberId = obj.optString("member_id"),
                emoji = obj.optString("emoji")
            )
        }

        val notifications = data.optJSONArray("notifications").mapObjects { obj ->
            AppNotification(
                id = obj.optString("id"),
                type = obj.optString("type"),
                title = obj.optString("title"),
                body = obj.optString("body"),
                actorId = obj.optString("actor_id", ""),
                isRead = obj.optBoolean("is_read", false),
                createdAt = obj.optLong("created_at", 0L)
            )
        }.sortedByDescending { it.createdAt }

        return SegahSnapshot(
            version = version,
            user = user,
            squad = squad,
            members = members,
            subjects = subjects,
            studyLogs = logs,
            routines = routines,
            routineCheckins = routineCheckins,
            tasks = tasks,
            squadRules = squadRules,
            ruleCheckins = ruleCheckins,
            personalRules = personalRules,
            notes = notes,
            messages = messages,
            reactions = reactions,
            notifications = notifications
        )
    }

    private fun parseUser(obj: JSONObject): AuthUser = AuthUser(
        id = obj.optString("id"),
        username = obj.optString("username"),
        memberId = obj.optString("member_id"),
        isAdmin = obj.optBoolean("is_admin", false)
    )

    private inline fun <T> JSONArray?.mapObjects(transform: (JSONObject) -> T): List<T> {
        if (this == null) return emptyList()
        val list = ArrayList<T>(length())
        for (i in 0 until length()) {
            val obj = optJSONObject(i) ?: continue
            list.add(transform(obj))
        }
        return list
    }
}
