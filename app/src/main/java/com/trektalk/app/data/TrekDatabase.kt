package com.trektalk.app.data

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(entities = [Trek::class, TrackPoint::class], version = 1)
abstract class TrekDatabase : RoomDatabase() {
    abstract fun trekDao(): TrekDao
}
