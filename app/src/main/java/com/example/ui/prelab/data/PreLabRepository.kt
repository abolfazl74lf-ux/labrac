package com.example.ui.prelab.data

import kotlinx.coroutines.flow.Flow
import java.util.UUID

class PreLabRepository(
    private val dao: PreLabDao
) {
    fun observeAllSheets(): Flow<List<PreLabSheetEntity>> = dao.observeAllSheets()

    fun observeSheetById(id: String): Flow<PreLabSheetEntity?> = dao.observeSheetById(id)

    fun observeSheetsForTask(taskId: String): Flow<List<PreLabSheetEntity>> =
        dao.observeSheetsForTask(taskId)

    suspend fun getSheetById(id: String): PreLabSheetEntity? = dao.getSheetById(id)

    suspend fun getAllSheetsOnce(): List<PreLabSheetEntity> = dao.getAllSheetsOnce()

    suspend fun saveSheet(
        id: String = UUID.randomUUID().toString(),
        title: String,
        elements: List<PreLabElement>,
        linkedTaskId: String? = null,
        createdAt: Long? = null
    ): PreLabSheetEntity {
        val now = System.currentTimeMillis()
        val existingCreatedAt = createdAt ?: dao.getSheetById(id)?.createdAt ?: now
        val entity = PreLabSheetEntity(
            id = id,
            title = title.trim().ifBlank { "Untitled Pre-Lab Sheet" },
            createdAt = existingCreatedAt,
            updatedAt = now,
            linkedTaskId = linkedTaskId,
            canvasJson = PreLabElementJsonCodec.encode(elements)
        )
        dao.insertSheet(entity)
        return entity
    }

    suspend fun deleteSheetById(id: String) {
        dao.deleteSheetById(id)
    }

    fun decodeElements(sheet: PreLabSheetEntity): List<PreLabElement> =
        PreLabElementJsonCodec.decode(sheet.canvasJson)

    fun encodeElements(elements: List<PreLabElement>): String =
        PreLabElementJsonCodec.encode(elements)
}
