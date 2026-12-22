package com.example.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface VideoProjectDao {
    @Query("SELECT * FROM video_projects ORDER BY updatedAt DESC")
    fun observeAllProjects(): Flow<List<VideoProjectEntity>>

    @Query("SELECT * FROM video_projects WHERE id = :id LIMIT 1")
    suspend fun getProjectById(id: Long): VideoProjectEntity?

    @Query("SELECT * FROM video_projects WHERE id = :id LIMIT 1")
    fun observeProjectById(id: Long): Flow<VideoProjectEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProject(project: VideoProjectEntity): Long

    @Update
    suspend fun updateProject(project: VideoProjectEntity)

    @Query("UPDATE video_projects SET status = :status, progressPercent = :progressPercent, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateProgress(id: Long, status: String, progressPercent: Int, updatedAt: Long = System.currentTimeMillis())

    @Query(
        "UPDATE video_projects SET status = :status, progressPercent = 100, outputPath = :outputPath, " +
            "outputWidth = :outputWidth, outputHeight = :outputHeight, outputFps = :outputFps, " +
            "outputSizeBytes = :outputSizeBytes, errorMessage = NULL, updatedAt = :updatedAt WHERE id = :id"
    )
    suspend fun markCompleted(
        id: Long,
        status: String,
        outputPath: String,
        outputWidth: Int,
        outputHeight: Int,
        outputFps: Float,
        outputSizeBytes: Long,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query("UPDATE video_projects SET status = :status, errorMessage = :errorMessage, updatedAt = :updatedAt WHERE id = :id")
    suspend fun markFailed(id: Long, status: String, errorMessage: String?, updatedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM video_projects WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM video_projects")
    suspend fun clearAll()
}
