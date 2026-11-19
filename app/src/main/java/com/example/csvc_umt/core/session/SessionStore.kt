package com.example.csvc_umt.core.session

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Token lives in process memory only; never serialize it into saved state. */
class Session internal constructor(val generation: Long, accessToken: String?) {
    @Volatile
    internal var accessToken = accessToken
        private set

    internal fun rotate(value: String) {
        accessToken = value
    }

    val isSignedIn: Boolean
        get() = accessToken != null

    override fun toString(): String = "Session(generation=$generation, signedIn=$isSignedIn)"
}

/** Captured only for server-side revocation after local sign-out. */
internal class LogoutToken(val value: String)

class SessionStore {
    private val mutableSession = MutableStateFlow(Session(0, null))
    val session = mutableSession.asStateFlow()

    @Synchronized
    fun begin(accessToken: String) {
        require(
            accessToken.isNotBlank() && accessToken.none { it.isWhitespace() || it.isISOControl() }
        ) {
            "Invalid access token"
        }
        mutableSession.value = Session(mutableSession.value.generation + 1, accessToken)
    }

    @Synchronized
    fun clear(expected: Session = session.value) {
        if (!isCurrent(expected)) return
        mutableSession.value = Session(expected.generation + 1, null)
    }

    fun isCurrent(expected: Session): Boolean = session.value === expected
}
