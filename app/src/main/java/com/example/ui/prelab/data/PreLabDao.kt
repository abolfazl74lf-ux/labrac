package com.example.ui.prelab.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface PreLabDao {

    @Query("SELECT * FROM prelab_sheets ORDER BY updatedAt DESC")
    fun observeAllSheets(): Flow<List<PreLabSheetEntity>>

    @Query("SELECT * FROM prelab_sheets WHERE id = :id LIMIT 1")
    fun observeSheetById(id: String): Flow<PreLabSheetEntity?>

    @Query("SELECT * FROM prelab_sheets WHERE linkedTaskId = :taskId ORDER BY updatedAt DESC")
    fun observeSheetsForTask(taskId: String): Flow<List<PreLabSheetEntity>>

    @Query("SELECT * FROM prelab_sheets WHERE id = :id LIMIT 1")
    suspend fun getSheetById(id: String): PreLabSheetEntity?

    @Query("SELECT * FROM prelab_sheets ORDER BY updatedAt DESC")
    suspend fun getAllSheetsOnce(): List<PreLabSheetEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSheet(sheet: PreLabSheetEntity)

    @Update
    suspend fun updateSheet(sheet: PreLabSheetEntity)

    @Query("DELETE FROM prelab_sheets WHERE id = :id")
    suspend fun deleteSheetById(id: String)
}
