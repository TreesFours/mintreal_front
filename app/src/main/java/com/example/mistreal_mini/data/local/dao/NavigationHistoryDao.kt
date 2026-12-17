package com.example.mistreal_mini.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.mistreal_mini.data.local.entity.NavigationHistoryEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface NavigationHistoryDao {
    @Query("SELECT * FROM navigation_history WHERE userId = :userId ORDER BY timestamp DESC")
    fun getAll(userId: String): Flow<List<NavigationHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: NavigationHistoryEntity)

    @Query("DELETE FROM navigation_history WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM navigation_history WHERE userId = :userId")
    suspend fun nukeHistory(userId: String)
}
