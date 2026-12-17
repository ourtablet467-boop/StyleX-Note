package com.example.data.remote

import android.graphics.Bitmap
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.content
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout

sealed interface AiAssistantUiState {
    data object Idle : AiAssistantUiState
    data object Loading : AiAssistantUiState
    data class Streaming(val text: String) : AiAssistantUiState
    data class Success(val text: String) : AiAssistantUiState
    data class Error(val message: String) : AiAssistantUiState
}

enum class AiStudyAction(val label: String, val promptPrefix: String) {
    EXPLAIN_NOTES("Explain Notes", "Explain these study notes clearly with key concepts and intuition:"),
    SUMMARIZE("Summarize Page", "Provide a concise, structured bullet summary of these notes:"),
    EXPLAIN_MATH("Explain Math", "Solve and explain any mathematical expressions or concepts step by step:"),
    ASSIST_WRITING("Assist Writing", "Improve clarity, flow, and academic polish for these notes:"),
    ORGANIZE("Organize Info", "Organize these notes into clean sections, definitions, and action items:"),
    GENERATE_QUIZ("Study Quiz", "Generate 4 practice questions with answers based on these notes:")
}

class AiAssistantRepository {
    private val model by lazy {
        Firebase.ai.generativeModel("gemini-3.8-flash")
    }

    fun streamStudyAssistance(
        action: AiStudyAction,
        noteText: String,
        canvasSnapshot: Bitmap? = null,
        customQuestion: String = ""
    ): Flow<AiAssistantUiState> = flow {
        emit(AiAssistantUiState.Loading)
        val prompt = buildString {
            appendLine(action.promptPrefix)
            if (customQuestion.isNotBlank()) {
                appendLine("User question: $customQuestion")
            }
            if (noteText.isNotBlank()) {
                appendLine("Notes content:")
                appendLine(noteText)
            } else if (canvasSnapshot == null) {
                appendLine("The user's current page has no text yet. Provide helpful guidance on how to get started with this study mode.")
            }
        }

        val accumulated = StringBuilder()
        try {
            withTimeout(60_000L) {
                val inputContent = content {
                    text(prompt)
                    if (canvasSnapshot != null) {
                        image(canvasSnapshot)
                    }
                }
                model.generateContentStream(inputContent).collect { chunk ->
                    val chunkText = chunk.text.orEmpty()
                    if (chunkText.isNotEmpty()) {
                        accumulated.append(chunkText)
                        emit(AiAssistantUiState.Streaming(accumulated.toString()))
                    }
                }
            }
            if (accumulated.isNotBlank()) {
                emit(AiAssistantUiState.Success(accumulated.toString()))
            } else {
                emit(AiAssistantUiState.Error("Gemini returned an empty response."))
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI study request timed out", e)
            emit(AiAssistantUiState.Error("AI request timed out after 60 seconds. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Firebase AI generation failed", e)
            emit(AiAssistantUiState.Error(e.localizedMessage ?: "AI request failed."))
        }
    }

    fun recognizeHandwritingOcr(regionBitmap: Bitmap): Flow<AiAssistantUiState> = flow {
        emit(AiAssistantUiState.Loading)
        val prompt = buildString {
            appendLine("Transcribe the handwritten text, formulas, or printed labels shown in this cropped note image into clean plain text.")
            appendLine("Preserve natural line breaks and mathematical symbols where appropriate.")
            appendLine("Return ONLY the transcribed text with no preamble, explanations, or markdown code fences.")
        }
        val accumulated = StringBuilder()
        try {
            withTimeout(60_000L) {
                val inputContent = content {
                    text(prompt)
                    image(regionBitmap)
                }
                model.generateContentStream(inputContent).collect { chunk ->
                    val chunkText = chunk.text.orEmpty()
                    if (chunkText.isNotEmpty()) {
                        accumulated.append(chunkText)
                        emit(AiAssistantUiState.Streaming(accumulated.toString().trim()))
                    }
                }
            }
            val finalText = accumulated.toString().trim()
            if (finalText.isNotEmpty()) {
                emit(AiAssistantUiState.Success(finalText))
            } else {
                emit(AiAssistantUiState.Error("No readable handwriting or text detected in the selected area."))
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "OCR request timed out", e)
            emit(AiAssistantUiState.Error("OCR timed out after 60 seconds. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Handwriting OCR failed", e)
            emit(AiAssistantUiState.Error(e.localizedMessage ?: "Handwriting recognition failed."))
        }
    }

    private companion object {
        const val TAG = "AiAssistantRepository"
    }
}
