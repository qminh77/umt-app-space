package com.example.csvc_umt

import com.example.csvc_umt.core.network.*
import com.example.csvc_umt.core.permission.PermissionPolicy
import com.example.csvc_umt.core.session.*
import com.example.csvc_umt.feature.account.data.*
import com.example.csvc_umt.feature.requests.RequestsViewModel
import com.example.csvc_umt.feature.requests.chronological
import com.example.csvc_umt.feature.requests.canCancelBooking
import com.example.csvc_umt.feature.requests.data.*
import com.example.csvc_umt.feature.reservation.*
import com.example.csvc_umt.feature.reservation.data.*
import com.example.csvc_umt.feature.rooms.data.*
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.*
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.*

class BookingContractTest {
    private val server = MockWebServer()
    private val sessions = SessionStore()
    private val vault =
        object : RefreshTokenStore {
            var value: String? = "refresh-test"

            override fun read() = value

            override fun write(value: String) {
                this.value = value
            }

            override fun clear() {
                value = null
            }
        }
    private lateinit var account: AccountRepository
    private lateinit var bookings: BookingRepository
    private lateinit var rooms: RoomsRepository
    private val row =
        Booking("b", 7, "SUBMITTED", "self", "room", "2026-11-18T00:00:00Z", "2026-11-18T01:00:00Z")
    private val session
        get() = sessions.session.value

    @Before
    fun setup() {
        server.start()
        sessions.begin("access-test")
        val url = server.url("/api/v1/")
        val retrofit = createRetrofit(url, createHttpClient(url, sessions))
        account = AccountRepository(retrofit.create(AccountApi::class.java), sessions, vault)
        bookings = BookingRepository(retrofit.create(BookingApi::class.java), account)
        rooms = RoomsRepository(retrofit.create(RoomsApi::class.java), account)
    }

    @After
    fun close() {
        server.shutdown()
    }

    private fun reply(body: String, code: Int = 200) {
        server.enqueue(MockResponse().setResponseCode(code).setBody(body))
    }

    @Test
    fun cancellationRequiresPermissionScopeAndCancellableStatus() {
        val other = row.copy(requesterId = "other", status = "APPROVED", roomOpenedAt = row.startAt)
        val grants = PermissionPolicy(listOf("booking.cancel"))
        fun allowed(record: Booking, policy: PermissionPolicy = grants) =
            canCancelBooking(policy, record, "self")
        Assert.assertTrue(allowed(other.copy(canCancel = true)))
        Assert.assertFalse(allowed(other.copy(canCancel = null)))
        Assert.assertTrue(allowed(other.copy(requesterId = "self", canCancel = null)))
        Assert.assertFalse(allowed(other.copy(canCancel = false)))
        Assert.assertFalse(allowed(other.copy(requesterId = "self", canCancel = false)))
        Assert.assertFalse(allowed(other.copy(canCancel = true), PermissionPolicy(listOf("booking.approve"))))
        for (status in listOf("REJECTED", "CANCELLED", "COMPLETED", "UNKNOWN")) {
            Assert.assertFalse(allowed(other.copy(status = status, canCancel = true)))
        }
    }

    @Test
    fun timelineOrdersByInstantAndKeepsSeparateApprovalsWithinOneMinute() {
        val events = listOf(
            TimelineItem("4", "booking.openRoom", createdAt = "2026-12-16T14:39:45Z"),
            TimelineItem("3", "booking.approve", createdAt = "2026-12-16T21:39:30+07:00"),
            TimelineItem("2", "booking.approve", createdAt = "2026-12-16T14:39:05Z"),
            TimelineItem("1", "booking.create", createdAt = "2026-12-16T14:38:00Z"),
        )
        Assert.assertEquals(listOf("1", "2", "3", "4"), events.chronological().map { it.id })
    }

