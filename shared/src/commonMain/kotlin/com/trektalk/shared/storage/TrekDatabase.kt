package com.trektalk.shared.storage

import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.RoomDatabase

/** Every version change needs a migration and a test, so an update never loses saved treks. */
@Database(
    entities = [
        TrekEntity::class, TrackPointEntity::class, OutboxMessage::class, AcceptedMessage::class, MemberEntity::class,
        VoiceMessage::class, PositionEntity::class, OwnSosEntity::class, SosAnswerEntity::class, SosAlertEntity::class,
        OwnSosSquadEntity::class, SquadCard::class, ChatRow::class, ChatSound::class, ChatWords::class,
        ChatReactionRow::class, ChatReceipt::class, ChatDeletion::class, ChatPersonRow::class, ChatRoom::class,
        ChatPhotoRow::class, ChatPlaceRow::class, SosLineRow::class, PortraitEntity::class,
        TrekNoteRow::class,
    ],
    version = 12,
    autoMigrations = [
        AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3), AutoMigration(from = 3, to = 4),
        AutoMigration(from = 4, to = 5), AutoMigration(from = 5, to = 6),
        AutoMigration(from = 6, to = 7), AutoMigration(from = 7, to = 8),
        AutoMigration(from = 8, to = 9), AutoMigration(from = 9, to = 10),
        AutoMigration(from = 10, to = 11), AutoMigration(from = 11, to = 12),
    ],
)
abstract class TrekDatabase : RoomDatabase() {
    abstract fun trekDao(): TrekDao
    abstract fun messageDao(): MessageDao
    abstract fun memberDao(): MemberDao
    abstract fun voiceDao(): VoiceDao
    abstract fun positionDao(): PositionDao
    abstract fun sosDao(): SosDao
    abstract fun sosLineDao(): SosLineDao
    abstract fun squadCardDao(): SquadCardDao
    abstract fun chatDao(): ChatDao
    abstract fun portraitDao(): PortraitDao
    abstract fun trekNoteDao(): TrekNoteDao
}
