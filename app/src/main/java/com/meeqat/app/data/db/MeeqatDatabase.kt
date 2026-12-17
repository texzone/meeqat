package com.meeqat.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.meeqat.app.domain.model.AlarmTimingMode
import com.meeqat.app.domain.model.MeeqatSound
import com.meeqat.app.domain.model.PrayerAlarmRule
import com.meeqat.app.domain.model.PrayerType
import com.meeqat.app.domain.model.WeekdayMask
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Database(
    entities = [AlarmRuleEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class MeeqatDatabase : RoomDatabase() {
    abstract fun alarmRuleDao(): AlarmRuleDao

    companion object {
        @Volatile
        private var INSTANCE: MeeqatDatabase? = null

        fun getInstance(context: Context): MeeqatDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    MeeqatDatabase::class.java,
                    "meeqat.db",
                ).build().also { INSTANCE = it }
            }
    }
}

class AlarmRepository(private val dao: AlarmRuleDao) {

    fun observeRules(): Flow<List<PrayerAlarmRule>> =
        dao.observeAll().map { list -> list.map { it.toDomain() } }

    suspend fun getAllRules(): List<PrayerAlarmRule> =
        dao.getAll().map { it.toDomain() }

    suspend fun getRule(id: Long): PrayerAlarmRule? =
        dao.getById(id)?.toDomain()

    suspend fun seedDefaultsIfEmpty() {
        if (dao.count() > 0) return
        val defaults = PrayerType.obligatoryPrayers.map { prayer ->
            AlarmRuleEntity.fromDomain(
                PrayerAlarmRule(
                    prayer = prayer,
                    enabled = false,
                    timingMode = if (prayer == PrayerType.FAJR) {
                        AlarmTimingMode.MINUTES_BEFORE_END
                    } else {
                        AlarmTimingMode.PERCENT_ELAPSED
                    },
                    value = if (prayer == PrayerType.FAJR) 20 else 70,
                    weekdayMask = WeekdayMask.ALL,
                    sound = MeeqatSound.FAJR_HORIZON,
                    vibrate = true,
                    crescendo = true,
                    snoozeMinutes = 5,
                    label = "",
                ),
            )
        }
        dao.insertAll(defaults)
    }

    suspend fun upsert(rule: PrayerAlarmRule): Long {
        val entity = AlarmRuleEntity.fromDomain(rule)
        return if (entity.id == 0L) {
            dao.insert(entity)
        } else {
            dao.update(entity)
            entity.id
        }
    }

    suspend fun delete(id: Long) {
        dao.deleteById(id)
    }
}
