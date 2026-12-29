package com.example.cloud

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class CloudUserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "Coder",
    val darkTheme: Boolean = true,
    val fontSizeSp: Long = 14L,
    val tabSize: Long = 2L,
    val wordWrap: Boolean = false,
    val realTimeCheck: Boolean = true,
    val autoSaveOnFix: Boolean = false,
    val showLineNumbers: Boolean = true,
    val autoCloseBrackets: Boolean = true,
    val autoIndent: Boolean = true,
    val showBeginnerHints: Boolean = true,
    val bugsFixed: Long = 0L,
    val filesCreated: Long = 0L,
    val aiBuilds: Long = 0L,
    val challengesCompleted: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class CloudFileEntry(
    val name: String = "",
    val relativePath: String = "",
    val language: String = "html",
    val content: String = "",
)

@Keep
@IgnoreExtraProperties
data class CloudProjectRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val description: String = "",
    val primaryLanguage: String = "web",
    val fileCount: Long = 0L,
    val files: List<CloudFileEntry> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class CompletedChallengeRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val challengeKey: String = "",
    val title: String = "",
    val language: String = "html",
    val score: Long = 100L,
    @ServerTimestamp val completedAt: Timestamp? = null,
)

@Keep
data class CloudAccountInfo(
    val uid: String,
    val displayName: String,
    val email: String?,
)
