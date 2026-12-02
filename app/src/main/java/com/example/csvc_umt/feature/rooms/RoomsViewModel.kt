package com.example.csvc_umt.feature.rooms

import android.graphics.Bitmap
import android.util.LruCache
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.csvc_umt.core.network.*
import com.example.csvc_umt.core.permission.PermissionPolicy
import com.example.csvc_umt.core.session.Session
import com.example.csvc_umt.feature.rooms.data.*
import java.time.*
import java.time.temporal.TemporalAdjusters
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

internal enum class RoomStage {
    CATALOG,
    DETAIL,
    CALENDAR,
}

internal enum class CalendarMode {
    DAY,
    WEEK,
    MONTH,
    AGENDA,
}

internal data class RoomsState(
    val stage: RoomStage = RoomStage.CATALOG,
    val filter: RoomFilter = RoomFilter(),
    val page: Int = 1,
    val pages: Int = 1,
    val rooms: List<Room> = emptyList(),
    val locations: List<Lookup> = emptyList(),
    val types: List<Lookup> = emptyList(),
    val eventTypes: List<Lookup> = emptyList(),
    val calendarFilter: CalendarFilter = CalendarFilter(),
    val closures: ClosurePage? = null,
    val closurePage: Int = 1,
    val closureError: ApiError? = null,
    val loadingClosures: Boolean = false,
    val room: Room? = null,
    val space: Space? = null,
    val assets: List<Asset> = emptyList(),
    val photos: List<Photo> = emptyList(),
    val photo: Bitmap? = null,
    val photoError: ApiError? = null,
    val imageLoading: Boolean = false,
    val mode: CalendarMode = CalendarMode.DAY,
    val date: LocalDate = LocalDate.now(campusZone),
    val events: List<CalendarEvent> = emptyList(),
    val cursor: String? = null,
    val slots: List<Slot> = emptyList(),
    val loading: Boolean = false,
    val error: ApiError? = null,
    val lookupError: ApiError? = null,
)

