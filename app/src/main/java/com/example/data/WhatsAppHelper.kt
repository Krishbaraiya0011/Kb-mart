package com.example.data

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import java.net.URLEncoder

object WhatsAppHelper {

    fun buildOrderMessage(
        storeName: String,
        order: Order,
    ): String {
        val sb = StringBuilder()
        sb.append("🛍️ *NEW ORDER — $storeName*\n")
        sb.append("━━━━━━━━━━━━━━━━\n")
        sb.append("🆔 Order ID: *${order.orderCode}*\n")
        sb.append("💳 Payment: *${if (order.paymentMethod == "COD") "Cash on Delivery" else "UPI / Online"}*\n\n")
        sb.append("*Items Ordered:*\n")
        val parsed = order.parsedItems()
        if (parsed.isNotEmpty()) {
            parsed.forEachIndexed { idx, item ->
                val lineTotal = item.qty * item.unitPrice
                sb.append("${idx + 1}. ${item.title}\n")
                sb.append("   Size: ${item.size}  |  Qty: ${item.qty}  |  ₹$lineTotal\n")
            }
        } else {
            sb.append("${order.itemsSummary}\n")
        }
        sb.append("\n")
        sb.append("Subtotal: ₹${order.subtotal}\n")
        sb.append("Delivery: ${if (order.deliveryCharge == 0L) "FREE" else "₹${order.deliveryCharge}"}\n")
        sb.append("💰 *Total Amount: ₹${order.totalAmount}*\n")
        sb.append("━━━━━━━━━━━━━━━━\n")
        sb.append("👤 Name: ${order.customerName}\n")
        sb.append("📞 Phone: ${order.customerPhone}\n")
        sb.append("📍 Address: ${order.deliveryAddress}\n")
        sb.append("📮 Pincode: ${order.pincode}\n")
        if (order.note.isNotBlank()) {
            sb.append("📝 Note: ${order.note}\n")
        }
        sb.append("\nPlease confirm my order. Thank you! 🙏")
        return sb.toString()
    }

    fun buildProductInquiryMessage(
        storeName: String,
        product: Product,
        selectedSize: String,
    ): String {
        return buildString {
            append("Namaste $storeName! 🙏\n")
            append("I am interested in this product:\n\n")
            append("🛍️ *${product.title}*\n")
            append("📏 Size: $selectedSize\n")
            append("💰 Price: ₹${product.price}")
            if (product.mrp > product.price) {
                append(" (MRP ₹${product.mrp}, ${product.discountPercent()}% OFF)")
            }
            append("\nCategory: ${product.category}\n")
            append("Please share availability & delivery details.")
        }
    }

    fun buildGeneralSupportMessage(storeName: String): String {
        return "Namaste $storeName! 🙏 I have a question about a product / order."
    }

    fun buildOrderStatusUpdateMessage(
        storeName: String,
        order: Order,
    ): String {
        val statusLabel = order.parsedStatus().label
        return "Namaste ${order.customerName}! 🙏\nYour *$storeName* order *${order.orderCode}* status is now: *$statusLabel*.\nTotal: ₹${order.totalAmount}\nThank you for shopping with us!"
    }

    fun openWhatsAppChat(
        context: Context,
        phoneDigitsWithCountryCode: String,
        message: String,
    ): Boolean {
        val cleanPhone = phoneDigitsWithCountryCode.filter { it.isDigit() }
        val encodedText = URLEncoder.encode(message, "UTF-8")
        val uri = Uri.parse("https://wa.me/$cleanPhone?text=$encodedText")

        // Prefer WhatsApp, then WhatsApp Business, then any browser/app handler
        val packagesToTry = listOf("com.whatsapp", "com.whatsapp.w4b", null)
        for (pkg in packagesToTry) {
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                if (pkg != null) setPackage(pkg)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                context.startActivity(intent)
                return true
            } catch (_: ActivityNotFoundException) {
                // Try next handler
            } catch (_: Exception) {
                // Try next handler
            }
        }
        return false
    }

    fun normalizeCustomerPhoneForWhatsApp(rawPhone: String, defaultCountryCode: String = DEFAULT_COUNTRY_CODE): String {
        val digits = rawPhone.filter { it.isDigit() }
        return if (digits.length == 10) "$defaultCountryCode$digits" else digits
    }

    fun shareProductOnWhatsApp(context: Context, storeName: String, product: Product): Boolean {
        val shareText = buildString {
            append("🔥 *${product.title}* — $storeName\n")
            append("💰 Just ₹${product.price}")
            if (product.mrp > product.price) {
                append(" (${product.discountPercent()}% OFF, MRP ₹${product.mrp})")
            }
            append("\n")
            if (product.freeDelivery) append("🚚 Free Delivery\n")
            if (product.description.isNotBlank()) {
                append("\n${product.description.take(180)}\n")
            }
            append("\nOrder on $storeName app or WhatsApp: +$DEFAULT_COUNTRY_CODE $DEFAULT_WHATSAPP_NUMBER")
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, shareText)
            setPackage("com.whatsapp")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            try {
                val fallback = Intent.createChooser(
                    Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, shareText)
                    },
                    "Share Product",
                ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                context.startActivity(fallback)
                true
            } catch (_: Exception) {
                false
            }
        }
    }
}
