package ru.samogonpro.app.di

import android.content.Context
import androidx.room.Room
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import ru.samogonpro.app.data.JournalDatabase
import ru.samogonpro.app.data.RoomJournal
import ru.samogonpro.app.domain.JournalRepository

@Module
@InstallIn(SingletonComponent::class)
abstract class JournalModule {
    @Binds abstract fun repository(journal: RoomJournal): JournalRepository

    companion object {
        @Provides
        @Singleton
        fun database(@ApplicationContext context: Context): JournalDatabase =
            Room.databaseBuilder(context, JournalDatabase::class.java, "samogon.db").build()
    }
}
