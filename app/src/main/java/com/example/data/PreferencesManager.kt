package com.example.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

class PreferencesManager(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadSettings(): EditorSettings = EditorSettings(
        darkTheme = prefs.getBoolean(KEY_DARK_THEME, true),
        fontSizeSp = prefs.getInt(KEY_FONT_SIZE, 14).coerceIn(11, 22),
        tabSize = if (prefs.getInt(KEY_TAB_SIZE, 2) == 4) 4 else 2,
        wordWrap = prefs.getBoolean(KEY_WORD_WRAP, false),
        realTimeCheck = prefs.getBoolean(KEY_REAL_TIME_CHECK, true),
        autoSave = prefs.getBoolean(KEY_AUTO_SAVE, true),
        autoSaveOnFix = prefs.getBoolean(KEY_AUTO_SAVE_ON_FIX, true),
        showLineNumbers = prefs.getBoolean(KEY_SHOW_LINE_NUMBERS, true),
        autoCloseBrackets = prefs.getBoolean(KEY_AUTO_CLOSE_BRACKETS, true),
        autoIndent = prefs.getBoolean(KEY_AUTO_INDENT, true),
        showBeginnerHints = prefs.getBoolean(KEY_SHOW_BEGINNER_HINTS, true),
    )

    fun saveSettings(settings: EditorSettings) {
        prefs.edit()
            .putBoolean(KEY_DARK_THEME, settings.darkTheme)
            .putInt(KEY_FONT_SIZE, settings.fontSizeSp)
            .putInt(KEY_TAB_SIZE, settings.tabSize)
            .putBoolean(KEY_WORD_WRAP, settings.wordWrap)
            .putBoolean(KEY_REAL_TIME_CHECK, settings.realTimeCheck)
            .putBoolean(KEY_AUTO_SAVE, settings.autoSave)
            .putBoolean(KEY_AUTO_SAVE_ON_FIX, settings.autoSaveOnFix)
            .putBoolean(KEY_SHOW_LINE_NUMBERS, settings.showLineNumbers)
            .putBoolean(KEY_AUTO_CLOSE_BRACKETS, settings.autoCloseBrackets)
            .putBoolean(KEY_AUTO_INDENT, settings.autoIndent)
            .putBoolean(KEY_SHOW_BEGINNER_HINTS, settings.showBeginnerHints)
            .apply()
    }

    fun isStarterInitialized(): Boolean = prefs.getBoolean(KEY_STARTER_INITIALIZED, false)

    fun setStarterInitialized(initialized: Boolean) {
        prefs.edit().putBoolean(KEY_STARTER_INITIALIZED, initialized).apply()
    }

    fun isOnboardingCompleted(): Boolean = prefs.getBoolean(KEY_ONBOARDING_COMPLETED, false)

    fun setOnboardingCompleted(completed: Boolean) {
        prefs.edit().putBoolean(KEY_ONBOARDING_COMPLETED, completed).apply()
    }

    fun loadStats(): LearningStats = LearningStats(
        bugsFixed = prefs.getInt(KEY_STAT_BUGS_FIXED, 0),
        filesCreated = prefs.getInt(KEY_STAT_FILES_CREATED, 0),
        aiBuilds = prefs.getInt(KEY_STAT_AI_BUILDS, 0),
        challengesCompleted = prefs.getInt(KEY_STAT_CHALLENGES, 0),
    )

    fun saveStats(stats: LearningStats) {
        prefs.edit()
            .putInt(KEY_STAT_BUGS_FIXED, stats.bugsFixed)
            .putInt(KEY_STAT_FILES_CREATED, stats.filesCreated)
            .putInt(KEY_STAT_AI_BUILDS, stats.aiBuilds)
            .putInt(KEY_STAT_CHALLENGES, stats.challengesCompleted)
            .apply()
    }

    fun loadCompletedChallenges(): Set<String> =
        prefs.getStringSet(KEY_COMPLETED_CHALLENGES, emptySet())?.toSet() ?: emptySet()

    fun saveCompletedChallenges(keys: Set<String>) {
        prefs.edit().putStringSet(KEY_COMPLETED_CHALLENGES, keys).apply()
    }

    fun loadRecentFolders(): List<RecentFolder> {
        val raw = prefs.getString(KEY_RECENT_FOLDERS, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    add(
                        RecentFolder(
                            uriString = obj.getString("uri"),
                            displayName = obj.getString("name"),
                            isStarterSandbox = obj.optBoolean("sandbox", false),
                            isZipWorkspace = obj.optBoolean("zip", false),
                            lastOpenedEpochMs = obj.optLong("ts", 0L),
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveRecentFolder(folder: RecentFolder) {
        val updated = buildList {
            add(folder.copy(lastOpenedEpochMs = System.currentTimeMillis()))
            addAll(
                loadRecentFolders()
                    .filterNot { it.uriString == folder.uriString }
                    .take(MAX_RECENTS - 1)
            )
        }
        val array = JSONArray()
        updated.forEach { item ->
            array.put(
                JSONObject().apply {
                    put("uri", item.uriString)
                    put("name", item.displayName)
                    put("sandbox", item.isStarterSandbox)
                    put("zip", item.isZipWorkspace)
                    put("ts", item.lastOpenedEpochMs)
                }
            )
        }
        prefs.edit().putString(KEY_RECENT_FOLDERS, array.toString()).apply()
    }

    fun removeRecentFolder(uriString: String) {
        val remaining = loadRecentFolders().filterNot { it.uriString == uriString }
        val array = JSONArray()
        remaining.forEach { item ->
            array.put(
                JSONObject().apply {
                    put("uri", item.uriString)
                    put("name", item.displayName)
                    put("sandbox", item.isStarterSandbox)
                    put("zip", item.isZipWorkspace)
                    put("ts", item.lastOpenedEpochMs)
                }
            )
        }
        prefs.edit().putString(KEY_RECENT_FOLDERS, array.toString()).apply()
    }

    fun getLastFolderUri(): String? = prefs.getString(KEY_LAST_FOLDER_URI, null)

    fun setLastFolderUri(uri: String?) {
        prefs.edit().putString(KEY_LAST_FOLDER_URI, uri).apply()
    }

    companion object {
        private const val PREFS_NAME = "codemate_prefs"
        private const val KEY_DARK_THEME = "dark_theme"
        private const val KEY_FONT_SIZE = "font_size"
        private const val KEY_TAB_SIZE = "tab_size"
        private const val KEY_WORD_WRAP = "word_wrap"
        private const val KEY_REAL_TIME_CHECK = "real_time_check"
        private const val KEY_AUTO_SAVE = "auto_save"
        private const val KEY_AUTO_SAVE_ON_FIX = "auto_save_on_fix"
        private const val KEY_SHOW_LINE_NUMBERS = "show_line_numbers"
        private const val KEY_AUTO_CLOSE_BRACKETS = "auto_close_brackets"
        private const val KEY_AUTO_INDENT = "auto_indent"
        private const val KEY_SHOW_BEGINNER_HINTS = "show_beginner_hints"
        private const val KEY_STARTER_INITIALIZED = "starter_initialized"
        private const val KEY_ONBOARDING_COMPLETED = "onboarding_completed"
        private const val KEY_STAT_BUGS_FIXED = "stat_bugs_fixed"
        private const val KEY_STAT_FILES_CREATED = "stat_files_created"
        private const val KEY_STAT_AI_BUILDS = "stat_ai_builds"
        private const val KEY_STAT_CHALLENGES = "stat_challenges_completed"
        private const val KEY_COMPLETED_CHALLENGES = "completed_challenges"
        private const val KEY_RECENT_FOLDERS = "recent_folders"
        private const val KEY_LAST_FOLDER_URI = "last_folder_uri"
        private const val MAX_RECENTS = 20
    }
}
