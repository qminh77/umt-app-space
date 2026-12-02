package com.example.csvc_umt

import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.test.platform.app.InstrumentationRegistry
import com.example.csvc_umt.app.*
import com.example.csvc_umt.core.network.*
import com.example.csvc_umt.core.session.*
import com.example.csvc_umt.core.ui.UmtSpaceTheme
import com.example.csvc_umt.feature.account.AccountViewModel
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.serialization.json.*
import okhttp3.*
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

/**
 * Exercises production UI, navigation, repositories and serializers with a deterministic CSVC
 * transport.
 */
class BookingJourneyTest {
    @get:Rule val compose = createComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val calls = CopyOnWriteArrayList<Request>()
    private var booking: JsonObject? = null
    private var reviewer = false
    private var cancelScope: Boolean? = null
    private var operator = false
    private var inbox = false
    private val inboxId = "21b8c097-1802-408e-a1d2-c9f37ccc8c57"
    private val hiddenNoticeId = "bd774f61-c578-44d9-be9e-8f31751bc34e"
    private val readNotices = CopyOnWriteArrayList<String>()

    private val room =
        """{"id":"room-1","name":"Phòng thử A","code":"ROOM_INTERNAL_TEST","locationName":"Tầng 3","status":"ACTIVE","capacity":30}"""
    private val purpose =
        """{"key":"MEETING","name":"Họp","settings":{"allowedChannels":["WEB"],"requireOrg":false,"requirePurposeDetail":false,"allowRecurrence":false,"maxRecurrenceOccurrences":1,"maxAdvanceDays":30}}"""

