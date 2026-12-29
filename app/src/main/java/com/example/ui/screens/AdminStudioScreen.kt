package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.Order
import com.example.data.OrderStatus
import com.example.data.Product
import com.example.data.StoreConfig
import com.example.data.UiState
import com.example.data.WhatsAppHelper
import com.example.ui.components.EmptyStateView
import com.example.ui.components.OrderStatusChip
import com.example.ui.components.ProductImage

@Composable
fun AdminStudioScreen(
    storeConfig: StoreConfig,
    productsState: UiState<List<Product>>,
    ordersState: UiState<List<Order>>,
    isBusy: Boolean,
    onAddProductClick: () -> Unit,
    onEditProductClick: (Product) -> Unit,
    onToggleActive: (productId: String, active: Boolean) -> Unit,
    onDeleteProduct: (productId: String) -> Unit,
    onSeedStarterCatalog: () -> Unit,
    onUpdateOrderStatus: (orderId: String, status: OrderStatus) -> Unit,
    onSaveStoreConfig: (StoreConfig) -> Unit,
    modifier: Modifier = Modifier,
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val products = (productsState as? UiState.Success)?.data ?: emptyList()
    val orders = (ordersState as? UiState.Success)?.data ?: emptyList()
    var pendingDeleteProduct by remember { mutableStateOf<Product?>(null) }

    if (pendingDeleteProduct != null) {
        val target = pendingDeleteProduct!!
        AlertDialog(
            onDismissRequest = { pendingDeleteProduct = null },
            title = { Text("Delete Product?") },
            text = { Text("Remove \"${target.title}\" permanently from KB Mart?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDeleteProduct = null
                        onDeleteProduct(target.id)
                    },
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteProduct = null }) {
                    Text("Cancel")
                }
            },
        )
    }

    val liveCount = products.count { it.active }
    val pendingOrders = orders.count { it.parsedStatus() == OrderStatus.PLACED }
    val revenue = orders.filter { it.parsedStatus() != OrderStatus.CANCELLED }.sumOf { it.totalAmount }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
    ) {
        Spacer(modifier = Modifier.height(10.dp))

        // KPI Summary Strip
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            KpiCard(label = "Live Items", value = "$liveCount", modifier = Modifier.weight(1f))
            KpiCard(label = "New Orders", value = "$pendingOrders", modifier = Modifier.weight(1f))
            KpiCard(label = "Sales", value = "₹$revenue", modifier = Modifier.weight(1f))
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Tabs: Products | Orders | Settings
        val tabs = listOf("Products", "Orders (${orders.size})", "Settings")
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            tabs.forEachIndexed { index, label ->
                SegmentedButton(
                    selected = selectedTab == index,
                    onClick = { selectedTab = index },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = tabs.size),
                    modifier = Modifier.testTag("admin_tab_$index"),
                ) {
                    Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        when (selectedTab) {
            0 -> AdminProductsTab(
                products = products,
                isBusy = isBusy,
                onAddProduct = onAddProductClick,
                onEditProduct = onEditProductClick,
                onToggleActive = onToggleActive,
                onDeleteRequest = { pendingDeleteProduct = it },
                onSeedStarter = onSeedStarterCatalog,
            )

            1 -> AdminOrdersTab(
                orders = orders,
                storeName = storeConfig.storeName,
                onUpdateStatus = onUpdateOrderStatus,
            )

            2 -> AdminSettingsTab(
                config = storeConfig,
                isBusy = isBusy,
                onSave = onSaveStoreConfig,
            )
        }
    }
}

@Composable
private fun KpiCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
    }
}

