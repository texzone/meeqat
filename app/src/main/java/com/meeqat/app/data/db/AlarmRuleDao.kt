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
    suspend fun applyProfile(profile: AlarmProfile) {
        // getAll is ordered by id, so additional alarms and optional Sunrise stay untouched.
        val rules = getAll()
        PrayerType.obligatoryPrayers.forEach { prayer ->
            val first = rules.firstOrNull { it.prayerKey == prayer.storageKey }
            if (first != null) {
                update(first.copy(timingModeKey = profile.mode.storageKey, value = profile.value))
            } else {
                insert(AlarmRuleEntity.fromDomain(profile.applyTo(PrayerAlarmRule(prayer = prayer))))
            }
        }
    }

    @Query("DELETE FROM alarm_rules WHERE id = :id")
    suspend fun deleteById(id: Long)
}
