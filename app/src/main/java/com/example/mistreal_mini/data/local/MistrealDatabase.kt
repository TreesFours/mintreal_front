package com.example.mistreal_mini.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import com.example.mistreal_mini.data.local.dao.ChatDao
import com.example.mistreal_mini.data.local.dao.LocationHistoryDao
import com.example.mistreal_mini.data.local.dao.NavigationHistoryDao
import com.example.mistreal_mini.data.local.dao.SavedIntelDao
import com.example.mistreal_mini.data.local.dao.SocialContactDao
import com.example.mistreal_mini.data.local.dao.SocialPostDao
import com.example.mistreal_mini.data.local.dao.PinnedTrendDao
import com.example.mistreal_mini.data.local.dao.ScribeDao
import com.example.mistreal_mini.data.local.dao.BankDao
import com.example.mistreal_mini.data.local.dao.VerifiedFaceDao
import com.example.mistreal_mini.data.local.dao.business.BusinessDao
import com.example.mistreal_mini.data.local.dao.PinnedGameDao
import com.example.mistreal_mini.data.local.dao.DelayedTrendDao
import com.example.mistreal_mini.data.local.dao.SkinPhotoDao
import com.example.mistreal_mini.data.local.entity.*

@Database(
    entities = [
        ChatEntity::class,
        LocationHistoryEntity::class,
        SavedIntelEntity::class,
        SocialContactEntity::class,
        SocialPostEntity::class,
        PinnedTrendEntity::class,
        ScribeNoteEntity::class,
        BusinessEntity::class,
        BusinessItemEntity::class,
        BankLinkEntity::class,
        VerifiedFaceEntity::class,
        PinnedGameEntity::class,
        DelayedTrendEntity::class,
        SkinPhotoEntity::class,
        NavigationHistoryEntity::class
    ],
    version = 23,
    exportSchema = false
)
abstract class MistrealDatabase : RoomDatabase() {
    abstract fun chatDao(): ChatDao
    abstract fun locationHistoryDao(): LocationHistoryDao
    abstract fun navigationHistoryDao(): NavigationHistoryDao
    abstract fun savedIntelDao(): SavedIntelDao
    abstract fun socialContactDao(): SocialContactDao
    abstract fun socialPostDao(): SocialPostDao
    abstract fun pinnedTrendDao(): PinnedTrendDao
    abstract fun scribeDao(): ScribeDao
    abstract fun businessDao(): BusinessDao
    abstract fun bankDao(): BankDao
    abstract fun verifiedFaceDao(): VerifiedFaceDao
    abstract fun pinnedGameDao(): PinnedGameDao
    abstract fun delayedTrendDao(): DelayedTrendDao
    abstract fun skinPhotoDao(): SkinPhotoDao
}
