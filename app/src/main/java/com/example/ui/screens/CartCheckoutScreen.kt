package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.CartItem
import com.example.data.Order
import com.example.data.OrderLineItem
import com.example.data.StoreConfig
import com.example.data.UserProfile
import com.example.ui.components.EmptyStateView
import com.example.ui.components.ProductImage
import com.example.ui.components.WhatsAppActionButton

data class ExpressCheckoutItem(
    val lineItem: OrderLineItem,
    val imageUrl: String,
    val freeDelivery: Boolean,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CartCheckoutScreen(
    cartItems: List<CartItem>,
    expressItem: ExpressCheckoutItem?,
    userProfile: UserProfile,
    storeConfig: StoreConfig,
    isBusy: Boolean,
    computeDeliveryCharge: (subtotal: Long, allFreeDelivery: Boolean, config: StoreConfig) -> Long,
    onBack: () -> Unit,
    onExploreStore: () -> Unit,
    onUpdateCartQty: (cartItemId: String, newQty: Long) -> Unit,
    onRemoveCartItem: (cartItemId: String) -> Unit,
    onPlaceOrder: (
        customerName: String,
        customerPhone: String,
        deliveryAddress: String,
        pincode: String,
        note: String,
        paymentMethod: String,
        itemsOverride: List<OrderLineItem>?,
        deliveryCharge: Long,
        onCreated: (Order) -> Unit,
    ) -> Unit,
    onResendWhatsApp: (Order) -> Unit,
    onGoToOrders: () -> Unit,
) {
    BackHandler(onBack = onBack)

    var fullName by remember { mutableStateOf(userProfile.fullName) }
    var phone by remember { mutableStateOf(userProfile.phone) }
    var address by remember { mutableStateOf(userProfile.address) }
    var pincode by remember { mutableStateOf(userProfile.pincode) }
    var note by remember { mutableStateOf("") }
    var paymentMethod by remember { mutableStateOf(if (storeConfig.codEnabled) "COD" else "UPI") }
    var validationError by remember { mutableStateOf<String?>(null) }
    var placedOrder by remember { mutableStateOf<Order?>(null) }

    LaunchedEffect(userProfile) {
        if (fullName.isBlank() && userProfile.fullName.isNotBlank()) fullName = userProfile.fullName
        if (phone.isBlank() && userProfile.phone.isNotBlank()) phone = userProfile.phone
        if (address.isBlank() && userProfile.address.isNotBlank()) address = userProfile.address
        if (pincode.isBlank() && userProfile.pincode.isNotBlank()) pincode = userProfile.pincode
    }

    val isExpressMode = expressItem != null
    val hasItems = isExpressMode || cartItems.isNotEmpty()
    val subtotal = if (isExpressMode) {
        expressItem!!.lineItem.unitPrice * expressItem.lineItem.qty
    } else {
        cartItems.sumOf { it.price * it.qty }
    }
    val allFree = if (isExpressMode) expressItem!!.freeDelivery else cartItems.all { it.freeDelivery }
    val deliveryCharge = computeDeliveryCharge(subtotal, allFree, storeConfig)
    val totalAmount = subtotal + deliveryCharge

    if (placedOrder != null) {
        val ord = placedOrder!!
        AlertDialog(
            onDismissRequest = {
                placedOrder = null
                onGoToOrders()
            },
            icon = {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.size(40.dp),
                )
            },
            title = {
                Text(
                    text = "Order Placed!",
                    style = MaterialTheme.typography.headlineSmall,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Order ${ord.orderCode} (₹${ord.totalAmount}) is saved. WhatsApp should open with your order details ready to send to +${storeConfig.countryCode} ${storeConfig.whatsappNumber}.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        text = "If WhatsApp did not open automatically, tap below.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                WhatsAppActionButton(
                    text = "Send on WhatsApp",
                    onClick = { onResendWhatsApp(ord) },
                )
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        placedOrder = null
                        onGoToOrders()
                    },
                ) {
                    Text("View Orders")
                }
            },
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (isExpressMode) "Express WhatsApp Order" else "Cart & Checkout",
                        style = MaterialTheme.typography.titleLarge,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("checkout_back_btn")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            )
        },
        bottomBar = {
            if (hasItems) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 8.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Total Payable",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = "₹$totalAmount",
                                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        WhatsAppActionButton(
                            text = if (isBusy) "Placing Order…" else stringResource(R.string.place_order_whatsapp),
                            enabled = !isBusy,
                            onClick = {
                                val digitsPhone = phone.filter { it.isDigit() }
                                val digitsPin = pincode.filter { it.isDigit() }
                                when {
                                    fullName.trim().length < 2 -> validationError = "Please enter your full name."
                                    digitsPhone.length < 10 -> validationError = "Please enter a valid 10-digit mobile number."
                                    address.trim().length < 5 -> validationError = "Please enter your complete delivery address."
                                    digitsPin.length < 6 -> validationError = "Please enter a valid 6-digit pincode."
                                    else -> {
                                        validationError = null
                                        onPlaceOrder(
                                            fullName.trim(),
                                            digitsPhone,
                                            address.trim(),
                                            digitsPin,
                                            note.trim(),
                                            paymentMethod,
                                            if (isExpressMode) listOf(expressItem!!.lineItem) else null,
                                            deliveryCharge,
                                        ) { order ->
                                            placedOrder = order
                                        }
                                    }
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("place_order_whatsapp_btn"),
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        if (!hasItems) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center,
            ) {
                EmptyStateView(
                    icon = Icons.Outlined.ShoppingCart,
                    title = stringResource(R.string.empty_cart_title),
                    subtitle = stringResource(R.string.empty_cart_subtitle),
                    action = {
                        OutlinedButton(
                            onClick = onExploreStore,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.height(48.dp),
                        ) {
                            Text("Browse Products")
                        }
                    },
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Order Items
                if (isExpressMode) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                ProductImage(
                                    imageUrl = expressItem!!.imageUrl,
                                    contentDescription = expressItem.lineItem.title,
                                    modifier = Modifier
                                        .size(72.dp)
                                        .clip(RoundedCornerShape(12.dp)),
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = expressItem.lineItem.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 2,
                                    )
                                    Text(
                                        text = "Size: ${expressItem.lineItem.size}  •  Qty: ${expressItem.lineItem.qty}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "₹${expressItem.lineItem.unitPrice * expressItem.lineItem.qty}",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    )
                                }
                            }
                        }
                    }
                } else {
                    items(cartItems, key = { it.id }) { item ->
                        CartItemCard(
                            item = item,
                            onIncrease = { onUpdateCartQty(item.id, item.qty + 1L) },
                            onDecrease = { onUpdateCartQty(item.id, item.qty - 1L) },
                            onRemove = { onRemoveCartItem(item.id) },
                        )
                    }
                }

                // Shipping Address Form
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = "Delivery Details",
                                style = MaterialTheme.typography.titleMedium,
                            )

                            if (validationError != null) {
                                Surface(
                                    color = MaterialTheme.colorScheme.errorContainer,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = validationError ?: "",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.padding(10.dp),
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = fullName,
                                onValueChange = { fullName = it },
                                label = { Text("Full Name *") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("checkout_name_input"),
                            )
                            OutlinedTextField(
                                value = phone,
                                onValueChange = { phone = it.filter { ch -> ch.isDigit() }.take(10) },
                                label = { Text("Mobile Number *") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("checkout_phone_input"),
                            )
                            OutlinedTextField(
                                value = address,
                                onValueChange = { address = it },
                                label = { Text("Full Address (House, Area, City) *") },
                                minLines = 2,
                                maxLines = 3,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("checkout_address_input"),
                            )
                            OutlinedTextField(
                                value = pincode,
                                onValueChange = { pincode = it.filter { ch -> ch.isDigit() }.take(6) },
                                label = { Text("Pincode *") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("checkout_pincode_input"),
                            )
                            OutlinedTextField(
                                value = note,
                                onValueChange = { note = it },
                                label = { Text("Order Note (Optional)") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }

                // Payment Method
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "Payment Method",
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                if (storeConfig.codEnabled) {
                                    FilterChip(
                                        selected = paymentMethod == "COD",
                                        onClick = { paymentMethod = "COD" },
                                        label = { Text("Cash on Delivery") },
                                    )
                                }
                                FilterChip(
                                    selected = paymentMethod == "UPI",
                                    onClick = { paymentMethod = "UPI" },
                                    label = { Text("UPI via WhatsApp") },
                                )
                            }
                            Text(
                                text = "Order will be sent directly to ${storeConfig.storeName} on WhatsApp (+${storeConfig.countryCode} ${storeConfig.whatsappNumber}).",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                // Price Breakdown
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "Price Details",
                                style = MaterialTheme.typography.titleMedium,
                            )
                            PriceRow("Items Subtotal", "₹$subtotal")
                            PriceRow(
                                "Delivery Charge",
                                if (deliveryCharge == 0L) "FREE" else "₹$deliveryCharge",
                                highlightValue = deliveryCharge == 0L,
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            PriceRow("Total Order", "₹$totalAmount", bold = true)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CartItemCard(
    item: CartItem,
    onIncrease: () -> Unit,
    onDecrease: () -> Unit,
    onRemove: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ProductImage(
                imageUrl = item.imageUrl,
                contentDescription = item.title,
                modifier = Modifier
                    .size(76.dp)
                    .clip(RoundedCornerShape(12.dp)),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                )
                Text(
                    text = "Size: ${item.size}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "₹${item.price * item.qty}",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onDecrease) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Filled.Remove,
                                    contentDescription = stringResource(R.string.cd_decrease_qty),
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                        Text(
                            text = "${item.qty}",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        )
                        IconButton(onClick = onIncrease) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Filled.Add,
                                    contentDescription = stringResource(R.string.cd_increase_qty),
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                        IconButton(onClick = onRemove) {
                            Icon(
                                Icons.Filled.DeleteOutline,
                                contentDescription = stringResource(R.string.cd_remove_item),
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PriceRow(
    label: String,
    value: String,
    bold: Boolean = false,
    highlightValue: Boolean = false,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = if (bold) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
            color = if (bold) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = if (bold) {
                MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold)
            } else {
                MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
            },
            color = if (highlightValue) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurface,
        )
    }
}
