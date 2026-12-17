package com.meeqat.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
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

    @Query("DELETE FROM alarm_rules WHERE id = :id")
    suspend fun deleteById(id: Long)
}
