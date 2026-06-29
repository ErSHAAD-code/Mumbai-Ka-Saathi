package com.example.services

import com.example.navigation.AppSharedState
import com.example.navigation.ComplaintItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*

class ComplaintService {
    private val geminiService = GeminiService.getInstance()

    companion object {
        @Volatile
        private var instance: ComplaintService? = null

        fun getInstance(): ComplaintService {
            return instance ?: synchronized(this) {
                instance ?: ComplaintService().also { instance = it }
            }
        }
    }

    // Pick image - simulate selection of some predefined high-quality images
    suspend fun pickImage(source: String): String = withContext(Dispatchers.IO) {
        delay(800) // Simulating picking action
        if (source == "camera") {
            "https://images.unsplash.com/photo-1595275312780-3a010464f9e1?w=500&auto=format&fit=crop&q=60" // Simulated pothole/road
        } else {
            "https://images.unsplash.com/photo-1541888946425-d81bb19240f5?w=500&auto=format&fit=crop&q=60" // Simulated construction/infrastructure
        }
    }

    // Upload image - simulate uploading to cloud storage
    suspend fun uploadImage(localPath: String): String = withContext(Dispatchers.IO) {
        delay(1200) // Simulate upload network delay
        localPath // Return uploaded URL (simulated as the unsplash url directly)
    }

    // Save complaint to state
    suspend fun saveComplaint(
        title: String,
        description: String,
        category: String,
        location: String,
        imageUrl: String?
    ): Boolean = withContext(Dispatchers.IO) {
        delay(1000) // Simulate backend API write latency
        val currentDate = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date())
        val newComplaint = ComplaintItem(
            id = System.currentTimeMillis().toString(),
            title = title,
            category = category,
            description = description,
            location = location.ifBlank { "Mumbai, MH" },
            status = "Pending",
            date = currentDate
        )
        withContext(Dispatchers.Main) {
            AppSharedState.complaintsList.add(0, newComplaint)
        }
        true
    }

    // Generate better complaint using Gemini
    suspend fun generateComplaintUsingGemini(description: String): String {
        val systemPrompt = "You are an assistant for Mumbai civic complaints. Rewrite the following user-submitted civic grievance/complaint description into a highly professional, polite, yet firm formal complaint in English, suitable for submitting to municipal officers at the MCGM (Municipal Corporation of Greater Mumbai). Make it clear, concise, structured, and emphasize civic impact. Ensure it does not mention any placeholder dates/names unless provided by the user. User input: \"$description\""
        return geminiService.sendMessage(systemPrompt)
    }
}
