package com.meeqat.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.meeqat.app.domain.model.AlarmDefaults
import com.meeqat.app.domain.model.AlarmProfile
import com.meeqat.app.domain.model.PrayerType
import com.meeqat.app.domain.model.TravelerAlarms
import kotlinx.coroutines.flow.Flow

data class AlarmTimeChange(val before: AlarmRuleEntity?, val after: AlarmRuleEntity)

@Dao
interface AlarmRuleDao {
    @Query("SELECT * FROM alarm_rules ORDER BY id ASC")
    fun observeAll(): Flow<List<AlarmRuleEntity>>

    @Query("SELECT * FROM alarm_rules ORDER BY id ASC")
    suspend fun getAll(): List<AlarmRuleEntity>

    @Query("SELECT * FROM alarm_rules WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): AlarmRuleEntity?

    @Query("SELECT COUNT(*) FROM alarm_rules")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: AlarmRuleEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entities: List<AlarmRuleEntity>)

    @Update
    suspend fun update(entity: AlarmRuleEntity)

    @Query("UPDATE alarm_rules SET enabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: Long, enabled: Boolean)

    @Query("SELECT weekdayMask, repeatMinutes FROM alarm_defaults WHERE id = 1")
    fun observeDefaults(): Flow<AlarmDefaults?>

    @Query("SELECT weekdayMask, repeatMinutes FROM alarm_defaults WHERE id = 1")
    suspend fun getDefaults(): AlarmDefaults?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveDefaults(value: AlarmDefaultsEntity)

    @Query("UPDATE alarm_rules SET weekdayMask = :days, repeatMinutes = :minutes")
    suspend fun setSchedule(days: Int, minutes: Int)

    @Transaction
    suspend fun applyDefaults(defaults: AlarmDefaults) {
        saveDefaults(AlarmDefaultsEntity(defaults))
        setSchedule(defaults.weekdayMask, defaults.repeatMinutes)
    }

    @Transaction
    suspend fun seedDefaultsIfEmpty() {
        if (count() == 0) {
            val defaults = getDefaults() ?: AlarmDefaults()
            insertAll(PrayerType.obligatoryPrayers.map { prayer ->
                // Installing or upgrading must never turn an alarm on.
                AlarmRuleEntity.fromDomain(defaults.newRule(prayer))
            })
        }
    }

    // A partial legacy database may lack one of the two destination rules.
    // Allocate real IDs for the scheduler, but never persist a forced enabled state.
    @Transaction
    suspend fun ensureTravelerTargets() {
        val present = getAll().map { it.prayerKey }.toSet()
        val defaults = getDefaults() ?: AlarmDefaults()
        for (prayer in TravelerAlarms.sources.keys) {
            if (prayer.storageKey !in present) insert(AlarmRuleEntity.fromDomain(defaults.newRule(prayer)))
        }
    }

    @Transaction
    suspend fun applyProfile(profile: AlarmProfile): List<AlarmTimeChange> {
        // ID order identifies the primary alarm. Optional and extra alarms stay untouched.
        val rules = getAll()
        val defaults = getDefaults() ?: AlarmDefaults()
        return PrayerType.obligatoryPrayers.mapNotNull { prayer ->
            val first = rules.firstOrNull { it.prayerKey == prayer.storageKey }
            if (first != null) {
                val updated = first.copy(enabled = true, timingModeKey = profile.mode.storageKey, value = profile.value)
                if (updated == first) return@mapNotNull null
                update(updated)
                AlarmTimeChange(first, updated)
            } else {
                val added = AlarmRuleEntity.fromDomain(profile.applyTo(defaults.newRule(prayer)))
                AlarmTimeChange(null, added.copy(id = insert(added)))
            }
        }
    }

    @Transaction
    suspend fun undoProfile(changes: List<AlarmTimeChange>): Boolean {
        // Check the whole change before writing. Never undo a newer time edit or delete an edited alarm.
        val rules = getAll().associateBy { it.id }
        for ((before, after) in changes) {
            val current = rules[after.id] ?: return false
            if (before == null && current != after) return false
            if (current.timingModeKey != after.timingModeKey || current.value != after.value) return false
        }
        for ((before, after) in changes) {
            if (before == null) deleteById(after.id)
            else {
                val current = rules.getValue(after.id)
                update(current.copy(
                    enabled = if (current.enabled == after.enabled) before.enabled else current.enabled,
                    timingModeKey = before.timingModeKey,
                    value = before.value,
                ))
            }
        }
        return true
    }

    @Query("DELETE FROM alarm_rules WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM alarm_rules")
    suspend fun deleteAll()

    @Transaction
    suspend fun replaceAll(defaults: AlarmDefaults, entities: List<AlarmRuleEntity>) {
        deleteAll()
        saveDefaults(AlarmDefaultsEntity(defaults))
        if (entities.isNotEmpty()) insertAll(entities)
    }

    @Query("UPDATE alarm_rules SET playbackDurationKey = '' WHERE playbackDurationKey LIKE 'clip|custom_imported|%'")
    suspend fun clearCustomImportedClips()
}
