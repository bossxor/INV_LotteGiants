package com.bossxor.lottegiants.data

import com.bossxor.lottegiants.domain.FavoritePlayer
import com.bossxor.lottegiants.domain.LiveDisplayMode
import com.bossxor.lottegiants.domain.ThemeMode
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.booleanOrNull

private const val USER_SETTINGS_BACKUP_VERSION = 1

class UserSettingsBackupPreview internal constructor(val backup: UserSettingsBackup) {
    val myTeam: String get() = backup.myTeam
    val favoriteCount: Int get() = backup.favorites.size
}

internal object UserSettingsBackupCodec {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private val canonicalFields by lazy {
        (json.parseToJsonElement(json.encodeToString(UserSettingsBackup.serializer(), UserSettingsBackup()))
            as JsonObject).keys
    }

    fun encode(backup: UserSettingsBackup): String {
        validate(backup)
        return json.encodeToString(UserSettingsBackup.serializer(), backup)
    }

    fun decode(raw: String): UserSettingsBackup {
        val root = json.parseToJsonElement(raw) as? JsonObject
            ?: throw IllegalArgumentException("설정 백업은 JSON 객체여야 합니다.")
        if ("version" !in root) {
            // Older exports omitted Kotlin default values (version=1 and sometimes favorites).
            // A real export always serialized all three of these non-default fields.
            val notifications = root["notifications"] as? JsonObject
            val liveMode = root["liveMode"] as? JsonPrimitive
            val theme = root["theme"] as? JsonPrimitive
            require(notifications != null && notifications.isNotEmpty() &&
                notifications.values.all { it is JsonPrimitive && !it.isString && it.booleanOrNull != null } &&
                liveMode != null && liveMode.isString && LiveDisplayMode.entries.any { it.name == liveMode.content } &&
                theme != null && theme.isString && ThemeMode.entries.any { it.name == theme.content } &&
                ("favorites" !in root || root["favorites"] is JsonArray)
            ) { "이전 설정 백업 형식을 확인할 수 없습니다." }
            return json.decodeFromJsonElement(UserSettingsBackup.serializer(), root).also(::validate)
        }
        val version = root["version"] as? JsonPrimitive
        require(version != null && !version.isString && version.intOrNull == USER_SETTINGS_BACKUP_VERSION) {
            "지원하지 않거나 누락된 백업 버전입니다."
        }
        require(root.keys.containsAll(canonicalFields) && root["favorites"] is JsonArray) {
            "설정 백업에 필수 항목이 누락되었거나 형식이 올바르지 않습니다."
        }
        return json.decodeFromJsonElement(UserSettingsBackup.serializer(), root).also(::validate)
    }

    fun validate(backup: UserSettingsBackup) {
        require(backup.version == USER_SETTINGS_BACKUP_VERSION) { "지원하지 않는 백업 버전입니다." }
        require(backup.favorites.all { it.code.isNotBlank() }) { "즐겨찾기 선수 코드가 비어 있습니다." }
    }
}

@Serializable
data class UserSettingsBackup(
    val version: Int = USER_SETTINGS_BACKUP_VERSION,
    val favorites: List<FavoritePlayer> = emptyList(),
    val notifications: Map<String, Boolean> = emptyMap(),
    val liveEnabled: Boolean = true,
    val liveMode: String = "",
    val liveLeadMinutes: Int = 120,
    val theme: String = "",
    val widgetOpacity: Int = 100,
    val widgetShowOppLogo: Boolean = true,
    val alertsLiveOnly: Boolean = false,
    val alertsMasterEnabled: Boolean = true,
    val alertVibrate: Boolean = true,
    val quietEnabled: Boolean = false,
    val quietStartHour: Int = 23,
    val quietEndHour: Int = 8,
    val myTeam: String = "",
    val chanceAtBatChange: Boolean = true,
)

@Serializable
data class AlertHistoryItem(
    val millis: Long,
    val type: String,
    val title: String,
    val text: String,
    val eventKey: String = "",
)