internal class RoomsViewModel(
    private val repo: RoomsRepository,
    private val session: Session,
    val policy: PermissionPolicy,
) : ViewModel() {
    private val mutable = MutableStateFlow(RoomsState())
    val state = mutable.asStateFlow()
    private var loadJob: Job? = null
    private var imageJob: Job? = null
    private var lookupJob: Job? = null
    private var closureJob: Job? = null
    private var eventTypeJob: Job? = null

    init {
        loadLookups()
        if (policy.hasAny("resource.view")) search(RoomFilter())
        else if (
            policy.hasAny("calendar.view") && !policy.hasAny("booking.create", "location.view")
        )
            calendar(null)
    }

    fun loadLookups() {
        lookupJob?.cancel()
        lookupJob =
            viewModelScope.launch {
                val locations =
                    if (policy.hasAny("location.view")) repo.locations(session)
                    else ApiResult.Success(emptyList())
                val types =
                    if (policy.hasAll("resource.view", "resourceType.view")) repo.types(session)
                    else ApiResult.Success(emptyList())
                mutable.update {
                    it.copy(
                        locations = (locations as? ApiResult.Success)?.value.orEmpty(),
                        types = (types as? ApiResult.Success)?.value.orEmpty(),
                        lookupError =
                            (locations as? ApiResult.Failure)?.error
                                ?: (types as? ApiResult.Failure)?.error,
                    )
                }
            }
    }

    fun search(filter: RoomFilter, page: Int = 1) {
        if (!policy.hasAny(if (filter.slot == null) "resource.view" else "booking.create")) return
        loadJob?.cancel()
        imageJob?.cancel()
        mutable.update {
            it.copy(
                stage = RoomStage.CATALOG,
                room = null,
                space = null,
                photo = null,
                rooms = emptyList(),
                page = page,
                filter = filter,
                loading = true,
                error = null,
            )
        }
        loadJob =
            viewModelScope.launch {
                when (val result = repo.rooms(session, filter, page)) {
                    is ApiResult.Success ->
                        mutable.update {
                            it.copy(
                                rooms = result.value.items,
                                pages = result.value.totalPages,
                                loading = false,
                            )
                        }
                    is ApiResult.Failure ->
                        mutable.update { it.copy(error = result.error, loading = false) }
                }
            }
    }

    fun open(room: Room) {
        loadJob?.cancel()
        closureJob?.cancel()
        imageJob?.cancel()
        mutable.update {
            it.copy(
                stage = RoomStage.DETAIL,
                room = room,
                space = null,
                photos = emptyList(),
                photo = null,
                imageLoading = false,
                photoError = null,
                closures = null,
                closurePage = 1,
                closureError = null,
                loadingClosures = false,
                assets = emptyList(),
                error = null,
                loading = true,
            )
        }
        loadJob =
            viewModelScope.launch {
                val hasProfile = policy.hasAny("resource.view")
                val profile = if (hasProfile) repo.profile(session, room.id) else null
                val forBooking = state.value.filter.slot != null
                val photos = repo.photos(session, room.id, forBooking)
                val assets =
                    if (policy.hasAll("resource.view", "asset.view")) repo.assets(session, room.id)
                    else null
                val detail = (profile as? ApiResult.Success)?.value
                mutable.update {
                    it.copy(
                        room =
                            detail
                                ?.resource
                                ?.copy(
                                    isAvailable = room.isAvailable,
                                    orgName = detail.resource.orgName ?: room.orgName,
                                    locationName =
                                        detail.resource.locationName ?: room.locationName,
                                    typeName = detail.resource.typeName ?: room.typeName,
                                ) ?: room,
                        space = detail?.profile,
                        photos = (photos as? ApiResult.Success)?.value.orEmpty(),
                        assets = (assets as? ApiResult.Success)?.value.orEmpty(),
                        loading = false,
                        error =
                            listOf(profile, photos, assets)
                                .filterIsInstance<ApiResult.Failure>()
                                .firstOrNull()
                                ?.error,
                    )
                }
            }
    }

    fun loadClosures(page: Int = 1) {
        val room = state.value.room ?: return
        if (state.value.stage != RoomStage.DETAIL || !policy.hasAny("resource.view")) return
        closureJob?.cancel()
        mutable.update { it.copy(loadingClosures = true, closureError = null) }
        closureJob =
            viewModelScope.launch {
                when (val result = repo.closures(session, room.id, page)) {
                    is ApiResult.Success ->
                        mutable.update {
                            it.copy(
                                loadingClosures = false,
                                closures = result.value,
                                closurePage = page,
                            )
                        }
                    is ApiResult.Failure ->
                        mutable.update {
                            it.copy(loadingClosures = false, closureError = result.error)
                        }
                }
            }
    }

    fun loadCalendarTypes() {
        if (
            !policy.hasAll("calendar.view", "eventType.view") ||
                state.value.eventTypes.isNotEmpty() ||
                eventTypeJob?.isActive == true
        )
            return
        eventTypeJob =
            viewModelScope.launch {
                when (val types = repo.eventTypes(session)) {
                    is ApiResult.Success -> mutable.update { it.copy(eventTypes = types.value) }
                    is ApiResult.Failure -> mutable.update { it.copy(lookupError = types.error) }
                }
            }
    }

    // Keep authorized thumbnails in memory only, scoped to this session and access route.
    private val thumbnailSlots = Semaphore(2)
    private val thumbnails = object : LruCache<Pair<String, Boolean>, Bitmap>(6 * 1024 * 1024) {
        override fun sizeOf(key: Pair<String, Boolean>, value: Bitmap) = value.allocationByteCount
    }

    suspend fun thumbnail(roomId: String, forBooking: Boolean): Bitmap? {
        val permission = if (forBooking) "booking.create" else "resource.view"
        if (!policy.hasAny(permission) || state.value.rooms.none { it.id == roomId }) return null
        val key = roomId to forBooking
        thumbnails.get(key)?.let { return it }
        return thumbnailSlots.withPermit {
            // Both endpoints return the cover first, as in the detail gallery.
            val photos = repo.photos(session, roomId, forBooking)
            val cover = (photos as? ApiResult.Success)?.value?.firstOrNull() ?: return@withPermit null
            val result = repo.photo(session, roomId, cover, forBooking, thumbnail = true)
            (result as? ApiResult.Success)?.value?.also { thumbnails.put(key, it) }
        }
    }

    fun showPhoto(photo: Photo) {
        val room = state.value.room ?: return
        if (photo !in state.value.photos) return
        imageJob?.cancel()
        mutable.update { it.copy(photo = null, imageLoading = true, photoError = null) }
        imageJob =
            viewModelScope.launch {
                val result = repo.photo(session, room.id, photo, state.value.filter.slot != null)
                mutable.update {
                    it.copy(
                        photo = (result as? ApiResult.Success)?.value,
                        photoError = (result as? ApiResult.Failure)?.error,
                        imageLoading = false,
                    )
                }
            }
    }

    fun calendar(
        room: Room?,
        date: LocalDate = state.value.date,
        mode: CalendarMode = state.value.mode,
        more: Boolean = false,
        filter: CalendarFilter = state.value.calendarFilter,
    ) {
        if (!(policy.hasAny("calendar.view") || (room != null && policy.hasAny("booking.create"))))
            return
        val current = state.value
        if (
            !more &&
                mode == CalendarMode.MONTH &&
                current.stage == RoomStage.CALENDAR &&
                current.mode == mode &&
                current.room?.id == room?.id &&
                current.calendarFilter == filter &&
                !current.loading &&
                current.error == null &&
                YearMonth.from(current.date) == YearMonth.from(date)
        ) {
            mutable.update { it.copy(date = date) }
            return
        }
        val cursor = if (more) state.value.cursor ?: return else null
        loadJob?.cancel()
        mutable.update {
            it.copy(
                stage = RoomStage.CALENDAR,
                calendarFilter = filter,
                room = room,
                date = date,
                mode = mode,
                events = if (more) it.events else emptyList(),
                slots = if (more) it.slots else emptyList(),
                cursor = null,
                loading = true,
                error = null,
            )
        }
        val from =
            when (mode) {
                CalendarMode.WEEK -> date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                CalendarMode.MONTH -> date.withDayOfMonth(1)
                else -> date
            }
        val to =
            when (mode) {
                CalendarMode.DAY -> from.plusDays(1)
                CalendarMode.WEEK,
                CalendarMode.AGENDA -> from.plusWeeks(1)
                CalendarMode.MONTH -> from.plusMonths(1)
            }
        val range =
            TimeRange(
                from.atStartOfDay(campusZone).toInstant().toString(),
                to.atStartOfDay(campusZone).toInstant().toString(),
            )
        loadJob =
            viewModelScope.launch {
                val events =
                    if (policy.hasAny("calendar.view"))
                        repo.events(session, range, room?.id, cursor, filter)
                    else null
                val slots =
                    if (
                        !more &&
                            room != null &&
                            mode == CalendarMode.DAY &&
                            policy.hasAny("booking.create")
                    )
                        repo.slots(session, room.id, date.toString())
                    else null
                mutable.update {
                    it.copy(
                        loading = false,
                        events =
                            (it.events + (events as? ApiResult.Success)?.value?.items.orEmpty())
                                .distinctBy(CalendarEvent::id),
                        cursor = (events as? ApiResult.Success)?.value?.nextCursor,
                        slots = (slots as? ApiResult.Success)?.value ?: it.slots,
                        error =
                            (events as? ApiResult.Failure)?.error
                                ?: (slots as? ApiResult.Failure)?.error,
                    )
                }
            }
    }

    fun back() {
        closureJob?.cancel()
        val current = state.value
        if (current.stage == RoomStage.CALENDAR && current.room != null) open(current.room)
        else {
            loadJob?.cancel()
            imageJob?.cancel()
            mutable.update {
                it.copy(
                    stage = RoomStage.CATALOG,
                    room = null,
                    photo = null,
                    loading = false,
                    error = null,
                )
            }
        }
    }
}
