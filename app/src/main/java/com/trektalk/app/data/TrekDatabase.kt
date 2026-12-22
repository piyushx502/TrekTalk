package com.trektalk.app.data

import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.RoomDatabase

/** Every version change needs a migration and a test, so an update never loses saved treks. */
@Database(
    entities = [
        Trek::class, TrackPoint::class, OutboxMessage::class, AcceptedMessage::class, Member::class,
        VoiceMessage::class,
    ],
    version = 4,
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3), AutoMigration(from = 3, to = 4)],
)
abstract class TrekDatabase : RoomDatabase() {
    abstract fun trekDao(): TrekDao
    abstract fun messageDao(): MessageDao
    abstract fun memberDao(): MemberDao
    abstract fun voiceDao(): VoiceDao
}
