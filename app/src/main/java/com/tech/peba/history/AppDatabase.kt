package com.tech.peba.history

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * Banco de dados local do app.
 *
 * Ao mudar uma tabela (ex.: novo campo em [DownloadRecord]), aumente [version]
 * e escreva uma Migration — senão o histórico de quem já usa o app é perdido.
 */
@Database(entities = [DownloadRecord::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {

    abstract fun downloadRecordDao(): DownloadRecordDao

    companion object {
        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "peba.db").build()
    }
}