    @Test
    fun decisionRequiresAssignedTaskAndCurrentRecordVersion() = runBlocking {
        reply("[]")
        Assert.assertEquals(
            ApiResult.Failure(ApiError.FORBIDDEN),
            bookings.decide(session, row, "APPROVE", ""),
        )
        Assert.assertEquals(1, server.requestCount)
        Assert.assertEquals("/api/v1/bookings/b/decision-tasks", server.takeRequest().path)
        reply("""[{"taskId":"task-1","stepName":"Review","override":true}]""")
        Assert.assertEquals(
            ApiResult.Failure(ApiError.INVALID_REQUEST),
            bookings.decide(session, row, "APPROVE", ""),
        )
        reply("""[{"taskId":"task-1","stepName":"Review"}]""")
        reply("{}", 409)
        Assert.assertEquals(
            ApiResult.Failure(ApiError.CONFLICT),
            bookings.decide(session, row, "REJECT", "Overlap"),
        )
        repeat(2) { server.takeRequest() }
        val write = server.takeRequest()
        Assert.assertEquals("POST", write.method)
        Assert.assertEquals("/api/v1/bookings/b/decision", write.path)
        Assert.assertEquals(
            """{"version":7,"action":"REJECT","comment":"Overlap"}""",
            write.body.readUtf8(),
        )
        Assert.assertEquals(4, server.requestCount)
    }

    @Test
    fun staleWriteRotatesWithoutReplayingAndRejectedRefreshExpiresSession() = runBlocking {
        reply("{}", 401)
        reply("""{"accessToken":"rotated-access","refreshToken":"rotated-refresh"}""")
        Assert.assertEquals(
            ApiResult.Failure(ApiError.RETRY_ACTION),
            bookings.cancel(session, row, "Changed time"),
        )
        Assert.assertEquals("rotated-refresh", vault.read())
        Assert.assertEquals(2, server.requestCount)
        Assert.assertEquals("/api/v1/bookings/b/cancel", server.takeRequest().path)
        val refresh = server.takeRequest()
        Assert.assertEquals("/api/v1/auth/mobile/refresh", refresh.path)
        Assert.assertNull(refresh.getHeader("Authorization"))
        reply("{}", 401)
        reply("{}", 401)
        Assert.assertEquals(
            ApiResult.Failure(ApiError.UNAUTHORIZED),
            bookings.detail(session, row.id),
        )
        Assert.assertFalse(session.isSignedIn)
        Assert.assertNull(vault.read())
    }

    @Test
    fun homeAndQueueUseDistinctScopedQueries() = runBlocking {
        val page = """{"items":[],"totalPages":1,"page":1}"""
        reply(page)
        bookings.list(session, "self", false, "", 1, day = LocalDate.of(2026, 11, 18))
        val mine = server.takeRequest().requestUrl!!
        Assert.assertEquals("self", mine.queryParameter("requesterId"))
        Assert.assertEquals("2026-11-17T17:00:00Z", mine.queryParameter("from"))
        Assert.assertEquals("2026-11-18T17:00:00Z", mine.queryParameter("to"))
        reply(page)
        bookings.list(session, "self", true, "", 1)
        val approval = server.takeRequest().requestUrl!!
        Assert.assertEquals("SUBMITTED", approval.queryParameter("status"))
        Assert.assertNull(approval.queryParameter("requesterId"))
        Assert.assertNull(approval.queryParameter("attention"))
        reply(page)
        bookings.list(session, "self", true, "", 1, attention = true)
        Assert.assertEquals("true", server.takeRequest().requestUrl!!.queryParameter("attention"))
    }

