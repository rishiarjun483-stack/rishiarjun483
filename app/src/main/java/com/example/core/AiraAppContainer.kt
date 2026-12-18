package com.example.core

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.R
import com.example.data.ai.AiAssistantRepository
import com.example.data.remote.FirestoreRepository
import com.example.presentation.ChatViewModel
import com.example.presentation.SkillsViewModel
import com.example.presentation.VisionViewModel
import com.example.voice.VoiceAssistantManager
import com.google.firebase.firestore.FirebaseFirestore

class AiraAppContainer(context: Context) {
    private val appContext = context.applicationContext

    private val firestoreDb: FirebaseFirestore = FirebaseFirestore.getInstance(
        appContext.getString(R.string.firestore_database_id)
    )

    val firestoreRepository = FirestoreRepository(firestoreDb)
    val aiAssistantRepository = AiAssistantRepository()
    val voiceAssistantManager = VoiceAssistantManager(appContext)

    fun viewModelFactory(currentUserId: String): ViewModelProvider.Factory =
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return when {
                    modelClass.isAssignableFrom(ChatViewModel::class.java) -> ChatViewModel(
                        currentUserId = currentUserId,
                        aiRepository = aiAssistantRepository,
                        firestoreRepository = firestoreRepository,
                        voiceManager = voiceAssistantManager
                    ) as T
                    modelClass.isAssignableFrom(VisionViewModel::class.java) -> VisionViewModel(
                        appContext = appContext,
                        currentUserId = currentUserId,
                        aiRepository = aiAssistantRepository,
                        firestoreRepository = firestoreRepository,
                        voiceManager = voiceAssistantManager
                    ) as T
                    modelClass.isAssignableFrom(SkillsViewModel::class.java) -> SkillsViewModel(
                        currentUserId = currentUserId,
                        aiRepository = aiAssistantRepository,
                        firestoreRepository = firestoreRepository,
                        voiceManager = voiceAssistantManager
                    ) as T
                    else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
                }
            }
        }
}
