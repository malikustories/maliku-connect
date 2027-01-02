package com.minicoy.connect.ui.market

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.minicoy.connect.data.ImageCompressor
import com.minicoy.connect.data.MarketChange
import com.minicoy.connect.data.MarketRepository
import com.minicoy.connect.data.OfflineCache
import com.minicoy.connect.data.model.Business
import com.minicoy.connect.data.model.BusinessInput
import com.minicoy.connect.data.model.BusinessItem
import com.minicoy.connect.data.model.ItemInput
import com.minicoy.connect.data.model.Offer
import com.minicoy.connect.data.model.OfferInput
import com.minicoy.connect.data.model.Order
import com.minicoy.connect.data.toUserMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

private suspend fun <T> attempt(onError: (String) -> Unit, block: suspend () -> T): T? = try {
    block()
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    onError(e.toUserMessage()); null
}

/** A saved offer may have ended since it was saved. */
private fun Offer.isLive() = runCatching { java.time.OffsetDateTime.parse(endsAt).isAfter(java.time.OffsetDateTime.now()) }.getOrDefault(true)

// ====================================================================== Market tab sections

class MarketHomeViewModel(private val repo: MarketRepository, private val cache: OfflineCache) : ViewModel() {
    data class State(
        val businesses: List<Business> = emptyList(),
        val offers: List<Offer> = emptyList(),
        val loading: Boolean = true,
        val error: String? = null,
    ) {
        /** Groups with a business in them, in the Market's order. */
        val groups get() = businesses.groupBy { it.group }.toSortedMap()
    }

    private val _state = MutableStateFlow(
        cache.read<List<Business>>("businesses").let { saved ->
            State(businesses = saved.orEmpty(), offers = cache.read<List<Offer>>("offers").orEmpty().filter { it.isLive() }, loading = saved == null)
        }
    )
    val state: StateFlow<State> = _state.asStateFlow()

    init {
        load()
        viewModelScope.launch {
            repo.changes.collect { c -> if (c !is MarketChange.OrderChanged) load() }
        }
    }

    fun load() {
        viewModelScope.launch {
            val b = attempt({ m -> _state.update { it.copy(error = m) } }) { repo.businesses() }
            val o = attempt({ }) { repo.liveOffers() }
            if (b != null) cache.write("businesses", b)
            if (o != null) cache.write("offers", o)
            _state.update { it.copy(businesses = b ?: it.businesses, offers = o ?: it.offers, loading = false, error = if (b != null) null else it.error) }
        }
    }
}

// ====================================================================== business page + cart

class BusinessViewModel(private val id: String, private val repo: MarketRepository, private val cache: OfflineCache) : ViewModel() {
    @kotlinx.serialization.Serializable
    private data class Saved(val business: Business, val items: List<BusinessItem>, val offers: List<Offer>)

    data class State(
        val business: Business? = null,
        val items: List<BusinessItem> = emptyList(),
        val offers: List<Offer> = emptyList(),
        val cart: Map<String, Int> = emptyMap(),
        val note: String = "",
        val loading: Boolean = true,
        /** Showing the saved copy: the server couldn't be reached. */
        val offline: Boolean = false,
        val placing: Boolean = false,
        val gone: Boolean = false,
        val message: String? = null,
        val placedOrderId: String? = null,
    ) {
        val cartCount get() = cart.values.sum()
        val cartTotal get() = cart.entries.sumOf { (id, q) -> (items.firstOrNull { it.id == id }?.price ?: 0.0) * q }
        val sections: List<Pair<String, List<BusinessItem>>>
            get() = items.groupBy { it.section?.takeIf { s -> s.isNotBlank() } ?: "More" }.toList()
    }

    private val key = "business-$id"
    private val _state = MutableStateFlow(
        cache.read<Saved>(key)?.let { State(business = it.business, items = it.items, offers = it.offers.filter { o -> o.isLive() }, loading = false) } ?: State()
    )
    val state: StateFlow<State> = _state.asStateFlow()
    val myId get() = repo.myId
    val isOwner get() = _state.value.business?.ownerId == repo.myId

