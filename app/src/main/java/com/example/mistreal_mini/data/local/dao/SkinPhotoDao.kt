package com.example.mistreal_mini.data.local.dao

import androidx.room.*
import com.example.mistreal_mini.data.local.entity.SkinPhotoEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SkinPhotoDao {
    @Query("SELECT * FROM skin_photos WHERE userId = :userId ORDER BY timestamp DESC")
    fun getAllPhotos(userId: String): Flow<List<SkinPhotoEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPhoto(photo: SkinPhotoEntity)

    @Delete
    suspend fun deletePhoto(photo: SkinPhotoEntity)
}
