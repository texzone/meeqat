package com.meeqat.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.meeqat.app.domain.model.AlarmProfile
import com.meeqat.app.domain.model.PrayerAlarmRule
import com.meeqat.app.domain.model.PrayerType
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

    @Transaction
    suspend fun seedDefaultsIfEmpty() {
        if (count() == 0) {
            insertAll(PrayerType.obligatoryPrayers.map { prayer ->
                AlarmRuleEntity.fromDomain(AlarmProfile.PUNCTUAL.applyTo(PrayerAlarmRule(prayer = prayer)))
            })
        }
    }

    @Transaction
    suspend fun applyProfile(profile: AlarmProfile): List<AlarmTimeChange> {
        // ID order identifies the primary alarm. Optional and extra alarms stay untouched.
        val rules = getAll()
        return PrayerType.obligatoryPrayers.mapNotNull { prayer ->
            val first = rules.firstOrNull { it.prayerKey == prayer.storageKey }
            if (first != null) {
                val updated = first.copy(timingModeKey = profile.mode.storageKey, value = profile.value)
                if (updated == first) return@mapNotNull null
                update(updated)
                AlarmTimeChange(first, updated)
            } else {
                val added = AlarmRuleEntity.fromDomain(profile.applyTo(PrayerAlarmRule(prayer = prayer)))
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
            else update(rules.getValue(after.id).copy(timingModeKey = before.timingModeKey, value = before.value))
        }
        return true
    }

    @Query("DELETE FROM alarm_rules WHERE id = :id")
    suspend fun deleteById(id: Long)
}
