package com.example.csvc_umt

import com.example.csvc_umt.core.network.*
import com.example.csvc_umt.core.permission.PermissionPolicy
import com.example.csvc_umt.core.session.Session
import com.example.csvc_umt.core.session.SessionStore
import com.example.csvc_umt.feature.account.data.AccountApi
import com.example.csvc_umt.feature.account.data.PermissionRepository
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import retrofit2.http.GET
import retrofit2.http.Tag

interface EmptyApi {
    @GET("empty") suspend fun empty(@Tag session: Session): Unit
}

class HttpClientTest {
    private lateinit var server: MockWebServer
    private lateinit var sessions: SessionStore
    private lateinit var repository: RemotePermissionRepository
    private lateinit var client: okhttp3.OkHttpClient

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        sessions = SessionStore()
        sessions.begin("test-token")
        client = createHttpClient(server.url("/api/v1/"), sessions)
        val api = createRetrofit(server.url("/api/v1/"), client).create(AccountApi::class.java)
        repository = RemotePermissionRepository(api)
    }

    @After
    fun tearDown() {
        client.dispatcher.cancelAll()
        client.connectionPool.evictAll()
        client.dispatcher.executorService.shutdown()
        server.shutdown()
    }

    @Test
    fun parsesDirectResponseAndSendsBearerWithinApiOnly() = runBlocking {
        server.enqueue(MockResponse().setBody("""{"actions":["resource.view"],"newField":true}"""))
        val result = repository.load(sessions.session.value) as ApiResult.Success
        assertTrue(result.value.hasAny("resource.view"))
        val request = server.takeRequest()
        assertEquals("/api/v1/auth/permissions", request.path)
        assertEquals("Bearer test-token", request.getHeader("Authorization"))
    }

    @Test
    fun mapsHttpErrorsWithoutDisplayingServerDetails() = runBlocking {
        val expected =
            mapOf(
                401 to ApiError.UNAUTHORIZED,
                403 to ApiError.FORBIDDEN,
                409 to ApiError.CONFLICT,
                429 to ApiError.RATE_LIMITED,
                500 to ApiError.SERVER,
            )
        for ((status, error) in expected) {
            server.enqueue(MockResponse().setResponseCode(status).setBody("private stack or token"))
            assertEquals(ApiResult.Failure(error), repository.load(sessions.session.value))
        }
    }

    @Test
    fun malformedOrMissingActionsFailClosed() = runBlocking {
        for (body in listOf("not-json", "{}", """{"actions":null}""")) {
            server.enqueue(MockResponse().setBody(body))
            assertEquals(
                ApiResult.Failure(ApiError.INVALID_RESPONSE),
                repository.load(sessions.session.value),
            )
        }
    }

    @Test
    fun noContentIsSupportedWithoutJsonBody() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(204))
        val api = createRetrofit(server.url("/api/v1/"), client).create(EmptyApi::class.java)
        assertEquals(ApiResult.Success(Unit), apiRequest { api.empty(sessions.session.value) })
    }

    @Test
    fun doesNotFollowRedirects() = runBlocking {
        server.enqueue(
            MockResponse().setResponseCode(302).setHeader("Location", server.url("/outside"))
        )
        assertEquals(ApiResult.Failure(ApiError.SERVER), repository.load(sessions.session.value))
        assertEquals(1, server.requestCount)
    }

    @Test
    fun blocksBearerOutsideOriginAndApiPrefix() {
        for (url in
            listOf(
                server.url("/outside"),
                server.url("/api/v10/private"),
                server.url("/api/v1/auth").newBuilder().port(server.port + 1).build(),
            )) {
            val request =
                Request.Builder().url(url).tag(Session::class.java, sessions.session.value).build()
            assertThrows(java.io.IOException::class.java) {
                client.newCall(request).execute().close()
            }
        }
        sessions.clear()
        val signedOutRequest =
            Request.Builder()
                .url(server.url("/api/v1/auth/permissions"))
                .tag(Session::class.java, sessions.session.value)
                .build()
        assertThrows(java.io.IOException::class.java) {
            client.newCall(signedOutRequest).execute().close()
        }
        assertEquals(0, server.requestCount)
    }

    @Test
    fun cancelledCoroutineCancelsHttpCall() = runBlocking {
        server.enqueue(
            MockResponse().setBody("""{"actions":[]}""").setBodyDelay(2, TimeUnit.SECONDS)
        )
        val job = async { repository.load(sessions.session.value) }
        while (server.requestCount == 0) delay(10)
        job.cancelAndJoin()
        assertTrue(job.isCancelled)
    }

    @Test
    fun responseFromPreviousSessionIsDiscarded() = runBlocking {
        server.enqueue(
            MockResponse()
                .setBody("""{"actions":["resource.view"]}""")
                .setHeadersDelay(200, TimeUnit.MILLISECONDS)
        )
        val job = async { repository.load(sessions.session.value) }
        while (server.requestCount == 0) delay(10)
        sessions.begin("new-token")
        assertEquals(ApiResult.Failure(ApiError.NETWORK), job.await())
    }
}

private class RemotePermissionRepository(private val api: AccountApi) : PermissionRepository {
    override suspend fun load(session: Session): ApiResult<PermissionPolicy> {
        return apiRequest { PermissionPolicy(api.permissions(session).actions) }
    }
}