    @Test
    fun handledListOmitsRequesterAndFiltersByDecisionStatus() = runBlocking {
        val page = """{"items":[],"totalPages":1,"page":1}"""
        for (status in listOf(null, "COMPLETED", "REJECTED")) {
            reply(page)
            bookings.list(
                session,
                "self",
                false,
                "",
                1,
                status,
                attention = true,
                period = BookingPeriod.UPCOMING,
                handled = true,
            )
            val url = server.takeRequest().requestUrl!!
            Assert.assertEquals(listOf(status ?: "APPROVED"), url.queryParameterValues("status"))
            for (name in listOf("requesterId", "attention", "from"))
                Assert.assertNull(url.queryParameter(name))
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun handledTabRequiresApprovalAndDisablesSelection() = runBlocking {
        val page = apiJson.encodeToString(BookingPage(listOf(row.copy(status = "APPROVED")), 1, 1))
        Dispatchers.setMain(UnconfinedTestDispatcher())
        try {
            for (approver in listOf(false, true)) {
                reply(page)
                val grants = listOf("booking.view", "booking.cancel")
                val model =
                    RequestsViewModel(
                        bookings,
                        session,
                        "self",
                        PermissionPolicy(if (approver) grants + "booking.approve" else grants),
                    )
                withTimeout(5_000) { model.state.first { !it.loading } }
                if (approver) reply(page)
                model.list(status = "APPROVED", handled = true)
                Assert.assertEquals(approver, model.state.value.handled)
                if (approver) {
                    val state = withTimeout(5_000) { model.state.first { !it.loading } }
                    model.select(state.items.single())
                    Assert.assertTrue(model.state.value.selected.isEmpty())
                }
            }
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun availabilityAndAlternativeRoomsUseTheBookingCalendarContract() = runBlocking {
        val range = TimeRange(row.startAt, row.endAt)
        reply("""{"resources":[{"id":"available","isAvailable":true}],"totalPages":2}""")
        val result =
            rooms.rooms(session, RoomFilter("lab", "building", "kind", range, 20), 2)
        Assert.assertEquals(true, (result as ApiResult.Success).value.items.single().isAvailable)
        val url = server.takeRequest().requestUrl!!
        Assert.assertEquals("/api/v1/calendar/availability", url.encodedPath)
        Assert.assertEquals("kind", url.queryParameter("resourceTypeId"))
        Assert.assertEquals("20", url.queryParameter("participants"))
        Assert.assertEquals("2", url.queryParameter("page"))
        reply("""{"available":false,"hasConflict":true,"conflicts":[{"code":"RESOURCE_CLOSED"}]}""")
        val conflict = (rooms.check(session, "room", range) as ApiResult.Success).value
        Assert.assertTrue(conflict.hasConflict)
        Assert.assertEquals(ConflictReason("RESOURCE_CLOSED"), conflict.conflicts.single())
        Assert.assertEquals("/api/v1/calendar/conflicts/check", server.takeRequest().path)
        reply("""{"alternativeRooms":[{"id":"alternative"}]}""")
        Assert.assertEquals(
            "alternative",
            (rooms.alternatives(session, "room", range) as ApiResult.Success)
                .value
                .alternativeRooms
                .single()
                .id,
        )
        Assert.assertEquals("/api/v1/calendar/alternatives", server.takeRequest().path)
    }

    @Test
    fun equipmentSearchFindsLaptopAssignedToRoomOnLaterPage() = runBlocking {
        reply("""{"resources":[{"id":"without-laptop"},{"id":"restricted"}],"totalPages":2}""")
        reply("""[{"id":"a","title":"Projector"}]""")
        reply("{}", 403)
        reply("""{"resources":[{"id":"with-laptop"}],"totalPages":2}""")
        reply("""[{"id":"b","title":"Laptop Dell","quantity":1}]""")

        val filter =
            RoomFilter(type = "kind", slot = TimeRange(row.startAt, row.endAt), equipment = " laptop ")
        val result = (rooms.rooms(session, filter, 1) as ApiResult.Success).value
        Assert.assertEquals(listOf("with-laptop"), result.items.map(Room::id))
        Assert.assertEquals(1, result.totalPages)
        val query = server.takeRequest().requestUrl!!
        Assert.assertEquals("kind", query.queryParameter("resourceTypeId"))
        Assert.assertNull(query.queryParameter("featureKeyword"))
        Assert.assertEquals("/api/v1/resources/without-laptop/assets", server.takeRequest().path)
        Assert.assertEquals("/api/v1/resources/restricted/assets", server.takeRequest().path)
        Assert.assertEquals("2", server.takeRequest().requestUrl!!.queryParameter("page"))
        Assert.assertEquals("/api/v1/resources/with-laptop/assets", server.takeRequest().path)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun bulkApprovalKeepsSuccessAndVersionConflictSeparate() = runBlocking {
        val first = row.copy(id = "a", code = "FIRST")
        val second = row.copy(id = "b", code = "SECOND", version = 11)
        val page = apiJson.encodeToString(BookingPage(listOf(first, second), 1, 1))
        Dispatchers.setMain(UnconfinedTestDispatcher())
        try {
            reply(page)
            val model =
                RequestsViewModel(
                    bookings,
                    session,
                    "reviewer",
                    PermissionPolicy(
                        listOf("booking.view", "booking.approve", "booking.center.view")
                    ),
                )
            withTimeout(5_000) { model.state.first { !it.loading } }
            reply(page)
            model.list(queue = true)
            val queue = withTimeout(5_000) { model.state.first { it.queue && !it.loading } }
            for (booking in queue.items) model.select(booking)
            val task = """[{"taskId":"step","stepName":"Review"}]"""
            reply(task)
            reply("{}")
            reply(task)
            reply("{}", 409)
            reply(page)
            model.applyDecision("APPROVE", "Reviewed")
            val completed =
                withTimeout(5_000) { model.state.first { !it.loading && it.results.size == 2 } }
            Assert.assertEquals(ApiResult.Success(Unit), completed.results["FIRST"])
            Assert.assertEquals(ApiResult.Failure(ApiError.CONFLICT), completed.results["SECOND"])
            Assert.assertTrue(completed.selected.isEmpty())
            val commands =
                (1..7)
                    .map { server.takeRequest(1, java.util.concurrent.TimeUnit.SECONDS)!! }
                    .filter { it.method == "POST" }
            Assert.assertEquals(
                listOf("/api/v1/bookings/a/decision", "/api/v1/bookings/b/decision"),
                commands.map { it.path },
            )
            Assert.assertEquals(
                listOf(7, 11),
                commands.map {
                    Json.parseToJsonElement(it.body.readUtf8())
                        .jsonObject
                        .getValue("version")
                        .jsonPrimitive
                        .int
                },
            )
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun calendarFiltersAndRoomClosureReadUseScopedEndpoints() = runBlocking {
        val range = TimeRange(row.startAt, row.endAt)
        reply("""{"items":[],"nextCursor":null}""")
        rooms.events(
            session,
            range,
            null,
            null,
            CalendarFilter(locationId = "campus", typeId = "meeting", status = "ACTIVE"),
        )
        val query = server.takeRequest().requestUrl!!
        Assert.assertEquals("/api/v1/calendar-events", query.encodedPath)
        Assert.assertEquals("campus", query.queryParameter("locationId"))
        Assert.assertEquals("meeting", query.queryParameter("typeId"))
        Assert.assertEquals("ACTIVE", query.queryParameter("status"))
        reply(
            """{"items":[{"id":"closure","startsAt":"2026-11-18T00:00:00Z","endsAt":"2026-11-18T01:00:00Z","status":"ACTIVE","reason":"Maintenance"}],"totalPages":2}"""
        )
        val closures = rooms.closures(session, "room", 2) as ApiResult.Success
        Assert.assertEquals("Maintenance", closures.value.items.single().reason)
        val closureQuery = server.takeRequest().requestUrl!!
        Assert.assertEquals("/api/v1/resources/room/closures", closureQuery.encodedPath)
        Assert.assertEquals("2", closureQuery.queryParameter("page"))
        Assert.assertNotNull(closureQuery.queryParameter("fromAt"))
    }

    @Test
    fun formSubmissionPreservesNumericTypesAndExcludesServerOnlyAnswers() {
        val fields =
            listOf(
                FormField("count", "NUMBER", "Count", required = true, min = 1.0, max = 8.0),
                FormField("secret", "TEXT", "Secret", readOnly = true),
            )
        val input = buildJsonObject {
            put("count", "3.5")
            put("secret", "masked")
        }
        Assert.assertTrue(validFields(fields, input))
        Assert.assertEquals("""{"count":3.5}""", editableValues(fields, input).toString())
        Assert.assertFalse(validFields(fields, buildJsonObject { put("count", "9") }))
    }

    private val artifact = DocumentRecord("f413cb76-b766-40f2-9c68-b5639ef2c422", "BOOKING_MINUTES")
    private val record = BookingMinutes("b", PublicationStatus.READY, artifact)

    @Test
    fun pendingOrUnavailableMinutesDoNotFetchAnOlderRecord() = runBlocking {
        for (status in PublicationStatus.entries.filterNot { it == PublicationStatus.READY }) {
            reply("""{"status":"$status","artifactId":null}""")
            Assert.assertEquals(ApiResult.Success(BookingMinutes("b", status)),
                bookings.minutes(session, row.copy(status = "APPROVED")))
            Assert.assertEquals("/api/v1/documents/business/BOOKING/b/publication", server.takeRequest().path)
        }
    }

    @Test
    fun approvedBookingWithUnreadySourceDoesNotQueryFiles() = runBlocking {
        reply("""{"message":"Hồ sơ nguồn chưa sẵn sàng để lập biên bản"}""", 404)
        Assert.assertEquals(ApiResult.Success(BookingMinutes("b", PublicationStatus.SOURCE_NOT_READY)),
            bookings.minutes(session, row.copy(status = "APPROVED")))
        Assert.assertEquals(1, server.requestCount)
    }

    @Test
    fun fallbackUsesScopedRecordOnlyWhenPublicationIsMissing() = runBlocking {
        val approved = row.copy(status = "APPROVED")
        reply("{}", 403)
        Assert.assertEquals(ApiResult.Failure(ApiError.FORBIDDEN), bookings.minutes(session, approved))
        Assert.assertEquals(1, server.requestCount)
        reply("{}", 404)
        reply(Json.encodeToString(BookingRecords(listOf(artifact))))
        Assert.assertEquals(ApiResult.Success(record), bookings.minutes(session, approved))
        reply("{}", 404)
        reply("{}", 404)
        Assert.assertEquals(ApiResult.Failure(ApiError.NOT_FOUND), bookings.minutes(session, approved))
    }

    @Test
    fun mismatchedRevisionAndDeniedRecordCannotOpenPdf() = runBlocking {
        val approved = row.copy(status = "APPROVED")
        val ready = """{"status":"READY","artifactId":"${artifact.artifactId}"}"""
        reply(ready)
        reply("""{"records":[{"artifactId":"old","documentType":"BOOKING_MINUTES"}]}""")
        Assert.assertEquals(ApiResult.Failure(ApiError.INVALID_RESPONSE), bookings.minutes(session, approved))
        reply(ready)
        reply("{}", 403)
        Assert.assertEquals(ApiResult.Failure(ApiError.FORBIDDEN), bookings.minutes(session, approved))
        Assert.assertEquals(4, server.requestCount)
    }

    @Test
    fun minutesRespectBookingAndDocumentScope() = runBlocking {
        val approved = row.copy(status = "APPROVED")
        val denied = ApiResult.Failure(ApiError.FORBIDDEN)
        Assert.assertEquals(denied, bookings.minutes(session, row))
        for (other in listOf(
            record.copy(bookingId = "another"),
            record.copy(record = artifact.copy(documentType = "OTHER")),
            record.copy(record = artifact.copy(artifactId = "../other")),
            record.copy(status = PublicationStatus.PROCESSING),
            record.copy(status = PublicationStatus.REVOKED),
            record.copy(status = PublicationStatus.FAILED),
            record.copy(record = null),
        )) {
            Assert.assertEquals(denied, bookings.minutesFile(session, approved, other))
        }
        Assert.assertEquals(0, server.requestCount)
        reply("""{"status":"READY","artifactId":"${artifact.artifactId}"}""")
        reply(Json.encodeToString(BookingRecords(listOf(artifact.copy(documentType = "OTHER"), artifact))))
        Assert.assertEquals(ApiResult.Success(record), bookings.minutes(session, approved))
        for (endpoint in listOf("publication", "record")) {
            val request = server.takeRequest()
            Assert.assertEquals("/api/v1/documents/business/BOOKING/b/$endpoint", request.path)
            Assert.assertEquals("Bearer access-test", request.getHeader("Authorization"))
        }
        reply("{}", 403)
        Assert.assertEquals(denied, bookings.minutesFile(session, approved, record))
        val file = server.takeRequest()
        Assert.assertEquals("/api/v1/documents/artifacts/${artifact.artifactId}/file", file.path)
        Assert.assertEquals("application/pdf", file.getHeader("Accept"))
        Assert.assertEquals("Bearer access-test", file.getHeader("Authorization"))
    }

    @Test
    fun completedBookingRequiresValidPdfResponse() = runBlocking {
        val completed = row.copy(status = "COMPLETED")
        server.enqueue(MockResponse().setHeader("Content-Type", "application/pdf").setBody("invalid"))
        Assert.assertEquals(
            ApiResult.Failure(ApiError.INVALID_RESPONSE),
            bookings.minutesFile(session, completed, record),
        )
        val pdf = "%PDF-1.7"
        server.enqueue(MockResponse().setHeader("Content-Type", "application/pdf").setBody(pdf))
        val result = bookings.minutesFile(session, completed, record) as ApiResult.Success
        Assert.assertArrayEquals(pdf.toByteArray(), result.value)
    }

    private val operator = PermissionPolicy(listOf("booking.view", "booking.openRoom"))
    private val approvedSlot = row.copy(
        status = "APPROVED", workflowState = "APPROVED", assetLoanSummary = LoanSummary(0, 0),
        allowedActions = listOf("OPEN_ROOM"), operationPolicy = OpeningPolicy(12),
    )
    private val time = java.time.Instant.parse("2026-11-17T23:48:00Z")
    private val operations get() = OpeningRepository(
        createRetrofit(server.url("/api/v1/"), createHttpClient(server.url("/api/v1/"), sessions))
            .create(BookingApi::class.java), account,
    ) { time }

    @Test
    fun openingUsesLinkedApprovalAndExactPolicyBoundaries() {
        val slot = requireNotNull(approvedSlot.opening(OpeningPolicy(60)))
        Assert.assertFalse(slot.active(time.minusMillis(1)))
        Assert.assertTrue(slot.active(time))
        Assert.assertTrue(slot.active(slot.until))
        Assert.assertFalse(slot.active(slot.until.plusMillis(1)))
        for (blocked in listOf(
            approvedSlot.copy(status = "SUBMITTED"), approvedSlot.copy(workflowState = null),
            approvedSlot.copy(workflowState = "RUNNING"), approvedSlot.copy(roomOpenedAt = "now"),
            approvedSlot.copy(roomClosedAt = "now"), approvedSlot.copy(startAt = "invalid"),
            approvedSlot.copy(operationPolicy = null), approvedSlot.copy(assetLoanSummary = LoanSummary(1, 0)),
        )) Assert.assertNull(blocked.opening(null))
    }

    @Test
    fun candidatePermissionDoesNotGrantRoomScope() = runBlocking {
        val api = operations
        val denied = ApiResult.Failure(ApiError.FORBIDDEN)
        Assert.assertEquals(denied, api.available(session, PermissionPolicy(listOf("booking.view", "booking.approve"))))
        Assert.assertEquals(denied, api.available(session, PermissionPolicy(listOf("booking.openRoom"))))
        Assert.assertEquals(0, server.requestCount)
        val page = BookingPage(listOf(approvedSlot), 1, 1)
        reply(Json.encodeToString(page))
        reply(Json.encodeToString(page))
        reply(Json.encodeToString(approvedSlot.copy(allowedActions = listOf("CLOSE_ROOM"))))
        Assert.assertEquals(ApiResult.Success(OpeningQueue(emptyList(), null)), api.available(session, operator))
        val query = requireNotNull(server.takeRequest().requestUrl)
        Assert.assertEquals("-420", query.queryParameter("timezoneOffsetMinutes"))
        Assert.assertEquals("2026-11-18", query.queryParameter("date"))
        Assert.assertNull(query.queryParameter("requesterId"))
        Assert.assertEquals("true", query.queryParameter("operationPending"))
        Assert.assertEquals(3, server.requestCount)
    }

    @Test
    fun missingRowPolicyUsesWebFallbackAndSchedulesOpeningWithoutDetailAccess() = runBlocking {
        val page = BookingPage(listOf(approvedSlot.copy(operationPolicy = null)), 1, 1)
        reply(Json.encodeToString(page))
        reply(Json.encodeToString(BookingPage(emptyList(), 1, 1)))
        reply("""{"roomOpenWindowMinutes":5}""")
        Assert.assertEquals(ApiResult.Success(OpeningQueue(emptyList(), time.plusSeconds(420))),
            operations.available(session, operator))
        repeat(2) { server.takeRequest() }
        Assert.assertEquals("/api/v1/bookings/operations-policy", server.takeRequest().path)
    }

    @Test
    fun handoverBlocksPendingLoansAndRevalidatesBeforePosting() = runBlocking {
        val api = operations
        val b = approvedSlot.copy(assetLoanSummary = LoanSummary(0, 1))
        val slot = requireNotNull(b.opening(null))
        val line = HandoverItem("83c74554-349f-4be1-b390-484d099086c5", "RESERVED", "Projector", "P1", 1)
        val lines = Json.encodeToString(listOf(OpeningLoan("APPROVED", listOf(line))))
        reply(Json.encodeToString(b))
        reply("""[{"status":"REQUESTED","items":[]}]""")
        Assert.assertEquals(ApiResult.Failure(ApiError.CONFLICT), api.prepare(session, slot, operator))
        reply(Json.encodeToString(b))
        reply(lines)
        val review = (api.prepare(session, slot, operator) as ApiResult.Success).value
        Assert.assertEquals(ApiResult.Failure(ApiError.INVALID_REQUEST), api.confirm(session, review, emptySet(), ""))
        Assert.assertEquals(4, server.requestCount)
        reply("""{"actions":["booking.view"]}""")
        Assert.assertEquals(ApiResult.Failure(ApiError.FORBIDDEN), api.confirm(session, review, setOf(line.id), ""))
        val permissions = """{"actions":["booking.view","booking.openRoom"]}"""
        reply(permissions)
        reply(Json.encodeToString(b.copy(version = 9)))
        Assert.assertEquals(ApiResult.Failure(ApiError.CONFLICT), api.confirm(session, review, setOf(line.id), ""))
        reply(permissions)
        reply(Json.encodeToString(b))
        reply(lines)
        reply("{}", 409)
        Assert.assertEquals(ApiResult.Failure(ApiError.CONFLICT), api.confirm(session, review, setOf(line.id), " ok "))
        repeat(10) { Assert.assertEquals("GET", server.takeRequest().method) }
        val post = server.takeRequest()
        Assert.assertEquals("/api/v1/bookings/b/operation", post.path)
        Assert.assertEquals("POST", post.method)
        Assert.assertEquals(Json.parseToJsonElement(
            """{"action":"OPEN_ROOM","version":7,"note":"ok","handedOverLoanLineIds":["${line.id}"]}"""
        ), Json.parseToJsonElement(post.body.readUtf8()))
    }
}
