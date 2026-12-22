package com.trektalk.app

import android.app.Application
import androidx.room.Room
import com.trektalk.app.data.TrekDao
import com.trektalk.app.data.TrekDatabase

class TrekTalkApplication : Application() {
    val trekDao: TrekDao by lazy {
        Room.databaseBuilder(this, TrekDatabase::class.java, "treks.db").build().trekDao()
    }
}
