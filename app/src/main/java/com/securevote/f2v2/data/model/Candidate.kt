package com.securevote.f2v2.data.model

data class Candidate(
    val id: String = "",
    val name: String = "",
    val party: String = "",
    val symbol: String = "",
    val voteCount: Int = 0
)
