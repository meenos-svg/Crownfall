package com.example.data

/** Turning network failures into words a player understands (part 104). */
object NetErrors {
    const val FRIENDLY = "Connection lost. Check your internet; the game will keep trying."

    private val CONNECTION = listOf(
        "unable to resolve host", "no address associated with hostname", "failed to connect", "connection refused",
        "connection reset", "timeout", "timed out", "network is unreachable", "software caused connection abort",
        "unexpected end of stream", "socket closed", "connection closed", "sslhandshake", "ssl handshake"
    )

    fun isConnectionProblem(msg: String?): Boolean {
        val m = msg?.lowercase() ?: return false
        return CONNECTION.any { it in m }
    }

    /**
     * Strips the transport wrapper from a server error ("HTTP request to https://…/rpc/x (POST) failed with message: …"),
     * keeping the server's own sentence.
     */
    fun clean(msg: String): String {
        val marker = "failed with message:"
        val i = msg.indexOf(marker, ignoreCase = true)
        val core = if (i >= 0) msg.substring(i + marker.length).trim() else msg
        return if (core.startsWith("HTTP request to", ignoreCase = true)) "Something went wrong. Please try again." else core
    }
}
