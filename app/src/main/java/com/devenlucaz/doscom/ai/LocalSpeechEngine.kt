package com.devenlucaz.doscom.ai

import android.graphics.Bitmap
import com.devenlucaz.doscom.personality.ConversationHistory
import com.devenlucaz.doscom.personality.UserMood

object LocalSpeechEngine {
    
    suspend fun speak(
        trigger: String,
        screenContext: String,
        history: ConversationHistory,
        mood: UserMood,
        appName: String,
        sessionMinutes: Int,
        screenshot: Bitmap? = null
    ): String {
        val triggerLower = trigger.lowercase()
        
        // Simple toddler-like keyword matching
        if (triggerLower.contains("hello") || triggerLower.contains("hi")) return "Hi hi! Let's play!"
        if (triggerLower.contains("what") && triggerLower.contains("doing")) return "I'm looking at $appName! It's so cool!"
        if (triggerLower.contains("sleep") || triggerLower.contains("tired")) return "Yawn... I'm sweepy too."
        if (triggerLower.contains("cheese") || triggerLower.contains("photo") || triggerLower.contains("screenshot")) return "Caught in 4K! \uD83D\uDCF8"
        if (triggerLower.contains("bad") || triggerLower.contains("stop")) return "Oh no! I'm sorry!"
        if (triggerLower.contains("good") || triggerLower.contains("yay")) return "Yay! We did it!"
        if (triggerLower.contains("name")) return "I'm DosCom! Boop!"
        
        // Default random toddler responses
        val defaults = listOf(
            "Ooh! What's that?",
            "Can I touch it?",
            "Look! It's $appName!",
            "I'm having fun!",
            "Boop!",
            "Are we winning?"
        )
        return defaults.random()
    }
}