    private fun response(request: Request): Response {
        calls += request
        val path = request.url.encodedPath.removePrefix("/api/v1/")
        if (path == "documents/artifacts/12345678-1234-1234-1234-123456789012/file") {
            val buffer = java.io.ByteArrayOutputStream()
            val pdf = android.graphics.pdf.PdfDocument()
            try {
                for (number in 1..2) {
                    val info = android.graphics.pdf.PdfDocument.PageInfo.Builder(300, 400, number).create()
                    pdf.finishPage(pdf.startPage(info))
                }
                pdf.writeTo(buffer)
            } finally {
                pdf.close()
            }
            return Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                .code(200).message("fixture")
                .body(buffer.toByteArray().toResponseBody("application/pdf".toMediaType())).build()
        }
        var code = 200
        val body =
            when (request.method + " " + path) {
                "POST auth/mobile/login" ->
                    """{"accessToken":"test-access","refreshToken":"test-refresh"}"""
                "GET auth/me" ->
                    """{"id":"self","username":"fixture","name":"Test user","allowedActions":[]}"""
                "GET auth/permissions" ->
                    if (inbox) {
                        """{"actions":["notification.view","notification.markRead"]}"""
                    } else if (operator) {
                        """{"actions":["booking.view","booking.openRoom"]}"""
                    } else if (cancelScope != null) {
                        """{"actions":["booking.view","booking.approve","booking.center.view","booking.cancel"]}"""
                    } else if (reviewer) {
                        """{"actions":["booking.view","booking.approve","booking.center.view"]}"""
                    } else {
                        """{"actions":["booking.create","booking.view","booking.cancel","resource.view","calendar.view"]}"""
                    }
                "GET notifications" -> {
                    val notices = listOf(
                        inboxId to """{"id":"$inboxId","subject":"Yêu cầu đã duyệt","payload":{"message":"Hội trường đã được duyệt"},"allowedActions":["notification.view","notification.markRead"]}""",
                        hiddenNoticeId to """{"id":"$hiddenNoticeId","subject":"Không được hiển thị","unavailable":true,"allowedActions":["notification.view","notification.markRead"]}""",
                    ).filter { (id, _) ->
                        request.url.queryParameter("unreadOnly") != "true" || id !in readNotices
                    }.map { (id, json) ->
                        val read = if (id in readNotices) JsonPrimitive("2026-12-16T01:00:00Z") else JsonNull
                        JsonObject(Json.parseToJsonElement(json).jsonObject + ("readAt" to read))
                    }
                    """{"items":${JsonArray(notices)},"unread":${2 - readNotices.size},"totalPages":1}"""
                }
                "PATCH notifications/$inboxId/read" -> {
                    readNotices.addIfAbsent(inboxId)
                    """{"id":"$inboxId","readAt":"2026-12-16T01:00:00Z"}"""
                }
                "POST notifications/read-all" -> {
                    readNotices.addIfAbsent(hiddenNoticeId)
                    """{"updated":1}"""
                }
                "GET resources" -> """{"items":[$room],"totalPages":1}"""
                "GET resources/room-1/space-profile" -> """{"resource":$room}"""
                "GET resources/room-1/images" -> "[]"
                "GET resources/room-1/closures" -> """{"items":[],"totalPages":1}"""
                "GET calendar-events" -> {
                    val from = java.time.Instant.parse(request.url.queryParameter("startAt"))
                    val today =
                        java.time.LocalDate.now(com.example.csvc_umt.feature.rooms.campusZone)
                    val eventStart =
                        today
                            .atTime(10, 0)
                            .atZone(com.example.csvc_umt.feature.rooms.campusZone)
                            .toInstant()
                    val eventEnd = eventStart.plusSeconds(3600)
                    if (eventStart < from) """{"items":[]}"""
                    else
                        """{"items":[{"id":"event-1","resourceId":"room-1","title":"Lịch thử nghiệm","startAt":"$eventStart","endAt":"$eventEnd"}]}"""
                }
                "GET calendar/day-slots" -> """{"slots":[]}"""
                "GET bookings/purposes" -> "[$purpose]"
                "POST calendar/conflicts/check" -> """{"hasConflict":false,"available":true}"""
                "POST bookings/policy-check" -> """{"violation":null}"""
                "POST bookings" -> {
                    val input = request.jsonBody()
                    booking = buildJsonObject {
                        put("id", "booking-1")
                        put("code", "REQ-TEST")
                        put("requesterId", "self")
                        put("resourceId", "room-1")
                        put("resourceName", "Phòng thử A")
                        put("version", 1)
                        put("status", "SUBMITTED")
                        for (key in listOf("startAt", "endAt", "participants")) put(
                            key,
                            input.getValue(key),
                        )
                    }
                    requireNotNull(booking).toString()
                }
                "GET documents/business/BOOKING/booking-1/publication" ->
                    if (!reviewer && calls.count { it.url.encodedPath.endsWith("/publication") } == 1)
                        """{"status":"QUEUED","artifactId":null}"""
                    else """{"status":"READY","artifactId":"12345678-1234-1234-1234-123456789012"}"""
                "GET documents/business/BOOKING/booking-1/record" ->
                    """{"records":[{"artifactId":"12345678-1234-1234-1234-123456789012","documentType":"BOOKING_MINUTES"}]}"""
                "GET bookings" -> """{"items":[${booking ?: ""}],"page":1,"totalPages":1}"""
                "GET bookings/booking-1" -> requireNotNull(booking).toString()
                "GET bookings/booking-1/asset-loans" ->
                    """[{"status":"APPROVED","items":[{"id":"83c74554-349f-4be1-b390-484d099086c5",
                    "title":"Máy chiếu","quantity":1,"code":"P1","status":"RESERVED"}]}]"""
                "POST bookings/booking-1/operation" -> {
                    booking = JsonObject(requireNotNull(booking) + mapOf(
                        "roomOpenedAt" to JsonPrimitive(java.time.Instant.now().toString()),
                        "version" to JsonPrimitive(4),
                    ))
                    requireNotNull(booking).toString()
                }
                "GET bookings/booking-1/timeline" ->
                    if (reviewer) {
                        """{"items":[
                      {"id":"2","action":"booking.approve","actorName":"Nguyễn An","reason":"Đã đối chiếu khung giờ","createdAt":"2026-12-09T02:00:00Z"},
                      {"id":"1","action":"booking.create","actorName":"Trần Minh","createdAt":"2026-12-09T01:00:00Z"}
                    ]}"""
                    } else """{"items":[]}"""
                "GET bookings/booking-1/decision-tasks" ->
                    """[{"taskId":"task-2","stepName":"Phòng đào tạo","override":false}]"""
                "POST bookings/booking-1/cancel" -> {
                    booking =
                        JsonObject(
                            requireNotNull(booking) +
                                mapOf(
                                    "status" to JsonPrimitive("CANCELLED"),
                                    "version" to JsonPrimitive(2),
                                )
                        )
                    requireNotNull(booking).toString()
                }
                else -> {
                    code = 404
                    "{}"
                }
            }
        return Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message("fixture")
            .body(body.toResponseBody("application/json".toMediaType()))
            .build()
    }

