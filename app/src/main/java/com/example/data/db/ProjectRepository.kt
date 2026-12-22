package com.example.data.db

import kotlinx.coroutines.flow.Flow

class ProjectRepository(private val dao: VideoProjectDao) {
    val allProjects: Flow<List<VideoProjectEntity>> = dao.observeAllProjects()

    fun observeProject(id: Long): Flow<VideoProjectEntity?> = dao.observeProjectById(id)

    suspend fun getById(id: Long): VideoProjectEntity? = dao.getProjectById(id)

    suspend fun insert(project: VideoProjectEntity): Long = dao.insertProject(project)

    suspend fun update(project: VideoProjectEntity) = dao.updateProject(project)

    suspend fun updateProgress(id: Long, status: String, progressPercent: Int) =
        dao.updateProgress(id, status, progressPercent)

    suspend fun markCompleted(
        id: Long,
        status: String,
        outputPath: String,
        outputWidth: Int,
        outputHeight: Int,
        outputFps: Float,
        outputSizeBytes: Long
    ) = dao.markCompleted(id, status, outputPath, outputWidth, outputHeight, outputFps, outputSizeBytes)

    suspend fun markFailed(id: Long, status: String, errorMessage: String?) =
        dao.markFailed(id, status, errorMessage)

    suspend fun delete(id: Long) = dao.deleteById(id)

    suspend fun clearAll() = dao.clearAll()
}
