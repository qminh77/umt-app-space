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
