package com.tech.peba.history

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/** Consultas ao histórico. O Room gera o código SQL a partir destas anotações. */
@Dao
interface DownloadRecordDao {

    /** Todos os registros, do mais recente para o mais antigo. Atualiza sozinho quando o banco muda. */
    @Query("SELECT * FROM downloads ORDER BY finishedAt DESC")
    fun observeAll(): Flow<List<DownloadRecord>>

    @Insert
    suspend fun insert(record: DownloadRecord): Long

    @Delete
    suspend fun delete(record: DownloadRecord)
}