    init {
        load()
        viewModelScope.launch {
            repo.changes.collect { c ->
                when (c) {
                    is MarketChange.BusinessSaved -> if (c.id == id) load()
                    is MarketChange.BusinessDeleted -> if (c.id == id) _state.update { it.copy(gone = true) }
                    is MarketChange.ItemsChanged -> if (c.businessId == id) load()
                    is MarketChange.OffersChanged -> if (c.businessId == id) load()
                    else -> Unit
                }
            }
        }
    }

    fun load() {
        viewModelScope.launch {
            var failed = false
            val err: (String) -> Unit = { m ->
                failed = true
                // With something on screen the "no connection" strip says it; otherwise say it in words.
                _state.update { if (it.business != null) it.copy(offline = true) else it.copy(message = m) }
            }
            val b = attempt(err) { repo.business(id) }
            if (b == null) {
                // Taken off the app, or never loaded: close the page. No signal: stay with the saved copy.
                if (!failed) cache.remove(key)
                _state.update { it.copy(loading = false, gone = !failed || it.business == null) }
                return@launch
            }
            val owner = b.ownerId == repo.myId
            val items = attempt(err) { repo.items(id) } ?: _state.value.items
            val offers = attempt(err) { repo.offersFor(id, includeEnded = owner) } ?: _state.value.offers
            if (!failed) { cache.write(key, Saved(b, items, offers)); _state.update { it.copy(offline = false) } }
            _state.update { s ->
                // Drop anything from the cart that's sold out or gone.
                val ok = items.filter { it.available }.map { it.id }.toSet()
                s.copy(business = b, items = items, offers = offers, loading = false, cart = s.cart.filterKeys { it in ok })
            }
        }
    }

    fun add(item: BusinessItem) = _state.update { s ->
        val q = (s.cart[item.id] ?: 0) + 1
        if (q > 50) s else s.copy(cart = s.cart + (item.id to q))
    }

    fun remove(item: BusinessItem) = _state.update { s ->
        val q = (s.cart[item.id] ?: 0) - 1
        s.copy(cart = if (q <= 0) s.cart - item.id else s.cart + (item.id to q))
    }

    fun onNote(v: String) = _state.update { it.copy(note = v.take(300)) }

    fun placeOrder() {
        val s = _state.value
        if (s.cart.isEmpty() || s.placing) return
        _state.update { it.copy(placing = true) }
        viewModelScope.launch {
            val orderId = attempt({ m -> _state.update { it.copy(message = m) } }) { repo.placeOrder(id, s.cart, s.note) }
            _state.update {
                if (orderId != null) it.copy(placing = false, cart = emptyMap(), note = "", placedOrderId = orderId)
                else it.copy(placing = false)
            }
            if (orderId == null) load()   // prices or availability may have changed
        }
    }

    fun orderOpened() = _state.update { it.copy(placedOrderId = null) }

    fun toggleAvailable(item: BusinessItem) = run("Updated") { repo.setAvailable(item, !item.available) }
    fun deleteItem(item: BusinessItem) = run("${item.name} removed") { repo.deleteItem(item) }
    fun deleteOffer(offer: Offer) = run("Offer removed") { repo.deleteOffer(offer) }
    fun setVerified(v: Boolean) = run(if (v) "Marked as verified" else "Verified tick removed") { repo.setVerified(id, v) }
    fun setAcceptsOrders(v: Boolean) = run(if (v) "Taking orders again" else "Orders paused") { repo.setAcceptsOrders(id, v) }
    fun deleteBusiness() = run("Business removed") { repo.deleteBusiness(id) }
    fun report(type: String, targetId: String, reason: String) = run("Thanks. A moderator will look at it.") { repo.report(type, targetId, reason) }

    private fun run(done: String, block: suspend () -> Unit) {
        viewModelScope.launch {
            val ok = attempt({ m -> _state.update { it.copy(message = m) } }) { block(); true }
            if (ok == true) _state.update { it.copy(message = done) }
        }
    }

    fun messageShown() = _state.update { it.copy(message = null) }
}

// ====================================================================== business editor

