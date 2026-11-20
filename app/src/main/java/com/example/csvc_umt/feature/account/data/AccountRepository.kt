package com.example.csvc_umt.feature.account.data

import com.example.csvc_umt.core.network.*
import com.example.csvc_umt.core.session.*
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal class AccountRepository(
    private val api: AccountApi,
    private val sessions: SessionStore,
    private val vault: RefreshTokenStore,
) : PermissionRepository {
    private val sessionLock = Mutex()

    private fun accept(tokens: Tokens) {
        if (
            tokens.accessToken.isBlank() ||
                tokens.accessToken.any { it.isWhitespace() || it.isISOControl() } ||
                tokens.refreshToken.isBlank()
        )
            throw IOException("Invalid session response")
        vault.write(tokens.refreshToken)
    }

    suspend fun login(login: String, password: String) =
        withContext(Dispatchers.IO) {
            sessionLock.withLock {
                apiRequest {
                    val tokens = api.login(Credentials(login.trim(), password))
                    accept(tokens)
                    sessions.begin(tokens.accessToken)
                }
            }
        }

    suspend fun restore(): ApiResult<Unit> =
        withContext(Dispatchers.IO) {
            sessionLock.withLock {
                if (sessions.session.value.isSignedIn) return@withLock ApiResult.Success(Unit)
                val restored = apiRequest {
                    val token = vault.read() ?: return@apiRequest
                    val pair = api.refresh(RefreshBody(token))
                    accept(pair)
                    sessions.begin(pair.accessToken)
                }
                if (restored == ApiResult.Failure(ApiError.UNAUTHORIZED))
                    apiRequest { vault.clear() }
                else restored
            }
        }

    /** Only a definitive 401 can trigger rotation. Reads may then be repeated once. */
    suspend fun <T> authorized(
        session: Session,
        readOnly: Boolean,
        call: suspend () -> T,
    ): ApiResult<T> {
        if (!sessions.isCurrent(session) || !session.isSignedIn)
            return ApiResult.Failure(ApiError.UNAUTHORIZED)
        val sentToken = session.accessToken
        val first = apiRequest(call)
        if (first != ApiResult.Failure(ApiError.UNAUTHORIZED)) return first
        val refresh =
            withContext(Dispatchers.IO) {
                sessionLock.withLock {
                    if (!sessions.isCurrent(session))
                        return@withLock ApiResult.Failure(ApiError.UNAUTHORIZED)
                    if (sentToken != session.accessToken) return@withLock ApiResult.Success(Unit)
                    val result = apiRequest {
                        val token = vault.read() ?: throw IOException("Missing session")
                        val pair = api.refresh(RefreshBody(token))
                        accept(pair)
                        session.rotate(pair.accessToken)
                    }
                    if (result == ApiResult.Failure(ApiError.UNAUTHORIZED))
                        apiRequest { clear(session) }
                    result
                }
            }
        if (refresh is ApiResult.Failure) return refresh
        if (!readOnly) return ApiResult.Failure(ApiError.RETRY_ACTION)
        val retriedToken = session.accessToken
        val retried = apiRequest(call)
        if (retried == ApiResult.Failure(ApiError.UNAUTHORIZED))
            withContext(Dispatchers.IO) {
                sessionLock.withLock {
                    if (session.accessToken == retriedToken) apiRequest { clear(session) }
                }
            }
        return retried
    }

    override suspend fun load(session: Session) =
        authorized(session, true) {
            api.permissions(session).let {
                com.example.csvc_umt.core.permission.PermissionPolicy(
                    it.actions,
                    it.authorizationFingerprint,
                )
            }
        }

    suspend fun profile(session: Session) = authorized(session, true) { api.profile(session) }

    suspend fun password(session: Session, old: String, new: String): ApiResult<Unit> {
        val current = profile(session)
        if (current is ApiResult.Failure) return current
        if ("auth.password.change" !in (current as ApiResult.Success).value.allowedActions)
            return ApiResult.Failure(ApiError.FORBIDDEN)
        val result =
            authorized(session, false) { api.changePassword(session, PasswordChange(old, new)) }
        if (result is ApiResult.Success)
            return withContext(Dispatchers.IO + NonCancellable) {
                sessionLock.withLock { apiRequest { clear(session) } }
            }
        return result
    }

    private fun clear(session: Session) {
        if (!sessions.isCurrent(session)) return
        try {
            vault.clear()
        } finally {
            sessions.clear(session)
        }
    }

    suspend fun logout(session: Session) =
        withContext(Dispatchers.IO + NonCancellable) {
            sessionLock.withLock {
                if (!sessions.isCurrent(session)) return@withLock ApiResult.Success(Unit)
                val token = session.accessToken ?: return@withLock ApiResult.Success(Unit)
                val local = apiRequest { clear(session) }
                val result = apiRequest { api.logout(LogoutToken(token)) }
                if (local is ApiResult.Failure) local else result
            }
        }
}
