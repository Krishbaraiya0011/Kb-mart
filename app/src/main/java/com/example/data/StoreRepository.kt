package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlin.random.Random

class StoreRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing KB Mart.")

    // ---- Store Config ----

    fun observeStoreConfig(): Flow<StoreConfig> =
        db.collection("store_config").document(STORE_CONFIG_DOC_ID)
            .snapshots()
            .map { snap ->
                snap.toObject(StoreConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: StoreConfig()
            }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                if (auth.currentUser != null && fsErr != null) {
                    handleFirestoreError(fsErr, OperationType.GET, "store_config/$STORE_CONFIG_DOC_ID")
                }
                emit(StoreConfig())
            }

    suspend fun saveStoreConfig(config: StoreConfig): Result<Unit> {
        val docPath = "store_config/$STORE_CONFIG_DOC_ID"
        return try {
            requireUserId()
            val cleanPhone = config.whatsappNumber.filter { it.isDigit() }
            require(cleanPhone.length in 10..15) { "Enter a valid 10-digit WhatsApp number." }
            val cleanCc = config.countryCode.filter { it.isDigit() }.ifBlank { DEFAULT_COUNTRY_CODE }.take(4)
            val cleanName = config.storeName.trim().ifBlank { "KB Mart" }.take(60)
            val payload = mapOf(
                "storeName" to cleanName,
                "whatsappNumber" to cleanPhone,
                "countryCode" to cleanCc,
                "tagline" to config.tagline.trim().take(120),
                "announcement" to config.announcement.trim().take(160),
                "deliveryCharge" to config.deliveryCharge.coerceIn(0L, 10_000L),
                "freeDeliveryAbove" to config.freeDeliveryAbove.coerceIn(0L, 100_000L),
                "codEnabled" to config.codEnabled,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            db.collection("store_config").document(STORE_CONFIG_DOC_ID).set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    // ---- Products ----

    fun observeProducts(isAdmin: Boolean): Flow<List<Product>> = flow {
        val uid = requireUserId()
        val query = if (isAdmin) {
            db.collection("products")
        } else {
            // Mandatory rule alignment: shoppers only query active products
            db.collection("products").whereEqualTo("active", true)
        }
        emitAll(
            query.snapshots()
                .map { snapshot ->
                    snapshot.toObjects(Product::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid && fsErr != null) {
                        handleFirestoreError(fsErr, OperationType.LIST, "products")
                    }
                    throw error
                }
        )
    }

    suspend fun addProduct(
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
    ): Result<String> {
        var docPath = "products"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim()
            require(cleanTitle.length in 2..120) { "Product title must be 2 to 120 characters." }
            require(price in 1L..1_000_000L) { "Price must be at least ₹1." }
            val safeMrp = maxOf(price, mrp).coerceIn(1L, 1_000_000L)
            val safeCategory = if (category in StoreCategories.ALL) category else "Other"
            val safeSizes = sizes.map { it.trim() }.filter { it.isNotBlank() }.take(10)
                .ifEmpty { listOf("Free Size") }
            val safeImage = imageUrl.trim().take(250_000).ifBlank { PresetImages.KURTI }

            val docRef = db.collection("products").document()
            docPath = docRef.path
            val payload = mapOf(
                "title" to cleanTitle,
                "description" to description.trim().take(1000),
                "category" to safeCategory,
                "price" to price,
                "mrp" to safeMrp,
                "imageUrl" to safeImage,
                "sizes" to safeSizes,
                "stockCount" to stockCount.coerceIn(0L, 100_000L),
                "rating" to rating.coerceIn(0.0, 5.0),
                "active" to active,
                "freeDelivery" to freeDelivery,
                "createdBy" to uid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateProduct(
        productId: String,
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
    ): Result<Unit> {
        val docPath = "products/$productId"
        return try {
            requireUserId()
            require(productId.isNotBlank()) { "Product ID missing." }
            val cleanTitle = title.trim()
            require(cleanTitle.length in 2..120) { "Product title must be 2 to 120 characters." }
            require(price in 1L..1_000_000L) { "Price must be at least ₹1." }
            val safeMrp = maxOf(price, mrp).coerceIn(1L, 1_000_000L)
            val safeCategory = if (category in StoreCategories.ALL) category else "Other"
            val safeSizes = sizes.map { it.trim() }.filter { it.isNotBlank() }.take(10)
                .ifEmpty { listOf("Free Size") }
            val safeImage = imageUrl.trim().take(250_000).ifBlank { PresetImages.KURTI }

            val updates = mapOf(
                "title" to cleanTitle,
                "description" to description.trim().take(1000),
                "category" to safeCategory,
                "price" to price,
                "mrp" to safeMrp,
                "imageUrl" to safeImage,
                "sizes" to safeSizes,
                "stockCount" to stockCount.coerceIn(0L, 100_000L),
                "rating" to rating.coerceIn(0.0, 5.0),
                "active" to active,
                "freeDelivery" to freeDelivery,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            db.collection("products").document(productId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleProductActive(productId: String, active: Boolean): Result<Unit> {
        val docPath = "products/$productId"
        return try {
            requireUserId()
            db.collection("products").document(productId).update(
                mapOf(
                    "active" to active,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteProduct(productId: String): Result<Unit> {
        val docPath = "products/$productId"
        return try {
            requireUserId()
            db.collection("products").document(productId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun seedStarterCatalog(): Result<Unit> {
        return try {
            val uid = requireUserId()
            val starters = listOf(
                mapOf(
                    "title" to "Berry Embroidered Cotton Kurti",
                    "description" to "Pure soft cotton kurti with intricate ivory paisley embroidery. Breathable comfort for daily wear & festive occasions.",
                    "category" to "Kurtis",
                    "price" to 449L,
                    "mrp" to 999L,
                    "imageUrl" to PresetImages.KURTI,
                    "sizes" to listOf("S", "M", "L", "XL", "XXL"),
                    "stockCount" to 40L,
                    "rating" to 4.6,
                    "active" to true,
                    "freeDelivery" to true,
                ),
                mapOf(
                    "title" to "Banarasi Zari Silk Saree",
                    "description" to "Rich maroon-magenta woven Banarasi silk saree with antique gold zari border and hand-tied tassels. Matching blouse piece included.",
                    "category" to "Sarees",
                    "price" to 899L,
                    "mrp" to 1999L,
                    "imageUrl" to PresetImages.SAREE,
                    "sizes" to listOf("Free Size"),
                    "stockCount" to 22L,
                    "rating" to 4.8,
                    "active" to true,
                    "freeDelivery" to true,
                ),
                mapOf(
                    "title" to "Antique Gold Jhumka & Watch Combo",
                    "description" to "Festive combo featuring handcrafted gold jhumka earrings, pearl bracelet, and minimalist rose-gold strap analog watch.",
                    "category" to "Jewellery",
                    "price" to 379L,
                    "mrp" to 899L,
                    "imageUrl" to PresetImages.ACCESSORIES,
                    "sizes" to listOf("Free Size"),
                    "stockCount" to 30L,
                    "rating" to 4.5,
                    "active" to true,
                    "freeDelivery" to true,
                ),
            )
            val batch = db.batch()
            starters.forEach { item ->
                val ref = db.collection("products").document()
                val fullPayload = item + mapOf(
                    "createdBy" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                batch.set(ref, fullPayload)
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "products")
            Result.failure(e)
        }
    }

    // ---- Orders ----

    fun observeOrders(userId: String, isAdmin: Boolean): Flow<List<Order>> = flow {
        val uid = requireUserId()
        val query = if (isAdmin) {
            db.collection("orders")
        } else {
            // Mandatory rule alignment: customers only query their own orders
            db.collection("orders").whereEqualTo("userId", userId)
        }
        emitAll(
            query.snapshots()
                .map { snapshot ->
                    snapshot.toObjects(Order::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid && fsErr != null) {
                        handleFirestoreError(fsErr, OperationType.LIST, "orders")
                    }
                    throw error
                }
        )
    }

    suspend fun placeOrder(
        customerName: String,
        customerPhone: String,
        deliveryAddress: String,
        pincode: String,
        note: String,
        paymentMethod: String,
        lineItems: List<OrderLineItem>,
        deliveryCharge: Long,
    ): Result<Order> {
        var docPath = "orders"
        return try {
            val uid = requireUserId()
            val email = auth.currentUser?.email.orEmpty().take(160)
            val cleanName = customerName.trim()
            val cleanPhone = customerPhone.filter { it.isDigit() }
            val cleanAddress = deliveryAddress.trim()
            val cleanPincode = pincode.filter { it.isDigit() }

            require(cleanName.length in 2..80) { "Enter recipient full name." }
            require(cleanPhone.length in 10..15) { "Enter a valid 10-digit mobile number." }
            require(cleanAddress.length in 5..300) { "Enter complete delivery address." }
            require(cleanPincode.length in 6..10) { "Enter a valid 6-digit pincode." }
            require(lineItems.isNotEmpty()) { "Your order must contain at least 1 item." }

            val boundedItems = lineItems.take(25)
            val subtotal = boundedItems.sumOf { it.unitPrice * it.qty }
            val safeDelivery = deliveryCharge.coerceIn(0L, 10_000L)
            val total = subtotal + safeDelivery
            val safePayment = if (paymentMethod == "UPI") "UPI" else "COD"
            val code = "KBM-${Random.nextInt(1000, 9999)}"

            val summary = boundedItems.joinToString("\n") {
                "${it.qty}x ${it.title} (${it.size}) - ₹${it.qty * it.unitPrice}"
            }.take(1000)

            val docRef = db.collection("orders").document()
            docPath = docRef.path
            val itemMaps = boundedItems.map { it.toMap() }
            val payload = mapOf(
                "orderCode" to code,
                "userId" to uid,
                "userEmail" to email,
                "customerName" to cleanName,
                "customerPhone" to cleanPhone,
                "deliveryAddress" to cleanAddress,
                "pincode" to cleanPincode,
                "itemsSummary" to summary,
                "items" to itemMaps,
                "subtotal" to subtotal,
                "deliveryCharge" to safeDelivery,
                "totalAmount" to total,
                "paymentMethod" to safePayment,
                "status" to OrderStatus.PLACED.wireValue,
                "note" to note.trim().take(300),
                "whatsappSent" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            docRef.set(payload).await()

            Result.success(
                Order(
                    id = docRef.id,
                    orderCode = code,
                    userId = uid,
                    userEmail = email,
                    customerName = cleanName,
                    customerPhone = cleanPhone,
                    deliveryAddress = cleanAddress,
                    pincode = cleanPincode,
                    itemsSummary = summary,
                    items = itemMaps,
                    subtotal = subtotal,
                    deliveryCharge = safeDelivery,
                    totalAmount = total,
                    paymentMethod = safePayment,
                    status = OrderStatus.PLACED.wireValue,
                    note = note.trim().take(300),
                    whatsappSent = false,
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun markOrderWhatsappSent(orderId: String): Result<Unit> {
        val docPath = "orders/$orderId"
        return try {
            requireUserId()
            db.collection("orders").document(orderId).update(
                mapOf(
                    "whatsappSent" to true,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateOrderStatus(orderId: String, newStatus: OrderStatus): Result<Unit> {
        val docPath = "orders/$orderId"
        return try {
            requireUserId()
            db.collection("orders").document(orderId).update(
                mapOf(
                    "status" to newStatus.wireValue,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    // ---- Private User Cart ----

    fun observeCart(userId: String): Flow<List<CartItem>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("users").document(userId).collection("cart")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(CartItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid && fsErr != null) {
                        handleFirestoreError(fsErr, OperationType.LIST, "users/$userId/cart")
                    }
                    throw error
                }
        )
    }

    suspend fun addToCart(product: Product, size: String, qty: Long): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/cart"
        return try {
            val uid = requireUserId()
            require(product.id.isNotBlank()) { "Invalid product." }
            val safeSize = size.trim().ifBlank { "Free Size" }.take(30)
            val safeSizeKey = safeSize.replace(Regex("[^a-zA-Z0-9_-]"), "_")
            val cartDocId = "${product.id}_$safeSizeKey".take(128)
            val docRef = db.collection("users").document(uid).collection("cart").document(cartDocId)
            docPath = docRef.path

            val existing = docRef.get().await()
            if (existing.exists()) {
                val oldQty = existing.getLong("qty") ?: 1L
                val nextQty = (oldQty + qty).coerceIn(1L, 20L)
                docRef.update(
                    mapOf(
                        "qty" to nextQty,
                        "price" to product.price,
                        "mrp" to maxOf(product.price, product.mrp),
                        "title" to product.title.take(120),
                        "imageUrl" to product.imageUrl.take(250_000),
                        "freeDelivery" to product.freeDelivery,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                val payload = mapOf(
                    "productId" to product.id,
                    "title" to product.title.take(120),
                    "price" to product.price,
                    "mrp" to maxOf(product.price, product.mrp),
                    "size" to safeSize,
                    "qty" to qty.coerceIn(1L, 20L),
                    "imageUrl" to product.imageUrl.take(250_000),
                    "freeDelivery" to product.freeDelivery,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateCartQty(cartItemId: String, qty: Long): Result<Unit> {
        val uid = auth.currentUser?.uid
        val docPath = "users/${uid ?: "unauthenticated"}/cart/$cartItemId"
        return try {
            val activeUid = requireUserId()
            if (qty <= 0L) {
                db.collection("users").document(activeUid).collection("cart").document(cartItemId).delete().await()
            } else {
                db.collection("users").document(activeUid).collection("cart").document(cartItemId).update(
                    mapOf(
                        "qty" to qty.coerceIn(1L, 20L),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun removeFromCart(cartItemId: String): Result<Unit> {
        val docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/cart/$cartItemId"
        return try {
            val uid = requireUserId()
            db.collection("users").document(uid).collection("cart").document(cartItemId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun clearCart(cartItems: List<CartItem>): Result<Unit> {
        return try {
            val uid = requireUserId()
            if (cartItems.isEmpty()) return Result.success(Unit)
            val batch = db.batch()
            val col = db.collection("users").document(uid).collection("cart")
            cartItems.forEach { item ->
                if (item.id.isNotBlank()) batch.delete(col.document(item.id))
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "users/${auth.currentUser?.uid}/cart")
            Result.failure(e)
        }
    }

    // ---- Private User Wishlist ----

    fun observeWishlistIds(userId: String): Flow<Set<String>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("users").document(userId).collection("wishlist")
                .snapshots()
                .map { snapshot -> snapshot.documents.map { it.id }.toSet() }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid && fsErr != null) {
                        handleFirestoreError(fsErr, OperationType.LIST, "users/$userId/wishlist")
                    }
                    throw error
                }
        )
    }

    suspend fun toggleWishlist(productId: String, currentlyWishlisted: Boolean): Result<Unit> {
        val docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/wishlist/$productId"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("wishlist").document(productId)
            if (currentlyWishlisted) {
                ref.delete().await()
            } else {
                ref.set(
                    mapOf(
                        "productId" to productId,
                        "createdAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    // ---- Private User Profile (PII) ----

    fun observeUserProfile(userId: String): Flow<UserProfile> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("users").document(userId).collection("profile").document("info")
                .snapshots()
                .map { snap ->
                    snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?: UserProfile()
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid && fsErr != null) {
                        handleFirestoreError(fsErr, OperationType.GET, "users/$userId/profile/info")
                    }
                    emit(UserProfile())
                }
        )
    }

    suspend fun saveUserProfile(profile: UserProfile): Result<Unit> {
        val docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/profile/info"
        return try {
            val uid = requireUserId()
            val payload = mapOf(
                "fullName" to profile.fullName.trim().take(80),
                "phone" to profile.phone.filter { it.isDigit() }.take(15),
                "address" to profile.address.trim().take(300),
                "pincode" to profile.pincode.filter { it.isDigit() }.take(10),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            db.collection("users").document(uid).collection("profile").document("info")
                .set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }
}
