package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

const val STORE_OWNER_EMAIL = "krishbaraiya0011@gmail.com"
const val DEFAULT_WHATSAPP_NUMBER = "8238545206"
const val DEFAULT_COUNTRY_CODE = "91"
const val STORE_CONFIG_DOC_ID = "main"

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

object StoreCategories {
    val ALL = listOf(
        "Sarees",
        "Kurtis",
        "Men",
        "Kids",
        "Jewellery",
        "Footwear",
        "Home",
        "Beauty",
        "Bags",
        "Electronics",
        "Other",
    )

    val DEFAULT_SIZES = mapOf(
        "Sarees" to listOf("Free Size"),
        "Kurtis" to listOf("S", "M", "L", "XL", "XXL"),
        "Men" to listOf("S", "M", "L", "XL", "XXL"),
        "Kids" to listOf("2-3Y", "4-5Y", "6-7Y", "8-9Y"),
        "Footwear" to listOf("6", "7", "8", "9", "10"),
        "Jewellery" to listOf("Free Size"),
        "Bags" to listOf("Free Size"),
        "Home" to listOf("Standard"),
        "Beauty" to listOf("Standard"),
        "Electronics" to listOf("Standard"),
        "Other" to listOf("Free Size"),
    )
}

object PresetImages {
    const val KURTI = "preset:kurti"
    const val SAREE = "preset:saree"
    const val ACCESSORIES = "preset:accessories"
    val ALL = listOf(
        KURTI to "Kurti Studio",
        SAREE to "Silk Saree",
        ACCESSORIES to "Jewellery & Watch",
    )
}

enum class OrderStatus(val wireValue: String, val label: String) {
    PLACED("PLACED", "Order Placed"),
    CONFIRMED("CONFIRMED", "Confirmed"),
    SHIPPED("SHIPPED", "Shipped"),
    DELIVERED("DELIVERED", "Delivered"),
    CANCELLED("CANCELLED", "Cancelled");

    companion object {
        fun fromWire(raw: String?): OrderStatus =
            entries.firstOrNull { it.wireValue == raw } ?: PLACED
    }
}

@Keep
@IgnoreExtraProperties
data class StoreConfig(
    @DocumentId val id: String = STORE_CONFIG_DOC_ID,
    val storeName: String = "KB Mart",
    val whatsappNumber: String = DEFAULT_WHATSAPP_NUMBER,
    val countryCode: String = DEFAULT_COUNTRY_CODE,
    val tagline: String = "Direct WhatsApp Shopping",
    val announcement: String = "Direct order on WhatsApp • Fast Dispatch & COD Available",
    val deliveryCharge: Long = 49L,
    val freeDeliveryAbove: Long = 499L,
    val codEnabled: Boolean = true,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun fullWhatsappDigits(): String {
        val cc = countryCode.filter { it.isDigit() }.ifBlank { DEFAULT_COUNTRY_CODE }
        val num = whatsappNumber.filter { it.isDigit() }.ifBlank { DEFAULT_WHATSAPP_NUMBER }
        return if (num.startsWith(cc) && num.length > 10) num else "$cc$num"
    }
}

@Keep
@IgnoreExtraProperties
data class Product(
    @DocumentId val id: String = "",
    val title: String = "",
    val description: String = "",
    val category: String = "Kurtis",
    val price: Long = 0L,
    val mrp: Long = 0L,
    val imageUrl: String = PresetImages.KURTI,
    val sizes: List<String> = listOf("Free Size"),
    val stockCount: Long = 10L,
    val rating: Double = 4.5,
    val active: Boolean = true,
    val freeDelivery: Boolean = true,
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun discountPercent(): Int {
        if (mrp <= price || mrp <= 0L) return 0
        return (((mrp - price) * 100.0) / mrp).toInt().coerceIn(0, 99)
    }

    fun availableSizes(): List<String> = sizes.ifEmpty { listOf("Free Size") }
}

@Keep
@IgnoreExtraProperties
data class OrderLineItem(
    val productId: String = "",
    val title: String = "",
    val size: String = "Free Size",
    val qty: Long = 1L,
    val unitPrice: Long = 0L,
) {
    fun toMap(): Map<String, Any> = mapOf(
        "productId" to productId,
        "title" to title.take(120),
        "size" to size.take(30),
        "qty" to qty,
        "unitPrice" to unitPrice,
    )
}

@Keep
@IgnoreExtraProperties
data class Order(
    @DocumentId val id: String = "",
    val orderCode: String = "",
    val userId: String = "",
    val userEmail: String = "",
    val customerName: String = "",
    val customerPhone: String = "",
    val deliveryAddress: String = "",
    val pincode: String = "",
    val itemsSummary: String = "",
    val items: List<Map<String, Any>> = emptyList(),
    val subtotal: Long = 0L,
    val deliveryCharge: Long = 0L,
    val totalAmount: Long = 0L,
    val paymentMethod: String = "COD",
    val status: String = OrderStatus.PLACED.wireValue,
    val note: String = "",
    val whatsappSent: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun parsedStatus(): OrderStatus = OrderStatus.fromWire(status)

    fun parsedItems(): List<OrderLineItem> = items.map { raw ->
        OrderLineItem(
            productId = raw["productId"] as? String ?: "",
            title = raw["title"] as? String ?: "Item",
            size = raw["size"] as? String ?: "Free Size",
            qty = (raw["qty"] as? Number)?.toLong() ?: 1L,
            unitPrice = (raw["unitPrice"] as? Number)?.toLong() ?: 0L,
        )
    }
}

@Keep
@IgnoreExtraProperties
data class CartItem(
    @DocumentId val id: String = "",
    val productId: String = "",
    val title: String = "",
    val price: Long = 0L,
    val mrp: Long = 0L,
    val size: String = "Free Size",
    val qty: Long = 1L,
    val imageUrl: String = PresetImages.KURTI,
    val freeDelivery: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "info",
    val fullName: String = "",
    val phone: String = "",
    val address: String = "",
    val pincode: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class WishlistItem(
    @DocumentId val id: String = "",
    val productId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)
