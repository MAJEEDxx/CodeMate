package com.example.cloud

import android.content.Context
import android.util.Log
import com.example.R
import com.example.data.EditorSettings
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write"),
}

fun handleFirestoreError(exception: Throwable, operationType: OperationType, path: String?): String {
    val causes = generateSequence(exception) { it.cause }
    val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
        ?: causes.firstOrNull { it !is CancellationException }
        ?: exception

    val currentUser = FirebaseAuth.getInstance().currentUser
    val providerInfoList = currentUser?.providerData?.map { provider ->
        JSONObject().apply {
            put("providerId", provider.providerId)
            put("email", provider.email)
        }
    } ?: emptyList()

    val authInfoJson = JSONObject().apply {
        put("userId", currentUser?.uid)
        put("email", currentUser?.email)
        put("emailVerified", currentUser?.isEmailVerified)
        put("tenantId", currentUser?.tenantId)
        put("providerInfo", JSONArray(providerInfoList))
    }

    val errorInfoJson = JSONObject().apply {
        put("error", rootError.message ?: rootError.toString())
        put("operationType", operationType.value)
        put("path", path)
        put("authInfo", authInfoJson)
    }

    val jsonString = errorInfoJson.toString()
    Log.e("FirestoreError", "Firestore Error: $jsonString")
    return jsonString
}

class CloudSyncRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth get() = Firebase.auth

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            throw IllegalStateException("Please sign in with Google to use cloud backup & sync.")
        }
        return uid
    }

    fun observeProfile(uid: String): Flow<CloudUserProfile?> = flow {
        if (uid.isBlank()) {
            emit(null)
            return@flow
        }
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) {
                        null
                    } else {
                        snapshot.toObject(
                            CloudUserProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                        )
                    }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeCloudProjects(uid: String): Flow<List<CloudProjectRecord>> = flow {
        if (uid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "users/$uid/cloudProjects"
        emitAll(
            db.collection("users").document(uid).collection("cloudProjects")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .limit(30)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CloudProjectRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    )
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeCompletedChallenges(uid: String): Flow<List<CompletedChallengeRecord>> = flow {
        if (uid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "users/$uid/challenges"
        emitAll(
            db.collection("users").document(uid).collection("challenges")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CompletedChallengeRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    )
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun ensureOrSyncProfile(
        displayName: String,
        settings: EditorSettings,
    ): Result<Unit> {
        var docPath = "users/unauthenticated"
        return try {
            val uid = requireUserId()
            docPath = "users/$uid"
            val docRef = db.collection("users").document(uid)
            val safeName = displayName.trim().ifBlank { "Coder" }.take(80)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "darkTheme" to settings.darkTheme,
                    "fontSizeSp" to settings.fontSizeSp.coerceIn(11, 22),
                    "tabSize" to if (settings.tabSize == 4) 4 else 2,
                    "wordWrap" to settings.wordWrap,
                    "realTimeCheck" to settings.realTimeCheck,
                    "autoSaveOnFix" to settings.autoSaveOnFix,
                    "showLineNumbers" to settings.showLineNumbers,
                    "autoCloseBrackets" to settings.autoCloseBrackets,
                    "autoIndent" to settings.autoIndent,
                    "showBeginnerHints" to settings.showBeginnerHints,
                    "bugsFixed" to 0,
                    "filesCreated" to 0,
                    "aiBuilds" to 0,
                    "challengesCompleted" to 0,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                docRef.set(payload).await()
            } else {
                docRef.update(
                    mapOf(
                        "displayName" to safeName,
                        "darkTheme" to settings.darkTheme,
                        "fontSizeSp" to settings.fontSizeSp.coerceIn(11, 22),
                        "tabSize" to if (settings.tabSize == 4) 4 else 2,
                        "wordWrap" to settings.wordWrap,
                        "realTimeCheck" to settings.realTimeCheck,
                        "autoSaveOnFix" to settings.autoSaveOnFix,
                        "showLineNumbers" to settings.showLineNumbers,
                        "autoCloseBrackets" to settings.autoCloseBrackets,
                        "autoIndent" to settings.autoIndent,
                        "showBeginnerHints" to settings.showBeginnerHints,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun incrementStat(fieldName: String, delta: Long = 1L): Result<Unit> {
        val allowed = setOf("bugsFixed", "filesCreated", "aiBuilds", "challengesCompleted")
        if (fieldName !in allowed) return Result.failure(IllegalArgumentException("Unsupported stat field"))
        var docPath = "users/unauthenticated"
        return try {
            val uid = requireUserId()
            docPath = "users/$uid"
            db.collection("users").document(uid)
                .update(
                    mapOf(
                        fieldName to FieldValue.increment(delta),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveCloudProject(
        title: String,
        description: String,
        primaryLanguage: String,
        files: List<CloudFileEntry>,
    ): Result<String> {
        var docPath = "users/unauthenticated/cloudProjects"
        return try {
            val uid = requireUserId()
            val boundedFiles = files.take(25).map { entry ->
                mapOf(
                    "name" to entry.name.take(80),
                    "relativePath" to entry.relativePath.take(180),
                    "language" to entry.language.lowercase().take(20),
                    "content" to entry.content.take(32_000),
                )
            }
            val safeLang = primaryLanguage.lowercase().let {
                if (it in setOf("html", "css", "javascript", "python", "json", "web")) it else "web"
            }
            val docRef = db.collection("users").document(uid).collection("cloudProjects").document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "title" to title.trim().ifBlank { "Untitled Project" }.take(80),
                "description" to description.trim().take(400),
                "primaryLanguage" to safeLang,
                "fileCount" to boundedFiles.size,
                "files" to boundedFiles,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteCloudProject(projectId: String): Result<Unit> {
        var docPath = "users/unauthenticated/cloudProjects/$projectId"
        return try {
            val uid = requireUserId()
            require(projectId.isNotBlank()) { "Project ID cannot be blank." }
            val docRef = db.collection("users").document(uid).collection("cloudProjects").document(projectId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun recordChallengeCompleted(
        challengeKey: String,
        title: String,
        language: String,
        score: Int = 100,
    ): Result<Unit> {
        val safeKey = challengeKey.replace(Regex("""[^a-zA-Z0-9_\-]"""), "_").take(64)
        var docPath = "users/unauthenticated/challenges/$safeKey"
        return try {
            val uid = requireUserId()
            val safeLang = language.lowercase().let {
                if (it in setOf("html", "css", "javascript", "python")) it else "html"
            }
            val docRef = db.collection("users").document(uid).collection("challenges").document(safeKey)
            docPath = docRef.path
            val snap = docRef.get().await()
            if (!snap.exists()) {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "challengeKey" to safeKey,
                        "title" to title.trim().ifBlank { "Challenge" }.take(100),
                        "language" to safeLang,
                        "score" to score.coerceIn(0, 100),
                        "completedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
                incrementStat("challengesCompleted", 1L)
            } else {
                docRef.update(
                    mapOf(
                        "title" to title.trim().ifBlank { "Challenge" }.take(100),
                        "language" to safeLang,
                        "score" to score.coerceIn(0, 100),
                        "completedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }
}