class EditBusinessViewModel(private val id: String?, private val repo: MarketRepository) : ViewModel() {
    data class State(
        val category: com.minicoy.connect.data.model.BusinessCategory? = null,
        val name: String = "",
        val village: String? = null,
        val about: String = "",
        val phone: String = "",
        val whatsapp: String = "",
        val opensAt: LocalTime? = null,
        val closesAt: LocalTime? = null,
        val closedDays: Set<Int> = emptySet(),
        val photos: List<String> = emptyList(),
        val acceptsOrders: Boolean = true,
        val loading: Boolean = false,
        val uploading: Boolean = false,
        val saving: Boolean = false,
        val error: String? = null,
        val savedId: String? = null,
    ) {
        val takesOrders get() = category?.takesOrders == true
        val canSave get() = category != null && name.trim().length >= 2 && !uploading && !saving
    }

    private val _state = MutableStateFlow(State(loading = id != null))
    val state: StateFlow<State> = _state.asStateFlow()
    private val original = mutableSetOf<String>()
    private val uploaded = mutableListOf<String>()

    init {
        if (id != null) viewModelScope.launch {
            val b = attempt({ m -> _state.update { it.copy(error = m) } }) { repo.business(id) }
            if (b != null) {
                original += b.photos
                _state.update {
                    it.copy(
                        // Added before there were categories: a restaurant is one; a shop is asked which kind.
                        category = com.minicoy.connect.data.model.Categories.of(b.category ?: if (b.isRestaurant) "restaurant" else null), name = b.name, village = b.village, about = b.about.orEmpty(),
                        phone = b.phone.orEmpty(), whatsapp = b.whatsapp.orEmpty(),
                        opensAt = b.opensAt?.let(Business::parseTime), closesAt = b.closesAt?.let(Business::parseTime),
                        closedDays = b.closedDays.toSet(), photos = b.photos, acceptsOrders = b.acceptsOrders, loading = false,
                    )
                }
            } else _state.update { it.copy(loading = false) }
        }
    }

    fun onCategory(v: com.minicoy.connect.data.model.BusinessCategory?) = _state.update { it.copy(category = v, error = null) }
    fun onName(v: String) = _state.update { it.copy(name = v.take(80), error = null) }
    fun onVillage(v: String) = _state.update { it.copy(village = v) }
    fun onAbout(v: String) = _state.update { it.copy(about = v.take(1000)) }
    fun onPhone(v: String) = _state.update { it.copy(phone = v.filter { c -> c.isDigit() || c == '+' || c == ' ' }.take(16)) }
    fun onWhatsapp(v: String) = _state.update { it.copy(whatsapp = v.filter { c -> c.isDigit() || c == '+' || c == ' ' }.take(16)) }
    fun onOpens(v: LocalTime?) = _state.update { it.copy(opensAt = v) }
    fun onCloses(v: LocalTime?) = _state.update { it.copy(closesAt = v) }
    fun toggleDay(d: Int) = _state.update { it.copy(closedDays = if (d in it.closedDays) it.closedDays - d else it.closedDays + d) }
    fun onAcceptsOrders(v: Boolean) = _state.update { it.copy(acceptsOrders = v) }

    fun addPhoto(context: Context, uri: Uri) {
        if (_state.value.photos.size >= 6) return
        _state.update { it.copy(uploading = true) }
        viewModelScope.launch {
            val url = attempt({ m -> _state.update { it.copy(error = m) } }) {
                repo.uploadPhoto(ImageCompressor.compress(context.applicationContext, uri, maxSide = 1280), "business")
            }
            if (url != null) uploaded += url
            _state.update { it.copy(uploading = false, photos = if (url != null) it.photos + url else it.photos) }
        }
    }

    fun removePhoto(url: String) {
        _state.update { it.copy(photos = it.photos - url) }
        // A photo uploaded in this visit and removed again is deleted now; saved ones go when the change is saved.
        if (url in uploaded) { uploaded -= url; viewModelScope.launch { repo.discardPhoto(url) } }
    }

    fun makeCover(url: String) = _state.update { it.copy(photos = listOf(url) + (it.photos - url)) }

