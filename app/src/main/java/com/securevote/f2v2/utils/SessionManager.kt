package com.securevote.f2v2.utils

import java.util.UUID

object SessionManager {
    private val activeTokens = mutableMapOf<String, String>() // Token -> VoterId
    private val tokenTimeouts = mutableMapOf<String, Long>()

    // 5 Minute Expiry
    private const val EXPIRY_TIME_MS = 5 * 60 * 1000L

    @Synchronized
    fun generateToken(voterId: String): String {
        val token = UUID.randomUUID().toString()
        activeTokens[token] = voterId
        tokenTimeouts[token] = System.currentTimeMillis() + EXPIRY_TIME_MS
        return token
    }

    @Synchronized
    fun validateAndConsumeToken(token: String): String? {
        val expiry = tokenTimeouts[token] ?: return null
        if (System.currentTimeMillis() > expiry) {
            // Token expired
            activeTokens.remove(token)
            tokenTimeouts.remove(token)
            return null
        }
        
        val voterId = activeTokens[token]
        // Consume token (One-Time Use)
        activeTokens.remove(token)
        tokenTimeouts.remove(token)
        
        return voterId
    }
}