@Composable
private fun AdminProductsTab(
    products: List<Product>,
    isBusy: Boolean,
    onAddProduct: () -> Unit,
    onEditProduct: (Product) -> Unit,
    onToggleActive: (String, Boolean) -> Unit,
    onDeleteRequest: (Product) -> Unit,
    onSeedStarter: () -> Unit,
) {
    LazyColumn(
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = onAddProduct,
                    enabled = !isBusy,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("admin_add_product_btn"),
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.add_product))
                }
                if (products.isEmpty()) {
                    OutlinedButton(
                        onClick = onSeedStarter,
                        enabled = !isBusy,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.height(48.dp),
                    ) {
                        Text("Load 3 Samples")
                    }
                }
            }
        }

        if (products.isEmpty()) {
            item {
                EmptyStateView(
                    icon = Icons.Outlined.Inventory2,
                    title = "No products in your store",
                    subtitle = "Add your first product with a gallery photo or load 3 starter products to test ordering immediately.",
                )
            }
        } else {
            items(products, key = { it.id }) { product ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ProductImage(
                            imageUrl = product.imageUrl,
                            contentDescription = product.title,
                            modifier = Modifier
                                .size(66.dp)
                                .clip(RoundedCornerShape(12.dp)),
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = product.title,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                            )
                            Text(
                                text = "${product.category} • ₹${product.price} • Stock: ${product.stockCount}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = if (product.active) "Live" else "Hidden",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (product.active) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error,
                            )
                        }
                        Switch(
                            checked = product.active,
                            onCheckedChange = { onToggleActive(product.id, it) },
                        )
                        IconButton(onClick = { onEditProduct(product) }) {
                            Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.cd_edit_product))
                        }
                        IconButton(onClick = { onDeleteRequest(product) }) {
                            Icon(
                                Icons.Filled.DeleteOutline,
                                contentDescription = stringResource(R.string.cd_delete_product),
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdminOrdersTab(
    orders: List<Order>,
    storeName: String,
    onUpdateStatus: (String, OrderStatus) -> Unit,
) {
    val context = LocalContext.current
    if (orders.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            EmptyStateView(
                icon = Icons.Outlined.ReceiptLong,
                title = "No customer orders yet",
                subtitle = "When someone places an order in KB Mart, it appears here and opens on your WhatsApp.",
            )
        }
        return
    }

    LazyColumn(
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(orders, key = { it.id }) { order ->
            val currentStatus = order.parsedStatus()
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text(
                                text = "${order.orderCode} • ₹${order.totalAmount}",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                            )
                            Text(
                                text = "${order.customerName} (${order.customerPhone})",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        OrderStatusChip(status = currentStatus)
                    }

                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = order.itemsSummary,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        text = "📍 ${order.deliveryAddress}, ${order.pincode}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (order.note.isNotBlank()) {
                        Text(
                            text = "Note: ${order.note}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                    }

                    Spacer(Modifier.height(8.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(Modifier.height(8.dp))

                    Text("Update Status:", style = MaterialTheme.typography.labelSmall)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        OrderStatus.entries.forEach { st ->
                            FilterChip(
                                selected = st == currentStatus,
                                onClick = { if (st != currentStatus) onUpdateStatus(order.id, st) },
                                label = { Text(st.label, style = MaterialTheme.typography.labelSmall) },
                            )
                        }
                    }

                    Spacer(Modifier.height(6.dp))
                    OutlinedButton(
                        onClick = {
                            val msg = WhatsAppHelper.buildOrderStatusUpdateMessage(storeName, order)
                            val phone = WhatsAppHelper.normalizeCustomerPhoneForWhatsApp(order.customerPhone)
                            WhatsAppHelper.openWhatsAppChat(context, phone, msg)
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(
                            Icons.Filled.Chat,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Message Customer on WhatsApp", color = MaterialTheme.colorScheme.tertiary)
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminSettingsTab(
    config: StoreConfig,
    isBusy: Boolean,
    onSave: (StoreConfig) -> Unit,
) {
    var storeName by remember(config.storeName) { mutableStateOf(config.storeName) }
    var whatsapp by remember(config.whatsappNumber) { mutableStateOf(config.whatsappNumber) }
    var countryCode by remember(config.countryCode) { mutableStateOf(config.countryCode) }
    var announcement by remember(config.announcement) { mutableStateOf(config.announcement) }
    var deliveryText by remember(config.deliveryCharge) { mutableStateOf(config.deliveryCharge.toString()) }
    var freeAboveText by remember(config.freeDeliveryAbove) { mutableStateOf(config.freeDeliveryAbove.toString()) }
    var codEnabled by remember(config.codEnabled) { mutableStateOf(config.codEnabled) }

    LaunchedEffect(config) {
        if (whatsapp.isBlank()) whatsapp = config.whatsappNumber
    }

    LazyColumn(
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text("Store & WhatsApp Settings", style = MaterialTheme.typography.titleMedium)

                    OutlinedTextField(
                        value = storeName,
                        onValueChange = { storeName = it },
                        label = { Text("Store Name") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = countryCode,
                            onValueChange = { countryCode = it.filter { ch -> ch.isDigit() }.take(4) },
                            label = { Text("Code") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.width(86.dp),
                        )
                        OutlinedTextField(
                            value = whatsapp,
                            onValueChange = { whatsapp = it.filter { ch -> ch.isDigit() }.take(15) },
                            label = { Text("Order WhatsApp Number") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_whatsapp_input"),
                        )
                    }
                    OutlinedTextField(
                        value = announcement,
                        onValueChange = { announcement = it },
                        label = { Text("Home Banner Announcement") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = deliveryText,
                            onValueChange = { deliveryText = it.filter { ch -> ch.isDigit() }.take(5) },
                            label = { Text("Delivery Fee (₹)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = freeAboveText,
                            onValueChange = { freeAboveText = it.filter { ch -> ch.isDigit() }.take(6) },
                            label = { Text("Free Above (₹)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Allow Cash on Delivery (COD)", style = MaterialTheme.typography.titleSmall)
                        Switch(checked = codEnabled, onCheckedChange = { codEnabled = it })
                    }

                    Button(
                        enabled = !isBusy,
                        onClick = {
                            onSave(
                                config.copy(
                                    storeName = storeName.trim().ifBlank { "KB Mart" },
                                    whatsappNumber = whatsapp.filter { it.isDigit() },
                                    countryCode = countryCode.filter { it.isDigit() }.ifBlank { "91" },
                                    announcement = announcement.trim(),
                                    deliveryCharge = deliveryText.toLongOrNull() ?: 0L,
                                    freeDeliveryAbove = freeAboveText.toLongOrNull() ?: 0L,
                                    codEnabled = codEnabled,
                                )
                            )
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("save_store_settings_btn"),
                    ) {
                        Text("Save Store Settings")
                    }
                }
            }
        }
    }
}