    fun save() {
        val s = _state.value
        if (!s.canSave) return
        if (s.phone.isBlank() && s.whatsapp.isBlank()) { _state.update { it.copy(error = "Add a phone or WhatsApp number so customers can reach you.") }; return }
        _state.update { it.copy(saving = true, error = null) }
        viewModelScope.launch {
            val saved = attempt({ m -> _state.update { it.copy(error = m) } }) {
                repo.saveBusiness(
                    id,
                    BusinessInput(
                        kind = if (s.takesOrders) "restaurant" else "shop", category = s.category!!.key, name = s.name.trim(), village = s.village, about = s.about.trim().ifEmpty { null },
                        phone = s.phone.trim().ifEmpty { null }, whatsapp = s.whatsapp.trim().ifEmpty { null },
                        opensAt = s.opensAt?.toString(), closesAt = s.closesAt?.toString(),
                        closedDays = s.closedDays.sorted(), photos = s.photos,
                        acceptsOrders = s.takesOrders && s.acceptsOrders,
                    ),
                )
            }
            uploaded.clear()
            _state.update { it.copy(saving = false, savedId = saved?.id) }
        }
    }

    /** Leaving without saving: delete photos uploaded in this visit. */
    override fun onCleared() {
        if (_state.value.savedId == null && uploaded.isNotEmpty()) {
            val toDrop = uploaded.toList()
            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch { toDrop.forEach { repo.discardPhoto(it) } }
        }
    }
}

// ====================================================================== item editor

class EditItemViewModel(private val businessId: String, private val itemId: String?, private val repo: MarketRepository) : ViewModel() {
    data class State(
        val name: String = "",
        val price: String = "",
        val unit: String = "",
        val section: String = "",
        val description: String = "",
        val photo: String? = null,
        val available: Boolean = true,
        val sections: List<String> = emptyList(),
        val restaurant: Boolean = true,
        val uploading: Boolean = false,
        val saving: Boolean = false,
        val error: String? = null,
        val saved: Boolean = false,
    ) {
        val priceValue get() = price.toDoubleOrNull()
        val canSave get() = name.isNotBlank() && priceValue != null && priceValue!! >= 0 && !uploading && !saving
    }

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()
    private var uploadedNow: String? = null

    init {
        viewModelScope.launch {
            val b = attempt({ }) { repo.business(businessId) }
            val items = attempt({ }) { repo.items(businessId) } ?: emptyList()
            val it0 = items.firstOrNull { it.id == itemId }
            _state.update { s ->
                s.copy(
                    restaurant = b?.isRestaurant ?: true,
                    sections = items.mapNotNull { it.section?.takeIf { x -> x.isNotBlank() } }.distinct(),
                    name = it0?.name ?: s.name,
                    price = it0?.price?.let { p -> if (p % 1.0 == 0.0) p.toLong().toString() else p.toString() } ?: s.price,
                    unit = it0?.unit ?: s.unit, section = it0?.section ?: s.section,
                    description = it0?.description ?: s.description, photo = it0?.photoUrl, available = it0?.available ?: true,
                )
            }
        }
    }

    fun onName(v: String) = _state.update { it.copy(name = v.take(80), error = null) }
    fun onPrice(v: String) = _state.update { it.copy(price = v.filter { c -> c.isDigit() || c == '.' }.take(9)) }
    fun onUnit(v: String) = _state.update { it.copy(unit = v.take(20)) }
    fun onSection(v: String) = _state.update { it.copy(section = v.take(40)) }
    fun onDescription(v: String) = _state.update { it.copy(description = v.take(300)) }
    fun onAvailable(v: Boolean) = _state.update { it.copy(available = v) }

    fun setPhoto(context: Context, uri: Uri) {
        _state.update { it.copy(uploading = true) }
        viewModelScope.launch {
            val url = attempt({ m -> _state.update { it.copy(error = m) } }) {
                repo.uploadPhoto(ImageCompressor.compress(context.applicationContext, uri, maxSide = 1080), "item")
            }
            if (url != null) { uploadedNow?.let { old -> launch { repo.discardPhoto(old) } }; uploadedNow = url }
            _state.update { it.copy(uploading = false, photo = url ?: it.photo) }
        }
    }

    fun removePhoto() {
        if (_state.value.photo == uploadedNow) uploadedNow?.let { u -> viewModelScope.launch { repo.discardPhoto(u) } }
        uploadedNow = null
        _state.update { it.copy(photo = null) }
    }