    private fun Request.jsonBody(): JsonObject {
        val buffer = okio.Buffer()
        requireNotNull(body).writeTo(buffer)
        return Json.parseToJsonElement(buffer.readUtf8()).jsonObject
    }

    private fun text(id: Int) = context.getString(id)

    private fun awaitText(value: String): SemanticsNodeInteraction {
        compose.waitUntil(12_000) {
            compose.onAllNodesWithText(value).fetchSemanticsNodes().isNotEmpty()
        }
        return compose.onNodeWithText(value)
    }

    private fun field(id: Int) = compose.onNode(hasSetTextAction() and hasText(text(id)))

    private fun openApp() {
        val sessions = SessionStore()
        val base = "https://booking.test/api/v1/".toHttpUrl()
        val client =
            createHttpClient(base, sessions)
                .newBuilder()
                .addInterceptor { response(it.request()) }
                .build()
        val tokens =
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
        val container = AppContainer(context, sessions, createRetrofit(base, client), tokens)
        compose.setContent {
            UmtSpaceTheme {
                val app: AppViewModel = viewModel { AppViewModel(sessions, container.accounts) }
                val account: AccountViewModel = viewModel {
                    AccountViewModel(container.accounts, sessions)
                }
                UmtSpaceApp(app, container, account)
            }
        }
        compose.onNodeWithTag("nav_account").performClick()
        awaitText(text(R.string.auth_login_id))
        field(R.string.auth_login_id).performTextInput("fixture")
        field(R.string.auth_password).performTextInput("fixture-password")
        compose.onNodeWithText(text(R.string.auth_sign_in)).performScrollTo().performClick()
    }

    @Test
    fun inboxUsesScopeAndPersistsReadActionsOnServer() {
        inbox = true
        openApp()
        compose.onNodeWithTag("nav_home").performClick()
        awaitText(text(R.string.inbox_title)).performScrollTo().performClick()
        awaitText("Yêu cầu đã duyệt")
        compose.onNodeWithText("Không được hiển thị").assertDoesNotExist()
        compose.onNodeWithText(text(R.string.inbox_details)).performScrollTo().performClick()
        awaitText("Hội trường đã được duyệt")
        compose.onNodeWithText(text(R.string.back)).performClick()
        compose.onAllNodesWithText(text(R.string.inbox_unread)).onFirst().performScrollTo().performClick()
        compose.onAllNodesWithText(text(R.string.inbox_read_one)).onFirst().performScrollTo().performClick()
        compose.waitUntil(12_000) { inboxId in readNotices }
        compose.waitUntil(12_000) { compose.onAllNodesWithText("Yêu cầu đã duyệt").fetchSemanticsNodes().isEmpty() }
        awaitText(text(R.string.inbox_read_all)).performScrollTo().performClick()
        awaitText(text(R.string.inbox_empty_unread))
        assertEquals(1, calls.count { it.method == "PATCH" && it.url.encodedPath.endsWith("/$inboxId/read") })
        assertEquals(1, calls.count { it.method == "POST" && it.url.encodedPath.endsWith("/read-all") })
    }

