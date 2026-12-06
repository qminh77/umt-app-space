package com.example.csvc_umt

import com.example.csvc_umt.core.network.*
import com.example.csvc_umt.core.session.*
import com.example.csvc_umt.feature.account.data.*
import com.example.csvc_umt.feature.changes.data.*
import com.example.csvc_umt.feature.requests.data.*
import com.example.csvc_umt.feature.reservation.data.*
import com.example.csvc_umt.feature.rooms.data.*
import java.io.File
import java.util.UUID
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Runs only against an explicitly supplied, disposable SRC-CSVC requester fixture on loopback. */
class LocalBookingServerTest {
    @Test
    fun requesterLoginAvailabilityCreateReplayAndVersionedCancellation() {
        val path = System.getenv("CSVC_LOCAL_BOOKING_FIXTURE")
        assumeTrue(!path.isNullOrBlank())
        val fixture = Json.parseToJsonElement(File(requireNotNull(path)).readText()).jsonObject
        fun field(key: String) = fixture.getValue(key).jsonPrimitive.content
        val base = (field("url").trimEnd('/') + "/api/v1/").toHttpUrl()
        require(base.host == "127.0.0.1" && base.username.isEmpty() && base.password.isEmpty())
        val sessions = SessionStore()
        val client = createHttpClient(base, sessions)
        val retrofit = createRetrofit(base, client)
        val vault =
            object : RefreshTokenStore {
                private var token: String? = null

                override fun read() = token

                override fun write(value: String) {
                    token = value
                }

                override fun clear() {
                    token = null
                }
            }
        val account = AccountRepository(retrofit.create(AccountApi::class.java), sessions, vault)
        val reservations = retrofit.create(ReservationApi::class.java)
        val rooms = RoomsRepository(retrofit.create(RoomsApi::class.java), account)
        val bookings = BookingRepository(retrofit.create(BookingApi::class.java), account)
        try {
            runBlocking {
                assertEquals(
                    ApiResult.Success(Unit),
                    account.login(field("login"), field("password")),
                )
                val session = sessions.session.value
                try {
                    val me = (account.profile(session) as ApiResult.Success).value
                    val grants = (account.load(session) as ApiResult.Success).value
                    assertTrue(grants.hasAll("booking.create", "booking.view", "booking.cancel"))
                    val range = TimeRange(field("startAt"), field("endAt"))
                    val id = field("room")
                    val found =
                        rooms.rooms(session, RoomFilter(slot = range, participants = 6), 1)
                            as ApiResult.Success
                    assertTrue(found.value.items.any { it.id == id && it.isAvailable == true })
                    assertFalse(
                        (rooms.check(session, id, range) as ApiResult.Success).value.hasConflict
                    )
                    val purpose =
                        reservations.purposes(session).first {
                            "WEB" in it.settings.allowedChannels && !it.settings.requireOrg
                        }
                    val policy = buildJsonObject {
                        put("purposeKey", purpose.key)
                        put("startAt", range.startAt)
                        put("endAt", range.endAt)
                        put("participants", 6)
                    }
                    assertNull(reservations.policy(session, policy).violation)
                    val body =
                        JsonObject(
                            (policy - "purposeKey") +
                                buildJsonObject {
                                    put("bookingPurposeKey", purpose.key)
                                    put("resourceId", id)
                                    put("locale", "vi-VN")
                                    put("purpose", "Kiểm thử đặt phòng Android")
                                }
                        )
                    val key = UUID.randomUUID().toString()
                    val receipt = reservations.create(session, key, body)
                    assertEquals(receipt.id, reservations.create(session, key, body).id)
                    val record = (bookings.detail(session, receipt.id) as ApiResult.Success).value
                    assertEquals("SUBMITTED", record.status)
                    assertEquals(me.id, record.requesterId)
                    assertTrue(
                        (bookings.list(session, me.id, false, "", 1) as ApiResult.Success)
                            .value
                            .items
                            .any { it.id == record.id }
                    )
                    assertTrue(bookings.timeline(session, record.id) is ApiResult.Success)
                    assertEquals(
                        ApiResult.Failure(ApiError.FORBIDDEN),
                        bookings.decide(session, record, "APPROVE", ""),
                    )
                    assertEquals(
                        ApiResult.Failure(ApiError.CONFLICT),
                        bookings.cancel(
                            session,
                            record.copy(version = record.version + 1),
                            "Kiểm thử phiên bản",
                        ),
                    )
                    assertEquals(
                        ApiResult.Success(Unit),
                        bookings.cancel(session, record, "Kết thúc kiểm thử"),
                    )
                    assertEquals(
                        "CANCELLED",
                        (bookings.detail(session, record.id) as ApiResult.Success).value.status,
                    )
                    if (
                        purpose.settings.allowRecurrence &&
                            purpose.settings.maxRecurrenceOccurrences >= 2
                    ) {
                        val marker = "Android recurrence " + UUID.randomUUID().toString()
                        val repeating =
                            JsonObject(
                                body +
                                    ("purpose" to JsonPrimitive(marker)) +
                                    ("recurrence" to
                                        buildJsonObject {
                                            put("frequency", "DAILY")
                                            put("interval", 1)
                                            put("count", 2)
                                        })
                            )
                        val series =
                            reservations.create(session, UUID.randomUUID().toString(), repeating)
                        assertEquals(2, series.occurrenceCount)
                        val mine =
                            (bookings.list(session, me.id, false, marker, 1, status = "SUBMITTED")
                                    as ApiResult.Success)
                                .value
                                .items
                        val occurrences =
                            mine.filter {
                                it.purpose == marker &&
                                    it.requesterId == me.id &&
                                    it.resourceId == id
                            }
                        assertTrue(occurrences.any { it.id == series.id })
                        assertEquals(2, occurrences.size)
                        for (item in occurrences) assertEquals(
                            ApiResult.Success(Unit),
                            bookings.cancel(session, item, "Kết thúc kiểm thử lịch lặp"),
                        )
                    }
                    if ("reviewLogin" in fixture) {
                        reviewAndAmend(
                            fixture,
                            base,
                            session,
                            account,
                            reservations,
                            retrofit,
                            bookings,
                            body,
                        )
                    }
                } finally {
                    account.logout(session)
                }
                assertFalse(sessions.session.value.isSignedIn)
            }
        } finally {
            client.connectionPool.evictAll()
            client.dispatcher.executorService.shutdown()
        }
    }