    fun save() {
        val s = _state.value
        if (!s.canSave) return
        _state.update { it.copy(saving = true, error = null) }
        viewModelScope.launch {
            val ok = attempt({ m -> _state.update { it.copy(error = m) } }) {
                repo.saveItem(
                    itemId,
                    ItemInput(businessId, s.name.trim(), s.description.trim().ifEmpty { null }, s.priceValue!!,
                        s.unit.trim().ifEmpty { null }, s.section.trim().ifEmpty { null }, s.photo, s.available),
                ); true
            }
            if (ok == true) uploadedNow = null
            _state.update { it.copy(saving = false, saved = ok == true) }
        }
    }

    override fun onCleared() {
        val u = uploadedNow
        if (!_state.value.saved && u != null) kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch { repo.discardPhoto(u) }
    }
}

// ====================================================================== offer editor

class EditOfferViewModel(private val businessId: String, private val offerId: String?, private val repo: MarketRepository) : ViewModel() {
    data class State(
        val title: String = "",
        val badge: String = "",
        val details: String = "",
        val photo: String? = null,
        val endsOn: LocalDate = LocalDate.now().plusDays(7),
        val uploading: Boolean = false,
        val saving: Boolean = false,
        val error: String? = null,
        val saved: Boolean = false,
    ) {
        val canSave get() = title.trim().length >= 2 && !uploading && !saving
    }

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()
    private var uploadedNow: String? = null

    init {
        if (offerId != null) viewModelScope.launch {
            val o = attempt({ }) { repo.offersFor(businessId, includeEnded = true).firstOrNull { it.id == offerId } }
            if (o != null) _state.update {
                it.copy(
                    title = o.title, badge = o.badge.orEmpty(), details = o.details.orEmpty(), photo = o.photoUrl,
                    endsOn = runCatching { java.time.OffsetDateTime.parse(o.endsAt).atZoneSameInstant(com.minicoy.connect.data.model.IslandZone).toLocalDate() }
                        .getOrDefault(it.endsOn),
                )
            }
        }
    }

    fun onTitle(v: String) = _state.update { it.copy(title = v.take(80), error = null) }
    fun onBadge(v: String) = _state.update { it.copy(badge = v.take(24)) }
    fun onDetails(v: String) = _state.update { it.copy(details = v.take(500)) }
    fun onEnds(v: LocalDate) = _state.update { it.copy(endsOn = v) }

    fun setPhoto(context: Context, uri: Uri) {
        _state.update { it.copy(uploading = true) }
        viewModelScope.launch {
            val url = attempt({ m -> _state.update { it.copy(error = m) } }) {
                repo.uploadPhoto(ImageCompressor.compress(context.applicationContext, uri, maxSide = 1080), "offer")
            }
            if (url != null) { uploadedNow?.let { old -> launch { repo.discardPhoto(old) } }; uploadedNow = url }
            _state.update { it.copy(uploading = false, photo = url ?: it.photo) }
        }
    }

    fun removePhoto() {
        if (_state.value.photo == uploadedNow) uploadedNow?.let { u -> viewModelScope.launch { repo.discardPhoto(u) } }
        uploadedNow = null
        _state.update { it.copy(photo = null) }
    }

    fun save() {
        val s = _state.value
        if (!s.canSave) return
        val today = LocalDate.now(com.minicoy.connect.data.model.IslandZone)
        if (s.endsOn.isBefore(today)) { _state.update { it.copy(error = "Pick an end date from today onwards.") }; return }
        if (s.endsOn.isAfter(today.plusDays(89))) { _state.update { it.copy(error = "Offers can run for up to 90 days.") }; return }
        _state.update { it.copy(saving = true, error = null) }
        // The offer ends at the close of the chosen day, island time.
        val ends = s.endsOn.atTime(23, 59).atZone(com.minicoy.connect.data.model.IslandZone).withZoneSameInstant(ZoneOffset.UTC).toOffsetDateTime().toString()
        viewModelScope.launch {
            val ok = attempt({ m -> _state.update { it.copy(error = m) } }) {
                repo.saveOffer(offerId, OfferInput(businessId, s.title.trim(), s.details.trim().ifEmpty { null }, s.badge.trim().ifEmpty { null }, s.photo, ends)); true
            }
            if (ok == true) uploadedNow = null
            _state.update { it.copy(saving = false, saved = ok == true) }
        }
    }

