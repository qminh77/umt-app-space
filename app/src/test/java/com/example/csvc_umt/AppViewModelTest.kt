package com.example.csvc_umt

import com.example.csvc_umt.app.*
import com.example.csvc_umt.core.network.*
import com.example.csvc_umt.core.permission.PermissionPolicy
import com.example.csvc_umt.core.session.SessionStore
import com.example.csvc_umt.feature.account.data.PermissionRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class AppViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun absentConfigAndSignedOutDoNotFetchPrivateData() =
        runTest(dispatcher) {
            val sessions = SessionStore()
            val missing = AppViewModel(sessions, null)
            runCurrent()
            assertEquals(AccessStatus.CONFIGURATION_REQUIRED, missing.state.value.status)
            var calls = 0
            val model =
                AppViewModel(
                    sessions,
                    PermissionRepository {
                        calls++
                        ApiResult.Success(PermissionPolicy())
                    },
                )
            runCurrent()
            assertEquals(AccessStatus.SIGNED_OUT, model.state.value.status)
            assertEquals(0, calls)
        }

    @Test
    fun forbiddenClosesGrantsAndManualRetryCanRecover() =
        runTest(dispatcher) {
            val sessions = SessionStore()
            var response: ApiResult<PermissionPolicy> =
                ApiResult.Success(PermissionPolicy(listOf("resource.view")))
            val model = AppViewModel(sessions, PermissionRepository { response })
            sessions.begin("token")
            runCurrent()
            assertEquals(AccessStatus.READY, model.state.value.status)
            response = ApiResult.Failure(ApiError.FORBIDDEN)
            model.retry()
            runCurrent()
            assertEquals(AccessStatus.ERROR, model.state.value.status)
            assertFalse(model.state.value.permissions.hasAny("resource.view"))
            response = ApiResult.Success(PermissionPolicy())
            model.retry()
            runCurrent()
            assertEquals(AccessStatus.READY, model.state.value.status)
        }

    @Test
    fun unauthorizedClearsSessionWithoutRefreshLoop() =
        runTest(dispatcher) {
            val sessions = SessionStore()
            var calls = 0
            val model =
                AppViewModel(
                    sessions,
                    PermissionRepository {
                        calls++
                        ApiResult.Failure(ApiError.UNAUTHORIZED)
                    },
                )
            sessions.begin("expired")
            runCurrent()
            assertFalse(sessions.session.value.isSignedIn)
            assertEquals(AccessStatus.SIGNED_OUT, model.state.value.status)
            assertEquals(1, calls)
        }

    @Test
    fun logoutCancelsLoadingAndClearsAccess() =
        runTest(dispatcher) {
            val sessions = SessionStore()
            var cancelled = false
            val model =
                AppViewModel(
                    sessions,
                    PermissionRepository {
                        try {
                            awaitCancellation()
                        } finally {
                            cancelled = true
                        }
                    },
                )
            sessions.begin("token")
            runCurrent()
            assertEquals(AccessStatus.LOADING, model.state.value.status)
            sessions.clear()
            runCurrent()
            assertTrue(cancelled)
            assertEquals(AccessStatus.SIGNED_OUT, model.state.value.status)
        }
}
