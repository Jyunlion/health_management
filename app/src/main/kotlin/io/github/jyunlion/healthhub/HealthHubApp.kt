package io.github.jyunlion.healthhub

import android.app.Application
import androidx.room.Room
import io.github.jyunlion.healthhub.journal.JournalDatabase
import io.github.jyunlion.healthhub.journal.JournalRepository
import io.github.jyunlion.healthhub.journal.RoomJournalRepository

class HealthHubApp : Application() {
    val journalRepository: JournalRepository by lazy {
        val database = Room.databaseBuilder(this, JournalDatabase::class.java, "journal.db").build()
        RoomJournalRepository(database.entries())
    }
}