    override fun onCleared() {
        val u = uploadedNow
        if (!_state.value.saved && u != null) kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch { repo.discardPhoto(u) }
    }
}

// ====================================================================== orders

/** One order, kept live: the status updates as the restaurant works on it. */
class OrderViewModel(private val orderId: String, private val repo: MarketRepository) : ViewModel() {
    data class State(val order: Order? = null, val loading: Boolean = true, val busy: Boolean = false, val message: String? = null)

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()
    val myId get() = repo.myId

    init {
        load()
        viewModelScope.launch { repo.liveOrderIds.collect { if (it == null || it == orderId) load() } }
        // Fallback when the live link drops: check again every 30 s while the screen is open.
        viewModelScope.launch { while (true) { delay(30_000); repo.awaitFront(); if (_state.value.order?.state?.open == true) load() } }
    }

    fun load() {
        viewModelScope.launch {
            val o = attempt({ m -> _state.update { it.copy(message = m) } }) { repo.order(orderId) }
            _state.update { it.copy(order = o ?: it.order, loading = false) }
        }
    }

    fun setStatus(status: String, reason: String? = null) {
        _state.update { it.copy(busy = true) }
        viewModelScope.launch {
            attempt({ m -> _state.update { it.copy(message = m) } }) { repo.setOrderStatus(orderId, status, reason) }
            _state.update { it.copy(busy = false) }
            load()
        }
    }

    fun messageShown() = _state.update { it.copy(message = null) }
}

/** My orders (businessId = null) or the orders for one of my restaurants. */
class OrderListViewModel(private val businessId: String?, private val repo: MarketRepository) : ViewModel() {
    data class State(val orders: List<Order> = emptyList(), val loading: Boolean = true, val refreshing: Boolean = false,
                     val busy: Set<String> = emptySet(), val message: String? = null)

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()
    private var pending: Job? = null

    init {
        load()
        viewModelScope.launch {
            repo.liveOrderIds.collect {
                // A few changes can arrive together: reload once.
                pending?.cancel()
                pending = launch { delay(300); load() }
            }
        }
        viewModelScope.launch { repo.changes.collect { if (it is MarketChange.OrderChanged) load() } }
    }

    fun load(refresh: Boolean = false) {
        if (refresh) _state.update { it.copy(refreshing = true) }
        viewModelScope.launch {
            val list = attempt({ m -> _state.update { it.copy(message = m) } }) {
                if (businessId == null) repo.myOrders() else repo.businessOrders(businessId)
            }
            _state.update { it.copy(orders = list ?: it.orders, loading = false, refreshing = false) }
        }
    }

    fun setStatus(order: Order, status: String, reason: String? = null) {
        _state.update { it.copy(busy = it.busy + order.id) }
        viewModelScope.launch {
            attempt({ m -> _state.update { it.copy(message = m) } }) { repo.setOrderStatus(order.id, status, reason) }
            _state.update { it.copy(busy = it.busy - order.id) }
            load()
        }
    }

    fun messageShown() = _state.update { it.copy(message = null) }
}

/** The businesses I own, with how many orders are waiting at each. */
class MyBusinessViewModel(private val repo: MarketRepository) : ViewModel() {
    data class State(val businesses: List<Business> = emptyList(), val waiting: Map<String, Int> = emptyMap(), val loading: Boolean = true, val message: String? = null)

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    init {
        load()
        viewModelScope.launch { repo.changes.collect { load() } }
        viewModelScope.launch { repo.liveOrderIds.collect { load() } }
    }

    fun load() {
        viewModelScope.launch {
            val mine = attempt({ m -> _state.update { it.copy(message = m) } }) { repo.myBusinesses() } ?: return@launch
            val waiting = mine.filter { it.isRestaurant }.associate { b ->
                b.id to (attempt({ }) { repo.businessOrders(b.id).count { it.status == "placed" } } ?: 0)
            }
            _state.update { it.copy(businesses = mine, waiting = waiting, loading = false) }
        }
    }
}
