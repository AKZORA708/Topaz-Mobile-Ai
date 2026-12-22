package com.example.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.data.model.ProcessingStatus

@Entity(tableName = "video_projects")
data class VideoProjectEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val sourceUri: String,
    val outputPath: String? = null,
    val thumbnailPath: String? = null,
    val sourceWidth: Int,
    val sourceHeight: Int,
    val outputWidth: Int = 0,
    val outputHeight: Int = 0,
    val durationMs: Long,
    val sourceFps: Float,
    val outputFps: Float = 0f,
    val sourceSizeBytes: Long,
    val outputSizeBytes: Long = 0L,
    val containerFormat: String,
    val presetSummary: String,
    val engineBackend: String,
    val status: String = ProcessingStatus.DRAFT.name,
    val progressPercent: Int = 0,
    val errorMessage: String? = null,
    val workRequestId: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)
