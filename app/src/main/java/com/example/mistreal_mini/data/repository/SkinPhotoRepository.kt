package com.example.mistreal_mini.data.repository

import com.example.mistreal_mini.data.local.dao.SkinPhotoDao
import com.example.mistreal_mini.data.local.entity.SkinPhotoEntity
import kotlinx.coroutines.flow.Flow
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SkinPhotoRepository @Inject constructor(
    private val skinPhotoDao: SkinPhotoDao,
    private val authRepository: AuthRepository
) {
    private val currentUserId: String
        get() = authRepository.currentUser?.uid ?: "guest"

    fun getAllPhotos(): Flow<List<SkinPhotoEntity>> {
        return skinPhotoDao.getAllPhotos(currentUserId)
    }

    suspend fun savePhoto(filePath: String, areaLabel: String? = null, note: String? = null) {
        skinPhotoDao.insertPhoto(
            SkinPhotoEntity(userId = currentUserId, filePath = filePath, areaLabel = areaLabel, note = note)
        )
    }

    // Entity is file-backed (filePath points into the app's own files dir,
    // not MediaStore) -- deleting just the DB row would leak the photo file
    // on disk forever, so this removes both together.
    suspend fun deletePhoto(photo: SkinPhotoEntity) {
        skinPhotoDao.deletePhoto(photo)
        runCatching { File(photo.filePath).delete() }
    }
}
