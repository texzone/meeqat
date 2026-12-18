package com.meeqat.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.meeqat.app.domain.model.AlarmProfile
import com.meeqat.app.domain.model.PrayerAlarmRule
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Database(
    entities = [AlarmRuleEntity::class],
    version = 3,
    exportSchema = false,
)
abstract class MeeqatDatabase : RoomDatabase() {
    abstract fun alarmRuleDao(): AlarmRuleDao

    companion object {
        internal val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE alarm_rules ADD COLUMN repeatMinutes INTEGER NOT NULL DEFAULT 0")
            }
        }

        internal val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Earlier versions stored the default as a concrete sound on every alarm.
                db.execSQL("UPDATE alarm_rules SET soundKey = '' WHERE soundKey = 'fajr_horizon'")
            }
        }

        @Volatile
        private var INSTANCE: MeeqatDatabase? = null

        fun getInstance(context: Context): MeeqatDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    MeeqatDatabase::class.java,
                    "meeqat.db",
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3).build().also { INSTANCE = it }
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

    suspend fun seedDefaultsIfEmpty() = dao.seedDefaultsIfEmpty()

    suspend fun applyProfile(profile: AlarmProfile) = dao.applyProfile(profile)

    suspend fun undoProfile(changes: List<AlarmTimeChange>) = dao.undoProfile(changes)

    suspend fun setEnabled(rule: PrayerAlarmRule, enabled: Boolean) {
        if (rule.id == 0L) upsert(rule.copy(enabled = enabled)) else dao.setEnabled(rule.id, enabled)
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
