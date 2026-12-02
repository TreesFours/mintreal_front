package com.example.mistreal_mini.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * A single entry in the skin photo timeline — a non-diagnostic photo log
 * over time, not a skin-condition analyzer. filePath points at a photo in
 * the app's own private files dir (not MediaStore/gallery), same reasoning
 * as every other locally-captured, not-meant-to-be-shared image in this app.
 */
@Entity(tableName = "skin_photos")
data class SkinPhotoEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userId: String,
    val filePath: String,
    val areaLabel: String?,
    val note: String?,
    val timestamp: Long = System.currentTimeMillis()
)