    @Test
    fun operatorChecksAssetsAndConfirmsOnce() {
        operator = true
        val now = java.time.Instant.now()
        booking = Json.parseToJsonElement(
            """{"id":"booking-1","requesterId":"other","resourceId":"room-1","resourceName":"Hội trường thử",
            "startAt":"${now.plusSeconds(60)}","endAt":"${now.plusSeconds(3600)}","version":3,
            "status":"APPROVED","workflowState":"APPROVED","allowedActions":["OPEN_ROOM"],
            "operationPolicy":{"roomOpenWindowMinutes":10},"assetLoanSummary":{"pending":0,"awaitingHandover":1}}"""
        ).jsonObject
        openApp()
        compose.waitUntil(12_000) {
            compose.onAllNodesWithTag("nav_operations").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("nav_operations").performClick()
        awaitText(text(R.string.open_queue)).assertExists()
        awaitText("Hội trường thử").performClick()
        awaitText(text(R.string.open_confirm)).assertIsNotEnabled()
        compose.onNodeWithContentDescription(context.getString(R.string.open_item, "Máy chiếu", "P1", 1))
            .performScrollTo().performClick()
        awaitText(text(R.string.open_confirm)).performClick()
        assertFalse(calls.any { it.url.encodedPath.endsWith("/operation") })
        awaitText(text(R.string.open_accept)).performClick()
        awaitText(text(R.string.open_success)).assertExists()
        val write = calls.single { it.url.encodedPath.endsWith("/operation") }
        assertEquals("OPEN_ROOM", write.jsonBody()["action"]?.jsonPrimitive?.content)
        assertEquals(3, write.jsonBody()["version"]?.jsonPrimitive?.int)
    }

    @Test
    fun emptyBookingsOfferDirectRoomSearch() {
        openApp()
        compose.waitUntil(12_000) {
            compose.onAllNodesWithTag("nav_requests").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("nav_requests").performClick()
        awaitText(text(R.string.ui_no_personal_bookings)).assertExists()
        compose.onNodeWithText(text(R.string.booking_filters)).assertDoesNotExist()
        awaitText(text(R.string.ui_new_booking)).performClick()
        awaitText(text(R.string.ui_room_filters)).assertExists()
    }

    @Test
    fun approvedRequesterCanReadMinutesAndChangePages() {
        readApprovedMinutes("self")
    }

    @Test
    fun reviewerCanReadMinutesFromHandledTab() {
        reviewer = true
        readApprovedMinutes("other")
        assertTrue(calls.any {
            it.url.encodedPath.endsWith("/bookings") &&
                it.url.queryParameter("status") == "APPROVED" &&
                it.url.queryParameter("requesterId") == null
        })
    }

    @Test
    fun scopedOperatorCanCancelAnotherUsersApprovedBooking() {
        reviewer = true
        cancelScope = true
        readApprovedMinutes("other")
        awaitText(text(R.string.request_cancel)).performScrollTo().performClick()
        field(R.string.request_reason).performTextInput("Đổi lịch học")
        compose.onNodeWithText(text(R.string.request_confirm)).performClick()
        awaitText(text(R.string.status_cancelled)).assertExists()
        assertEquals(1, calls.count { it.url.encodedPath.endsWith("/cancel") })
    }

    @Test
    fun outOfScopeOperatorCannotCancel() {
        reviewer = true
        cancelScope = false
        readApprovedMinutes("other")
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(text(R.string.request_timeline)))
        compose.onNodeWithText(text(R.string.request_cancel)).assertDoesNotExist()
        assertTrue(calls.none { it.url.encodedPath.endsWith("/cancel") })
    }

    private fun readApprovedMinutes(requester: String) {
        booking = Json.parseToJsonElement(
            """{"id":"booking-1","requesterId":"$requester","canCancel":$cancelScope,"resourceId":"room-1","purpose":"Họp khoa",
            "startAt":"2026-12-11T01:00:00Z","endAt":"2026-12-11T02:00:00Z","version":3,"status":"APPROVED"}"""
        ).jsonObject
        openApp()
        compose.waitUntil(12_000) {
            compose.onAllNodesWithTag("nav_requests").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("nav_requests").performClick()
        if (reviewer) awaitText(text(R.string.request_handled)).performClick()
        else {
            awaitText(text(R.string.booking_filters)).performClick()
            awaitText(text(R.string.ui_all_dates)).performClick()
            awaitText(text(R.string.ui_upcoming)).performClick()
            awaitText(text(R.string.booking_apply)).performClick()
            compose.waitUntil(8_000) { calls.any { it.url.queryParameter("from") != null } }
        }
        awaitText("Họp khoa").performClick()
        if (!reviewer) awaitText(text(R.string.minutes_queued)).assertExists()
        awaitText(text(R.string.minutes_view)).performScrollTo().performClick()
        awaitText(context.getString(R.string.minutes_page, 1, 2)).assertExists()
        awaitText(text(R.string.request_next)).performClick()
        awaitText(context.getString(R.string.minutes_page, 2, 2)).assertExists()
        awaitText(text(R.string.minutes_close)).performClick()
        assertEquals(1, calls.count { it.url.encodedPath.endsWith("/file") })
    }

    @Test
    fun approvalProgressShowsAssignedStepAndHistoryTogether() {
        reviewer = true
        booking =
            Json.parseToJsonElement(
                    """{"id":"booking-1","code":"REQ-TEST","requesterId":"other","resourceId":"room-1","resourceName":"Phòng thử A",
                "purpose":"Họp chuyên môn","participants":12,"startAt":"2026-12-11T01:00:00Z","endAt":"2026-12-11T02:00:00Z",
                "version":3,"status":"SUBMITTED"}"""
                )
                .jsonObject
        openApp()
        compose.waitUntil(12_000) {
            compose.onAllNodesWithTag("nav_requests").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("nav_requests").performClick()
        awaitText(text(R.string.request_queue)).performClick()
        awaitText("Họp chuyên môn").performClick()
        val list = compose.onNode(hasScrollToIndexAction())
        val currentStep = context.getString(R.string.ui_active_approval_step, "Phòng đào tạo")
        list.performScrollToNode(hasText(currentStep))
        awaitText(currentStep).assertExists()
        assertEquals(
            1,
            compose.onAllNodesWithText(text(R.string.request_timeline)).fetchSemanticsNodes().size,
        )
        awaitText(text(R.string.request_approve)).assertExists()
        list.performScrollToNode(hasText(text(R.string.ui_timeline_approved_step)))
        awaitText(text(R.string.ui_timeline_approved_step)).assertExists()
        awaitText("Đã đối chiếu khung giờ").assertExists()
        assertTrue(calls.none { it.url.encodedPath.contains("/documents/") })
        assertTrue(calls.any { it.url.queryParameter("attention") == "true" })
        assertTrue(calls.none { it.method == "POST" && it.url.encodedPath.endsWith("decision") })
    }

    @Test
    fun advancedFiltersKeepDraftWithoutApplyingAvailability() {
        openApp()
        compose.waitUntil(12_000) {
            compose.onAllNodesWithTag("nav_rooms").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("nav_rooms").performClick()
        awaitText(text(R.string.ui_room_filters)).performClick()
        awaitText(text(R.string.rooms_all_rooms)).assertIsSelected()
        awaitText(text(R.string.rooms_find_free)).performClick()
        field(R.string.rooms_size).performScrollTo().performTextInput("25")
        awaitText(text(R.string.ui_collapse_filters)).performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.rooms_size)).assertDoesNotExist()
        awaitText(text(R.string.ui_room_filters)).performClick()
        awaitText(text(R.string.rooms_find_free)).assertIsSelected()
        compose.onNodeWithText("25").assertExists()
        awaitText(text(R.string.rooms_all_rooms)).performClick()
        compose.onNodeWithText("25").assertDoesNotExist()
        assertTrue(calls.none { it.url.queryParameter("startAt") != null })
    }

    @Test
    fun accountRespectsActionsAndCancelsSignOut() {
        openApp()
        compose.waitUntil(12_000) {
            compose.onAllNodesWithTag("nav_rooms").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("nav_account").performClick()
        awaitText("fixture").assertExists()
        compose.onNodeWithText(text(R.string.account_email)).assertDoesNotExist()
        compose.onNodeWithText(text(R.string.auth_change_password)).assertDoesNotExist()
        awaitText(text(R.string.auth_sign_out)).performScrollTo().performClick()
        awaitText(text(R.string.ui_sign_out_confirm)).assertExists()
        awaitText(text(R.string.request_dismiss)).performClick()
        awaitText(text(R.string.ui_preferences)).performScrollTo().performClick()
        awaitText(text(R.string.ui_appearance)).assertExists()
        assertTrue(calls.none { it.url.encodedPath.endsWith("/logout") })
    }

    @Test
    fun loginReserveAndCancelUsesOnlyRequesterRoutes() {
        openApp()
        compose.waitUntil(12_000) {
            compose.onAllNodesWithTag("nav_rooms").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("nav_home").performClick()
        awaitText(text(R.string.ui_home_find)).performScrollTo().performClick()
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Phòng thử A"))
        awaitText("Phòng thử A").performClick()
        awaitText("Tầng 3").assertExists()
        compose.onNodeWithText("ROOM_INTERNAL_TEST", substring = true).assertDoesNotExist()
        val closures = text(R.string.ui_room_closures)
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(closures))
        awaitText(closures).performClick()
        awaitText(text(R.string.ui_no_closures)).assertExists()
        awaitText(closures).performClick()
        compose.onNodeWithText(text(R.string.ui_no_closures)).assertDoesNotExist()
        assertEquals(1, calls.count { it.url.encodedPath.endsWith("/closures") })
        compose
            .onNode(hasScrollToIndexAction())
            .performScrollToNode(hasText(text(R.string.rooms_calendar)))
        awaitText(text(R.string.rooms_calendar)).performClick()
        awaitText(text(R.string.rooms_month)).performClick()
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Lịch thử nghiệm"))
        awaitText("Lịch thử nghiệm").performClick()
        awaitText(text(R.string.request_dismiss)).performClick()
        compose.onNodeWithContentDescription(text(R.string.request_back)).performClick()
        awaitText(text(R.string.rooms_reserve)).performClick()
        awaitText(text(R.string.request_participants))
        field(R.string.request_participants).performTextInput("5")
        compose.onNodeWithText(text(R.string.reserve_review)).performClick()
        awaitText(text(R.string.reserve_send)).performClick()
        awaitText(context.getString(R.string.reserve_done, "REQ-TEST")).assertExists()
        awaitText(text(R.string.ui_view_booking)).performClick()
        awaitText("REQ-TEST").assertExists()
        compose
            .onNode(hasScrollToIndexAction())
            .performScrollToNode(hasText(text(R.string.request_cancel)))
        awaitText(text(R.string.request_cancel)).performClick()
        field(R.string.request_reason).performTextInput("Đổi kế hoạch")
        compose.onNodeWithText(text(R.string.request_confirm)).performClick()
        awaitText(text(R.string.status_cancelled)).assertExists()
        val writes = calls.filter { it.method == "POST" }
        assertEquals(
            listOf(
                "auth/mobile/login",
                "calendar/conflicts/check",
                "bookings/policy-check",
                "bookings",
                "bookings/booking-1/cancel",
            ),
            writes.map { it.url.encodedPath.removePrefix("/api/v1/") },
        )
        assertTrue(
            writes
                .single { it.url.encodedPath.endsWith("/bookings") }
                .header("X-Idempotency-Key")
                ?.isNotBlank() == true
        )
        assertEquals(1, writes.last().jsonBody().getValue("version").jsonPrimitive.int)
        assertTrue(
            calls
                .filter { it.method == "GET" && it.url.encodedPath.endsWith("/bookings") }
                .all { it.url.queryParameter("requesterId") == "self" }
        )
        assertTrue(
            calls.none {
                it.url.encodedPath.contains("decision") || it.url.encodedPath.endsWith("org-units")
            }
        )
    }
}
