package com.trektalk.shared.data.squad

import com.trektalk.shared.domain.crypto.Invite
import com.trektalk.shared.domain.crypto.InviteLock
import com.trektalk.shared.domain.crypto.MemberCard
import com.trektalk.shared.domain.crypto.PhoneKeys
import com.trektalk.shared.domain.crypto.createSquadKey
import com.trektalk.shared.domain.message.Content
import com.trektalk.shared.domain.message.MessageId
import com.trektalk.shared.domain.secondsNow
import com.trektalk.shared.domain.squad.JoinAttempt
import com.trektalk.shared.domain.squad.JoinRequest
import com.trektalk.shared.domain.squad.LinkState
import com.trektalk.shared.domain.squad.Member
import com.trektalk.shared.domain.squad.Notice
import com.trektalk.shared.domain.squad.PictureChange
import com.trektalk.shared.domain.squad.Position
import com.trektalk.shared.domain.squad.Squad
import com.trektalk.shared.domain.squad.SquadNotice
import com.trektalk.shared.domain.squad.SquadProblem
import com.trektalk.shared.domain.squad.SquadSummary
import com.trektalk.shared.domain.squad.TrekCompany
import com.trektalk.shared.domain.squad.cleanSquadName
import com.trektalk.shared.domain.squad.ordered
import com.trektalk.shared.domain.squad.squadTitle
import com.trektalk.shared.network.AppError
import com.trektalk.shared.storage.Lane
import com.trektalk.shared.storage.SquadCard
import com.trektalk.shared.storage.SquadCardDao
import com.trektalk.shared.storage.TrekDatabase
import com.trektalk.shared.storage.inTransaction
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private const val REQUEST_LASTS_SECONDS = 24 * 60 * 60L

