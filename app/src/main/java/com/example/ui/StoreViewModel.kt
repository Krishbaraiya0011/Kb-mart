package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.CartItem
import com.example.data.Order
import com.example.data.OrderLineItem
import com.example.data.OrderStatus
import com.example.data.Product
import com.example.data.StoreConfig
import com.example.data.StoreRepository
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.data.friendlyFirestoreMessage
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface StoreEvent {
    data class Snackbar(val message: String) : StoreEvent
    data class LaunchWhatsAppOrder(val order: Order, val storeConfig: StoreConfig) : StoreEvent
}

class StoreViewModel(
    private val repository: StoreRepository,
    val currentUserId: String,
    val currentUserEmail: String,
    val isOwner: Boolean,
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedCategory = MutableStateFlow("All")
    val selectedCategory: StateFlow<String> = _selectedCategory.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _events = MutableSharedFlow<StoreEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<StoreEvent> = _events.asSharedFlow()

    val storeConfig: StateFlow<StoreConfig> = repository.observeStoreConfig()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = StoreConfig(),
        )

    val productsState: StateFlow<UiState<List<Product>>> = repository.observeProducts(isAdmin = isOwner)
        .map<List<Product>, UiState<List<Product>>> { UiState.Success(it) }
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            val rootError = fsError ?: error
            Log.w(TAG, "Error observing products", rootError)
            emit(UiState.Error(friendlyFirestoreMessage(rootError)))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading,
        )

    val filteredProducts: StateFlow<UiState<List<Product>>> = combine(
        productsState,
        _searchQuery,
        _selectedCategory,
    ) { state, query, category ->
        when (state) {
            is UiState.Loading -> UiState.Loading
            is UiState.Error -> state
            is UiState.Success -> {
                val q = query.trim().lowercase()
                val visible = state.data.filter { product ->
                    val activeCheck = product.active
                    val catMatch = category == "All" || product.category.equals(category, ignoreCase = true)
                    val queryMatch = q.isBlank() ||
                        product.title.lowercase().contains(q) ||
                        product.category.lowercase().contains(q) ||
                        product.description.lowercase().contains(q)
                    activeCheck && catMatch && queryMatch
                }
                UiState.Success(visible)
            }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = UiState.Loading,
    )

    val ordersState: StateFlow<UiState<List<Order>>> = repository.observeOrders(
        userId = currentUserId,
        isAdmin = isOwner,
    )
        .map<List<Order>, UiState<List<Order>>> { UiState.Success(it) }
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            val rootError = fsError ?: error
            Log.w(TAG, "Error observing orders", rootError)
            emit(UiState.Error(friendlyFirestoreMessage(rootError)))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading,
        )

    val cartItems: StateFlow<List<CartItem>> = repository.observeCart(currentUserId)
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            Log.w(TAG, "Error observing cart", fsError ?: error)
            emit(emptyList())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = emptyList(),
        )

    val wishlistIds: StateFlow<Set<String>> = repository.observeWishlistIds(currentUserId)
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            Log.w(TAG, "Error observing wishlist", fsError ?: error)
            emit(emptySet())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = emptySet(),
        )

    val userProfile: StateFlow<UserProfile> = repository.observeUserProfile(currentUserId)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UserProfile(),
        )

    val cartCount: StateFlow<Int> = cartItems
        .map { list -> list.sumOf { it.qty.toInt() } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), 0)

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setSelectedCategory(category: String) {
        _selectedCategory.value = category
    }

    fun computeDeliveryCharge(subtotal: Long, allFreeDelivery: Boolean, config: StoreConfig): Long {
        if (subtotal <= 0L) return 0L
        if (allFreeDelivery) return 0L
        if (config.freeDeliveryAbove > 0L && subtotal >= config.freeDeliveryAbove) return 0L
        return config.deliveryCharge
    }

    // ---- Shopper Actions ----

    fun addToCart(product: Product, size: String, qty: Long = 1L, onDone: (() -> Unit)? = null) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.addToCart(product, size, qty)
            _isBusy.value = false
            result.onSuccess {
                _events.emit(StoreEvent.Snackbar("Added ${product.title.take(24)} to cart"))
                onDone?.invoke()
            }.onFailure { err ->
                _events.emit(StoreEvent.Snackbar(friendlyFirestoreMessage(err)))
            }
        }
    }

    fun updateCartQty(cartItemId: String, newQty: Long) {
        viewModelScope.launch {
            repository.updateCartQty(cartItemId, newQty).onFailure { err ->
                _events.emit(StoreEvent.Snackbar(friendlyFirestoreMessage(err)))
            }
        }
    }

    fun removeFromCart(cartItemId: String) {
        viewModelScope.launch {
            repository.removeFromCart(cartItemId).onFailure { err ->
                _events.emit(StoreEvent.Snackbar(friendlyFirestoreMessage(err)))
            }
        }
    }

    fun toggleWishlist(productId: String) {
        val currentlyWishlisted = productId in wishlistIds.value
        viewModelScope.launch {
            repository.toggleWishlist(productId, currentlyWishlisted).onFailure { err ->
                _events.emit(StoreEvent.Snackbar(friendlyFirestoreMessage(err)))
            }
        }
    }

    fun saveUserProfile(profile: UserProfile, showToast: Boolean = true) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.saveUserProfile(profile)
            _isBusy.value = false
            if (showToast) {
                res.onSuccess {
                    _events.emit(StoreEvent.Snackbar("Delivery details saved"))
                }.onFailure { err ->
                    _events.emit(StoreEvent.Snackbar(friendlyFirestoreMessage(err)))
                }
            }
        }
    }

    fun placeOrderAndDispatchWhatsApp(
        customerName: String,
        customerPhone: String,
        deliveryAddress: String,
        pincode: String,
        note: String,
        paymentMethod: String,
        itemsOverride: List<OrderLineItem>? = null,
        deliveryCharge: Long,
        onOrderCreated: (Order) -> Unit = {},
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val lineItems = itemsOverride ?: cartItems.value.map {
                OrderLineItem(
                    productId = it.productId,
                    title = it.title,
                    size = it.size,
                    qty = it.qty,
                    unitPrice = it.price,
                )
            }
            val result = repository.placeOrder(
                customerName = customerName,
                customerPhone = customerPhone,
                deliveryAddress = deliveryAddress,
                pincode = pincode,
                note = note,
                paymentMethod = paymentMethod,
                lineItems = lineItems,
                deliveryCharge = deliveryCharge,
            )
            result.onSuccess { order ->
                // Save delivery address for faster next checkout
                repository.saveUserProfile(
                    UserProfile(
                        fullName = customerName,
                        phone = customerPhone,
                        address = deliveryAddress,
                        pincode = pincode,
                    )
                )
                if (itemsOverride == null) {
                    repository.clearCart(cartItems.value)
                }
                _isBusy.value = false
                onOrderCreated(order)
                _events.emit(StoreEvent.LaunchWhatsAppOrder(order, storeConfig.value))
            }.onFailure { err ->
                _isBusy.value = false
                _events.emit(StoreEvent.Snackbar(friendlyFirestoreMessage(err)))
            }
        }
    }

    fun markOrderWhatsappSent(orderId: String) {
        viewModelScope.launch {
            repository.markOrderWhatsappSent(orderId)
        }
    }

    fun cancelOrder(orderId: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.updateOrderStatus(orderId, OrderStatus.CANCELLED)
            _isBusy.value = false
            res.onSuccess {
                _events.emit(StoreEvent.Snackbar("Order cancelled"))
            }.onFailure { err ->
                _events.emit(StoreEvent.Snackbar(friendlyFirestoreMessage(err)))
            }
        }
    }

    // ---- Admin / Owner Actions ----

    fun saveProduct(
        editingProductId: String?,
        title: String,
        description: String,
        category: String,
        price: Long,
        mrp: Long,
        imageUrl: String,
        sizes: List<String>,
        stockCount: Long,
        rating: Double,
        active: Boolean,
        freeDelivery: Boolean,
        onSuccess: () -> Unit,
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = if (editingProductId.isNullOrBlank()) {
                repository.addProduct(
                    title = title,
                    description = description,
                    category = category,
                    price = price,
                    mrp = mrp,
                    imageUrl = imageUrl,
                    sizes = sizes,
                    stockCount = stockCount,
                    rating = rating,
                    active = active,
                    freeDelivery = freeDelivery,
                ).map { }
            } else {
                repository.updateProduct(
                    productId = editingProductId,
                    title = title,
                    description = description,
                    category = category,
                    price = price,
                    mrp = mrp,
                    imageUrl = imageUrl,
                    sizes = sizes,
                    stockCount = stockCount,
                    rating = rating,
                    active = active,
                    freeDelivery = freeDelivery,
                )
            }
            _isBusy.value = false
            res.onSuccess {
                _events.emit(
                    StoreEvent.Snackbar(
                        if (editingProductId.isNullOrBlank()) "Product added to KB Mart!" else "Product updated"
                    )
                )
                onSuccess()
            }.onFailure { err ->
                _events.emit(StoreEvent.Snackbar(friendlyFirestoreMessage(err)))
            }
        }
    }

    fun toggleProductActive(productId: String, active: Boolean) {
        viewModelScope.launch {
            repository.toggleProductActive(productId, active).onSuccess {
                _events.emit(StoreEvent.Snackbar(if (active) "Product is now live" else "Product hidden from shoppers"))
            }.onFailure { err ->
                _events.emit(StoreEvent.Snackbar(friendlyFirestoreMessage(err)))
            }
        }
    }

    fun deleteProduct(productId: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.deleteProduct(productId)
            _isBusy.value = false
            res.onSuccess {
                _events.emit(StoreEvent.Snackbar("Product deleted"))
            }.onFailure { err ->
                _events.emit(StoreEvent.Snackbar(friendlyFirestoreMessage(err)))
            }
        }
    }

    fun seedStarterCatalog() {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.seedStarterCatalog()
            _isBusy.value = false
            res.onSuccess {
                _events.emit(StoreEvent.Snackbar("3 starter products added!"))
            }.onFailure { err ->
                _events.emit(StoreEvent.Snackbar(friendlyFirestoreMessage(err)))
            }
        }
    }

    fun updateOrderStatus(orderId: String, status: OrderStatus) {
        viewModelScope.launch {
            repository.updateOrderStatus(orderId, status).onSuccess {
                _events.emit(StoreEvent.Snackbar("Order marked ${status.label}"))
            }.onFailure { err ->
                _events.emit(StoreEvent.Snackbar(friendlyFirestoreMessage(err)))
            }
        }
    }

    fun saveStoreConfig(config: StoreConfig) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.saveStoreConfig(config)
            _isBusy.value = false
            res.onSuccess {
                _events.emit(StoreEvent.Snackbar("Store settings updated"))
            }.onFailure { err ->
                _events.emit(StoreEvent.Snackbar(friendlyFirestoreMessage(err)))
            }
        }
    }

    private companion object {
        const val TAG = "StoreVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