    private suspend fun reviewAndAmend(
        fixture: JsonObject,
        base: okhttp3.HttpUrl,
        owner: Session,
        ownerAccount: AccountRepository,
        reservations: ReservationApi,
        ownerRetrofit: retrofit2.Retrofit,
        bookings: BookingRepository,
        body: JsonObject,
    ) {
        val sessions = SessionStore()
        val client = createHttpClient(base, sessions)
        val retrofit = createRetrofit(base, client)
        val vault =
            object : RefreshTokenStore {
                private var value: String? = null

                override fun read() = value

                override fun write(value: String) {
                    this.value = value
                }

                override fun clear() {
                    value = null
                }
            }
        val reviewer = AccountRepository(retrofit.create(AccountApi::class.java), sessions, vault)
        val ownerChanges =
            ChangeRepository(ownerRetrofit.create(ChangeApi::class.java), ownerAccount)
        val reviews = BookingRepository(retrofit.create(BookingApi::class.java), reviewer)
        val changes = ChangeRepository(retrofit.create(ChangeApi::class.java), reviewer)
        val created = reservations.create(owner, UUID.randomUUID().toString(), body)
        try {
            assertEquals(
                ApiResult.Success(Unit),
                reviewer.login(
                    fixture.getValue("reviewLogin").jsonPrimitive.content,
                    fixture.getValue("reviewPassword").jsonPrimitive.content,
                ),
            )
            val approver = sessions.session.value
            val calendar = RoomsRepository(retrofit.create(RoomsApi::class.java), reviewer)
            val room = body.getValue("resourceId").jsonPrimitive.content
            assertTrue(calendar.eventTypes(approver) is ApiResult.Success)
            assertTrue(calendar.closures(approver, room, 1) is ApiResult.Success)
            suspend fun detail() = (bookings.detail(owner, created.id) as ApiResult.Success).value
            assertEquals(
                ApiResult.Success(Unit),
                reviews.decide(approver, detail(), "REQUEST_CHANGES", "Bổ sung nội dung"),
            )
            val returned = detail()
            assertEquals("CHANGES_REQUESTED", returned.status)
            val pinned = reservations.purposeFor(owner, created.id)
            assertEquals(body.getValue("bookingPurposeKey").jsonPrimitive.content, pinned.key)
            val version =
                reservations.update(
                    owner,
                    created.id,
                    buildJsonObject {
                        put("version", returned.version)
                        put("purpose", "Nội dung đã bổ sung")
                    },
                )
            reservations.submit(owner, created.id, version)
            var approved = detail()
            val processed = mutableSetOf<String>()
            while (approved.status == "SUBMITTED") {
                val tasks = (reviews.tasks(approver, approved.id) as ApiResult.Success).value
                assertTrue(
                    "Expected another assigned approval step",
                    tasks.any { processed.add(it.taskId) },
                )
                assertEquals(
                    ApiResult.Success(Unit),
                    reviews.decide(approver, approved, "APPROVE", "Đủ thông tin"),
                )
                approved = detail()
            }
            assertEquals("APPROVED", approved.status)
            assertTrue(ownerChanges.options(owner, created.id, "") is ApiResult.Success)
            val amendment = buildJsonObject {
                put("reason", "Điều chỉnh số người")
                put("participants", 7)
                put("expectedBookingVersion", approved.version)
                put("idempotencyKey", UUID.randomUUID().toString())
            }
            assertEquals(
                ApiResult.Success(Unit),
                ownerChanges.send(owner, created.id, amendment, null),
            )
            var request = (ownerChanges.list(owner, created.id) as ApiResult.Success).value.single()
            val changeSteps = mutableSetOf<String>()
            while (request.status in setOf("SUBMITTED", "RUNNING")) {
                val context =
                    (changes.context(approver, created.id, request) as ApiResult.Success).value
                val task = context.decisionTasks.first()
                assertTrue(changeSteps.add(task.taskId))
                assertTrue(context.workflow?.tasks.orEmpty().any { it.taskId == task.taskId })
                assertEquals(
                    ApiResult.Success(Unit),
                    changes.decide(
                        approver,
                        request,
                        buildJsonObject {
                            put("version", request.version)
                            put("action", "APPROVE")
                            put("workflowTaskId", task.taskId)
                            put("comment", "Đồng ý thay đổi")
                            put("idempotencyKey", UUID.randomUUID().toString())
                        },
                    ),
                )
                request = (ownerChanges.list(owner, created.id) as ApiResult.Success).value.single()
            }
            assertEquals("APPROVED", request.status)
            assertEquals(7, detail().participants)
            val emergency = buildJsonObject {
                put("operation", "EMERGENCY_CANCEL")
                put("expectedBookingVersion", detail().version)
                put("reason", "Đề nghị hủy khẩn cấp kiểm thử")
                put("idempotencyKey", UUID.randomUUID().toString())
            }
            assertEquals(
                ApiResult.Success(Unit),
                ownerChanges.send(owner, created.id, emergency, null),
            )
            var intervention =
                (ownerChanges.list(owner, created.id) as ApiResult.Success).value.single {
                    it.operation == "EMERGENCY_CANCEL"
                }
            val interventionSteps = mutableSetOf<String>()
            while (intervention.status in setOf("SUBMITTED", "RUNNING")) {
                val context =
                    (changes.context(approver, created.id, intervention) as ApiResult.Success).value
                val task = context.decisionTasks.first()
                assertTrue(interventionSteps.add(task.taskId))
                assertEquals(
                    ApiResult.Success(Unit),
                    changes.decide(
                        approver,
                        intervention,
                        buildJsonObject {
                            put("version", intervention.version)
                            put("action", "APPROVE")
                            put("workflowTaskId", task.taskId)
                            put("comment", "Đã kiểm tra đề nghị hủy")
                            put("idempotencyKey", UUID.randomUUID().toString())
                        },
                    ),
                )
                intervention =
                    (ownerChanges.list(owner, created.id) as ApiResult.Success).value.single {
                        it.operation == "EMERGENCY_CANCEL"
                    }
            }
            assertEquals("CANCELLED", detail().status)
        } finally {
            val current = bookings.detail(owner, created.id)
            if (current is ApiResult.Success && current.value.status != "CANCELLED") {
                bookings.cancel(owner, current.value, "Kết thúc kiểm thử thay đổi")
            }
            if (sessions.session.value.isSignedIn) reviewer.logout(sessions.session.value)
            client.connectionPool.evictAll()
            client.dispatcher.executorService.shutdown()
        }
    }
}