/** Knows this phone's squads and keeps all of them connected while [active] is true, so that an SOS always arrives. */
@OptIn(ExperimentalCoroutinesApi::class)
class SquadRepository(
    private val server: SquadServer,
    private val transport: Transport,
    private val database: TrekDatabase,
    private val store: SquadStore,
    private val scope: CoroutineScope,
    active: Flow<Boolean>,
    private val io: CoroutineContext,
    private val batteryPercent: () -> Int?,
    private val listener: SquadListener,
    private val isRecording: StateFlow<Boolean>,
    private val now: () -> Long = ::secondsNow,
    /** Whether the app is on the screen. */
    isVisible: Flow<Boolean> = emptyFlow(),
    private val ownPicture: StateFlow<ByteArray?> = MutableStateFlow(null),
) {
    private class Current(val squad: Squad, val session: SquadSession)

    private val mutableWatching = MutableStateFlow(Watching())

    /** What the user is looking at. Requests and answers are then looked for more often. */
    val watching: StateFlow<Watching> = mutableWatching.asStateFlow()

    private val trek = TrekSquad(store)
    private val urgency = Urgency(now)
    private val joined: MutableStateFlow<List<Current>> =
        MutableStateFlow(store.loadAll().also { store.readAgainAfterUpdate() }.map(::start))
    private val mutableName = MutableStateFlow(store.name)
    private val mutableAttempt = MutableStateFlow(store.attempt)
    private val notices = MutableStateFlow(store.notices)
    private val mutableNotice = MutableStateFlow(notices.value.firstOrNull())
    private val leaving = MutableStateFlow(store.leaving)

    /** Joining and leaving must not overlap, or a late "leave" could undo a new "join". */
    private val serverLock = Mutex()

    val name: StateFlow<String> = mutableName.asStateFlow()

    /** The members with their pictures. */
    private val people: Flow<List<Member>> =
        combine(database.memberDao().observeAll(), database.portraitDao().observeAll()) { members, portraits ->
            val pictures = portraits.associateBy { it.roomId to it.userId }
            members.map { it.toMember().copy(picture = pictures[it.roomId to it.userId]?.toPortrait()) }
        }

    /** Every squad with everything a screen shows of it. */
    val summaries: Flow<List<SquadSummary>> = combine(
        joined.flatMapLatest(::sketches),
        people, database.voiceDao().observeAllMissed(), database.squadCardDao().observeAll(),
        combine(isRecording, trek.company, runningTreks(database, store, now)) { _, _, treks -> treks },
    ) { sketches, members, missed, cards, treks ->
        val byRoom = members.groupBy { it.roomId }
        val talks = missed.groupBy { it.roomId }
        val looks = cards.associateBy { it.roomId }
        sketches.map { sketch ->
            val roomId = sketch.roomId
            val card = looks[roomId]
            sketch.copy(
                look = card?.toLook() ?: sketch.look,
                members = byRoom[roomId].orEmpty(),
                missed = talks[roomId].orEmpty(),
                isPinned = card?.isPinned ?: false,
                isMuted = card?.isMuted ?: false,
                lastEvent = card?.lastEvent ?: 0,
                trek = treks[roomId],
            )
        }.ordered(shownTrekRoomId)
    }.distinctUntilChanged()

    private fun sketches(all: List<Current>): Flow<List<SquadSummary>> =
        if (all.isEmpty()) flowOf(emptyList()) else combine(all.map(::sketch)) { it.toList() }

    private fun sketch(current: Current): Flow<SquadSummary> = current.session.run {
        combine(state, role, requests) { link, role, requests ->
            SquadSummary(current.squad.roomId, current.squad.invite, link = link, role = role, requests = requests)
        }
    }

    /** The connection to one squad. Null as long as this phone is not in it. */
    fun link(roomId: String): Flow<LinkState?> = joined.flatMapLatest { all ->
        all.find { it.squad.roomId == roomId }?.session?.state ?: flowOf<LinkState?>(null)
    }.distinctUntilChanged()

    /** The squads whose people are on the map: the one of the trek, or without a trek all of them. */
    private val roomsOnMap: Flow<(String) -> Boolean> = combine(isRecording, trek.company) { recording, company ->
        if (recording && company != null) ({ TrekCompany.OneSquad(it) == company }) else ({ true })
    }

    /** The people on the map. */
    val members: Flow<List<Member>> = combine(people, roomsOnMap) { members, isOnMap ->
        members.filter { isOnMap(it.roomId) }
    }
    val positions: Flow<List<Position>> = combine(database.positionDao().observeAll(), roomsOnMap) { places, isOnMap ->
        places.filter { isOnMap(it.roomId) }.map { it.toPosition() }
    }

    val mutedRooms: Flow<Set<String>> = database.squadCardDao().observeAll()
        .map { cards -> cards.filter { it.isMuted }.map { it.roomId }.toSet() }.distinctUntilChanged()
    private val muted: StateFlow<Set<String>> = mutedRooms.stateIn(scope, SharingStarted.Eagerly, emptySet())

    /** This phone's own request to join a squad, while it waits. */
    val attempt: StateFlow<JoinAttempt?> = mutableAttempt.asStateFlow()

    /** The next one follows after [noticeSeen]. */
    val notice: StateFlow<SquadNotice?> = mutableNotice.asStateFlow()

    /** A connected squad's server cannot take pictures yet, so this phone's stays on the phone. */
    val hasNoPictures: Flow<Boolean> = joined.flatMapLatest { all ->
        if (all.isEmpty()) flowOf(false) else combine(all.map { it.session.hasNoPictures }) { none -> none.any { it } }
    }.distinctUntilChanged()

    /** All squads this phone is in. */
    val rooms: Flow<List<String>> = joined.map { all -> all.map { it.squad.roomId } }.distinctUntilChanged()
    val roomIds: List<String> get() = joined.value.map { it.squad.roomId }

    /** Those that were deleted on the server, until the user leaves them. */
    val goneRooms: Flow<Set<String>> = joined.flatMapLatest { all ->
        if (all.isEmpty()) {
            flowOf(emptySet())
        } else {
            combine(all.map { it.session.state }) { all.map { it.squad.roomId }.toSet() - all.living().toSet() }
        }
    }.distinctUntilChanged()

    /** Without those that were deleted on the server. Only these can get an SOS. */
    val livingRooms: Flow<List<String>> = joined.flatMapLatest { all ->
        if (all.isEmpty()) flowOf(emptyList()) else combine(all.map { it.session.state }) { all.living() }
    }.distinctUntilChanged()
    val livingRoomIds: List<String> get() = joined.value.living()

    private fun List<Current>.living() =
        filter { it.session.state.value != LinkState.SquadGone }.map { it.squad.roomId }

    /** Who the trek is shared with. Null as long as nothing was chosen. */
    val trekCompany: StateFlow<TrekCompany?> get() = trek.company
    val lastCompany: StateFlow<TrekCompany?> get() = trek.last
    val isTrekSquadLost: StateFlow<Boolean> get() = trek.isLost

    init {
        scope.launch {
            active.distinctUntilChanged().collectLatest { active -> if (active) stayConnected() }
        }
        scope.launch {
            isVisible.distinctUntilChanged().collect { isVisible ->
                if (isVisible) joined.value.forEach { it.session.tryNow() }
            }
        }
        scope.launch {
            combine(mutableAttempt, active) { attempt, active -> attempt?.takeIf { active } }
                .distinctUntilChanged()
                .collectLatest { attempt -> attempt?.let { waitForAnswer(it) } }
        }
        scope.launch {
            combine(leaving, active) { rooms, active -> if (active) rooms else emptySet() }
                .distinctUntilChanged()
                .collectLatest(::tellServer)
        }
    }

    /** The squad that gets this phone's position and SOS during a trek, or null. */
    val trekRoomId: String? get() = (trek.company.value as? TrekCompany.OneSquad)?.roomId?.takeIf { it in roomIds }

    private val shownTrekRoomId: String? get() = trekRoomId.takeIf { isRecording.value }

    /** The squad that hears this phone. Live talk belongs to a trek, so without one it is null. */
    val talkRoomId: String? get() = shownTrekRoomId

    /** Changes together with [talkRoomId]. */
    val talksTo: Flow<String?> =
        combine(isRecording, trek.company, joined) { _, _, _ -> talkRoomId }.distinctUntilChanged()

    /** During a trek only its squad is heard, even if it is muted. Without one, every squad that is not muted. */
    fun playsAloud(roomId: String): Boolean =
        if (isRecording.value && trek.company.value != null) roomId == trekRoomId else roomId !in muted.value

    /**
     * Who the next trek, or the one that is being recorded, is shared with. Null when the trek ends. [asked] are the
     * sender IDs of those in the squad who are asked to come, and null asks everybody.
     */
    fun chooseCompany(company: TrekCompany?, asked: Set<Long>? = null) {
        // First, because the choice is told at once.
        store.trekAsked = asked
        trek.choose(company)
    }

    /** Each squad on its own, so that trouble in one never holds up another. */
    private suspend fun stayConnected(): Unit = coroutineScope {
        val running = mutableMapOf<Current, Job>()
        joined.collect { all ->
            for (gone in running.keys - all.toSet()) running.remove(gone)?.cancel()
            for (squad in all - running.keys) {
                running[squad] = launch {
                    squad.session.run()
                    // In a coroutine of its own, because forgetting the squad cancels this one.
                    when (squad.session.state.value) {
                        LinkState.Removed -> scope.launch { wasRemoved(squad) }
                        LinkState.SquadGone -> scope.launch { wasDeleted(squad) }
                        else -> Unit
                    }
                }
            }
        }
    }

    fun setWatching(watching: Watching) {
        mutableWatching.value = watching
    }

    fun setName(name: String) {
        store.name = name
        mutableName.value = name
    }

    fun noticeSeen() = changeNotices { it.drop(1) }

    /** One after the other, so that none is lost if several squads are gone at once. */
    private fun tell(notice: SquadNotice) = changeNotices { (it + notice).distinct() }

    private fun changeNotices(change: (List<SquadNotice>) -> List<SquadNotice>) {
        val all = notices.updateAndGet(change)
        store.notices = all
        mutableNotice.value = all.firstOrNull()
    }

    /** A squad that was made may still have the problem that its name could not be saved. */
    class Created(val roomId: String?, val problem: SquadProblem?)

    suspend fun create(name: String, color: Int): Created {
        var made: Current? = null
        val problem = attempting {
            serverLock.withLock {
                val invite = Invite.create()
                val lock = InviteLock(invite)
                val phoneKeys = PhoneKeys.create()
                val squadKey = createSquadKey()
                server.create(
                    invite,
                    lock.sealCard(cardFor(invite, phoneKeys)),
                    lock.sealSquadKey(squadKey, 1, phoneKeys.publicKey),
                )
                made = enter(Squad(invite, phoneKeys, store.senderId(invite.roomId), mapOf(1 to squadKey)))
            }
        }
        val roomId = made?.squad?.roomId ?: return Created(null, problem)
        return Created(roomId, setLook(roomId, name, color, PictureChange.Keep)?.let { SquadProblem.NewNameNotSaved })
    }

    /** Changes what everyone in the squad sees. */
    suspend fun setLook(roomId: String, name: String, color: Int, picture: PictureChange): SquadProblem? {
        val problem = inSquad(roomId, otherwise = SquadProblem.LookNotSaved) {
            it.setLook(cleanSquadName(name), color, picture)
        }
        return problem
    }

    suspend fun setPinned(roomId: String, isPinned: Boolean) = changeCard(roomId) { setPinned(roomId, isPinned) }
    suspend fun setMuted(roomId: String, isMuted: Boolean) = changeCard(roomId) { setMuted(roomId, isMuted) }

    private suspend fun changeCard(roomId: String, change: SquadCardDao.() -> Unit) = withContext(io) {
        val cards = database.squadCardDao()
        cards.add(SquadCard(roomId, now()))
        cards.change()
    }

    /** Asks to join. The phone stays in its squads while it waits. Returns null if it worked. */
    suspend fun ask(invite: Invite): SquadProblem? = attempting {
        serverLock.withLock {
            val phoneKeys = PhoneKeys.create()
            server.ask(invite, InviteLock(invite).sealCard(cardFor(invite, phoneKeys)))
            val earlier = mutableAttempt.value?.invite?.roomId
            val attempt = JoinAttempt(invite, phoneKeys, now())
            withContext(io) {
                store.attempt = attempt
                // Asking again replaces an earlier request, so a late "leave" must not take the new one back.
                store.leaving = store.leaving + setOfNotNull(earlier) - invite.roomId
            }
            leaving.value = store.leaving
            mutableAttempt.value = attempt
        }
    }

    /** Works without signal. */
    suspend fun cancelRequest() = serverLock.withLock {
        val attempt = mutableAttempt.value ?: return@withLock
        withContext(io) { store.leaving += attempt.invite.roomId }
        endAttempt(null)
        leaving.value = store.leaving
    }

    /** Works without signal. The server is told as soon as possible. */
    suspend fun leave(roomId: String) {
        val left = joined.value.find { it.squad.roomId == roomId } ?: return
        if (!listener.leaving(roomId)) tell(notice(Notice.SafeNotTold, roomId))
        serverLock.withLock { leaveNow(left) }
    }

    private suspend fun notice(notice: Notice, roomId: String) = SquadNotice(
        notice,
        withContext(io) {
            val name = database.squadCardDao().find(roomId)?.name.orEmpty()
            squadTitle(name, database.memberDao().all(roomId).map { it.toMember() })
        },
    )

    suspend fun accept(roomId: String, request: JoinRequest) = inSquad(roomId) { it.accept(request) }
    suspend fun decline(roomId: String, request: JoinRequest) = inSquad(roomId) { it.decline(request) }
    suspend fun remove(member: Member) = inSquad(member.roomId) { it.remove(member.userId) }
    suspend fun setAdmin(member: Member, isAdmin: Boolean) = inSquad(member.roomId) {
        it.setAdmin(member.userId, isAdmin)
    }

    /**
     * Asks the server once for the [lanes] of every squad, the first one for all of them before the next. For a phone
     * that was woken for a moment and is not connected.
     */
    suspend fun fetchOnce(lanes: List<Lane>, asksForRequests: Boolean = false): Fetched {
        val squads = joined.value.map { it.session }.filter { it.state.value != LinkState.SquadGone }
        val steps = lanes.map(::listOf).ifEmpty { listOf(emptyList()) }
        val results = steps.flatMap { step ->
            coroutineScope { squads.map { async { fetchOnce(it, step, asksForRequests) } }.awaitAll() }
        }
        return results.maxOrNull() ?: Fetched.Everything
    }

    private suspend fun fetchOnce(session: SquadSession, lanes: List<Lane>, asksForRequests: Boolean): Fetched = try {
        if (session.fetchOnce(lanes, asksForRequests)) Fetched.Everything else Fetched.Unreadable
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        // This phone is no longer in that squad, so there is nothing to wait for. The next connection notices it too.
        if (endsConnection(e)) Fetched.Everything else Fetched.Failed
    }

    /** Who waits to join, by roomId. A squad is missing until the server was asked about it. */
    val knownRequests: Flow<Map<String, List<JoinRequest>>> = joined.flatMapLatest { all ->
        if (all.isEmpty()) {
            flowOf(emptyMap())
        } else {
            combine(all.map { it.session.knownRequests }) { found ->
                all.indices.mapNotNull { i -> found[i]?.let { all[i].squad.roomId to it } }.toMap()
            }
        }
    }.distinctUntilChanged()

    private fun session(roomId: String) = joined.value.find { it.squad.roomId == roomId }?.session

    suspend fun sendLive(roomId: String, content: Content): Boolean = session(roomId)?.sendLive(content) ?: false

    /**
     * [capturedAt] is in Unix seconds. Give the [id] only for a message that already has one. Returns null if the phone
     * cannot send in this squad yet.
     */
    suspend fun queue(
        roomId: String, content: Content, capturedAt: Long, id: MessageId? = null, onQueued: (Long) -> Unit = {},
    ): Queued? = session(roomId)?.queue(content, capturedAt, id, onQueued)

    /** See [SquadSession.tryNow]. */
    fun tryNow(roomId: String) = session(roomId)?.tryNow()

    /** See [StoredPhotos.fetch]. */
    suspend fun fetchPhoto(roomId: String, storedId: String, senderId: Long): ByteArray? =
        (session(roomId) ?: throw AppError.NotFound()).photos.fetch(storedId, senderId)

    /**
     * The connected squads, once all of them have read everything that is more urgent than photos. A squad without a
     * connection does not hold up the others.
     */
    val roomsReadyForPhotos: Flow<Set<String>> = joined.flatMapLatest { all ->
        if (all.isEmpty()) {
            flowOf(emptySet())
        } else {
            combine(all.map { it.session.isReadyForPhotos }) { ready ->
                val connected = all.indices.filter { ready[it] != null }
                if (connected.all { ready[it] == true }) connected.map { all[it].squad.roomId }.toSet() else emptySet()
            }
        }
    }.distinctUntilChanged()

    private suspend fun inSquad(
        roomId: String, otherwise: SquadProblem = SquadProblem.NoConnection, action: suspend (SquadSession) -> Unit,
    ): SquadProblem? = attempting(otherwise) { session(roomId)?.let { action(it) } }

    private suspend fun attempting(
        otherwise: SquadProblem = SquadProblem.NoConnection, action: suspend () -> Unit,
    ): SquadProblem? {
        try {
            action()
            return null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return problem(e, otherwise)
        }
    }

    private fun problem(e: Exception, otherwise: SquadProblem): SquadProblem = when (e) {
        is AppError.NotFound -> SquadProblem.SquadGone
        is AppError.Conflict.SquadFull -> SquadProblem.SquadFull
        is AppError.RateLimited.TooManyWaiting -> SquadProblem.TooManyWaiting
        is AppError.RateLimited.TooManyRequests -> SquadProblem.TooManyRequests
        is AppError.RateLimited.TooManySquads -> SquadProblem.TooManySquads
        is AppError.Conflict.AlreadyAnswered -> SquadProblem.AlreadyAnswered
        is AppError.Forbidden.NotAllowed -> SquadProblem.NotAllowed
        is AppError.Offline -> SquadProblem.NoConnection
        else -> otherwise
    }

    private fun cardFor(invite: Invite, keys: PhoneKeys) =
        MemberCard(keys.publicKey, store.senderId(invite.roomId), store.name)

    private suspend fun waitForAnswer(attempt: JoinAttempt) {
        while (true) {
            try {
                when (server.requestState(attempt.invite)) {
                    RequestState.Waiting -> Unit

                    RequestState.Accepted -> {
                        serverLock.withLock { if (mutableAttempt.value === attempt) enter(attempt) }
                        return
                    }

                    RequestState.None -> {
                        val isOld = now() - attempt.askedAt >= REQUEST_LASTS_SECONDS
                        return endAttempt(attempt, if (isOld) Notice.RequestExpired else Notice.Declined)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: AppError.NotFound) {
                return endAttempt(attempt, Notice.RequestedSquadGone)
            } catch (_: Exception) {
                // No signal. The request keeps waiting on the server.
            }
            var waited = 0L
            do {
                delay(WATCHING_SECONDS * 1000)
                waited += WATCHING_SECONDS
            } while (!watching.value.isOpen && waited < REPORT_SECONDS)
        }
    }

    private suspend fun endAttempt(attempt: JoinAttempt, notice: Notice) =
        serverLock.withLock { if (mutableAttempt.value === attempt) endAttempt(notice) }

    private suspend fun endAttempt(notice: Notice?) {
        withContext(io) { store.attempt = null }
        if (notice != null) tell(SquadNotice(notice))
        mutableAttempt.value = null // Last, because it cancels waitForAnswer().
    }

    private suspend fun enter(attempt: JoinAttempt) {
        // The session gets the squad key from the server.
        enter(Squad(attempt.invite, attempt.phoneKeys, store.senderId(attempt.invite.roomId)))
        endAttempt(null)
    }

    private suspend fun enter(squad: Squad): Current {
        withContext(io) {
            store.save(squad)
            database.squadCardDao().add(SquadCard(squad.roomId, now()))
            // The chat may still be here, because the user has not chosen about its photos.
            database.chatDao().setJoined(squad.roomId)
        }
        val new = start(squad)
        joined.value = joined.value.filter { it.squad.roomId != squad.roomId } + new
        return new
    }

    private suspend fun wasRemoved(removed: Current) = serverLock.withLock {
        if (removed !in joined.value) return@withLock
        val notice = notice(Notice.Removed, removed.squad.roomId)
        tell(notice)
        forget(removed, removedFrom = notice.squad.orEmpty())
        passOnSos()
    }

    /** It stays in the list until the user leaves it, but nothing may count on it any more. */
    private suspend fun wasDeleted(deleted: Current) = serverLock.withLock {
        if (deleted !in joined.value) return@withLock
        withContext(io) {
            trek.squadGone(deleted.squad.roomId)
            database.sosDao().setLeft(deleted.squad.roomId)
        }
        passOnSos()
    }

    /** An SOS must not end with a squad that was lost without the user's doing. The others get it instead. */
    private suspend fun passOnSos() {
        val rooms = livingRoomIds
        if (rooms.isNotEmpty()) withContext(io) { database.sosDao().passOn(rooms) }
    }

    private suspend fun leaveNow(left: Current) {
        if (left !in joined.value) return
        withContext(io) { store.leaving += left.squad.roomId }
        forget(left)
        leaving.value = store.leaving
    }

    /**
     * With [removedFrom], the title of a squad that this phone did not leave by itself, the chat stays as long as there
     * are photos in it that would be lost.
     */
    private suspend fun forget(gone: Current, removedFrom: String? = null) {
        val squad = gone.squad
        joined.value -= gone
        withContext(io) {
            // First, because a chat without a squad is deleted when the app starts.
            val isKept = removedFrom != null && database.inTransaction { keepChat(squad.roomId, removedFrom) }
            trek.squadGone(squad.roomId)
            store.forgetSquad(squad.roomId)
            database.squadCardDao().delete(squad.roomId)
            database.sosDao().setLeft(squad.roomId)
            database.sosDao().closeCopies(squad.roomId)
            database.memberDao().deleteAll(squad.roomId)
            database.portraitDao().deleteAll(squad.roomId)
            database.messageDao().clearOutbox(squad.roomId)
            database.voiceDao().deleteAll(squad.roomId)
            database.positionDao().deleteAll(squad.roomId)
            if (!isKept) database.inTransaction { database.chatDao().deleteRoom(squad.roomId) }
        }
    }

    private fun keepChat(roomId: String, title: String): Boolean {
        val chat = database.chatDao()
        if (chat.countUnsavedHere(roomId, now()) == 0) return false
        // The list of members is deleted, but the chat still shows who wrote what.
        for (member in database.memberDao().all(roomId)) chat.setName(roomId, member.senderId, member.name)
        chat.keepLeft(roomId, title)
        return true
    }

    private suspend fun tellServer(rooms: Set<String>) {
        var pause = 1L
        for (roomId in rooms) {
            while (true) {
                val done = serverLock.withLock {
                    try {
                        // Skip it if the phone has asked to join this squad again in the meantime.
                        if (roomId in store.leaving) server.leave(roomId)
                        withContext(io) { store.leaving -= roomId }
                        true
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        false
                    }
                }
                if (done) break
                delay(pause * 1000)
                pause = (pause * 2).coerceAtMost(16)
            }
        }
        leaving.value = store.leaving
    }

    private fun start(squad: Squad) = Current(
        squad,
        SquadSession(
            squad, server, transport, database, store, io, batteryPercent, listener, now,
            pace = { pace(squad.roomId) }, urgency, ownPicture,
        ),
    )

    /** The squad of the trek, or the only one, is always up to date. The others save the free limit of the server. */
    private fun pace(roomId: String): Pace {
        val isMain = roomId == shownTrekRoomId || roomIds == listOf(roomId)
        val watching = watching.value
        return Pace(
            report = if (isMain) REPORT_SECONDS else QUIET_SECONDS,
            check = when {
                watching.roomId == roomId || (watching.list && isMain) -> WATCHING_SECONDS
                isMain || watching.list -> REPORT_SECONDS
                else -> QUIET_SECONDS
            },
        )
    }
}

/** How asking the server once went, from good to bad. */
enum class Fetched {
    Everything,

    /** Something was there that this phone has no key for. */
    Unreadable,
    Failed,
}

/** [list] is true while the squads are on screen, and [roomId] is the one whose details are open. */
data class Watching(val list: Boolean = false, val roomId: String? = null) {
    val isOpen: Boolean get() = list || roomId != null
}
